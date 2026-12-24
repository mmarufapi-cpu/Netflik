package com.example.data

import kotlin.math.abs
import kotlin.math.min

/**
 * Lightweight, zero-server on-device search ranker modeled after Meilisearch's
 * bucketed ranking rule cascade (`ranking_rules.rs`):
 *
 *   Words → Typo → Proximity → AttributeRank → WordPosition → Exactness → Sort
 *
 * Designed for low-RAM / older Android devices:
 * - Zero network or background daemon overhead.
 * - Full Unicode normalization (`\p{L}\p{N}`) so Bengali, Hindi, Arabic, CJK & Latin work cleanly.
 * - Bounded LRU cache for tokenized queries to minimize allocations while typing.
 * - Early-exit typo checks with capped edit distance (0 for short tokens, 1 for 4–7 chars, 2 for 8+).
 */
object BucketedSearchRanker {

    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private const val MAX_CACHE_ENTRIES = 48

    private val queryCacheLock = Any()
    private val queryCache = object : LinkedHashMap<String, ParsedQuery>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ParsedQuery>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    data class ParsedQuery(
        val normalized: String,
        val compact: String,
        val tokens: List<String>,
    )

    /**
     * Indexed searchable document representing up to three attribute priority tiers:
     * - Rank 0: primary (title / channel name)
     * - Rank 1: secondary (country, language, category, genres, year)
     * - Rank 2: tertiary (overview, metadata, quality labels)
     */
    data class SearchDocument<T>(
        val item: T,
        val primaryNorm: String,
        val primaryCompact: String,
        val primaryTokens: List<String>,
        val secondaryTokens: List<String>,
        val tertiaryTokens: List<String>,
        val sortScore: Double = 0.0,
    )

    data class BucketScore(
        val matchedWords: Int,      // Higher is better (Words rule)
        val totalTypos: Int,        // Lower is better (Typo rule)
        val proximity: Int,         // Lower is better (Proximity rule)
        val attributeRank: Int,     // Lower is better (AttributeRank rule: 0, 1, 2)
        val wordPosition: Int,      // Lower is better (WordPosition rule)
        val exactness: Int,         // Higher is better (Exactness rule)
        val sortScore: Double,      // Higher is better (Sort tie-breaker rule)
    ) : Comparable<BucketScore> {
        override fun compareTo(other: BucketScore): Int {
            other.matchedWords.compareTo(matchedWords).takeIf { it != 0 }?.let { return it }
            totalTypos.compareTo(other.totalTypos).takeIf { it != 0 }?.let { return it }
            proximity.compareTo(other.proximity).takeIf { it != 0 }?.let { return it }
            attributeRank.compareTo(other.attributeRank).takeIf { it != 0 }?.let { return it }
            wordPosition.compareTo(other.wordPosition).takeIf { it != 0 }?.let { return it }
            other.exactness.compareTo(exactness).takeIf { it != 0 }?.let { return it }
            return other.sortScore.compareTo(sortScore)
        }
    }

    fun normalize(raw: String): String =
        raw.lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    fun parseQuery(raw: String, dropStopWords: Set<String> = emptySet()): ParsedQuery {
        val cacheKey = if (dropStopWords.isEmpty()) {
            raw
        } else {
            "$raw#${dropStopWords.sorted().joinToString(",")}"
        }
        synchronized(queryCacheLock) {
            queryCache[cacheKey]?.let { return it }
        }
        val norm = normalize(raw)
        val split = if (norm.isEmpty()) emptyList() else norm.split(' ').filter { it.isNotBlank() }
        val filtered = if (dropStopWords.isEmpty()) {
            split
        } else {
            split.filter { it !in dropStopWords }.ifEmpty { split }
        }
        val parsed = ParsedQuery(
            normalized = norm,
            compact = norm.replace(" ", ""),
            tokens = filtered.distinct(),
        )
        synchronized(queryCacheLock) {
            queryCache[cacheKey] = parsed
        }
        return parsed
    }

