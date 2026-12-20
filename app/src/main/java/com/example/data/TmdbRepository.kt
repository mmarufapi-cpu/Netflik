package com.example.data

import com.example.player.StreamSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TmdbRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {

    @Volatile
    private var customToken: String = ""

    fun updateCustomToken(token: String) {
        val trimmed = token.trim()
        customToken = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
    }

    private fun readToken(): String {
        val userToken = customToken.trim()
        if (userToken.isNotBlank()) return userToken
        return StreamSources.TMDB_READ_TOKEN.trim()
    }

    fun hasValidToken(): Boolean {
        val token = readToken()
        return token.isNotBlank() &&
            token != "PASTE_YOUR_TMDB_READ_ACCESS_TOKEN_HERE" &&
            token != "MY_TMDB_READ_TOKEN"
    }

    suspend fun validateToken(rawToken: String): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val trimmed = rawToken.trim()
        val token = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
        if (token.isBlank()) {
            return@withContext ApiResult.Error("Please enter a valid TMDB Read Access Token.")
        }

        val request = Request.Builder()
            .url("${StreamSources.TMDB_BASE}/configuration")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Accept", "application/json")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> ApiResult.Success(Unit)
                    response.code == 401 -> ApiResult.MissingToken
                    else -> ApiResult.Error("TMDB returned HTTP ${response.code}. Please try again.")
                }
            }
        } catch (e: IOException) {
            ApiResult.Error("Network error. Check your connection and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Unable to verify token.")
        }
    }

    private suspend fun tmdbFetch(path: String): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        if (!hasValidToken()) {
            return@withContext ApiResult.MissingToken
        }

        val url = "${StreamSources.TMDB_BASE}$path"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${readToken()}")
            .addHeader("Accept", "application/json")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMsg = runCatching {
                        JSONObject(bodyString).optString("status_message")
                    }.getOrNull()
                    return@withContext if (response.code == 401) {
                        ApiResult.MissingToken
                    } else {
                        ApiResult.Error(
                            serverMsg?.takeIf { it.isNotBlank() }
                                ?: "TMDB request failed (HTTP ${response.code})"
                        )
                    }
                }
                ApiResult.Success(JSONObject(bodyString))
            }
        } catch (e: IOException) {
            ApiResult.Error("Network error. Check your connection and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Unexpected error while loading TMDB data.")
        }
    }

    /**
     * Step 2: Top Rated Movies and TV (merged and interleaved, 8 each).
     */
    suspend fun getTopRatedMerged(): ApiResult<List<MediaItem>> = coroutineScope {
        val moviesDeferred = async { tmdbFetch("/movie/top_rated?page=1") }
        val tvDeferred = async { tmdbFetch("/tv/top_rated?page=1") }

        val moviesResult = moviesDeferred.await()
        val tvResult = tvDeferred.await()

        if (moviesResult is ApiResult.MissingToken || tvResult is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }
        if (moviesResult is ApiResult.Error && tvResult is ApiResult.Error) {
            return@coroutineScope ApiResult.Error(moviesResult.message)
        }

        val movies = (moviesResult as? ApiResult.Success)
            ?.data
            ?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 8) }
            .orEmpty()

        val tv = (tvResult as? ApiResult.Success)
            ?.data
            ?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 8) }
            .orEmpty()

        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged)
    }

    suspend fun getTrendingMovies(): ApiResult<List<MediaItem>> {
        return when (val result = tmdbFetch("/trending/movie/week")) {
            is ApiResult.Success -> ApiResult.Success(
                result.data.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
            )
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
        }
    }

    suspend fun getTrendingTv(): ApiResult<List<MediaItem>> {
        return when (val result = tmdbFetch("/trending/tv/week")) {
            is ApiResult.Success -> ApiResult.Success(
                result.data.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
            )
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
        }
    }

    /**
     * Step 2: Recommendations with fallback to /similar.
     */
    suspend fun getRecommendations(type: String, sourceId: Int): ApiResult<List<MediaItem>> {
        val safeType = if (type == "tv") "tv" else "movie"
        return when (val primary = tmdbFetch("/$safeType/$sourceId/recommendations")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Success -> {
                val results = primary.data.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = safeType) }
                    .orEmpty()
                if (results.isNotEmpty()) {
                    ApiResult.Success(results)
                } else {
                    when (val fallback = tmdbFetch("/$safeType/$sourceId/similar")) {
                        is ApiResult.Success -> ApiResult.Success(
                            fallback.data.optJSONArray("results")
                                ?.let { parseMediaList(it, forcedMediaType = safeType) }
                                .orEmpty()
                        )
                        is ApiResult.MissingToken -> ApiResult.MissingToken
                        is ApiResult.Error -> ApiResult.Success(emptyList())
                    }
                }
            }
            is ApiResult.Error -> ApiResult.Error(primary.message)
        }
    }

    data class SearchResponse(
        val items: List<MediaItem>,
        val usedFuzzyFallback: Boolean = false,
    )

    @Volatile
    private var cachedCatalog: List<MediaItem> = emptyList()

    @Volatile
    private var cachedCatalogAt: Long = 0L

    private suspend fun getFuzzyCatalog(): List<MediaItem> = coroutineScope {
        val now = System.currentTimeMillis()
        if (cachedCatalog.isNotEmpty() && now - cachedCatalogAt < 10 * 60 * 1000L) {
            return@coroutineScope cachedCatalog
        }
        val d1 = async { tmdbFetch("/trending/all/week?page=1") }
        val d2 = async { tmdbFetch("/movie/popular?page=1") }
        val d3 = async { tmdbFetch("/tv/popular?page=1") }
        val d4 = async { tmdbFetch("/movie/top_rated?page=1") }
        val d5 = async { tmdbFetch("/tv/top_rated?page=1") }

        val merged = LinkedHashMap<String, MediaItem>()
        listOf(
            d1.await() to null,
            d2.await() to "movie",
            d3.await() to "tv",
            d4.await() to "movie",
            d5.await() to "tv",
        ).forEach { (res, forcedType) ->
            val arr = (res as? ApiResult.Success)?.data?.optJSONArray("results") ?: return@forEach
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = forcedType ?: obj.optString("media_type")
                if (type == "person" || (type != "movie" && type != "tv")) continue
                val item = parseMediaObject(obj, forcedMediaType = type) ?: continue
                merged.putIfAbsent(item.uniqueKey, item)
            }
        }
        if (merged.isNotEmpty()) {
            cachedCatalog = merged.values.toList()
            cachedCatalogAt = now
        }
        cachedCatalog
    }

    private suspend fun searchMultiRaw(query: String, limit: Int = 12): ApiResult<List<MediaItem>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ApiResult.Success(emptyList())
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(trimmed, "UTF-8")
        }
        return when (val result = tmdbFetch("/search/multi?query=$encoded&page=1")) {
            is ApiResult.Success -> {
                val array = result.data.optJSONArray("results") ?: JSONArray()
                val items = mutableListOf<MediaItem>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val mediaType = obj.optString("media_type")
                    if (mediaType == "person" || (mediaType != "movie" && mediaType != "tv")) {
                        continue
                    }
                    parseMediaObject(obj, forcedMediaType = mediaType)?.let { items.add(it) }
                    if (items.size >= limit) break
                }
                ApiResult.Success(items)
            }
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
        }
    }

    /**
     * Step 2: Global multi search (excluding person entries, max 12).
     */
    suspend fun searchMulti(query: String): ApiResult<List<MediaItem>> {
        return when (val smart = searchMultiSmart(query)) {
            is ApiResult.Success -> ApiResult.Success(smart.data.items)
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(smart.message)
        }
    }

    /**
     * Typo-tolerant multi search:
     * 1) Runs direct /search/multi
     * 2) If results are empty or sparse (< 3), tries normalized, split, phonetic, and prefix fallback queries
     * 3) Scores & ranks all candidates via Levenshtein + skeleton similarity
     * 4) Falls back to local fuzzy matching against popular/trending/top-rated titles if still empty
     */
    suspend fun searchMultiSmart(query: String): ApiResult<SearchResponse> = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope ApiResult.Success(SearchResponse(emptyList()))

        val primaryResult = searchMultiRaw(trimmed, limit = 12)
        if (primaryResult is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }

        val primaryItems = (primaryResult as? ApiResult.Success)?.data.orEmpty()
        if (primaryItems.size >= 3) {
            return@coroutineScope ApiResult.Success(
                SearchResponse(items = primaryItems.take(12), usedFuzzyFallback = false)
            )
        }

        val collected = LinkedHashMap<String, MediaItem>()
        primaryItems.forEach { collected[it.uniqueKey] = it }

        val fallbacks = SearchFuzzyMatcher.buildFallbackQueries(trimmed)
        if (fallbacks.isNotEmpty()) {
            val deferredResults = fallbacks.map { candidate ->
                async { searchMultiRaw(candidate, limit = 8) }
            }
            for (deferred in deferredResults) {
                when (val res = deferred.await()) {
                    is ApiResult.MissingToken -> return@coroutineScope ApiResult.MissingToken
                    is ApiResult.Success -> res.data.forEach { collected.putIfAbsent(it.uniqueKey, it) }
                    is ApiResult.Error -> Unit
                }
            }
        }

        // Rank collected candidates by fuzzy similarity to user's original query
        var ranked = collected.values
            .map { item -> item to SearchFuzzyMatcher.scoreMatch(trimmed, item.title) }
            .filter { (item, score) -> score >= 0.34 || item.uniqueKey in primaryItems.map { it.uniqueKey } }
            .sortedWith(
                compareByDescending<Pair<MediaItem, Double>> { it.second }
                    .thenByDescending { it.first.voteCount }
                    .thenByDescending { it.first.voteAverage }
            )
            .map { it.first }
            .take(12)

        // Final fallback: local fuzzy match across cached popular/trending/top-rated catalog
        if (ranked.isEmpty()) {
            val catalog = getFuzzyCatalog()
            ranked = catalog
                .map { item -> item to SearchFuzzyMatcher.scoreMatch(trimmed, item.title) }
                .filter { (_, score) -> score >= 0.42 }
                .sortedWith(
                    compareByDescending<Pair<MediaItem, Double>> { it.second }
                        .thenByDescending { it.first.voteCount }
                )
                .map { it.first }
                .take(12)
        }

        if (ranked.isEmpty() && primaryResult is ApiResult.Error) {
            return@coroutineScope ApiResult.Error(primaryResult.message)
        }

        val usedFallback = ranked.isNotEmpty() && primaryItems.isEmpty()
        ApiResult.Success(SearchResponse(items = ranked, usedFuzzyFallback = usedFallback))
    }

    suspend fun getKidsContent(): ApiResult<List<MediaItem>> = coroutineScope {
        val moviesDeferred = async {
            tmdbFetch("/discover/movie?with_genres=16,10751&sort_by=popularity.desc&page=1")
        }
        val tvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=16,10762&sort_by=popularity.desc&page=1")
        }
        val movies = (moviesDeferred.await() as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 8) }
            .orEmpty()
        val tv = (tvDeferred.await() as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 8) }
            .orEmpty()
        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged)
    }

    suspend fun discoverByGenre(movieGenreId: Int, tvGenreId: Int): ApiResult<List<MediaItem>> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken
        val moviesDeferred = async {
            tmdbFetch("/discover/movie?with_genres=$movieGenreId&sort_by=popularity.desc&page=1")
        }
        val tvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=$tvGenreId&sort_by=popularity.desc&page=1")
        }
        val moviesRes = moviesDeferred.await()
        val tvRes = tvDeferred.await()
        if (moviesRes is ApiResult.MissingToken || tvRes is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }
        val movies = (moviesRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 9) }
            .orEmpty()
        val tv = (tvRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 9) }
            .orEmpty()
        if (movies.isEmpty() && tv.isEmpty() && moviesRes is ApiResult.Error && tvRes is ApiResult.Error) {
            return@coroutineScope ApiResult.Error(moviesRes.message)
        }
        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged.take(15))
    }

    suspend fun loadHomeFeed(recentSeed: MediaItem? = null): ApiResult<HomeFeedData> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken

        val topRatedDeferred = async { getTopRatedMerged() }
        val trendingMoviesDeferred = async { getTrendingMovies() }
        val trendingTvDeferred = async { getTrendingTv() }
        val kidsDeferred = async { getKidsContent() }

        val topRatedRes = topRatedDeferred.await()
        val trendingMoviesRes = trendingMoviesDeferred.await()
        val trendingTvRes = trendingTvDeferred.await()
        val kidsRes = kidsDeferred.await()

        if (topRatedRes is ApiResult.MissingToken ||
            trendingMoviesRes is ApiResult.MissingToken ||
            trendingTvRes is ApiResult.MissingToken
        ) {
            return@coroutineScope ApiResult.MissingToken
        }

        val topRated = (topRatedRes as? ApiResult.Success)?.data.orEmpty()
        val trendingMovies = (trendingMoviesRes as? ApiResult.Success)?.data.orEmpty()
        val trendingTv = (trendingTvRes as? ApiResult.Success)?.data.orEmpty()
        val kidsItems = (kidsRes as? ApiResult.Success)?.data.orEmpty()

        if (topRated.isEmpty() && trendingMovies.isEmpty() && trendingTv.isEmpty()) {
            val errorMsg = (topRatedRes as? ApiResult.Error)?.message
                ?: (trendingMoviesRes as? ApiResult.Error)?.message
                ?: (trendingTvRes as? ApiResult.Error)?.message
                ?: "Unable to load content from TMDB."
            return@coroutineScope ApiResult.Error(errorMsg)
        }

        val featured = trendingMovies.firstOrNull { !it.backdropPath.isNullOrBlank() }
            ?: topRated.firstOrNull { !it.backdropPath.isNullOrBlank() }
            ?: trendingTv.firstOrNull()

        val recommendationSeed = recentSeed ?: featured ?: topRated.firstOrNull()
        val recommended = if (recommendationSeed != null) {
            (getRecommendations(recommendationSeed.mediaType, recommendationSeed.id) as? ApiResult.Success)
                ?.data
                .orEmpty()
        } else {
            emptyList()
        }

        ApiResult.Success(
            HomeFeedData(
                featured = featured,
                topRated = topRated,
                trendingMovies = trendingMovies,
                trendingTv = trendingTv,
                kidsItems = kidsItems,
                recommended = recommended,
                recommendedFromTitle = recommendationSeed?.title,
            )
        )
    }

    suspend fun getMediaDetail(mediaType: String, id: Int): ApiResult<MediaDetail> {
        val safeType = if (mediaType == "tv") "tv" else "movie"
        return when (val result = tmdbFetch("/$safeType/$id?append_to_response=external_ids,credits")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
            is ApiResult.Success -> {
                val obj = result.data
                val baseItem = parseMediaObject(obj, forcedMediaType = safeType)
                    ?: return ApiResult.Error("Unable to parse item details.")

                val genresArray = obj.optJSONArray("genres") ?: JSONArray()
                val genres = buildList {
                    for (i in 0 until genresArray.length()) {
                        val name = genresArray.optJSONObject(i)?.optString("name").orEmpty()
                        if (name.isNotBlank()) add(name)
                    }
                }

                val externalIds = obj.optJSONObject("external_ids")
                val imdbId = externalIds?.optString("imdb_id")?.takeIf {
                    it.isNotBlank() && it != "null"
                } ?: obj.optString("imdb_id").takeIf { it.isNotBlank() && it != "null" }

                val castArray = obj.optJSONObject("credits")?.optJSONArray("cast") ?: JSONArray()
                val cast = buildList {
                    val limit = minOf(castArray.length(), 12)
                    for (i in 0 until limit) {
                        val c = castArray.optJSONObject(i) ?: continue
                        val name = c.optString("name")
                        if (name.isNotBlank()) {
                            add(
                                CastMember(
                                    id = c.optInt("id", i),
                                    name = name,
                                    character = c.optString("character").takeIf { it != "null" }.orEmpty(),
                                    profilePath = c.optString("profile_path").takeIf { it.isNotBlank() && it != "null" },
                                )
                            )
                        }
                    }
                }

                val runtime = if (safeType == "movie") {
                    obj.optInt("runtime").takeIf { it > 0 }
                } else {
                    val runTimes = obj.optJSONArray("episode_run_time")
                    if (runTimes != null && runTimes.length() > 0) runTimes.optInt(0).takeIf { it > 0 } else null
                }

                val seasonsArray = obj.optJSONArray("seasons") ?: JSONArray()
                val seasons = buildList {
                    for (i in 0 until seasonsArray.length()) {
                        val s = seasonsArray.optJSONObject(i) ?: continue
                        val seasonNumber = s.optInt("season_number", -1)
                        val epCount = s.optInt("episode_count", 0)
                        if (seasonNumber >= 1 && epCount > 0) {
                            add(
                                SeasonSummary(
                                    seasonNumber = seasonNumber,
                                    name = s.optString("name").ifBlank { "Season $seasonNumber" },
                                    episodeCount = epCount,
                                    posterPath = s.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                                )
                            )
                        }
                    }
                }

                ApiResult.Success(
                    MediaDetail(
                        item = baseItem,
                        genres = genres,
                        runtimeMinutes = runtime,
                        numberOfSeasons = obj.optInt("number_of_seasons").takeIf { it > 0 },
                        numberOfEpisodes = obj.optInt("number_of_episodes").takeIf { it > 0 },
                        status = obj.optString("status").takeIf { it.isNotBlank() && it != "null" },
                        tagline = obj.optString("tagline").takeIf { it.isNotBlank() && it != "null" },
                        imdbId = imdbId,
                        seasons = seasons,
                        cast = cast,
                    )
                )
            }
        }
    }

    suspend fun getSeasonEpisodes(tvId: Int, seasonNumber: Int): ApiResult<List<EpisodeItem>> {
        return when (val result = tmdbFetch("/tv/$tvId/season/$seasonNumber")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
            is ApiResult.Success -> {
                val arr = result.data.optJSONArray("episodes") ?: JSONArray()
                val episodes = buildList {
                    for (i in 0 until arr.length()) {
                        val ep = arr.optJSONObject(i) ?: continue
                        add(
                            EpisodeItem(
                                episodeNumber = ep.optInt("episode_number", i + 1),
                                seasonNumber = ep.optInt("season_number", seasonNumber),
                                name = ep.optString("name").ifBlank { "Episode ${i + 1}" },
                                overview = ep.optString("overview").takeIf { it != "null" }.orEmpty(),
                                stillPath = ep.optString("still_path").takeIf { it.isNotBlank() && it != "null" },
                                runtime = ep.optInt("runtime").takeIf { it > 0 },
                                airDate = ep.optString("air_date").takeIf { it.isNotBlank() && it != "null" },
                                voteAverage = ep.optDouble("vote_average", 0.0),
                            )
                        )
                    }
                }
                ApiResult.Success(episodes)
            }
        }
    }

    private fun parseMediaList(
        array: JSONArray,
        forcedMediaType: String? = null,
        limit: Int = Int.MAX_VALUE,
    ): List<MediaItem> {
        val list = mutableListOf<MediaItem>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseMediaObject(obj, forcedMediaType)?.let { list.add(it) }
            if (list.size >= limit) break
        }
        return list
    }

    private fun parseMediaObject(obj: JSONObject, forcedMediaType: String? = null): MediaItem? {
        val id = obj.optInt("id", -1)
        if (id <= 0) return null
        val type = forcedMediaType ?: obj.optString("media_type").ifBlank { "movie" }
        val title = if (type == "tv") {
            obj.optString("name").ifBlank { obj.optString("original_name") }
        } else {
            obj.optString("title").ifBlank { obj.optString("original_title") }
        }
        if (title.isBlank()) return null

        val releaseDate = if (type == "tv") {
            obj.optString("first_air_date")
        } else {
            obj.optString("release_date")
        }.takeIf { it.isNotBlank() && it != "null" }

        val genreIdsArray = obj.optJSONArray("genre_ids")
        val genreIds = buildList {
            if (genreIdsArray != null) {
                for (i in 0 until genreIdsArray.length()) {
                    add(genreIdsArray.optInt(i))
                }
            }
        }

        return MediaItem(
            id = id,
            mediaType = type,
            title = title,
            overview = obj.optString("overview").takeIf { it != "null" }.orEmpty(),
            posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
            backdropPath = obj.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
            releaseDate = releaseDate,
            voteAverage = obj.optDouble("vote_average", 0.0),
            voteCount = obj.optInt("vote_count", 0),
            genreIds = genreIds,
        )
    }
}
