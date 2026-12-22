package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.MediaItem
import com.example.data.SearchFuzzyMatcher
import com.example.ui.components.ErrorStateView
import com.example.ui.components.MediaGridCard
import com.example.ui.components.NetflikCornerBadge
import com.example.ui.components.NetflikImagePlaceholder
import com.example.ui.components.SearchSkeletonView
import com.example.ui.components.TokenMissingState

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data object MissingToken : SearchUiState
    data class Error(val message: String) : SearchUiState
    data class Success(
        val results: List<MediaItem>,
        val usedFuzzyFallback: Boolean = false,
        val usedSmartDiscovery: Boolean = false,
        val smartLabel: String? = null,
        val isEmptyWithSuggestions: Boolean = false,
        val searchedQuery: String = "",
        val currentPage: Int = 1,
        val hasMorePages: Boolean = false,
        val isLoadingMore: Boolean = false,
    ) : SearchUiState
}

data class MoodCategory(
    val name: String,
    val bgColor: Color,
    val textColor: Color,
    val movieGenreId: Int,
    val tvGenreId: Int,
)

// Searchable Browse by Mood cards paired with real TMDB movie backdrops
val netflikMoods = listOf(
    MoodCategory("Action", Color(0xFF2E1E1E), Color.White, movieGenreId = 28, tvGenreId = 10759),
    MoodCategory("Thriller", Color(0xFF5A0F14), Color.White, movieGenreId = 53, tvGenreId = 9648),
    MoodCategory("Comedy", Color(0xFF2F3E46), Color.White, movieGenreId = 35, tvGenreId = 35),
    MoodCategory("Drama", Color(0xFF253237), Color.White, movieGenreId = 18, tvGenreId = 18),
    MoodCategory("Romance", Color(0xFF4A2535), Color.White, movieGenreId = 10749, tvGenreId = 10749),
    MoodCategory("Sci-Fi", Color(0xFF1F2D3D), Color.White, movieGenreId = 878, tvGenreId = 10765),
)

