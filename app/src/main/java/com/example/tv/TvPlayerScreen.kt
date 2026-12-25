package com.example.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.TvOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import com.example.R
import com.example.ui.components.netflikInteractiveFocus
import com.example.ui.theme.DevicePerformance
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
fun TvPlayerScreen(
    channel: TvChannel,
    allChannels: List<TvChannel>,
    favoriteIds: Set<String> = emptySet(),
    isFavorite: Boolean,
    autoSwitchEnabled: Boolean,
    imageLoader: ImageLoader,
    onBack: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSelectChannel: (TvChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDeviceLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var isFullscreen by remember { mutableStateOf(false) }
    val inFullscreen = isFullscreen || isDeviceLandscape
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableIntStateOf(0) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var showStreamsSheet by remember { mutableStateOf(false) }
    var showChannelsSheet by remember { mutableStateOf(false) }
    val anySheetOpen = showStreamsSheet || showChannelsSheet

    // -1 means Auto mode (only when multiple streams exist); >= 0 means a specific stream index
    val hasMultipleStreams = channel.streams.size > 1
    var selectedStreamMode by remember(channel.id, hasMultipleStreams) {
        mutableIntStateOf(if (hasMultipleStreams) -1 else 0)
    }
    var activeStreamIndex by remember(channel.id) { mutableIntStateOf(0) }
    var failedIndices by remember(channel.id) { mutableStateOf(setOf<Int>()) }
    var reloadNonce by remember(channel.id) { mutableIntStateOf(0) }
    var forceHlsMime by remember(channel.id, activeStreamIndex, reloadNonce) { mutableStateOf(false) }

    val safeStreamIndex = activeStreamIndex.coerceIn(0, (channel.streams.size - 1).coerceAtLeast(0))
    val currentStream = channel.streams.getOrNull(safeStreamIndex)

    val latestAutoSwitch by rememberUpdatedState(autoSwitchEnabled)
    val latestMode by rememberUpdatedState(selectedStreamMode)
    val latestChannel by rememberUpdatedState(channel)
    val latestFailed by rememberUpdatedState(failedIndices)
    val latestActiveIdx by rememberUpdatedState(safeStreamIndex)
    val latestForceHls by rememberUpdatedState(forceHlsMime)
    val latestCurrentStream by rememberUpdatedState(currentStream)

    val exoPlayer = remember(context) {
        val isLowEnd = DevicePerformance.isLowEndDevice(context)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ if (isLowEnd) 6_000 else 10_000,
                /* maxBufferMs = */ if (isLowEnd) 15_000 else 28_000,
                /* bufferForPlaybackMs = */ if (isLowEnd) 1_000 else 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ if (isLowEnd) 2_000 else 2_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    val isCompactHandset = LocalConfiguration.current.smallestScreenWidthDp < 600
    // Handle fullscreen orientation + system bars cleanly without locking back to portrait or fighting tablets/Chromebooks/TV
    DisposableEffect(isFullscreen, inFullscreen, isCompactHandset, activity) {
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (isFullscreen && isCompactHandset) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        if (inFullscreen) {
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> if (streamError == null) exoPlayer.playWhenReady = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, win.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            exoPlayer.release()
        }
    }

    // Auto-hide player controls after a short idle period when playing
    LaunchedEffect(controlsVisible, controlsTick, isPlaying, streamError, isBuffering, anySheetOpen) {
        if (controlsVisible && isPlaying && streamError == null && !isBuffering && !anySheetOpen) {
            delay(3800)
            if (!anySheetOpen) {
                controlsVisible = false
            }
        }
    }

    // Watchdog for streams that hang forever in STATE_BUFFERING without emitting an error
    LaunchedEffect(channel.id, safeStreamIndex, reloadNonce, isBuffering, streamError) {
        if (!isBuffering || streamError != null || currentStream == null) return@LaunchedEffect
        delay(15_000L)
        if (!isBuffering || streamError != null) return@LaunchedEffect
        val ch = latestChannel
        val updatedFailed = latestFailed + latestActiveIdx
        failedIndices = updatedFailed
        val canAutoSwitch = (latestMode == -1 || latestAutoSwitch) && ch.streams.size > 1
        if (canAutoSwitch) {
            val nextIdx = ch.streams.indices.firstOrNull { it !in updatedFailed }
            if (nextIdx != null) {
                activeStreamIndex = nextIdx
                streamError = null
                return@LaunchedEffect
            }
        }
        isBuffering = false
        streamError = if (latestCurrentStream?.isGeoBlocked == true) {
            "Geo-blocked in your region"
        } else {
            "Connection timed out"
        }
    }

    // Playback state + automatic failover listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    streamError = null
                } else if (playbackState == Player.STATE_ENDED && latestChannel.streams.size > 1) {
                    val shouldAuto = latestMode == -1 || latestAutoSwitch
                    if (shouldAuto) {
                        val updatedFailed = latestFailed + latestActiveIdx
                        failedIndices = updatedFailed
                        val nextIdx = latestChannel.streams.indices.firstOrNull { it !in updatedFailed }
                        if (nextIdx != null) {
                            activeStreamIndex = nextIdx
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                // Live stream fell behind DVR window: jump back to live edge instead of failing
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    isBuffering = true
                    streamError = null
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.prepare()
                    return
                }

                // Many IPTV streams lack an .m3u8 suffix; retry the same link once explicitly as HLS
                val streamUrl = latestCurrentStream?.url.orEmpty()
                val lowerUrl = streamUrl.lowercase()
                val isUnrecognizedFormat =
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                        error.cause?.javaClass?.simpleName?.contains("UnrecognizedInputFormat", true) == true
                val canRetryAsHls = isUnrecognizedFormat &&
                    !latestForceHls &&
                    !lowerUrl.contains(".m3u8") &&
                    !lowerUrl.contains(".mpd") &&
                    (lowerUrl.startsWith("http://") || lowerUrl.startsWith("https://"))
                if (canRetryAsHls) {
                    forceHlsMime = true
                    isBuffering = true
                    streamError = null
                    return
                }

                isBuffering = false
                val ch = latestChannel
                val updatedFailed = latestFailed + latestActiveIdx
                failedIndices = updatedFailed
                val canAutoSwitch = (latestMode == -1 || latestAutoSwitch) && ch.streams.size > 1
                if (canAutoSwitch) {
                    val nextIdx = ch.streams.indices.firstOrNull { it !in updatedFailed }
                    if (nextIdx != null) {
                        activeStreamIndex = nextIdx
                        streamError = null
                        return
                    }
                }
                streamError = friendlyTvError(error, latestCurrentStream?.isGeoBlocked == true)
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Load active stream with custom Referer/Origin/User-Agent headers
    LaunchedEffect(channel.id, safeStreamIndex, reloadNonce, forceHlsMime) {
        val stream = currentStream ?: run {
            isBuffering = false
            streamError = "No playable stream link available."
            return@LaunchedEffect
        }
        streamError = null
        isBuffering = true

        val headers = buildMap {
            stream.referrer?.takeIf { it.isNotBlank() }?.let { ref ->
                put("Referer", ref)
                val refUri = runCatching { Uri.parse(ref) }.getOrNull()
                if (refUri != null && !refUri.scheme.isNullOrBlank() && !refUri.authority.isNullOrBlank()) {
                    put("Origin", "${refUri.scheme}://${refUri.authority}")
                }
            }
        }
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent(
                stream.userAgent?.takeIf { it.isNotBlank() }
                    ?: "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            .apply {
                if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
            }

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val itemBuilder = MediaItem.Builder().setUri(stream.url)
        val lower = stream.url.lowercase()
        when {
            forceHlsMime || lower.contains(".m3u8") || lower.contains("mpegurl") -> {
                itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            lower.contains(".mpd") -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            lower.startsWith("rtsp://") -> itemBuilder.setMimeType(MimeTypes.APPLICATION_RTSP)
        }
        try {
            val source = mediaSourceFactory.createMediaSource(itemBuilder.build())
            exoPlayer.setMediaSource(source)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (e: Exception) {
            isBuffering = false
            streamError = e.localizedMessage ?: "Unable to start stream"
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onBack()
        }
    }

    val favoriteChannels = remember(allChannels, favoriteIds, channel.id) {
        allChannels.filter { it.id in favoriteIds }
            .sortedByDescending { it.id == channel.id }
    }
    val otherChannels = remember(channel.id, channel.category, allChannels) {
        val sameCategory = allChannels.filter { it.id != channel.id && it.category.equals(channel.category, true) }
        val pool = if (sameCategory.size >= 8) sameCategory else allChannels.filter { it.id != channel.id }
        pool.take(18)
    }
    val allGridChannels = remember(channel.id, allChannels) {
        allChannels.filter { it.id != channel.id }.take(48)
    }

    val switchRelativeChannel: (Int) -> Unit = { delta ->
        if (allChannels.size > 1) {
            val idx = allChannels.indexOfFirst { it.id == channel.id }
            if (idx >= 0) {
                val nextIdx = (idx + delta + allChannels.size) % allChannels.size
                onSelectChannel(allChannels[nextIdx])
            }
        }
    }

    val playerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(channel.id, inFullscreen, anySheetOpen) {
        if (inFullscreen && !anySheetOpen) {
            runCatching { playerFocusRequester.requestFocus() }
        }
    }

    val videoSurface: @Composable (Modifier) -> Unit = { boxMod ->
        Box(
            modifier = boxMod
                .background(Color.Black)
                .focusRequester(playerFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || anySheetOpen) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Spacebar, Key.MediaPlayPause -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            controlsVisible = true
                            controlsTick++
                            true
                        }
                        Key.ChannelUp, Key.PageUp -> {
                            switchRelativeChannel(1)
                            controlsVisible = true
                            controlsTick++
                            true
                        }
                        Key.ChannelDown, Key.PageDown -> {
                            switchRelativeChannel(-1)
                            controlsVisible = true
                            controlsTick++
                            true
                        }
                        Key.DirectionUp -> {
                            if (inFullscreen && !controlsVisible) {
                                switchRelativeChannel(-1)
                                controlsVisible = true
                                controlsTick++
                                true
                            } else false
                        }
                        Key.DirectionDown -> {
                            if (inFullscreen && !controlsVisible) {
                                switchRelativeChannel(1)
                                controlsVisible = true
                                controlsTick++
                                true
                            } else false
                        }
                        Key.S -> {
                            if (channel.streams.isNotEmpty()) {
                                controlsVisible = true
                                controlsTick++
                                showStreamsSheet = true
                                true
                            } else false
                        }
                        Key.C, Key.L -> {
                            if (allChannels.size > 1) {
                                controlsVisible = true
                                controlsTick++
                                showChannelsSheet = true
                                true
                            } else false
                        }
                        Key.F -> {
                            if (!isDeviceLandscape || isFullscreen) {
                                isFullscreen = !isFullscreen
                                controlsTick++
                                true
                            } else false
                        }
                        Key.Enter, Key.DirectionCenter -> {
                            if (inFullscreen && !controlsVisible) {
                                controlsVisible = true
                                controlsTick++
                                true
                            } else false
                        }
                        Key.Escape -> {
                            if (isFullscreen) {
                                isFullscreen = false
                            } else {
                                onBack()
                            }
                            true
                        }
                        else -> false
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        controlsVisible = !controlsVisible
                        controlsTick++
                    },
                ),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Buffering indicator
            if (isBuffering && streamError == null) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center),
                )
            }

            // Stream down overlay
            if (streamError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.84f))
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TvOff,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.tv_stream_unavailable),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        val reasonText = streamError
                        if (!reasonText.isNullOrBlank()) {
                            Text(
                                text = reasonText,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (channel.streams.size > 1) {
                                Button(
                                    onClick = {
                                        selectedStreamMode = -1
                                        failedIndices = emptySet()
                                        activeStreamIndex = 0
                                        reloadNonce++
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier
                                        .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                        .testTag("tv_switch_to_auto_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoMode,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.tv_switch_to_auto))
                                }
                            }
                            Surface(
                                onClick = {
                                    failedIndices = emptySet()
                                    reloadNonce++
                                },
                                shape = RoundedCornerShape(24.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text("Retry", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Custom overlay controls
            AnimatedVisibility(
                visible = controlsVisible || streamError != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Top scrim + Back + LIVE badge + Favorite
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                )
                            )
                            .then(if (inFullscreen) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            IconButton(
                                onClick = {
                                    if (isFullscreen) isFullscreen = false else onBack()
                                },
                                modifier = Modifier
                                    .netflikInteractiveFocus(shape = CircleShape)
                                    .testTag("tv_player_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                )
                            }
                            if (inFullscreen) {
                                Text(
                                    text = channel.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LivePillBadge()
                            IconButton(
                                onClick = {
                                    controlsTick++
                                    onToggleFavorite(channel.id)
                                },
                                modifier = Modifier
                                    .netflikInteractiveFocus(shape = CircleShape)
                                    .testTag("tv_player_favorite_button"),
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                    tint = if (isFavorite) Color(0xFFFFC107) else Color.White,
                                )
                            }
                        }
                    }

                    // Center Play/Pause button
                    if (streamError == null && !isBuffering) {
                        Surface(
                            onClick = {
                                controlsTick++
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    exoPlayer.play()
                                }
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier
                                .size(58.dp)
                                .align(Alignment.Center)
                                .netflikInteractiveFocus(shape = CircleShape)
                                .testTag("tv_player_play_pause"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }

                    // Bottom scrim + interactive Stream & Channels pills + Fullscreen toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                                )
                            )
                            .then(if (inFullscreen) Modifier.navigationBarsPadding().displayCutoutPadding() else Modifier)
                            .padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val streamStatus = buildString {
                            if (channel.streams.size > 1 && selectedStreamMode == -1) append("Auto · ")
                            append("Stream ${safeStreamIndex + 1}/${channel.streams.size.coerceAtLeast(1)}")
                            currentStream?.quality?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (channel.streams.isNotEmpty()) {
                                Surface(
                                    onClick = {
                                        controlsTick++
                                        showStreamsSheet = true
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    color = Color.Black.copy(alpha = 0.56f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                        .testTag("tv_player_streams_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (channel.streams.size > 1 && selectedStreamMode == -1) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoMode,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Text(
                                            text = streamStatus,
                                            color = Color.White.copy(alpha = 0.94f),
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = streamStatus,
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (inFullscreen && allChannels.size > 1) {
                                Spacer(modifier = Modifier.width(2.dp))
                                Surface(
                                    onClick = {
                                        controlsTick++
                                        showChannelsSheet = true
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    color = Color.Black.copy(alpha = 0.56f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .netflikInteractiveFocus(shape = RoundedCornerShape(24.dp))
                                        .testTag("tv_player_channels_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.List,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.tv_channels_sheet_title),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        if (!inFullscreen || isFullscreen) {
                            IconButton(
                                onClick = { isFullscreen = !isFullscreen },
                                modifier = Modifier
                                    .netflikInteractiveFocus(shape = CircleShape)
                                    .testTag("tv_player_fullscreen_button"),
                            ) {
                                Icon(
                                    imageVector = if (inFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (inFullscreen) "Exit fullscreen" else "Fullscreen",
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (inFullscreen) Color.Black else MaterialTheme.colorScheme.background)
            .then(if (inFullscreen) Modifier else Modifier.statusBarsPadding()),
    ) {
        videoSurface(
            if (inFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }
        )

        if (!inFullscreen) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
        val playerGridCols = when {
            maxWidth >= 960.dp -> 8
            maxWidth >= 600.dp -> 6
            else -> 4
        }
        val allGridRows = remember(allGridChannels, playerGridCols) {
            allGridChannels.chunked(playerGridCols)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item(key = "channel_info") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TvChannelLogoCircle(
                        logoUrl = channel.logoUrl,
                        channelName = channel.name,
                        imageLoader = imageLoader,
                        sizeDp = 52,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (channel.metaLine.isNotBlank()) {
                            Text(
                                text = channel.metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Sticky server selector bar stays pinned right beneath the video while scrolling through channels
            if (channel.streams.isNotEmpty()) {
                stickyHeader(key = "sticky_server_selector") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (channel.streams.size > 1) {
                                item(key = "stream_auto") {
                                    val selected = selectedStreamMode == -1
                                    StreamSelectorChip(
                                        label = "Auto",
                                        selected = selected,
                                        leadingIcon = Icons.Rounded.AutoMode,
                                        onClick = {
                                            selectedStreamMode = -1
                                            failedIndices = emptySet()
                                            activeStreamIndex = 0
                                            reloadNonce++
                                        },
                                        testTag = "tv_stream_auto_chip",
                                    )
                                }
                            }
                            items(channel.streams.indices.toList(), key = { "stream_$it" }) { idx ->
                                val link = channel.streams[idx]
                                val selected = selectedStreamMode == idx ||
                                    (selectedStreamMode == -1 && safeStreamIndex == idx)
                                val label = buildString {
                                    append("Stream ${idx + 1}")
                                    if (link.isHd) append(" · ${link.quality}")
                                }
                                StreamSelectorChip(
                                    label = label,
                                    selected = selected,
                                    onClick = {
                                        selectedStreamMode = idx
                                        failedIndices = emptySet()
                                        activeStreamIndex = idx
                                        reloadNonce++
                                    },
                                    testTag = "tv_stream_${idx}_chip",
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            }

            if (favoriteChannels.isNotEmpty()) {
                item(key = "favorite_channels_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFC107),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.tv_favorite_channels),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                item(key = "favorite_channels_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(favoriteChannels, key = { "fav_player_${it.id}" }) { fav ->
                            val isCurrent = fav.id == channel.id
                            TvChannelGridCell(
                                channel = fav,
                                imageLoader = imageLoader,
                                onClick = { if (!isCurrent) onSelectChannel(fav) },
                                modifier = Modifier
                                    .width(78.dp)
                                    .then(
                                        if (isCurrent) {
                                            Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .border(
                                                    width = 1.5.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(14.dp),
                                                )
                                                .padding(2.dp)
                                        } else {
                                            Modifier
                                        }
                                    ),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            if (otherChannels.isNotEmpty()) {
                item(key = "other_channels_header") {
                    Text(
                        text = stringResource(R.string.tv_other_channels),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
                item(key = "other_channels_row") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(otherChannels, key = { "other_${it.id}" }) { other ->
                            TvChannelGridCell(
                                channel = other,
                                imageLoader = imageLoader,
                                onClick = { onSelectChannel(other) },
                                modifier = Modifier.width(78.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            if (allGridChannels.isNotEmpty()) {
                item(key = "all_channels_header") {
                    Text(
                        text = stringResource(R.string.tv_all_channels),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
                items(
                    items = allGridRows,
                    key = { row -> "grid_${row.first().id}" },
                    contentType = { "tv_player_grid_row" },
                ) { rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { ch ->
                            TvChannelGridCell(
                                channel = ch,
                                imageLoader = imageLoader,
                                onClick = { onSelectChannel(ch) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(playerGridCols - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
        }
    }

    if (showStreamsSheet && channel.streams.isNotEmpty()) {
        TvStreamsSheet(
            channel = channel,
            selectedStreamMode = selectedStreamMode,
            activeStreamIndex = safeStreamIndex,
            onSelectAuto = {
                selectedStreamMode = -1
                failedIndices = emptySet()
                activeStreamIndex = 0
                reloadNonce++
                showStreamsSheet = false
            },
            onSelectStream = { idx ->
                selectedStreamMode = idx
                failedIndices = emptySet()
                activeStreamIndex = idx
                reloadNonce++
                showStreamsSheet = false
            },
            onDismiss = { showStreamsSheet = false },
        )
    }

    if (showChannelsSheet && allChannels.isNotEmpty()) {
        val similarChannels = remember(channel.id, channel.category, allChannels) {
            val sameCat = allChannels.filter { it.category.equals(channel.category, ignoreCase = true) }
            if (sameCat.size >= 4) sameCat else allChannels
        }
        TvChannelsSheet(
            activeChannelId = channel.id,
            favoriteChannels = favoriteChannels,
            similarChannels = similarChannels,
            allChannels = allChannels,
            imageLoader = imageLoader,
            onSelectChannel = { next ->
                showChannelsSheet = false
                if (next.id != channel.id) onSelectChannel(next)
            },
            onDismiss = { showChannelsSheet = false },
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvStreamsSheet(
    channel: TvChannel,
    selectedStreamMode: Int,
    activeStreamIndex: Int,
    onSelectAuto: () -> Unit,
    onSelectStream: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                text = stringResource(R.string.tv_streams_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            if (channel.streams.size > 1) {
                val isAutoSelected = selectedStreamMode == -1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.01f, scaleOnHover = 1.0f)
                        .clickable(onClick = onSelectAuto)
                        .padding(vertical = 14.dp, horizontal = 4.dp)
                        .testTag("tv_sheet_stream_auto"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Auto",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isAutoSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isAutoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.tv_auto_stream_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isAutoSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    thickness = 0.5.dp,
                )
            }
            channel.streams.forEachIndexed { idx, link ->
                val isSelected = selectedStreamMode == idx || (selectedStreamMode == -1 && activeStreamIndex == idx)
                val label = buildString {
                    append("Stream ${idx + 1}")
                    if (link.quality.isNotBlank()) append(" · ${link.quality}")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.01f, scaleOnHover = 1.0f)
                        .clickable { onSelectStream(idx) }
                        .padding(vertical = 14.dp, horizontal = 4.dp)
                        .testTag("tv_sheet_stream_$idx"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                    if (selectedStreamMode == idx || (selectedStreamMode == -1 && activeStreamIndex == idx && channel.streams.size == 1)) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (idx < channel.streams.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        thickness = 0.5.dp,
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvChannelsSheet(
    activeChannelId: String,
    favoriteChannels: List<TvChannel>,
    similarChannels: List<TvChannel>,
    allChannels: List<TvChannel>,
    imageLoader: ImageLoader,
    onSelectChannel: (TvChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFilter by remember {
        mutableIntStateOf(if (favoriteChannels.isNotEmpty()) 0 else 1)
    }
    val tabItems = listOf(
        0 to stringResource(R.string.tv_tab_favorites_short),
        1 to stringResource(R.string.tv_tab_same_category),
        2 to stringResource(R.string.tv_tab_all_short),
    )
    val visibleChannels = when (selectedFilter) {
        0 -> favoriteChannels
        1 -> similarChannels
        else -> allChannels
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectedFilter, activeChannelId) {
        val activeIdx = visibleChannels.indexOfFirst { it.id == activeChannelId }
        if (activeIdx >= 0) {
            listState.scrollToItem(activeIdx)
        } else {
            listState.scrollToItem(0)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(440.dp),
        ) {
            Text(
                text = stringResource(R.string.tv_channels_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tabItems.forEach { (id, label) ->
                    val active = selectedFilter == id
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.03f, scaleOnHover = 1.01f)
                            .clickable { selectedFilter = id }
                            .padding(horizontal = 10.dp)
                            .testTag("tv_sheet_tab_$id"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .width(22.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 0.5.dp,
            )
            if (visibleChannels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (selectedFilter == 0) R.string.tv_empty_favorites else R.string.tv_empty_channels,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    items(visibleChannels, key = { "sheet_ch_${selectedFilter}_${it.id}" }) { ch ->
                        val isCurrent = ch.id == activeChannelId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .netflikInteractiveFocus(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.015f, scaleOnHover = 1.005f)
                                .clickable { onSelectChannel(ch) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag("tv_sheet_channel_${ch.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TvChannelLogoCircle(
                                logoUrl = ch.logoUrl,
                                channelName = ch.name,
                                imageLoader = imageLoader,
                                sizeDp = 44,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ch.metaLine.isNotBlank()) {
                                    Text(
                                        text = ch.metaLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isCurrent) {
                                LivePillBadge()
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 56.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun friendlyTvError(error: PlaybackException, isGeoBlocked: Boolean): String {
    if (isGeoBlocked) return "Geo-blocked in your region"
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Channel link offline or blocked (HTTP error)"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Connection timed out"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> "Unsupported stream format"
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED -> "Video codec not supported on device"
        PlaybackException.ERROR_CODE_TIMEOUT -> "Stream timed out"
        else -> "Stream offline or unreachable"
    }
}

@Composable
private fun LivePillBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFFE50914),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
            Text(
                text = stringResource(R.string.tv_live_badge),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun StreamSelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    val border = if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
