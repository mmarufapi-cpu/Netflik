package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import com.example.R
import com.example.data.CastMember
import com.example.data.EpisodeItem
import com.example.data.MediaDetail
import com.example.data.MediaItem
import com.example.download.DownloadEntry
import com.example.download.DownloadStatus
import com.example.download.DownloadStreamResolver
import com.example.download.MovieDownloadService
import com.example.download.ResolvedDownloadStream
import com.example.download.VideoQualityOption
import com.example.notifications.ReleaseReminderStore
import com.example.ui.components.DetailSkeletonView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.NETFLIK_SHARE_URL
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.NetflikCornerBadge
import com.example.ui.components.NetflikImagePlaceholder
import com.example.ui.components.netflikInteractiveFocus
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    fallbackItem: MediaItem,
    uiState: DetailUiState,
    isSaved: Boolean,
    downloads: List<DownloadEntry> = emptyList(),
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSave: (MediaItem) -> Unit,
    onSeasonSelected: (Int) -> Unit,
    onPlayClick: (MediaItem, Int, Int, String?, Int) -> Unit,
    onPlayOffline: (DownloadEntry) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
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
    val coroutineScope = rememberCoroutineScope()

    var isResolvingDownload by remember { mutableStateOf(false) }
    var resolvingStatus by remember { mutableStateOf("") }
    var pendingQualityStream by remember { mutableStateOf<ResolvedDownloadStream?>(null) }
    var pendingDownloadTarget by remember { mutableStateOf<Triple<MediaItem, Int?, Int?>?>(null) }
    var pendingDownloadImdb by remember { mutableStateOf<String?>(null) }
    var pendingNotifyAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingReleaseReminderItem by remember { mutableStateOf<MediaItem?>(null) }
    var reminderStateTick by remember { mutableStateOf(0) }

    val releasePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingReleaseReminderItem
        pendingReleaseReminderItem = null
        if (granted && target != null) {
            val triggerMs = ReleaseReminderStore.schedule(context, target)
            reminderStateTick++
            val msg = if (triggerMs > 0L && !target.formattedReleaseDate.isNullOrBlank()) {
                context.getString(R.string.upcoming_reminder_set_dated, target.formattedReleaseDate)
            } else {
                context.getString(R.string.upcoming_reminder_set_tbd)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(
                context,
                context.getString(R.string.reminders_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                context.getString(R.string.download_notification_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
        val next = pendingNotifyAction
        pendingNotifyAction = null
        next?.invoke()
    }

    fun launchWithNotificationPermission(block: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                block()
            } else {
                pendingNotifyAction = block
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            block()
        }
    }

    fun startServiceDownload(
        resolved: ResolvedDownloadStream,
        targetItem: MediaItem,
        season: Int?,
        episode: Int?,
        chosenVariant: VideoQualityOption?,
    ) {
        val displayName = if (!targetItem.isMovie && season != null && episode != null) {
            "${targetItem.title} S${season}E${episode}"
        } else {
            targetItem.title
        }
        MovieDownloadService.start(
            context = context,
            m3u8Url = resolved.streamUrl,
            name = displayName,
            tmdbId = targetItem.id.toString(),
            mediaType = targetItem.mediaType,
            season = if (targetItem.isMovie) null else season,
            episode = if (targetItem.isMovie) null else episode,
            posterPath = targetItem.posterPath ?: targetItem.backdropPath,
            preferredVariantUrl = chosenVariant?.url,
            headers = resolved.headers,
            subtitles = ArrayList(resolved.subtitles),
        )
        Toast.makeText(
            context,
            context.getString(R.string.download_started),
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun triggerDownload(
        targetItem: MediaItem,
        imdbId: String?,
        season: Int?,
        episode: Int?,
    ) {
        if (isResolvingDownload) return
        launchWithNotificationPermission {
            isResolvingDownload = true
            resolvingStatus = context.getString(R.string.download_preparing)
            pendingDownloadTarget = Triple(targetItem, season, episode)
            pendingDownloadImdb = imdbId
            coroutineScope.launch {
                val resolved = DownloadStreamResolver.resolve(
                    context = context,
                    tmdbId = targetItem.id,
                    imdbId = imdbId,
                    isMovie = targetItem.isMovie,
                    season = season ?: 1,
                    episode = episode ?: 1,
                    onStatus = { status -> resolvingStatus = status },
                )
                isResolvingDownload = false
                resolvingStatus = ""
                if (resolved == null) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.download_no_stream),
                        Toast.LENGTH_LONG,
                    ).show()
                } else if (resolved.qualities.size >= 2) {
                    // Only show quality selector when the real HLS master playlist has 2+ variants
                    pendingQualityStream = resolved
                } else {
                    startServiceDownload(
                        resolved = resolved,
                        targetItem = targetItem,
                        season = season,
                        episode = episode,
                        chosenVariant = resolved.qualities.firstOrNull(),
                    )
                }
            }
        }
    }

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
                    val encodedTitle = android.net.Uri.encode(item.title)
                    val deepLinkUrl = "$base/watch?type=${item.mediaType}&id=${item.id}&title=$encodedTitle"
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

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                val isShortLandscape = maxWidth > maxHeight && maxHeight < 520.dp
                val isWideScreen = maxWidth >= 760.dp && !isShortLandscape
                val detailHeroHeight = when {
                    isWideScreen -> (maxHeight * 0.72f).coerceIn(390.dp, 540.dp)
                    isShortLandscape -> (maxHeight * 0.56f).coerceIn(190.dp, 290.dp)
                    else -> 410.dp.coerceAtMost((maxHeight * 0.54f).coerceAtLeast(280.dp))
                }
                val recCols = when {
                    maxWidth >= 900.dp -> 6
                    maxWidth >= 600.dp -> 4
                    else -> 3
                }
                val contentMaxWidth = when {
                    maxWidth >= 1120.dp -> 1080.dp
                    isWideScreen -> 920.dp
                    else -> maxWidth
                }
                val sidePad = if (isWideScreen) 28.dp else 20.dp
                val detailPosterWidth = if (maxWidth >= 1040.dp) 196.dp else 164.dp
                val wideOverviewMaxLines = if (maxHeight < 680.dp) 3 else 4

                val isUpcoming = detail.isUpcoming
                val isReminderSet = remember(item.uniqueKey, reminderStateTick) {
                    ReleaseReminderStore.isScheduled(context, item.uniqueKey)
                }
                val targetSeason = if (item.isMovie) null else state.selectedSeason
                val targetEpisode = if (item.isMovie) null else (state.episodes.firstOrNull()?.episodeNumber ?: 1)
                val matchingDownload = remember(downloads, item.id, item.mediaType, targetSeason, targetEpisode) {
                    downloads.firstOrNull { d ->
                        d.tmdbId == item.id.toString() &&
                            d.mediaType == item.mediaType &&
                            d.season == targetSeason &&
                            d.episode == targetEpisode
                    }
                }
                val detailMetaText = listOfNotNull(
                    item.year.takeIf { it.isNotEmpty() },
                    if (item.isMovie) "Movie" else "Series",
                    detail.formattedDuration,
                ).joinToString("  •  ")

                val onNotifyOrToggle: () -> Unit = {
                    if (isReminderSet) {
                        ReleaseReminderStore.remove(context, item.uniqueKey)
                        reminderStateTick++
                        Toast.makeText(
                            context,
                            context.getString(R.string.upcoming_reminder_removed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        pendingReleaseReminderItem = item
                        releasePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val triggerMs = ReleaseReminderStore.schedule(context, item)
                        reminderStateTick++
                        val msg = if (triggerMs > 0L && !item.formattedReleaseDate.isNullOrBlank()) {
                            context.getString(R.string.upcoming_reminder_set_dated, item.formattedReleaseDate)
                        } else {
                            context.getString(R.string.upcoming_reminder_set_tbd)
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
                val onPlayMain: () -> Unit = {
                    val firstEp = if (item.isMovie) 1 else (state.episodes.firstOrNull()?.episodeNumber ?: 1)
                    onPlayClick(
                        item,
                        if (item.isMovie) 1 else state.selectedSeason,
                        firstEp,
                        detail.imdbId,
                        episodeCount,
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 44.dp),
                ) {
                    item(key = "detail_hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(detailHeroHeight),
                        ) {
                            SubcomposeAsyncImage(
                                model = item.backdropUrl ?: fallbackItem.backdropUrl ?: item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                loading = {
                                    DelayedNetflikPlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        logoFraction = 0.18f,
                                    )
                                },
                                error = {
                                    NetflikImagePlaceholder(
                                        modifier = Modifier.fillMaxSize(),
                                        animated = false,
                                        logoFraction = 0.20f,
                                    )
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(128.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                        )
                                    )
                            )
                            if (isWideScreen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color.Black.copy(alpha = 0.88f),
                                                    Color.Black.copy(alpha = 0.66f),
                                                    Color.Black.copy(alpha = 0.28f),
                                                )
                                            )
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isWideScreen) 180.dp else 90.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                                        )
                                    )
                            )
                            DetailTopBar(onBack = onBack, onShare = shareAction)

                            if (isWideScreen) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding()
                                        .padding(top = 62.dp, bottom = 28.dp),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .widthIn(max = contentMaxWidth)
                                            .padding(horizontal = sidePad),
                                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(detailPosterWidth)
                                                .aspectRatio(2f / 3f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        ) {
                                            SubcomposeAsyncImage(
                                                model = item.posterUrl ?: fallbackItem.posterUrl ?: item.backdropUrl,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                loading = {
                                                    DelayedNetflikPlaceholder(
                                                        modifier = Modifier.fillMaxSize(),
                                                        logoFraction = 0.28f,
                                                    )
                                                },
                                                error = {
                                                    NetflikImagePlaceholder(
                                                        modifier = Modifier.fillMaxSize(),
                                                        animated = false,
                                                        logoFraction = 0.30f,
                                                    )
                                                },
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.displaySmall,
                                                color = Color.White,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (detailMetaText.isNotEmpty()) {
                                                Text(
                                                    text = detailMetaText,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = Color.White.copy(alpha = 0.82f),
                                                )
                                            }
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
                                                            color = Color.White,
                                                        )
                                                    }
                                                }
                                                detail.genres.take(3).forEach { genre ->
                                                    Surface(
                                                        shape = RoundedCornerShape(16.dp),
                                                        color = Color.White.copy(alpha = 0.16f),
                                                    ) {
                                                        Text(
                                                            text = genre,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                        )
                                                    }
                                                }
                                            }

                                            if (isUpcoming) {
                                                val releaseLabel = item.formattedReleaseDate?.let {
                                                    stringResource(R.string.upcoming_release_label, it)
                                                } ?: stringResource(R.string.upcoming_coming_soon)
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.NotificationsNone,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Text(
                                                        text = releaseLabel,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = Color.White.copy(alpha = 0.86f),
                                                    )
                                                }
                                            }

                                            if (item.overview.isNotBlank()) {
                                                Text(
                                                    text = item.overview,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = Color.White.copy(alpha = 0.84f),
                                                    maxLines = wideOverviewMaxLines,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(4.dp))

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (isUpcoming) {
                                                    Button(
                                                        onClick = onNotifyOrToggle,
                                                        shape = RoundedCornerShape(25.dp),
                                                        colors = if (isReminderSet) {
                                                            ButtonDefaults.buttonColors(
                                                                containerColor = Color.Black.copy(alpha = 0.65f),
                                                                contentColor = Color.White,
                                                            )
                                                        } else {
                                                            ButtonDefaults.buttonColors(
                                                                containerColor = MaterialTheme.colorScheme.primary,
                                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                                            )
                                                        },
                                                        border = if (isReminderSet) {
                                                            BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary)
                                                        } else null,
                                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                                        modifier = Modifier
                                                            .height(50.dp)
                                                            .netflikInteractiveFocus(shape = RoundedCornerShape(25.dp))
                                                            .testTag("detail_notify_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isReminderSet) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                                            contentDescription = null,
                                                            tint = if (isReminderSet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(19.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = stringResource(if (isReminderSet) R.string.action_notified else R.string.action_notify_me),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                } else {
                                                    Button(
                                                        onClick = onPlayMain,
                                                        shape = RoundedCornerShape(25.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = MaterialTheme.colorScheme.primary,
                                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                                                        modifier = Modifier
                                                            .height(50.dp)
                                                            .netflikInteractiveFocus(shape = RoundedCornerShape(25.dp))
                                                            .testTag("detail_watch_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(22.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = stringResource(R.string.action_play),
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = { onToggleSave(item) },
                                                    shape = RoundedCornerShape(25.dp),
                                                    border = BorderStroke(
                                                        1.25.dp,
                                                        if (isSaved) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.55f),
                                                    ),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = if (isSaved) {
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                                        } else {
                                                            Color.Black.copy(alpha = 0.36f)
                                                        },
                                                        contentColor = Color.White,
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                                    modifier = Modifier
                                                        .height(50.dp)
                                                        .netflikInteractiveFocus(shape = RoundedCornerShape(25.dp))
                                                        .testTag("detail_save_button"),
                                                ) {
                                                    Icon(
                                                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                                        contentDescription = null,
                                                        tint = if (isSaved) MaterialTheme.colorScheme.primary else Color.White,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = stringResource(if (isSaved) R.string.action_saved else R.string.action_save),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        color = if (isSaved) MaterialTheme.colorScheme.primary else Color.White,
                                                    )
                                                }

                                                if (!isUpcoming) {
                                                    DetailDownloadIconButton(
                                                        matchingDownload = matchingDownload,
                                                        isResolving = isResolvingDownload,
                                                        onDownloadClick = {
                                                            triggerDownload(
                                                                targetItem = item,
                                                                imdbId = detail.imdbId,
                                                                season = targetSeason,
                                                                episode = targetEpisode,
                                                            )
                                                        },
                                                        onCancelClick = { id -> onCancelDownload(id) },
                                                        onPlayOfflineClick = { entry -> onPlayOffline(entry) },
                                                    )
                                                }
                                            }

                                            DetailDownloadProgressStrip(
                                                matchingDownload = matchingDownload,
                                                isResolving = isResolvingDownload,
                                                resolvingStatus = resolvingStatus,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                if (!isWideScreen) {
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

                        // Action row: Play (or Notify Me if upcoming) + My list + Download button
                        val isUpcoming = detail.isUpcoming
                        val isReminderSet = remember(item.uniqueKey, reminderStateTick) {
                            ReleaseReminderStore.isScheduled(context, item.uniqueKey)
                        }
                        val targetSeason = if (item.isMovie) null else state.selectedSeason
                        val targetEpisode = if (item.isMovie) null else (state.episodes.firstOrNull()?.episodeNumber ?: 1)
                        val matchingDownload = remember(downloads, item.id, item.mediaType, targetSeason, targetEpisode) {
                            downloads.firstOrNull { d ->
                                d.tmdbId == item.id.toString() &&
                                    d.mediaType == item.mediaType &&
                                    d.season == targetSeason &&
                                    d.episode == targetEpisode
                            }
                        }

                        if (isUpcoming) {
                            val releaseLabel = item.formattedReleaseDate?.let {
                                stringResource(R.string.upcoming_release_label, it)
                            } ?: stringResource(R.string.upcoming_coming_soon)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = releaseLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isUpcoming) {
                                Button(
                                    onClick = {
                                        if (isReminderSet) {
                                            ReleaseReminderStore.remove(context, item.uniqueKey)
                                            reminderStateTick++
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.upcoming_reminder_removed),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            pendingReleaseReminderItem = item
                                            releasePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            val triggerMs = ReleaseReminderStore.schedule(context, item)
                                            reminderStateTick++
                                            val msg = if (triggerMs > 0L && !item.formattedReleaseDate.isNullOrBlank()) {
                                                context.getString(R.string.upcoming_reminder_set_dated, item.formattedReleaseDate)
                                            } else {
                                                context.getString(R.string.upcoming_reminder_set_tbd)
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(25.dp),
                                    colors = if (isReminderSet) {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onBackground,
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    },
                                    border = if (isReminderSet) {
                                        BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary)
                                    } else null,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .height(50.dp)
                                        .testTag("detail_notify_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isReminderSet) {
                                            Icons.Rounded.NotificationsActive
                                        } else {
                                            Icons.Rounded.NotificationsNone
                                        },
                                        contentDescription = null,
                                        tint = if (isReminderSet) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        },
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (isReminderSet) R.string.action_notified else R.string.action_notify_me
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            } else {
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
                                        .weight(1.2f)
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
                            }

                            OutlinedButton(
                                onClick = { onToggleSave(item) },
                                shape = RoundedCornerShape(25.dp),
                                border = BorderStroke(
                                    1.25.dp,
                                    if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSaved) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        Color.Transparent
                                    },
                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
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
                                    maxLines = 1,
                                    color = if (isSaved) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                )
                            }

                            if (!isUpcoming) {
                                DetailDownloadIconButton(
                                    matchingDownload = matchingDownload,
                                    isResolving = isResolvingDownload,
                                    onDownloadClick = {
                                        triggerDownload(
                                            targetItem = item,
                                            imdbId = detail.imdbId,
                                            season = targetSeason,
                                            episode = targetEpisode,
                                        )
                                    },
                                    onCancelClick = { id -> onCancelDownload(id) },
                                    onPlayOfflineClick = { entry -> onPlayOffline(entry) },
                                )
                            }
                        }

                        // Quiet, borderless progress line shown ONLY while resolving or actively downloading
                        DetailDownloadProgressStrip(
                            matchingDownload = matchingDownload,
                            isResolving = isResolvingDownload,
                            resolvingStatus = resolvingStatus,
                        )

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
                } else {
                    item(key = "wide_meta_spacer") {
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                // Official Trailers section — rendered ONLY when real TMDB trailers exist
                if (detail.trailers.isNotEmpty()) {
                    item(key = "detail_trailers") {
                        val openTrailer: (com.example.data.TrailerItem) -> Unit = { trailer ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trailer.youtubeUrl))
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, "Unable to open trailer.", Toast.LENGTH_SHORT).show()
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)) {
                                if (!isWideScreen) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        modifier = Modifier.padding(horizontal = sidePad),
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                                Text(
                                    text = if (detail.trailers.size == 1) "Trailer" else "Trailers",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = sidePad),
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                if (detail.trailers.size == 1) {
                                    val trailer = detail.trailers.first()
                                    DetailTrailerCard(
                                        trailer = trailer,
                                        onClick = { openTrailer(trailer) },
                                        modifier = Modifier
                                            .padding(horizontal = sidePad)
                                            .then(
                                                if (isWideScreen) {
                                                    Modifier.widthIn(max = 460.dp)
                                                } else {
                                                    Modifier.fillMaxWidth()
                                                }
                                            )
                                            .netflikInteractiveFocus(shape = RoundedCornerShape(12.dp))
                                            .testTag("detail_trailer_0"),
                                    )
                                } else {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = sidePad),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(detail.trailers, key = { idx, t -> "trailer_${idx}_${t.key}" }) { idx, trailer ->
                                            DetailTrailerCard(
                                                trailer = trailer,
                                                onClick = { openTrailer(trailer) },
                                                modifier = Modifier
                                                    .width(if (isWideScreen) 288.dp else 248.dp)
                                                    .netflikInteractiveFocus(shape = RoundedCornerShape(12.dp))
                                                    .testTag("detail_trailer_$idx"),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(22.dp))
                            }
                        }
                    }
                }

                // Real TMDB Cast row
                if (detail.cast.isNotEmpty()) {
                    item(key = "detail_cast") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = sidePad),
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.section_cast),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = sidePad),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = sidePad),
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
                    }
                }

                // You May Also Like grid with smooth shimmer while loading
                if (state.isLoadingRecommendations || state.recommendations.isNotEmpty()) {
                    item(key = "detail_recs") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)) {
                                Text(
                                    text = stringResource(R.string.section_more_like_this),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = sidePad),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                if (state.isLoadingRecommendations && state.recommendations.isEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .padding(horizontal = sidePad)
                                            .testTag("recommendations_shimmer"),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        repeat(if (recCols >= 6) 1 else 2) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                repeat(recCols) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(if (isWideScreen) 124.dp else 104.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .shimmerEffect(),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.padding(horizontal = sidePad),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                val visibleRecs = state.recommendations.take(if (recCols == 4) 8 else 6)
                                visibleRecs.chunked(recCols).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { rec ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(if (isWideScreen) 124.dp else 104.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .netflikInteractiveFocus(shape = RoundedCornerShape(10.dp))
                                                    .clickable { onRecommendationClick(rec) }
                                                    .testTag("rec_card_${rec.uniqueKey}"),
                                            ) {
                                                val recPrimary = rec.backdropUrl ?: rec.posterUrl
                                                val recFallback = rec.posterUrl?.takeIf { it != recPrimary }
                                                var recUrl by remember(rec.uniqueKey, recPrimary) { mutableStateOf(recPrimary) }
                                                var recLoading by remember(rec.uniqueKey, recPrimary) { mutableStateOf(!recPrimary.isNullOrBlank()) }
                                                var recFailed by remember(rec.uniqueKey, recPrimary) { mutableStateOf(recPrimary.isNullOrBlank()) }
                                                if (!recUrl.isNullOrBlank() && !recFailed) {
                                                    if (recLoading) {
                                                        DelayedNetflikPlaceholder(
                                                            modifier = Modifier.fillMaxSize(),
                                                            logoFraction = 0.30f,
                                                        )
                                                    }
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context)
                                                            .data(recUrl)
                                                            .crossfade(true)
                                                            .build(),
                                                        contentDescription = rec.title,
                                                        contentScale = ContentScale.Crop,
                                                        onLoading = { recLoading = true },
                                                        onSuccess = { recLoading = false },
                                                        onError = {
                                                            if (recUrl != recFallback && !recFallback.isNullOrBlank()) {
                                                                recUrl = recFallback
                                                                recLoading = true
                                                            } else {
                                                                recLoading = false
                                                                recFailed = true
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
                                                    heightDp = 12,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(5.dp),
                                                )
                                            }
                                        }
                                        repeat(recCols - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                    }
                                }
                                Spacer(modifier = Modifier.height(24.dp))
                            }
                        }
                    }
                }

                // Episodes section for TV series
                if (!item.isMovie && detail.seasons.isNotEmpty()) {
                    item(key = "episodes_header") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Column(modifier = Modifier.fillMaxWidth().widthIn(max = contentMaxWidth)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePad),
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
                                        .minimumInteractiveComponentSize()
                                        .netflikInteractiveFocus(shape = RoundedCornerShape(18.dp))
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
                        }
                    }

                    if (state.isLoadingEpisodes) {
                        items(4, key = { "ep_skel_$it" }) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = contentMaxWidth)
                                    .padding(horizontal = sidePad, vertical = 10.dp),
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
                        }
                    } else {
                        items(state.episodes, key = { "ep_${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                            val epDownload = downloads.firstOrNull { d ->
                                d.tmdbId == item.id.toString() &&
                                    d.mediaType == item.mediaType &&
                                    d.season == ep.seasonNumber &&
                                    d.episode == ep.episodeNumber
                            }
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                EpisodeRowItem(
                                    episode = ep,
                                    fallbackThumbUrl = item.backdropUrl ?: item.posterUrl,
                                    downloadEntry = epDownload,
                                    horizontalPadding = sidePad,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = contentMaxWidth),
                                    onClick = {
                                        onPlayClick(
                                            item,
                                            ep.seasonNumber,
                                            ep.episodeNumber,
                                            detail.imdbId,
                                            episodeCount,
                                        )
                                    },
                                    onDownloadClick = {
                                        if (epDownload?.status == DownloadStatus.COMPLETED) {
                                            onPlayOffline(epDownload)
                                        } else if (epDownload?.status == DownloadStatus.DOWNLOADING) {
                                            onCancelDownload(epDownload.id)
                                        } else {
                                            triggerDownload(
                                                targetItem = item,
                                                imdbId = detail.imdbId,
                                                season = ep.seasonNumber,
                                                episode = ep.episodeNumber,
                                            )
                                        }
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

    // Quality picker sheet — ONLY shown when real HLS master playlist has >= 2 variants
    val qualityStream = pendingQualityStream
    val qualityTarget = pendingDownloadTarget
    if (qualityStream != null && qualityTarget != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pendingQualityStream = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                Text(
                    text = stringResource(R.string.download_quality_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.download_quality_subtitle)} (${qualityStream.sourceLabel})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                qualityStream.qualities.forEachIndexed { idx, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.01f, scaleOnHover = 1.0f)
                            .clickable {
                                pendingQualityStream = null
                                startServiceDownload(
                                    resolved = qualityStream,
                                    targetItem = qualityTarget.first,
                                    season = qualityTarget.second,
                                    episode = qualityTarget.third,
                                    chosenVariant = option,
                                )
                            }
                            .padding(vertical = 14.dp, horizontal = 4.dp)
                            .testTag("quality_option_${option.label}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (option.detail.isNotBlank()) {
                                Text(
                                    text = option.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (idx < qualityStream.qualities.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            thickness = 0.5.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailDownloadIconButton(
    matchingDownload: DownloadEntry?,
    isResolving: Boolean,
    onDownloadClick: () -> Unit,
    onCancelClick: (String) -> Unit,
    onPlayOfflineClick: (DownloadEntry) -> Unit,
) {
    val status = matchingDownload?.status
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val clickAction: () -> Unit = when {
        isResolving -> ({})
        status == DownloadStatus.DOWNLOADING && matchingDownload != null -> ({ onCancelClick(matchingDownload.id) })
        status == DownloadStatus.COMPLETED && matchingDownload != null -> ({ onPlayOfflineClick(matchingDownload) })
        else -> onDownloadClick
    }
    val cdText = when {
        isResolving -> stringResource(R.string.download_preparing)
        status == DownloadStatus.DOWNLOADING -> stringResource(R.string.action_cancel_download)
        status == DownloadStatus.COMPLETED -> stringResource(R.string.action_downloaded_play)
        status == DownloadStatus.ERROR -> stringResource(R.string.action_retry_download)
        else -> stringResource(R.string.action_download)
    }
    val tag = when {
        isResolving -> "detail_download_resolving"
        status == DownloadStatus.DOWNLOADING -> "detail_download_cancel"
        status == DownloadStatus.COMPLETED -> "detail_download_play_offline"
        else -> "detail_download_button"
    }

    Surface(
        onClick = clickAction,
        enabled = !isResolving,
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier
            .size(50.dp)
            .netflikInteractiveFocus(shape = CircleShape)
            .testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                isResolving -> {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                status == DownloadStatus.DOWNLOADING && matchingDownload != null -> {
                    CircularProgressIndicator(
                        progress = { (matchingDownload.progress / 100f).coerceIn(0.06f, 1f) },
                        strokeWidth = 2.4.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(34.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = cdText,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(16.dp),
                    )
                }
                status == DownloadStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = cdText,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                status == DownloadStatus.ERROR -> {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = cdText,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = cdText,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailDownloadProgressStrip(
    matchingDownload: DownloadEntry?,
    isResolving: Boolean,
    resolvingStatus: String,
) {
    when {
        isResolving -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = resolvingStatus.ifBlank { stringResource(R.string.download_preparing) },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
            }
        }
        matchingDownload?.status == DownloadStatus.DOWNLOADING -> {
            val meta = listOfNotNull(
                "${matchingDownload.progress}%",
                matchingDownload.speed.takeIf { it.isNotBlank() },
                matchingDownload.eta.takeIf { it.isNotBlank() },
            ).joinToString("  •  ")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag("detail_download_progress_card"),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { (matchingDownload.progress / 100f).coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp)),
                )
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
            .displayCutoutPadding()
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
                modifier = Modifier
                    .netflikInteractiveFocus(shape = CircleShape)
                    .testTag("detail_back_button"),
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
                modifier = Modifier
                    .netflikInteractiveFocus(shape = CircleShape)
                    .testTag("detail_share_button"),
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
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(12.dp),
                scaleOnFocus = 1.04f,
                scaleOnHover = 1.015f,
            )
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
            if (!member.profileUrl.isNullOrBlank()) {
                val context = LocalContext.current
                var castLoading by remember(member.profileUrl) { mutableStateOf(true) }
                var castFailed by remember(member.profileUrl) { mutableStateOf(false) }
                if (castLoading) {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoFraction = 0.34f,
                    )
                }
                if (!castFailed) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(member.profileUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = member.name,
                        contentScale = ContentScale.Crop,
                        onLoading = { castLoading = true },
                        onSuccess = { castLoading = false },
                        onError = {
                            castLoading = false
                            castFailed = true
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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
    fallbackThumbUrl: String? = null,
    downloadEntry: DownloadEntry? = null,
    horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit,
    onDownloadClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val primaryThumb = episode.stillUrl ?: fallbackThumbUrl
    val secondaryThumb = fallbackThumbUrl?.takeIf { it != primaryThumb }
    var activeThumb by remember(episode.seasonNumber, episode.episodeNumber, primaryThumb, secondaryThumb) {
        mutableStateOf(primaryThumb)
    }
    var thumbFailed by remember(episode.seasonNumber, episode.episodeNumber, primaryThumb, secondaryThumb) {
        mutableStateOf(primaryThumb.isNullOrBlank())
    }

    Column(
        modifier = modifier
            .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.015f, scaleOnHover = 1.005f)
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding)
            .testTag("episode_card_${episode.seasonNumber}_${episode.episodeNumber}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(118.dp)
                    .height(66.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                var thumbLoading by remember(episode.seasonNumber, episode.episodeNumber, primaryThumb, secondaryThumb) {
                    mutableStateOf(!primaryThumb.isNullOrBlank())
                }
                if (!activeThumb.isNullOrBlank() && !thumbFailed) {
                    if (thumbLoading) {
                        DelayedNetflikPlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            logoFraction = 0.32f,
                        )
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(activeThumb)
                            .crossfade(true)
                            .build(),
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        onLoading = { thumbLoading = true },
                        onSuccess = { thumbLoading = false },
                        onError = {
                            if (activeThumb != secondaryThumb && !secondaryThumb.isNullOrBlank()) {
                                activeThumb = secondaryThumb
                                thumbLoading = true
                            } else {
                                thumbLoading = false
                                thumbFailed = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    NetflikImagePlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        animated = false,
                        logoFraction = 0.34f,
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
                val epMeta = when {
                    downloadEntry?.status == DownloadStatus.DOWNLOADING ->
                        listOfNotNull(
                            "${downloadEntry.progress}%",
                            downloadEntry.eta.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                    downloadEntry?.status == DownloadStatus.COMPLETED ->
                        listOfNotNull("Offline", downloadEntry.size.takeIf { it.isNotBlank() }).joinToString(" · ")
                    episode.runtime != null -> "${episode.runtime}m"
                    else -> null
                }
                if (epMeta != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = epMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (downloadEntry?.status == DownloadStatus.COMPLETED) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            IconButton(
                onClick = onDownloadClick,
                modifier = Modifier
                    .netflikInteractiveFocus(shape = CircleShape)
                    .testTag("episode_download_${episode.seasonNumber}_${episode.episodeNumber}"),
            ) {
                when (downloadEntry?.status) {
                    DownloadStatus.DOWNLOADING -> {
                        CircularProgressIndicator(
                            progress = { (downloadEntry.progress / 100f).coerceIn(0.08f, 1f) },
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DownloadStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.action_downloaded_play),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.action_download),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}

@Composable
private fun DetailTrailerCard(
    trailer: com.example.data.TrailerItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(trailer.thumbnailUrl)
                    .crossfade(200)
                    .build(),
                contentDescription = trailer.name,
                contentScale = ContentScale.Crop,
                loading = {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoFraction = 0.28f,
                    )
                },
                error = {
                    NetflikImagePlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        animated = false,
                        logoFraction = 0.28f,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.26f)),
            )
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play trailer",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            if (trailer.type.equals("Teaser", ignoreCase = true)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.74f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "TEASER",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = trailer.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

