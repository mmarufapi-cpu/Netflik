package com.example.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.NetflikImagePlaceholder
import com.example.ui.components.ShareAppDialog
import com.example.ui.components.netflikInteractiveFocus
import com.example.ui.components.rememberCollapsibleNavState
import com.example.ui.components.scrollRevealItem
import com.example.ui.components.shimmerEffect
import com.example.ui.screens.AppearanceSelectorRow
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsLowEndDevice
import com.example.ui.theme.NetflikDarkNavBarBg
import com.example.ui.theme.NetflikDarkNavInactive
import com.example.ui.theme.NetflikLightNavBarBg
import com.example.ui.theme.NetflikLightNavInactive

@Composable
fun TvModeScreen(
    uiState: TvUiState,
    favoriteIds: Set<String>,
    autoSwitchStreams: Boolean,
    themeMode: String,
    onRetry: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectThemeMode: (String) -> Unit,
    onExitTvMode: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    recentSearches: List<String> = emptyList(),
    onAddRecentSearch: (String) -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
) {
    val context = LocalContext.current
    // Reuse the global Application ImageLoader (96MB disk cache, 25% memory cache, User-Agent, redirects, SVG support)
    val svgImageLoader = context.imageLoader

    var selectedTab by rememberSaveable { mutableStateOf(TvTab.LIVE) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterState by remember { mutableStateOf(TvFilterState()) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var activeChannel by remember { mutableStateOf<TvChannel?>(null) }

    val navState = rememberCollapsibleNavState()
    val isDark = LocalIsDarkTheme.current
    val isLowEnd = LocalIsLowEndDevice.current
    val navBarBg = if (isDark) NetflikDarkNavBarBg else NetflikLightNavBarBg
    val navInactive = if (isDark) NetflikDarkNavInactive else NetflikLightNavInactive

    val allChannels = (uiState as? TvUiState.Success)?.channels.orEmpty()

    // Derive categories strictly from the actual loaded channels (never hardcoded)
    val categoryCounts = remember(allChannels) {
        val counts = LinkedHashMap<String, Int>()
        allChannels.forEach { ch ->
            val cat = ch.category.ifBlank { "General" }
            counts[cat] = (counts[cat] ?: 0) + 1
        }
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    // Derive countries strictly from the actual loaded channels (never hardcoded)
    val countryCounts = remember(allChannels) {
        val counts = LinkedHashMap<String, Int>()
        allChannels.forEach { ch ->
            val country = ch.country.trim()
            if (country.isNotBlank()) {
                counts[country] = (counts[country] ?: 0) + 1
            }
        }
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    // Pre-index all channels once on a background thread so typing never runs Regex on Main Thread
    var indexedChannels by remember { mutableStateOf<List<TvIndexedChannel>>(emptyList()) }
    LaunchedEffect(allChannels) {
        if (allChannels.isEmpty()) {
            indexedChannels = emptyList()
        } else {
            indexedChannels = withContext(Dispatchers.Default) {
                TvChannelMatcher.buildIndex(allChannels)
            }
        }
    }

    // Debounce typing to keep keyboard input completely fluid
    var debouncedQuery by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(110)
            debouncedQuery = searchQuery
        }
    }

    // Single off-main-thread pass computing BOTH ranked channels and live suggestions
    var filteredChannels by remember { mutableStateOf(allChannels) }
    var liveSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var isFilteringChannels by remember { mutableStateOf(false) }
    LaunchedEffect(allChannels, indexedChannels, debouncedQuery, filterState, favoriteIds, categoryCounts, countryCounts) {
        if (allChannels.isEmpty()) {
            filteredChannels = emptyList()
            liveSuggestions = emptyList()
            isFilteringChannels = false
            return@LaunchedEffect
        }
        if (indexedChannels.size != allChannels.size) {
            isFilteringChannels = true
            return@LaunchedEffect
        }
        isFilteringChannels = true
        val (ranked, suggestions) = withContext(Dispatchers.Default) {
            val rawQ = debouncedQuery.trim()
            val indexReady = true
            val base: List<TvIndexedChannel> = if (indexReady) {
                indexedChannels.filter { idx ->
                    val ch = idx.channel
                    val matchesCat = filterState.selectedCategory == "All" ||
                        ch.category.equals(filterState.selectedCategory, ignoreCase = true)
                    val matchesCountry = filterState.selectedCountry == "All" ||
                        ch.country.equals(filterState.selectedCountry, ignoreCase = true)
                    val matchesFav = !filterState.favoritesOnly || ch.id in favoriteIds
                    val matchesHd = !filterState.hdOnly || ch.hasHd
                    val matchesMulti = !filterState.multiStreamOnly || ch.hasBackupLinks
                    matchesCat && matchesCountry && matchesFav && matchesHd && matchesMulti
                }
            } else {
                emptyList()
            }

            val searched: List<TvChannel> = when {
                !indexReady -> allChannels.filter { ch ->
                    val matchesCat = filterState.selectedCategory == "All" ||
                        ch.category.equals(filterState.selectedCategory, ignoreCase = true)
                    val matchesCountry = filterState.selectedCountry == "All" ||
                        ch.country.equals(filterState.selectedCountry, ignoreCase = true)
                    val matchesFav = !filterState.favoritesOnly || ch.id in favoriteIds
                    val matchesHd = !filterState.hdOnly || ch.hasHd
                    val matchesMulti = !filterState.multiStreamOnly || ch.hasBackupLinks
                    matchesCat && matchesCountry && matchesFav && matchesHd && matchesMulti
                }
                rawQ.isBlank() -> base.map { it.channel }
                else -> TvChannelMatcher.filterAndRankIndexed(base, rawQ)
            }

            val sorted = when (filterState.sortOrder) {
                TvSortOrder.DEFAULT -> searched
                TvSortOrder.A_TO_Z -> searched.sortedBy { it.name.lowercase() }
                TvSortOrder.Z_TO_A -> searched.sortedByDescending { it.name.lowercase() }
            }

            val builtSuggestions = if (rawQ.length >= 2) {
                TvChannelMatcher.buildSuggestionsFromResults(
                    rawQuery = rawQ,
                    categories = categoryCounts.map { it.first },
                    countries = countryCounts.map { it.first },
                    rankedChannels = if (rawQ.isNotBlank()) searched else emptyList(),
                    limit = 5,
                )
            } else {
                emptyList()
            }
            sorted to builtSuggestions
        }
        filteredChannels = ranked
        liveSuggestions = suggestions
        isFilteringChannels = false
    }

    val isPreparingChannels = uiState is TvUiState.Success &&
        allChannels.isNotEmpty() &&
        filteredChannels.isEmpty() &&
        (isFilteringChannels || indexedChannels.size != allChannels.size || (debouncedQuery.isBlank() && filterState == TvFilterState()))

    val favoriteChannels = remember(allChannels, favoriteIds) {
        allChannels.filter { it.id in favoriteIds }
    }

    fun switchTab(tab: TvTab) {
        selectedTab = tab
        navState.reset()
    }

    // Keep users inside TV Mode on Back press (never jump back to Movie Mode unexpectedly)
    BackHandler(enabled = activeChannel == null && (selectedTab != TvTab.LIVE || searchQuery.isNotEmpty())) {
        when {
            selectedTab != TvTab.LIVE -> switchTab(TvTab.LIVE)
            searchQuery.isNotEmpty() -> searchQuery = ""
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            val contentArea: @Composable (Modifier) -> Unit = { contentMod ->
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val dir = if (forward) 1 else -1
                        (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * (it / 8) } +
                            fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -dir * (it / 10) } +
                                fadeOut(tween(160)))
                    },
                    label = "tv_tab_transition",
                    modifier = contentMod,
                ) { tab ->
                    when (tab) {
                        TvTab.LIVE -> TvLiveFeedTab(
                            uiState = uiState,
                            isRefreshing = isRefreshing,
                            isPreparingChannels = isPreparingChannels,
                            allChannels = allChannels,
                            allCount = allChannels.size,
                            filteredChannels = filteredChannels,
                            liveSuggestions = liveSuggestions,
                            searchQuery = searchQuery,
                            recentSearches = recentSearches,
                            filterState = filterState,
                            imageLoader = svgImageLoader,
                            onSearchChange = { searchQuery = it },
                            onSearchSubmit = { q ->
                                if (q.trim().length >= 2) onAddRecentSearch(q.trim())
                            },
                            onRemoveRecentSearch = onRemoveRecentSearch,
                            onClearRecentSearches = onClearRecentSearches,
                            onResetFilters = { filterState = TvFilterState() },
                            onOpenFilters = { showFiltersSheet = true },
                            onRetry = onRetry,
                            onChannelClick = { ch ->
                                if (searchQuery.trim().length >= 2) {
                                    onAddRecentSearch(searchQuery.trim())
                                }
                                activeChannel = ch
                            },
                        )
                        TvTab.FAVORITES -> TvFavoritesTab(
                            channels = favoriteChannels,
                            imageLoader = svgImageLoader,
                            onChannelClick = { ch -> activeChannel = ch },
                            onRemoveFavorite = onToggleFavorite,
                        )
                        TvTab.SETTINGS -> TvSettingsTab(
                            themeMode = themeMode,
                            autoSwitchStreams = autoSwitchStreams,
                            onSelectThemeMode = onSelectThemeMode,
                            onToggleAutoSwitch = onToggleAutoSwitch,
                            onBackToMovies = onExitTvMode,
                        )
                    }
                }
            }

            if (useNavRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    NavigationRail(
                        containerColor = navBarBg,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .displayCutoutPadding(),
                    ) {
                        TvTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tvTabIcon(tab),
                                        contentDescription = stringResource(tvTabLabelRes(tab)),
                                    )
                                },
                                label = { Text(stringResource(tvTabLabelRes(tab))) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = navInactive,
                                    unselectedTextColor = navInactive,
                                ),
                            )
                        }
                    }
                    contentArea(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(navState.nestedScrollConnection),
                ) {
                    contentArea(Modifier.fillMaxSize())

                    TvFloatingNavBar(
                        selectedTab = selectedTab,
                        collapsed = navState.collapsed,
                        onSelectTab = ::switchTab,
                        onExpand = navState::expand,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        // Fullscreen channel player overlay
        val currentPlayerChannel = activeChannel
        if (currentPlayerChannel != null) {
            TvPlayerScreen(
                channel = currentPlayerChannel,
                allChannels = allChannels,
                favoriteIds = favoriteIds,
                isFavorite = currentPlayerChannel.id in favoriteIds,
                autoSwitchEnabled = autoSwitchStreams,
                imageLoader = svgImageLoader,
                onBack = { activeChannel = null },
                onToggleFavorite = onToggleFavorite,
                onSelectChannel = { next -> activeChannel = next },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (showFiltersSheet) {
            TvFiltersBottomSheet(
                filterState = filterState,
                allCount = allChannels.size,
                categoryCounts = categoryCounts,
                countryCounts = countryCounts,
                resultCount = filteredChannels.size,
                onUpdate = { filterState = it },
                onReset = {
                    filterState = TvFilterState()
                },
                onDismiss = { showFiltersSheet = false },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvLiveFeedTab(
    uiState: TvUiState,
    isRefreshing: Boolean,
    isPreparingChannels: Boolean,
    allChannels: List<TvChannel>,
    allCount: Int,
    filteredChannels: List<TvChannel>,
    liveSuggestions: List<String>,
    searchQuery: String,
    recentSearches: List<String>,
    filterState: TvFilterState,
    imageLoader: ImageLoader,
    onSearchChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onResetFilters: () -> Unit,
    onOpenFilters: () -> Unit,
    onRetry: () -> Unit,
    onChannelClick: (TvChannel) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val isDark = LocalIsDarkTheme.current
    var isSearchFocused by remember { mutableStateOf(false) }

    val triggerPx = with(density) { 86.dp.toPx() }
    val restingPx = with(density) { 64.dp.toPx() }
    val maxPullPx = with(density) { 165.dp.toPx() }
    val pullOffset = remember { Animatable(0f) }

    // Smooth quick-return auto-hiding header (hides on scroll down, returns on slight scroll up)
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val defaultHeaderDp = 104.dp
    val headerTopPadding = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        defaultHeaderDp
    }

    // Keep controls revealed when search query is active or focused
    LaunchedEffect(searchQuery, isSearchFocused) {
        if (searchQuery.isNotEmpty() || isSearchFocused) {
            headerOffsetPx = 0f
        }
    }

    val busyRefreshing = isRefreshing || uiState is TvUiState.Loading

    LaunchedEffect(isRefreshing, busyRefreshing) {
        if (isRefreshing) {
            headerOffsetPx = 0f
            pullOffset.animateTo(
                targetValue = restingPx,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            )
        } else if (!busyRefreshing && pullOffset.value > 0f) {
            pullOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 280f),
            )
        }
    }

    val scrollConnection = remember(busyRefreshing, triggerPx, maxPullPx) {
        object : NestedScrollConnection {
            private fun isAtTop(): Boolean =
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < 0f && pullOffset.value > 0f && source == NestedScrollSource.UserInput) {
                    val consumed = dy.coerceAtLeast(-pullOffset.value)
                    val next = (pullOffset.value + consumed).coerceAtLeast(0f)
                    scope.launch { pullOffset.snapTo(next) }
                    return Offset(0f, consumed)
                }
                // Quick-return hide/show of the frameless top bar
                val maxHide = headerHeightPx.toFloat()
                if (maxHide > 0f && !isSearchFocused && searchQuery.isEmpty() && pullOffset.value <= 0f) {
                    val nextOffset = (headerOffsetPx + dy).coerceIn(-maxHide, 0f)
                    headerOffsetPx = nextOffset
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && isAtTop() && !busyRefreshing) {
                    if (headerOffsetPx < -2f) {
                        headerOffsetPx = 0f
                    }
                    val current = pullOffset.value
                    val resistance = (1f - (current / maxPullPx)).coerceIn(0.16f, 0.62f)
                    val next = (current + available.y * resistance).coerceIn(0f, maxPullPx)
                    scope.launch { pullOffset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val current = pullOffset.value
                if (current > 0f) {
                    if (current >= triggerPx && !busyRefreshing) {
                        onRetry()
                        pullOffset.animateTo(
                            targetValue = restingPx,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                        )
                    } else if (!busyRefreshing) {
                        pullOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 280f),
                        )
                    }
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    val activeFilterCount = filterState.activeSheetFilterCount
    val showScrolledDivider by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(scrollConnection),
    ) {
        val gridCols = when {
            maxWidth >= 960.dp -> 8
            maxWidth >= 600.dp -> 6
            maxWidth < 360.dp -> 3
            else -> 4
        }
        val channelRows = remember(filteredChannels, gridCols) {
            filteredChannels.chunked(gridCols)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .graphicsLayer {
                    translationY = pullOffset.value * 0.25f
                },
            contentPadding = PaddingValues(top = headerTopPadding + 6.dp, bottom = 124.dp),
        ) {
            if (activeFilterCount > 0 && uiState is TvUiState.Success) {
                item(key = "tv_active_filter_summary") {
                    val activeParts = buildList {
                        if (filterState.selectedCategory != "All") add(filterState.selectedCategory)
                        if (filterState.selectedCountry != "All") add(filterState.selectedCountry)
                        if (filterState.favoritesOnly) add("Favorites")
                        if (filterState.hdOnly) add("HD")
                        if (filterState.multiStreamOnly) add("Multi-stream")
                        if (filterState.sortOrder != TvSortOrder.DEFAULT) add(filterState.sortOrder.label)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${activeParts.joinToString(" · ")} (${filteredChannels.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.tv_filters_reset),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onResetFilters() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("tv_active_filter_reset"),
                        )
                    }
                }
            }

        // Non-sticky live suggestions panel (scrolls naturally and never bloats sticky header)
        if (isSearchFocused && searchQuery.trim().length >= 2 && liveSuggestions.isNotEmpty()) {
            item(key = "tv_live_suggestions") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .testTag("tv_search_suggestions_panel"),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        liveSuggestions.forEachIndexed { idx, hint ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSearchChange(hint)
                                        onSearchSubmit(hint)
                                        focusManager.clearFocus()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (idx < liveSuggestions.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else if (searchQuery.isBlank() && recentSearches.isNotEmpty() && isSearchFocused) {
            // Human-crafted calm recent searches list shown only when focused & query empty (non-sticky!)
            item(key = "tv_recent_searches") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.search_recent_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.search_clear_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onClearRecentSearches() }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val shownRecents = recentSearches.take(5)
                    shownRecents.forEachIndexed { idx, prev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSearchChange(prev)
                                    onSearchSubmit(prev)
                                    focusManager.clearFocus()
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = prev,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onRemoveRecentSearch(prev) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $prev",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (idx < shownRecents.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                thickness = 0.5.dp,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        when (uiState) {
            TvUiState.Loading -> {
                item(key = "tv_loading") {
                    TvLoadingGrid()
                }
            }
            is TvUiState.Error -> {
                item(key = "tv_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LiveTv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text = stringResource(R.string.tv_load_error),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("tv_retry_button"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
            is TvUiState.Success -> {
                if (isPreparingChannels) {
                    item(key = "tv_preparing") {
                        TvLoadingGrid()
                    }
                } else if (filteredChannels.isEmpty()) {
                    item(key = "tv_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 72.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.tv_empty_channels),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    items(
                        items = channelRows,
                        key = { row -> "row_${row.first().id}" },
                        contentType = { "tv_channel_row" },
                    ) { rowItems ->
                        val rowKey = "row_${rowItems.first().id}"
                        val isLowEnd = LocalIsLowEndDevice.current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                                .scrollRevealItem(
                                    listState = listState,
                                    itemKey = rowKey,
                                    enabled = !isLowEnd,
                                    topFadeHeightFraction = 0.22f,
                                    bottomRevealFraction = 0.20f,
                                    maxShiftPx = 22f,
                                )
                                .animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { ch ->
                                TvChannelGridCell(
                                    channel = ch,
                                    imageLoader = imageLoader,
                                    onClick = { onChannelClick(ch) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(gridCols - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        }

        // Frameless auto-hiding header (NO cards, NO borders, hides on scroll down & glides back on scroll up)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .clipToBounds(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = headerOffsetPx + pullOffset.value * 0.25f
                    }
                    .onSizeChanged { headerHeightPx = it.height }
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Image(
                        painter = painterResource(
                            id = if (isDark) R.drawable.logo_netflik_tv else R.drawable.logo_netflik_tv_light,
                        ),
                        contentDescription = "Netflik TV",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(28.dp)
                            .testTag("tv_brand_logo"),
                    )
                    if (allCount > 0) {
                        Text(
                            text = "$allCount live",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Redesigned sleek search pill + crisp filter button (no harsh outer card borders)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val pillColor = if (isDark) {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(pillColor)
                            .then(
                                if (isSearchFocused) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        RoundedCornerShape(14.dp),
                                    )
                                } else Modifier
                            )
                            .padding(start = 14.dp, end = if (searchQuery.isNotEmpty()) 2.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (isSearchFocused) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.tv_search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        onSearchSubmit(searchQuery)
                                        focusManager.clearFocus()
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isSearchFocused = it.isFocused }
                                    .testTag("tv_search_input"),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }

                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onOpenFilters,
                            modifier = Modifier.testTag("tv_filters_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.tv_filters_title),
                                tint = if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        if (activeFilterCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = activeFilterCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.sp),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                if (showScrolledDivider) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                        thickness = 0.5.dp,
                    )
                }
            }
        }

        // Clean, native Material 3 circular pull-to-refresh disc (no cluttered text pill)
        val indicatorProgress = (pullOffset.value / triggerPx).coerceIn(0f, 1.25f)
        if (pullOffset.value > 4f || isRefreshing) {
            val clamped = indicatorProgress.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .graphicsLayer {
                        alpha = if (isRefreshing) 1f else clamped
                        translationY = (pullOffset.value * 0.65f - 28f).coerceAtLeast(-28f)
                        val s = if (isRefreshing) 1f else (0.72f + 0.28f * clamped)
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.6.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            CircularProgressIndicator(
                                progress = { clamped * 0.85f },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                strokeWidth = 2.6.dp,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        rotationZ = clamped * 270f
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class TvIndexedChannel(
    val channel: TvChannel,
    val nameNorm: String,
    val nameNoSpace: String,
    val catNorm: String,
    val countryNorm: String,
    val langNorm: String,
    val qualityNorm: String,
    val haystack: String,
    val hayTokens: List<String>,
)

private object TvChannelMatcher {
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    private val aliasMap = mapOf(
        "bd" to listOf("bangladesh", "bengali", "bangla"),
        "bangla" to listOf("bengali", "bangladesh", "bd"),
        "bengali" to listOf("bangla", "bangladesh"),
        "in" to listOf("india", "hindi"),
        "ind" to listOf("india", "hindi"),
        "indian" to listOf("india", "hindi"),
        "pk" to listOf("pakistan", "urdu"),
        "pak" to listOf("pakistan", "urdu"),
        "us" to listOf("united states", "usa", "america"),
        "usa" to listOf("united states", "america"),
        "uk" to listOf("united kingdom", "britain", "england"),
        "kr" to listOf("south korea", "korea", "korean"),
        "jp" to listOf("japan", "japanese"),
        "tr" to listOf("turkey", "turkish"),
        "fr" to listOf("france", "french"),
        "de" to listOf("germany", "german"),
        "es" to listOf("spain", "spanish"),
        "it" to listOf("italy", "italian"),
        "ru" to listOf("russia", "russian"),
        "cn" to listOf("china", "chinese"),
        "ae" to listOf("united arab emirates", "uae", "dubai", "arabic"),
        "uae" to listOf("united arab emirates", "arabic"),
        "sa" to listOf("saudi arabia", "arabic"),
        "sport" to listOf("sports", "cricket", "football", "soccer"),
        "cricket" to listOf("sports", "cricket"),
        "football" to listOf("sports", "soccer"),
        "movie" to listOf("movies", "cinema", "film"),
        "film" to listOf("movies", "cinema"),
        "cartoon" to listOf("kids", "animation", "children"),
        "kid" to listOf("kids", "children", "animation"),
        "islamic" to listOf("religious", "islam", "quran", "peace"),
        "song" to listOf("music"),
        "songs" to listOf("music"),
        "doc" to listOf("documentary"),
        "docs" to listOf("documentary"),
        "fhd" to listOf("1080", "fhd"),
        "hd" to listOf("hd", "fhd", "1080", "720", "4k"),
    )

    private fun norm(s: String): String =
        s.lowercase().replace(NON_ALNUM_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()

    fun buildIndex(channels: List<TvChannel>): List<TvIndexedChannel> = channels.map { ch ->
        val nameNorm = norm(ch.name)
        val catNorm = norm(ch.category)
        val countryNorm = norm(ch.country)
        val langNorm = norm(ch.language)
        val qualityNorm = ch.streams.joinToString(" ") { it.quality.lowercase() }
        val haystack = "$nameNorm $catNorm $countryNorm $langNorm $qualityNorm"
        TvIndexedChannel(
            channel = ch,
            nameNorm = nameNorm,
            nameNoSpace = nameNorm.replace(" ", ""),
            catNorm = catNorm,
            countryNorm = countryNorm,
            langNorm = langNorm,
            qualityNorm = qualityNorm,
            haystack = haystack,
            hayTokens = haystack.split(' ').filter { it.isNotBlank() },
        )
    }

    private fun isCloseToken(a: String, b: String): Boolean {
        if (a == b || b.startsWith(a) || (a.length >= 3 && b.contains(a))) return true
        if (a.length < 4 || b.length < 4 || kotlin.math.abs(a.length - b.length) > 1) return false
        var mismatches = 0
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                mismatches++
                if (mismatches > 1) return false
                if (a.length == b.length) {
                    if (i + 1 < a.length && a[i] == b[j + 1] && a[i + 1] == b[j]) {
                        i += 2
                        j += 2
                    } else {
                        i++
                        j++
                    }
                } else if (a.length > b.length) {
                    i++
                } else {
                    j++
                }
            }
        }
        return mismatches + (a.length - i) + (b.length - j) <= 1
    }

    fun filterAndRankIndexed(indexed: List<TvIndexedChannel>, rawQuery: String): List<TvChannel> {
        val normQ = norm(rawQuery)
        if (normQ.isBlank()) return indexed.map { it.channel }
        val noSpaceQ = normQ.replace(" ", "")
        val splitTokens = normQ.split(' ').filter { it.isNotBlank() }
        val tokens = splitTokens.filter { it != "tv" && it != "channel" && it != "live" }
            .ifEmpty { splitTokens }

        val scored = ArrayList<Pair<TvChannel, Int>>(indexed.size / 4 + 1)
        for (item in indexed) {
            var score = 0
            when {
                item.nameNorm == normQ || item.nameNoSpace == noSpaceQ -> score += 120
                item.nameNorm.startsWith(normQ) || item.nameNoSpace.startsWith(noSpaceQ) -> score += 90
                item.nameNorm.contains(normQ) || item.nameNoSpace.contains(noSpaceQ) -> score += 65
            }

            var allMatched = true
            for (tok in tokens) {
                val aliases = aliasMap[tok].orEmpty()
                val directHit = item.nameNorm.contains(tok) || item.catNorm.contains(tok) ||
                    item.countryNorm.contains(tok) || item.langNorm.contains(tok) || item.qualityNorm.contains(tok)
                val aliasHit = aliases.any { al -> item.haystack.contains(al) }
                val fuzzyHit = if (!directHit && !aliasHit && tok.length >= 4) {
                    item.hayTokens.any { ht -> isCloseToken(tok, ht) }
                } else false

                if (!directHit && !aliasHit && !fuzzyHit) {
                    allMatched = false
                    break
                }
                score += when {
                    item.nameNorm.contains(tok) -> 28
                    item.countryNorm.contains(tok) || item.langNorm.contains(tok) -> 20
                    item.catNorm.contains(tok) -> 18
                    aliasHit -> 14
                    else -> 10
                }
            }

            if (allMatched && score > 0) {
                val ch = item.channel
                if (!ch.logoUrl.isNullOrBlank()) score += 4
                if (ch.hasHd) score += 2
                if (ch.hasBackupLinks) score += 2
                scored.add(ch to score)
            }
        }
        return scored.sortedByDescending { it.second }.map { it.first }
    }

    fun buildSuggestionsFromResults(
        rawQuery: String,
        categories: List<String>,
        countries: List<String>,
        rankedChannels: List<TvChannel>,
        limit: Int = 5,
    ): List<String> {
        val trimmed = rawQuery.trim()
        val normQ = norm(trimmed)
        if (normQ.length < 2) return emptyList()
        val results = LinkedHashSet<String>()

        categories.asSequence()
            .filter { it.isNotBlank() && norm(it).contains(normQ) && !it.equals(trimmed, true) }
            .take(2)
            .forEach { results.add(it) }

        countries.asSequence()
            .filter { it.isNotBlank() && norm(it).contains(normQ) && !it.equals(trimmed, true) }
            .take(2)
            .forEach { results.add(it) }

        for (ch in rankedChannels) {
            if (results.size >= limit) break
            val name = ch.name.trim()
            if (name.isNotBlank() && !name.equals(trimmed, true)) {
                results.add(name)
            }
        }
        return results.take(limit)
    }
}

@Composable
private fun TvLoadingGrid() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.tv_loading_channels),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        repeat(6) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(4) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .shimmerEffect(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .shimmerEffect(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .shimmerEffect(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvChannelGridCell(
    channel: TvChannel,
    imageLoader: ImageLoader,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(14.dp),
                scaleOnFocus = 1.05f,
                scaleOnHover = 1.02f,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("tv_channel_${channel.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            TvChannelLogoCircle(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                imageLoader = imageLoader,
                sizeDp = 68,
            )
            if (channel.hasHd) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 0.dp, top = 0.dp),
                ) {
                    Text(
                        text = "HD",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp, bottom = 2.dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE50914)),
            )
        }
        Text(
            text = channel.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp,
        )
    }
}

@Composable
internal fun TvChannelLogoCircle(
    logoUrl: String?,
    channelName: String,
    imageLoader: ImageLoader,
    sizeDp: Int,
) {
    val isDark = LocalIsDarkTheme.current
    val fallbackBg = if (isDark) Color(0xFF1F1F24) else Color(0xFFF3F3F5)
    val borderCol = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (!logoUrl.isNullOrBlank()) Color.White else fallbackBg)
            .border(1.dp, borderCol, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val ctx = LocalContext.current
            val isLowEnd = LocalIsLowEndDevice.current
            var isLoading by remember(logoUrl) { mutableStateOf(true) }
            var loadFailed by remember(logoUrl) { mutableStateOf(false) }
            val logoRequest = remember(ctx, logoUrl, sizeDp, isLowEnd) {
                val scale = if (isLowEnd) 1.0f else 1.5f
                val maxPx = if (isLowEnd) 160 else 256
                val px = (sizeDp * ctx.resources.displayMetrics.density * scale).toInt().coerceIn(72, maxPx)
                ImageRequest.Builder(ctx)
                    .data(logoUrl)
                    .size(px)
                    .precision(Precision.INEXACT)
                    .crossfade(if (isLowEnd) 0 else 140)
                    .build()
            }
            if (loadFailed) {
                NetflikImagePlaceholder(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    animated = false,
                    logoFraction = 0.42f,
                )
            } else {
                if (isLoading) {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        logoFraction = 0.40f,
                    )
                }
                AsyncImage(
                    model = logoRequest,
                    imageLoader = imageLoader,
                    contentDescription = channelName,
                    contentScale = ContentScale.Fit,
                    onLoading = { isLoading = true },
                    onSuccess = { isLoading = false },
                    onError = {
                        isLoading = false
                        loadFailed = true
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(9.dp),
                )
            }
        } else {
            NetflikImagePlaceholder(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                animated = false,
                logoFraction = 0.40f,
            )
        }
    }
}

@Composable
private fun TvFavoritesTab(
    channels: List<TvChannel>,
    imageLoader: ImageLoader,
    onChannelClick: (TvChannel) -> Unit,
    onRemoveFavorite: (String) -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val categories = remember(channels) {
        val cats = channels
            .mapNotNull { it.category.trim().takeIf { c -> c.isNotBlank() } }
            .distinct()
            .sorted()
        if (cats.size >= 2) listOf("All") + cats else emptyList()
    }
    var selectedCategory by remember(categories) {
        mutableStateOf("All")
    }
    val visibleChannels = remember(channels, selectedCategory) {
        if (selectedCategory == "All" || categories.isEmpty()) channels
        else channels.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }
    val favListState = rememberLazyListState()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        val cols = when {
            maxWidth >= 960.dp -> 4
            maxWidth >= 680.dp -> 3
            maxWidth >= 360.dp -> 2
            else -> 1
        }
        val rows = remember(visibleChannels, cols) {
            visibleChannels.chunked(cols)
        }
        val cardBg = if (isDark) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }
        val isLowEnd = LocalIsLowEndDevice.current
        val cardBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.7f)

        LazyColumn(
            state = favListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "fav_header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.tv_favorites_title),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (channels.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                    Text(
                                        text = if (channels.size == 1) "1 saved channel" else "${channels.size} saved channels",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (channels.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(0.5.dp, cardBorder),
                            ) {
                                Text(
                                    text = "${visibleChannels.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    if (categories.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(categories, key = { "fav_cat_$it" }) { cat ->
                                val selected = selectedCategory == cat
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onBackground
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = if (selected) null else BorderStroke(0.5.dp, cardBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { selectedCategory = cat }
                                        .testTag("tv_fav_filter_${cat.lowercase()}"),
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.background
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (channels.isEmpty()) {
                item(key = "fav_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 84.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.5.dp, cardBorder),
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.StarOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        Text(
                            text = "No saved channels",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.tv_empty_favorites),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 320.dp),
                        )
                    }
                }
            } else {
                items(
                    items = rows,
                    key = { row -> "fav_row_${row.first().id}" },
                    contentType = { "tv_fav_deck_row" },
                ) { rowItems ->
                    val rowKey = "fav_row_${rowItems.first().id}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollRevealItem(
                                listState = favListState,
                                itemKey = rowKey,
                                enabled = !isLowEnd,
                                topFadeHeightFraction = 0.14f,
                                bottomRevealFraction = 0.16f,
                                maxShiftPx = 18f,
                            )
                            .animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { ch ->
                            TvFavoriteChannelCard(
                                channel = ch,
                                imageLoader = imageLoader,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onClick = { onChannelClick(ch) },
                                onRemoveFavorite = { onRemoveFavorite(ch.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(cols - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvFavoriteChannelCard(
    channel: TvChannel,
    imageLoader: ImageLoader,
    cardBg: Color,
    cardBorder: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    onRemoveFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val logoFallbackBg = if (isDark) Color(0xFF1F1F24) else Color(0xFFF3F3F5)
    val subtitleText = remember(channel.category, channel.country, channel.language) {
        listOfNotNull(
            channel.category.takeIf { it.isNotBlank() },
            channel.country.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { channel.language }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(0.75.dp, cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(16.dp),
                scaleOnFocus = 1.03f,
                scaleOnHover = 1.015f,
            )
            .clickable(onClick = onClick)
            .testTag("tv_fav_card_${channel.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!channel.logoUrl.isNullOrBlank()) Color.White else logoFallbackBg)
                            .border(0.5.dp, cardBorder, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!channel.logoUrl.isNullOrBlank()) {
                            val ctx = LocalContext.current
                            val isLowEnd = LocalIsLowEndDevice.current
                            var isLoading by remember(channel.logoUrl) { mutableStateOf(true) }
                            var loadFailed by remember(channel.logoUrl) { mutableStateOf(false) }
                            val logoRequest = remember(ctx, channel.logoUrl, isLowEnd) {
                                val scale = if (isLowEnd) 1.0f else 1.5f
                                val maxPx = if (isLowEnd) 144 else 256
                                val px = (50 * ctx.resources.displayMetrics.density * scale).toInt().coerceIn(72, maxPx)
                                ImageRequest.Builder(ctx)
                                    .data(channel.logoUrl)
                                    .size(px)
                                    .precision(Precision.INEXACT)
                                    .crossfade(if (isLowEnd) 0 else 140)
                                    .build()
                            }
                            if (loadFailed) {
                                NetflikImagePlaceholder(
                                    modifier = Modifier.fillMaxSize(),
                                    animated = false,
                                    logoFraction = 0.42f,
                                )
                            } else {
                                if (isLoading) {
                                    DelayedNetflikPlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        logoFraction = 0.40f,
                                    )
                                }
                                AsyncImage(
                                    model = logoRequest,
                                    imageLoader = imageLoader,
                                    contentDescription = channel.name,
                                    contentScale = ContentScale.Fit,
                                    onLoading = { isLoading = true },
                                    onSuccess = { isLoading = false },
                                    onError = {
                                        isLoading = false
                                        loadFailed = true
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp),
                                )
                            }
                        } else {
                            NetflikImagePlaceholder(
                                modifier = Modifier.fillMaxSize(),
                                animated = false,
                                logoFraction = 0.40f,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }

                IconButton(
                    onClick = onRemoveFavorite,
                    modifier = Modifier.testTag("tv_fav_remove_${channel.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Remove favorite",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleText.isNotBlank()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (channel.hasHd || channel.hasBackupLinks) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (channel.hasHd) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = "HD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (channel.hasBackupLinks) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = "${channel.streams.size} streams",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSettingsTab(
    themeMode: String,
    autoSwitchStreams: Boolean,
    onSelectThemeMode: (String) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onBackToMovies: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    var showShareDialog by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 124.dp),
    ) {
        item(key = "tv_settings_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tv_nav_settings),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Image(
                    painter = painterResource(
                        id = if (isDark) R.drawable.logo_netflik_tv else R.drawable.logo_netflik_tv_light
                    ),
                    contentDescription = "Netflik TV",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
        }

        item(key = "tv_appearance") {
            AppearanceSelectorRow(
                selectedMode = themeMode,
                onSelectMode = onSelectThemeMode,
            )
        }

        item(key = "tv_auto_switch") {
            TvSwitchRow(
                title = stringResource(R.string.tv_auto_switch),
                subtitle = stringResource(R.string.tv_auto_switch_sub),
                checked = autoSwitchStreams,
                onCheckedChange = onToggleAutoSwitch,
                testTag = "tv_auto_switch_row",
            )
        }

        item(key = "tv_back_movies") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBackToMovies)
                    .testTag("tv_back_to_movies_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.tv_back_to_movies),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.tv_back_to_movies_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            }
        }

        item(key = "tv_share_friends") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showShareDialog = true }
                    .testTag("tv_share_friends_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_share_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_share_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            }
        }
    }
    }

    if (showShareDialog) {
        ShareAppDialog(onDismiss = { showShareDialog = false })
    }
}

@Composable
private fun TvSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "tv_switch_track",
    )
    val density = LocalDensity.current
    val knobOffsetPx by animateFloatAsState(
        targetValue = with(density) { (if (checked) 21.dp else 3.dp).toPx() },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tv_switch_knob_px",
    )
    val topOffsetPx = with(density) { 3.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 17.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(trackColor),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = knobOffsetPx
                            translationY = topOffsetPx
                        }
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvFiltersBottomSheet(
    filterState: TvFilterState,
    allCount: Int,
    categoryCounts: List<Pair<String, Int>>,
    countryCounts: List<Pair<String, Int>>,
    resultCount: Int,
    onUpdate: (TvFilterState) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryExpanded by remember { mutableStateOf(false) }
    var countryExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tv_filters_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = onReset) {
                    Text(
                        text = stringResource(R.string.tv_filters_reset),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Category section moved cleanly inside Filters sheet (flat, no card wrapper)
                if (categoryCounts.isNotEmpty()) {
                    item(key = "category_header") {
                        AccordionHeader(
                            title = "Category",
                            value = filterState.selectedCategory,
                            expanded = categoryExpanded,
                            onClick = { categoryExpanded = !categoryExpanded },
                        )
                    }
                    item(key = "category_body") {
                        AnimatedVisibility(visible = categoryExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                FilterRadioRow(
                                    label = "All",
                                    count = allCount,
                                    selected = filterState.selectedCategory == "All",
                                    onClick = {
                                        onUpdate(filterState.copy(selectedCategory = "All"))
                                        categoryExpanded = false
                                    },
                                )
                                categoryCounts.forEach { (cat, count) ->
                                    FilterRadioRow(
                                        label = cat,
                                        count = count,
                                        selected = filterState.selectedCategory.equals(cat, true),
                                        onClick = {
                                            onUpdate(filterState.copy(selectedCategory = cat))
                                            categoryExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Country accordion strictly populated from actual loaded channels
                if (countryCounts.isNotEmpty()) {
                    item(key = "country_header") {
                        AccordionHeader(
                            title = "Country",
                            value = filterState.selectedCountry,
                            expanded = countryExpanded,
                            onClick = { countryExpanded = !countryExpanded },
                        )
                    }
                    item(key = "country_body") {
                        AnimatedVisibility(visible = countryExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                FilterRadioRow(
                                    label = "All countries",
                                    count = countryCounts.sumOf { it.second },
                                    selected = filterState.selectedCountry == "All",
                                    onClick = {
                                        onUpdate(filterState.copy(selectedCountry = "All"))
                                        countryExpanded = false
                                    },
                                )
                                countryCounts.forEach { (country, count) ->
                                    FilterRadioRow(
                                        label = country,
                                        count = count,
                                        selected = filterState.selectedCountry.equals(country, true),
                                        onClick = {
                                            onUpdate(filterState.copy(selectedCountry = country))
                                            countryExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Sort by accordion
                item(key = "sort_header") {
                    AccordionHeader(
                        title = "Sort by",
                        value = filterState.sortOrder.label,
                        expanded = sortExpanded,
                        onClick = { sortExpanded = !sortExpanded },
                    )
                }
                item(key = "sort_body") {
                    AnimatedVisibility(visible = sortExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TvSortOrder.entries.forEach { order ->
                                FilterRadioRow(
                                    label = order.label,
                                    count = null,
                                    selected = filterState.sortOrder == order,
                                    onClick = {
                                        onUpdate(filterState.copy(sortOrder = order))
                                        sortExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                item(key = "toggle_fav") {
                    TvSwitchRow(
                        title = "Favorites only",
                        subtitle = "Show only starred channels",
                        checked = filterState.favoritesOnly,
                        onCheckedChange = { onUpdate(filterState.copy(favoritesOnly = it)) },
                        testTag = "tv_filter_favorites_only",
                    )
                }
                item(key = "toggle_hd") {
                    TvSwitchRow(
                        title = "HD only",
                        subtitle = "Hide standard-definition feeds",
                        checked = filterState.hdOnly,
                        onCheckedChange = { onUpdate(filterState.copy(hdOnly = it)) },
                        testTag = "tv_filter_hd_only",
                    )
                }
                item(key = "toggle_multi") {
                    TvSwitchRow(
                        title = "Backup links only",
                        subtitle = "Channels with multiple streams",
                        checked = filterState.multiStreamOnly,
                        onCheckedChange = { onUpdate(filterState.copy(multiStreamOnly = it)) },
                        testTag = "tv_filter_multi_only",
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("tv_filters_apply_button"),
            ) {
                Text(
                    text = "Show $resultCount channels",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AccordionHeader(
    title: String,
    value: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}

@Composable
private fun FilterRadioRow(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
            if (count != null) {
                Text(
                    text = "($count)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
