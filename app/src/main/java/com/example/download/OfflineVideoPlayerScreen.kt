package com.example.download

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.netflikInteractiveFocus
import com.example.ui.theme.DevicePerformance
import kotlinx.coroutines.delay
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun OfflineVideoPlayerScreen(
    entry: DownloadEntry,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isDeviceLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isCompactHandset = configuration.smallestScreenWidthDp < 600
    val lifecycleOwner = LocalLifecycleOwner.current

    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    var activeEntry by remember(entry.id) { mutableStateOf(entry) }
    val allDownloads by HlsMovieDownloader.downloads.collectAsStateWithLifecycle()
    val completedDownloads = remember(allDownloads, activeEntry.id) {
        allDownloads.filter { it.status == DownloadStatus.COMPLETED && !it.filePath.isNullOrBlank() }
    }
    val sameShowEpisodes = remember(completedDownloads, activeEntry.tmdbId, activeEntry.mediaType) {
        val showId = activeEntry.tmdbId
        if (!showId.isNullOrBlank() && activeEntry.mediaType.equals("tv", true)) {
            completedDownloads
                .filter { it.tmdbId == showId && it.mediaType.equals("tv", true) }
                .sortedWith(compareBy<DownloadEntry>({ it.season ?: 0 }, { it.episode ?: 0 }, { it.name }))
        } else {
            emptyList()
        }
    }
    val isSeriesEpisode = activeEntry.season != null && activeEntry.episode != null
    val activeEpisodeIndex = remember(sameShowEpisodes, activeEntry.id) {
        sameShowEpisodes.indexOfFirst { it.id == activeEntry.id }
    }
    val queueItems = remember(sameShowEpisodes, completedDownloads, activeEntry.id) {
        if (sameShowEpisodes.size > 1) {
            sameShowEpisodes
        } else {
            completedDownloads.filter { it.id != activeEntry.id }
        }
    }
    val existingSubtitles = remember(activeEntry.subtitlePaths) {
        activeEntry.subtitlePaths.filter { File(it.path).exists() }
    }

    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var controlsToggleTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorText by remember(activeEntry.id) { mutableStateOf<String?>(null) }
    var currentPos by remember(activeEntry.id) { mutableLongStateOf(0L) }
    var duration by remember(activeEntry.id) { mutableLongStateOf(0L) }
    var videoResolutionLabel by remember(activeEntry.id) { mutableStateOf<String?>(null) }
    var tracksVersion by remember(activeEntry.id) { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var selectedSubtitlePath by remember(activeEntry.id) {
        mutableStateOf(existingSubtitles.firstOrNull()?.path)
    }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    val inFullscreenMode = isDeviceLandscape || isLandscapeFullscreen
    val anySheetOpen = showSpeedSheet || showSubtitleSheet || showQueueSheet
    val missingFileMsg = stringResource(R.string.offline_file_missing)
    val playErrorMsg = stringResource(R.string.offline_play_error)

    val exoPlayer = remember(activeEntry.id, activeEntry.filePath) {
        val isLowEnd = DevicePerformance.isLowEndDevice(context)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ if (isLowEnd) 6_000 else 10_000,
                /* maxBufferMs = */ if (isLowEnd) 18_000 else 30_000,
                /* bufferForPlaybackMs = */ if (isLowEnd) 1_000 else 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ if (isLowEnd) 2_000 else 2_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                val filePath = activeEntry.filePath
                if (filePath.isNullOrBlank() || !File(filePath).exists()) {
                    errorText = missingFileMsg
                    isBuffering = false
                } else {
                    val subConfigs = activeEntry.subtitlePaths.mapNotNull { sp ->
                        val subFile = File(sp.path)
                        if (!subFile.exists()) return@mapNotNull null
                        val mime = when {
                            sp.path.endsWith(".srt", true) -> MimeTypes.APPLICATION_SUBRIP
                            sp.path.endsWith(".ass", true) || sp.path.endsWith(".ssa", true) -> MimeTypes.TEXT_SSA
                            else -> MimeTypes.TEXT_VTT
                        }
                        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subFile))
                            .setId(sp.path)
                            .setMimeType(mime)
                            .setLanguage(sp.lang)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    }
                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.fromFile(File(filePath)))
                        .setSubtitleConfigurations(subConfigs)
                        .build()
                    setMediaItem(mediaItem)
                    setPlaybackSpeed(playbackSpeed)
                    prepare()
                    playWhenReady = true
                }
            }
    }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(exoPlayer, selectedSubtitlePath, tracksVersion) {
        val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
        if (selectedSubtitlePath == null) {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val matchingGroup = exoPlayer.currentTracks.groups.firstOrNull { group ->
                group.type == C.TRACK_TYPE_TEXT &&
                    (0 until group.length).any { i ->
                        group.getTrackFormat(i).id == selectedSubtitlePath
                    }
            }
            if (matchingGroup != null) {
                val trackIndex = (0 until matchingGroup.length).first { i ->
                    matchingGroup.getTrackFormat(i).id == selectedSubtitlePath
                }
                paramsBuilder.setOverrideForType(
                    TrackSelectionOverride(matchingGroup.mediaTrackGroup, trackIndex),
                )
            }
        }
        exoPlayer.trackSelectionParameters = paramsBuilder.build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                tracksVersion += 1
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val h = videoSize.height
                    videoResolutionLabel = when {
                        h >= 2100 -> "4K"
                        h >= 1000 -> "1080p"
                        h >= 700 -> "720p"
                        h >= 460 -> "480p"
                        else -> "${h}p"
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = error.localizedMessage ?: playErrorMsg
                isBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleResumed = false
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

    DisposableEffect(isLandscapeFullscreen, isCompactHandset) {
        if (isLandscapeFullscreen && isCompactHandset) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            setImmersive(false)
        }
    }

    BackHandler {
        if (isLandscapeFullscreen) {
            isLandscapeFullscreen = false
        } else {
            onBack()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, isLifecycleResumed) {
        currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val initialDur = exoPlayer.duration
        if (initialDur > 0) duration = initialDur
        if (!isPlaying || !isLifecycleResumed) return@LaunchedEffect
        while (true) {
            currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0) duration = d
            delay(500L)
        }
    }

    LaunchedEffect(showControls, controlsToggleTick, isPlaying, anySheetOpen) {
        if (showControls && isPlaying && !anySheetOpen) {
            delay(3500L)
            if (!anySheetOpen) showControls = false
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun selectDownload(next: DownloadEntry) {
        if (next.id == activeEntry.id) return
        activeEntry = next
        showControls = true
        controlsToggleTick += 1
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || anySheetOpen) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar, Key.MediaPlayPause -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        showControls = true
                        controlsToggleTick += 1
                        true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        showControls = true
                        controlsToggleTick += 1
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        val target = exoPlayer.currentPosition + 10_000L
                        exoPlayer.seekTo(if (duration > 0) target.coerceAtMost(duration) else target)
                        showControls = true
                        controlsToggleTick += 1
                        true
                    }
                    Key.F -> {
                        if (!isDeviceLandscape || isLandscapeFullscreen) {
                            isLandscapeFullscreen = !isLandscapeFullscreen
                            showControls = true
                            controlsToggleTick += 1
                            true
                        } else {
                            false
                        }
                    }
                    Key.Q -> {
                        if (queueItems.isNotEmpty()) {
                            showControls = true
                            controlsToggleTick += 1
                            showQueueSheet = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.S -> {
                        showControls = true
                        controlsToggleTick += 1
                        showSpeedSheet = true
                        true
                    }
                    Key.C -> {
                        if (existingSubtitles.isNotEmpty()) {
                            showControls = true
                            controlsToggleTick += 1
                            showSubtitleSheet = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!showControls) {
                            showControls = true
                            controlsToggleTick += 1
                            true
                        } else false
                    }
                    Key.Enter, Key.DirectionCenter -> {
                        if (!showControls) {
                            showControls = true
                            controlsToggleTick += 1
                            true
                        } else false
                    }
                    Key.Escape -> {
                        if (isLandscapeFullscreen) isLandscapeFullscreen = false else onBack()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Matching online player portrait top header bar
            AnimatedVisibility(visible = !inFullscreenMode) {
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
                            modifier = Modifier.testTag("offline_player_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = Color.White,
                            )
                        }

                        NetflikWordmark(heightDp = 22, onDarkSurface = true)

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = { isLandscapeFullscreen = true },
                            modifier = Modifier.testTag("offline_player_fullscreen"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = stringResource(R.string.action_enter_fullscreen),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            // Video viewport: 16:9 in portrait (exact match with online player), full-bleed in fullscreen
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
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        showControls = !showControls
                        controlsToggleTick += 1
                    },
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { playerView ->
                        if (playerView.player !== exoPlayer) {
                            playerView.player = exoPlayer
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Matching online player circular buffering badge
                androidx.compose.animation.AnimatedVisibility(
                    visible = isBuffering && errorText == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.50f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.68f),
                            modifier = Modifier.size(64.dp),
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
                }

                if (errorText != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = stringResource(R.string.action_back),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                // Player overlay controls
                androidx.compose.animation.AnimatedVisibility(
                    visible = showControls && errorText == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = if (inFullscreenMode) 0.70f else 0.28f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.80f),
                                    )
                                )
                            ),
                    ) {
                        // Fullscreen floating top controls with ALL mobile options (Back, Speed, CC, Prev/Next Ep, Queue, Exit)
                        if (inFullscreenMode) {
                            val canExitFullscreen = isLandscapeFullscreen
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .displayCutoutPadding()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        onClick = {
                                            if (isLandscapeFullscreen) isLandscapeFullscreen = false else onBack()
                                        },
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.62f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .netflikInteractiveFocus(shape = CircleShape)
                                            .testTag("offline_landscape_back"),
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

                                    Surface(
                                        onClick = {
                                            controlsToggleTick += 1
                                            showSpeedSheet = true
                                        },
                                        shape = RoundedCornerShape(24.dp),
                                        color = Color.Black.copy(alpha = 0.64f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                            .testTag("offline_landscape_speed"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Speed,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = formatSpeedLabel(playbackSpeed),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                maxLines = 1,
                                            )
                                        }
                                    }

                                    if (existingSubtitles.isNotEmpty()) {
                                        Surface(
                                            onClick = {
                                                controlsToggleTick += 1
                                                showSubtitleSheet = true
                                            },
                                            shape = RoundedCornerShape(24.dp),
                                            color = Color.Black.copy(alpha = 0.64f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                                .testTag("offline_landscape_cc"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ClosedCaption,
                                                    contentDescription = stringResource(R.string.offline_subtitles_title),
                                                    tint = if (selectedSubtitlePath != null) MaterialTheme.colorScheme.primary else Color.White,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = "CC",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    if (sameShowEpisodes.size > 1 && activeEpisodeIndex >= 0) {
                                        val hasPrev = activeEpisodeIndex > 0
                                        val hasNext = activeEpisodeIndex < sameShowEpisodes.lastIndex
                                        Surface(
                                            onClick = { if (hasPrev) selectDownload(sameShowEpisodes[activeEpisodeIndex - 1]) },
                                            enabled = hasPrev,
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = if (hasPrev) 0.62f else 0.34f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasPrev) 0.22f else 0.10f)),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .netflikInteractiveFocus(shape = CircleShape)
                                                .testTag("offline_landscape_prev_episode"),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                    contentDescription = stringResource(R.string.action_prev_episode),
                                                    tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.38f),
                                                    modifier = Modifier.size(24.dp),
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { if (hasNext) selectDownload(sameShowEpisodes[activeEpisodeIndex + 1]) },
                                            enabled = hasNext,
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = if (hasNext) 0.62f else 0.34f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasNext) 0.22f else 0.10f)),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .netflikInteractiveFocus(shape = CircleShape)
                                                .testTag("offline_landscape_next_episode"),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = stringResource(R.string.action_next_episode),
                                                    tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.38f),
                                                    modifier = Modifier.size(24.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (queueItems.isNotEmpty()) {
                                        Surface(
                                            onClick = {
                                                controlsToggleTick += 1
                                                showQueueSheet = true
                                            },
                                            shape = RoundedCornerShape(24.dp),
                                            color = Color.Black.copy(alpha = 0.64f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                                .testTag("offline_landscape_queue"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.List,
                                                    contentDescription = stringResource(R.string.offline_queue_title),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = if (isSeriesEpisode) "S${activeEntry.season}:E${activeEntry.episode}" else stringResource(R.string.offline_queue_title),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    if (canExitFullscreen) {
                                        Surface(
                                            onClick = { isLandscapeFullscreen = false },
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.62f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .size(48.dp)
                                                .netflikInteractiveFocus(shape = CircleShape)
                                                .testTag("offline_exit_fullscreen"),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FullscreenExit,
                                                    contentDescription = stringResource(R.string.action_exit_fullscreen),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Unified Netflik Play / Pause + 10s skip controls
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(if (inFullscreenMode) 36.dp else 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    exoPlayer.seekTo((currentPos - 10_000L).coerceAtLeast(0L))
                                    controlsToggleTick += 1
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .netflikInteractiveFocus(shape = CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.offline_seek_back),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            Surface(
                                onClick = {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    controlsToggleTick += 1
                                },
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.64f),
                                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .size(60.dp)
                                    .netflikInteractiveFocus(shape = CircleShape)
                                    .testTag("offline_player_toggle"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.action_play_pause),
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val target = currentPos + 10_000L
                                    exoPlayer.seekTo(if (duration > 0) target.coerceAtMost(duration) else target)
                                    controlsToggleTick += 1
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .netflikInteractiveFocus(shape = CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.offline_seek_forward),
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        // Bottom seek bar + time labels
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .then(
                                    if (inFullscreenMode) {
                                        Modifier
                                            .displayCutoutPadding()
                                            .navigationBarsPadding()
                                            .padding(horizontal = 20.dp, vertical = 10.dp)
                                    } else {
                                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    }
                                ),
                        ) {
                            Slider(
                                value = if (duration > 0) (currentPos.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f,
                                onValueChange = { fraction ->
                                    if (duration > 0) {
                                        val target = (fraction * duration).toLong()
                                        currentPos = target
                                        exoPlayer.seekTo(target)
                                        controlsToggleTick += 1
                                    }
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                                ),
                                modifier = Modifier.height(28.dp),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = formatDurationMs(currentPos),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                                Text(
                                    text = formatDurationMs(duration),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
            }

            // Matching online player bottom details / controls / queue panel in portrait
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
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                            ) {
                                Text(
                                    text = activeEntry.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val meta = buildList {
                                    add(if (isSeriesEpisode || activeEntry.mediaType.equals("tv", true)) "Series" else "Movie")
                                    add("Offline")
                                    if (activeEntry.size.isNotBlank()) add(activeEntry.size)
                                    videoResolutionLabel?.let { add(it) }
                                }.joinToString(" · ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (existingSubtitles.isNotEmpty()) {
                                    IconButton(
                                        onClick = { showSubtitleSheet = true },
                                        modifier = Modifier.testTag("offline_subtitles_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ClosedCaption,
                                            contentDescription = stringResource(R.string.offline_subtitles_title),
                                            tint = if (selectedSubtitlePath != null) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showSpeedSheet = true }
                                        .padding(horizontal = 12.dp, vertical = 12.dp)
                                        .testTag("offline_speed_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = formatSpeedLabel(playbackSpeed),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 0.5.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.offline_now_playing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (isSeriesEpisode) {
                                        "Season ${activeEntry.season} • Episode ${activeEntry.episode}"
                                    } else {
                                        stringResource(R.string.offline_movie_full_copy)
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }

                            if (sameShowEpisodes.size > 1 && activeEpisodeIndex >= 0) {
                                val hasPrev = activeEpisodeIndex > 0
                                val hasNext = activeEpisodeIndex < sameShowEpisodes.lastIndex
                                Row {
                                    IconButton(
                                        onClick = { if (hasPrev) selectDownload(sameShowEpisodes[activeEpisodeIndex - 1]) },
                                        enabled = hasPrev,
                                        modifier = Modifier.testTag("offline_prev_episode"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.action_prev_episode),
                                            tint = if (hasPrev) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            },
                                        )
                                    }
                                    IconButton(
                                        onClick = { if (hasNext) selectDownload(sameShowEpisodes[activeEpisodeIndex + 1]) },
                                        enabled = hasNext,
                                        modifier = Modifier.testTag("offline_next_episode"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.action_next_episode),
                                            tint = if (hasNext) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        if (queueItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(20.dp))
                            Text(
                                text = if (sameShowEpisodes.size > 1) {
                                    stringResource(R.string.offline_downloaded_episodes)
                                } else {
                                    stringResource(R.string.offline_more_downloads)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Column {
                                queueItems.forEachIndexed { idx, item ->
                                    OfflineDownloadItemCard(
                                        item = item,
                                        isActive = item.id == activeEntry.id,
                                        onClick = { selectDownload(item) },
                                    )
                                    if (idx < queueItems.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                            thickness = 0.5.dp,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showSpeedSheet) {
        OfflineSpeedSheet(
            selectedSpeed = playbackSpeed,
            onSelectSpeed = { speed ->
                playbackSpeed = speed
                exoPlayer.setPlaybackSpeed(speed)
            },
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (showSubtitleSheet && existingSubtitles.isNotEmpty()) {
        OfflineSubtitlesSheet(
            subtitles = existingSubtitles,
            selectedSubtitlePath = selectedSubtitlePath,
            onSelectSubtitle = { path -> selectedSubtitlePath = path },
            onDismiss = { showSubtitleSheet = false },
        )
    }

    if (showQueueSheet && queueItems.isNotEmpty()) {
        OfflineQueueSheet(
            title = if (sameShowEpisodes.size > 1) {
                stringResource(R.string.offline_downloaded_episodes)
            } else {
                stringResource(R.string.offline_more_downloads)
            },
            items = queueItems,
            activeId = activeEntry.id,
            onSelect = { next -> selectDownload(next) },
            onDismiss = { showQueueSheet = false },
        )
    }
}
