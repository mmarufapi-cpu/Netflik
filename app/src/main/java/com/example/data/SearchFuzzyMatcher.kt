package com.example.data

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Structured search intent parsed from a user's natural query
 * (e.g., "horror movie", "hindi thriller series 2024", "korean zombie drama").
 */
data class SearchIntent(
    val rawQuery: String,
    val normalizedQuery: String,
    val cleanedQuery: String,
    val mediaTypeFilter: String?, // "movie", "tv", or null
    val movieGenreIds: List<Int>,
    val tvGenreIds: List<Int>,
    val genreLabels: List<String>,
    val languageCode: String?,
    val languageLabel: String?,
    val year: Int?,
) {
    val hasDiscoveryFilters: Boolean
        get() = movieGenreIds.isNotEmpty() || tvGenreIds.isNotEmpty() ||
            languageCode != null || year != null

    val isPureDiscoveryQuery: Boolean
        get() = hasDiscoveryFilters && (cleanedQuery.isBlank() || mediaTypeFilter != null && cleanedQuery.length <= 2)

    val summaryLabel: String?
        get() {
            val parts = buildList {
                languageLabel?.let(::add)
                genreLabels.take(2).forEach(::add)
                year?.toString()?.let(::add)
                when (mediaTypeFilter) {
                    "movie" -> add("Movies")
                    "tv" -> add("Series")
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
}

private data class GenreAlias(
    val label: String,
    val movieIds: List<Int>,
    val tvIds: List<Int>,
)

/**
 * Smart search query parser, typo-tolerant fallback generator, and
 * metadata-aware multi-signal ranker (title + overview + genre + language + year + popularity).
 */
object SearchFuzzyMatcher {

    private val movieTypeWords = setOf("movie", "movies", "film", "films", "cinema", "flick", "flicks", "bollywood", "hollywood", "tollywood", "kollywood")
    private val tvTypeWords = setOf("series", "show", "shows", "tv", "webseries", "drama", "dramas", "kdrama", "season", "episode", "ep", "episodes", "sitcom")

    private val fillerWords = setOf(
        "movie", "movies", "film", "films", "cinema", "flick", "flicks",
        "series", "show", "shows", "tv", "webseries", "season", "ep", "episode", "episodes",
        "full", "hd", "4k", "watch", "online", "free", "download", "new", "latest",
        "best", "top", "popular", "good", "hit", "superhit", "latest", "trending",
        "dubbed", "sub", "subtitle", "subtitles", "in", "of", "for", "with", "about",
        "the", "a", "an", "and", "or", "all", "list", "please", "me", "find",
        "bollywood", "hollywood", "tollywood", "kollywood", "kdrama", "cdrama",
    )

    private val languageAliases: Map<String, Pair<String, String>> = mapOf(
        "hindi" to ("hi" to "Hindi"),
        "bollywood" to ("hi" to "Hindi"),
        "bangla" to ("bn" to "Bangla"),
        "bengali" to ("bn" to "Bangla"),
        "tollywood" to ("bn" to "Bangla"),
        "english" to ("en" to "English"),
        "hollywood" to ("en" to "English"),
        "tamil" to ("ta" to "Tamil"),
        "kollywood" to ("ta" to "Tamil"),
        "telugu" to ("te" to "Telugu"),
        "malayalam" to ("ml" to "Malayalam"),
        "kannada" to ("kn" to "Kannada"),
        "urdu" to ("ur" to "Urdu"),
        "korean" to ("ko" to "Korean"),
        "kdrama" to ("ko" to "Korean"),
        "japanese" to ("ja" to "Japanese"),
        "anime" to ("ja" to "Japanese"),
        "chinese" to ("zh" to "Chinese"),
        "mandarin" to ("zh" to "Chinese"),
        "cdrama" to ("zh" to "Chinese"),
        "spanish" to ("es" to "Spanish"),
        "french" to ("fr" to "French"),
        "german" to ("de" to "German"),
        "italian" to ("it" to "Italian"),
        "turkish" to ("tr" to "Turkish"),
        "arabic" to ("ar" to "Arabic"),
        "thai" to ("th" to "Thai"),
        "russian" to ("ru" to "Russian"),
        "portuguese" to ("pt" to "Portuguese"),
        "indonesian" to ("id" to "Indonesian"),
        "persian" to ("fa" to "Persian"),
        "iranian" to ("fa" to "Persian"),
    )

    private val genreAliases: Map<String, GenreAlias> = mapOf(
        "horror" to GenreAlias("Horror", listOf(27), listOf(9648, 27)),
        "scary" to GenreAlias("Horror", listOf(27), listOf(9648)),
        "ghost" to GenreAlias("Horror", listOf(27), listOf(9648)),
        "zombie" to GenreAlias("Horror", listOf(27), listOf(10765, 9648)),
        "action" to GenreAlias("Action", listOf(28), listOf(10759)),
        "fight" to GenreAlias("Action", listOf(28), listOf(10759)),
        "adventure" to GenreAlias("Adventure", listOf(12), listOf(10759)),
        "comedy" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "funny" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "sitcom" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "drama" to GenreAlias("Drama", listOf(18), listOf(18)),
        "emotional" to GenreAlias("Drama", listOf(18), listOf(18)),
        "thriller" to GenreAlias("Thriller", listOf(53), listOf(9648, 80)),
        "suspense" to GenreAlias("Thriller", listOf(53), listOf(9648)),
        "mystery" to GenreAlias("Mystery", listOf(9648), listOf(9648)),
        "crime" to GenreAlias("Crime", listOf(80), listOf(80)),
        "detective" to GenreAlias("Crime", listOf(80, 9648), listOf(80, 9648)),
        "mafia" to GenreAlias("Crime", listOf(80), listOf(80)),
        "gangster" to GenreAlias("Crime", listOf(80), listOf(80)),
        "scifi" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "science" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "space" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "alien" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "robot" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "romance" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "romantic" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "love" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "animation" to GenreAlias("Animation", listOf(16), listOf(16)),
        "animated" to GenreAlias("Animation", listOf(16), listOf(16)),
        "cartoon" to GenreAlias("Animation", listOf(16), listOf(16, 10762)),
        "anime" to GenreAlias("Anime", listOf(16), listOf(16)),
        "family" to GenreAlias("Family", listOf(10751), listOf(10751)),
        "kids" to GenreAlias("Kids", listOf(10751, 16), listOf(10762, 16)),
        "fantasy" to GenreAlias("Fantasy", listOf(14), listOf(10765)),
        "magic" to GenreAlias("Fantasy", listOf(14), listOf(10765)),
        "documentary" to GenreAlias("Documentary", listOf(99), listOf(99)),
        "history" to GenreAlias("History", listOf(36), listOf(10768, 99)),
        "historical" to GenreAlias("History", listOf(36), listOf(10768)),
        "war" to GenreAlias("War", listOf(10752), listOf(10768)),
        "western" to GenreAlias("Western", listOf(37), listOf(37)),
        "music" to GenreAlias("Music", listOf(10402), listOf(10402)),
        "musical" to GenreAlias("Music", listOf(10402), listOf(10402)),
        "biopic" to GenreAlias("Drama", listOf(18, 36), listOf(18)),
    )

    private val compoundSuffixes = listOf(
        "man", "woman", "boy", "girl", "pool", "wars", "land", "world",
        "house", "club", "game", "games", "ring", "rings", "book", "dark",
        "night", "day", "time", "life", "love", "dead", "star", "black",
    )

    fun normalizeQuery(raw: String): String {
        return raw.lowercase()
            .replace("sci-fi", "scifi")
            .replace("sci fi", "scifi")
            .replace("k-drama", "kdrama")
            .replace("k drama", "kdrama")
            .replace("c-drama", "cdrama")
            .replace("web series", "webseries")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Parses genre, language, year, media-type intent, and cleaned keyword terms from a raw search string.
     */
    fun parseIntent(rawQuery: String): SearchIntent {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isBlank()) {
            return SearchIntent(
                rawQuery = rawQuery,
                normalizedQuery = "",
                cleanedQuery = "",
                mediaTypeFilter = null,
                movieGenreIds = emptyList(),
                tvGenreIds = emptyList(),
                genreLabels = emptyList(),
                languageCode = null,
                languageLabel = null,
                year = null,
            )
        }

        val tokens = normalized.split(" ").filter { it.isNotBlank() }

        var hasMovie = false
        var hasTv = false
        var languageCode: String? = null
        var languageLabel: String? = null
        var year: Int? = null
        val movieGenres = LinkedHashSet<Int>()
        val tvGenres = LinkedHashSet<Int>()
        val genreLabels = LinkedHashSet<String>()
        val remainingTokens = mutableListOf<String>()

        for (tok in tokens) {
            var consumed = false

            if (tok.matches(Regex("^(19[5-9]\\d|20[0-3]\\d)$"))) {
                year = tok.toIntOrNull()
                consumed = true
            }

            if (tok in movieTypeWords) {
                hasMovie = true
                consumed = true
            } else if (tok in tvTypeWords) {
                hasTv = true
                consumed = true
            }

            languageAliases[tok]?.let { (code, label) ->
                if (languageCode == null) {
                    languageCode = code
                    languageLabel = label
                }
                consumed = true
            }

            genreAliases[tok]?.let { alias ->
                movieGenres.addAll(alias.movieIds)
                tvGenres.addAll(alias.tvIds)
                genreLabels.add(alias.label)
                consumed = true
            }

            if (tok in fillerWords) {
                consumed = true
            }

            if (!consumed) {
                remainingTokens.add(tok)
            }
        }

        val mediaTypeFilter = when {
            hasMovie && !hasTv -> "movie"
            hasTv && !hasMovie -> "tv"
            else -> null
        }

        val cleaned = remainingTokens.joinToString(" ").trim()
        return SearchIntent(
            rawQuery = rawQuery,
            normalizedQuery = normalized,
            cleanedQuery = cleaned,
            mediaTypeFilter = mediaTypeFilter,
            movieGenreIds = movieGenres.toList(),
            tvGenreIds = tvGenres.toList(),
            genreLabels = genreLabels.toList(),
            languageCode = languageCode,
            languageLabel = languageLabel,
            year = year,
        )
    }

    fun stripFillerWords(normalized: String): String {
        val tokens = normalized.split(" ").filter { it.isNotBlank() }
        val filtered = tokens.filterNot { it in fillerWords }
        return if (filtered.isNotEmpty()) filtered.joinToString(" ") else normalized
    }

    fun collapseRepeatedLetters(input: String): String {
        return input.replace(Regex("(.)\\1{2,}"), "$1$1")
            .replace(Regex("(.)\\1"), "$1")
    }

    /**
     * Generates a prioritized, deduplicated list of fallback TMDB search queries
     * to recover from typos, missing vowels, extra letters, or joined words.
     */
    fun buildFallbackQueries(rawQuery: String): List<String> {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isBlank()) return emptyList()

        val stripped = stripFillerWords(normalized)
        val candidates = LinkedHashSet<String>()

        fun addCandidate(q: String) {
            val clean = q.trim()
            if (clean.length >= 2 && clean != normalized && clean != rawQuery.trim().lowercase()) {
                candidates.add(clean)
            }
        }

        if (stripped != normalized) addCandidate(stripped)

        val collapsed = collapseRepeatedLetters(stripped)
        if (collapsed != stripped) addCandidate(collapsed)

        val tokens = stripped.split(" ").filter { it.length >= 2 }
        for (token in tokens) {
            for (suffix in compoundSuffixes) {
                if (token.length > suffix.length + 2 && token.endsWith(suffix)) {
                    val split = token.removeSuffix(suffix) + " " + suffix
                    addCandidate(stripped.replace(token, split))
                }
            }
        }

        val phoneticVariants = listOf(
            stripped.replace("ph", "f"),
            stripped.replace("ck", "k"),
            stripped.replace("ee", "i"),
            stripped.replace("oo", "u"),
            stripped.replace("z", "s"),
            stripped.replace("y", "i"),
            stripped.replace("k", "c"),
            stripped.replace("a", "e"),
            stripped.replace("e", "a"),
        )
        phoneticVariants.forEach { addCandidate(it) }

        tokens.filter { it.length >= 3 }
            .sortedByDescending { it.length }
            .forEach { token ->
                addCandidate(token)
                val collapsedTok = collapseRepeatedLetters(token)
                if (collapsedTok.length >= 3) addCandidate(collapsedTok)
            }

        val primaryWord = tokens.maxByOrNull { it.length } ?: stripped
        if (primaryWord.length >= 5) {
            addCandidate(primaryWord.take(max(4, (primaryWord.length * 0.65).toInt())))
            addCandidate(primaryWord.take(4))
        } else if (primaryWord.length == 4) {
            addCandidate(primaryWord.take(3))
        }

        if (primaryWord.length >= 6) {
            addCandidate(primaryWord.drop(2))
        }

        return candidates.toList().take(8)
    }

    /**
     * Multi-signal ranking score combining title similarity, metadata alignment
     * (overview tokens, genres, language, year, media type), and authority/popularity.
     */
    fun scoreMetadataMatch(
        intent: SearchIntent,
        item: MediaItem,
        isFromPersonCredit: Boolean = false,
        isFromDiscovery: Boolean = false,
    ): Double {
        val queryForTitle = intent.cleanedQuery.ifBlank { intent.normalizedQuery }
        val titleScore = if (queryForTitle.isNotBlank()) scoreMatch(queryForTitle, item.title) else 0.0

        // Overview metadata keyword bonus
        var overviewScore = 0.0
        if (item.overview.isNotBlank() && queryForTitle.length >= 3) {
            val overviewNorm = normalizeQuery(item.overview)
            val qTokens = queryForTitle.split(" ").filter { it.length >= 3 }
            if (qTokens.isNotEmpty()) {
                val matched = qTokens.count { overviewNorm.contains(it) }
                overviewScore = (matched.toDouble() / qTokens.size.toDouble()) * 0.35
            }
        }

        // Metadata filter alignment bonus
        var metaBonus = 0.0
        if (intent.mediaTypeFilter != null && item.mediaType == intent.mediaTypeFilter) {
            metaBonus += 0.22
        }
        if (intent.languageCode != null && item.originalLanguage.equals(intent.languageCode, ignoreCase = true)) {
            metaBonus += 0.28
        }
        if (intent.year != null && item.year == intent.year.toString()) {
            metaBonus += 0.24
        }
        val wantedGenres = if (item.isMovie) intent.movieGenreIds else intent.tvGenreIds
        if (wantedGenres.isNotEmpty() && item.genreIds.any { it in wantedGenres }) {
            metaBonus += 0.32
        }
        if (isFromPersonCredit) {
            metaBonus += 0.38
        }
        if (isFromDiscovery && intent.hasDiscoveryFilters) {
            metaBonus += 0.25
        }

        // Popularity & rating authority tie-breaker (like major streaming apps)
        val popularityBoost = (ln(item.popularity.coerceAtLeast(1.0)) * 0.045).coerceAtMost(0.28)
        val voteBoost = (ln((item.voteCount + 1).toDouble()) * 0.032).coerceAtMost(0.24)
        val ratingBoost = (item.voteAverage / 10.0) * 0.08

        return titleScore + overviewScore + metaBonus + popularityBoost + voteBoost + ratingBoost
    }

    /**
     * Scores how well a media title matches a user's query in [0.0, 1.0].
     */
    fun scoreMatch(rawQuery: String, title: String): Double {
        val q = stripFillerWords(normalizeQuery(rawQuery))
        val t = normalizeQuery(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        if (t == q) return 1.0
        if (t.startsWith(q)) return 0.95
        if (t.contains(q)) return 0.88

        val qNoSpace = q.replace(" ", "")
        val tNoSpace = t.replace(" ", "")
        if (tNoSpace == qNoSpace) return 0.96
        if (tNoSpace.contains(qNoSpace)) return 0.84

        val fullEdit = similarity(qNoSpace, tNoSpace)
        val bigramSim = diceSimilarity(qNoSpace, tNoSpace)
        val skeletonSim = similarity(consonantSkeleton(qNoSpace), consonantSkeleton(tNoSpace))

        val qTokens = q.split(" ").filter { it.length >= 2 }
        val tTokens = t.split(" ").filter { it.length >= 2 }
        val tokenScore = if (qTokens.isNotEmpty() && tTokens.isNotEmpty()) {
            qTokens.map { qt ->
                tTokens.maxOf { tt ->
                    when {
                        tt == qt -> 1.0
                        tt.startsWith(qt) || qt.startsWith(tt) -> 0.85
                        else -> max(
                            similarity(qt, tt),
                            similarity(consonantSkeleton(qt), consonantSkeleton(tt)) * 0.92,
                        )
                    }
                }
            }.average()
        } else {
            0.0
        }

        return maxOf(
            fullEdit * 0.95,
            tokenScore * 0.93,
            (bigramSim * 0.55 + skeletonSim * 0.45) * 0.90,
        ).coerceIn(0.0, 1.0)
    }

    private fun consonantSkeleton(s: String): String {
        val noVowels = s.replace(Regex("[aeiouy]"), "")
        return collapseRepeatedLetters(noVowels.ifEmpty { s })
    }

    private fun diceSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) {
            return if (a == b) 1.0 else 0.0
        }
        val aBigrams = HashMap<String, Int>()
        for (i in 0 until a.length - 1) {
            val bg = a.substring(i, i + 2)
            aBigrams[bg] = (aBigrams[bg] ?: 0) + 1
        }
        var overlap = 0
        for (i in 0 until b.length - 1) {
            val bg = b.substring(i, i + 2)
            val count = aBigrams[bg] ?: 0
            if (count > 0) {
                overlap++
                aBigrams[bg] = count - 1
            }
        }
        return (2.0 * overlap) / ((a.length - 1) + (b.length - 1))
    }

    private fun similarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = min(
                    min(curr[j] + 1, prev[j + 1] + 1),
                    prev[j] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
