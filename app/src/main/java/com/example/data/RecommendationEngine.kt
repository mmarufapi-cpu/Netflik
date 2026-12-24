package com.example.data

import com.example.download.DownloadEntry
import java.util.Calendar
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Lightweight, zero-server on-device recommendation & diversity pipeline modeled after
 * `xai-org/x-algorithm` (`phoenix_candidate_pipeline.rs`, `value_model.rs`, `scoring.rs`,
 * `drop_duplicates_filter.rs`, and `age_filter.rs`).
 *
 * Pipeline stages:
 *   1. DropDuplicatesFilter — deduplicate candidates by unique media key.
 *   2. Candidate feature hydration — compute user affinity from real on-device signals
 *      (`watchHistory`, `watchlist`, `downloads`, `recentSearches`).
 *   3. ValueModel scoring & `fuseHeads` — combine positive engagement signals, soft
 *      freshness decay, dwell/completion affinity, and skip/already-watched penalty using
 *      `offsetScore` / `multiplicativeScore`.
 *   4. Diversity multiplier — `poolCounts` over primary genre + mediaType with
 *      `diversityMultiplier(decay, floor, k) = (1.0 - floor) * decay.pow(k) + floor`
 *      so one genre or franchise never floods the row.
 */
object RecommendationEngine {

    private const val NEGATIVE_SCORES_OFFSET = 100.0
    private const val MIN_NOT_DWELLED_POWER_OFFSET = 0.05
    private const val MIN_SKIP_BASE = 0.01

    data class ValueModelWeights(
        val genreAffinity: Double = 2.4,
        val mediaTypeAffinity: Double = 0.85,
        val languageAffinity: Double = 0.9,
        val queryOverlap: Double = 1.6,
        val ratingQuality: Double = 1.35,
        val popularitySignal: Double = 0.75,
        val freshnessBoost: Double = 0.65,
        val dwellBoost: Double = 0.35,
        val alreadyWatchedPenalty: Double = -2.2,
        val notInterestedSkipBase: Double = 0.0,
        val multiplicative: Boolean = true,
        val notDwelledPowerExponent: Double = -0.4,
        val notDwelledPowerOffset: Double = 0.25,
        val engageBias: Double = 0.5,
        val enablePoolDiversity: Boolean = true,
        val poolDiversityDecay: Double = 0.72,
        val poolDiversityFloor: Double = 0.32,
    ) {
        fun offsetTotalSum(): Double =
            genreAffinity + mediaTypeAffinity + languageAffinity + queryOverlap +
                ratingQuality + popularitySignal + freshnessBoost + dwellBoost +
                (-alreadyWatchedPenalty)

        fun offsetNegativeSum(): Double = -alreadyWatchedPenalty
    }

    data class CandidateSignals(
        val item: MediaItem,
        val genreAffinity: Double,
        val mediaTypeAffinity: Double,
        val languageAffinity: Double,
        val queryOverlap: Double,
        val ratingQuality: Double,
        val popularitySignal: Double,
        val freshnessBoost: Double,
        val dwellTimeSignal: Double,
        val alreadyWatched: Boolean,
        val poolKey: String,
    )

    data class UserProfileSignals(
        val genreWeights: Map<Int, Double>,
        val movieShare: Double,
        val languageWeights: Map<String, Double>,
        val watchedKeys: Set<String>,
        val savedKeys: Set<String>,
        val searchTokens: Set<String>,
        val isColdStart: Boolean,
    )

