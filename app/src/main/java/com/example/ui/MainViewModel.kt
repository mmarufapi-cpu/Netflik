package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiResult
import com.example.data.BucketedSearchRanker
import com.example.data.CastMember
import com.example.data.EpisodeItem
import com.example.data.HomeFeedData
import com.example.data.HomeTab
import com.example.data.HomeTabFeedData
import com.example.data.MediaItem
import com.example.data.PreferencesRepository
import com.example.data.RecommendationEngine
import com.example.data.SearchIntent
import com.example.data.SeasonSummary
import com.example.data.TmdbRepository
import com.example.data.WatchHistoryEntry
import com.example.download.DownloadEntry
import com.example.download.HlsMovieDownloader
import com.example.download.MovieDownloadService
import com.example.tv.IptvRepository
import com.example.tv.TvUiState
import com.example.ui.screens.AUTO_SOURCE_ID
import com.example.ui.screens.DetailUiState
import com.example.ui.screens.HomeUiState
import com.example.ui.screens.PersonUiState
import com.example.ui.screens.PlayerLaunchArgs
import com.example.ui.screens.SearchUiState
import com.example.ui.screens.netflikMoods
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

enum class MainTab {
    HOME,
    SEARCH,
    WATCHLIST,
    SETTINGS,
}

sealed interface AppOverlay {
    data class Detail(val item: MediaItem) : AppOverlay
    data class Player(val args: PlayerLaunchArgs) : AppOverlay
    data class OfflinePlayer(val entry: DownloadEntry) : AppOverlay
    data class SectionList(val title: String, val items: List<MediaItem>) : AppOverlay
    data class Person(val member: CastMember) : AppOverlay
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val tmdbRepository = TmdbRepository()
    private val iptvRepository = IptvRepository(cacheDir = application.applicationContext.cacheDir)
    private val prefsRepository = PreferencesRepository(application.applicationContext)

    val watchlist: StateFlow<List<MediaItem>> = prefsRepository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntry>> = prefsRepository.watchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads: StateFlow<List<DownloadEntry>> = HlsMovieDownloader.downloads

    val recentSearches: StateFlow<List<String>> = prefsRepository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tvRecentSearches: StateFlow<List<String>> = prefsRepository.tvRecentSearches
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

    private val _themeMode = MutableStateFlow("dark")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _lastAppMode = MutableStateFlow("movie")
    val lastAppMode: StateFlow<String> = _lastAppMode.asStateFlow()

    private val _startupReady = MutableStateFlow(false)
    val startupReady: StateFlow<Boolean> = _startupReady.asStateFlow()

