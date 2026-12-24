package com.example

import com.example.data.BucketedSearchRanker
import com.example.data.MediaItem
import com.example.data.RecommendationEngine
import com.example.data.WatchHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AlgorithmsVerificationTest {

    private fun movie(
        id: Int,
        title: String,
        mediaType: String = "movie",
        genres: List<Int> = emptyList(),
        overview: String = "",
        releaseDate: String = "2025-06-01",
        voteAverage: Double = 7.5,
        voteCount: Int = 500,
        popularity: Double = 50.0,
        lang: String = "en",
    ) = MediaItem(
        id = id,
        mediaType = mediaType,
        title = title,
        overview = overview,
        posterPath = "/p.jpg",
        backdropPath = "/b.jpg",
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        voteCount = voteCount,
        genreIds = genres,
        originalLanguage = lang,
        popularity = popularity,
    )

    // ---------------------------------------------------------
    // Meilisearch-style BucketedSearchRanker tests
    // ---------------------------------------------------------

    @Test
    fun searchRanker_typoTolerance_matchesWonderWomanFromPdfExample() {
        val items = listOf(
            movie(1, "The Matrix"),
            movie(2, "Wonder Woman"),
            movie(3, "Women in Black"),
        )
        val ranked = BucketedSearchRanker.rankMediaItems(items, "wondre woman")
        assertEquals("Wonder Woman", ranked.first().title)
    }

    @Test
    fun searchRanker_bucketCascade_exactTitleBeatsTypoAndSecondary() {
        val items = listOf(
            movie(1, "Random Film", overview = "wonder woman appears in this film"),
            movie(2, "Wondre Woman"), // 1 typo in title
            movie(3, "Wonder Woman"), // 0 typos, exact title
        )
        val ranked = BucketedSearchRanker.rankMediaItems(items, "wonder woman")
        // Exact Meilisearch cascade (Words -> Typo -> Proximity -> AttributeRank):
        // "Wonder Woman" (0 typos, attr 0) > "Random Film" (0 typos, attr 2) > "Wondre Woman" (1 typo, attr 0)
        assertEquals(listOf("Wonder Woman", "Random Film", "Wondre Woman"), ranked.map { it.title })
    }

    @Test
    fun searchRanker_prefixBeatsMidWordSubstringInSameTier() {
        val docs = listOf(
            BucketedSearchRanker.SearchDocument(
                item = "Romance",
                primaryNorm = "romance",
                primaryCompact = "romance",
                primaryTokens = listOf("romance"),
                secondaryTokens = emptyList(),
                tertiaryTokens = emptyList(),
                sortScore = 100.0,
            ),
            BucketedSearchRanker.SearchDocument(
                item = "Man of Steel",
                primaryNorm = "man of steel",
                primaryCompact = "manofsteel",
                primaryTokens = listOf("man", "of", "steel"),
                secondaryTokens = emptyList(),
                tertiaryTokens = emptyList(),
                sortScore = 1.0,
            ),
        )
        val ranked = BucketedSearchRanker.rank(docs, "man")
        assertEquals("Man of Steel", ranked.first())
    }

    @Test
    fun searchRanker_unicodeBengaliTokensPreserved() {
        val docs = listOf(
            BucketedSearchRanker.SearchDocument(
                item = "সময় টিভি",
                primaryNorm = BucketedSearchRanker.normalize("সময় টিভি"),
                primaryCompact = BucketedSearchRanker.normalize("সময় টিভি").replace(" ", ""),
                primaryTokens = BucketedSearchRanker.normalize("সময় টিভি").split(' '),
                secondaryTokens = listOf("bangladesh", "news"),
                tertiaryTokens = emptyList(),
            ),
            BucketedSearchRanker.SearchDocument(
                item = "BBC News",
                primaryNorm = "bbc news",
                primaryCompact = "bbcnews",
                primaryTokens = listOf("bbc", "news"),
                secondaryTokens = listOf("uk", "news"),
                tertiaryTokens = emptyList(),
            ),
        )
        val ranked = BucketedSearchRanker.rank(docs, "সময়")
        assertEquals(listOf("সময় টিভি"), ranked)
    }

    @Test
    fun searchRanker_stopWordCacheDoesNotCollide() {
        val q1 = BucketedSearchRanker.parseQuery("tv hd news", dropStopWords = setOf("tv", "hd"))
        val q2 = BucketedSearchRanker.parseQuery("tv hd news", dropStopWords = setOf("in", "of"))
        assertEquals(listOf("news"), q1.tokens)
        assertEquals(listOf("tv", "hd", "news"), q2.tokens)
    }

    @Test
    fun searchRanker_compactSpacelessAndAliasMatchingWork() {
        val aliasMap = mapOf("bd" to listOf("bangladesh"))
        val docs = listOf(
            BucketedSearchRanker.SearchDocument(
                item = "Star Plus",
                primaryNorm = "star plus",
                primaryCompact = "starplus",
                primaryTokens = listOf("star", "plus"),
                secondaryTokens = listOf("india"),
                tertiaryTokens = emptyList(),
            ),
            BucketedSearchRanker.SearchDocument(
                item = "Somoy News",
                primaryNorm = "somoy news",
                primaryCompact = "somoynews",
                primaryTokens = listOf("somoy", "news"),
                secondaryTokens = listOf("bangladesh", "news"),
                tertiaryTokens = emptyList(),
            ),
        )
        assertEquals(listOf("Star Plus"), BucketedSearchRanker.rank(docs, "starplus"))
        assertEquals(
            listOf("Somoy News"),
            BucketedSearchRanker.rank(
                documents = docs,
                rawQuery = "bd news",
                requireAllWords = true,
                aliasProvider = { aliasMap[it].orEmpty() },
            ),
        )
    }

    // ---------------------------------------------------------
    // X Algorithm-style RecommendationEngine tests
    // ---------------------------------------------------------

    @Test
    fun recommendation_offsetAndUnoffsetScoresRoundTrip() {
        val weights = RecommendationEngine.ValueModelWeights()
        val samples = listOf(-3.5, -0.5, 0.0, 0.75, 4.2, 12.0)
        for (raw in samples) {
            val offset = RecommendationEngine.offsetScore(raw, weights)
            val roundTrip = RecommendationEngine.unoffsetScore(offset, weights)
            assertTrue("Expected $raw ≈ $roundTrip", abs(raw - roundTrip) < 1e-9)
        }
    }

    @Test
    fun recommendation_skipScoreStrictlyPenalizesAlreadyWatched() {
        val weights = RecommendationEngine.ValueModelWeights()
        val item = movie(1, "Test", genres = listOf(28))
        val unwatched = RecommendationEngine.CandidateSignals(
            item = item,
            genreAffinity = 0.8,
            mediaTypeAffinity = 0.5,
            languageAffinity = 0.5,
            queryOverlap = 0.0,
            ratingQuality = 0.8,
            popularitySignal = 0.6,
            freshnessBoost = 0.9,
            dwellTimeSignal = 0.5,
            alreadyWatched = false,
            poolKey = "movie_28",
        )
        val watched = unwatched.copy(alreadyWatched = true)
        val unwatchedSkip = RecommendationEngine.skipScore(weights, unwatched)
        val watchedSkip = RecommendationEngine.skipScore(weights, watched)
        assertTrue(
            "Expected unwatched skipScore ($unwatchedSkip) > watched skipScore ($watchedSkip)",
            unwatchedSkip > watchedSkip,
        )
    }

    @Test
    fun recommendation_diversityMultiplierMatchesScoringRsFormula() {
        val decay = 0.72
        val floor = 0.32
        assertEquals(1.0, RecommendationEngine.diversityMultiplier(decay, floor, 0.0), 1e-9)
        assertEquals((1.0 - floor) * decay + floor, RecommendationEngine.diversityMultiplier(decay, floor, 1.0), 1e-9)
        assertEquals((1.0 - floor) * decay * decay + floor, RecommendationEngine.diversityMultiplier(decay, floor, 2.0), 1e-9)
    }

    @Test
    fun recommendation_poolCountsOrdersByScoreDescending() {
        val pools = listOf("movie_28", "movie_35", "movie_28", "movie_28")
        val scores = doubleArrayOf(10.0, 20.0, 30.0, 5.0)
        val counts = RecommendationEngine.computePoolCounts(pools, scores)
        // Highest movie_28 (idx 2, score 30) -> 0, next (idx 0, score 10) -> 1, last (idx 3, score 5) -> 2
        assertEquals(1, counts[0])
        assertEquals(0, counts[1])
        assertEquals(0, counts[2])
        assertEquals(2, counts[3])
    }

    @Test
    fun recommendation_dropDuplicatesAndPersonalizeAndDiversify() {
        val history = listOf(
            WatchHistoryEntry(item = movie(100, "Watched Sci-Fi", genres = listOf(878))),
        )
        val profile = RecommendationEngine.buildUserProfile(
            watchHistory = history,
            watchlist = emptyList(),
            downloads = emptyList(),
            recentSearches = emptyList(),
        )
        val candidates = listOf(
            movie(100, "Watched Sci-Fi", genres = listOf(878), popularity = 90.0),
            movie(10, "Action A", genres = listOf(28), voteAverage = 7.8, popularity = 60.0),
            movie(11, "Action B", genres = listOf(28), voteAverage = 7.7, popularity = 59.0),
            movie(12, "Action C", genres = listOf(28), voteAverage = 7.6, popularity = 58.0),
            movie(20, "Sci-Fi Hit", genres = listOf(878), voteAverage = 8.0, popularity = 65.0),
            movie(20, "Sci-Fi Hit Duplicate", genres = listOf(878), voteAverage = 8.0, popularity = 65.0),
            movie(30, "Comedy Gem", genres = listOf(35), voteAverage = 7.9, popularity = 55.0),
        )
        val ranked = RecommendationEngine.rankAndDiversify(candidates, profile, demoteWatched = true)
        assertEquals(6, ranked.size) // duplicate dropped
        assertEquals("Sci-Fi Hit", ranked.first().title) // genre affinity boost
        assertEquals("Watched Sci-Fi", ranked.last().title) // already watched demoted
    }

    @Test
    fun recommendation_profileSignatureDetectsChangesInTopItems() {
        val m1 = movie(1, "One", genres = listOf(28))
        val m2 = movie(2, "Two", genres = listOf(35))
        val m3 = movie(3, "Three", genres = listOf(18))
        val sigA = RecommendationEngine.buildProfileSignature(emptyList(), listOf(m1, m2), emptyList(), emptyList())
        val sigB = RecommendationEngine.buildProfileSignature(emptyList(), listOf(m1, m3), emptyList(), emptyList())
        assertNotEquals(sigA, sigB)
    }
}
