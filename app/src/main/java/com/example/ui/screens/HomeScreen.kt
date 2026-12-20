package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.HomeFeedData
import com.example.data.MediaItem
import com.example.data.WatchHistoryEntry
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.ErrorStateView
import com.example.ui.components.HomeSkeletonView
import com.example.ui.components.MediaSectionRow
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.TokenMissingState
import com.example.ui.components.shimmerEffect

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object MissingToken : HomeUiState
    data class Error(val message: String) : HomeUiState
    data class Success(val feed: HomeFeedData) : HomeUiState
}

data class HomeCategoryOption(
    val name: String,
    val movieGenreId: Int,
    val tvGenreId: Int,
)

private val homeFilters = listOf("TV Show", "Movies", "Kids")

private val homeCategories = listOf(
    HomeCategoryOption("Action", movieGenreId = 28, tvGenreId = 10759),
    HomeCategoryOption("Comedy", movieGenreId = 35, tvGenreId = 35),
    HomeCategoryOption("Drama", movieGenreId = 18, tvGenreId = 18),
    HomeCategoryOption("Thriller", movieGenreId = 53, tvGenreId = 9648),
    HomeCategoryOption("Sci-Fi", movieGenreId = 878, tvGenreId = 10765),
    HomeCategoryOption("Horror", movieGenreId = 27, tvGenreId = 9648),
    HomeCategoryOption("Romance", movieGenreId = 10749, tvGenreId = 10749),
    HomeCategoryOption("Animation", movieGenreId = 16, tvGenreId = 16),
    HomeCategoryOption("Documentary", movieGenreId = 99, tvGenreId = 99),
)

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    watchHistory: List<WatchHistoryEntry>,
    selectedCategory: String?,
    categoryItems: List<MediaItem>,
    isLoadingCategory: Boolean,
    onSelectCategory: (HomeCategoryOption) -> Unit,
    onClearCategory: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem, Int, Int) -> Unit,
    onSearchTap: () -> Unit,
    onViewMore: (String, List<MediaItem>) -> Unit = { _, _ -> },
    onOpenTokenDialog: () -> Unit,
    onSaveToken: (String) -> Unit,
    isSavingToken: Boolean = false,
    tokenError: String? = null,
    modifier: Modifier = Modifier,
) {
    // -1 = All (shows every core row), 0 = TV Show, 1 = Movies, 2 = Kids
    var activeFilter by remember { mutableIntStateOf(-1) }

    when (uiState) {
        HomeUiState.Loading -> HomeSkeletonView(modifier = modifier)
        HomeUiState.MissingToken -> TokenMissingState(
            onRetry = onRetry,
            onOpenTokenDialog = onOpenTokenDialog,
            onSaveToken = onSaveToken,
            isSaving = isSavingToken,
            tokenError = tokenError,
            modifier = modifier,
        )
        is HomeUiState.Error -> ErrorStateView(
            message = uiState.message,
            onRetry = onRetry,
            modifier = modifier,
        )
        is HomeUiState.Success -> {
            val feed = uiState.feed

            val heroItems = remember(feed, activeFilter, selectedCategory, categoryItems) {
                val pool = if (selectedCategory != null && categoryItems.isNotEmpty()) {
                    categoryItems
                } else when (activeFilter) {
                    0 -> feed.trendingTv
                    1 -> feed.trendingMovies
                    2 -> feed.kidsItems
                    else -> buildList {
                        feed.featured?.let(::add)
                        addAll(feed.trendingMovies)
                        addAll(feed.trendingTv)
                    }
                }
                pool.distinctBy { it.uniqueKey }
                    .filter { !it.backdropPath.isNullOrBlank() || !it.posterPath.isNullOrBlank() }
                    .ifEmpty { pool.distinctBy { it.uniqueKey } }
                    .take(6)
            }

            val topRatedTv = remember(feed.topRated) { feed.topRated.filter { !it.isMovie } }
            val topRatedMovies = remember(feed.topRated) { feed.topRated.filter { it.isMovie } }
            val kidsMovies = remember(feed.kidsItems) { feed.kidsItems.filter { it.isMovie } }
            val kidsTv = remember(feed.kidsItems) { feed.kidsItems.filter { !it.isMovie } }

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                item(key = "hero") {
                    NetflikHeroSection(
                        items = heroItems,
                        activeFilter = activeFilter,
                        selectedCategory = selectedCategory,
                        onFilterSelected = { clicked ->
                            if (selectedCategory != null) onClearCategory()
                            activeFilter = if (activeFilter == clicked) -1 else clicked
                        },
                        onSelectCategory = { option ->
                            activeFilter = -1
                            onSelectCategory(option)
                        },
                        onClearCategory = onClearCategory,
                        onWatchClick = { item -> onQuickPlay(item, 1, 1) },
                        onDetailsClick = onItemClick,
                        onSearchTap = onSearchTap,
                        onOpenTokenDialog = onOpenTokenDialog,
                    )
                }

                // Active Category results displayed directly under Hero
                if (selectedCategory != null) {
                    item(key = "active_category_section") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "$selectedCategory Picks",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Surface(
                                    onClick = onClearCategory,
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear category",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Clear",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            if (isLoadingCategory) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    userScrollEnabled = false,
                                ) {
                                    items(4) {
                                        Box(
                                            modifier = Modifier
                                                .width(108.dp)
                                                .height(162.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .shimmerEffect(),
                                        )
                                    }
                                }
                            } else if (categoryItems.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(categoryItems, key = { "cat_${it.uniqueKey}" }) { catItem ->
                                        com.example.ui.components.MediaPosterCard(
                                            item = catItem,
                                            onClick = { onItemClick(catItem) },
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "No titles found for $selectedCategory.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    }
                }

                // 1. Continue Watching (always included when history exists)
                val filteredHistory = when (activeFilter) {
                    0 -> watchHistory.filter { !it.item.isMovie }
                    1 -> watchHistory.filter { it.item.isMovie }
                    else -> watchHistory
                }
                if (filteredHistory.isNotEmpty()) {
                    item(key = "continue_watching") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.section_recently_watched),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(filteredHistory, key = { "hist_${it.item.uniqueKey}" }) { entry ->
                                    ContinueWatchingCard(
                                        entry = entry,
                                        onPlayClick = {
                                            onQuickPlay(entry.item, entry.season, entry.episode)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Filtered views for TV Show / Movies / Kids, and full all-sections default view
                when (activeFilter) {
                    0 -> {
                        if (feed.trendingTv.isNotEmpty()) {
                            item(key = "f_trending_tv") {
                                val title = stringResource(R.string.section_trending_tv)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.trendingTv,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.trendingTv) },
                                )
                            }
                        }
                        if (topRatedTv.isNotEmpty()) {
                            item(key = "f_top_tv") {
                                val title = "Top Rated TV Shows"
                                MediaSectionRow(
                                    title = title,
                                    items = topRatedTv,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, topRatedTv) },
                                )
                            }
                        }
                        if (kidsTv.isNotEmpty()) {
                            item(key = "f_kids_tv") {
                                val title = "Kids & Animated TV"
                                MediaSectionRow(
                                    title = title,
                                    items = kidsTv,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, kidsTv) },
                                )
                            }
                        }
                        val tvRecs = feed.recommended.filter { !it.isMovie }.ifEmpty { feed.recommended }
                        if (tvRecs.isNotEmpty()) {
                            item(key = "f_rec_tv") {
                                val title = stringResource(R.string.section_recommendation)
                                MediaSectionRow(
                                    title = title,
                                    items = tvRecs,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, tvRecs) },
                                )
                            }
                        }
                    }
                    1 -> {
                        if (feed.trendingMovies.isNotEmpty()) {
                            item(key = "f_trending_movies") {
                                val title = stringResource(R.string.section_trending_movies)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.trendingMovies,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.trendingMovies) },
                                )
                            }
                        }
                        if (topRatedMovies.isNotEmpty()) {
                            item(key = "f_top_movies") {
                                val title = "Top Rated Movies"
                                MediaSectionRow(
                                    title = title,
                                    items = topRatedMovies,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, topRatedMovies) },
                                )
                            }
                        }
                        val movieRecs = feed.recommended.filter { it.isMovie }.ifEmpty { feed.recommended }
                        if (movieRecs.isNotEmpty()) {
                            item(key = "f_rec_movies") {
                                val title = stringResource(R.string.section_recommendation)
                                MediaSectionRow(
                                    title = title,
                                    items = movieRecs,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, movieRecs) },
                                )
                            }
                        }
                        if (kidsMovies.isNotEmpty()) {
                            item(key = "f_kids_movies") {
                                val title = "Family Films"
                                MediaSectionRow(
                                    title = title,
                                    items = kidsMovies,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, kidsMovies) },
                                )
                            }
                        }
                    }
                    2 -> {
                        if (feed.kidsItems.isNotEmpty()) {
                            item(key = "f_kids_all") {
                                val title = "Kids & Family"
                                MediaSectionRow(
                                    title = title,
                                    items = feed.kidsItems,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.kidsItems) },
                                )
                            }
                        }
                        if (kidsMovies.isNotEmpty()) {
                            item(key = "f_kids_films") {
                                val title = "Animated Movies"
                                MediaSectionRow(
                                    title = title,
                                    items = kidsMovies,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, kidsMovies) },
                                )
                            }
                        }
                        if (kidsTv.isNotEmpty()) {
                            item(key = "f_kids_shows") {
                                val title = "Kids TV Shows"
                                MediaSectionRow(
                                    title = title,
                                    items = kidsTv,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, kidsTv) },
                                )
                            }
                        }
                    }
                    else -> {
                        // Default Home: ALL requested sections always visible & clean
                        if (feed.recommended.isNotEmpty()) {
                            item(key = "recommendation_row") {
                                val title = stringResource(R.string.section_recommendation)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.recommended,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.recommended) },
                                )
                            }
                        }

                        if (feed.topRated.isNotEmpty()) {
                            item(key = "top_rated") {
                                val title = stringResource(R.string.section_top_rated)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.topRated,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.topRated) },
                                )
                            }
                        }

                        if (feed.trendingMovies.isNotEmpty()) {
                            item(key = "trending_movies") {
                                val title = stringResource(R.string.section_trending_movies)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.trendingMovies,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.trendingMovies) },
                                )
                            }
                        }

                        if (feed.trendingTv.isNotEmpty()) {
                            item(key = "trending_tv") {
                                val title = stringResource(R.string.section_trending_tv)
                                MediaSectionRow(
                                    title = title,
                                    items = feed.trendingTv,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.trendingTv) },
                                )
                            }
                        }

                        if (feed.kidsItems.isNotEmpty()) {
                            item(key = "kids_row") {
                                val title = "Kids & Family"
                                MediaSectionRow(
                                    title = title,
                                    items = feed.kidsItems,
                                    onItemClick = onItemClick,
                                    onViewMore = { onViewMore(title, feed.kidsItems) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflikHeroSection(
    items: List<MediaItem>,
    activeFilter: Int,
    selectedCategory: String?,
    onFilterSelected: (Int) -> Unit,
    onSelectCategory: (HomeCategoryOption) -> Unit,
    onClearCategory: () -> Unit,
    onWatchClick: (MediaItem) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onSearchTap: () -> Unit,
    onOpenTokenDialog: () -> Unit,
) {
    var categoriesExpanded by remember { mutableStateOf(false) }
    val pageCount = items.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })

    // Reset to first slide when filter/category list changes
    val listKey = remember(items) { items.joinToString(",") { it.uniqueKey } }
    LaunchedEffect(listKey) {
        if (pagerState.currentPage != 0) {
            pagerState.scrollToPage(0)
        }
    }

    // Auto-rotate hero banners every 4.5 seconds (pauses while user is dragging)
    LaunchedEffect(listKey, pagerState.isScrollInProgress) {
        if (items.size > 1 && !pagerState.isScrollInProgress) {
            while (true) {
                delay(4500L)
                val nextPage = (pagerState.currentPage + 1) % items.size
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = tween(durationMillis = 650),
                )
            }
        }
    }

    val currentItem = items.getOrNull(pagerState.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val heroLabel = remember(currentItem, activeFilter, selectedCategory) {
        if (currentItem == null) "" else when {
            selectedCategory != null -> "${selectedCategory.uppercase()} • ★ ${currentItem.formattedRating}"
            activeFilter == 2 -> "KIDS & FAMILY • ${if (currentItem.isMovie) "FILM" else "SERIES"}"
            !currentItem.isMovie -> "SERIES • ★ ${currentItem.formattedRating}"
            else -> "FILM • ★ ${currentItem.formattedRating}"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(500.dp)
            .background(Color(0xFF1A1A1A))
            .clickable(enabled = currentItem != null) { currentItem?.let(onDetailsClick) },
    ) {
        if (items.isNotEmpty()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageItem = items[page]
                SubcomposeAsyncImage(
                    model = pageItem.backdropUrl ?: pageItem.posterUrl,
                    contentDescription = pageItem.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Top dark scrim keeps white Netflik wordmark & icons readable in both themes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.80f), Color.Transparent)
                    )
                )
        )

        // Bottom dark scrim for clean title + Watch Now pill legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.68f),
                            Color.Black.copy(alpha = 0.90f),
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                NetflikWordmark(heightDp = 28, onDarkSurface = true)

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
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

            // Working filter row: TV Show / Movies / Kids + real Categories dropdown
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                homeFilters.forEachIndexed { index, label ->
                    val selected = selectedCategory == null && activeFilter == index
                    val textColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                        label = "filter_color",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onFilterSelected(index) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("home_filter_$index"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(2.dp)
                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                        )
                    }
                }

                Box {
                    val catActive = selectedCategory != null
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { categoriesExpanded = true }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("home_categories_button"),
                    ) {
                        Text(
                            text = selectedCategory ?: "Categories",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (catActive) MaterialTheme.colorScheme.primary else Color.White,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (catActive) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = categoriesExpanded,
                        onDismissRequest = { categoriesExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All",
                                    color = if (selectedCategory == null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (selectedCategory == null) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                categoriesExpanded = false
                                onClearCategory()
                            },
                        )
                        homeCategories.forEach { cat ->
                            val isSelected = selectedCategory == cat.name
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = cat.name,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    categoriesExpanded = false
                                    onSelectCategory(cat)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Centered Hero title, concise meta label, Watch Now pill, and pagination dots
        if (currentItem != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = currentItem.title,
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = heroLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.82f),
                    letterSpacing = 1.1.sp,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onWatchClick(currentItem) }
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

                // Minimal pagination indicator dots
                if (items.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        repeat(items.size) { idx ->
                            val isActive = pagerState.currentPage == idx
                            val dotWidth by animateDpAsState(
                                targetValue = if (isActive) 20.dp else 6.dp,
                                animationSpec = tween(260),
                                label = "hero_dot_width",
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotWidth)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.42f)
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}
