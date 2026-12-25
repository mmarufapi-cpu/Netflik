package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.download.OfflineVideoPlayerScreen
import com.example.tv.TvModeScreen
import com.example.ui.AppOverlay
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.components.NetflikFloatingNavBar
import com.example.ui.components.NetflikNavIcons
import com.example.ui.components.NetflikSplashScreen
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.TmdbTokenDialog
import com.example.ui.components.rememberCollapsibleNavState
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HomeUiState
import com.example.ui.screens.PersonScreen
import com.example.ui.screens.PlayerRoute
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SectionListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.DevicePerformance
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsLowEndDevice
import com.example.ui.theme.LocalIsTelevisionDevice
import com.example.ui.theme.LocalIsTvOrChromebookDevice
import com.example.ui.theme.NetflikDarkNavBarBg
import com.example.ui.theme.NetflikDarkNavInactive
import com.example.ui.theme.NetflikLightNavBarBg
import com.example.ui.theme.NetflikLightNavInactive
import com.example.ui.theme.StreambertTheme

private data class SharedDeepLink(
    val mediaType: String,
    val tmdbId: Int,
)

private fun parseShareDeepLink(intent: Intent?): SharedDeepLink? {
    val uri = intent?.data ?: return null
    val isSupportedHttps = uri.scheme.equals("https", ignoreCase = true) &&
        uri.host.equals("netflik-landing-page.mmarufapi.workers.dev", ignoreCase = true) &&
        (uri.path.isNullOrBlank() || uri.path == "/" || uri.path?.startsWith("/watch") == true)
    val isSupportedCustom = uri.scheme.equals("netflik", ignoreCase = true) &&
        uri.host.equals("watch", ignoreCase = true)
    if (!isSupportedHttps && !isSupportedCustom) return null

    val id = uri.getQueryParameter("id")?.toIntOrNull()
        ?: uri.lastPathSegment?.toIntOrNull()
        ?: return null
    if (id <= 0) return null
    val rawType = uri.getQueryParameter("type")
        ?: uri.pathSegments.firstOrNull { it.equals("movie", true) || it.equals("tv", true) }
        ?: "movie"
    val normalizedType = if (rawType.equals("tv", ignoreCase = true)) "tv" else "movie"
    return SharedDeepLink(mediaType = normalizedType, tmdbId = id)
}