    /**
     * Ranks pre-built documents using the 7-stage Meilisearch bucket cascade.
     * If [requireAllWords] is true, documents missing any query token are excluded.
     * Optionally accepts [aliasProvider] to expand short codes (e.g., "bd" -> "bangladesh").
     */
    fun <T> rank(
        documents: List<SearchDocument<T>>,
        rawQuery: String,
        requireAllWords: Boolean = false,
        dropStopWords: Set<String> = emptySet(),
        aliasProvider: ((String) -> List<String>)? = null,
        maxCandidates: Int = documents.size,
    ): List<T> = rankMapped(
        items = documents,
        docSelector = { it },
        itemSelector = { it.item },
        rawQuery = rawQuery,
        requireAllWords = requireAllWords,
        dropStopWords = dropStopWords,
        aliasProvider = aliasProvider,
        maxCandidates = maxCandidates,
    )

    /**
     * Zero-copy ranking overload that avoids allocating an intermediate List<SearchDocument<T>>
     * on every keystroke for large collections (e.g., 10,000+ Live TV channels).
     */
    fun <I, T> rankMapped(
        items: List<I>,
        docSelector: (I) -> SearchDocument<T>,
        itemSelector: (I) -> T,
        rawQuery: String,
        requireAllWords: Boolean = false,
        dropStopWords: Set<String> = emptySet(),
        aliasProvider: ((String) -> List<String>)? = null,
        maxCandidates: Int = items.size,
    ): List<T> {
        val query = parseQuery(rawQuery, dropStopWords)
        if (query.normalized.isEmpty()) {
            return items.map(itemSelector)
        }
        val scanLimit = maxCandidates.coerceIn(1, items.size.coerceAtLeast(1))
        val results = ArrayList<Pair<T, BucketScore>>(min(scanLimit, 64))

        for (i in 0 until scanLimit) {
            val entry = items[i]
            val doc = docSelector(entry)
            val score = scoreDocument(doc, query, requireAllWords, aliasProvider) ?: continue
            results.add(itemSelector(entry) to score)
        }

        if (results.size <= 1) return results.map { it.first }
        results.sortWith(compareBy { it.second })
        return results.map { it.first }
    }

    /**
     * Convenience helper for ranking TMDB [MediaItem] search results on-device.
     */
    fun rankMediaItems(
        items: List<MediaItem>,
        rawQuery: String,
        maxCandidates: Int = 120,
    ): List<MediaItem> {
        if (items.size <= 1 || rawQuery.isBlank()) return items
        val docs = items.take(maxCandidates).map { item ->
            val primaryNorm = normalize(item.title)
            val secondaryNorm = normalize("${item.year} ${item.originalLanguage.orEmpty()} ${if (item.isMovie) "movie" else "tv series"}")
            val tertiaryNorm = normalize(item.overview)
            val sortScore = item.popularity * 0.45 + item.voteAverage * 8.0 + min(item.voteCount, 5000) * 0.01
            SearchDocument(
                item = item,
                primaryNorm = primaryNorm,
                primaryCompact = primaryNorm.replace(" ", ""),
                primaryTokens = splitTokens(primaryNorm),
                secondaryTokens = splitTokens(secondaryNorm),
                tertiaryTokens = splitTokens(tertiaryNorm),
                sortScore = sortScore,
            )
        }
        val ranked = rank(
            documents = docs,
            rawQuery = rawQuery,
            requireAllWords = false,
            maxCandidates = maxCandidates,
        )
        // Preserve any tail items beyond maxCandidates without losing them
        if (items.size > maxCandidates) {
            val seen = ranked.mapTo(HashSet(ranked.size)) { it.uniqueKey }
            val out = ArrayList<MediaItem>(items.size)
            out.addAll(ranked)
            for (i in maxCandidates until items.size) {
                val item = items[i]
                if (seen.add(item.uniqueKey)) out.add(item)
            }
            return out
        }
        return ranked
    }

