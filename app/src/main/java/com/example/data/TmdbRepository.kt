package com.example.data

import com.example.player.StreamSources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class TmdbRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            }
        )
        .connectionPool(ConnectionPool(12, 2, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {

    private companion object {
        const val CACHE_TTL_MS = 5L * 60L * 1000L
        const val MAX_CACHE_ENTRIES = 160
    }

    private data class CachedBody(val body: String, val storedAtMs: Long)

    private val responseCache = ConcurrentHashMap<String, CachedBody>()

    @Volatile
    private var customToken: String = ""

    fun updateCustomToken(token: String) {
        val trimmed = token.trim()
        val next = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
        if (next != customToken) {
            customToken = next
            responseCache.clear()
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
        } catch (e: CancellationException) {
            throw e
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
        val now = System.currentTimeMillis()
        responseCache[url]?.let { cached ->
            if (now - cached.storedAtMs < CACHE_TTL_MS) {
                return@withContext ApiResult.Success(JSONObject(cached.body))
            } else {
                responseCache.remove(url)
            }
        }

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
                if (responseCache.size >= MAX_CACHE_ENTRIES) {
                    val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
                    responseCache.entries.removeAll { it.value.storedAtMs < cutoff }
                    if (responseCache.size >= MAX_CACHE_ENTRIES) {
                        responseCache.clear()
                    }
                }
                responseCache[url] = CachedBody(bodyString, System.currentTimeMillis())
                ApiResult.Success(JSONObject(bodyString))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            ApiResult.Error("Network error. Check your connection and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Unexpected error while loading TMDB data.")
        }
    }

    private val keywordIdCache = ConcurrentHashMap<String, List<Int>>()

    private fun <T> rotateWithSeed(list: List<T>, seed: Int, takeTopPool: Int = list.size): List<T> {
        if (list.size <= 1 || seed == 0) return list
        val rng = Random(seed)
        val headCount = minOf(takeTopPool, list.size)
        val head = list.take(headCount).shuffled(rng)
        return if (headCount < list.size) head + list.drop(headCount) else head
    }

    /**
     * Step 2: Top Rated Movies and TV (merged and interleaved, 8 each).
     */
    suspend fun getTopRatedMerged(page: Int = 1): ApiResult<List<MediaItem>> = coroutineScope {
        val safePage = page.coerceIn(1, 3)
        val moviesDeferred = async { tmdbFetch("/movie/top_rated?page=$safePage") }
        val tvDeferred = async { tmdbFetch("/tv/top_rated?page=$safePage") }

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
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 12) }
            .orEmpty()

        val tv = (tvResult as? ApiResult.Success)
            ?.data
            ?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 12) }
            .orEmpty()

        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged)
    }

    suspend fun getTrendingMovies(page: Int = 1): ApiResult<List<MediaItem>> {
        val safePage = page.coerceIn(1, 3)
        return when (val result = tmdbFetch("/trending/movie/week?page=$safePage")) {
            is ApiResult.Success -> ApiResult.Success(
                result.data.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
            )
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
        }
    }

    suspend fun getTrendingTv(page: Int = 1): ApiResult<List<MediaItem>> {
        val safePage = page.coerceIn(1, 3)
        return when (val result = tmdbFetch("/trending/tv/week?page=$safePage")) {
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

    enum class SearchSourceMode {
        MULTI_SEARCH,
        DISCOVER_INTENT,
        KEYWORD_DISCOVER,
        TRENDING_SUGGESTIONS,
    }

    data class SearchPaginationContext(
        val mode: SearchSourceMode,
        val rawQuery: String,
        val intent: SearchIntent? = null,
        val keywordIds: List<Int> = emptyList(),
        val totalPages: Int = 1,
    )

    data class SearchResponse(
        val items: List<MediaItem>,
        val usedFuzzyFallback: Boolean = false,
        val usedSmartDiscovery: Boolean = false,
        val smartLabel: String? = null,
        val isEmptyWithSuggestions: Boolean = false,
        val currentPage: Int = 1,
        val hasMorePages: Boolean = false,
        val paginationContext: SearchPaginationContext? = null,
    )

    data class SearchPageResult(
        val items: List<MediaItem>,
        val page: Int,
        val hasMorePages: Boolean,
    )

    private val titleIndex = ConcurrentHashMap<String, MediaItem>()

    @Volatile
    private var cachedCatalog: List<MediaItem> = emptyList()

    @Volatile
    private var cachedCatalogAt: Long = 0L

    private fun indexItem(item: MediaItem) {
        if (titleIndex.size > 450) {
            val iterator = titleIndex.keys.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < 80) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
        titleIndex[item.uniqueKey] = item
    }

    private suspend fun getFuzzyCatalog(): List<MediaItem> = coroutineScope {
        val now = System.currentTimeMillis()
        if (cachedCatalog.isNotEmpty() && now - cachedCatalogAt < 10 * 60 * 1000L) {
            val combined = LinkedHashMap<String, MediaItem>(cachedCatalog.size + titleIndex.size)
            cachedCatalog.forEach { combined.putIfAbsent(it.uniqueKey, it) }
            titleIndex.values.forEach { combined.putIfAbsent(it.uniqueKey, it) }
            return@coroutineScope combined.values.toList()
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

    private suspend fun searchMultiPaged(
        query: String,
        page: Int = 1,
        limit: Int = 20,
    ): ApiResult<SearchPageResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ApiResult.Success(SearchPageResult(emptyList(), page, false))
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
        }
        return when (val result = tmdbFetch("/search/multi?query=$encoded&page=$page")) {
            is ApiResult.Success -> {
                val totalPages = result.data.optInt("total_pages", 1).coerceAtLeast(1)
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
                ApiResult.Success(
                    SearchPageResult(
                        items = items,
                        page = page,
                        hasMorePages = page < totalPages && items.isNotEmpty(),
                    )
                )
            }
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(result.message)
        }
    }

    private suspend fun searchMultiRaw(query: String, limit: Int = 15): ApiResult<List<MediaItem>> {
        return when (val res = searchMultiPaged(query, page = 1, limit = limit)) {
            is ApiResult.Success -> ApiResult.Success(res.data.items)
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(res.message)
        }
    }

    /**
     * Fetches matching TMDB keyword IDs (e.g., "zombie", "time travel", "ghost").
     */
    private suspend fun searchKeywordIds(query: String, limit: Int = 3): List<Int> {
        val clean = query.trim()
        if (clean.length < 3) return emptyList()
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        }
        val res = tmdbFetch("/search/keyword?query=$encoded&page=1") as? ApiResult.Success ?: return emptyList()
        val arr = res.data.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), limit)) {
                val id = arr.optJSONObject(i)?.optInt("id", -1) ?: -1
                if (id > 0) add(id)
            }
        }
    }

    /**
     * Searches TMDB people (actors/directors) and returns their known_for movies & TV shows.
     */
    private suspend fun searchPersonKnownFor(query: String): List<MediaItem> {
        val clean = query.trim()
        if (clean.length < 3) return emptyList()
        val encoded = withContext(Dispatchers.IO) {
            URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        }
        val res = tmdbFetch("/search/person?query=$encoded&page=1") as? ApiResult.Success ?: return emptyList()
        val arr = res.data.optJSONArray("results") ?: return emptyList()
        val items = LinkedHashMap<String, MediaItem>()
        for (i in 0 until minOf(arr.length(), 4)) {
            val person = arr.optJSONObject(i) ?: continue
            val knownFor = person.optJSONArray("known_for") ?: continue
            for (j in 0 until knownFor.length()) {
                val obj = knownFor.optJSONObject(j) ?: continue
                val mediaType = obj.optString("media_type")
                if (mediaType != "movie" && mediaType != "tv") continue
                parseMediaObject(obj, forcedMediaType = mediaType)?.let { items.putIfAbsent(it.uniqueKey, it) }
            }
        }
        return items.values.toList()
    }

    /**
     * Discovers popular movies & TV shows using parsed intent (genre, language, year) and/or TMDB keyword IDs.
     */
    private suspend fun discoverByIntent(
        intent: SearchIntent?,
        keywordIds: List<Int> = emptyList(),
        page: Int = 1,
    ): ApiResult<SearchPageResult> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken

        val includeMovies = intent?.mediaTypeFilter != "tv"
        val includeTv = intent?.mediaTypeFilter != "movie"
        val keywordParam = keywordIds.take(3).joinToString("|").takeIf { it.isNotBlank() }

        fun buildDiscoverPath(isMovie: Boolean): String {
            val params = mutableListOf("sort_by=popularity.desc", "page=$page")
            val genres = if (isMovie) intent?.movieGenreIds.orEmpty() else intent?.tvGenreIds.orEmpty()
            if (genres.isNotEmpty()) {
                // Use OR '|' when multiple genres matched so results stay generous
                params.add("with_genres=${genres.joinToString("|")}")
            }
            if (!keywordParam.isNullOrBlank()) {
                params.add("with_keywords=$keywordParam")
            }
            intent?.languageCode?.let { lang ->
                params.add("with_original_language=$lang")
            }
            intent?.originCountryCode?.let { country ->
                params.add("with_origin_country=$country")
            }
            when {
                intent?.year != null -> {
                    val yr = intent.year
                    if (isMovie) params.add("primary_release_year=$yr")
                    else params.add("first_air_date_year=$yr")
                }
                intent?.yearStart != null && intent.yearEnd != null -> {
                    if (isMovie) {
                        params.add("primary_release_date.gte=${intent.yearStart}-01-01")
                        params.add("primary_release_date.lte=${intent.yearEnd}-12-31")
                    } else {
                        params.add("first_air_date.gte=${intent.yearStart}-01-01")
                        params.add("first_air_date.lte=${intent.yearEnd}-12-31")
                    }
                }
            }
            val endpoint = if (isMovie) "/discover/movie" else "/discover/tv"
            return "$endpoint?${params.joinToString("&")}"
        }

        val moviesDeferred = if (includeMovies) async { tmdbFetch(buildDiscoverPath(true)) } else null
        val tvDeferred = if (includeTv) async { tmdbFetch(buildDiscoverPath(false)) } else null

        val moviesRes = moviesDeferred?.await()
        val tvRes = tvDeferred?.await()

        if (moviesRes is ApiResult.MissingToken || tvRes is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }

        val moviePages = (moviesRes as? ApiResult.Success)?.data?.optInt("total_pages", 1) ?: 0
        val tvPages = (tvRes as? ApiResult.Success)?.data?.optInt("total_pages", 1) ?: 0
        val maxPages = maxOf(moviePages, tvPages, 1)

        val movies = (moviesRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 15) }
            .orEmpty()
        val tv = (tvRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 15) }
            .orEmpty()

        if (movies.isEmpty() && tv.isEmpty() &&
            (moviesRes is ApiResult.Error || moviesRes == null) &&
            (tvRes is ApiResult.Error || tvRes == null)
        ) {
            val msg = (moviesRes as? ApiResult.Error)?.message
                ?: (tvRes as? ApiResult.Error)?.message
                ?: "Unable to load search results."
            return@coroutineScope ApiResult.Error(msg)
        }

        val merged = mutableListOf<MediaItem>()
        val maxLen = maxOf(movies.size, tv.size)
        for (i in 0 until maxLen) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(
            SearchPageResult(
                items = merged.distinctBy { it.uniqueKey },
                page = page,
                hasMorePages = page < maxPages && merged.isNotEmpty(),
            )
        )
    }

    suspend fun getTrendingAllPage(page: Int = 1): ApiResult<SearchPageResult> {
        return when (val res = tmdbFetch("/trending/all/week?page=$page")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(res.message)
            is ApiResult.Success -> {
                val totalPages = res.data.optInt("total_pages", 1).coerceAtLeast(1)
                val arr = res.data.optJSONArray("results") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val type = obj.optString("media_type")
                        if (type != "movie" && type != "tv") continue
                        parseMediaObject(obj, forcedMediaType = type)?.let(::add)
                    }
                }
                ApiResult.Success(
                    SearchPageResult(
                        items = items,
                        page = page,
                        hasMorePages = page < totalPages && items.isNotEmpty(),
                    )
                )
            }
        }
    }

    /**
     * Real-time daily trending movies & TV shows for live Trending Searches.
     */
    suspend fun getTrendingToday(page: Int = 1): ApiResult<List<MediaItem>> {
        if (!hasValidToken()) return ApiResult.MissingToken
        val safePage = page.coerceIn(1, 2)
        return when (val res = tmdbFetch("/trending/all/day?page=$safePage")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(res.message)
            is ApiResult.Success -> {
                val arr = res.data.optJSONArray("results") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val type = obj.optString("media_type")
                        if (type != "movie" && type != "tv") continue
                        parseMediaObject(obj, forcedMediaType = type)?.let(::add)
                    }
                }
                ApiResult.Success(items.distinctBy { it.uniqueKey })
            }
        }
    }

    /**
     * Fast lightweight autocomplete suggestions from TMDB /search/multi.
     */
    suspend fun getSearchSuggestions(query: String, limit: Int = 6): ApiResult<List<MediaItem>> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return ApiResult.Success(emptyList())
        if (!hasValidToken()) return ApiResult.MissingToken
        val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
        return when (val res = tmdbFetch("/search/multi?query=$encoded&page=1&include_adult=false")) {
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(res.message)
            is ApiResult.Success -> {
                val arr = res.data.optJSONArray("results") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val type = obj.optString("media_type")
                        if (type != "movie" && type != "tv") continue
                        parseMediaObject(obj, forcedMediaType = type)?.let(::add)
                    }
                }
                ApiResult.Success(items.distinctBy { it.uniqueKey }.take(limit))
            }
        }
    }

    /**
     * Global multi search (excluding person entries, max 15).
     */
    suspend fun searchMulti(query: String): ApiResult<List<MediaItem>> {
        return when (val smart = searchMultiSmart(query)) {
            is ApiResult.Success -> ApiResult.Success(smart.data.items)
            is ApiResult.MissingToken -> ApiResult.MissingToken
            is ApiResult.Error -> ApiResult.Error(smart.message)
        }
    }

    /**
     * Full multi-stage smart search engine (similar to major streaming apps):
     * 1) Runs direct /search/multi for exact user query
     * 2) Parses natural intent (genre, language, year, media type) and strips filler words
     * 3) If pure discovery query (e.g. "horror movie") OR sparse results (< 5):
     *    - Queries TMDB /discover with genre, language, year
     *    - Queries TMDB /search/keyword -> /discover?with_keywords
     *    - Queries TMDB /search/person for actor/director known_for metadata
     *    - Runs typo-tolerant fuzzy title & catalog fallbacks
     * 4) Ranks all candidates via multi-signal metadata + title + popularity scoring
     * 5) If still empty, returns Trending/Popular suggestions so the page is never blank
     * 6) Exposes SearchPaginationContext so scrolling down loads more pages automatically
     */
    suspend fun searchMultiSmart(query: String): ApiResult<SearchResponse> = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope ApiResult.Success(SearchResponse(emptyList()))

        val intent = SearchFuzzyMatcher.parseIntent(trimmed)
        val primaryResult = searchMultiPaged(trimmed, page = 1, limit = 20)
        if (primaryResult is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }

        val primaryPage = (primaryResult as? ApiResult.Success)?.data
        val primaryItems = primaryPage?.items.orEmpty()

        // High-confidence direct title search with plenty of results and not a pure genre/language query
        if (!intent.isPureDiscoveryQuery && !intent.hasDiscoveryFilters && primaryItems.size >= 6) {
            val rankedDirect = primaryItems.sortedByDescending {
                SearchFuzzyMatcher.scoreMetadataMatch(intent, it)
            }
            return@coroutineScope ApiResult.Success(
                SearchResponse(
                    items = rankedDirect,
                    usedFuzzyFallback = false,
                    usedSmartDiscovery = false,
                    currentPage = 1,
                    hasMorePages = primaryPage?.hasMorePages == true,
                    paginationContext = SearchPaginationContext(
                        mode = SearchSourceMode.MULTI_SEARCH,
                        rawQuery = trimmed,
                        intent = intent,
                    ),
                )
            )
        }

        val collected = LinkedHashMap<String, MediaItem>()
        val discoveryKeys = mutableSetOf<String>()
        val personCreditKeys = mutableSetOf<String>()
        primaryItems.forEach { collected.putIfAbsent(it.uniqueKey, it) }

        val cleanedTerm = intent.cleanedQuery.ifBlank { trimmed }

        // Run discovery, keyword lookup, and person metadata search in parallel
        val intentDiscoverDeferred = if (intent.hasDiscoveryFilters) {
            async { discoverByIntent(intent, keywordIds = emptyList(), page = 1) }
        } else null

        val keywordIdsDeferred = if (cleanedTerm.length >= 3 && !intent.isPureDiscoveryQuery) {
            async { searchKeywordIds(cleanedTerm, limit = 3) }
        } else null

        val personCreditsDeferred = if (cleanedTerm.length >= 3 && !intent.isPureDiscoveryQuery) {
            async { searchPersonKnownFor(cleanedTerm) }
        } else null

        val intentDiscoverRes = intentDiscoverDeferred?.await()
        if (intentDiscoverRes is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }
        val intentDiscoverPage = (intentDiscoverRes as? ApiResult.Success)?.data
        intentDiscoverPage?.items.orEmpty().forEach {
            collected.putIfAbsent(it.uniqueKey, it)
            discoveryKeys.add(it.uniqueKey)
        }

        val matchedKeywordIds = keywordIdsDeferred?.await().orEmpty()
        var keywordDiscoverPage: SearchPageResult? = null
        if (matchedKeywordIds.isNotEmpty() && collected.size < 18) {
            val kwRes = discoverByIntent(
                intent = intent.takeIf { it.hasDiscoveryFilters || it.mediaTypeFilter != null },
                keywordIds = matchedKeywordIds,
                page = 1,
            )
            if (kwRes is ApiResult.MissingToken) return@coroutineScope ApiResult.MissingToken
            keywordDiscoverPage = (kwRes as? ApiResult.Success)?.data
            keywordDiscoverPage?.items.orEmpty().forEach {
                collected.putIfAbsent(it.uniqueKey, it)
                discoveryKeys.add(it.uniqueKey)
            }
        }

        val personCredits = personCreditsDeferred?.await().orEmpty()
        personCredits.forEach {
            collected.putIfAbsent(it.uniqueKey, it)
            personCreditKeys.add(it.uniqueKey)
        }

        // Typo-tolerant fallback queries + live title-correction re-query when results are still sparse
        var usedTypoCorrection = false
        if (collected.size < 6 && cleanedTerm.isNotBlank() && !intent.isPureDiscoveryQuery) {
            val localCatalog = if (titleIndex.size >= 15) titleIndex.values.toList() else getFuzzyCatalog()
            val correctedTitle = SearchFuzzyMatcher.findBestTitleCorrection(trimmed, localCatalog)
            if (correctedTitle != null) {
                when (val correctedRes = searchMultiRaw(correctedTitle, limit = 15)) {
                    is ApiResult.MissingToken -> return@coroutineScope ApiResult.MissingToken
                    is ApiResult.Success -> if (correctedRes.data.isNotEmpty()) {
                        correctedRes.data.forEach { collected.putIfAbsent(it.uniqueKey, it) }
                        usedTypoCorrection = true
                    }
                    is ApiResult.Error -> Unit
                }
            }

            if (collected.size < 6) {
                val fallbacks = SearchFuzzyMatcher.buildFallbackQueries(cleanedTerm)
                if (fallbacks.isNotEmpty()) {
                    val deferredResults = fallbacks.map { candidate ->
                        async { searchMultiRaw(candidate, limit = 10) }
                    }
                    for (deferred in deferredResults) {
                        when (val res = deferred.await()) {
                            is ApiResult.MissingToken -> return@coroutineScope ApiResult.MissingToken
                            is ApiResult.Success -> if (res.data.isNotEmpty()) {
                                res.data.forEach { collected.putIfAbsent(it.uniqueKey, it) }
                                usedTypoCorrection = true
                            }
                            is ApiResult.Error -> Unit
                        }
                    }
                }
            }
        }

        val primaryKeys = primaryItems.mapTo(mutableSetOf()) { it.uniqueKey }
        val ranked = collected.values
            .filter { item ->
                // Filter out noise from unrelated fuzzy candidates while keeping direct/discovery/person matches
                if (item.uniqueKey in primaryKeys || item.uniqueKey in discoveryKeys || item.uniqueKey in personCreditKeys) {
                    true
                } else {
                    SearchFuzzyMatcher.scoreMatch(cleanedTerm, item.title) >= 0.34
                }
            }
            .sortedByDescending { item ->
                SearchFuzzyMatcher.scoreMetadataMatch(
                    intent = intent,
                    item = item,
                    isFromPersonCredit = item.uniqueKey in personCreditKeys,
                    isFromDiscovery = item.uniqueKey in discoveryKeys,
                )
            }

        var finalItems = ranked
        var usedFuzzyFallback = usedTypoCorrection && primaryItems.size < 3
        var usedSmartDiscovery = discoveryKeys.isNotEmpty() || personCreditKeys.isNotEmpty()
        var smartLabel: String? = intent.summaryLabel
        var isEmptyWithSuggestions = false
        var paginationContext: SearchPaginationContext? = when {
            intent.hasDiscoveryFilters && intentDiscoverPage != null -> SearchPaginationContext(
                mode = SearchSourceMode.DISCOVER_INTENT,
                rawQuery = trimmed,
                intent = intent,
            )
            matchedKeywordIds.isNotEmpty() && keywordDiscoverPage != null -> SearchPaginationContext(
                mode = SearchSourceMode.KEYWORD_DISCOVER,
                rawQuery = trimmed,
                intent = intent.takeIf { it.hasDiscoveryFilters || it.mediaTypeFilter != null },
                keywordIds = matchedKeywordIds,
            )
            else -> SearchPaginationContext(
                mode = SearchSourceMode.MULTI_SEARCH,
                rawQuery = trimmed,
                intent = intent,
            )
        }
        var hasMore = when (paginationContext?.mode) {
            SearchSourceMode.DISCOVER_INTENT -> intentDiscoverPage?.hasMorePages == true
            SearchSourceMode.KEYWORD_DISCOVER -> keywordDiscoverPage?.hasMorePages == true
            else -> primaryPage?.hasMorePages == true
        }

        // Local fuzzy catalog recovery if online stages found nothing
        if (finalItems.isEmpty() && cleanedTerm.isNotBlank()) {
            val catalog = getFuzzyCatalog()
            val fuzzyMatches = catalog
                .map { item -> item to SearchFuzzyMatcher.scoreMatch(cleanedTerm, item.title) }
                .filter { (_, score) -> score >= 0.42 }
                .sortedWith(
                    compareByDescending<Pair<MediaItem, Double>> { it.second }
                        .thenByDescending { it.first.popularity }
                        .thenByDescending { it.first.voteCount }
                )
                .map { it.first }
                .take(15)
            if (fuzzyMatches.isNotEmpty()) {
                finalItems = fuzzyMatches
                usedFuzzyFallback = true
                usedSmartDiscovery = false
                hasMore = false
            }
        }

        // Guarantee NO blank empty page: show "No results found" + Popular/Trending suggestions!
        if (finalItems.isEmpty()) {
            if (primaryResult is ApiResult.Error && intentDiscoverRes is ApiResult.Error) {
                return@coroutineScope ApiResult.Error(primaryResult.message)
            }
            val trendingRes = getTrendingAllPage(page = 1)
            if (trendingRes is ApiResult.MissingToken) {
                return@coroutineScope ApiResult.MissingToken
            }
            val trendingPage = (trendingRes as? ApiResult.Success)?.data
            if (trendingPage != null && trendingPage.items.isNotEmpty()) {
                finalItems = trendingPage.items
                isEmptyWithSuggestions = true
                usedSmartDiscovery = false
                usedFuzzyFallback = false
                smartLabel = null
                hasMore = trendingPage.hasMorePages
                paginationContext = SearchPaginationContext(
                    mode = SearchSourceMode.TRENDING_SUGGESTIONS,
                    rawQuery = trimmed,
                )
            } else if (primaryResult is ApiResult.Error) {
                return@coroutineScope ApiResult.Error(primaryResult.message)
            }
        }

        if (usedSmartDiscovery && smartLabel.isNullOrBlank()) {
            smartLabel = if (personCreditKeys.isNotEmpty()) {
                "“$cleanedTerm”"
            } else {
                "“$trimmed”"
            }
        }

        ApiResult.Success(
            SearchResponse(
                items = finalItems,
                usedFuzzyFallback = usedFuzzyFallback || (primaryItems.isEmpty() && !isEmptyWithSuggestions && !usedSmartDiscovery && finalItems.isNotEmpty()),
                usedSmartDiscovery = usedSmartDiscovery,
                smartLabel = smartLabel,
                isEmptyWithSuggestions = isEmptyWithSuggestions,
                currentPage = 1,
                hasMorePages = hasMore,
                paginationContext = paginationContext,
            )
        )
    }

    /**
     * Fetches the next page for infinite scroll search pagination.
     */
    suspend fun loadMoreSearch(
        context: SearchPaginationContext,
        nextPage: Int,
    ): ApiResult<SearchPageResult> {
        return when (context.mode) {
            SearchSourceMode.MULTI_SEARCH -> searchMultiPaged(context.rawQuery, page = nextPage, limit = 20)
            SearchSourceMode.DISCOVER_INTENT -> discoverByIntent(context.intent, keywordIds = emptyList(), page = nextPage)
            SearchSourceMode.KEYWORD_DISCOVER -> discoverByIntent(context.intent, keywordIds = context.keywordIds, page = nextPage)
            SearchSourceMode.TRENDING_SUGGESTIONS -> getTrendingAllPage(page = nextPage)
        }
    }

    suspend fun getKidsContent(page: Int = 1): ApiResult<List<MediaItem>> = coroutineScope {
        val safePage = page.coerceIn(1, 3)
        val moviesDeferred = async {
            tmdbFetch("/discover/movie?with_genres=16|10751&without_genres=27,53,80,10752&sort_by=popularity.desc&page=$safePage")
        }
        val tvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=10762&without_genres=80,9648,10768&sort_by=popularity.desc&page=$safePage")
        }
        val moviesRes = moviesDeferred.await()
        val tvRes = tvDeferred.await()
        if (moviesRes is ApiResult.MissingToken || tvRes is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }
        val movies = (moviesRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 12) }
            .orEmpty()
        val tv = (tvRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 12) }
            .orEmpty()
        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged)
    }

    private suspend fun getCachedKeywordIds(query: String): List<Int> {
        val key = query.trim().lowercase()
        keywordIdCache[key]?.let { return it }
        val ids = searchKeywordIds(key, limit = 3)
        if (ids.isNotEmpty()) keywordIdCache[key] = ids
        return ids
    }

    private fun interleaveLists(first: List<MediaItem>, second: List<MediaItem>): List<MediaItem> {
        val merged = mutableListOf<MediaItem>()
        val max = maxOf(first.size, second.size)
        for (i in 0 until max) {
            first.getOrNull(i)?.let(merged::add)
            second.getOrNull(i)?.let(merged::add)
        }
        return merged.distinctBy { it.uniqueKey }
    }

    private fun buildHeroPool(candidates: List<MediaItem>, seed: Int): List<MediaItem> {
        val unique = candidates.distinctBy { it.uniqueKey }
        val withBackdrops = unique.filter { !it.backdropPath.isNullOrBlank() }
        val chosen = if (withBackdrops.size >= 3) withBackdrops else unique.filter { !it.posterPath.isNullOrBlank() }.ifEmpty { unique }
        return rotateWithSeed(chosen, seed, takeTopPool = minOf(chosen.size, 12)).take(6)
    }

    suspend fun loadHomeTabFeed(
        tab: HomeTab,
        refreshSeed: Int = 0,
        recentSeed: MediaItem? = null,
    ): ApiResult<HomeTabFeedData> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken

        val rngSeed = refreshSeed + (tab.ordinal * 37)
        val primaryPage = 1 + (kotlin.math.abs(refreshSeed + tab.ordinal) % 3)
        val topPage = 1 + (kotlin.math.abs(refreshSeed + tab.ordinal + 1) % 2)

        if (tab == HomeTab.MOVIE) {
            val topDeferred = async { tmdbFetch("/movie/top_rated?page=$topPage") }
            val trendDeferred = async { tmdbFetch("/trending/movie/week?page=$primaryPage") }
            val popDeferred = async { tmdbFetch("/movie/popular?page=$primaryPage") }
            val nowDeferred = async { tmdbFetch("/movie/now_playing?page=1") }
            val upcomingDeferred = async { tmdbFetch("/movie/upcoming?page=1") }

            val topRes = topDeferred.await()
            val trendRes = trendDeferred.await()
            val popRes = popDeferred.await()
            val nowRes = nowDeferred.await()
            val upcomingRes = upcomingDeferred.await()

            if (topRes is ApiResult.MissingToken || trendRes is ApiResult.MissingToken || popRes is ApiResult.MissingToken) {
                return@coroutineScope ApiResult.MissingToken
            }

            val topMovies = rotateWithSeed(
                (topRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { it.isMovie },
                rngSeed + 1,
                takeTopPool = 14,
            )
            val trendingMovies = rotateWithSeed(
                (trendRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { it.isMovie },
                rngSeed + 2,
                takeTopPool = 14,
            )
            val popularMovies = rotateWithSeed(
                (popRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { it.isMovie },
                rngSeed + 3,
                takeTopPool = 14,
            )
            val nowPlayingMovies = rotateWithSeed(
                (nowRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { it.isMovie },
                rngSeed + 5,
                takeTopPool = 14,
            )
            val upcomingMovies = rotateWithSeed(
                (upcomingRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { it.isMovie },
                rngSeed + 6,
                takeTopPool = 14,
            )

            if (topMovies.isEmpty() && trendingMovies.isEmpty() && popularMovies.isEmpty()) {
                val msg = (trendRes as? ApiResult.Error)?.message
                    ?: (topRes as? ApiResult.Error)?.message
                    ?: (popRes as? ApiResult.Error)?.message
                    ?: "Unable to load movies from TMDB."
                return@coroutineScope ApiResult.Error(msg)
            }

            val recSeed = recentSeed?.takeIf { it.isMovie } ?: trendingMovies.firstOrNull() ?: topMovies.firstOrNull()
            val recMovies = if (recSeed != null) {
                rotateWithSeed(
                    (getRecommendations("movie", recSeed.id) as? ApiResult.Success)
                        ?.data.orEmpty()
                        .filter { it.isMovie },
                    rngSeed + 4,
                    takeTopPool = 14,
                )
            } else {
                emptyList()
            }

            val hero = buildHeroPool(trendingMovies + topMovies + popularMovies, rngSeed)
            val sections = buildList {
                if (nowPlayingMovies.isNotEmpty()) add(HomeTabSection("movie_now", "Now Playing", nowPlayingMovies))
                if (trendingMovies.isNotEmpty()) add(HomeTabSection("movie_trending", "Trending Movies", trendingMovies))
                if (topMovies.isNotEmpty()) add(HomeTabSection("movie_top", "Top Rated Movies", topMovies))
                if (popularMovies.isNotEmpty()) add(HomeTabSection("movie_popular", "Popular Movies", popularMovies))
                if (upcomingMovies.isNotEmpty()) add(HomeTabSection("movie_upcoming", "Upcoming Releases", upcomingMovies))
                if (recMovies.isNotEmpty()) add(HomeTabSection("movie_rec", "Recommended Movies", recMovies))
            }
            return@coroutineScope ApiResult.Success(HomeTabFeedData(tab, hero, sections))
        }

        if (tab == HomeTab.TV_SHOW) {
            val topDeferred = async { tmdbFetch("/tv/top_rated?page=$topPage") }
            val trendDeferred = async { tmdbFetch("/trending/tv/week?page=$primaryPage") }
            val popDeferred = async { tmdbFetch("/tv/popular?page=$primaryPage") }
            val airingDeferred = async { tmdbFetch("/tv/airing_today?page=1") }
            val onAirDeferred = async { tmdbFetch("/tv/on_the_air?page=1") }

            val topRes = topDeferred.await()
            val trendRes = trendDeferred.await()
            val popRes = popDeferred.await()
            val airingRes = airingDeferred.await()
            val onAirRes = onAirDeferred.await()

            if (topRes is ApiResult.MissingToken || trendRes is ApiResult.MissingToken || popRes is ApiResult.MissingToken) {
                return@coroutineScope ApiResult.MissingToken
            }

            val topTv = rotateWithSeed(
                (topRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { !it.isMovie },
                rngSeed + 1,
                takeTopPool = 14,
            )
            val trendingTv = rotateWithSeed(
                (trendRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { !it.isMovie },
                rngSeed + 2,
                takeTopPool = 14,
            )
            val popularTv = rotateWithSeed(
                (popRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { !it.isMovie },
                rngSeed + 3,
                takeTopPool = 14,
            )
            val airingTodayTv = rotateWithSeed(
                (airingRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { !it.isMovie },
                rngSeed + 5,
                takeTopPool = 14,
            )
            val onAirTv = rotateWithSeed(
                (onAirRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { !it.isMovie },
                rngSeed + 6,
                takeTopPool = 14,
            )

            if (topTv.isEmpty() && trendingTv.isEmpty() && popularTv.isEmpty()) {
                val msg = (trendRes as? ApiResult.Error)?.message
                    ?: (topRes as? ApiResult.Error)?.message
                    ?: (popRes as? ApiResult.Error)?.message
                    ?: "Unable to load TV shows from TMDB."
                return@coroutineScope ApiResult.Error(msg)
            }

            val recSeed = recentSeed?.takeIf { !it.isMovie } ?: trendingTv.firstOrNull() ?: topTv.firstOrNull()
            val recTv = if (recSeed != null) {
                rotateWithSeed(
                    (getRecommendations("tv", recSeed.id) as? ApiResult.Success)
                        ?.data.orEmpty()
                        .filter { !it.isMovie },
                    rngSeed + 4,
                    takeTopPool = 14,
                )
            } else {
                emptyList()
            }

            val hero = buildHeroPool(trendingTv + topTv + popularTv, rngSeed)
            val sections = buildList {
                if (airingTodayTv.isNotEmpty()) add(HomeTabSection("tv_airing", "Airing Today", airingTodayTv))
                if (trendingTv.isNotEmpty()) add(HomeTabSection("tv_trending", "Trending TV Shows", trendingTv))
                if (topTv.isNotEmpty()) add(HomeTabSection("tv_top", "Top Rated TV Shows", topTv))
                if (popularTv.isNotEmpty()) add(HomeTabSection("tv_popular", "Popular TV Shows", popularTv))
                if (onAirTv.isNotEmpty()) add(HomeTabSection("tv_on_air", "Currently On Air", onAirTv))
                if (recTv.isNotEmpty()) add(HomeTabSection("tv_rec", "Recommended TV Shows", recTv))
            }
            return@coroutineScope ApiResult.Success(HomeTabFeedData(tab, hero, sections))
        }

        // Strict genre tabs (Action, Comedy, Drama, Thriller, Sci-Fi, Horror, Romance, Animation, Documentary, Kids)
        val movieGenreParam = tab.movieGenreIds.joinToString("|")
        val tvGenreParam = tab.tvGenreIds.joinToString("|")
        val movieExclude = tab.excludeMovieGenres?.let { "&without_genres=$it" }.orEmpty()
        val tvExclude = tab.excludeTvGenres?.let { "&without_genres=$it" }.orEmpty()
        val tvKeywordIds = tab.tvKeywordQuery?.let { getCachedKeywordIds(it) }.orEmpty()
        val tvKeywordParam = tvKeywordIds.joinToString("|").takeIf { it.isNotBlank() }?.let { "&with_keywords=$it" }.orEmpty()
        val movieMinVotes = if (tab == HomeTab.DOCUMENTARY) 80 else 250
        val tvMinVotes = if (tab == HomeTab.DOCUMENTARY || tab == HomeTab.KIDS) 40 else 120

        val topMovieDeferred = async {
            tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=vote_average.desc&vote_count.gte=$movieMinVotes&page=$topPage")
        }
        val popMovieDeferred = async {
            tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=popularity.desc&page=$primaryPage")
        }
        val topTvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude$tvKeywordParam&sort_by=vote_average.desc&vote_count.gte=$tvMinVotes&page=$topPage")
        }
        val popTvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude$tvKeywordParam&sort_by=popularity.desc&page=$primaryPage")
        }

        val topMovieRes = topMovieDeferred.await()
        val popMovieRes = popMovieDeferred.await()
        val topTvRes = topTvDeferred.await()
        val popTvRes = popTvDeferred.await()

        if (topMovieRes is ApiResult.MissingToken || popMovieRes is ApiResult.MissingToken ||
            topTvRes is ApiResult.MissingToken || popTvRes is ApiResult.MissingToken
        ) {
            return@coroutineScope ApiResult.MissingToken
        }

        val topMovies = (topMovieRes as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }

        val popMovies = (popMovieRes as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }

        var topTv = (topTvRes as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }

        var popTv = (popTvRes as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }

        // If keyword-narrowed TV query (e.g. Horror/Romance TV) returned sparse results, fallback strictly to genre-only TV discover
        if (tvKeywordParam.isNotBlank() && (topTv.size < 4 || popTv.size < 4)) {
            val fbTopDeferred = if (topTv.size < 4) {
                async {
                    tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude&sort_by=vote_average.desc&vote_count.gte=$tvMinVotes&page=$topPage")
                }
            } else null
            val fbPopDeferred = if (popTv.size < 4) {
                async {
                    tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude&sort_by=popularity.desc&page=$primaryPage")
                }
            } else null

            fbTopDeferred?.await()?.let { fb ->
                val extra = (fb as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { tab.matchesStrict(it) }
                topTv = (topTv + extra).distinctBy { it.uniqueKey }
            }
            fbPopDeferred?.await()?.let { fb ->
                val extra = (fb as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { tab.matchesStrict(it) }
                popTv = (popTv + extra).distinctBy { it.uniqueKey }
            }
        }

        // Strict page-1 recovery if a rotated page came back empty for niche genres
        var finalPopMovies = popMovies
        var finalTopMovies = topMovies
        if (primaryPage > 1 && finalPopMovies.isEmpty()) {
            val fb = tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=popularity.desc&page=1")
            finalPopMovies = (fb as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "movie") }
                .orEmpty()
                .filter { tab.matchesStrict(it) }
        }
        if (topPage > 1 && finalTopMovies.isEmpty()) {
            val fb = tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=vote_average.desc&vote_count.gte=40&page=1")
            finalTopMovies = (fb as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "movie") }
                .orEmpty()
                .filter { tab.matchesStrict(it) }
        }
        if (primaryPage > 1 && popTv.isEmpty()) {
            val fb = tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude&sort_by=popularity.desc&page=1")
            popTv = (fb as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "tv") }
                .orEmpty()
                .filter { tab.matchesStrict(it) }
        }

        val allEmpty = finalTopMovies.isEmpty() && finalPopMovies.isEmpty() && topTv.isEmpty() && popTv.isEmpty()
        if (allEmpty && topMovieRes is ApiResult.Error && popMovieRes is ApiResult.Error &&
            topTvRes is ApiResult.Error && popTvRes is ApiResult.Error
        ) {
            return@coroutineScope ApiResult.Error(popMovieRes.message)
        }

        val topMerged = rotateWithSeed(interleaveLists(finalTopMovies, topTv), rngSeed + 1, takeTopPool = 16)
        val trendMoviesShuffled = rotateWithSeed(finalPopMovies, rngSeed + 2, takeTopPool = 14)
        val trendTvShuffled = rotateWithSeed(popTv, rngSeed + 3, takeTopPool = 14)
        val popularMerged = rotateWithSeed(
            interleaveLists(trendMoviesShuffled.drop(4) + trendMoviesShuffled.take(4), trendTvShuffled.drop(4) + trendTvShuffled.take(4)),
            rngSeed + 4,
            takeTopPool = 16,
        )

        val hero = buildHeroPool(
            interleaveLists(trendMoviesShuffled, trendTvShuffled) + topMerged,
            rngSeed,
        )

        val label = tab.label
        val extraNewMovieRes = async {
            tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=primary_release_date.desc&vote_count.gte=20&page=1")
        }
        val extraNewTvRes = async {
            tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude&sort_by=first_air_date.desc&vote_count.gte=15&page=1")
        }
        val newMovies = (extraNewMovieRes.await() as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }
        val newTv = (extraNewTvRes.await() as? ApiResult.Success)?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv") }
            .orEmpty()
            .filter { tab.matchesStrict(it) }
        val newReleases = interleaveLists(newMovies, newTv)
        val criticallyAcclaimed = (finalTopMovies + topTv)
            .sortedByDescending { it.voteAverage }
            .distinctBy { it.uniqueKey }

        val sections = buildList {
            if (topMerged.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_top", "Top Rated $label", topMerged, showTypeBadge = true))
            }
            if (trendMoviesShuffled.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_movies", "Trending $label Movies", trendMoviesShuffled))
            }
            if (trendTvShuffled.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_tv", "Trending $label Series", trendTvShuffled))
            }
            if (newReleases.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_new", "New $label Releases", newReleases, showTypeBadge = true))
            }
            if (popularMerged.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_popular", "Popular $label", popularMerged, showTypeBadge = true))
            }
            if (criticallyAcclaimed.isNotEmpty()) {
                add(HomeTabSection("${tab.name}_acclaimed", "Critically Acclaimed $label", criticallyAcclaimed, showTypeBadge = true))
            }
        }

        ApiResult.Success(HomeTabFeedData(tab = tab, heroItems = hero, sections = sections))
    }

    suspend fun loadHomeDiscoverPage(
        tab: HomeTab,
        page: Int,
        refreshSeed: Int = 0,
    ): ApiResult<SearchPageResult> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken
        val safePage = page.coerceIn(1, 50)
        when (tab) {
            HomeTab.ALL -> getTrendingAllPage(page = safePage)
            HomeTab.MOVIE -> {
                val res = tmdbFetch("/discover/movie?sort_by=popularity.desc&page=$safePage")
                when (res) {
                    is ApiResult.MissingToken -> ApiResult.MissingToken
                    is ApiResult.Error -> ApiResult.Error(res.message)
                    is ApiResult.Success -> {
                        val totalPages = res.data.optInt("total_pages", 1).coerceAtLeast(1)
                        val items = res.data.optJSONArray("results")
                            ?.let { parseMediaList(it, forcedMediaType = "movie") }
                            .orEmpty()
                        ApiResult.Success(SearchPageResult(items, safePage, safePage < totalPages && items.isNotEmpty()))
                    }
                }
            }
            HomeTab.TV_SHOW -> {
                val res = tmdbFetch("/discover/tv?sort_by=popularity.desc&page=$safePage")
                when (res) {
                    is ApiResult.MissingToken -> ApiResult.MissingToken
                    is ApiResult.Error -> ApiResult.Error(res.message)
                    is ApiResult.Success -> {
                        val totalPages = res.data.optInt("total_pages", 1).coerceAtLeast(1)
                        val items = res.data.optJSONArray("results")
                            ?.let { parseMediaList(it, forcedMediaType = "tv") }
                            .orEmpty()
                        ApiResult.Success(SearchPageResult(items, safePage, safePage < totalPages && items.isNotEmpty()))
                    }
                }
            }
            else -> {
                val movieGenreParam = tab.movieGenreIds.joinToString("|")
                val tvGenreParam = tab.tvGenreIds.joinToString("|")
                val movieExclude = tab.excludeMovieGenres?.let { "&without_genres=$it" }.orEmpty()
                val tvExclude = tab.excludeTvGenres?.let { "&without_genres=$it" }.orEmpty()
                val mDef = async {
                    tmdbFetch("/discover/movie?with_genres=$movieGenreParam$movieExclude&sort_by=popularity.desc&page=$safePage")
                }
                val tDef = async {
                    tmdbFetch("/discover/tv?with_genres=$tvGenreParam$tvExclude&sort_by=popularity.desc&page=$safePage")
                }
                val mRes = mDef.await()
                val tRes = tDef.await()
                if (mRes is ApiResult.MissingToken || tRes is ApiResult.MissingToken) {
                    return@coroutineScope ApiResult.MissingToken
                }
                val mPages = (mRes as? ApiResult.Success)?.data?.optInt("total_pages", 1) ?: 0
                val tPages = (tRes as? ApiResult.Success)?.data?.optInt("total_pages", 1) ?: 0
                val movies = (mRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "movie") }
                    .orEmpty()
                    .filter { tab.matchesStrict(it) }
                val tv = (tRes as? ApiResult.Success)?.data?.optJSONArray("results")
                    ?.let { parseMediaList(it, forcedMediaType = "tv") }
                    .orEmpty()
                    .filter { tab.matchesStrict(it) }
                if (movies.isEmpty() && tv.isEmpty() && mRes is ApiResult.Error && tRes is ApiResult.Error) {
                    return@coroutineScope ApiResult.Error(mRes.message)
                }
                val merged = interleaveLists(movies, tv)
                ApiResult.Success(
                    SearchPageResult(
                        items = merged,
                        page = safePage,
                        hasMorePages = safePage < maxOf(mPages, tPages, 1) && merged.isNotEmpty(),
                    )
                )
            }
        }
    }

    suspend fun discoverByGenre(movieGenreId: Int, tvGenreId: Int): ApiResult<List<MediaItem>> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken
        val moviesDeferred = async {
            tmdbFetch("/discover/movie?with_genres=$movieGenreId&sort_by=popularity.desc&vote_count.gte=40&page=1")
        }
        val tvDeferred = async {
            tmdbFetch("/discover/tv?with_genres=$tvGenreId&sort_by=popularity.desc&vote_count.gte=30&page=1")
        }
        val moviesRes = moviesDeferred.await()
        val tvRes = tvDeferred.await()
        if (moviesRes is ApiResult.MissingToken || tvRes is ApiResult.MissingToken) {
            return@coroutineScope ApiResult.MissingToken
        }
        var movies = (moviesRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 15) }
            .orEmpty()
        var tv = (tvRes as? ApiResult.Success)
            ?.data?.optJSONArray("results")
            ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 15) }
            .orEmpty()

        // Retry without vote_count threshold only if both came back empty
        if (movies.isEmpty() && tv.isEmpty()) {
            val fallbackMovies = async {
                tmdbFetch("/discover/movie?with_genres=$movieGenreId&sort_by=popularity.desc&page=1")
            }
            val fallbackTv = async {
                tmdbFetch("/discover/tv?with_genres=$tvGenreId&sort_by=popularity.desc&page=1")
            }
            movies = (fallbackMovies.await() as? ApiResult.Success)
                ?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "movie", limit = 12) }
                .orEmpty()
            tv = (fallbackTv.await() as? ApiResult.Success)
                ?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "tv", limit = 12) }
                .orEmpty()
        }

        if (movies.isEmpty() && tv.isEmpty() && moviesRes is ApiResult.Error && tvRes is ApiResult.Error) {
            return@coroutineScope ApiResult.Error(moviesRes.message)
        }
        val merged = mutableListOf<MediaItem>()
        val max = maxOf(movies.size, tv.size)
        for (i in 0 until max) {
            if (i < movies.size) merged.add(movies[i])
            if (i < tv.size) merged.add(tv[i])
        }
        ApiResult.Success(merged.take(24))
    }

    suspend fun loadHomeFeed(
        recentSeed: MediaItem? = null,
        refreshSeed: Int = 0,
    ): ApiResult<HomeFeedData> = coroutineScope {
        if (!hasValidToken()) return@coroutineScope ApiResult.MissingToken

        val topPage = 1 + (kotlin.math.abs(refreshSeed) % 3)
        val trendPage = 1 + (kotlin.math.abs(refreshSeed + 1) % 2)
        val kidsPage = 1 + (kotlin.math.abs(refreshSeed + 2) % 3)

        val topRatedDeferred = async { getTopRatedMerged(page = topPage) }
        val trendingMoviesDeferred = async { getTrendingMovies(page = trendPage) }
        val trendingTvDeferred = async { getTrendingTv(page = trendPage) }
        val kidsDeferred = async { getKidsContent(page = kidsPage) }
        val nowPlayingDeferred = async { tmdbFetch("/movie/now_playing?page=1") }
        val popularMoviesDeferred = async { tmdbFetch("/movie/popular?page=$topPage") }
        val popularTvDeferred = async { tmdbFetch("/tv/popular?page=$topPage") }
        val airingTodayDeferred = async { tmdbFetch("/tv/airing_today?page=1") }

        val topRatedRes = topRatedDeferred.await()
        val trendingMoviesRes = trendingMoviesDeferred.await()
        val trendingTvRes = trendingTvDeferred.await()
        val kidsRes = kidsDeferred.await()
        val nowPlayingRes = nowPlayingDeferred.await()
        val popularMoviesRes = popularMoviesDeferred.await()
        val popularTvRes = popularTvDeferred.await()
        val airingTodayRes = airingTodayDeferred.await()

        if (topRatedRes is ApiResult.MissingToken ||
            trendingMoviesRes is ApiResult.MissingToken ||
            trendingTvRes is ApiResult.MissingToken
        ) {
            return@coroutineScope ApiResult.MissingToken
        }

        val topRated = rotateWithSeed(
            (topRatedRes as? ApiResult.Success)?.data.orEmpty(),
            refreshSeed + 11,
            takeTopPool = 16,
        )
        val trendingMovies = rotateWithSeed(
            (trendingMoviesRes as? ApiResult.Success)?.data.orEmpty(),
            refreshSeed + 23,
            takeTopPool = 14,
        )
        val trendingTv = rotateWithSeed(
            (trendingTvRes as? ApiResult.Success)?.data.orEmpty(),
            refreshSeed + 37,
            takeTopPool = 14,
        )
        val kidsItems = rotateWithSeed(
            (kidsRes as? ApiResult.Success)?.data.orEmpty(),
            refreshSeed + 47,
            takeTopPool = 14,
        )
        val nowPlayingMovies = rotateWithSeed(
            (nowPlayingRes as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "movie") }
                .orEmpty(),
            refreshSeed + 53,
            takeTopPool = 14,
        )
        val popularMovies = rotateWithSeed(
            (popularMoviesRes as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "movie") }
                .orEmpty(),
            refreshSeed + 61,
            takeTopPool = 14,
        )
        val popularTv = rotateWithSeed(
            (popularTvRes as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "tv") }
                .orEmpty(),
            refreshSeed + 67,
            takeTopPool = 14,
        )
        val airingTodayTv = rotateWithSeed(
            (airingTodayRes as? ApiResult.Success)?.data?.optJSONArray("results")
                ?.let { parseMediaList(it, forcedMediaType = "tv") }
                .orEmpty(),
            refreshSeed + 71,
            takeTopPool = 14,
        )

        if (topRated.isEmpty() && trendingMovies.isEmpty() && trendingTv.isEmpty()) {
            val errorMsg = (topRatedRes as? ApiResult.Error)?.message
                ?: (trendingMoviesRes as? ApiResult.Error)?.message
                ?: (trendingTvRes as? ApiResult.Error)?.message
                ?: "Unable to load content from TMDB."
            return@coroutineScope ApiResult.Error(errorMsg)
        }

        val heroCandidates = interleaveLists(trendingMovies, trendingTv)
        val featured = heroCandidates.firstOrNull { !it.backdropPath.isNullOrBlank() }
            ?: topRated.firstOrNull { !it.backdropPath.isNullOrBlank() }
            ?: trendingTv.firstOrNull()

        val recommendationSeed = recentSeed ?: featured ?: topRated.firstOrNull()
        val recommended = if (recommendationSeed != null) {
            rotateWithSeed(
                (getRecommendations(recommendationSeed.mediaType, recommendationSeed.id) as? ApiResult.Success)
                    ?.data
                    .orEmpty(),
                refreshSeed + 59,
                takeTopPool = 12,
            )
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
                nowPlayingMovies = nowPlayingMovies,
                popularMovies = popularMovies,
                popularTv = popularTv,
                airingTodayTv = airingTodayTv,
            )
        )
    }

    private fun JSONObject.nonNullString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    suspend fun getPersonDetail(personId: Int): ApiResult<PersonDetail> = coroutineScope {
        val primaryResult = tmdbFetch("/person/$personId?append_to_response=combined_credits")
        if (primaryResult is ApiResult.MissingToken) return@coroutineScope ApiResult.MissingToken

        val baseObj: JSONObject = when (primaryResult) {
            is ApiResult.Success -> primaryResult.data
            is ApiResult.Error -> {
                when (val fallbackPerson = tmdbFetch("/person/$personId")) {
                    is ApiResult.MissingToken -> return@coroutineScope ApiResult.MissingToken
                    is ApiResult.Success -> fallbackPerson.data
                    is ApiResult.Error -> return@coroutineScope ApiResult.Error(primaryResult.message)
                }
            }
            is ApiResult.MissingToken -> return@coroutineScope ApiResult.MissingToken
        }

        val name = baseObj.nonNullString("name") ?: "Unknown"
        val biography = baseObj.nonNullString("biography").orEmpty()
        val birthday = baseObj.nonNullString("birthday")
        val deathday = baseObj.nonNullString("deathday")
        val placeOfBirth = baseObj.nonNullString("place_of_birth")
        val knownForDepartment = baseObj.nonNullString("known_for_department")
        val profilePath = baseObj.nonNullString("profile_path")

        val creditsObj = baseObj.optJSONObject("combined_credits")
        val merged = LinkedHashMap<String, MediaItem>()

        fun collectCredits(arr: JSONArray?, defaultType: String? = null) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val rawType = entry.nonNullString("media_type")?.lowercase()?.takeIf { it == "movie" || it == "tv" }
                val inferredType = rawType ?: defaultType ?: when {
                    entry.nonNullString("name") != null || entry.nonNullString("first_air_date") != null -> "tv"
                    else -> "movie"
                }
                val item = parseMediaObject(entry, forcedMediaType = inferredType) ?: continue
                merged.putIfAbsent(item.uniqueKey, item)
            }
        }

        collectCredits(creditsObj?.optJSONArray("cast"))
        collectCredits(creditsObj?.optJSONArray("crew"))

        // Always fall back to separate movie/tv credit endpoints if combined_credits failed or came back empty
        if (merged.isEmpty()) {
            val movieCreditsDeferred = async { tmdbFetch("/person/$personId/movie_credits") }
            val tvCreditsDeferred = async { tmdbFetch("/person/$personId/tv_credits") }
            val movieRes = movieCreditsDeferred.await()
            val tvRes = tvCreditsDeferred.await()
            if (movieRes is ApiResult.Success) {
                collectCredits(movieRes.data.optJSONArray("cast"), defaultType = "movie")
                collectCredits(movieRes.data.optJSONArray("crew"), defaultType = "movie")
            }
            if (tvRes is ApiResult.Success) {
                collectCredits(tvRes.data.optJSONArray("cast"), defaultType = "tv")
                collectCredits(tvRes.data.optJSONArray("crew"), defaultType = "tv")
            }
        }

        val sortedCredits = merged.values.sortedWith(
            compareByDescending<MediaItem> { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
                .thenByDescending { it.popularity }
                .thenByDescending { it.voteCount }
        )

        ApiResult.Success(
            PersonDetail(
                id = baseObj.optInt("id", personId),
                name = name,
                biography = biography,
                birthday = birthday,
                deathday = deathday,
                placeOfBirth = placeOfBirth,
                knownForDepartment = knownForDepartment,
                profilePath = profilePath,
                credits = sortedCredits,
            )
        )
    }

    private val titleLogoCache = ConcurrentHashMap<String, String>()

    suspend fun getTitleLogoUrl(mediaType: String, id: Int): String? {
        val safeType = if (mediaType == "tv") "tv" else "movie"
        val cacheKey = "${safeType}_$id"
        titleLogoCache[cacheKey]?.let { cached ->
            return cached.ifEmpty { null }
        }
        return when (val res = tmdbFetch("/$safeType/$id/images?include_image_language=en,null")) {
            is ApiResult.Success -> {
                val bestPath = pickBestLogoPath(res.data)
                titleLogoCache[cacheKey] = bestPath.orEmpty()
                bestPath?.let { "https://image.tmdb.org/t/p/w500$it" }
            }
            else -> null
        }
    }

    private fun pickBestLogoPath(imagesObj: JSONObject?): String? {
        val logos = imagesObj?.optJSONArray("logos") ?: return null
        var bestPath: String? = null
        var bestScore = -1.0
        for (i in 0 until logos.length()) {
            val logo = logos.optJSONObject(i) ?: continue
            val path = logo.optString("file_path").takeIf { it.isNotBlank() && it != "null" } ?: continue
            val lower = path.lowercase()
            if (lower.endsWith(".svg")) continue
            val lang = logo.optString("iso_639_1").takeIf { it.isNotBlank() && it != "null" }
            val width = logo.optInt("width", 0)
            val height = logo.optInt("height", 0)
            if (width < 80 || height <= 0) continue
            val aspect = width.toDouble() / height.toDouble()
            // Avoid super-tall square icons; prefer crisp horizontal wordmark logos
            if (aspect < 1.05 || aspect > 8.5) continue
            val langBonus = when (lang) {
                "en" -> 100.0
                null -> 60.0
                else -> 10.0
            }
            val voteBonus = logo.optDouble("vote_average", 0.0) * 2.0
            val sizeBonus = (width.coerceAtMost(1200) / 100.0)
            val score = langBonus + voteBonus + sizeBonus
            if (score > bestScore) {
                bestScore = score
                bestPath = path
            }
        }
        return bestPath
    }

    suspend fun getMediaDetail(mediaType: String, id: Int): ApiResult<MediaDetail> {
        val safeType = if (mediaType == "tv") "tv" else "movie"
        val endpoint = "/$safeType/$id?append_to_response=external_ids,credits,videos,images&include_image_language=en,null"
        return when (val result = tmdbFetch(endpoint)) {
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

                val videosArray = obj.optJSONObject("videos")?.optJSONArray("results") ?: JSONArray()
                val trailers = buildList {
                    for (i in 0 until videosArray.length()) {
                        val v = videosArray.optJSONObject(i) ?: continue
                        val site = v.optString("site").orEmpty()
                        val type = v.optString("type").orEmpty()
                        val key = v.optString("key").takeIf { it.isNotBlank() && it != "null" } ?: continue
                        if (!site.equals("YouTube", ignoreCase = true)) continue
                        if (!type.equals("Trailer", ignoreCase = true) && !type.equals("Teaser", ignoreCase = true)) continue
                        val name = v.optString("name").ifBlank { type }
                        add(
                            TrailerItem(
                                key = key,
                                name = name,
                                site = site,
                                type = type,
                                official = v.optBoolean("official", false),
                            )
                        )
                    }
                }.sortedWith(
                    compareByDescending<TrailerItem> { it.type.equals("Trailer", ignoreCase = true) }
                        .thenByDescending { it.official }
                ).distinctBy { it.key }.take(6)

                val logoPath = pickBestLogoPath(obj.optJSONObject("images"))
                titleLogoCache["${safeType}_$id"] = logoPath.orEmpty()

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
                        trailers = trailers,
                        logoPath = logoPath,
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
        val type = forcedMediaType ?: obj.nonNullString("media_type")?.lowercase()?.takeIf { it == "movie" || it == "tv" } ?: "movie"
        val title = if (type == "tv") {
            obj.nonNullString("name")
                ?: obj.nonNullString("original_name")
                ?: obj.nonNullString("title")
                ?: obj.nonNullString("original_title")
        } else {
            obj.nonNullString("title")
                ?: obj.nonNullString("original_title")
                ?: obj.nonNullString("name")
                ?: obj.nonNullString("original_name")
        } ?: return null

        val releaseDate = if (type == "tv") {
            obj.nonNullString("first_air_date") ?: obj.nonNullString("release_date")
        } else {
            obj.nonNullString("release_date") ?: obj.nonNullString("first_air_date")
        }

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
            overview = obj.nonNullString("overview").orEmpty(),
            posterPath = obj.nonNullString("poster_path"),
            backdropPath = obj.nonNullString("backdrop_path"),
            releaseDate = releaseDate,
            voteAverage = obj.optDouble("vote_average", 0.0),
            voteCount = obj.optInt("vote_count", 0),
            genreIds = genreIds,
            originalLanguage = obj.nonNullString("original_language"),
            popularity = obj.optDouble("popularity", 0.0),
        ).also(::indexItem)
    }
}
