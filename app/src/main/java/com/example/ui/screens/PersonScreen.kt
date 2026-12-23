package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.CastMember
import com.example.data.MediaItem
import com.example.data.PersonDetail
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.MediaGridCard
import com.example.ui.components.NetflikImagePlaceholder
import com.example.ui.components.TokenMissingState
import com.example.ui.components.shimmerEffect

sealed interface PersonUiState {
    data object Loading : PersonUiState
    data object MissingToken : PersonUiState
    data class Error(val message: String) : PersonUiState
    data class Success(val detail: PersonDetail) : PersonUiState
}

private enum class PersonSortOrder(val label: String) {
    POPULAR("Popular"),
    NEWEST("Newest"),
    TOP_RATED("Top rated"),
}

@Composable
fun PersonScreen(
    member: CastMember,
    uiState: PersonUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    onOpenTokenDialog: () -> Unit,
    onSaveToken: (String) -> Unit,
    isSavingToken: Boolean = false,
    tokenError: String? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Minimal editorial top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("person_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = member.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp),
            )
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            thickness = 0.5.dp,
        )

        AnimatedContent(
            targetState = uiState,
            contentKey = { it::class },
            transitionSpec = {
                fadeIn(tween(240, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(180))
            },
            label = "person_state_transition",
            modifier = Modifier.fillMaxSize(),
        ) { state ->
            when (state) {
                PersonUiState.Loading -> PersonSkeletonView(member = member)
                PersonUiState.MissingToken -> TokenMissingState(
                    onRetry = onRetry,
                    onOpenTokenDialog = onOpenTokenDialog,
                    onSaveToken = onSaveToken,
                    isSaving = isSavingToken,
                    tokenError = tokenError,
                )
                is PersonUiState.Error -> ErrorStateView(
                    message = state.message,
                    onRetry = onRetry,
                )
                is PersonUiState.Success -> {
                    PersonDetailContent(
                        member = member,
                        detail = state.detail,
                        onItemClick = onItemClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonDetailContent(
    member: CastMember,
    detail: PersonDetail,
    onItemClick: (MediaItem) -> Unit,
) {
    var selectedFilter by remember(detail.id) { mutableIntStateOf(0) }
    var sortOrder by remember(detail.id) { mutableStateOf(PersonSortOrder.POPULAR) }
    var showSortMenu by remember { mutableStateOf(false) }
    var bioExpanded by remember(detail.id) { mutableStateOf(false) }

    val movieCredits = remember(detail.credits) { detail.credits.filter { it.isMovie } }
    val tvCredits = remember(detail.credits) { detail.credits.filter { !it.isMovie } }

    val visibleCredits = remember(selectedFilter, sortOrder, detail.credits, movieCredits, tvCredits) {
        val filtered = when (selectedFilter) {
            1 -> movieCredits
            2 -> tvCredits
            else -> detail.credits
        }
        when (sortOrder) {
            PersonSortOrder.POPULAR -> filtered.sortedWith(
                compareByDescending<MediaItem> { !it.posterPath.isNullOrBlank() || !it.backdropPath.isNullOrBlank() }
                    .thenByDescending { it.popularity }
                    .thenByDescending { it.voteCount },
            )
            PersonSortOrder.NEWEST -> filtered.sortedWith(
                compareByDescending<MediaItem> { it.year.toIntOrNull() ?: 0 }
                    .thenByDescending { it.popularity },
            )
            PersonSortOrder.TOP_RATED -> filtered.sortedWith(
                compareByDescending<MediaItem> { it.voteCount >= 10 }
                    .thenByDescending { it.voteAverage }
                    .thenByDescending { it.voteCount },
            )
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Editorial portrait + bio summary header
        item(key = "person_header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val photoUrl = detail.profileUrl ?: member.profileUrl
                val context = LocalContext.current
                var isLoading by remember(photoUrl) { mutableStateOf(!photoUrl.isNullOrBlank()) }
                var loadFailed by remember(photoUrl) { mutableStateOf(photoUrl.isNullOrBlank()) }

                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!photoUrl.isNullOrBlank() && !loadFailed) {
                        if (isLoading) {
                            DelayedNetflikPlaceholder(
                                modifier = Modifier.fillMaxSize(),
                                logoFraction = 0.34f,
                            )
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(photoUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = detail.name,
                            contentScale = ContentScale.Crop,
                            onLoading = { isLoading = true },
                            onSuccess = { isLoading = false },
                            onError = {
                                isLoading = false
                                loadFailed = true
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        NetflikImagePlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            animated = false,
                            logoFraction = 0.36f,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = detail.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val roleLine = listOfNotNull(
                        detail.knownForDepartment?.takeIf { it.isNotBlank() },
                        "${detail.credits.size} titles".takeIf { detail.credits.isNotEmpty() },
                    ).joinToString(" · ")
                    if (roleLine.isNotEmpty()) {
                        Text(
                            text = roleLine,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    val lifeLine = buildString {
                        detail.birthday?.let { born ->
                            append(stringResource(R.string.person_born_label, born))
                        }
                        detail.deathday?.let { died ->
                            if (isNotEmpty()) append(" · ")
                            append(died)
                        }
                    }
                    if (lifeLine.isNotEmpty()) {
                        Text(
                            text = lifeLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    detail.placeOfBirth?.takeIf { it.isNotBlank() }?.let { place ->
                        Text(
                            text = place,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Prominent Biography section directly below header (always visible with graceful fallback)
        item(key = "person_bio", span = { GridItemSpan(maxLineSpan) }) {
            val cleanBio = detail.biography.trim()
            val fallbackBio = remember(detail.name, detail.knownForDepartment, detail.placeOfBirth, movieCredits.size, tvCredits.size) {
                buildString {
                    append(detail.name)
                    if (!detail.knownForDepartment.isNullOrBlank()) {
                        append(" is known for ${detail.knownForDepartment.lowercase()}")
                    } else {
                        append(" appears across")
                    }
                    if (!detail.placeOfBirth.isNullOrBlank()) {
                        append(" and hails from ${detail.placeOfBirth}")
                    }
                    val parts = listOfNotNull(
                        "${movieCredits.size} movie${if (movieCredits.size == 1) "" else "s"}".takeIf { movieCredits.isNotEmpty() },
                        "${tvCredits.size} series".takeIf { tvCredits.isNotEmpty() },
                    )
                    if (parts.isNotEmpty()) {
                        append(", with credits in ${parts.joinToString(" and ")}.")
                    } else {
                        append(".")
                    }
                    append(" Detailed biography has not been added yet.")
                }
            }
            val displayBio = cleanBio.ifBlank { fallbackBio }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.person_bio_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = displayBio,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = if (cleanBio.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = if (bioExpanded || cleanBio.isBlank()) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (cleanBio.length > 180) {
                    Text(
                        text = stringResource(
                            if (bioExpanded) R.string.person_show_less else R.string.person_read_more,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { bioExpanded = !bioExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("person_bio_toggle"),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    thickness = 0.75.dp,
                )
            }
        }

        // Filmography header + clean filter tabs & sort dropdown
        item(key = "person_credits_header", span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.person_filmography_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    Box {
                        Surface(
                            onClick = { showSortMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("person_sort_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = sortOrder.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Sort credits",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            PersonSortOrder.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            fontWeight = if (option == sortOrder) FontWeight.Bold else FontWeight.Normal,
                                            color = if (option == sortOrder) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    onClick = {
                                        sortOrder = option
                                        showSortMenu = false
                                    },
                                    modifier = Modifier.testTag("person_sort_${option.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }

                // Minimal underline-like pill tabs for All / Movies / TV Shows
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val filters = listOf(
                        Triple(0, stringResource(R.string.person_filter_all), detail.credits.size),
                        Triple(1, stringResource(R.string.person_filter_movies), movieCredits.size),
                        Triple(2, stringResource(R.string.person_filter_tv), tvCredits.size),
                    )
                    filters.forEach { (idx, label, count) ->
                        val selected = selectedFilter == idx
                        Surface(
                            onClick = { selectedFilter = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier.testTag("person_filter_$idx"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.background
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (visibleCredits.isEmpty()) {
            item(key = "person_empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyStateView(
                    title = stringResource(R.string.person_no_credits),
                    subtitle = detail.name,
                    icon = Icons.Rounded.Movie,
                )
            }
        } else {
            items(visibleCredits, key = { "credit_${it.uniqueKey}" }) { item ->
                val ratingOrYear = when {
                    item.voteAverage > 0.0 -> "★ ${item.formattedRating}"
                    item.year.isNotEmpty() -> item.year
                    else -> null
                }
                MediaGridCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    badgeText = ratingOrYear,
                    showMetaLine = true,
                )
            }
        }
    }
}

@Composable
private fun PersonSkeletonView(member: CastMember) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 36.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = true,
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NetflikImagePlaceholder(
                    modifier = Modifier
                        .width(96.dp)
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    animated = true,
                    logoFraction = 0.34f,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                    )
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .shimmerEffect(),
                    )
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .shimmerEffect(),
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .width(90.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .shimmerEffect(),
                )
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx == 2) 0.65f else 1f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .shimmerEffect(),
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .width(if (it == 0) 76.dp else 94.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .shimmerEffect(),
                    )
                }
            }
        }
        items(9) {
            NetflikImagePlaceholder(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp)),
                animated = true,
                logoFraction = 0.30f,
            )
        }
    }
}
