package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiResult
import com.example.data.MediaItem
import com.example.data.PreferencesRepository
import com.example.data.TmdbRepository
import com.example.data.WatchHistoryEntry
import com.example.ui.screens.AUTO_SOURCE_ID
import com.example.ui.screens.DetailUiState
import com.example.ui.screens.HomeUiState
import com.example.ui.screens.PlayerLaunchArgs
import com.example.ui.screens.SearchUiState
import com.example.ui.screens.netflikMoods
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    SEARCH,
    WATCHLIST,
    SETTINGS,
}

sealed interface AppOverlay {
    data class Detail(val item: MediaItem) : AppOverlay
    data class Player(val args: PlayerLaunchArgs) : AppOverlay
    data class SectionList(val title: String, val items: List<MediaItem>) : AppOverlay
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val tmdbRepository = TmdbRepository()
    private val prefsRepository = PreferencesRepository(application.applicationContext)

    val watchlist: StateFlow<List<MediaItem>> = prefsRepository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntry>> = prefsRepository.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentSearches: StateFlow<List<String>> = prefsRepository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferredSourceId: StateFlow<String> = prefsRepository.preferredSourceId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AUTO_SOURCE_ID)

    val customTmdbToken: StateFlow<String> = prefsRepository.customTmdbToken
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val autoplayNext: StateFlow<Boolean> = prefsRepository.autoplayNext
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val profileIndex: StateFlow<Int> = prefsRepository.profileIndex
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val darkMode: StateFlow<Boolean> = prefsRepository.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val hasDefaultToken: Boolean
        get() {
            val defaultToken = com.example.player.StreamSources.TMDB_READ_TOKEN.trim()
            return defaultToken.isNotBlank() &&
                defaultToken != "PASTE_YOUR_TMDB_READ_ACCESS_TOKEN_HERE" &&
                defaultToken != "MY_TMDB_READ_TOKEN"
        }

    private val _showTokenDialog = MutableStateFlow(false)
    val showTokenDialog: StateFlow<Boolean> = _showTokenDialog.asStateFlow()

    private val _isSavingToken = MutableStateFlow(false)
    val isSavingToken: StateFlow<Boolean> = _isSavingToken.asStateFlow()

    private val _tokenError = MutableStateFlow<String?>(null)
    val tokenError: StateFlow<String?> = _tokenError.asStateFlow()

    private val _selectedTab = MutableStateFlow(MainTab.HOME)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _overlayStack = MutableStateFlow<List<AppOverlay>>(emptyList())
    val overlayStack: StateFlow<List<AppOverlay>> = _overlayStack.asStateFlow()

    private val _homeState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _selectedHomeCategory = MutableStateFlow<String?>(null)
    val selectedHomeCategory: StateFlow<String?> = _selectedHomeCategory.asStateFlow()

    private val _homeCategoryItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val homeCategoryItems: StateFlow<List<MediaItem>> = _homeCategoryItems.asStateFlow()

    private val _isLoadingHomeCategory = MutableStateFlow(false)
    val isLoadingHomeCategory: StateFlow<Boolean> = _isLoadingHomeCategory.asStateFlow()

    private val _moodBackdrops = MutableStateFlow<Map<String, String>>(emptyMap())
    val moodBackdrops: StateFlow<Map<String, String>> = _moodBackdrops.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var episodesJob: Job? = null
    private var homeCategoryJob: Job? = null

    init {
        viewModelScope.launch {
            val savedToken = prefsRepository.customTmdbToken.first()
            tmdbRepository.updateCustomToken(savedToken)
            loadHome()
        }
    }

    fun openTokenDialog() {
        _tokenError.value = null
        _showTokenDialog.value = true
    }

    fun dismissTokenDialog() {
        if (!_isSavingToken.value) {
            _tokenError.value = null
            _showTokenDialog.value = false
        }
    }

    fun saveTmdbToken(rawToken: String) {
        val trimmed = rawToken.trim()
        val normalized = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
        if (normalized.isBlank()) {
            _tokenError.value = "Please enter a valid TMDB Read Access Token."
            return
        }

        viewModelScope.launch {
            _isSavingToken.value = true
            _tokenError.value = null
            when (val validation = tmdbRepository.validateToken(normalized)) {
                is ApiResult.Success -> {
                    prefsRepository.saveTmdbToken(normalized)
                    tmdbRepository.updateCustomToken(normalized)
                    _showTokenDialog.value = false
                    _isSavingToken.value = false
                    loadHome()
                    if (_searchQuery.value.isNotBlank()) {
                        submitSearch(_searchQuery.value)
                    }
                    retryCurrentDetail()
                }
                ApiResult.MissingToken -> {
                    _isSavingToken.value = false
                    _tokenError.value = "That token was rejected by TMDB (HTTP 401). Please check and try again."
                }
                is ApiResult.Error -> {
                    _isSavingToken.value = false
                    _tokenError.value = validation.message
                }
            }
        }
    }

    fun clearTmdbToken() {
        viewModelScope.launch {
            _isSavingToken.value = true
            prefsRepository.clearTmdbToken()
            tmdbRepository.updateCustomToken("")
            _tokenError.value = null
            _showTokenDialog.value = false
            _isSavingToken.value = false
            loadHome()
            if (_searchQuery.value.isNotBlank()) {
                _searchState.value = SearchUiState.Idle
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun loadHome() {
        viewModelScope.launch {
            _homeState.value = HomeUiState.Loading
            val seed = prefsRepository.watchHistory.first().firstOrNull()?.item
            val res = tmdbRepository.loadHomeFeed(seed)
            _homeState.value = when (res) {
                is ApiResult.Success -> {
                    loadMoodBackdropsIfNeeded(res.data.trendingMovies + res.data.topRated + res.data.trendingTv)
                    HomeUiState.Success(res.data)
                }
                ApiResult.MissingToken -> HomeUiState.MissingToken
                is ApiResult.Error -> HomeUiState.Error(res.message)
            }
        }
    }

    private var moodBackdropsJob: Job? = null

    private fun loadMoodBackdropsIfNeeded(fallbackPool: List<MediaItem>) {
        if (_moodBackdrops.value.size >= netflikMoods.size || moodBackdropsJob?.isActive == true) return
        // Seed immediately from home feed so cards never look blank
        val poolWithImages = fallbackPool.filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
        if (_moodBackdrops.value.isEmpty() && poolWithImages.isNotEmpty()) {
            val seeded = LinkedHashMap<String, String>()
            netflikMoods.forEachIndexed { idx, mood ->
                val url = poolWithImages[idx % poolWithImages.size].let { it.backdropUrl ?: it.posterUrl }
                if (!url.isNullOrBlank()) seeded[mood.name] = url
            }
            _moodBackdrops.value = seeded
        }
        // Upgrade each mood card with a real matching TMDB movie backdrop in parallel
        moodBackdropsJob = viewModelScope.launch {
            val updated = LinkedHashMap<String, String>(_moodBackdrops.value)
            val usedUrls = mutableSetOf<String>()
            val jobs = netflikMoods.map { mood ->
                mood to async { tmdbRepository.discoverByGenre(mood.movieGenreId, mood.tvGenreId) }
            }
            jobs.forEach { (mood, deferred) ->
                val items = (deferred.await() as? ApiResult.Success)?.data.orEmpty()
                val chosen = items.firstOrNull { item ->
                    val url = item.backdropUrl ?: item.posterUrl
                    !url.isNullOrBlank() && url !in usedUrls
                } ?: items.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                val finalUrl = chosen?.backdropUrl ?: chosen?.posterUrl
                if (!finalUrl.isNullOrBlank()) {
                    updated[mood.name] = finalUrl
                    usedUrls.add(finalUrl)
                }
            }
            _moodBackdrops.value = updated
        }
    }

    fun selectHomeCategory(name: String, movieGenreId: Int, tvGenreId: Int) {
        homeCategoryJob?.cancel()
        _selectedHomeCategory.value = name
        _isLoadingHomeCategory.value = true
        _homeCategoryItems.value = emptyList()
        homeCategoryJob = viewModelScope.launch {
            when (val res = tmdbRepository.discoverByGenre(movieGenreId, tvGenreId)) {
                is ApiResult.Success -> _homeCategoryItems.value = res.data
                ApiResult.MissingToken -> _homeState.value = HomeUiState.MissingToken
                is ApiResult.Error -> _homeCategoryItems.value = emptyList()
            }
            _isLoadingHomeCategory.value = false
        }
    }

    fun clearHomeCategory() {
        homeCategoryJob?.cancel()
        _selectedHomeCategory.value = null
        _homeCategoryItems.value = emptyList()
        _isLoadingHomeCategory.value = false
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()
        if (newQuery.trim().isEmpty()) {
            _searchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            delay(380)
            executeSearch(newQuery, saveHistory = false)
        }
    }

    fun submitSearch(query: String) {
        searchJob?.cancel()
        if (query.trim().isEmpty()) {
            _searchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            executeSearch(query, saveHistory = true)
        }
    }

    private suspend fun executeSearch(query: String, saveHistory: Boolean) {
        _searchState.value = SearchUiState.Loading
        when (val result = tmdbRepository.searchMultiSmart(query)) {
            is ApiResult.Success -> {
                _searchState.value = SearchUiState.Success(
                    results = result.data.items,
                    usedFuzzyFallback = result.data.usedFuzzyFallback,
                    searchedQuery = query.trim(),
                )
                if (saveHistory && result.data.items.isNotEmpty()) {
                    prefsRepository.addRecentSearch(query)
                }
            }
            ApiResult.MissingToken -> _searchState.value = SearchUiState.MissingToken
            is ApiResult.Error -> _searchState.value = SearchUiState.Error(result.message)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            prefsRepository.clearRecentSearches()
        }
    }

    fun searchByMood(name: String, movieGenreId: Int, tvGenreId: Int) {
        searchJob?.cancel()
        _searchQuery.value = name
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val textSearchDeferred = async { tmdbRepository.searchMultiSmart(name) }
            val genreDeferred = async { tmdbRepository.discoverByGenre(movieGenreId, tvGenreId) }

            val textRes = textSearchDeferred.await()
            val genreRes = genreDeferred.await()

            if (textRes is ApiResult.MissingToken && genreRes is ApiResult.MissingToken) {
                _searchState.value = SearchUiState.MissingToken
                return@launch
            }

            val merged = LinkedHashMap<String, MediaItem>()
            (genreRes as? ApiResult.Success)?.data.orEmpty().forEach { merged.putIfAbsent(it.uniqueKey, it) }
            (textRes as? ApiResult.Success)?.data?.items.orEmpty().forEach { merged.putIfAbsent(it.uniqueKey, it) }

            _searchState.value = if (merged.isNotEmpty()) {
                prefsRepository.addRecentSearch(name)
                SearchUiState.Success(
                    results = merged.values.toList(),
                    usedFuzzyFallback = false,
                    searchedQuery = name,
                )
            } else if (genreRes is ApiResult.Error) {
                SearchUiState.Error(genreRes.message)
            } else if (textRes is ApiResult.Error) {
                SearchUiState.Error(textRes.message)
            } else {
                SearchUiState.Success(
                    results = emptyList(),
                    usedFuzzyFallback = false,
                    searchedQuery = name,
                )
            }
        }
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAutoplayNext(enabled)
        }
    }

    fun setProfileIndex(index: Int) {
        viewModelScope.launch {
            prefsRepository.setProfileIndex(index)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setDarkMode(enabled)
        }
    }

    fun setDefaultSource(sourceId: String) {
        viewModelScope.launch {
            prefsRepository.savePreferredSource(sourceId)
        }
    }

    fun openDetail(item: MediaItem) {
        _overlayStack.value = _overlayStack.value + AppOverlay.Detail(item)
        loadDetailFor(item)
    }

    fun openSectionList(title: String, items: List<MediaItem>) {
        if (items.isNotEmpty()) {
            _overlayStack.value = _overlayStack.value + AppOverlay.SectionList(title, items)
        }
    }

    fun retryCurrentDetail() {
        val current = _overlayStack.value.lastOrNull() as? AppOverlay.Detail ?: return
        loadDetailFor(current.item)
    }

    private fun loadDetailFor(item: MediaItem) {
        detailJob?.cancel()
        episodesJob?.cancel()
        _detailState.value = DetailUiState.Loading

        detailJob = viewModelScope.launch {
            val detailDeferred = async { tmdbRepository.getMediaDetail(item.mediaType, item.id) }
            val recsDeferred = async { tmdbRepository.getRecommendations(item.mediaType, item.id) }

            val detailRes = detailDeferred.await()
            val recsRes = recsDeferred.await()

            when (detailRes) {
                ApiResult.MissingToken -> _detailState.value = DetailUiState.MissingToken
                is ApiResult.Error -> _detailState.value = DetailUiState.Error(detailRes.message)
                is ApiResult.Success -> {
                    val detail = detailRes.data
                    val recommendations = (recsRes as? ApiResult.Success)?.data.orEmpty()
                    val firstSeason = detail.seasons.firstOrNull()?.seasonNumber ?: 1
                    val shouldLoadEpisodes = !detail.item.isMovie && detail.seasons.isNotEmpty()

                    _detailState.value = DetailUiState.Success(
                        detail = detail,
                        recommendations = recommendations,
                        selectedSeason = firstSeason,
                        isLoadingEpisodes = shouldLoadEpisodes,
                    )

                    if (shouldLoadEpisodes) {
                        loadSeasonEpisodes(detail.item.id, firstSeason)
                    }
                }
            }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        val current = _detailState.value as? DetailUiState.Success ?: return
        if (current.selectedSeason == seasonNumber && current.episodes.isNotEmpty()) return
        _detailState.value = current.copy(
            selectedSeason = seasonNumber,
            episodes = emptyList(),
            isLoadingEpisodes = true,
        )
        loadSeasonEpisodes(current.detail.item.id, seasonNumber)
    }

    private fun loadSeasonEpisodes(tvId: Int, seasonNumber: Int) {
        episodesJob?.cancel()
        episodesJob = viewModelScope.launch {
            val res = tmdbRepository.getSeasonEpisodes(tvId, seasonNumber)
            val current = _detailState.value as? DetailUiState.Success ?: return@launch
            if (current.detail.item.id != tvId || current.selectedSeason != seasonNumber) return@launch
            _detailState.value = current.copy(
                episodes = (res as? ApiResult.Success)?.data.orEmpty(),
                isLoadingEpisodes = false,
            )
        }
    }

    fun openPlayer(
        item: MediaItem,
        season: Int = 1,
        episode: Int = 1,
        imdbId: String? = null,
        totalEpisodesInSeason: Int = 1,
    ) {
        viewModelScope.launch {
            val sourceId = prefsRepository.preferredSourceId.first()
            val args = PlayerLaunchArgs(
                item = item,
                season = season,
                episode = episode,
                imdbId = imdbId,
                totalEpisodesInSeason = totalEpisodesInSeason.coerceAtLeast(episode),
                initialSourceId = sourceId,
            )
            _overlayStack.value = _overlayStack.value + AppOverlay.Player(args)
            prefsRepository.recordWatchHistory(item, season, episode, sourceId)

            // Resolve IMDb ID / episode count in background for quick-launch players
            if (imdbId.isNullOrBlank() || (!item.isMovie && totalEpisodesInSeason <= 1)) {
                enrichActivePlayerArgs(item, season)
            }
        }
    }

    private suspend fun enrichActivePlayerArgs(item: MediaItem, season: Int) {
        val detail = (tmdbRepository.getMediaDetail(item.mediaType, item.id) as? ApiResult.Success)?.data
            ?: return
        val seasonCount = if (!item.isMovie) {
            detail.seasons.find { it.seasonNumber == season }?.episodeCount ?: 1
        } else {
            1
        }
        val stack = _overlayStack.value
        val top = stack.lastOrNull() as? AppOverlay.Player ?: return
        if (top.args.item.uniqueKey != item.uniqueKey) return

        val updatedArgs = top.args.copy(
            imdbId = detail.imdbId ?: top.args.imdbId,
            totalEpisodesInSeason = maxOf(top.args.totalEpisodesInSeason, seasonCount),
        )
        _overlayStack.value = stack.dropLast(1) + AppOverlay.Player(updatedArgs)
    }

    fun onPlayerSourceChanged(sourceId: String) {
        val top = _overlayStack.value.lastOrNull() as? AppOverlay.Player ?: return
        viewModelScope.launch {
            prefsRepository.savePreferredSource(sourceId)
            prefsRepository.recordWatchHistory(
                item = top.args.item,
                season = top.args.season,
                episode = top.args.episode,
                sourceId = sourceId,
            )
        }
    }

    fun onPlayerEpisodeChanged(season: Int, episode: Int, sourceId: String) {
        val top = _overlayStack.value.lastOrNull() as? AppOverlay.Player ?: return
        viewModelScope.launch {
            prefsRepository.recordWatchHistory(
                item = top.args.item,
                season = season,
                episode = episode,
                sourceId = sourceId,
            )
        }
    }

    fun toggleWatchlist(item: MediaItem) {
        viewModelScope.launch {
            prefsRepository.toggleWatchlist(item)
        }
    }

    fun popOverlay() {
        val stack = _overlayStack.value
        if (stack.isNotEmpty()) {
            val popped = stack.last()
            val newStack = stack.dropLast(1)
            _overlayStack.value = newStack

            // Restore detail state if returning to a Detail screen behind Player
            if (popped is AppOverlay.Detail || popped is AppOverlay.Player) {
                val nextTop = newStack.lastOrNull()
                if (nextTop is AppOverlay.Detail) {
                    val currentDetail = (_detailState.value as? DetailUiState.Success)?.detail?.item
                    if (currentDetail?.uniqueKey != nextTop.item.uniqueKey) {
                        loadDetailFor(nextTop.item)
                    }
                }
            }
        }
    }
}