class MainActivity : ComponentActivity() {
    private val pendingDeepLinkState = mutableStateOf<SharedDeepLink?>(null)
    private val pendingOpenDownloadsState = mutableStateOf(false)
    private val pendingOpenTvState = mutableStateOf(false)
    private val pendingOpenHomeState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntentExtras(intent)
        setContent {
            val viewModel: MainViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val resolvedDarkTheme = when (themeMode.lowercase()) {
                "light" -> false
                "system" -> systemDark
                else -> true
            }
            val deepLink by pendingDeepLinkState
            val openDownloads by pendingOpenDownloadsState
            val openTv by pendingOpenTvState
            val openHome by pendingOpenHomeState
            val isLowEndDevice = remember { DevicePerformance.isLowEndDevice(applicationContext) }
            val isTvDevice = remember { DevicePerformance.isTelevisionDevice(applicationContext) }
            val isTvOrChromebook = remember { DevicePerformance.isTvOrChromebookDevice(applicationContext) }
            StreambertTheme(darkTheme = resolvedDarkTheme) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalIsLowEndDevice provides isLowEndDevice,
                    LocalIsTelevisionDevice provides isTvDevice,
                    LocalIsTvOrChromebookDevice provides isTvOrChromebook,
                ) {
                    NetflikApp(
                        viewModel = viewModel,
                        pendingDeepLink = deepLink,
                        onConsumeDeepLink = { pendingDeepLinkState.value = null },
                        pendingOpenDownloads = openDownloads,
                        onConsumeOpenDownloads = { pendingOpenDownloadsState.value = false },
                        pendingOpenTv = openTv,
                        onConsumeOpenTv = { pendingOpenTvState.value = false },
                        pendingOpenHome = openHome,
                        onConsumeOpenHome = { pendingOpenHomeState.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntentExtras(intent)
    }

    private fun consumeIntentExtras(intent: Intent?) {
        parseShareDeepLink(intent)?.let { pendingDeepLinkState.value = it }
        if (intent?.getBooleanExtra(com.example.download.MovieDownloadService.EXTRA_OPEN_DOWNLOADS, false) == true) {
            pendingOpenDownloadsState.value = true
        }
        if (intent?.getBooleanExtra(com.example.notifications.EngagementReminderReceiver.EXTRA_OPEN_TV_MODE, false) == true) {
            pendingOpenTvState.value = true
        }
        if (intent?.getBooleanExtra(com.example.notifications.EngagementReminderReceiver.EXTRA_OPEN_HOME, false) == true) {
            pendingOpenHomeState.value = true
        }
    }
}

private data class NavDestination(
    val tab: MainTab,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val mainDestinations = listOf(
    NavDestination(MainTab.HOME, R.string.nav_home, NetflikNavIcons.Home, "nav_home"),
    NavDestination(MainTab.SEARCH, R.string.nav_search, NetflikNavIcons.Search, "nav_search"),
    NavDestination(MainTab.WATCHLIST, R.string.nav_library, NetflikNavIcons.Library, "nav_library"),
    NavDestination(MainTab.SETTINGS, R.string.nav_settings, NetflikNavIcons.Settings, "nav_settings"),
)

@Composable
private fun NetflikApp(
    viewModel: MainViewModel = viewModel(),
    pendingDeepLink: SharedDeepLink? = null,
    onConsumeDeepLink: () -> Unit = {},
    pendingOpenDownloads: Boolean = false,
    onConsumeOpenDownloads: () -> Unit = {},
    pendingOpenTv: Boolean = false,
    onConsumeOpenTv: () -> Unit = {},
    pendingOpenHome: Boolean = false,
    onConsumeOpenHome: () -> Unit = {},
) {
    val startupReady by viewModel.startupReady.collectAsStateWithLifecycle()
    val lastAppMode by viewModel.lastAppMode.collectAsStateWithLifecycle()
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var isTvMode by rememberSaveable { mutableStateOf(false) }
    var modeInitialized by rememberSaveable { mutableStateOf(false) }
    var modeTransitionTargetTv by remember { mutableStateOf<Boolean?>(null) }
    var isWideSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val wideSearchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val navState = rememberCollapsibleNavState()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val overlayStack by viewModel.overlayStack.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val activeHomeTab by viewModel.activeHomeTab.collectAsStateWithLifecycle()
    val activeTabFeed by viewModel.activeTabFeed.collectAsStateWithLifecycle()
    val isLoadingHomeTab by viewModel.isLoadingHomeTab.collectAsStateWithLifecycle()
    val homeTabError by viewModel.homeTabError.collectAsStateWithLifecycle()
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsStateWithLifecycle()
    val homeDiscoverItems by viewModel.homeDiscoverItems.collectAsStateWithLifecycle()
    val isLoadingMoreHome by viewModel.isLoadingMoreHome.collectAsStateWithLifecycle()
    val hasMoreHomePages by viewModel.hasMoreHomePages.collectAsStateWithLifecycle()
    val moodBackdrops by viewModel.moodBackdrops.collectAsStateWithLifecycle()
    val trendingSearchItems by viewModel.trendingSearchItems.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val personState by viewModel.personState.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val tvRecentSearches by viewModel.tvRecentSearches.collectAsStateWithLifecycle()
    val customTmdbToken by viewModel.customTmdbToken.collectAsStateWithLifecycle()
    val preferredSourceId by viewModel.preferredSourceId.collectAsStateWithLifecycle()
    val autoplayNext by viewModel.autoplayNext.collectAsStateWithLifecycle()
    val profileIndex by viewModel.profileIndex.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val tvUiState by viewModel.tvUiState.collectAsStateWithLifecycle()
    val isRefreshingTv by viewModel.isRefreshingTv.collectAsStateWithLifecycle()
    val tvFavorites by viewModel.tvFavorites.collectAsStateWithLifecycle()
    val tvAutoSwitch by viewModel.tvAutoSwitch.collectAsStateWithLifecycle()
    val preferredAudioLang by viewModel.preferredAudioLang.collectAsStateWithLifecycle()
    val preferredSubtitleLang by viewModel.preferredSubtitleLang.collectAsStateWithLifecycle()
    val playerSeasons by viewModel.playerSeasons.collectAsStateWithLifecycle()
    val playerSelectedSeason by viewModel.playerSelectedSeason.collectAsStateWithLifecycle()
    val playerEpisodes by viewModel.playerEpisodes.collectAsStateWithLifecycle()
    val isLoadingPlayerEpisodes by viewModel.isLoadingPlayerEpisodes.collectAsStateWithLifecycle()
    val showTokenDialog by viewModel.showTokenDialog.collectAsStateWithLifecycle()
    val isSavingToken by viewModel.isSavingToken.collectAsStateWithLifecycle()
    val tokenError by viewModel.tokenError.collectAsStateWithLifecycle()
    val remindersEnabled by viewModel.remindersEnabled.collectAsStateWithLifecycle()
    val notificationPromptShown by viewModel.notificationPromptShown.collectAsStateWithLifecycle()
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.markNotificationPromptShown()
    }

    // Track last open time and schedule daily gentle engagement reminders
    LaunchedEffect(startupReady) {
        if (startupReady) {
            viewModel.recordAppOpen()
        }
    }

    // Ask notification permission once politely after splash finishes on Android 13+
    LaunchedEffect(showSplash, startupReady, notificationPromptShown, remindersEnabled) {
        if (!showSplash && startupReady && remindersEnabled && !notificationPromptShown &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.markNotificationPromptShown()
            } else {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(startupReady, lastAppMode, pendingDeepLink, pendingOpenDownloads, pendingOpenTv, pendingOpenHome) {
        if (startupReady && !modeInitialized && pendingDeepLink == null &&
            !pendingOpenDownloads && !pendingOpenTv && !pendingOpenHome
        ) {
            isTvMode = (lastAppMode == "tv")
            modeInitialized = true
        }
    }

    LaunchedEffect(isTvMode) {
        if (isTvMode) {
            viewModel.loadTvChannels()
        }
    }

    LaunchedEffect(pendingDeepLink, startupReady) {
        if (startupReady && pendingDeepLink != null) {
            isTvMode = false
            modeInitialized = true
            viewModel.openFromDeepLink(pendingDeepLink.mediaType, pendingDeepLink.tmdbId)
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(pendingOpenDownloads, startupReady) {
        if (startupReady && pendingOpenDownloads) {
            isTvMode = false
            modeInitialized = true
            viewModel.selectTab(MainTab.WATCHLIST)
            onConsumeOpenDownloads()
        }
    }

    LaunchedEffect(pendingOpenTv, startupReady) {
        if (startupReady && pendingOpenTv) {
            isTvMode = true
            modeInitialized = true
            viewModel.setLastAppMode("tv")
            viewModel.loadTvChannels()
            onConsumeOpenTv()
        }
    }

    LaunchedEffect(pendingOpenHome, startupReady) {
        if (startupReady && pendingOpenHome) {
            isTvMode = false
            modeInitialized = true
            viewModel.setLastAppMode("movie")
            viewModel.returnToMovieHome()
            onConsumeOpenHome()
        }
    }

    val isDark = LocalIsDarkTheme.current
    val navBarBg = if (isDark) NetflikDarkNavBarBg else NetflikLightNavBarBg
    val navInactive = if (isDark) NetflikDarkNavInactive else NetflikLightNavInactive

    val topOverlay = overlayStack.lastOrNull()
    val trendingForSearch = trendingSearchItems.ifEmpty {
        val feed = (homeState as? HomeUiState.Success)?.feed
        if (feed == null) emptyList() else {
            buildList {
                val max = maxOf(feed.trendingMovies.size, feed.trendingTv.size)
                for (i in 0 until max) {
                    feed.trendingMovies.getOrNull(i)?.let(::add)
                    feed.trendingTv.getOrNull(i)?.let(::add)
                }
            }.distinctBy { it.uniqueKey }
        }
    }

    fun switchTab(tab: MainTab) {
        viewModel.selectTab(tab)
        navState.reset()
    }

    // Pressing Back collapses wide search bar first, then returns to Home
    BackHandler(enabled = !isTvMode && topOverlay == null && (isWideSearchExpanded || selectedTab != MainTab.HOME)) {
        if (isWideSearchExpanded) {
            isWideSearchExpanded = false
            focusManager.clearFocus()
        } else {
            switchTab(MainTab.HOME)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    !isTvMode &&
                    topOverlay == null &&
                    ((event.isCtrlPressed && event.key == Key.F) || event.key == Key.Search)
                ) {
                    isWideSearchExpanded = true
                    switchTab(MainTab.SEARCH)
                    true
                } else {
                    false
                }
            },
    ) {
        if (!isTvMode) {
        val isTvOrChromebook = LocalIsTvOrChromebookDevice.current
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useTopBar = maxWidth >= 600.dp
            val useTransparentOverlayTopBar = useTopBar && isTvOrChromebook
            val isOverHero = useTransparentOverlayTopBar &&
                selectedTab == MainTab.HOME &&
                homeState is HomeUiState.Success

            LaunchedEffect(isWideSearchExpanded, useTopBar) {
                if (isWideSearchExpanded && useTopBar) {
                    runCatching { wideSearchFocusRequester.requestFocus() }
                }
            }

            val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val goingForward = targetState.ordinal >= initialState.ordinal
                        val slideOffset = if (goingForward) 1 else -1
                        (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { slideOffset * (it / 8) } +
                            fadeIn(tween(240, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -slideOffset * (it / 10) } +
                                fadeOut(tween(180)))
                    },
                    label = "tab_transition",
                    modifier = contentModifier,
                ) { activeTab ->
                    when (activeTab) {
                        MainTab.HOME -> HomeScreen(
                            uiState = homeState,
                            watchHistory = watchHistory,
                            activeTab = activeHomeTab,
                            tabFeed = activeTabFeed,
                            isLoadingTab = isLoadingHomeTab,
                            tabError = homeTabError,
                            isRefreshing = isRefreshingHome,
                            onSelectTab = viewModel::selectHomeTab,
                            onRefresh = viewModel::refreshHome,
                            onRetryTab = viewModel::retryActiveHomeTab,
                            onRetry = viewModel::loadHome,
                            onItemClick = viewModel::openDetail,
                            onQuickPlay = { item, s, e -> viewModel.openPlayer(item, s, e) },
                            onSearchTap = { switchTab(MainTab.SEARCH) },
                            onViewMore = viewModel::openSectionList,
                            onOpenTvMode = { modeTransitionTargetTv = true },
                            discoverItems = homeDiscoverItems,
                            isLoadingMore = isLoadingMoreHome,
                            hasMorePages = hasMoreHomePages,
                            onLoadMore = viewModel::loadMoreHomeContent,
                            onOpenTokenDialog = viewModel::openTokenDialog,
                            onSaveToken = viewModel::saveTmdbToken,
                            isSavingToken = isSavingToken,
                            tokenError = tokenError,
                            showWideTopBar = useTopBar,
                            overlayTopBarHeight = if (isOverHero) 56.dp else 0.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        MainTab.SEARCH -> SearchScreen(
                            query = searchQuery,
                            uiState = searchState,
                            trendingItems = trendingForSearch,
                            recentSearches = recentSearches,
                            searchSuggestions = searchSuggestions,
                            moodBackdrops = moodBackdrops,
                            onQueryChange = viewModel::onSearchQueryChange,
                            onSearchSubmit = viewModel::submitSearch,
                            onRemoveRecentSearch = viewModel::removeRecentSearch,
                            onClearRecentSearches = viewModel::clearRecentSearches,
                            onRefreshDiscovery = viewModel::refreshSearchDiscovery,
                            onMoodClick = { mood ->
                                viewModel.searchByMood(mood.name, mood.movieGenreId, mood.tvGenreId)
                            },
                            onItemClick = viewModel::openDetail,
                            onTrendingClick = { item ->
                                viewModel.recordMovieSearchHistory(item.title)
                                viewModel.openDetail(item)
                            },
                            onLoadMore = viewModel::loadMoreSearchResults,
                            onOpenTokenDialog = viewModel::openTokenDialog,
                            onSaveToken = viewModel::saveTmdbToken,
                            isSavingToken = isSavingToken,
                            tokenError = tokenError,
                            modifier = Modifier.fillMaxSize(),
                        )
                        MainTab.WATCHLIST -> WatchlistScreen(
                            watchlist = watchlist,
                            watchHistory = watchHistory,
                            downloads = downloads,
                            onItemClick = viewModel::openDetail,
                            onQuickPlay = { item, s, e -> viewModel.openPlayer(item, s, e) },
                            onPlayOffline = viewModel::openOfflinePlayer,
                            onCancelDownload = viewModel::cancelDownload,
                            onDeleteDownload = viewModel::deleteDownload,
                            modifier = Modifier.fillMaxSize(),
                        )
                        MainTab.SETTINGS -> SettingsScreen(
                            selectedProfileIndex = profileIndex,
                            themeMode = themeMode,
                            autoplayNext = autoplayNext,
                            preferredSourceId = preferredSourceId,
                            customTokenSaved = customTmdbToken.isNotBlank(),
                            hasDefaultToken = viewModel.hasDefaultToken,
                            recentSearchCount = recentSearches.size,
                            onSelectProfile = viewModel::setProfileIndex,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleAutoplay = viewModel::setAutoplayNext,
                            onOpenTokenDialog = viewModel::openTokenDialog,
                            onSelectDefaultSource = viewModel::setDefaultSource,
                            onClearRecentSearches = viewModel::clearRecentSearches,
                            onOpenTvMode = { modeTransitionTargetTv = true },
                            remindersEnabled = remindersEnabled,
                            onToggleReminders = viewModel::setRemindersEnabled,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            if (useTopBar) {
                val wideNavItems = remember {
                    mainDestinations.filter { it.tab != MainTab.SEARCH }
                }
                val topBarOnHero = isOverHero && !isWideSearchExpanded
                val topBarBg = when {
                    useTransparentOverlayTopBar && isWideSearchExpanded -> navBarBg.copy(alpha = 0.90f)
                    useTransparentOverlayTopBar -> Color.Transparent
                    else -> navBarBg
                }
                val topBarInactiveColor = if (topBarOnHero) Color.White.copy(alpha = 0.88f) else navInactive
                val topBarIconColor = if (topBarOnHero) Color.White else MaterialTheme.colorScheme.onBackground
                val topBarWordmarkDark = if (topBarOnHero) true else isDark

                val wideTopBar: @Composable (Modifier) -> Unit = { barModifier ->
                    Column(
                        modifier = barModifier
                            .fillMaxWidth()
                            .background(topBarBg)
                            .statusBarsPadding()
                            .displayCutoutPadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 20.dp)
                                .focusGroup(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NetflikWordmark(heightDp = 24, onDarkSurface = topBarWordmarkDark)
                            Spacer(modifier = Modifier.width(24.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                wideNavItems.forEach { dest ->
                                    val selected = selectedTab == dest.tab
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (isWideSearchExpanded) isWideSearchExpanded = false
                                                switchTab(dest.tab)
                                            }
                                            .padding(horizontal = 12.dp)
                                            .testTag(dest.testTag),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.primary else topBarInactiveColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(bottom = 8.dp)
                                                    .width(22.dp)
                                                    .height(2.5.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(MaterialTheme.colorScheme.primary),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = {
                                        val next = !isWideSearchExpanded
                                        isWideSearchExpanded = next
                                        if (!next) {
                                            focusManager.clearFocus()
                                            if (selectedTab == MainTab.SEARCH && searchQuery.isBlank()) {
                                                switchTab(MainTab.HOME)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("wide_movie_search_toggle"),
                                ) {
                                    Icon(
                                        imageVector = if (isWideSearchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = if (isWideSearchExpanded) {
                                            stringResource(R.string.action_close_search)
                                        } else {
                                            stringResource(R.string.nav_search)
                                        },
                                        tint = if (isWideSearchExpanded || selectedTab == MainTab.SEARCH) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            topBarIconColor
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = { modeTransitionTargetTv = true },
                                    modifier = Modifier.testTag("wide_movie_tv_mode_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LiveTv,
                                        contentDescription = stringResource(R.string.nav_tv_mode),
                                        tint = topBarIconColor,
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = isWideSearchExpanded,
                            enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
                            exit = shrinkVertically(tween(170, easing = FastOutSlowInEasing)) + fadeOut(tween(130)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_placeholder),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { next ->
                                                if (selectedTab != MainTab.SEARCH) {
                                                    switchTab(MainTab.SEARCH)
                                                }
                                                viewModel.onSearchQueryChange(next)
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onBackground,
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    if (selectedTab != MainTab.SEARCH) {
                                                        switchTab(MainTab.SEARCH)
                                                    }
                                                    viewModel.submitSearch(searchQuery)
                                                    focusManager.clearFocus()
                                                },
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(wideSearchFocusRequester)
                                                .testTag("wide_movie_search_input"),
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.onSearchQueryChange("") },
                                            modifier = Modifier.testTag("wide_movie_search_clear"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.action_clear),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        isWideSearchExpanded = false
                                        focusManager.clearFocus()
                                        if (selectedTab == MainTab.SEARCH && searchQuery.isBlank()) {
                                            switchTab(MainTab.HOME)
                                        }
                                    },
                                    modifier = Modifier.testTag("wide_movie_search_close"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_close_search),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }
                        if (!useTransparentOverlayTopBar || isWideSearchExpanded) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                thickness = 0.5.dp,
                            )
                        }
                    }
                }

                if (useTransparentOverlayTopBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        tabContent(
                            if (isOverHero) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .padding(top = 56.dp)
                            },
                        )
                        wideTopBar(Modifier.align(Alignment.TopCenter))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        wideTopBar(Modifier)
                        tabContent(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            } else {
                // Full-screen scrolling content with floating collapsible capsule navigation bar overlaid
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(navState.nestedScrollConnection),
                ) {
                    tabContent(Modifier.fillMaxSize())

                    NetflikFloatingNavBar(
                        selectedTab = selectedTab,
                        collapsed = navState.collapsed,
                        onSelectTab = ::switchTab,
                        onExpand = navState::expand,
                        onQuickNavigate = ::switchTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        }

        // Animated full-screen overlay routes (Detail, SectionList & Player)
        AnimatedContent(
            targetState = topOverlay,
            contentKey = { overlay ->
                when (overlay) {
                    is AppOverlay.Detail -> "detail_${overlay.item.uniqueKey}"
                    is AppOverlay.Player -> "player_${overlay.args.item.uniqueKey}_${overlay.args.season}_${overlay.args.episode}"
                    is AppOverlay.OfflinePlayer -> "offline_${overlay.entry.id}"
                    is AppOverlay.SectionList -> "section_${overlay.title}"
                    is AppOverlay.Person -> "person_${overlay.member.id}"
                    null -> "none"
                }
            },
            transitionSpec = {
                when {
                    targetState is AppOverlay.Player || targetState is AppOverlay.OfflinePlayer -> {
                        (scaleIn(initialScale = 0.94f, animationSpec = tween(300, easing = FastOutSlowInEasing)) +
                            fadeIn(tween(260))) togetherWith fadeOut(tween(200))
                    }
                    (initialState is AppOverlay.Player || initialState is AppOverlay.OfflinePlayer) && targetState == null -> {
                        fadeIn(tween(220)) togetherWith
                            (scaleOut(targetScale = 0.94f, animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                                fadeOut(tween(200)))
                    }
                    targetState != null && initialState == null -> {
                        (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 4 } +
                            fadeIn(tween(260))) togetherWith fadeOut(tween(180))
                    }
                    targetState == null && initialState != null -> {
                        fadeIn(tween(200)) togetherWith
                            (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 4 } +
                                fadeOut(tween(200)))
                    }
                    else -> {
                        (slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 10 } +
                            fadeIn(tween(240))) togetherWith
                            (slideOutVertically(tween(200)) { -it / 12 } + fadeOut(tween(180)))
                    }
                }
            },
            label = "overlay_transition",
            modifier = Modifier.fillMaxSize(),
        ) { overlay ->
            when (overlay) {
                is AppOverlay.Detail -> {
                    val isSaved = watchlist.any { it.uniqueKey == overlay.item.uniqueKey }
                    DetailScreen(
                        fallbackItem = overlay.item,
                        uiState = detailState,
                        isSaved = isSaved,
                        downloads = downloads,
                        onBack = viewModel::popOverlay,
                        onRetry = viewModel::retryCurrentDetail,
                        onToggleSave = viewModel::toggleWatchlist,
                        onSeasonSelected = viewModel::selectSeason,
                        onPlayClick = { item, season, ep, imdbId, totalEps ->
                            viewModel.openPlayer(
                                item = item,
                                season = season,
                                episode = ep,
                                imdbId = imdbId,
                                totalEpisodesInSeason = totalEps,
                            )
                        },
                        onPlayOffline = viewModel::openOfflinePlayer,
                        onCancelDownload = viewModel::cancelDownload,
                        onRecommendationClick = viewModel::openDetail,
                        onCastClick = viewModel::openPerson,
                        onOpenTokenDialog = viewModel::openTokenDialog,
                        onSaveToken = viewModel::saveTmdbToken,
                        isSavingToken = isSavingToken,
                        tokenError = tokenError,
                    )
                }
                is AppOverlay.Player -> {
                    val isSaved = watchlist.any { it.uniqueKey == overlay.args.item.uniqueKey }
                    PlayerRoute(
                        args = overlay.args,
                        isSaved = isSaved,
                        preferredAudioLang = preferredAudioLang,
                        preferredSubtitleLang = preferredSubtitleLang,
                        seasons = playerSeasons,
                        selectedSeason = playerSelectedSeason,
                        episodes = playerEpisodes,
                        isLoadingEpisodes = isLoadingPlayerEpisodes,
                        onSelectSeason = viewModel::selectPlayerSeason,
                        onSelectPreferredAudio = viewModel::setPreferredAudioLang,
                        onSelectPreferredSubtitle = viewModel::setPreferredSubtitleLang,
                        onBack = viewModel::popOverlay,
                        onToggleSave = viewModel::toggleWatchlist,
                        onSourceChanged = viewModel::onPlayerSourceChanged,
                        onEpisodeChanged = viewModel::onPlayerEpisodeChanged,
                    )
                }
                is AppOverlay.OfflinePlayer -> {
                    OfflineVideoPlayerScreen(
                        entry = overlay.entry,
                        onBack = viewModel::popOverlay,
                    )
                }
                is AppOverlay.SectionList -> {
                    SectionListScreen(
                        title = overlay.title,
                        items = overlay.items,
                        onBack = viewModel::popOverlay,
                        onItemClick = viewModel::openDetail,
                    )
                }
                is AppOverlay.Person -> {
                    PersonScreen(
                        member = overlay.member,
                        uiState = personState,
                        onBack = viewModel::popOverlay,
                        onRetry = viewModel::retryCurrentPerson,
                        onItemClick = viewModel::openDetail,
                        onOpenTokenDialog = viewModel::openTokenDialog,
                        onSaveToken = viewModel::saveTmdbToken,
                        isSavingToken = isSavingToken,
                        tokenError = tokenError,
                    )
                }
                null -> Unit
            }
        }

        if (showTokenDialog) {
            TmdbTokenDialog(
                currentCustomToken = customTmdbToken,
                hasDefaultToken = viewModel.hasDefaultToken,
                isSaving = isSavingToken,
                errorMessage = tokenError,
                onDismiss = viewModel::dismissTokenDialog,
                onSave = viewModel::saveTmdbToken,
                onClear = viewModel::clearTmdbToken,
            )
        }

        // Dedicated Live TV Mode overlay when active
        if (isTvMode) {
            TvModeScreen(
                uiState = tvUiState,
                isRefreshing = isRefreshingTv,
                favoriteIds = tvFavorites,
                autoSwitchStreams = tvAutoSwitch,
                themeMode = themeMode,
                recentSearches = tvRecentSearches,
                onAddRecentSearch = viewModel::addTvRecentSearch,
                onRemoveRecentSearch = viewModel::removeTvRecentSearch,
                onClearRecentSearches = viewModel::clearTvRecentSearches,
                onRetry = { viewModel.loadTvChannels(forceRefresh = true) },
                onToggleFavorite = viewModel::toggleTvFavorite,
                onToggleAutoSwitch = viewModel::setTvAutoSwitch,
                onSelectThemeMode = viewModel::setThemeMode,
                onExitTvMode = {
                    viewModel.returnToMovieHome()
                    navState.reset()
                    modeTransitionTargetTv = false
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Theme-aware opening splash matching the user's saved mode (TV or Movie)
        if (showSplash) {
            if (startupReady) {
                NetflikSplashScreen(
                    isTvMode = isTvMode || lastAppMode == "tv",
                    onFinished = { showSplash = false },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                )
            }
        }

        // Theme-aware cutout logo splash when transitioning between Movie Mode and TV Mode
        val transitionTargetTv = modeTransitionTargetTv
        if (transitionTargetTv != null) {
            NetflikSplashScreen(
                isTvMode = transitionTargetTv,
                onMidpoint = {
                    isTvMode = transitionTargetTv
                    viewModel.setLastAppMode(if (transitionTargetTv) "tv" else "movie")
                    if (transitionTargetTv) {
                        viewModel.loadTvChannels()
                    }
                },
                onFinished = {
                    modeTransitionTargetTv = null
                },
            )
        }
    }
}
