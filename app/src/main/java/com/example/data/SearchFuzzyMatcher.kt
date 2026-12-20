package com.example.data

import kotlin.math.max
import kotlin.math.min

/**
 * Generates typo-tolerant fallback queries and ranks TMDB candidates
 * using normalized Levenshtein distance, bigram overlap, and token prefix matching.
 */
object SearchFuzzyMatcher {

    private val fillerWords = setOf(
        "movie", "movies", "film", "films", "series", "show", "shows", "tv",
        "season", "ep", "episode", "full", "hd", "4k", "watch", "online",
        "free", "download", "hindi", "bangla", "bengali", "english",
        "dubbed", "sub", "subtitle", "subtitles", "the", "a", "an",
    )

    private val compoundSuffixes = listOf(
        "man", "woman", "boy", "girl", "pool", "wars", "land", "world",
        "house", "club", "game", "games", "ring", "rings", "book", "dark",
        "night", "day", "time", "life", "love", "dead", "star", "black",
    )

    fun normalizeQuery(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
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

        // Collapse doubled/tripled letters: "avengerrrs" -> "avengers", "jokker" -> "joker"
        val collapsed = collapseRepeatedLetters(stripped)
        if (collapsed != stripped) addCandidate(collapsed)

        // Split joined compound words: "spiderman" -> "spider man"
        val tokens = stripped.split(" ").filter { it.length >= 2 }
        for (token in tokens) {
            for (suffix in compoundSuffixes) {
                if (token.length > suffix.length + 2 && token.endsWith(suffix)) {
                    val split = token.removeSuffix(suffix) + " " + suffix
                    addCandidate(stripped.replace(token, split))
                }
            }
        }

        // Common phonetic / spelling substitutions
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

        // Individual meaningful tokens (longest first so rare title words match better)
        tokens.filter { it.length >= 3 }
            .sortedByDescending { it.length }
            .forEach { token ->
                addCandidate(token)
                val collapsedTok = collapseRepeatedLetters(token)
                if (collapsedTok.length >= 3) addCandidate(collapsedTok)
            }

        // Prefix fallbacks so TMDB matches misspelled suffixes ("interstelar" -> "interst", "deadpol" -> "deadp")
        val primaryWord = tokens.maxByOrNull { it.length } ?: stripped
        if (primaryWord.length >= 5) {
            addCandidate(primaryWord.take(max(4, (primaryWord.length * 0.65).toInt())))
            addCandidate(primaryWord.take(4))
        } else if (primaryWord.length == 4) {
            addCandidate(primaryWord.take(3))
        }

        // Suffix fallback if typo is at the beginning ("bbatman" / "xdeadpool" -> "deadpool")
        if (primaryWord.length >= 6) {
            addCandidate(primaryWord.drop(2))
        }

        return candidates.toList().take(8)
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

        // Overall edit similarity
        val fullEdit = similarity(qNoSpace, tNoSpace)
        val bigramSim = diceSimilarity(qNoSpace, tNoSpace)

        // Compare collapsed consonant/letter skeletons for vowel typos ("strangr thngs" vs "stranger things")
        val skeletonSim = similarity(consonantSkeleton(qNoSpace), consonantSkeleton(tNoSpace))

        // Best token-level match so partial or multi-word queries rank accurately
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
