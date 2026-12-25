package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.EpisodeItem
import com.example.data.MediaItem
import com.example.data.SeasonSummary
import com.example.player.EmbedPlayerScreen
import com.example.player.PlayerTracksSnapshot
import com.example.player.StreamHealthTracker
import com.example.player.StreamProbeState
import com.example.player.StreamSources
import com.example.ui.components.NetflikWordmark
import com.example.ui.components.netflikInteractiveFocus
import com.example.ui.theme.NetflikGold
import kotlinx.coroutines.delay
import kotlin.math.abs

const val AUTO_SOURCE_ID = "auto"

data class PlayerLaunchArgs(
    val item: MediaItem,
    val season: Int = 1,
    val episode: Int = 1,
    val imdbId: String? = null,
    val totalEpisodesInSeason: Int = 1,
    val initialSourceId: String = AUTO_SOURCE_ID,
    val launchNonce: Long = 0L,
)

@Composable
fun PlayerRoute(
    args: PlayerLaunchArgs,
    isSaved: Boolean,
    preferredAudioLang: String = "original",
    preferredSubtitleLang: String = "off",
    seasons: List<SeasonSummary> = emptyList(),
    selectedSeason: Int = args.season,
    episodes: List<EpisodeItem> = emptyList(),
    isLoadingEpisodes: Boolean = false,
    onSelectSeason: (Int) -> Unit = {},
    onSelectPreferredAudio: (String) -> Unit = {},
    onSelectPreferredSubtitle: (String) -> Unit = {},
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
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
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

    val usableSources = remember(args.item.isMovie, args.imdbId) {
        StreamSources.sources.filter { src ->
            isSourceUsable(src.id, args.item.isMovie, args.imdbId)
        }.ifEmpty { listOf(StreamSources.sources.first()) }
    }

    var selectedMode by remember(args.item.uniqueKey, args.launchNonce) {
        mutableStateOf(
            when {
                args.initialSourceId == AUTO_SOURCE_ID -> AUTO_SOURCE_ID
                isSourceUsable(args.initialSourceId, args.item.isMovie, args.imdbId) -> args.initialSourceId
                else -> AUTO_SOURCE_ID
            }
        )
    }

    var currentSeason by remember(args.item.uniqueKey, args.season, args.launchNonce) {
        mutableIntStateOf(args.season)
    }
    var currentEpisode by remember(args.item.uniqueKey, args.season, args.episode, args.launchNonce) {
        mutableIntStateOf(args.episode)
    }
    var currentTotalEpisodes by remember(args.item.uniqueKey, args.season, args.totalEpisodesInSeason, args.launchNonce) {
        mutableIntStateOf(maxOf(args.totalEpisodesInSeason, args.episode))
    }

    LaunchedEffect(episodes, selectedSeason, currentSeason) {
        if (selectedSeason == currentSeason && episodes.isNotEmpty()) {
            currentTotalEpisodes = maxOf(currentTotalEpisodes, episodes.size)
        }
    }

    // Auto mode always starts fresh from Stream 1 and tries streams in exact order (Stream 1 -> Stream 2 -> ...)
    val autoOrder = remember(usableSources) { usableSources }

    var autoSourceIndex by remember(args.item.uniqueKey, currentSeason, currentEpisode, args.launchNonce) {
        mutableIntStateOf(0)
    }
    var triedSourceIds by remember(args.item.uniqueKey, currentSeason, currentEpisode, args.launchNonce) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var allAutoFailed by remember(args.item.uniqueKey, currentSeason, currentEpisode, args.launchNonce) {
        mutableStateOf(false)
    }

    var reloadKey by remember { mutableIntStateOf(0) }
    var playPauseSignal by remember { mutableIntStateOf(0) }
    var probeSignal by remember { mutableIntStateOf(0) }
    var scanTracksSignal by remember { mutableIntStateOf(0) }
    var selectAudioSignal by remember { mutableStateOf(0 to "") }
    var selectSubtitleSignal by remember { mutableStateOf(0 to "") }
    var playbackSpeedSignal by remember { mutableStateOf(0 to 1.0f) }
    var tracksSnapshot by remember { mutableStateOf(PlayerTracksSnapshot()) }
    var selectedSpeed by remember { mutableFloatStateOf(1.0f) }

    var autoSwitchNotice by remember { mutableStateOf<String?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageReady by remember { mutableStateOf(false) }
    var isStreamConfirmedWorking by remember { mutableStateOf(false) }
    var isVideoConfirmedWorking by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var emptyProbeCount by remember { mutableIntStateOf(0) }
    var manualDeadError by remember { mutableStateOf(false) }
    var showSlowHint by remember { mutableStateOf(false) }

    var showSourceSheet by remember { mutableStateOf(false) }
    var showEpisodesSheet by remember { mutableStateOf(false) }
    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var overlayControlsVisible by remember { mutableStateOf(true) }
    var controlsToggleTick by remember { mutableIntStateOf(0) }
    var attemptStartMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val inFullscreenMode = isDeviceLandscape || isLandscapeFullscreen || customView != null
    val isAutoMode = selectedMode == AUTO_SOURCE_ID
    val anySheetOpen = showSourceSheet || showEpisodesSheet

    val activeSource = remember(selectedMode, autoSourceIndex, autoOrder, usableSources) {
        if (isAutoMode) {
            autoOrder.getOrElse(autoSourceIndex.coerceIn(0, autoOrder.lastIndex)) {
                usableSources.first()
            }
        } else {
            StreamSources.sources.find { it.id == selectedMode } ?: usableSources.first()
        }
    }

    val autoIndexedLabel = stringResource(
        R.string.stream_auto_label_indexed,
        streamNumber(activeSource.label),
    )
    val streamDisplayText = if (isAutoMode) autoIndexedLabel else activeSource.label

    fun dismissCustomViewIfAny() {
        if (customView != null) {
            runCatching { customViewCallback?.onCustomViewHidden() }
            customView = null
            customViewCallback = null
        }
    }

    fun resetAttemptState() {
        loadProgress = 0
        isPageReady = false
        isStreamConfirmedWorking = false
        isVideoConfirmedWorking = false
        isPlaying = false
        emptyProbeCount = 0
        manualDeadError = false
        showSlowHint = false
        tracksSnapshot = PlayerTracksSnapshot()
        attemptStartMs = SystemClock.elapsedRealtime()
        overlayControlsVisible = true
        controlsToggleTick += 1
    }

    fun selectEpisodeAndPlay(seasonNum: Int, episodeNum: Int, totalInSeason: Int) {
        if (seasonNum == currentSeason && episodeNum == currentEpisode) return
        dismissCustomViewIfAny()
        currentSeason = seasonNum
        currentEpisode = episodeNum
        currentTotalEpisodes = maxOf(totalInSeason, episodeNum)
        autoSourceIndex = 0
        triedSourceIds = emptySet()
        allAutoFailed = false
        resetAttemptState()
        onEpisodeChanged(seasonNum, episodeNum, selectedMode)
    }

    fun advanceAutoSource(reason: String? = null, forceWhenNoVideo: Boolean = false) {
        if (!isAutoMode) return
        if (forceWhenNoVideo) {
            if (isVideoConfirmedWorking) return
        } else if (isStreamConfirmedWorking) {
            return
        }
        StreamHealthTracker.recordFailure(activeSource.id)
        val updatedTried = triedSourceIds + activeSource.id
        triedSourceIds = updatedTried

        val nextIndex = autoOrder.indexOfFirst { it.id !in updatedTried }
        if (nextIndex >= 0) {
            dismissCustomViewIfAny()
            autoSourceIndex = nextIndex
            allAutoFailed = false
            resetAttemptState()
            val nextNum = streamNumber(autoOrder[nextIndex].label)
            autoSwitchNotice = if (reason != null) {
                context.getString(R.string.stream_switching_reason, nextNum, reason)
            } else {
                context.getString(R.string.stream_switching_plain, nextNum)
            }
        } else {
            allAutoFailed = true
            isPageReady = true
            loadProgress = 100
            showSlowHint = false
            autoSwitchNotice = null
        }
    }

    fun restartAutoMode() {
        dismissCustomViewIfAny()
        selectedMode = AUTO_SOURCE_ID
        triedSourceIds = emptySet()
        allAutoFailed = false
        autoSourceIndex = 0
        resetAttemptState()
        autoSwitchNotice = null
        onSourceChanged(AUTO_SOURCE_ID)
        showSourceSheet = false
    }

    fun switchToMode(modeId: String) {
        if (modeId == AUTO_SOURCE_ID) {
            restartAutoMode()
            return
        }
        dismissCustomViewIfAny()
        selectedMode = modeId
        allAutoFailed = false
        resetAttemptState()
        autoSwitchNotice = null
        onSourceChanged(modeId)
        showSourceSheet = false
    }

    LaunchedEffect(autoSwitchNotice) {
        if (autoSwitchNotice != null) {
            delay(2800)
            autoSwitchNotice = null
        }
    }

    LaunchedEffect(inFullscreenMode, overlayControlsVisible, controlsToggleTick, anySheetOpen, isPlaying, isPageReady) {
        if (overlayControlsVisible && !anySheetOpen && isPageReady && (isPlaying || inFullscreenMode)) {
            delay(if (isPlaying) 3200L else 4500L)
            if (!anySheetOpen) {
                overlayControlsVisible = false
            }
        }
    }

    LaunchedEffect(inFullscreenMode) {
        if (inFullscreenMode) {
            overlayControlsVisible = true
            controlsToggleTick += 1
        }
    }

    val embedUrl = remember(activeSource.id, args.item.id, args.item.isMovie, currentSeason, currentEpisode, args.imdbId) {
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
                season = currentSeason,
                episode = currentEpisode,
            )
        }
    }

    // Smart Auto watchdog: detects hung/dead streams and switches automatically to the next best working server
    LaunchedEffect(embedUrl, reloadKey, isPageReady, isStreamConfirmedWorking, isAutoMode, allAutoFailed) {
        showSlowHint = false
        if (embedUrl == null || allAutoFailed || isStreamConfirmedWorking) return@LaunchedEffect

        if (!isPageReady) {
            delay(6000)
            if (isStreamConfirmedWorking || allAutoFailed) return@LaunchedEffect
            probeSignal += 1
            delay(7500)
            if (!isPageReady && !isStreamConfirmedWorking) {
                if (isAutoMode) {
                    advanceAutoSource("timed out")
                } else {
                    showSlowHint = true
                }
            }
        } else {
            val probeDelays = listOf(800L, 1800L, 2600L, 3800L)
            for (waitMs in probeDelays) {
                delay(waitMs)
                if (isStreamConfirmedWorking || allAutoFailed) return@LaunchedEffect
                probeSignal += 1
            }
            delay(1800L)
            if (!isStreamConfirmedWorking && !allAutoFailed) {
                if (isAutoMode) {
                    advanceAutoSource("no response")
                } else {
                    showSlowHint = true
                }
            }
        }
    }

    // Keep unified Play/Pause icon in sync while active (pauses in background to save battery)
    LaunchedEffect(embedUrl, isStreamConfirmedWorking, allAutoFailed, isLifecycleResumed, overlayControlsVisible) {
        if (embedUrl == null || !isStreamConfirmedWorking || allAutoFailed || !isLifecycleResumed) return@LaunchedEffect
        val intervalMs = if (overlayControlsVisible) 2800L else 7500L
        while (true) {
            delay(intervalMs)
            probeSignal += 1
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

    val isCompactHandset = LocalConfiguration.current.smallestScreenWidthDp < 600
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
            dismissCustomViewIfAny()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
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

    val isBuffering = embedUrl != null && !allAutoFailed && !isPageReady && loadProgress < 98

    // Passive non-consuming tap observer: ignores left-edge rewind taps (<22%),
    // right-side CC/Settings taps (>72%), bottom seekbar (>78%), and own overlay buttons.
    val passiveTapToggleModifier = Modifier.pointerInput(overlayControlsVisible, inFullscreenMode) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startPos = down.position
            val touchSlop = viewConfiguration.touchSlop
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            var moved = false
            var released = false
            while (!released) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (abs(change.position.x - startPos.x) > touchSlop ||
                    abs(change.position.y - startPos.y) > touchSlop
                ) {
                    moved = true
                }
                if (!change.pressed) {
                    released = true
                }
            }
            if (released && !moved && w > 0f && h > 0f) {
                val inLeftEdgeZone = startPos.x < w * 0.22f
                val inRightMenuZone = startPos.x > w * 0.72f
                val inBottomBarZone = startPos.y > h * 0.78f
                val inOwnTopControls = inFullscreenMode && overlayControlsVisible &&
                    startPos.y < 88.dp.toPx()
                val inCenterPlayZone = overlayControlsVisible &&
                    abs(startPos.x - w / 2f) < 40.dp.toPx() &&
                    abs(startPos.y - h / 2f) < 40.dp.toPx()
                if (!inLeftEdgeZone && !inRightMenuZone && !inBottomBarZone && !inOwnTopControls && !inCenterPlayZone) {
                    overlayControlsVisible = !overlayControlsVisible
                    controlsToggleTick += 1
                }
            }
        }
    }

    val playerFocusRequester = remember { FocusRequester() }
    val canExitFullscreen = isLandscapeFullscreen || customView != null
    LaunchedEffect(inFullscreenMode, anySheetOpen) {
        if (inFullscreenMode && !anySheetOpen) {
            runCatching { playerFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .focusRequester(playerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || anySheetOpen) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Spacebar, Key.MediaPlayPause -> {
                        playPauseSignal += 1
                        isPlaying = !isPlaying
                        overlayControlsVisible = true
                        controlsToggleTick += 1
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (inFullscreenMode && !overlayControlsVisible) {
                            overlayControlsVisible = true
                            controlsToggleTick += 1
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (inFullscreenMode && !overlayControlsVisible) {
                            overlayControlsVisible = true
                            controlsToggleTick += 1
                            true
                        } else {
                            false
                        }
                    }
                    Key.S -> {
                        overlayControlsVisible = true
                        controlsToggleTick += 1
                        showSourceSheet = true
                        true
                    }
                    Key.E -> {
                        if (!args.item.isMovie) {
                            overlayControlsVisible = true
                            controlsToggleTick += 1
                            showEpisodesSheet = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.F -> {
                        if (!isDeviceLandscape || isLandscapeFullscreen || customView != null) {
                            if (canExitFullscreen) {
                                dismissCustomViewIfAny()
                                isLandscapeFullscreen = false
                            } else {
                                isLandscapeFullscreen = true
                            }
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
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
                            modifier = Modifier.testTag("player_back_button"),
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
                            modifier = Modifier.testTag("player_fullscreen_button"),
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

            if (loadProgress in 1..99 && !inFullscreenMode && !allAutoFailed) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Black,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }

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
                    .then(passiveTapToggleModifier),
                contentAlignment = Alignment.Center,
            ) {
                if (embedUrl != null && !allAutoFailed) {
                    EmbedPlayerScreen(
                        embedUrl = embedUrl,
                        reloadKey = reloadKey,
                        playPauseSignal = playPauseSignal,
                        probeSignal = probeSignal,
                        scanTracksSignal = scanTracksSignal,
                        selectAudioSignal = selectAudioSignal,
                        selectSubtitleSignal = selectSubtitleSignal,
                        playbackSpeedSignal = playbackSpeedSignal,
                        preferredAudioLang = preferredAudioLang,
                        preferredSubtitleLang = preferredSubtitleLang,
                        onAdBlocked = {},
                        onProgressChanged = { p ->
                            loadProgress = p
                            if (p >= 98) isPageReady = true
                        },
                        onPageReady = {
                            isPageReady = true
                            showSlowHint = false
                        },
                        onPlaybackStateChanged = { playing ->
                            isPlaying = playing
                            isVideoConfirmedWorking = true
                            if (!isStreamConfirmedWorking) {
                                isStreamConfirmedWorking = true
                                StreamHealthTracker.recordSuccess(
                                    activeSource.id,
                                    SystemClock.elapsedRealtime() - attemptStartMs,
                                )
                            }
                        },
                        onProbeResult = { state ->
                            when (state) {
                                StreamProbeState.PLAYING,
                                StreamProbeState.PAUSED,
                                StreamProbeState.READY -> {
                                    isVideoConfirmedWorking = true
                                    if (!isStreamConfirmedWorking) {
                                        isStreamConfirmedWorking = true
                                        manualDeadError = false
                                        showSlowHint = false
                                        StreamHealthTracker.recordSuccess(
                                            activeSource.id,
                                            SystemClock.elapsedRealtime() - attemptStartMs,
                                        )
                                    }
                                    if (state == StreamProbeState.PLAYING) isPlaying = true
                                    if (state == StreamProbeState.PAUSED) isPlaying = false
                                }
                                StreamProbeState.IFRAME_READY -> {
                                    if (!isStreamConfirmedWorking) {
                                        isStreamConfirmedWorking = true
                                        manualDeadError = false
                                        showSlowHint = false
                                        StreamHealthTracker.recordSuccess(
                                            activeSource.id,
                                            SystemClock.elapsedRealtime() - attemptStartMs,
                                        )
                                    }
                                }
                                StreamProbeState.DEAD_ERROR -> {
                                    if (isAutoMode && !isVideoConfirmedWorking) {
                                        advanceAutoSource("unavailable", forceWhenNoVideo = true)
                                    } else if (!isAutoMode) {
                                        manualDeadError = true
                                        StreamHealthTracker.recordFailure(activeSource.id)
                                    }
                                }
                                StreamProbeState.EMPTY -> {
                                    emptyProbeCount += 1
                                    if (isAutoMode && !isStreamConfirmedWorking && emptyProbeCount >= 2) {
                                        advanceAutoSource("no video")
                                    }
                                }
                                StreamProbeState.LOADING -> Unit
                            }
                        },
                        onTracksScanned = { snapshot ->
                            tracksSnapshot = snapshot
                            selectedSpeed = snapshot.playbackRate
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
                            if (isAutoMode && !isVideoConfirmedWorking) {
                                advanceAutoSource("unavailable", forceWhenNoVideo = true)
                            } else {
                                manualDeadError = true
                                StreamHealthTracker.recordFailure(activeSource.id)
                            }
                        },
                    )
                } else if (allAutoFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = stringResource(R.string.stream_all_failed_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.stream_all_failed_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFB5B5B5),
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { restartAutoMode() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                    .testTag("retry_auto_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.stream_retry_auto))
                            }
                            TextButton(
                                onClick = { showSourceSheet = true },
                                modifier = Modifier.netflikInteractiveFocus(shape = RoundedCornerShape(24.dp)),
                            ) {
                                Text(stringResource(R.string.stream_choose_another), color = Color.White)
                            }
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.stream_unavailable, activeSource.label),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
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
                            Text(
                                stringResource(R.string.stream_choose_another),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Black transition cover + spinning arc while switching streams
                androidx.compose.animation.AnimatedVisibility(
                    visible = isBuffering,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (isPageReady) 0.55f else 0.94f)),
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

                // Unified Netflik Play / Pause button kept identical across ALL streams
                androidx.compose.animation.AnimatedVisibility(
                    visible = overlayControlsVisible && !isBuffering && !allAutoFailed && embedUrl != null && !manualDeadError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.zIndex(8f),
                ) {
                    Surface(
                        onClick = {
                            playPauseSignal += 1
                            isPlaying = !isPlaying
                            controlsToggleTick += 1
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.64f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .size(60.dp)
                            .netflikInteractiveFocus(shape = CircleShape)
                            .testTag("player_play_pause_button"),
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
                }

                // Auto switch notice / manual dead / slow stream pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = autoSwitchNotice != null || showSlowHint || manualDeadError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .zIndex(9f),
                ) {
                    when {
                        autoSwitchNotice != null -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.Black.copy(alpha = 0.80f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                            ) {
                                Text(
                                    text = autoSwitchNotice.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                        manualDeadError -> {
                            Surface(
                                onClick = { showSourceSheet = true },
                                shape = RoundedCornerShape(24.dp),
                                color = Color.Black.copy(alpha = 0.86f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp)),
                            ) {
                                Text(
                                    text = stringResource(R.string.stream_choose_another),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                        showSlowHint -> {
                            Surface(
                                onClick = { showSourceSheet = true },
                                shape = RoundedCornerShape(24.dp),
                                color = Color.Black.copy(alpha = 0.80f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp)),
                            ) {
                                Text(
                                    text = stringResource(R.string.stream_slow_hint),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Bottom title / Audio-CC / Streams / Episodes panel in portrait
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
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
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
                                    streamDisplayText,
                                ).joinToString(" • ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (args.item.voteAverage > 0.0) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = NetflikGold,
                                            modifier = Modifier.size(19.dp),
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

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { onToggleSave(args.item) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_save_button"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                            contentDescription = stringResource(R.string.action_save),
                                            tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { showSourceSheet = true },
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_sources_sheet_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isAutoMode) Icons.Rounded.AutoMode else Icons.Rounded.Dns,
                                            contentDescription = null,
                                            tint = if (isAutoMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (isAutoMode) autoIndexedLabel else stringResource(R.string.action_switch_source),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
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
                                        "Season $currentSeason • Episode $currentEpisode"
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
                                                selectEpisodeAndPlay(currentSeason, currentEpisode - 1, currentTotalEpisodes)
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
                                            if (currentEpisode < currentTotalEpisodes) {
                                                selectEpisodeAndPlay(currentSeason, currentEpisode + 1, currentTotalEpisodes)
                                            }
                                        },
                                        enabled = currentEpisode < currentTotalEpisodes,
                                        modifier = Modifier.testTag("next_episode_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.action_next_episode),
                                            tint = if (currentEpisode < currentTotalEpisodes) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        if (!args.item.isMovie) {
                            Spacer(modifier = Modifier.height(18.dp))
                            PlayerEpisodesSection(
                                seasons = seasons,
                                selectedSeason = selectedSeason,
                                activeSeason = currentSeason,
                                activeEpisode = currentEpisode,
                                episodes = episodes,
                                isLoadingEpisodes = isLoadingEpisodes,
                                fallbackEpisodeCount = currentTotalEpisodes,
                                onSeasonSelected = onSelectSeason,
                                onEpisodeSelected = { s, e, total ->
                                    selectEpisodeAndPlay(s, e, total)
                                },
                            )
                        }

                        if (args.item.overview.isNotBlank()) {
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(
                                text = args.item.overview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }

        if (customView != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .then(passiveTapToggleModifier),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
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
        }

        // Full-width fullscreen top controls with ALL mobile options (Back, Stream, Prev/Next Ep, Episodes, Save, Exit)
        AnimatedVisibility(
            visible = inFullscreenMode && overlayControlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(10f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        )
                    )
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
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .size(48.dp)
                            .netflikInteractiveFocus(shape = CircleShape)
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

                    Surface(
                        onClick = {
                            controlsToggleTick += 1
                            showSourceSheet = true
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.64f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .height(48.dp)
                            .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                            .testTag("landscape_sources_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isAutoMode) Icons.Rounded.AutoMode else Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = if (isAutoMode) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = streamDisplayText,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }

                    if (!args.item.isMovie) {
                        val hasPrevEp = currentEpisode > 1
                        val hasNextEp = currentEpisode < currentTotalEpisodes

                        Surface(
                            onClick = {
                                if (hasPrevEp) {
                                    controlsToggleTick += 1
                                    selectEpisodeAndPlay(currentSeason, currentEpisode - 1, currentTotalEpisodes)
                                }
                            },
                            enabled = hasPrevEp,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = if (hasPrevEp) 0.62f else 0.34f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasPrevEp) 0.22f else 0.10f)),
                            modifier = Modifier
                                .size(48.dp)
                                .netflikInteractiveFocus(shape = CircleShape)
                                .testTag("landscape_prev_episode_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.action_prev_episode),
                                    tint = if (hasPrevEp) Color.White else Color.White.copy(alpha = 0.38f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                controlsToggleTick += 1
                                showEpisodesSheet = true
                            },
                            shape = RoundedCornerShape(24.dp),
                            color = Color.Black.copy(alpha = 0.64f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                            modifier = Modifier
                                .height(48.dp)
                                .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                .testTag("landscape_episodes_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.List,
                                    contentDescription = stringResource(R.string.section_episodes),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "S${currentSeason}:E${currentEpisode}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                if (hasNextEp) {
                                    controlsToggleTick += 1
                                    selectEpisodeAndPlay(currentSeason, currentEpisode + 1, currentTotalEpisodes)
                                }
                            },
                            enabled = hasNextEp,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = if (hasNextEp) 0.62f else 0.34f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (hasNextEp) 0.22f else 0.10f)),
                            modifier = Modifier
                                .size(48.dp)
                                .netflikInteractiveFocus(shape = CircleShape)
                                .testTag("landscape_next_episode_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.action_next_episode),
                                    tint = if (hasNextEp) Color.White else Color.White.copy(alpha = 0.38f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.size(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            controlsToggleTick += 1
                            onToggleSave(args.item)
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(
                            1.dp,
                            if (isSaved) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .netflikInteractiveFocus(shape = CircleShape)
                            .testTag("landscape_save_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = stringResource(if (isSaved) R.string.action_saved else R.string.action_save),
                                tint = if (isSaved) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    if (canExitFullscreen) {
                        Surface(
                            onClick = {
                                dismissCustomViewIfAny()
                                isLandscapeFullscreen = false
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .size(48.dp)
                                .netflikInteractiveFocus(shape = CircleShape)
                                .testTag("landscape_exit_fullscreen_button"),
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
    }

    if (showSourceSheet) {
        PlayerStreamsSheet(
            isMovie = args.item.isMovie,
            imdbId = args.imdbId,
            isAutoMode = isAutoMode,
            selectedMode = selectedMode,
            activeSource = activeSource,
            autoDisplayLabel = autoIndexedLabel,
            isChecking = isAutoMode && !isStreamConfirmedWorking && !allAutoFailed,
            onDismiss = { showSourceSheet = false },
            onSelectMode = ::switchToMode,
            isSourceUsable = ::isSourceUsable,
        )
    }

    if (showEpisodesSheet && !args.item.isMovie) {
        PlayerEpisodesSheet(
            title = args.item.title,
            seasons = seasons,
            selectedSeason = selectedSeason,
            activeSeason = currentSeason,
            activeEpisode = currentEpisode,
            episodes = episodes,
            isLoadingEpisodes = isLoadingEpisodes,
            onSeasonSelected = onSelectSeason,
            onEpisodeSelected = { s, e, total ->
                selectEpisodeAndPlay(s, e, total)
            },
            onDismiss = { showEpisodesSheet = false },
        )
    }
}

private fun streamNumber(label: String): String {
    return Regex("\\d+").find(label)?.value ?: label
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