    fun buildUserProfile(
        watchHistory: List<WatchHistoryEntry>,
        watchlist: List<MediaItem>,
        downloads: List<DownloadEntry>,
        recentSearches: List<String>,
    ): UserProfileSignals {
        val genreMap = HashMap<Int, Double>(16)
        val langMap = HashMap<String, Double>(8)
        val watchedKeys = HashSet<String>(watchHistory.size)
        val savedKeys = HashSet<String>(watchlist.size + downloads.size)

        var movieScore = 0.0
        var totalTypeScore = 0.0

        // Recency-weighted watch history (strongest implicit dwell/completion signal)
        watchHistory.forEachIndexed { idx, entry ->
            val recencyWeight = 1.0 / (1.0 + idx * 0.18)
            val item = entry.item
            watchedKeys.add(item.uniqueKey)
            totalTypeScore += recencyWeight
            if (item.isMovie) movieScore += recencyWeight
            item.genreIds.forEach { gid ->
                genreMap[gid] = (genreMap[gid] ?: 0.0) + recencyWeight * 1.4
            }
            item.originalLanguage?.lowercase()?.takeIf { it.isNotBlank() }?.let { lang ->
                langMap[lang] = (langMap[lang] ?: 0.0) + recencyWeight
            }
        }

        // Saved watchlist items (explicit positive favorite intent)
        watchlist.forEach { item ->
            savedKeys.add(item.uniqueKey)
            totalTypeScore += 0.7
            if (item.isMovie) movieScore += 0.7
            item.genreIds.forEach { gid ->
                genreMap[gid] = (genreMap[gid] ?: 0.0) + 1.0
            }
            item.originalLanguage?.lowercase()?.takeIf { it.isNotBlank() }?.let { lang ->
                langMap[lang] = (langMap[lang] ?: 0.0) + 0.65
            }
        }

        // Offline downloads (highest deliberate effort intent)
        downloads.forEach { dl ->
            val type = if (dl.mediaType.equals("tv", ignoreCase = true)) "tv" else "movie"
            savedKeys.add("${type}_${dl.tmdbId}")
            totalTypeScore += 0.9
            if (type == "movie") movieScore += 0.9
        }

        // Normalize genre & language weights to [0, 1]
        val maxGenre = genreMap.values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val normalizedGenres = genreMap.mapValues { (it.value / maxGenre).coerceIn(0.0, 1.0) }

        val maxLang = langMap.values.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val normalizedLangs = langMap.mapValues { (it.value / maxLang).coerceIn(0.0, 1.0) }

        val searchTokens = recentSearches
            .take(10)
            .flatMap { BucketedSearchRanker.normalize(it).split(' ') }
            .filter { it.length >= 3 }
            .toSet()

        return UserProfileSignals(
            genreWeights = normalizedGenres,
            movieShare = if (totalTypeScore > 0.0) (movieScore / totalTypeScore).coerceIn(0.0, 1.0) else 0.5,
            languageWeights = normalizedLangs,
            watchedKeys = watchedKeys,
            savedKeys = savedKeys,
            searchTokens = searchTokens,
            isColdStart = watchHistory.isEmpty() && watchlist.isEmpty() && downloads.isEmpty() && searchTokens.isEmpty(),
        )
    }

    /**
     * Deduplicates, scores with `fuseHeads`, and diversifies candidates via `diversityMultiplier`.
     * Safe to run on `Dispatchers.Default`; fast linear/n-log-n cost with low allocations.
     */
    fun rankAndDiversify(
        candidates: List<MediaItem>,
        profile: UserProfileSignals,
        weights: ValueModelWeights = ValueModelWeights(),
        demoteWatched: Boolean = true,
    ): List<MediaItem> {
        if (candidates.size <= 1) return candidates

        // Stage 1: DropDuplicatesFilter
        val deduped = dropDuplicates(candidates)
        if (deduped.size <= 1) return deduped

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        // Stage 2 & 3: Hydrate signals + Phoenix fuseHeads weighted scoring
        val hydrated = ArrayList<CandidateSignals>(deduped.size)
        val baseScores = DoubleArray(deduped.size)

        for (i in deduped.indices) {
            val item = deduped[i]
            val sig = hydrateSignals(item, profile, currentYear, demoteWatched)
            hydrated.add(sig)
            baseScores[i] = fuseHeads(weights, sig)
        }

        // Stage 4: Author/Genre-Pool Diversity Multiplier (`diversity_multiplier` + `pool_counts`)
        val finalScores = if (weights.enablePoolDiversity && deduped.size > 3) {
            val poolKeys = hydrated.map { it.poolKey }
            val counts = computePoolCounts(poolKeys, baseScores)
            DoubleArray(deduped.size) { idx ->
                val rawNet = unoffsetScore(baseScores[idx], weights)
                val mult = diversityMultiplier(
                    decayFactor = weights.poolDiversityDecay,
                    floor = weights.poolDiversityFloor,
                    exponent = counts[idx].toDouble(),
                )
                val scaled = if (rawNet >= 0.0) rawNet * mult else rawNet
                offsetScore(scaled, weights)
            }
        } else {
            baseScores
        }

        // TopK stable ordering by final score descending
        val order = Array(deduped.size) { it }
        order.sortWith { a, b -> finalScores[b].compareTo(finalScores[a]) }
        return order.map { deduped[it] }
    }