    fun scoreDocument(
        doc: SearchDocument<*>,
        query: ParsedQuery,
        requireAllWords: Boolean = false,
        aliasProvider: ((String) -> List<String>)? = null,
    ): BucketScore? {
        if (query.tokens.isEmpty()) return null

        var matchedWords = 0
        var totalTypos = 0
        var bestAttrRank = Int.MAX_VALUE
        var bestWordPos = Int.MAX_VALUE
        var exactMatches = 0
        val matchedPositions = IntArray(query.tokens.size)
        var posCount = 0

        for (qTok in query.tokens) {
            val aliases = aliasProvider?.invoke(qTok).orEmpty()
            val match = findBestTokenMatch(doc, qTok, aliases)
            if (match == null) {
                if (requireAllWords) return null
                continue
            }
            matchedWords++
            totalTypos += match.typos
            if (match.attributeRank < bestAttrRank) bestAttrRank = match.attributeRank
            if (match.wordPosition < bestWordPos) bestWordPos = match.wordPosition
            if (match.exact) exactMatches++
            if (posCount < matchedPositions.size) {
                matchedPositions[posCount++] = match.attributeRank * 64 + match.wordPosition
            }
        }

        if (matchedWords == 0) {
            // Fallback: compact substring check for spaceless titles (e.g. "starplus" vs "Star Plus")
            if (query.compact.length >= 2 && doc.primaryCompact.contains(query.compact)) {
                val isExact = doc.primaryCompact == query.compact
                val isPrefix = doc.primaryCompact.startsWith(query.compact)
                return BucketScore(
                    matchedWords = query.tokens.size,
                    totalTypos = 0,
                    proximity = 0,
                    attributeRank = 0,
                    wordPosition = doc.primaryCompact.indexOf(query.compact).coerceAtLeast(0),
                    exactness = when {
                        isExact -> 5
                        isPrefix -> 4
                        else -> 2
                    },
                    sortScore = doc.sortScore,
                )
            }
            return null
        }

        val proximity = computeProximity(matchedPositions, posCount)
        val exactness = exactMatches + when {
            doc.primaryNorm == query.normalized || doc.primaryCompact == query.compact -> 5
            doc.primaryNorm.startsWith(query.normalized) || doc.primaryCompact.startsWith(query.compact) -> 3
            doc.primaryNorm.contains(query.normalized) || doc.primaryCompact.contains(query.compact) -> 2
            else -> 0
        }

        return BucketScore(
            matchedWords = matchedWords,
            totalTypos = totalTypos,
            proximity = proximity,
            attributeRank = if (bestAttrRank == Int.MAX_VALUE) 3 else bestAttrRank,
            wordPosition = if (bestWordPos == Int.MAX_VALUE) 999 else bestWordPos,
            exactness = exactness,
            sortScore = doc.sortScore,
        )
    }

    private data class TokenMatch(
        val attributeRank: Int,
        val wordPosition: Int,
        val typos: Int,
        val exact: Boolean,
        val matchQuality: Int, // 3 = exact, 2 = prefix, 1 = alias/substring, 0 = typo
    )

    private fun isBetterMatch(candidate: TokenMatch, current: TokenMatch?): Boolean {
        if (current == null) return true
        if (candidate.typos != current.typos) return candidate.typos < current.typos
        if (candidate.matchQuality != current.matchQuality) return candidate.matchQuality > current.matchQuality
        return candidate.wordPosition < current.wordPosition
    }

    private fun findBestTokenMatch(
        doc: SearchDocument<*>,
        token: String,
        aliases: List<String>,
    ): TokenMatch? {
        val maxTypos = maxAllowedTypos(token.length)

        // Check tiers in AttributeRank order (0 -> 1 -> 2), short-circuiting on exact match in tier 0
        var best: TokenMatch? = null

        val tier0 = scanTokenTier(doc.primaryTokens, token, aliases, attributeRank = 0, maxTypos = maxTypos)
        if (tier0 != null) {
            if (tier0.exact && tier0.typos == 0) return tier0
            best = tier0
        }

        val tier1 = scanTokenTier(doc.secondaryTokens, token, aliases, attributeRank = 1, maxTypos = maxTypos)
        if (tier1 != null && (best == null || tier1.typos < best.typos)) {
            best = tier1
            if (tier1.exact && tier1.typos == 0 && doc.primaryTokens.isEmpty()) return tier1
        }

        if (best == null || best.typos > 0) {
            val tier2 = scanTokenTier(doc.tertiaryTokens, token, aliases, attributeRank = 2, maxTypos = maxTypos)
            if (tier2 != null && (best == null || tier2.typos < best.typos)) {
                best = tier2
            }
        }
        return best
    }

