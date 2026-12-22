package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.example.R
import com.example.data.CastMember
import com.example.data.EpisodeItem
import com.example.data.MediaDetail
import com.example.data.MediaItem
import com.example.ui.components.DetailSkeletonView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.NETFLIK_SHARE_URL
import com.example.ui.components.NetflikCornerBadge
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.TokenMissingState
import com.example.ui.components.shimmerEffect
import com.example.ui.theme.NetflikGold

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data object MissingToken : DetailUiState
    data class Error(val message: String) : DetailUiState
    data class Success(
        val detail: MediaDetail,
        val recommendations: List<MediaItem>,
        val isLoadingRecommendations: Boolean = false,
        val selectedSeason: Int = 1,
        val episodes: List<EpisodeItem> = emptyList(),
        val isLoadingEpisodes: Boolean = false,
    ) : DetailUiState
}

private val avatarPalette = listOf(
    Color(0xFFE50914) to Color.White,
    Color(0xFFCFE0E8) to Color(0xFF141414),
    Color(0xFFE8B4A0) to Color(0xFF141414),
    Color(0xFF3E6B7A) to Color.White,
)

@Composable
fun DetailScreen(
    fallbackItem: MediaItem,
    uiState: DetailUiState,
    isSaved: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (MediaItem) -> Unit,
    onSeasonSelected: (Int) -> Unit,
    onPlayClick: (MediaItem, Int, Int, String?, Int) -> Unit,
    onRecommendationClick: (MediaItem) -> Unit,
    onCastClick: (CastMember) -> Unit = {},
    onOpenTokenDialog: () -> Unit,
    onSaveToken: (String) -> Unit,
    isSavingToken: Boolean = false,
    tokenError: String? = null,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    AnimatedContent(
        targetState = uiState,
        contentKey = { it::class },
        transitionSpec = {
            fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(180))
        },
        label = "detail_state_transition",
        modifier = modifier.fillMaxSize(),
    ) { state ->
    when (state) {
        DetailUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                DetailSkeletonView()
                DetailTopBar(onBack = onBack, onShare = null)
            }
        }
        DetailUiState.MissingToken -> {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                TokenMissingState(
                    onRetry = onRetry,
                    onOpenTokenDialog = onOpenTokenDialog,
                    onSaveToken = onSaveToken,
                    isSaving = isSavingToken,
                    tokenError = tokenError,
                )
                DetailTopBar(onBack = onBack, onShare = null)
            }
        }
        is DetailUiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                ErrorStateView(message = state.message, onRetry = onRetry)
                DetailTopBar(onBack = onBack, onShare = null)
            }
        }
        is DetailUiState.Success -> {
            val detail = state.detail
            val item = detail.item
            val episodeCount = state.episodes.size.coerceAtLeast(
                detail.seasons.find { it.seasonNumber == state.selectedSeason }?.episodeCount ?: 1
            )
            var seasonMenuExpanded by remember { mutableStateOf(false) }

            val shareAction: () -> Unit = {
                runCatching {
                    val base = NETFLIK_SHARE_URL.trimEnd('/')
                    val deepLinkUrl = "$base/watch?type=${item.mediaType}&id=${item.id}"
                    val yearSuffix = if (item.year.isNotEmpty()) " (${item.year})" else ""
                    val shareText = "${item.title}$yearSuffix — Watch on Netflik\n$deepLinkUrl"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, item.title)
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share ${item.title}"))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                item(key = "detail_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(410.dp),
                    ) {
                        SubcomposeAsyncImage(
                            model = item.backdropUrl ?: fallbackItem.backdropUrl ?: item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(modifier = Modifier.fillMaxSize().shimmerEffect())
                            },
                            error = {
                                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh))
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(90.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                                    )
                                )
                        )
                        DetailTopBar(onBack = onBack, onShare = shareAction)
                    }
                }

                item(key = "detail_meta") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )

                        val meta = listOfNotNull(
                            item.year.takeIf { it.isNotEmpty() },
                            if (item.isMovie) "Movie" else "Series",
                            detail.formattedDuration,
                        ).joinToString("  •  ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Rating star + rounded genre pills
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (item.voteAverage > 0.0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = NetflikGold,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = item.formattedRating,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                            detail.genres.take(2).forEach { genre ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        // Action row: Play (brand red pill) + My list (outlined pill)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    val firstEp = if (item.isMovie) 1 else (state.episodes.firstOrNull()?.episodeNumber ?: 1)
                                    onPlayClick(
                                        item,
                                        if (item.isMovie) 1 else state.selectedSeason,
                                        firstEp,
                                        detail.imdbId,
                                        episodeCount,
                                    )
                                },
                                shape = RoundedCornerShape(25.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                contentPadding = PaddingValues(vertical = 14.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(50.dp)
                                    .testTag("detail_watch_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_play),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            OutlinedButton(
                                onClick = { onToggleSave(item) },
                                shape = RoundedCornerShape(25.dp),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSaved) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("detail_save_button"),
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (isSaved) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(if (isSaved) R.string.action_saved else R.string.action_save),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSaved) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                )
                            }
                        }

                        if (item.overview.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.overview,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }

                // Real TMDB Cast row matching Strm.dc.html
                if (detail.cast.isNotEmpty()) {
                    item(key = "detail_cast") {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.section_cast),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(detail.cast, key = { idx, c -> "cast_${idx}_${c.id}" }) { idx, member ->
                                CastAvatarCard(
                                    member = member,
                                    colorIndex = idx,
                                    onClick = { onCastClick(member) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // 3-column You May Also Like grid with smooth shimmer while loading
                if (state.isLoadingRecommendations || state.recommendations.isNotEmpty()) {
                    item(key = "detail_recs") {
                        Text(
                            text = stringResource(R.string.section_more_like_this),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (state.isLoadingRecommendations && state.recommendations.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .testTag("recommendations_shimmer"),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                repeat(2) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        repeat(3) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(104.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .shimmerEffect(),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                state.recommendations.take(6).chunked(3).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { rec ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(104.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .clickable { onRecommendationClick(rec) }
                                                    .testTag("rec_card_${rec.uniqueKey}"),
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(rec.backdropUrl ?: rec.posterUrl)
                                                        .size(Size(320, 180))
                                                        .precision(Precision.INEXACT)
                                                        .crossfade(160)
                                                        .build(),
                                                    contentDescription = rec.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                NetflikCornerBadge(
                                                    heightDp = 12,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(5.dp),
                                                )
                                            }
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // Episodes section for TV series
                if (!item.isMovie && detail.seasons.isNotEmpty()) {
                    item(key = "episodes_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.section_episodes),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )

                            Box {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .clickable { seasonMenuExpanded = true }
                                        .testTag("season_dropdown_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Season ${state.selectedSeason}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = seasonMenuExpanded,
                                    onDismissRequest = { seasonMenuExpanded = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    detail.seasons.forEach { season ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Season ${season.seasonNumber} (${season.episodeCount})",
                                                    color = if (season.seasonNumber == state.selectedSeason) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            },
                                            onClick = {
                                                seasonMenuExpanded = false
                                                onSeasonSelected(season.seasonNumber)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (state.isLoadingEpisodes) {
                        items(4, key = { "ep_skel_$it" }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(118.dp)
                                        .height(66.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .shimmerEffect(),
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.75f)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .shimmerEffect(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.45f)
                                            .height(11.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .shimmerEffect(),
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.episodes, key = { "ep_${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                            EpisodeRowItem(
                                episode = ep,
                                onClick = {
                                    onPlayClick(
                                        item,
                                        ep.seasonNumber,
                                        ep.episodeNumber,
                                        detail.imdbId,
                                        episodeCount,
                                    )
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

@Composable
private fun DetailTopBar(
    onBack: () -> Unit,
    onShare: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Color.White,
                )
            }
            NetflikWordmark(heightDp = 22)
        }

        if (onShare != null) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.testTag("detail_share_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.action_share),
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun CastAvatarCard(
    member: CastMember,
    colorIndex: Int,
    onClick: () -> Unit,
) {
    val (bg, fg) = avatarPalette[colorIndex % avatarPalette.size]
    Column(
        modifier = Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("cast_card_${member.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = member.name.firstOrNull()?.toString().orEmpty(),
                style = MaterialTheme.typography.headlineMedium,
                color = fg,
            )
            if (member.profileUrl != null) {
                val context = LocalContext.current
                AsyncImage(
                    model = remember(member.profileUrl) {
                        ImageRequest.Builder(context)
                            .data(member.profileUrl)
                            .size(Size(200, 200))
                            .precision(Precision.INEXACT)
                            .crossfade(160)
                            .build()
                    },
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (member.character.isNotBlank()) {
            Text(
                text = member.character,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun EpisodeRowItem(
    episode: EpisodeItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp)
            .testTag("episode_card_${episode.seasonNumber}_${episode.episodeNumber}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(118.dp)
                    .height(66.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (episode.stillUrl != null) {
                    SubcomposeAsyncImage(
                        model = episode.stillUrl,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.padding(5.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${episode.episodeNumber.toString().padStart(2, '0')} · ${episode.name}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (episode.runtime != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${episode.runtime}m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}
