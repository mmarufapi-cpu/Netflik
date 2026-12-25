package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.example.R
import com.example.data.HomeFeedData
import com.example.data.HomeTab
import com.example.data.HomeTabFeedData
import com.example.data.MediaItem
import com.example.data.WatchHistoryEntry
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.HomeSkeletonView
import com.example.ui.components.MediaSectionRow
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.NetflikCornerBadge
import com.example.ui.components.NetflikImagePlaceholder
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.TokenMissingState
import com.example.ui.components.netflikInteractiveFocus
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.scrollRevealItem
import com.example.ui.components.shimmerEffect
import com.example.ui.theme.LocalIsLowEndDevice
import com.example.ui.theme.LocalIsTelevisionDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object MissingToken : HomeUiState
    data class Error(val message: String) : HomeUiState
    data class Success(val feed: HomeFeedData) : HomeUiState
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    watchHistory: List<WatchHistoryEntry>,
    activeTab: HomeTab,
    tabFeed: HomeTabFeedData?,
    isLoadingTab: Boolean,
    tabError: String?,
    isRefreshing: Boolean,
    onSelectTab: (HomeTab) -> Unit,
    onRefresh: () -> Unit,
    onRetryTab: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem, Int, Int) -> Unit,
    onSearchTap: () -> Unit,
    onViewMore: (String, List<MediaItem>) -> Unit = { _, _ -> },
    onOpenTvMode: () -> Unit = {},
    discoverItems: List<MediaItem> = emptyList(),
    isLoadingMore: Boolean = false,
    hasMorePages: Boolean = true,
    onLoadMore: () -> Unit = {},
    onOpenTokenDialog: () -> Unit,
    onSaveToken: (String) -> Unit,
    isSavingToken: Boolean = false,
    tokenError: String? = null,
    showWideTopBar: Boolean = false,
    overlayTopBarHeight: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = uiState,
        contentKey = { it::class },
        transitionSpec = {
            fadeIn(tween(300, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(200, easing = FastOutSlowInEasing))
        },
        label = "home_ui_state_transition",
        modifier = modifier.fillMaxSize(),
    ) { state ->
        when (state) {
            HomeUiState.Loading -> HomeSkeletonView(modifier = Modifier.fillMaxSize())
            HomeUiState.MissingToken -> TokenMissingState(
                onRetry = onRetry,
                onOpenTokenDialog = onOpenTokenDialog,
                onSaveToken = onSaveToken,
                isSaving = isSavingToken,
                tokenError = tokenError,
                modifier = Modifier.fillMaxSize(),
            )
            is HomeUiState.Error -> ErrorStateView(
                message = state.message,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            is HomeUiState.Success -> {
                val feed = state.feed
                val isLowEnd = LocalIsLowEndDevice.current
                val lifecycleOwner = LocalLifecycleOwner.current
                var isLifecycleResumed by remember {
                    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                }
                androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                    val obs = LifecycleEventObserver { _, event ->
                        isLifecycleResumed = when (event) {
                            Lifecycle.Event.ON_RESUME -> true
                            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                            else -> isLifecycleResumed
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(obs)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
                }

                val listState = rememberLazyListState()
                val isHeroOnScreen by remember {
                    derivedStateOf { listState.firstVisibleItemIndex == 0 }
                }
                val scope = rememberCoroutineScope()
                val density = LocalDensity.current

                val isTv = LocalIsTelevisionDevice.current
                val triggerPx = with(density) { 116.dp.toPx() }
                val restingPx = with(density) { 64.dp.toPx() }
                val maxPullPx = with(density) { 176.dp.toPx() }
                val pullOffset = remember { Animatable(0f) }

                // Smoothly hold indicator open while refreshing, then snap back with rubber-band spring
                LaunchedEffect(isRefreshing) {
                    if (isRefreshing) {
                        pullOffset.animateTo(
                            targetValue = restingPx,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                        )
                    } else if (pullOffset.value > 0f) {
                        pullOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 280f),
                        )
                    }
                }

                // Scroll list smoothly back to top when user switches between the 13 tabs
                LaunchedEffect(activeTab) {
                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                        listState.animateScrollToItem(0)
                    }
                }

                val rubberBandConnection = remember(isRefreshing, triggerPx, maxPullPx, isTv) {
                    object : NestedScrollConnection {
                        private fun isAtTop(): Boolean =
                            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0

                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (isTv) return Offset.Zero
                            // Collapse active rubber-band stretch before scrolling the list down
                            if (available.y < 0f && pullOffset.value > 0f && source == NestedScrollSource.UserInput) {
                                val consumed = available.y.coerceAtLeast(-pullOffset.value)
                                val next = (pullOffset.value + consumed).coerceAtLeast(0f)
                                scope.launch { pullOffset.snapTo(next) }
                                return Offset(0f, consumed)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource,
                        ): Offset {
                            if (!isTv && source == NestedScrollSource.UserInput && available.y > 0f && isAtTop() && !isRefreshing) {
                                val current = pullOffset.value
                                val resistance = (1f - (current / maxPullPx)).coerceIn(0.14f, 0.56f)
                                val next = (current + available.y * resistance).coerceIn(0f, maxPullPx)
                                scope.launch { pullOffset.snapTo(next) }
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            val current = pullOffset.value
                            if (current > 0f) {
                                if (current >= triggerPx && !isRefreshing) {
                                    onRefresh()
                                    pullOffset.animateTo(
                                        targetValue = restingPx,
                                        animationSpec = spring(
                                            dampingRatio = 0.65f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                } else if (!isRefreshing) {
                                    pullOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.56f,
                                            stiffness = 280f,
                                        ),
                                    )
                                }
                                return Velocity(0f, available.y)
                            }
                            return Velocity.Zero
                        }
                    }
                }

                // Strictly matching hero banners for the active tab (zero cross-genre leakage)
                val heroItems = remember(feed, activeTab, tabFeed) {
                    if (activeTab == HomeTab.ALL) {
                        val pool = buildList {
                            feed.featured?.let(::add)
                            val max = maxOf(feed.trendingMovies.size, feed.trendingTv.size)
                            for (i in 0 until max) {
                                feed.trendingMovies.getOrNull(i)?.let(::add)
                                feed.trendingTv.getOrNull(i)?.let(::add)
                            }
                        }
                        pool.distinctBy { it.uniqueKey }
                            .filter { !it.backdropPath.isNullOrBlank() || !it.posterPath.isNullOrBlank() }
                            .ifEmpty { pool.distinctBy { it.uniqueKey } }
                            .take(6)
                    } else {
                        tabFeed?.heroItems?.ifEmpty {
                            tabFeed.sections.flatMap { it.items }
                                .distinctBy { it.uniqueKey }
                                .filter { !it.backdropPath.isNullOrBlank() || !it.posterPath.isNullOrBlank() }
                                .take(6)
                        }.orEmpty()
                    }
                }

                val filteredHistory = remember(watchHistory, activeTab) {
                    when (activeTab) {
                        HomeTab.ALL -> watchHistory
                        HomeTab.MOVIE -> watchHistory.filter { it.item.isMovie }
                        HomeTab.TV_SHOW -> watchHistory.filter { !it.item.isMovie }
                        else -> watchHistory.filter { activeTab.matchesStrict(it.item) }
                    }
                }

                val heroFilterKey = remember(activeTab, heroItems) {
                    val firstKey = heroItems.firstOrNull()?.uniqueKey.orEmpty()
                    "${activeTab.name}_${firstKey}_${heroItems.size}"
                }

                LaunchedEffect(listState, activeTab, hasMorePages, isLoadingMore) {
                    snapshotFlow {
                        val info = listState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= (info.totalItemsCount - 5).coerceAtLeast(1) && info.totalItemsCount > 1
                    }.collect { nearEnd ->
                        if (nearEnd && hasMorePages && !isLoadingMore) {
                            onLoadMore()
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .nestedScroll(rubberBandConnection),
                ) {
                    // Give the hero generous cinematic vertical presence without cropping the bottom artwork
                    val isPortraitHero = maxWidth < 600.dp && maxHeight >= maxWidth * 1.15f
                    val discoverCols = when {
                        maxWidth >= 1080.dp -> 6
                        maxWidth >= 820.dp -> 5
                        maxWidth >= 560.dp -> 4
                        else -> 3
                    }
                    val discoverRows = remember(discoverItems, discoverCols) {
                        discoverItems.chunked(discoverCols)
                    }
                    val heroHeight = remember(maxWidth, maxHeight, isPortraitHero) {
                        if (isPortraitHero) {
                            val byHeight = maxHeight * 0.70f
                            val byWidth = maxWidth * 1.50f
                            minOf(byHeight, byWidth).coerceIn(480.dp, 680.dp)
                        } else {
                            (maxHeight * 0.72f).coerceIn(240.dp, 540.dp)
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = pullOffset.value * 0.78f
                            },
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        item(key = "hero") {
                            NetflikHeroSection(
                                items = heroItems,
                                filterKey = heroFilterKey,
                                activeTab = activeTab,
                                isLoadingHero = activeTab != HomeTab.ALL && isLoadingTab && heroItems.isEmpty(),
                                heroHeight = heroHeight,
                                isPortraitHero = isPortraitHero,
                                onTabSelected = onSelectTab,
                                onWatchClick = { item -> onQuickPlay(item, 1, 1) },
                                onDetailsClick = onItemClick,
                                onSearchTap = onSearchTap,
                                onOpenTvMode = onOpenTvMode,
                                onOpenTokenDialog = onOpenTokenDialog,
                                autoRotateEnabled = isLifecycleResumed && isHeroOnScreen,
                                showWideTopBar = showWideTopBar,
                                overlayTopBarHeight = overlayTopBarHeight,
                            )
                        }

                        // Continue Watching filtered strictly to match active tab & sized cleanly per screen width
                        if (filteredHistory.isNotEmpty()) {
                            item(key = "continue_watching_${activeTab.name}") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.section_recently_watched),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 18.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val sidePad = 18.dp
                                        val gap = 10.dp
                                        val visibleCards = if (maxWidth >= 700.dp) 3 else 2
                                        val cwWidth = if (filteredHistory.size == 1) {
                                            minOf(maxWidth - sidePad * 2, 260.dp)
                                        } else {
                                            ((maxWidth - sidePad * 2 - gap * (visibleCards - 1)) / visibleCards)
                                                .coerceAtLeast(148.dp)
                                        }
                                        val cwState = rememberLazyListState()
                                        val cwFling = rememberSnapFlingBehavior(lazyListState = cwState)
                                        LazyRow(
                                            state = cwState,
                                            flingBehavior = cwFling,
                                            contentPadding = PaddingValues(horizontal = sidePad),
                                            horizontalArrangement = Arrangement.spacedBy(gap),
                                            modifier = Modifier.focusGroup(),
                                        ) {
                                            itemsIndexed(
                                                items = filteredHistory,
                                                key = { _, it -> "hist_${it.item.uniqueKey}" },
                                                contentType = { _, _ -> "continue_watching_card" },
                                            ) { idx, entry ->
                                                Box(
                                                    modifier = Modifier.onPreviewKeyEvent { event ->
                                                        if (event.type == KeyEventType.KeyDown) {
                                                            when {
                                                                event.key == Key.DirectionRight && idx == filteredHistory.lastIndex -> true
                                                                event.key == Key.DirectionLeft && idx == 0 -> true
                                                                else -> false
                                                            }
                                                        } else {
                                                            false
                                                        }
                                                    },
                                                ) {
                                                    ContinueWatchingCard(
                                                        entry = entry,
                                                        cardWidth = cwWidth,
                                                        onPlayClick = {
                                                            onQuickPlay(entry.item, entry.season, entry.episode)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (activeTab == HomeTab.ALL) {
                            if (feed.recommended.isNotEmpty()) {
                                item(key = "recommendation_row", contentType = "media_section_row") {
                                    val title = stringResource(R.string.section_recommendation)
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "recommendation_row",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.recommended,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.recommended) },
                                        )
                                    }
                                }
                            }

                            if (feed.topRated.isNotEmpty()) {
                                item(key = "top_rated", contentType = "media_section_row") {
                                    val title = stringResource(R.string.section_top_rated)
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "top_rated",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.topRated,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.topRated) },
                                        )
                                    }
                                }
                            }

                            if (feed.trendingMovies.isNotEmpty()) {
                                item(key = "trending_movies", contentType = "media_section_row") {
                                    val title = stringResource(R.string.section_trending_movies)
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "trending_movies",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.trendingMovies,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.trendingMovies) },
                                        )
                                    }
                                }
                            }

                            if (feed.trendingTv.isNotEmpty()) {
                                item(key = "trending_tv", contentType = "media_section_row") {
                                    val title = stringResource(R.string.section_trending_tv)
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "trending_tv",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.trendingTv,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.trendingTv) },
                                        )
                                    }
                                }
                            }

                            if (feed.kidsItems.isNotEmpty()) {
                                item(key = "kids_row", contentType = "media_section_row") {
                                    val title = "Kids & Family"
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "kids_row",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.kidsItems,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.kidsItems) },
                                        )
                                    }
                                }
                            }

                            if (feed.nowPlayingMovies.isNotEmpty()) {
                                item(key = "now_playing_movies", contentType = "media_section_row") {
                                    val title = "Now Playing in Theaters"
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "now_playing_movies",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.nowPlayingMovies,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.nowPlayingMovies) },
                                        )
                                    }
                                }
                            }

                            if (feed.popularMovies.isNotEmpty()) {
                                item(key = "popular_movies", contentType = "media_section_row") {
                                    val title = "Popular Movies"
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "popular_movies",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.popularMovies,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.popularMovies) },
                                        )
                                    }
                                }
                            }

                            if (feed.airingTodayTv.isNotEmpty()) {
                                item(key = "airing_today_tv", contentType = "media_section_row") {
                                    val title = "Airing Today"
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "airing_today_tv",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.airingTodayTv,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.airingTodayTv) },
                                        )
                                    }
                                }
                            }

                            if (feed.popularTv.isNotEmpty()) {
                                item(key = "popular_tv", contentType = "media_section_row") {
                                    val title = "Popular TV Shows"
                                    Box(
                                        modifier = Modifier.scrollRevealItem(
                                            listState = listState,
                                            itemKey = "popular_tv",
                                            enabled = !isLowEnd,
                                        ),
                                    ) {
                                        MediaSectionRow(
                                            title = title,
                                            items = feed.popularTv,
                                            onItemClick = onItemClick,
                                            onViewMore = { onViewMore(title, feed.popularTv) },
                                        )
                                    }
                                }
                            }
                        } else if (isLoadingTab && tabFeed == null) {
                            items(3, key = { "tab_skeleton_$it" }) {
                                TabSectionShimmerRow()
                            }
                        } else if (!tabError.isNullOrBlank() && tabFeed == null) {
                            item(key = "tab_error") {
                                TabErrorCard(
                                    message = tabError,
                                    onRetry = onRetryTab,
                                )
                            }
                        } else if (tabFeed != null && tabFeed.sections.isNotEmpty()) {
                            items(
                                items = tabFeed.sections,
                                key = { section -> "sec_${section.key}" },
                                contentType = { "media_section_row" },
                            ) { section ->
                                val secKey = "sec_${section.key}"
                                Box(
                                    modifier = Modifier.scrollRevealItem(
                                        listState = listState,
                                        itemKey = secKey,
                                        enabled = !isLowEnd,
                                    ),
                                ) {
                                    MediaSectionRow(
                                        title = section.title,
                                        items = section.items,
                                        onItemClick = onItemClick,
                                        onViewMore = { onViewMore(section.title, section.items) },
                                        showTypeBadge = section.showTypeBadge,
                                    )
                                }
                            }
                        } else {
                            item(key = "tab_empty") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_tab_empty, activeTab.label),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                    Surface(
                                        onClick = onRetryTab,
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.action_retry),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Infinite scroll 3-column explore grid for deep browsing on every category/tab
                        if (discoverItems.isNotEmpty()) {
                            item(key = "explore_header_${activeTab.name}") {
                                val headerTitle = if (activeTab == HomeTab.ALL) {
                                    stringResource(R.string.home_more_to_explore)
                                } else {
                                    stringResource(R.string.home_more_category, activeTab.label)
                                }
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                            items(
                                items = discoverRows,
                                key = { row -> "exp_${activeTab.name}_${row.first().uniqueKey}" },
                                contentType = { "explore_poster_row" },
                            ) { rowItems ->
                                val rowKey = "exp_${activeTab.name}_${rowItems.first().uniqueKey}"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                        .focusGroup()
                                        .scrollRevealItem(
                                            listState = listState,
                                            itemKey = rowKey,
                                            enabled = !isLowEnd,
                                            topFadeHeightFraction = 0.14f,
                                            bottomRevealFraction = 0.18f,
                                            maxShiftPx = 22f,
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowItems.forEachIndexed { idx, item ->
                                        ExplorePosterCell(
                                            item = item,
                                            onClick = { onItemClick(item) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .onPreviewKeyEvent { event ->
                                                    if (event.type == KeyEventType.KeyDown) {
                                                        when {
                                                            event.key == Key.DirectionRight && idx == rowItems.lastIndex -> true
                                                            event.key == Key.DirectionLeft && idx == 0 -> true
                                                            else -> false
                                                        }
                                                    } else {
                                                        false
                                                    }
                                                },
                                        )
                                    }
                                    repeat(discoverCols - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (isLoadingMore) {
                            item(key = "home_loading_more") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.4.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.home_loading_more),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Clean, native Material 3 circular pull-to-refresh disc (no cluttered text pill)
                    val indicatorProgress = (pullOffset.value / triggerPx).coerceIn(0f, 1.25f)
                    if (!isTv && (pullOffset.value > 4f || isRefreshing)) {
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
        }
    }
}

@Composable
private fun TabSectionShimmerRow() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .width(170.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .shimmerEffect(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val visibleCols = when {
                maxWidth >= 840.dp -> 6
                maxWidth >= 600.dp -> 4
                else -> 3
            }
            val sidePad = 18.dp
            val gap = 10.dp
            val cardWidth = ((maxWidth - sidePad * 2 - gap * (visibleCols - 1)) / visibleCols)
                .coerceAtLeast(88.dp)
            LazyRow(
                contentPadding = PaddingValues(horizontal = sidePad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                userScrollEnabled = false,
            ) {
                items(visibleCols) {
                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .shimmerEffect(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            )
            Surface(
                onClick = onRetry,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetflikHeroSection(
    items: List<MediaItem>,
    filterKey: String,
    activeTab: HomeTab,
    isLoadingHero: Boolean,
    heroHeight: Dp,
    isPortraitHero: Boolean,
    onTabSelected: (HomeTab) -> Unit,
    onWatchClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onSearchTap: () -> Unit,
    onOpenTvMode: () -> Unit,
    onOpenTokenDialog: () -> Unit,
    autoRotateEnabled: Boolean = true,
    showWideTopBar: Boolean = false,
    overlayTopBarHeight: Dp = 0.dp,
) {
    var showMoreDropdown by remember { mutableStateOf(false) }
    var activeHeroItem by remember(filterKey, items) { mutableStateOf(items.firstOrNull()) }
    var activeHeroIndex by remember(filterKey, items.size) { mutableIntStateOf(0) }
    var pendingDotJump by remember(filterKey, items.size) { mutableStateOf<Pair<Int, Int>?>(null) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .background(Color(0xFF1A1A1A))
            .clickable(enabled = activeHeroItem != null) { activeHeroItem?.let(onDetailsClick) },
    ) {
        // Crossfade between strictly filtered banner carousels per tab
        AnimatedContent(
            targetState = Triple(filterKey, items, isLoadingHero),
            contentKey = { (key, list, loading) -> "${key}_${loading}_${list.firstOrNull()?.uniqueKey.orEmpty()}_${list.size}" },
            transitionSpec = {
                fadeIn(tween(360, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(240, easing = FastOutSlowInEasing))
            },
            label = "hero_filter_transition",
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) { (key, slideItems, loading) ->
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .shimmerEffect(),
                )
            } else {
                val realCount = slideItems.size
                val isInfinite = realCount > 1
                val startPage = remember(key, realCount) {
                    if (isInfinite) {
                        val mid = Int.MAX_VALUE / 2
                        mid - (mid % realCount)
                    } else {
                        0
                    }
                }
                val pagerState = rememberPagerState(
                    initialPage = startPage,
                    pageCount = { if (isInfinite) Int.MAX_VALUE else 1 },
                )
                val realCurrentIndex = if (realCount > 0) {
                    ((pagerState.currentPage % realCount) + realCount) % realCount
                } else {
                    0
                }

                LaunchedEffect(key, slideItems, realCurrentIndex) {
                    activeHeroIndex = realCurrentIndex
                    activeHeroItem = slideItems.getOrNull(realCurrentIndex)
                }

                LaunchedEffect(pendingDotJump) {
                    val target = pendingDotJump?.second ?: return@LaunchedEffect
                    if (realCount > 1) {
                        var delta = target - realCurrentIndex
                        if (delta > realCount / 2) delta -= realCount
                        if (delta < -realCount / 2) delta += realCount
                        if (delta != 0) {
                            runCatching {
                                pagerState.animateScrollToPage(
                                    page = pagerState.currentPage + delta,
                                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                                )
                            }
                        }
                    }
                }

                // Automatic rotation pauses when disabled, scrolled offscreen, or app is backgrounded
                LaunchedEffect(key, realCount, autoRotateEnabled) {
                    if (realCount > 1 && autoRotateEnabled) {
                        while (true) {
                            delay(4200L)
                            if (!pagerState.isScrollInProgress) {
                                try {
                                    pagerState.animateScrollToPage(
                                        page = pagerState.currentPage + 1,
                                        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                                    )
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    // Ignore transient layout interruption and continue looping
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                ) {
                    if (slideItems.isNotEmpty()) {
                        HorizontalPager(
                            state = pagerState,
                            pageSpacing = 0.dp,
                            beyondViewportPageCount = 1,
                            key = { virtualPage -> "${key}_$virtualPage" },
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds(),
                        ) { virtualPage ->
                            val realIndex = ((virtualPage % realCount) + realCount) % realCount
                            val pageItem = slideItems[realIndex]
                            val offset = ((pagerState.currentPage - virtualPage) + pagerState.currentPageOffsetFraction)
                                .let(::abs)
                                .coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        clip = true
                                        alpha = 1f - (offset * 0.22f)
                                    },
                            ) {
                                HeroBannerImage(
                                    item = pageItem,
                                    isPortraitHero = isPortraitHero,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF141418)),
                        )
                    }
                }
            }
        }

        // Top dark scrim keeps wordmark, switch & tab bar legible on all artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((heroHeight * 0.30f).coerceIn(112.dp, 156.dp) + overlayTopBarHeight)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.84f), Color.Black.copy(alpha = 0.32f), Color.Transparent)
                    )
                )
        )

        // Bottom dark scrim blends smoothly into page background without swallowing the lower artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((heroHeight * 0.44f).coerceIn(190.dp, 280.dp))
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.42f),
                            Color.Black.copy(alpha = 0.86f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (overlayTopBarHeight > 0.dp) {
                        Modifier.statusBarsPadding().padding(top = overlayTopBarHeight)
                    } else if (showWideTopBar) {
                        Modifier
                    } else {
                        Modifier.statusBarsPadding()
                    },
                ),
        ) {
            if (!showWideTopBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NetflikWordmark(heightDp = 28, onDarkSurface = true)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        IconButton(
                            onClick = onOpenTvMode,
                            modifier = Modifier.testTag("home_top_tv_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LiveTv,
                                contentDescription = stringResource(R.string.nav_tv_mode),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = onSearchTap,
                            modifier = Modifier.testTag("home_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.nav_search),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = onOpenTokenDialog,
                            modifier = Modifier.testTag("home_token_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = stringResource(R.string.token_manage_cd),
                                tint = Color.White,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Original top tab bar: All | TV Show | Movies | Kids | More ⌄ (all perfectly aligned on one baseline)
            val primaryTabs = remember {
                listOf(
                    HomeTab.ALL to "All",
                    HomeTab.TV_SHOW to "TV Show",
                    HomeTab.MOVIE to "Movies",
                    HomeTab.KIDS to "Kids",
                )
            }
            val isSubCategoryActive = remember(activeTab) {
                activeTab != HomeTab.ALL &&
                    activeTab != HomeTab.TV_SHOW &&
                    activeTab != HomeTab.MOVIE &&
                    activeTab != HomeTab.KIDS
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                primaryTabs.forEach { (tab, label) ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onTabSelected(tab) }
                            .padding(horizontal = 4.dp)
                            .testTag("home_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 7.dp)
                                    .width(26.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }

                // "More ⌄" dropdown aligned on the exact same 44.dp row & vertical centerline
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showMoreDropdown = true }
                        .padding(horizontal = 4.dp)
                        .testTag("home_more_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_more_button),
                            color = if (isSubCategoryActive) MaterialTheme.colorScheme.primary else Color.White,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = if (isSubCategoryActive) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Open categories and TV Mode",
                            tint = if (isSubCategoryActive) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (isSubCategoryActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 7.dp)
                                .width(26.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }

        if (showMoreDropdown) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showMoreDropdown = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 18.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_more_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Clean, minimal TV Mode switch row matching the rest of the sheet
                        item(key = "dropdown_tv_mode") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showMoreDropdown = false
                                        onOpenTvMode()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                                    .testTag("home_tv_mode_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LiveTv,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.tv_mode_label),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = stringResource(R.string.home_tv_mode_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }

                        items(HomeTab.entries, key = { "drop_${it.name}" }) { tab ->
                            val selected = activeTab == tab
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        showMoreDropdown = false
                                        onTabSelected(tab)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 13.dp)
                                    .testTag("home_tab_${tab.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Centered animated Hero title, meta label, and Watch Now pill
        val currentItem = activeHeroItem
        val heroLabel = remember(currentItem, activeTab) {
            if (currentItem == null) "" else {
                val rating = currentItem.formattedRating.takeIf { currentItem.voteAverage > 0.0 }?.let { "★ $it" }
                val year = currentItem.year.takeIf { it.isNotBlank() }
                val parts = buildList {
                    if (activeTab != HomeTab.ALL && activeTab != HomeTab.MOVIE && activeTab != HomeTab.TV_SHOW) {
                        add(activeTab.label.uppercase())
                    }
                    rating?.let(::add)
                    year?.let(::add)
                }
                parts.joinToString(" • ")
            }
        }

        if (currentItem != null) {
            val isCompactHero = heroHeight < 430.dp
            val titleShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    offset = Offset(0f, 3f),
                    blurRadius = 10f,
                )
            }
            AnimatedContent(
                targetState = currentItem to heroLabel,
                transitionSpec = {
                    (fadeIn(tween(340, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 6 })
                },
                label = "hero_caption_anim",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .padding(start = 24.dp, end = 24.dp, bottom = if (isCompactHero) 36.dp else 46.dp),
            ) { (displayItem, displayLabel) ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHero) 6.dp else 10.dp),
                ) {
                    val baseTitleStyle = if (isCompactHero) {
                        MaterialTheme.typography.headlineLarge
                    } else {
                        MaterialTheme.typography.displayLarge
                    }
                    Text(
                        text = displayItem.title.uppercase(),
                        style = baseTitleStyle.copy(shadow = titleShadow),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.86f),
                        letterSpacing = 1.0.sp,
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                            .clickable { onWatchClick(displayItem) }
                            .testTag("hero_watch_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 6.dp, end = 22.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.padding(7.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.action_watch_now),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.width(164.dp),
                            thickness = 1.dp,
                            color = Color.White.copy(alpha = 0.25f),
                        )
                    }
                }
            }
        }

        // Crisp clickable pagination dots rendered ABOVE the bottom scrim & strictly inside clipped hero bounds
        if (items.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
            ) {
                repeat(items.size) { idx ->
                    val isActive = activeHeroIndex == idx
                    val dotWidth by animateDpAsState(
                        targetValue = if (isActive) 22.dp else 6.dp,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "hero_dot_width",
                    )
                    Box(
                        modifier = Modifier
                            .clickable {
                                val nextTick = (pendingDotJump?.first ?: 0) + 1
                                pendingDotJump = nextTick to idx
                            }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(dotWidth)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.50f)
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBannerImage(
    item: MediaItem,
    isPortraitHero: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Portrait phones look dramatically cleaner with w780 2:3 posters; wide/tablet screens use w1280 16:9 backdrops
    val primaryUrl = if (isPortraitHero) {
        item.heroPosterUrl ?: item.backdropUrl ?: item.posterUrl
    } else {
        item.backdropUrl ?: item.heroPosterUrl ?: item.posterUrl
    }
    val secondaryUrl = if (isPortraitHero) {
        item.backdropUrl?.takeIf { it != primaryUrl } ?: item.posterUrl?.takeIf { it != primaryUrl }
    } else {
        item.heroPosterUrl?.takeIf { it != primaryUrl } ?: item.posterUrl?.takeIf { it != primaryUrl }
    }
    var useFallback by remember(item.uniqueKey, primaryUrl) { mutableStateOf(false) }
    var isLoading by remember(item.uniqueKey, primaryUrl) { mutableStateOf(true) }
    var allFailed by remember(item.uniqueKey, primaryUrl) { mutableStateOf(false) }
    val activeUrl = if (useFallback) secondaryUrl else (primaryUrl ?: secondaryUrl)
    // Keep poster art nicely centered so neither top nor bottom feels clipped
    val heroAlignment = remember(isPortraitHero) {
        if (isPortraitHero) BiasAlignment(0f, -0.10f) else BiasAlignment(0f, -0.12f)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (isLoading && !activeUrl.isNullOrBlank()) {
            DelayedNetflikPlaceholder(
                modifier = Modifier.fillMaxSize(),
                logoFraction = 0.16f,
            )
        }

        if (!activeUrl.isNullOrBlank() && !allFailed) {
            val isLowEnd = LocalIsLowEndDevice.current
            AsyncImage(
                model = remember(context, activeUrl, isLowEnd) {
                    ImageRequest.Builder(context)
                        .data(activeUrl)
                        .precision(Precision.INEXACT)
                        .crossfade(if (isLowEnd) 0 else 140)
                        .build()
                },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alignment = heroAlignment,
                onLoading = { isLoading = true },
                onSuccess = {
                    isLoading = false
                    allFailed = false
                },
                onError = {
                    if (!useFallback && secondaryUrl != null) {
                        useFallback = true
                        isLoading = true
                    } else {
                        isLoading = false
                        allFailed = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            NetflikImagePlaceholder(
                modifier = Modifier.fillMaxSize(),
                animated = false,
                logoFraction = 0.18f,
            )
        }
    }
}

@Composable
private fun ExplorePosterCell(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(10.dp),
                scaleOnFocus = 1.035f,
                scaleOnHover = 1.015f,
            )
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            val context = LocalContext.current
            val primaryUrl = item.posterUrl ?: item.backdropUrl
            val fallbackUrl = item.backdropUrl?.takeIf { it != primaryUrl }
            var activeUrl by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl) }
            var loadFailed by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl.isNullOrBlank()) }
            var isLoading by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(!primaryUrl.isNullOrBlank()) }
            if (!activeUrl.isNullOrBlank() && !loadFailed) {
                if (isLoading) {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoFraction = 0.30f,
                    )
                }
                val isLowEnd = LocalIsLowEndDevice.current
                AsyncImage(
                    model = remember(context, activeUrl, isLowEnd) {
                        ImageRequest.Builder(context)
                            .data(activeUrl)
                            .precision(Precision.INEXACT)
                            .crossfade(if (isLowEnd) 0 else 140)
                            .build()
                    },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoading = true },
                    onSuccess = { isLoading = false },
                    onError = {
                        if (activeUrl != fallbackUrl && !fallbackUrl.isNullOrBlank()) {
                            activeUrl = fallbackUrl
                            isLoading = true
                        } else {
                            isLoading = false
                            loadFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                NetflikImagePlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    animated = false,
                    logoFraction = 0.32f,
                )
            }
            NetflikCornerBadge(
                heightDp = 13,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            )
            val badgeLabel = when {
                item.voteAverage > 0.0 -> "★ ${item.formattedRating}"
                item.year.isNotEmpty() -> item.year
                else -> null
            }
            if (badgeLabel != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