    val tvFavorites: StateFlow<Set<String>> = prefsRepository.tvFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val tvAutoSwitch: StateFlow<Boolean> = prefsRepository.tvAutoSwitch
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val preferredAudioLang: StateFlow<String> = prefsRepository.preferredAudioLang
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "original")

    val preferredSubtitleLang: StateFlow<String> = prefsRepository.preferredSubtitleLang
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "off")

    val remindersEnabled: StateFlow<Boolean> = prefsRepository.engagementRemindersEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val notificationPromptShown: StateFlow<Boolean> = prefsRepository.notificationPromptShown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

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

    private val _activeHomeTab = MutableStateFlow(HomeTab.ALL)
    val activeHomeTab: StateFlow<HomeTab> = _activeHomeTab.asStateFlow()

    private val _activeTabFeed = MutableStateFlow<HomeTabFeedData?>(null)
    val activeTabFeed: StateFlow<HomeTabFeedData?> = _activeTabFeed.asStateFlow()

    private val _isLoadingHomeTab = MutableStateFlow(false)
    val isLoadingHomeTab: StateFlow<Boolean> = _isLoadingHomeTab.asStateFlow()

    private val _homeTabError = MutableStateFlow<String?>(null)
    val homeTabError: StateFlow<String?> = _homeTabError.asStateFlow()

    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    private val _moodBackdrops = MutableStateFlow<Map<String, String>>(emptyMap())
    val moodBackdrops: StateFlow<Map<String, String>> = _moodBackdrops.asStateFlow()

    private val _trendingSearchItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val trendingSearchItems: StateFlow<List<MediaItem>> = _trendingSearchItems.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchSuggestions: StateFlow<List<MediaItem>> = _searchSuggestions.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _personState = MutableStateFlow<PersonUiState>(PersonUiState.Loading)
    val personState: StateFlow<PersonUiState> = _personState.asStateFlow()

    private val _playerSeasons = MutableStateFlow<List<SeasonSummary>>(emptyList())
    val playerSeasons: StateFlow<List<SeasonSummary>> = _playerSeasons.asStateFlow()

    private val _playerSelectedSeason = MutableStateFlow(1)
    val playerSelectedSeason: StateFlow<Int> = _playerSelectedSeason.asStateFlow()

    private val _playerEpisodes = MutableStateFlow<List<EpisodeItem>>(emptyList())
    val playerEpisodes: StateFlow<List<EpisodeItem>> = _playerEpisodes.asStateFlow()

    private val _isLoadingPlayerEpisodes = MutableStateFlow(false)
    val isLoadingPlayerEpisodes: StateFlow<Boolean> = _isLoadingPlayerEpisodes.asStateFlow()

    private val _tvUiState = MutableStateFlow<TvUiState>(TvUiState.Loading)
    val tvUiState: StateFlow<TvUiState> = _tvUiState.asStateFlow()

    private val _isRefreshingTv = MutableStateFlow(false)
    val isRefreshingTv: StateFlow<Boolean> = _isRefreshingTv.asStateFlow()

    private val _homeDiscoverItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val homeDiscoverItems: StateFlow<List<MediaItem>> = _homeDiscoverItems.asStateFlow()

    private val _isLoadingMoreHome = MutableStateFlow(false)
    val isLoadingMoreHome: StateFlow<Boolean> = _isLoadingMoreHome.asStateFlow()

    private val _hasMoreHomePages = MutableStateFlow(true)
    val hasMoreHomePages: StateFlow<Boolean> = _hasMoreHomePages.asStateFlow()

    private var homeRefreshSeed: Int = Random.nextInt(1, 100_000)
    private val tabFeedCache = mutableMapOf<HomeTab, HomeTabFeedData>()
    private val tabDiscoverCache = mutableMapOf<HomeTab, MutableList<MediaItem>>()
    private val tabDiscoverPage = mutableMapOf<HomeTab, Int>()
    private val tabDiscoverHasMore = mutableMapOf<HomeTab, Boolean>()
    private var cachedProfileSignature: Int = Int.MIN_VALUE
    private var cachedUserProfile: RecommendationEngine.UserProfileSignals? = null

    private var homeJob: Job? = null
    private var refreshJob: Job? = null
    private var homeTabJob: Job? = null
    private var loadMoreHomeJob: Job? = null
    private var searchJob: Job? = null
    private var searchSuggestionsJob: Job? = null
    private var trendingSearchJob: Job? = null
    private var loadMoreSearchJob: Job? = null
    private var searchPaginationContext: TmdbRepository.SearchPaginationContext? = null
    private var detailJob: Job? = null
    private var personJob: Job? = null
    private var episodesJob: Job? = null
    private var playerEpisodesJob: Job? = null
    private var tvChannelsJob: Job? = null

    init {
        HlsMovieDownloader.init(application.applicationContext)
        viewModelScope.launch {
            val savedToken = runCatching { prefsRepository.customTmdbToken.first() }.getOrDefault("")
            val savedMode = runCatching { prefsRepository.lastAppMode.first() }.getOrDefault("movie")
            val savedTheme = runCatching { prefsRepository.themeMode.first() }.getOrDefault("dark")
            _themeMode.value = savedTheme
            _lastAppMode.value = savedMode
            tmdbRepository.updateCustomToken(savedToken)
            _startupReady.value = true
            if (savedMode == "tv") {
                loadTvChannels()
            }
            loadHome()
        }
        viewModelScope.launch {
            prefsRepository.themeMode.collect { mode ->
                _themeMode.value = mode
            }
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
                    tabFeedCache.clear()
                    loadHome()
                    if (_activeHomeTab.value != HomeTab.ALL) {
                        loadTabFeed(_activeHomeTab.value, forceReload = true)
                    }
                    if (_searchQuery.value.isNotBlank()) {
                        submitSearch(_searchQuery.value)
                    }
                    retryCurrentDetail()
                    retryCurrentPerson()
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
            tabFeedCache.clear()
            _activeHomeTab.value = HomeTab.ALL
            _activeTabFeed.value = null
            _homeTabError.value = null
            _isLoadingHomeTab.value = false
            loadHome()
            if (_searchQuery.value.isNotBlank()) {
                loadMoreSearchJob?.cancel()
                searchPaginationContext = null
                _searchState.value = SearchUiState.Idle
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun returnToMovieHome() {
        _overlayStack.value = emptyList()
        _selectedTab.value = MainTab.HOME
    }

    fun setRemindersEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>().applicationContext
        if (enabled) {
            com.example.notifications.EngagementReminderScheduler.schedule(ctx)
        } else {
            com.example.notifications.EngagementReminderScheduler.cancel(ctx)
        }
        viewModelScope.launch {
            prefsRepository.setEngagementRemindersEnabled(enabled)
        }
    }

    fun recordAppOpen() {
        viewModelScope.launch {
            prefsRepository.recordAppOpen()
            if (prefsRepository.engagementRemindersEnabled.first()) {
                com.example.notifications.EngagementReminderScheduler.schedule(
                    getApplication<Application>().applicationContext,
                )
            }
        }
    }

    fun markNotificationPromptShown() {
        viewModelScope.launch {
            prefsRepository.markNotificationPromptShown()
        }
    }

    private suspend fun getOrBuildUserProfile(): RecommendationEngine.UserProfileSignals {
        val history = watchHistory.value
        val saved = watchlist.value
        val dls = downloads.value
        val searches = recentSearches.value
        val sig = RecommendationEngine.buildProfileSignature(history, saved, dls, searches)
        cachedUserProfile?.let { existing ->
            if (cachedProfileSignature == sig) return existing
        }
        val built = withContext(Dispatchers.Default) {
            RecommendationEngine.buildUserProfile(history, saved, dls, searches)
        }
        cachedProfileSignature = sig
        cachedUserProfile = built
        return built
    }

    private suspend fun personalizeHomeFeed(feed: HomeFeedData): HomeFeedData {
        val profile = getOrBuildUserProfile()
        return withContext(Dispatchers.Default) {
            feed.copy(
                recommended = RecommendationEngine.rankAndDiversify(
                    candidates = feed.recommended,
                    profile = profile,
                    demoteWatched = true,
                ),
                popularMovies = RecommendationEngine.rankAndDiversify(
                    candidates = feed.popularMovies,
                    profile = profile,
                    demoteWatched = false,
                ),
                popularTv = RecommendationEngine.rankAndDiversify(
                    candidates = feed.popularTv,
                    profile = profile,
                    demoteWatched = false,
                ),
                kidsItems = RecommendationEngine.rankAndDiversify(
                    candidates = feed.kidsItems,
                    profile = profile,
                    demoteWatched = false,
                ),
            )
        }
    }

    private suspend fun personalizeTabFeed(feed: HomeTabFeedData): HomeTabFeedData {
        val profile = getOrBuildUserProfile()
        return withContext(Dispatchers.Default) {
            feed.copy(
                sections = feed.sections.map { section ->
                    section.copy(
                        items = RecommendationEngine.rankAndDiversify(
                            candidates = section.items,
                            profile = profile,
                            demoteWatched = false,
                        ),
                    )
                },
            )
        }
    }

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _homeState.value = HomeUiState.Loading
            val seed = runCatching { prefsRepository.watchHistory.first().firstOrNull()?.item }.getOrNull()
            val res = tmdbRepository.loadHomeFeed(seed, refreshSeed = homeRefreshSeed)
            _homeState.value = when (res) {
                is ApiResult.Success -> {
                    val ranked = personalizeHomeFeed(res.data)
                    loadTrendingSearchItems(forceRefresh = false)
                    loadMoodBackdropsIfNeeded(forceRefresh = false)
                    HomeUiState.Success(ranked)
                }
                ApiResult.MissingToken -> HomeUiState.MissingToken
                is ApiResult.Error -> HomeUiState.Error(res.message)
            }
        }
    }

    fun refreshHome() {
        if (_isRefreshingHome.value) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _isRefreshingHome.value = true
            // Advance seed so every pull-to-refresh surfaces fresh movies & shows
            homeRefreshSeed += Random.nextInt(1, 997)
            tabFeedCache.clear()
            tabDiscoverCache.clear()
            tabDiscoverPage.clear()
            tabDiscoverHasMore.clear()
            loadMoreHomeJob?.cancel()
            _homeDiscoverItems.value = emptyList()
            _hasMoreHomePages.value = true
            _isLoadingMoreHome.value = false

            val seed = runCatching { prefsRepository.watchHistory.first().firstOrNull()?.item }.getOrNull()
            val currentTab = _activeHomeTab.value

            val homeDeferred = async { tmdbRepository.loadHomeFeed(seed, refreshSeed = homeRefreshSeed) }
            val tabDeferred = if (currentTab != HomeTab.ALL) {
                async { tmdbRepository.loadHomeTabFeed(currentTab, refreshSeed = homeRefreshSeed, recentSeed = seed) }
            } else null

            when (val res = homeDeferred.await()) {
                is ApiResult.Success -> {
                    val ranked = personalizeHomeFeed(res.data)
                    loadTrendingSearchItems(forceRefresh = true)
                    loadMoodBackdropsIfNeeded(forceRefresh = true)
                    _homeState.value = HomeUiState.Success(ranked)
                }
                ApiResult.MissingToken -> _homeState.value = HomeUiState.MissingToken
                is ApiResult.Error -> {
                    if (_homeState.value !is HomeUiState.Success) {
                        _homeState.value = HomeUiState.Error(res.message)
                    }
                }
            }

            if (tabDeferred != null) {
                when (val tabRes = tabDeferred.await()) {
                    is ApiResult.Success -> {
                        val rankedTab = personalizeTabFeed(tabRes.data)
                        tabFeedCache[currentTab] = rankedTab
                        if (_activeHomeTab.value == currentTab) {
                            _activeTabFeed.value = rankedTab
                            _homeTabError.value = null
                        }
                    }
                    ApiResult.MissingToken -> _homeState.value = HomeUiState.MissingToken
                    is ApiResult.Error -> {
                        if (_activeHomeTab.value == currentTab) {
                            _homeTabError.value = tabRes.message
                        }
                    }
                }
            }

            // Brief settle so the rubber-band spinner feels responsive and intentional
            delay(180)
            _isRefreshingHome.value = false
        }
    }

    private var moodBackdropsJob: Job? = null

    private fun loadTrendingSearchItems(forceRefresh: Boolean) {
        if (!forceRefresh && _trendingSearchItems.value.isNotEmpty()) return
        if (trendingSearchJob?.isActive == true && !forceRefresh) return
        trendingSearchJob?.cancel()
        trendingSearchJob = viewModelScope.launch {
            val dayPage = 1 + (kotlin.math.abs(homeRefreshSeed) % 2)
            when (val res = tmdbRepository.getTrendingToday(page = if (forceRefresh) dayPage else 1)) {
                is ApiResult.Success -> {
                    if (res.data.isNotEmpty()) {
                        val valid = res.data.filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                        _trendingSearchItems.value = valid.ifEmpty { res.data }.take(12)
                    }
                }
                else -> Unit
            }
        }
    }

    fun refreshSearchDiscovery() {
        homeRefreshSeed += Random.nextInt(1, 997)
        loadTrendingSearchItems(forceRefresh = true)
        loadMoodBackdropsIfNeeded(forceRefresh = true)
    }

    private fun loadMoodBackdropsIfNeeded(forceRefresh: Boolean) {
        if (!forceRefresh && _moodBackdrops.value.size >= netflikMoods.size) return
        if (!forceRefresh && moodBackdropsJob?.isActive == true) return
        moodBackdropsJob?.cancel()
        // Fetch strictly real TMDB artwork for each exact mood genre (never wrong random home movies)
        moodBackdropsJob = viewModelScope.launch {
            val updated = LinkedHashMap<String, String>()
            val usedUrls = mutableSetOf<String>()
            val rotationBase = kotlin.math.abs(
                homeRefreshSeed + (System.currentTimeMillis() / (1000L * 60L * 60L * 6L)).toInt()
            )
            val jobs = netflikMoods.map { mood ->
                mood to async { tmdbRepository.discoverByGenre(mood.movieGenreId, mood.tvGenreId) }
            }
            jobs.forEachIndexed { idx, (mood, deferred) ->
                val items = (deferred.await() as? ApiResult.Success)?.data.orEmpty()
                val landscapeCandidates = items.filter { !it.backdropUrl.isNullOrBlank() }
                val candidates = landscapeCandidates.ifEmpty {
                    items.filter { !it.posterUrl.isNullOrBlank() }
                }
                val rotated = if (candidates.isNotEmpty()) {
                    val start = (rotationBase + idx * 2) % candidates.size
                    candidates.drop(start) + candidates.take(start)
                } else {
                    emptyList()
                }
                val chosen = rotated.firstOrNull { item ->
                    val url = item.backdropUrl ?: item.posterUrl
                    !url.isNullOrBlank() && url !in usedUrls
                } ?: rotated.firstOrNull()
                val finalUrl = chosen?.backdropUrl ?: chosen?.posterUrl
                if (!finalUrl.isNullOrBlank()) {
                    updated[mood.name] = finalUrl
                    usedUrls.add(finalUrl)
                }
            }
            if (updated.isNotEmpty()) {
                _moodBackdrops.value = updated
            }
        }
    }

    fun selectHomeTab(tab: HomeTab) {
        if (_activeHomeTab.value == tab && (tab == HomeTab.ALL || _activeTabFeed.value != null)) return
        _activeHomeTab.value = tab
        _homeTabError.value = null
        loadMoreHomeJob?.cancel()
        _isLoadingMoreHome.value = false
        _homeDiscoverItems.value = tabDiscoverCache[tab].orEmpty().toList()
        _hasMoreHomePages.value = tabDiscoverHasMore[tab] ?: true
        if (tab == HomeTab.ALL) {
            homeTabJob?.cancel()
            _activeTabFeed.value = null
            _isLoadingHomeTab.value = false
            return
        }
        val cached = tabFeedCache[tab]
        if (cached != null) {
            homeTabJob?.cancel()
            _activeTabFeed.value = cached
            _isLoadingHomeTab.value = false
            return
        }
        loadTabFeed(tab, forceReload = false)
    }

    fun loadMoreHomeContent() {
        val tab = _activeHomeTab.value
        if (loadMoreHomeJob?.isActive == true || _isLoadingMoreHome.value) return
        val canLoad = tabDiscoverHasMore[tab] ?: true
        if (!canLoad) return
        val currentPage = tabDiscoverPage[tab] ?: 1
        val nextPage = currentPage + 1
        loadMoreHomeJob = viewModelScope.launch {
            _isLoadingMoreHome.value = true
            when (val res = tmdbRepository.loadHomeDiscoverPage(tab, nextPage, homeRefreshSeed)) {
                is ApiResult.Success -> {
                    val bucket = tabDiscoverCache.getOrPut(tab) { mutableListOf() }
                    val existingKeys = bucket.mapTo(HashSet(bucket.size)) { it.uniqueKey }
                    val rawFresh = res.data.items.filter { existingKeys.add(it.uniqueKey) }
                    val profile = getOrBuildUserProfile()
                    val fresh = withContext(Dispatchers.Default) {
                        RecommendationEngine.rankAndDiversify(
                            candidates = rawFresh,
                            profile = profile,
                            demoteWatched = false,
                        )
                    }
                    bucket.addAll(fresh)
                    tabDiscoverPage[tab] = res.data.page
                    tabDiscoverHasMore[tab] = res.data.hasMorePages && fresh.isNotEmpty()
                    if (_activeHomeTab.value == tab) {
                        _homeDiscoverItems.value = bucket.toList()
                        _hasMoreHomePages.value = tabDiscoverHasMore[tab] ?: false
                    }
                }
                ApiResult.MissingToken -> {
                    tabDiscoverHasMore[tab] = false
                    if (_activeHomeTab.value == tab) _hasMoreHomePages.value = false
                }
                is ApiResult.Error -> {
                    // Keep hasMore true so user can retry by scrolling again
                }
            }
            if (_activeHomeTab.value == tab) {
                _isLoadingMoreHome.value = false
            }
        }
    }

    fun retryActiveHomeTab() {
        val tab = _activeHomeTab.value
        if (tab == HomeTab.ALL) {
            loadHome()
        } else {
            loadTabFeed(tab, forceReload = true)
        }
    }

    private fun loadTabFeed(tab: HomeTab, forceReload: Boolean) {
        homeTabJob?.cancel()
        if (!forceReload) {
            _activeTabFeed.value = null
        }
        _isLoadingHomeTab.value = true
        _homeTabError.value = null
        homeTabJob = viewModelScope.launch {
            val seed = runCatching { prefsRepository.watchHistory.first().firstOrNull()?.item }.getOrNull()
            when (val res = tmdbRepository.loadHomeTabFeed(tab, refreshSeed = homeRefreshSeed, recentSeed = seed)) {
                is ApiResult.Success -> {
                    val rankedTab = personalizeTabFeed(res.data)
                    tabFeedCache[tab] = rankedTab
                    if (_activeHomeTab.value == tab) {
                        _activeTabFeed.value = rankedTab
                        _homeTabError.value = null
                    }
                }
                ApiResult.MissingToken -> _homeState.value = HomeUiState.MissingToken
                is ApiResult.Error -> {
                    if (_activeHomeTab.value == tab) {
                        _activeTabFeed.value = null
                        _homeTabError.value = res.message
                    }
                }
            }
            if (_activeHomeTab.value == tab) {
                _isLoadingHomeTab.value = false
            }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()
        searchSuggestionsJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchPaginationContext = null
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            _searchSuggestions.value = emptyList()
            _searchState.value = SearchUiState.Idle
            return
        }
        // Fast live title suggestions while typing
        if (trimmed.length >= 2) {
            searchSuggestionsJob = viewModelScope.launch {
                delay(180)
                when (val res = tmdbRepository.getSearchSuggestions(trimmed, limit = 6)) {
                    is ApiResult.Success -> {
                        if (_searchQuery.value.trim().equals(trimmed, ignoreCase = true)) {
                            _searchSuggestions.value = res.data
                        }
                    }
                    else -> Unit
                }
            }
        } else {
            _searchSuggestions.value = emptyList()
        }
        searchJob = viewModelScope.launch {
            delay(460)
            executeSearch(newQuery, saveHistory = false)
        }
    }

    fun submitSearch(query: String) {
        searchJob?.cancel()
        searchSuggestionsJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchPaginationContext = null
        _searchSuggestions.value = emptyList()
        _searchQuery.value = query
        if (query.trim().isEmpty()) {
            _searchState.value = SearchUiState.Idle
            return
        }
        viewModelScope.launch { prefsRepository.addRecentSearch(query) }
        searchJob = viewModelScope.launch {
            executeSearch(query, saveHistory = true)
        }
    }

    fun recordMovieSearchHistory(query: String) {
        viewModelScope.launch { prefsRepository.addRecentSearch(query) }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { prefsRepository.removeRecentSearch(query) }
    }

    fun addTvRecentSearch(query: String) {
        viewModelScope.launch { prefsRepository.addTvRecentSearch(query) }
    }

    fun removeTvRecentSearch(query: String) {
        viewModelScope.launch { prefsRepository.removeTvRecentSearch(query) }
    }

    fun clearTvRecentSearches() {
        viewModelScope.launch { prefsRepository.clearTvRecentSearches() }
    }

    private suspend fun executeSearch(query: String, saveHistory: Boolean) {
        _searchState.value = SearchUiState.Loading
        when (val result = tmdbRepository.searchMultiSmart(query)) {
            is ApiResult.Success -> {
                val data = result.data
                searchPaginationContext = data.paginationContext
                val rankedItems = if (!data.usedSmartDiscovery && !data.isEmptyWithSuggestions && data.items.size > 1) {
                    withContext(Dispatchers.Default) {
                        BucketedSearchRanker.rankMediaItems(data.items, query)
                    }
                } else {
                    data.items
                }
                _searchState.value = SearchUiState.Success(
                    results = rankedItems,
                    usedFuzzyFallback = data.usedFuzzyFallback,
                    usedSmartDiscovery = data.usedSmartDiscovery,
                    smartLabel = data.smartLabel,
                    isEmptyWithSuggestions = data.isEmptyWithSuggestions,
                    searchedQuery = query.trim(),
                    currentPage = data.currentPage,
                    hasMorePages = data.hasMorePages,
                    isLoadingMore = false,
                )
                if (saveHistory && data.items.isNotEmpty() && !data.isEmptyWithSuggestions) {
                    prefsRepository.addRecentSearch(query)
                }
            }
            ApiResult.MissingToken -> {
                searchPaginationContext = null
                _searchState.value = SearchUiState.MissingToken
            }
            is ApiResult.Error -> {
                searchPaginationContext = null
                _searchState.value = SearchUiState.Error(result.message)
            }
        }
    }

    fun loadMoreSearchResults() {
        val current = _searchState.value as? SearchUiState.Success ?: return
        val context = searchPaginationContext ?: return
        if (!current.hasMorePages || current.isLoadingMore || loadMoreSearchJob?.isActive == true) return

        loadMoreSearchJob = viewModelScope.launch {
            _searchState.value = current.copy(isLoadingMore = true)
            val nextPage = current.currentPage + 1
            when (val result = tmdbRepository.loadMoreSearch(context, nextPage)) {
                is ApiResult.Success -> {
                    val latest = _searchState.value as? SearchUiState.Success ?: return@launch
                    if (latest.searchedQuery != current.searchedQuery) return@launch
                    val existingKeys = latest.results.mapTo(HashSet(latest.results.size)) { it.uniqueKey }
                    val freshItems = result.data.items.filter { existingKeys.add(it.uniqueKey) }
                    _searchState.value = latest.copy(
                        results = latest.results + freshItems,
                        currentPage = result.data.page,
                        hasMorePages = result.data.hasMorePages && freshItems.isNotEmpty(),
                        isLoadingMore = false,
                    )
                }
                ApiResult.MissingToken -> {
                    val latest = _searchState.value as? SearchUiState.Success ?: return@launch
                    if (latest.searchedQuery != current.searchedQuery) return@launch
                    _searchState.value = latest.copy(isLoadingMore = false, hasMorePages = false)
                }
                is ApiResult.Error -> {
                    val latest = _searchState.value as? SearchUiState.Success ?: return@launch
                    if (latest.searchedQuery != current.searchedQuery) return@launch
                    _searchState.value = latest.copy(isLoadingMore = false)
                }
            }
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            prefsRepository.clearRecentSearches()
        }
    }

    fun searchByMood(name: String, movieGenreId: Int, tvGenreId: Int) {
        searchJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchPaginationContext = null
        _searchQuery.value = name
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val genreRes = tmdbRepository.discoverByGenre(movieGenreId, tvGenreId)

            if (genreRes is ApiResult.MissingToken) {
                _searchState.value = SearchUiState.MissingToken
                return@launch
            }

            if (genreRes is ApiResult.Error) {
                _searchState.value = SearchUiState.Error(genreRes.message)
                return@launch
            }

            val rawItems = (genreRes as ApiResult.Success).data
                .distinctBy { it.uniqueKey }
            val profile = getOrBuildUserProfile()
            val items = withContext(Dispatchers.Default) {
                RecommendationEngine.rankAndDiversify(
                    candidates = rawItems,
                    profile = profile,
                    demoteWatched = false,
                )
            }

            val moodIntent = SearchIntent(
                rawQuery = name,
                normalizedQuery = name.lowercase(),
                cleanedQuery = "",
                mediaTypeFilter = null,
                movieGenreIds = listOf(movieGenreId),
                tvGenreIds = listOf(tvGenreId),
                genreLabels = listOf(name),
                languageCode = null,
                languageLabel = null,
                year = null,
            )

            _searchState.value = if (items.isNotEmpty()) {
                prefsRepository.addRecentSearch(name)
                searchPaginationContext = TmdbRepository.SearchPaginationContext(
                    mode = TmdbRepository.SearchSourceMode.DISCOVER_INTENT,
                    rawQuery = name,
                    intent = moodIntent,
                    totalPages = 10,
                )
                SearchUiState.Success(
                    results = items,
                    usedFuzzyFallback = false,
                    usedSmartDiscovery = true,
                    smartLabel = name,
                    isEmptyWithSuggestions = false,
                    searchedQuery = name,
                    currentPage = 1,
                    hasMorePages = true,
                    isLoadingMore = false,
                )
            } else {
                SearchUiState.Success(
                    results = emptyList(),
                    usedFuzzyFallback = false,
                    usedSmartDiscovery = false,
                    smartLabel = name,
                    isEmptyWithSuggestions = true,
                    searchedQuery = name,
                    currentPage = 1,
                    hasMorePages = false,
                    isLoadingMore = false,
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

    fun setThemeMode(mode: String) {
        val safe = when (mode.lowercase()) {
            "light" -> "light"
            "dark" -> "dark"
            else -> "system"
        }
        _themeMode.value = safe
        viewModelScope.launch {
            prefsRepository.setThemeMode(safe)
        }
    }

    fun setLastAppMode(mode: String) {
        val safe = if (mode.equals("tv", ignoreCase = true)) "tv" else "movie"
        _lastAppMode.value = safe
        viewModelScope.launch {
            prefsRepository.setLastAppMode(safe)
        }
    }

    fun toggleTvFavorite(channelId: String) {
        viewModelScope.launch {
            prefsRepository.toggleTvFavorite(channelId)
        }
    }

    fun setTvAutoSwitch(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setTvAutoSwitch(enabled)
        }
    }

    fun loadTvChannels(forceRefresh: Boolean = false) {
        if (!forceRefresh && _tvUiState.value is TvUiState.Success) return
        if (!forceRefresh && tvChannelsJob?.isActive == true) return
        if (forceRefresh && _isRefreshingTv.value) return
        tvChannelsJob?.cancel()
        tvChannelsJob = viewModelScope.launch {
            var hadChannels = _tvUiState.value is TvUiState.Success
            if (hadChannels && forceRefresh) {
                _isRefreshingTv.value = true
            } else if (!hadChannels) {
                val cached = iptvRepository.loadCachedChannels(allowStale = true)
                if (!cached.isNullOrEmpty()) {
                    _tvUiState.value = TvUiState.Success(cached)
                    hadChannels = true
                    if (!forceRefresh && iptvRepository.isDiskCacheFresh()) {
                        return@launch
                    }
                } else {
                    _tvUiState.value = TvUiState.Loading
                }
            }
            val startedAt = System.currentTimeMillis()
            try {
                val channels = iptvRepository.loadChannels(forceRefresh = forceRefresh || hadChannels)
                _tvUiState.value = TvUiState.Success(channels)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!hadChannels) {
                    _tvUiState.value = TvUiState.Error(
                        e.localizedMessage ?: "Please check your internet connection and try again."
                    )
                }
            } finally {
                if (forceRefresh) {
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 350L) {
                        delay(350L - elapsed)
                    }
                    _isRefreshingTv.value = false
                }
            }
        }
    }

    fun setDefaultSource(sourceId: String) {
        viewModelScope.launch {
            prefsRepository.savePreferredSource(sourceId)
        }
    }

    fun setPreferredAudioLang(lang: String) {
        viewModelScope.launch {
            prefsRepository.setPreferredAudioLang(lang)
        }
    }

    fun setPreferredSubtitleLang(lang: String) {
        viewModelScope.launch {
            prefsRepository.setPreferredSubtitleLang(lang)
        }
    }

    fun openDetail(item: MediaItem) {
        val top = _overlayStack.value.lastOrNull()
        if (top is AppOverlay.Detail && top.item.uniqueKey == item.uniqueKey) return
        _overlayStack.value = _overlayStack.value + AppOverlay.Detail(item)
        loadDetailFor(item)
    }

    fun openFromDeepLink(mediaType: String, tmdbId: Int) {
        if (tmdbId <= 0) return
        val normalizedType = if (mediaType.equals("tv", ignoreCase = true)) "tv" else "movie"
        val stub = MediaItem(
            id = tmdbId,
            mediaType = normalizedType,
            title = if (normalizedType == "tv") "TV Show" else "Movie",
            overview = "",
            posterPath = null,
            backdropPath = null,
            releaseDate = null,
            voteAverage = 0.0,
        )
        _selectedTab.value = MainTab.HOME
        _overlayStack.value = listOf(AppOverlay.Detail(stub))
        loadDetailFor(stub)
    }

    fun openSectionList(title: String, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val top = _overlayStack.value.lastOrNull()
        if (top is AppOverlay.SectionList && top.title == title) return
        _overlayStack.value = _overlayStack.value + AppOverlay.SectionList(title, items)
    }

    fun openPerson(member: CastMember) {
        val top = _overlayStack.value.lastOrNull()
        if (top is AppOverlay.Person && top.member.id == member.id) return
        _overlayStack.value = _overlayStack.value + AppOverlay.Person(member)
        loadPersonFor(member)
    }

    fun retryCurrentPerson() {
        val current = _overlayStack.value.lastOrNull() as? AppOverlay.Person ?: return
        loadPersonFor(current.member)
    }

    private fun loadPersonFor(member: CastMember) {
        personJob?.cancel()
        _personState.value = PersonUiState.Loading
        personJob = viewModelScope.launch {
            when (val res = tmdbRepository.getPersonDetail(member.id)) {
                ApiResult.MissingToken -> _personState.value = PersonUiState.MissingToken
                is ApiResult.Error -> _personState.value = PersonUiState.Error(res.message)
                is ApiResult.Success -> _personState.value = PersonUiState.Success(res.data)
            }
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

            when (detailRes) {
                ApiResult.MissingToken -> _detailState.value = DetailUiState.MissingToken
                is ApiResult.Error -> _detailState.value = DetailUiState.Error(detailRes.message)
                is ApiResult.Success -> {
                    val detail = detailRes.data
                    val firstSeason = detail.seasons.firstOrNull()?.seasonNumber ?: 1
                    val shouldLoadEpisodes = !detail.item.isMovie && detail.seasons.isNotEmpty()

                    _detailState.value = DetailUiState.Success(
                        detail = detail,
                        recommendations = emptyList(),
                        isLoadingRecommendations = true,
                        selectedSeason = firstSeason,
                        isLoadingEpisodes = shouldLoadEpisodes,
                    )

                    if (shouldLoadEpisodes) {
                        loadSeasonEpisodes(detail.item.id, firstSeason)
                    }

                    val recsRes = recsDeferred.await()
                    val latest = _detailState.value as? DetailUiState.Success ?: return@launch
                    if (latest.detail.item.uniqueKey != detail.item.uniqueKey) return@launch
                    val recommendations = (recsRes as? ApiResult.Success)?.data.orEmpty()
                    _detailState.value = latest.copy(
                        recommendations = recommendations,
                        isLoadingRecommendations = false,
                    )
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
        val top = _overlayStack.value.lastOrNull()
        if (top is AppOverlay.Player &&
            top.args.item.uniqueKey == item.uniqueKey &&
            top.args.season == season &&
            top.args.episode == episode
        ) return

        viewModelScope.launch {
            val sourceId = runCatching { prefsRepository.preferredSourceId.first() }
                .getOrDefault(AUTO_SOURCE_ID)
            val args = PlayerLaunchArgs(
                item = item,
                season = season,
                episode = episode,
                imdbId = imdbId,
                totalEpisodesInSeason = totalEpisodesInSeason.coerceAtLeast(episode),
                initialSourceId = sourceId,
                launchNonce = System.currentTimeMillis(),
            )
            _overlayStack.value = _overlayStack.value + AppOverlay.Player(args)
            prefsRepository.recordWatchHistory(item, season, episode, sourceId)

            // Seed TV seasons/episodes instantly from already-loaded Detail screen if matching
            if (!item.isMovie) {
                val cachedDetail = _detailState.value as? DetailUiState.Success
                if (cachedDetail?.detail?.item?.id == item.id) {
                    _playerSeasons.value = cachedDetail.detail.seasons
                    _playerSelectedSeason.value = season
                    if (cachedDetail.selectedSeason == season && cachedDetail.episodes.isNotEmpty()) {
                        _playerEpisodes.value = cachedDetail.episodes
                        _isLoadingPlayerEpisodes.value = false
                    } else {
                        _playerEpisodes.value = emptyList()
                        loadPlayerSeasonEpisodes(item.id, season)
                    }
                } else {
                    _playerSeasons.value = emptyList()
                    _playerSelectedSeason.value = season
                    _playerEpisodes.value = emptyList()
                    _isLoadingPlayerEpisodes.value = true
                }
            } else {
                playerEpisodesJob?.cancel()
                _playerSeasons.value = emptyList()
                _playerEpisodes.value = emptyList()
                _isLoadingPlayerEpisodes.value = false
            }

            // Resolve IMDb ID / seasons / episodes in background for any player launch
            if (imdbId.isNullOrBlank() || (!item.isMovie && _playerSeasons.value.isEmpty())) {
                enrichActivePlayerArgs(item, season)
            }
        }
    }

    fun selectPlayerSeason(seasonNumber: Int) {
        val top = _overlayStack.value.lastOrNull() as? AppOverlay.Player ?: return
        if (top.args.item.isMovie) return
        if (_playerSelectedSeason.value == seasonNumber && _playerEpisodes.value.isNotEmpty()) return
        _playerSelectedSeason.value = seasonNumber
        _playerEpisodes.value = emptyList()
        loadPlayerSeasonEpisodes(top.args.item.id, seasonNumber)
    }

    private fun loadPlayerSeasonEpisodes(tvId: Int, seasonNumber: Int) {
        playerEpisodesJob?.cancel()
        _isLoadingPlayerEpisodes.value = true
        playerEpisodesJob = viewModelScope.launch {
            val res = tmdbRepository.getSeasonEpisodes(tvId, seasonNumber)
            val top = _overlayStack.value.lastOrNull() as? AppOverlay.Player ?: return@launch
            if (top.args.item.id != tvId || _playerSelectedSeason.value != seasonNumber) return@launch
            val loaded = (res as? ApiResult.Success)?.data.orEmpty()
            _playerEpisodes.value = loaded
            _isLoadingPlayerEpisodes.value = false
            if (loaded.isNotEmpty() && top.args.season == seasonNumber) {
                val stack = _overlayStack.value
                _overlayStack.value = stack.dropLast(1) + AppOverlay.Player(
                    top.args.copy(totalEpisodesInSeason = maxOf(top.args.totalEpisodesInSeason, loaded.size))
                )
            }
        }
    }

    private suspend fun enrichActivePlayerArgs(item: MediaItem, season: Int) {
        val detail = (tmdbRepository.getMediaDetail(item.mediaType, item.id) as? ApiResult.Success)?.data
            ?: run {
                if (!item.isMovie) _isLoadingPlayerEpisodes.value = false
                return
            }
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

        if (!item.isMovie) {
            _playerSeasons.value = detail.seasons
            val targetSeason = detail.seasons.find { it.seasonNumber == season }?.seasonNumber
                ?: detail.seasons.firstOrNull()?.seasonNumber
                ?: season
            _playerSelectedSeason.value = targetSeason
            if (_playerEpisodes.value.isEmpty()) {
                loadPlayerSeasonEpisodes(item.id, targetSeason)
            }
        }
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

    fun openOfflinePlayer(entry: DownloadEntry) {
        if (entry.filePath.isNullOrBlank()) return
        val top = _overlayStack.value.lastOrNull()
        if (top is AppOverlay.OfflinePlayer && top.entry.id == entry.id) return
        _overlayStack.value = _overlayStack.value + AppOverlay.OfflinePlayer(entry)
    }

    fun cancelDownload(downloadId: String) {
        MovieDownloadService.cancel(getApplication(), downloadId)
    }

    fun deleteDownload(downloadId: String) {
        HlsMovieDownloader.cancelAndDelete(downloadId)
    }

    fun popOverlay() {
        val stack = _overlayStack.value
        if (stack.isNotEmpty()) {
            val popped = stack.last()
            val newStack = stack.dropLast(1)
            _overlayStack.value = newStack

            // Restore detail or person state when popping nested overlays
            if (popped is AppOverlay.Detail || popped is AppOverlay.Player || popped is AppOverlay.Person) {
                val nextTop = newStack.lastOrNull()
                if (nextTop is AppOverlay.Detail) {
                    val currentDetail = (_detailState.value as? DetailUiState.Success)?.detail?.item
                    if (currentDetail?.uniqueKey != nextTop.item.uniqueKey) {
                        loadDetailFor(nextTop.item)
                    }
                } else if (nextTop is AppOverlay.Person) {
                    val currentPerson = (_personState.value as? PersonUiState.Success)?.detail
                    if (currentPerson?.id != nextTop.member.id) {
                        loadPersonFor(nextTop.member)
                    }
                }
            }
        }
    }
}
