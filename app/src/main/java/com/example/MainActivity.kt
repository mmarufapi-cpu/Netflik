package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppOverlay
import com.example.ui.MainTab
import com.example.ui.MainViewModel
import com.example.ui.components.NetflikFloatingNavBar
import com.example.ui.components.NetflikNavIcons
import com.example.ui.components.NetflikSplashScreen
import com.example.ui.components.TmdbTokenDialog
import com.example.ui.components.rememberCollapsibleNavState
import com.example.ui.screens.DetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HomeUiState
import com.example.ui.screens.PlayerRoute
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SectionListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.NetflikDarkNavBarBg
import com.example.ui.theme.NetflikDarkNavInactive
import com.example.ui.theme.NetflikLightNavBarBg
import com.example.ui.theme.NetflikLightNavInactive
import com.example.ui.theme.StreambertTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
            StreambertTheme(darkTheme = darkMode) {
                NetflikApp(viewModel = viewModel)
            }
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
fun NetflikApp(
    viewModel: MainViewModel = viewModel(),
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    val navState = rememberCollapsibleNavState()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val overlayStack by viewModel.overlayStack.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val selectedHomeCategory by viewModel.selectedHomeCategory.collectAsStateWithLifecycle()
    val homeCategoryItems by viewModel.homeCategoryItems.collectAsStateWithLifecycle()
    val isLoadingHomeCategory by viewModel.isLoadingHomeCategory.collectAsStateWithLifecycle()
    val moodBackdrops by viewModel.moodBackdrops.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val customTmdbToken by viewModel.customTmdbToken.collectAsStateWithLifecycle()
    val preferredSourceId by viewModel.preferredSourceId.collectAsStateWithLifecycle()
    val autoplayNext by viewModel.autoplayNext.collectAsStateWithLifecycle()
    val profileIndex by viewModel.profileIndex.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val showTokenDialog by viewModel.showTokenDialog.collectAsStateWithLifecycle()
    val isSavingToken by viewModel.isSavingToken.collectAsStateWithLifecycle()
    val tokenError by viewModel.tokenError.collectAsStateWithLifecycle()

    val navBarBg = if (darkMode) NetflikDarkNavBarBg else NetflikLightNavBarBg
    val navInactive = if (darkMode) NetflikDarkNavInactive else NetflikLightNavInactive

    val topOverlay = overlayStack.lastOrNull()
    val trendingForSearch = (homeState as? HomeUiState.Success)
        ?.feed
        ?.topRated
        .orEmpty()

    fun switchTab(tab: MainTab) {
        viewModel.selectTab(tab)
        navState.reset()
    }

    // Pressing Back on Settings / Search / Library returns cleanly to Home
    BackHandler(enabled = topOverlay == null && selectedTab != MainTab.HOME) {
        switchTab(MainTab.HOME)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
                when (selectedTab) {
                    MainTab.HOME -> HomeScreen(
                        uiState = homeState,
                        watchHistory = watchHistory,
                        selectedCategory = selectedHomeCategory,
                        categoryItems = homeCategoryItems,
                        isLoadingCategory = isLoadingHomeCategory,
                        onSelectCategory = { cat ->
                            viewModel.selectHomeCategory(cat.name, cat.movieGenreId, cat.tvGenreId)
                        },
                        onClearCategory = viewModel::clearHomeCategory,
                        onRetry = viewModel::loadHome,
                        onItemClick = viewModel::openDetail,
                        onQuickPlay = { item, s, e -> viewModel.openPlayer(item, s, e) },
                        onSearchTap = { switchTab(MainTab.SEARCH) },
                        onViewMore = viewModel::openSectionList,
                        onOpenTokenDialog = viewModel::openTokenDialog,
                        onSaveToken = viewModel::saveTmdbToken,
                        isSavingToken = isSavingToken,
                        tokenError = tokenError,
                        modifier = contentModifier,
                    )
                    MainTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        uiState = searchState,
                        trendingItems = trendingForSearch,
                        moodBackdrops = moodBackdrops,
                        onQueryChange = viewModel::onSearchQueryChange,
                        onSearchSubmit = viewModel::submitSearch,
                        onMoodClick = { mood ->
                            viewModel.searchByMood(mood.name, mood.movieGenreId, mood.tvGenreId)
                        },
                        onItemClick = viewModel::openDetail,
                        onOpenTokenDialog = viewModel::openTokenDialog,
                        onSaveToken = viewModel::saveTmdbToken,
                        isSavingToken = isSavingToken,
                        tokenError = tokenError,
                        modifier = contentModifier,
                    )
                    MainTab.WATCHLIST -> WatchlistScreen(
                        watchlist = watchlist,
                        watchHistory = watchHistory,
                        onItemClick = viewModel::openDetail,
                        onQuickPlay = { item, s, e -> viewModel.openPlayer(item, s, e) },
                        modifier = contentModifier,
                    )
                    MainTab.SETTINGS -> SettingsScreen(
                        selectedProfileIndex = profileIndex,
                        darkMode = darkMode,
                        autoplayNext = autoplayNext,
                        preferredSourceId = preferredSourceId,
                        customTokenSaved = customTmdbToken.isNotBlank(),
                        hasDefaultToken = viewModel.hasDefaultToken,
                        recentSearchCount = recentSearches.size,
                        onSelectProfile = viewModel::setProfileIndex,
                        onToggleDarkMode = viewModel::setDarkMode,
                        onToggleAutoplay = viewModel::setAutoplayNext,
                        onOpenTokenDialog = viewModel::openTokenDialog,
                        onSelectDefaultSource = viewModel::setDefaultSource,
                        onClearRecentSearches = viewModel::clearRecentSearches,
                        modifier = contentModifier,
                    )
                }
            }

            if (useNavRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = navBarBg,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        mainDestinations.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = navInactive,
                                    unselectedTextColor = navInactive,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                    tabContent(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    )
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
                        onQuickSearch = { switchTab(MainTab.SEARCH) },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        // Full-screen overlay routes (Detail & Player)
        when (topOverlay) {
            is AppOverlay.Detail -> {
                val isSaved = watchlist.any { it.uniqueKey == topOverlay.item.uniqueKey }
                DetailScreen(
                    fallbackItem = topOverlay.item,
                    uiState = detailState,
                    isSaved = isSaved,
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
                    onRecommendationClick = viewModel::openDetail,
                    onOpenTokenDialog = viewModel::openTokenDialog,
                    onSaveToken = viewModel::saveTmdbToken,
                    isSavingToken = isSavingToken,
                    tokenError = tokenError,
                )
            }
            is AppOverlay.Player -> {
                val isSaved = watchlist.any { it.uniqueKey == topOverlay.args.item.uniqueKey }
                PlayerRoute(
                    args = topOverlay.args,
                    isSaved = isSaved,
                    onBack = viewModel::popOverlay,
                    onToggleSave = viewModel::toggleWatchlist,
                    onSourceChanged = viewModel::onPlayerSourceChanged,
                    onEpisodeChanged = viewModel::onPlayerEpisodeChanged,
                )
            }
            is AppOverlay.SectionList -> {
                SectionListScreen(
                    title = topOverlay.title,
                    items = topOverlay.items,
                    onBack = viewModel::popOverlay,
                    onItemClick = viewModel::openDetail,
                )
            }
            null -> Unit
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

        // Pure-black opening splash where Netflik emerges from inside the red N
        if (showSplash) {
            NetflikSplashScreen(
                onFinished = { showSplash = false },
            )
        }
    }
}
