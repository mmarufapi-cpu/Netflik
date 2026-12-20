package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.data.MediaItem
import com.example.player.EmbedPlayerScreen
import com.example.player.PlayerSource
import com.example.player.StreamSources
import com.example.ui.components.NetflikWordmark
import com.example.ui.theme.NetflikGold
import kotlinx.coroutines.delay

const val AUTO_SOURCE_ID = "auto"

data class PlayerLaunchArgs(
    val item: MediaItem,
    val season: Int = 1,
    val episode: Int = 1,
    val imdbId: String? = null,
    val totalEpisodesInSeason: Int = 1,
    val initialSourceId: String = AUTO_SOURCE_ID,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerRoute(
    args: PlayerLaunchArgs,
    isSaved: Boolean,
    onBack: () -> Unit,
    onToggleSave: (MediaItem) -> Unit,
    onSourceChanged: (String) -> Unit,
    onEpisodeChanged: (Int, Int, String) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isDeviceLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val usableSources = remember(args.item.isMovie, args.imdbId) {
        StreamSources.sources.filter { src ->
            isSourceUsable(src.id, args.item.isMovie, args.imdbId)
        }.ifEmpty { listOf(StreamSources.sources.first()) }
    }

    var selectedMode by remember(args.item.uniqueKey) {
        mutableStateOf(
            when {
                args.initialSourceId == AUTO_SOURCE_ID -> AUTO_SOURCE_ID
                isSourceUsable(args.initialSourceId, args.item.isMovie, args.imdbId) -> args.initialSourceId
                else -> AUTO_SOURCE_ID
            }
        )
    }

    var autoSourceIndex by remember(args.item.uniqueKey, args.season, args.episode) {
        mutableIntStateOf(0)
    }
    var reloadKey by remember { mutableIntStateOf(0) }
    var seekCounter by remember { mutableIntStateOf(0) }
    var seekDelta by remember { mutableIntStateOf(0) }
    var autoSwitchNotice by remember { mutableStateOf<String?>(null) }

    var currentEpisode by remember(args.item.uniqueKey, args.season, args.episode) {
        mutableIntStateOf(args.episode)
    }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageReady by remember { mutableStateOf(false) }
    var showSlowHint by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var overlayControlsVisible by remember { mutableStateOf(true) }
    var controlsToggleTick by remember { mutableIntStateOf(0) }

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val inFullscreenMode = isDeviceLandscape || isLandscapeFullscreen || customView != null
    val isAutoMode = selectedMode == AUTO_SOURCE_ID

    val activeSource = remember(selectedMode, autoSourceIndex, usableSources) {
        if (isAutoMode) {
            usableSources.getOrElse(autoSourceIndex.coerceIn(0, usableSources.lastIndex)) {
                usableSources.first()
            }
        } else {
            StreamSources.sources.find { it.id == selectedMode } ?: usableSources.first()
        }
    }

    fun dismissCustomViewIfAny() {
        if (customView != null) {
            runCatching { customViewCallback?.onCustomViewHidden() }
            customView = null
            customViewCallback = null
        }
    }

    fun triggerSeek(deltaSeconds: Int) {
        seekDelta = deltaSeconds
        seekCounter += 1
        controlsToggleTick += 1
    }

    fun advanceAutoSource(reason: String? = null) {
        if (!isAutoMode || usableSources.size <= 1) return
        val nextIndex = autoSourceIndex + 1
        if (nextIndex < usableSources.size) {
            dismissCustomViewIfAny()
            autoSourceIndex = nextIndex
            loadProgress = 0
            isPageReady = false
            showSlowHint = false
            val nextLabel = usableSources[nextIndex].label
            autoSwitchNotice = if (reason != null) {
                "Switching to $nextLabel ($reason)"
            } else {
                "Switching to $nextLabel…"
            }
        }
    }

    fun switchToMode(modeId: String) {
        dismissCustomViewIfAny()
        selectedMode = modeId
        if (modeId == AUTO_SOURCE_ID) {
            autoSourceIndex = 0
        }
        loadProgress = 0
        isPageReady = false
        showSlowHint = false
        autoSwitchNotice = null
        onSourceChanged(modeId)
        showSourceSheet = false
    }

    // Auto-clear transient switch notice
    LaunchedEffect(autoSwitchNotice) {
        if (autoSwitchNotice != null) {
            delay(2800)
            autoSwitchNotice = null
        }
    }

    // Auto-hide fullscreen overlay controls after 3.8s so the video stays clean
    LaunchedEffect(inFullscreenMode, overlayControlsVisible, controlsToggleTick, showSourceSheet) {
        if (inFullscreenMode && overlayControlsVisible && !showSourceSheet) {
            delay(3800)
            overlayControlsVisible = false
        }
    }

    // Reset overlay visible when entering fullscreen
    LaunchedEffect(inFullscreenMode) {
        if (inFullscreenMode) {
            overlayControlsVisible = true
            controlsToggleTick += 1
        }
    }

    val embedUrl = remember(activeSource.id, args.item.id, args.item.isMovie, args.season, currentEpisode, args.imdbId) {
        val targetId = when (activeSource.idType) {
            "imdb" -> args.imdbId
            "kinopoisk" -> null
            else -> args.item.id.toString()
        }
        if (targetId.isNullOrBlank()) null else {
            StreamSources.getEmbedUrl(
                sourceId = activeSource.id,
                isMovie = args.item.isMovie,
                id = targetId,
                season = args.season,
                episode = currentEpisode,
            )
        }
    }

    // Show a gentle optional "Try next source" pill if stuck loading after 12s — NEVER jumps away on its own!
    LaunchedEffect(embedUrl, reloadKey, isPageReady) {
        showSlowHint = false
        if (!isPageReady && embedUrl != null) {
            delay(12000)
            if (!isPageReady) {
                showSlowHint = true
            }
        }
    }

    fun setImmersive(enabled: Boolean) {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(inFullscreenMode) {
        setImmersive(inFullscreenMode)
        onDispose {}
    }

    DisposableEffect(isLandscapeFullscreen) {
        if (isLandscapeFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            dismissCustomViewIfAny()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            setImmersive(false)
        }
    }

    BackHandler {
        when {
            customView != null -> {
                dismissCustomViewIfAny()
                isLandscapeFullscreen = false
            }
            isLandscapeFullscreen -> isLandscapeFullscreen = false
            else -> onBack()
        }
    }

    val sourceDisplayText = if (isAutoMode) {
        "Auto · ${activeSource.label}"
    } else {
        activeSource.label
    }

    val isBuffering = embedUrl != null && !isPageReady && loadProgress < 100

    // Passive non-consuming tap observer: lets EVERY tap reach the WebView player while toggling our overlay controls!
    val passiveTapToggleModifier = if (inFullscreenMode) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                overlayControlsVisible = !overlayControlsVisible
                controlsToggleTick += 1
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .then(passiveTapToggleModifier),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clean minimal top bar matching Strm.dc.html
            androidx.compose.animation.AnimatedVisibility(visible = !inFullscreenMode) {
                Surface(
                    color = Color.Black,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("player_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = Color.White,
                            )
                        }

                        NetflikWordmark(heightDp = 22, onDarkSurface = true)
                    }
                }
            }

            if (loadProgress in 1..99 && !inFullscreenMode) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Black,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }

            // Fixed 16:9 widescreen aspect ratio in portrait; full-screen in landscape/fullscreen
            Box(
                modifier = Modifier
                    .then(
                        if (inFullscreenMode) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                        }
                    )
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (embedUrl != null) {
                    EmbedPlayerScreen(
                        embedUrl = embedUrl,
                        reloadKey = reloadKey,
                        seekSignal = seekCounter to seekDelta,
                        onAdBlocked = {},
                        onProgressChanged = { p ->
                            loadProgress = p
                            if (p >= 98) isPageReady = true
                        },
                        onPageReady = {
                            isPageReady = true
                            showSlowHint = false
                        },
                        onShowCustomView = { viewToShow, callback ->
                            customView = viewToShow
                            customViewCallback = callback
                            isLandscapeFullscreen = true
                        },
                        onHideCustomView = {
                            customView = null
                            customViewCallback = null
                            isLandscapeFullscreen = false
                        },
                        onLoadError = {
                            // Only auto-switch on actual main-frame errors (never mid-watch timeouts)
                            if (isAutoMode) {
                                advanceAutoSource("unavailable")
                            }
                        },
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = "${activeSource.label} is unavailable for this title.",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        Text(
                            text = when (activeSource.idType) {
                                "imdb" -> stringResource(R.string.source_needs_imdb)
                                "kinopoisk" -> stringResource(R.string.source_needs_kp)
                                else -> stringResource(R.string.source_unavailable_tv)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB5B5B5),
                        )
                        TextButton(onClick = { showSourceSheet = true }) {
                            Text("Choose another source", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                // Sleek spinning arc shown ONLY while the stream is loading / stuck buffering
                androidx.compose.animation.AnimatedVisibility(
                    visible = isBuffering,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier.size(62.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = Color.White.copy(alpha = 0.22f),
                                strokeWidth = 3.5.dp,
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }

                // Subtle notice when Auto switches on error OR optional slow-load button (never interrupts playback)
                androidx.compose.animation.AnimatedVisibility(
                    visible = autoSwitchNotice != null || showSlowHint,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    if (autoSwitchNotice != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        ) {
                            Text(
                                text = autoSwitchNotice.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    } else if (showSlowHint) {
                        Surface(
                            onClick = { showSourceSheet = true },
                            shape = RoundedCornerShape(18.dp),
                            color = Color.Black.copy(alpha = 0.80f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        ) {
                            Text(
                                text = "Taking long? Tap to switch source",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            // Compact quick-control strip right below the 16:9 video (-10s, Reload, +10s, Fullscreen)
            if (!inFullscreenMode) {
                Surface(
                    color = Color(0xFF1A1A1D),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickPlayerControlPill(
                            icon = Icons.Rounded.Replay10,
                            label = "-10s",
                            onClick = { triggerSeek(-10) },
                            testTag = "player_seek_back_10",
                        )
                        QuickPlayerControlPill(
                            icon = Icons.Rounded.Refresh,
                            label = "Reload",
                            onClick = {
                                loadProgress = 0
                                isPageReady = false
                                showSlowHint = false
                                reloadKey += 1
                            },
                            testTag = "player_reload_button",
                        )
                        QuickPlayerControlPill(
                            icon = Icons.Rounded.Forward10,
                            label = "+10s",
                            onClick = { triggerSeek(10) },
                            testTag = "player_seek_fwd_10",
                        )
                        QuickPlayerControlPill(
                            icon = Icons.Rounded.Fullscreen,
                            label = "Full",
                            onClick = { isLandscapeFullscreen = true },
                            testTag = "player_fullscreen_button",
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            }

            // Bottom title/info/sources panel matching Strm.dc.html
            if (!inFullscreenMode) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = args.item.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val meta = listOfNotNull(
                                    args.item.year.takeIf { it.isNotEmpty() },
                                    if (args.item.isMovie) "Movie" else "Series",
                                    sourceDisplayText,
                                ).joinToString(" • ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (args.item.voteAverage > 0.0) {
                                    Spacer(modifier = Modifier.height(10.dp))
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
                                            text = args.item.formattedRating,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = "/10",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(
                                    onClick = { onToggleSave(args.item) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("player_save_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = stringResource(R.string.action_save),
                                            tint = if (isSaved) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { showSourceSheet = true },
                                    shape = RoundedCornerShape(26.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("open_sources_sheet_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.action_switch_source),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Now Playing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (args.item.isMovie) {
                                        "Movie • Full Feature"
                                    } else {
                                        "Season ${args.season} • Episode $currentEpisode"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }

                            if (!args.item.isMovie) {
                                Row {
                                    IconButton(
                                        onClick = {
                                            if (currentEpisode > 1) {
                                                dismissCustomViewIfAny()
                                                currentEpisode -= 1
                                                autoSourceIndex = 0
                                                loadProgress = 0
                                                isPageReady = false
                                                onEpisodeChanged(args.season, currentEpisode, selectedMode)
                                            }
                                        },
                                        enabled = currentEpisode > 1,
                                        modifier = Modifier.testTag("prev_episode_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.action_prev_episode),
                                            tint = if (currentEpisode > 1) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            },
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (currentEpisode < args.totalEpisodesInSeason) {
                                                dismissCustomViewIfAny()
                                                currentEpisode += 1
                                                autoSourceIndex = 0
                                                loadProgress = 0
                                                isPageReady = false
                                                onEpisodeChanged(args.season, currentEpisode, selectedMode)
                                            }
                                        },
                                        enabled = currentEpisode < args.totalEpisodesInSeason,
                                        modifier = Modifier.testTag("next_episode_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.action_next_episode),
                                            tint = if (currentEpisode < args.totalEpisodesInSeason) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        if (args.item.overview.isNotBlank()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = args.item.overview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Attached HTML5 fullscreen custom view
        if (customView != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { container ->
                    container.removeAllViews()
                    val viewToAttach = customView ?: return@AndroidView
                    (viewToAttach.parent as? ViewGroup)?.removeView(viewToAttach)
                    container.addView(
                        viewToAttach,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                },
            )
        }

        // Auto-hiding, tap-to-toggle landscape / fullscreen overlay controls (NEVER blocks taps on video!)
        AnimatedVisibility(
            visible = inFullscreenMode && overlayControlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .zIndex(10f)
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = {
                        when {
                            customView != null -> {
                                dismissCustomViewIfAny()
                                isLandscapeFullscreen = false
                            }
                            isLandscapeFullscreen -> isLandscapeFullscreen = false
                            else -> onBack()
                        }
                    },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.60f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("landscape_back_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { triggerSeek(-10) },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.60f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = "Back 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = { triggerSeek(10) },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.60f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Surface(
                        onClick = { showSourceSheet = true },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.64f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("landscape_sources_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = sourceDisplayText,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            dismissCustomViewIfAny()
                            isLandscapeFullscreen = false
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.60f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Sources Bottom Sheet matching Strm.dc.html
    if (showSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = "Sources",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Text(
                    text = "Auto-switches if a source fails",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = AUTO_SOURCE_ID) {
                        AutoSourceRow(
                            selected = isAutoMode,
                            activeLabel = activeSource.label,
                            onClick = { switchToMode(AUTO_SOURCE_ID) },
                        )
                    }
                    items(StreamSources.sources, key = { it.id }) { source ->
                        val usable = isSourceUsable(source.id, args.item.isMovie, args.imdbId)
                        val selected = !isAutoMode && source.id == selectedMode
                        NetflikSourceRow(
                            source = source,
                            isMovie = args.item.isMovie,
                            selected = selected,
                            usable = usable,
                            onClick = {
                                if (usable) {
                                    switchToMode(source.id)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPlayerControlPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

@Composable
private fun AutoSourceRow(
    selected: Boolean,
    activeLabel: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = BorderStroke(
            1.5.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_source_auto"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (selected) {
                            "Auto-switch on · Playing $activeLabel"
                        } else {
                            "Automatically switches if a source fails"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    )
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NetflikSourceRow(
    source: PlayerSource,
    isMovie: Boolean,
    selected: Boolean,
    usable: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = usable,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = BorderStroke(
            1.5.dp,
            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_source_${source.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = source.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (usable) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                )
                Text(
                    text = when {
                        !isMovie && source.movieOnly -> stringResource(R.string.source_unavailable_tv)
                        source.idType == "kinopoisk" -> stringResource(R.string.source_needs_kp)
                        source.idType == "imdb" && !usable -> stringResource(R.string.source_needs_imdb)
                        source.idType == "imdb" -> "IMDb ID · HD"
                        else -> "TMDB ID · HD"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    )
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

private fun isSourceUsable(sourceId: String, isMovie: Boolean, imdbId: String?): Boolean {
    val source = StreamSources.sources.find { it.id == sourceId } ?: return false
    if (!isMovie && source.movieOnly) return false
    return when (source.idType) {
        "imdb" -> !imdbId.isNullOrBlank()
        "kinopoisk" -> false
        else -> true
    }
}