    /** `drop_duplicates_filter.rs` equivalent preserving first occurrence order. */
    fun dropDuplicates(candidates: List<MediaItem>): List<MediaItem> {
        val seen = HashSet<String>(candidates.size)
        val out = ArrayList<MediaItem>(candidates.size)
        for (item in candidates) {
            if (seen.add(item.uniqueKey)) out.add(item)
        }
        return out
    }

    /** `scoring.rs`: fuse_heads — switches between multiplicative and additive offset scoring. */
    fun fuseHeads(weights: ValueModelWeights, sig: CandidateSignals): Double {
        return if (weights.multiplicative) {
            multiplicativeScore(weights, sig)
        } else {
            offsetScore(computeWeightedScore(weights, sig), weights)
        }
    }

    private fun engageSum(weights: ValueModelWeights, sig: CandidateSignals): Double {
        var sum = 0.0
        sum += sig.genreAffinity * weights.genreAffinity
        sum += sig.mediaTypeAffinity * weights.mediaTypeAffinity
        sum += sig.languageAffinity * weights.languageAffinity
        sum += sig.queryOverlap * weights.queryOverlap
        sum += sig.ratingQuality * weights.ratingQuality
        sum += sig.popularitySignal * weights.popularitySignal
        sum += sig.freshnessBoost * weights.freshnessBoost
        if (sig.alreadyWatched) sum += weights.alreadyWatchedPenalty
        return sum
    }

    /** `scoring.rs`: `(p + offset).max(MIN_OFFSET).max(MIN_SKIP_BASE).powf(exponent)`. */
    fun skipScore(weights: ValueModelWeights, sig: CandidateSignals): Double {
        val skipProb = if (sig.alreadyWatched) 0.55 else weights.notInterestedSkipBase
        if (!skipProb.isFinite() || weights.notDwelledPowerExponent == 0.0) return 1.0
        val base = max(
            max(skipProb + weights.notDwelledPowerOffset, MIN_NOT_DWELLED_POWER_OFFSET),
            MIN_SKIP_BASE,
        )
        return base.pow(weights.notDwelledPowerExponent)
    }

    private fun timeFactor(weights: ValueModelWeights, sig: CandidateSignals): Double {
        return 1.0 + (sig.dwellTimeSignal * weights.dwellBoost).coerceAtLeast(0.0)
    }

    private fun multiplicativeScore(weights: ValueModelWeights, sig: CandidateSignals): Double {
        val engage = engageSum(weights, sig) + weights.engageBias
        if (engage < 0.0) {
            return offsetScore(engage, weights)
        }
        return offsetScore(skipScore(weights, sig) * engage * timeFactor(weights, sig), weights)
    }

    fun computeWeightedScore(weights: ValueModelWeights, sig: CandidateSignals): Double {
        return engageSum(weights, sig) + (sig.dwellTimeSignal * weights.dwellBoost)
    }

    fun offsetScore(combinedScore: Double, weights: ValueModelWeights): Double {
        val totalSum = weights.offsetTotalSum()
        return when {
            totalSum == 0.0 -> combinedScore.coerceAtLeast(0.0)
            combinedScore < 0.0 -> ((combinedScore + weights.offsetNegativeSum()) / totalSum) * NEGATIVE_SCORES_OFFSET
            else -> combinedScore + NEGATIVE_SCORES_OFFSET
        }
    }

    fun unoffsetScore(weightedScore: Double, weights: ValueModelWeights): Double {
        val totalSum = weights.offsetTotalSum()
        return when {
            totalSum == 0.0 -> weightedScore
            weightedScore < NEGATIVE_SCORES_OFFSET ->
                (weightedScore / NEGATIVE_SCORES_OFFSET) * totalSum - weights.offsetNegativeSum()
            else -> weightedScore - NEGATIVE_SCORES_OFFSET
        }
    }

    /** `scoring.rs`: `(1.0 - floor) * decay_factor.pow(k) + floor`. */
    fun diversityMultiplier(decayFactor: Double, floor: Double, exponent: Double): Double {
        return (1.0 - floor) * decayFactor.pow(exponent) + floor
    }