@Composable
fun SearchScreen(
    query: String,
    uiState: SearchUiState,
    trendingItems: List<MediaItem>,
    recentSearches: List<String> = emptyList(),
    searchSuggestions: List<MediaItem> = emptyList(),
    moodBackdrops: Map<String, String> = emptyMap(),
    onQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onRefreshDiscovery: () -> Unit = {},
    onMoodClick: (MoodCategory) -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onTrendingClick: (MediaItem) -> Unit = onItemClick,
    onLoadMore: () -> Unit = {},
    onOpenTokenDialog: () -> Unit,
    onSaveToken: (String) -> Unit,
    isSavingToken: Boolean = false,
    tokenError: String? = null,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }
    val trimmedQuery = query.trim()
    val keywordSuggestions = remember(trimmedQuery) {
        SearchFuzzyMatcher.suggestKeywords(trimmedQuery, limit = 3)
    }
    val recentMatches = remember(trimmedQuery, recentSearches) {
        if (trimmedQuery.isEmpty()) emptyList()
        else recentSearches.filter {
            it.lowercase().contains(trimmedQuery.lowercase()) && !it.equals(trimmedQuery, true)
        }.take(2)
    }
    val showLiveSuggestions = isSearchFocused &&
        trimmedQuery.length >= 2 &&
        (recentMatches.isNotEmpty() || keywordSuggestions.isNotEmpty() || searchSuggestions.isNotEmpty())

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.nav_search),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Pill search bar adapted to active light/dark theme
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("clear_search_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSearchSubmit(query)
                    focusManager.clearFocus()
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isSearchFocused = it.isFocused }
                .testTag("search_input"),
        )

        if (showLiveSuggestions) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = androidx.compose.foundation.BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_suggestions_panel"),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val hasKeywords = recentMatches.isNotEmpty() || keywordSuggestions.isNotEmpty()
                    recentMatches.forEach { prev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    onSearchSubmit(prev)
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = prev,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }

                    keywordSuggestions.forEach { hint ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    onSearchSubmit(hint)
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
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }

                    val shownItems = searchSuggestions.take(4)
                    if (hasKeywords && shownItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                    shownItems.forEachIndexed { index, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    onTrendingClick(suggestion)
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            ) {
                                val thumb = suggestion.backdropUrl ?: suggestion.posterUrl
                                if (!thumb.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = thumb,
                                        contentDescription = suggestion.title,
                                        contentScale = ContentScale.Crop,
                                        loading = {
                                            NetflikImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                animated = true,
                                                logoFraction = 0.42f,
                                            )
                                        },
                                        error = {
                                            NetflikImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                animated = false,
                                                logoFraction = 0.42f,
                                            )
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    NetflikImagePlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        animated = false,
                                        logoFraction = 0.42f,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subMeta = buildList {
                                    if (suggestion.year.isNotBlank()) add(suggestion.year)
                                    if (suggestion.voteAverage > 0.0) add("★ ${suggestion.formattedRating}")
                                }.joinToString(" · ")
                                if (subMeta.isNotEmpty()) {
                                    Text(
                                        text = subMeta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (index < shownItems.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        AnimatedContent(
            targetState = uiState,
            contentKey = { state ->
                when (state) {
                    SearchUiState.Idle -> "idle"
                    SearchUiState.Loading -> "loading"
                    SearchUiState.MissingToken -> "missing"
                    is SearchUiState.Error -> "error"
                    is SearchUiState.Success -> "success_${state.searchedQuery}"
                }
            },
            transitionSpec = {
                fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(170))
            },
            label = "search_state_transition",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { state ->
        when (state) {
            SearchUiState.Idle -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 120.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item(key = "recent_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_recent_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(R.string.search_clear_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onClearRecentSearches)
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("clear_recent_searches_button"),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        items(recentSearches.take(5), key = { "rec_$it" }) { prev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        onSearchSubmit(prev)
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
                                IconButton(
                                    onClick = { onRemoveRecentSearch(prev) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove $prev",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                thickness = 0.5.dp,
                            )
                        }

                        item(key = "recent_spacer") {
                            Spacer(modifier = Modifier.height(18.dp))
                        }
                    }

                    item(key = "mood_header") {
                        Text(
                            text = stringResource(R.string.search_browse_mood),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    item(key = "mood_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            netflikMoods.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { mood ->
                                        val backdropUrl = moodBackdrops[mood.name]
                                        Surface(
                                            onClick = {
                                                focusManager.clearFocus()
                                                onMoodClick(mood)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = mood.bgColor,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(88.dp)
                                                .testTag("mood_card_${mood.name.lowercase()}"),
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                if (!backdropUrl.isNullOrBlank()) {
                                                    SubcomposeAsyncImage(
                                                        model = backdropUrl,
                                                        contentDescription = mood.name,
                                                        contentScale = ContentScale.Crop,
                                                        loading = {
                                                            NetflikImagePlaceholder(
                                                                modifier = Modifier.fillMaxSize(),
                                                                animated = true,
                                                                logoFraction = 0.34f,
                                                            )
                                                        },
                                                        error = {
                                                            NetflikImagePlaceholder(
                                                                modifier = Modifier.fillMaxSize(),
                                                                animated = false,
                                                                logoFraction = 0.34f,
                                                            )
                                                        },
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    NetflikImagePlaceholder(
                                                        modifier = Modifier.fillMaxSize(),
                                                        animated = true,
                                                        logoFraction = 0.34f,
                                                    )
                                                }

                                                // Subtle dark scrim so mood text is always sharp over movie artwork
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                colors = listOf(
                                                                    Color.Black.copy(alpha = 0.14f),
                                                                    Color.Black.copy(alpha = 0.72f),
                                                                )
                                                            )
                                                        ),
                                                )

                                                Text(
                                                    text = mood.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(26.dp))
                    }

                    if (trendingItems.isNotEmpty()) {
                        item(key = "trending_header") {
                            Text(
                                text = stringResource(R.string.search_trending_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        items(trendingItems.take(8), key = { "ts_${it.uniqueKey}" }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        onTrendingClick(item)
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("trending_search_${item.uniqueKey}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    SubcomposeAsyncImage(
                                        model = item.backdropUrl ?: item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        loading = {
                                            NetflikImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                animated = true,
                                                logoFraction = 0.42f,
                                            )
                                        },
                                        error = {
                                            NetflikImagePlaceholder(
                                                modifier = Modifier.fillMaxSize(),
                                                animated = false,
                                                logoFraction = 0.42f,
                                            )
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    NetflikCornerBadge(
                                        heightDp = 9,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(3.dp),
                                    )
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 1.dp,
                            )
                        }
                    }
                }
            }
            SearchUiState.Loading -> SearchSkeletonView()
            SearchUiState.MissingToken -> TokenMissingState(
                onRetry = { onSearchSubmit(query) },
                onOpenTokenDialog = onOpenTokenDialog,
                onSaveToken = onSaveToken,
                isSaving = isSavingToken,
                tokenError = tokenError,
            )
            is SearchUiState.Error -> ErrorStateView(
                message = state.message,
                onRetry = { onSearchSubmit(query) },
            )
            is SearchUiState.Success -> {
                val results = state.results
                val gridState = rememberLazyGridState()

                LaunchedEffect(gridState, state.hasMorePages, state.isLoadingMore, results.size) {
                    if (!state.hasMorePages || state.isLoadingMore || results.isEmpty()) return@LaunchedEffect
                    snapshotFlow {
                        val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        val total = gridState.layoutInfo.totalItemsCount
                        lastVisible to total
                    }.collect { (lastVisible, total) ->
                        if (total > 0 && lastVisible >= total - 6) {
                            onLoadMore()
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (state.isEmptyWithSuggestions) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                                .testTag("search_no_results_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SearchOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.search_no_results),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.search_no_results_sub, state.searchedQuery),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else if (state.usedSmartDiscovery && !state.smartLabel.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("search_smart_match_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.search_smart_match, state.smartLabel),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else if (state.usedFuzzyFallback && state.searchedQuery.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.search_closest_match, state.searchedQuery),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    Text(
                        text = if (state.isEmptyWithSuggestions) {
                            stringResource(R.string.search_suggestions_header)
                        } else {
                            val suffix = if (state.hasMorePages) "+" else ""
                            "${results.size}$suffix ${if (results.size == 1) "result" else "results"}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (state.isEmptyWithSuggestions) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (state.isEmptyWithSuggestions) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (results.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.search_no_results),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("search_results_grid"),
                        ) {
                            items(results, key = { it.uniqueKey }) { item ->
                                val ratingOrYear = when {
                                    item.voteAverage > 0.0 -> "★ ${item.formattedRating}"
                                    item.year.isNotEmpty() -> item.year
                                    else -> null
                                }
                                MediaGridCard(
                                    item = item,
                                    onClick = { onItemClick(item) },
                                    badgeText = ratingOrYear,
                                    showMetaLine = false,
                                )
                            }

                            if (state.isLoadingMore) {
                                item(
                                    key = "search_loading_more_footer",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .testTag("search_load_more_spinner"),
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
}
