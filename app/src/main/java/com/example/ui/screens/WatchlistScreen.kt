package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import coil.request.ImageRequest
import com.example.R
import com.example.data.MediaItem
import com.example.data.WatchHistoryEntry
import com.example.download.DownloadEntry
import com.example.download.DownloadStatus
import com.example.player.StreamSources
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.MediaGridCard
import com.example.ui.components.NetflikImagePlaceholder

@Composable
fun WatchlistScreen(
    watchlist: List<MediaItem>,
    watchHistory: List<WatchHistoryEntry>,
    downloads: List<DownloadEntry> = emptyList(),
    onItemClick: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem, Int, Int) -> Unit,
    onPlayOffline: (DownloadEntry) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onDeleteDownload: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Saved, 1 = History, 2 = Downloads

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.library_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Underline tabs with brand red indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            listOf(
                "Saved ${watchlist.size}",
                "History ${watchHistory.size}",
                stringResource(R.string.library_tab_downloads, downloads.size),
            ).forEachIndexed { index, label ->
                val selected = activeTab == index
                Column(
                    modifier = Modifier
                        .clickable { activeTab = index }
                        .padding(top = 6.dp)
                        .testTag("library_tab_$index"),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .width(if (index == 2) 92.dp else 68.dp)
                            .height(2.dp)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

        Spacer(modifier = Modifier.height(16.dp))

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                val dir = if (targetState >= initialState) 1 else -1
                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * (it / 8) } +
                    fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180)) { -dir * (it / 10) } + fadeOut(tween(150)))
            },
            label = "library_tab_transition",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { tab ->
            when (tab) {
                0 -> {
                    if (watchlist.isEmpty()) {
                        LibraryEmptyText(stringResource(R.string.library_empty_saved))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 148.dp),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(watchlist, key = { "saved_${it.uniqueKey}" }) { item ->
                                val badgeLabel = when {
                                    item.voteAverage > 0.0 -> "★ ${item.formattedRating}"
                                    item.year.isNotEmpty() -> item.year
                                    else -> null
                                }
                                MediaGridCard(
                                    item = item,
                                    badgeText = badgeLabel,
                                    onClick = { onItemClick(item) },
                                )
                            }
                        }
                    }
                }
                1 -> {
                    if (watchHistory.isEmpty()) {
                        LibraryEmptyText(stringResource(R.string.library_empty_history))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 148.dp),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(watchHistory, key = { "hist_${it.item.uniqueKey}" }) { entry ->
                                MediaGridCard(
                                    item = entry.item,
                                    badgeText = if (entry.item.isMovie) "Resume" else "S${entry.season} · E${entry.episode}",
                                    onClick = { onQuickPlay(entry.item, entry.season, entry.episode) },
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (downloads.isEmpty()) {
                        LibraryEmptyText(stringResource(R.string.library_empty_downloads))
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp),
                        ) {
                            items(downloads, key = { "dl_${it.id}" }) { entry ->
                                DownloadRowCard(
                                    entry = entry,
                                    onPlayOffline = { onPlayOffline(entry) },
                                    onCancel = { onCancelDownload(entry.id) },
                                    onDelete = { onDeleteDownload(entry.id) },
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

@Composable
private fun LibraryEmptyText(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 60.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DownloadRowCard(
    entry: DownloadEntry,
    onPlayOffline: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val posterUrl = remember(entry.posterPath) {
        val raw = entry.posterPath
        when {
            raw.isNullOrBlank() -> null
            raw.startsWith("http") -> raw
            else -> "${StreamSources.TMDB_IMG_BASE}$raw"
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entry.status == DownloadStatus.COMPLETED, onClick = onPlayOffline)
            .testTag("download_item_${entry.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                var posterLoading by remember(posterUrl) { mutableStateOf(!posterUrl.isNullOrBlank()) }
                var posterFailed by remember(posterUrl) { mutableStateOf(posterUrl.isNullOrBlank()) }
                if (!posterUrl.isNullOrBlank() && !posterFailed) {
                    if (posterLoading) {
                        DelayedNetflikPlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            logoFraction = 0.36f,
                        )
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(posterUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        onLoading = { posterLoading = true },
                        onSuccess = { posterLoading = false },
                        onError = {
                            posterLoading = false
                            posterFailed = true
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
                if (entry.status == DownloadStatus.COMPLETED) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play offline",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                when (entry.status) {
                    DownloadStatus.DOWNLOADING -> {
                        val meta = listOfNotNull(
                            "${entry.progress}%",
                            entry.speed.takeIf { it.isNotBlank() },
                            entry.eta.takeIf { it.isNotBlank() },
                            entry.size.takeIf { it.isNotBlank() && entry.eta.isBlank() },
                        ).joinToString(" • ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = { (entry.progress / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                    DownloadStatus.COMPLETED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = listOfNotNull(
                                    "Offline ready",
                                    entry.size.takeIf { it.isNotBlank() },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    DownloadStatus.ERROR -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = entry.lastMessage.ifBlank { "Download failed" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (entry.status == DownloadStatus.DOWNLOADING) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("download_cancel_${entry.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel_download),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("download_delete_${entry.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete_download),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