    /** `scoring.rs`: `author_pool_counts` adapted to primary genre + media type pool keys. */
    fun computePoolCounts(poolKeys: List<String>, orderingScores: DoubleArray): IntArray {
        val indexed = Array(poolKeys.size) { it }
        indexed.sortWith { a, b -> orderingScores[b].compareTo(orderingScores[a]) }

        val counts = IntArray(poolKeys.size)
        val poolSeen = HashMap<String, Int>(16)
        for (idx in indexed) {
            val key = poolKeys[idx]
            val k = poolSeen[key] ?: 0
            counts[idx] = k
            poolSeen[key] = k + 1
        }
        return counts
    }

    private fun hydrateSignals(
        item: MediaItem,
        profile: UserProfileSignals,
        currentYear: Int,
        demoteWatched: Boolean,
    ): CandidateSignals {
        val genreAffinity = if (item.genreIds.isEmpty() || profile.genreWeights.isEmpty()) {
            0.0
        } else {
            item.genreIds.maxOf { gid -> profile.genreWeights[gid] ?: 0.0 }
        }

        val mediaTypeAffinity = if (profile.isColdStart) {
            0.0
        } else if (item.isMovie) {
            profile.movieShare
        } else {
            1.0 - profile.movieShare
        }

        val languageAffinity = item.originalLanguage?.lowercase()?.let { lang ->
            profile.languageWeights[lang] ?: 0.0
        } ?: 0.0

        val queryOverlap = if (profile.searchTokens.isEmpty()) {
            0.0
        } else {
            val titleTokens = BucketedSearchRanker.normalize(item.title).split(' ')
            val hits = titleTokens.count { it.length >= 3 && it in profile.searchTokens }
            (hits * 0.5).coerceAtMost(1.0)
        }

        // Confidence-adjusted TMDB rating so 1-vote 10.0 items never beat acclaimed classics
        val voteConfidence = (item.voteCount / (item.voteCount + 250.0)).coerceIn(0.0, 1.0)
        val ratingQuality = ((item.voteAverage / 10.0) * (0.45 + 0.55 * voteConfidence)).coerceIn(0.0, 1.0)

        val popularitySignal = (ln(1.0 + item.popularity.coerceAtLeast(0.0)) / 6.5).coerceIn(0.0, 1.0)

        // Soft AgeFilter-inspired freshness curve (boosts recent releases without hiding classics)
        val releaseYear = item.year.toIntOrNull()
        val freshnessBoost = if (releaseYear != null && releaseYear in 1900..(currentYear + 2)) {
            val age = (currentYear - releaseYear).coerceAtLeast(0)
            1.0 / (1.0 + age * 0.14)
        } else {
            0.25
        }

        // Combined implicit dwell signal: high vote count + genre match + saved affinity
        val isSaved = item.uniqueKey in profile.savedKeys
        val dwellSignal = (genreAffinity * 0.55 + ratingQuality * 0.3 + if (isSaved) 0.35 else 0.0)
            .coerceIn(0.0, 1.2)

        val primaryGenre = item.genreIds.firstOrNull() ?: 0
        val poolKey = "${item.mediaType}_$primaryGenre"

        return CandidateSignals(
            item = item,
            genreAffinity = genreAffinity,
            mediaTypeAffinity = mediaTypeAffinity,
            languageAffinity = languageAffinity,
            queryOverlap = queryOverlap,
            ratingQuality = ratingQuality,
            popularitySignal = popularitySignal,
            freshnessBoost = freshnessBoost,
            dwellTimeSignal = dwellSignal,
            alreadyWatched = demoteWatched && item.uniqueKey in profile.watchedKeys,
            poolKey = poolKey,
        )
    }

    /** Convenience signature so ViewModel only recomputes when feed or profile actually changes. */
    fun buildProfileSignature(
        watchHistory: List<WatchHistoryEntry>,
        watchlist: List<MediaItem>,
        downloads: List<DownloadEntry>,
        recentSearches: List<String>,
    ): Int {
        var hash = 17
        hash = 31 * hash + watchHistory.size
        for (i in 0 until minOf(5, watchHistory.size)) {
            hash = 31 * hash + watchHistory[i].item.uniqueKey.hashCode()
        }
        hash = 31 * hash + watchlist.size
        for (i in 0 until minOf(5, watchlist.size)) {
            hash = 31 * hash + watchlist[i].uniqueKey.hashCode()
        }
        hash = 31 * hash + downloads.size
        hash = 31 * hash + recentSearches.take(5).hashCode()
        return hash
    }
}