    private fun scanTokenTier(
        hayTokens: List<String>,
        queryToken: String,
        aliases: List<String>,
        attributeRank: Int,
        maxTypos: Int,
    ): TokenMatch? {
        var best: TokenMatch? = null
        for (idx in hayTokens.indices) {
            val candidate = hayTokens[idx]
            if (candidate == queryToken) {
                return TokenMatch(attributeRank, idx, typos = 0, exact = true, matchQuality = 3)
            }
            if (candidate.startsWith(queryToken)) {
                val match = TokenMatch(attributeRank, idx, typos = 0, exact = false, matchQuality = 2)
                if (isBetterMatch(match, best)) best = match
                continue
            }
            if (queryToken.length >= 3 && candidate.contains(queryToken)) {
                val match = TokenMatch(attributeRank, idx, typos = 0, exact = false, matchQuality = 1)
                if (isBetterMatch(match, best)) best = match
                continue
            }
            if (aliases.isNotEmpty() && aliases.any { al -> candidate == al || candidate.startsWith(al) || (al.length >= 4 && candidate.contains(al)) }) {
                val match = TokenMatch(attributeRank, idx, typos = 0, exact = false, matchQuality = 1)
                if (isBetterMatch(match, best)) best = match
                continue
            }
            if (maxTypos > 0 && best?.typos != 0) {
                val dist = damerauDistanceCapped(queryToken, candidate, maxTypos)
                if (dist <= maxTypos) {
                    val match = TokenMatch(attributeRank, idx, typos = dist, exact = false, matchQuality = 0)
                    if (isBetterMatch(match, best)) best = match
                }
            }
        }
        return best
    }

    private fun maxAllowedTypos(length: Int): Int = when {
        length < 4 -> 0
        length <= 7 -> 1
        else -> 2
    }

    private fun computeProximity(positions: IntArray, count: Int): Int {
        if (count <= 1) return 0
        // Simple insertion sort for tiny arrays (avoids boxing allocations)
        for (i in 1 until count) {
            val key = positions[i]
            var j = i - 1
            while (j >= 0 && positions[j] > key) {
                positions[j + 1] = positions[j]
                j--
            }
            positions[j + 1] = key
        }
        var sum = 0
        for (i in 1 until count) {
            val gap = (positions[i] - positions[i - 1] - 1).coerceIn(0, 7)
            sum += gap
        }
        return sum
    }

    private fun splitTokens(normalized: String): List<String> =
        if (normalized.isEmpty()) emptyList() else normalized.split(' ').filter { it.isNotBlank() }

    /**
     * Allocation-light Damerau-Levenshtein distance returning [maxDistance + 1] immediately
     * when the distance exceeds [maxDistance].
     */
    fun damerauDistanceCapped(a: String, b: String, maxDistance: Int): Int {
        val lenA = a.length
        val lenB = b.length
        if (abs(lenA - lenB) > maxDistance) return maxDistance + 1
        if (a == b) return 0

        if (maxDistance == 1) {
            return if (isWithinOneEdit(a, b)) 1 else 2
        }

        // Fast bounded 3-row DP for maxDistance == 2
        var prevPrev = IntArray(lenB + 1)
        var prev = IntArray(lenB + 1) { it }
        var curr = IntArray(lenB + 1)

        for (i in 1..lenA) {
            curr[0] = i
            var rowMin = i
            val ca = a[i - 1]
            for (j in 1..lenB) {
                val cost = if (ca == b[j - 1]) 0 else 1
                var value = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, prevPrev[j - 2] + 1)
                }
                curr[j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[lenB]
    }

    private fun isWithinOneEdit(a: String, b: String): Boolean {
        val lenA = a.length
        val lenB = b.length
        if (abs(lenA - lenB) > 1) return false
        var mismatches = 0
        var i = 0
        var j = 0
        while (i < lenA && j < lenB) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                mismatches++
                if (mismatches > 1) return false
                when {
                    lenA == lenB -> {
                        if (i + 1 < lenA && a[i] == b[j + 1] && a[i + 1] == b[j]) {
                            i += 2
                            j += 2
                        } else {
                            i++
                            j++
                        }
                    }
                    lenA > lenB -> i++
                    else -> j++
                }
            }
        }
        return mismatches + (lenA - i) + (lenB - j) <= 1
    }
}
