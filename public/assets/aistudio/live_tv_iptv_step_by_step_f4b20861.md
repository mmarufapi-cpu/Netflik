# Live TV (IPTV / M3U + Media3 ExoPlayer) Integration Guide

> All code and comments in this file are in English. Follow one step at a time.
> Verified from https://github.com/iptv-org/iptv, https://github.com/iptv-org/api, and https://github.com/iptv-org/epg.

## Step 1: Manifest and Dependencies

Add internet permission (and cleartext traffic for legacy `http://` live streams) in `AndroidManifest.xml`:

```xml
<uses-permission android:name="android.permission.INTERNET" />

<application
    android:usesCleartextTraffic="true"
    ...>
```

Add these dependencies to your module `build.gradle.kts` (adjust versions to match your project):

```kotlin
// Media3 ExoPlayer for HLS (.m3u8) and RTSP live TV playback
implementation("androidx.media3:media3-exoplayer:1.4.1")
implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
implementation("androidx.media3:media3-exoplayer-rtsp:1.4.1")
implementation("androidx.media3:media3-ui:1.4.1")

// Networking and channel logo loading (including SVG logos from iptv-org)
implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("io.coil-kt:coil-compose:2.6.0")
implementation("io.coil-kt:coil-svg:2.6.0")
```

## Step 2: IptvPlaylists.kt

```kotlin
data class IptvPlaylist(
    val id: String,
    val title: String,
    val url: String
)

object IptvPlaylists {
    // Public playlists generated daily by iptv-org/iptv
    const val ALL_CHANNELS_URL = "https://iptv-org.github.io/iptv/index.m3u"
    const val BY_CATEGORY_URL = "https://iptv-org.github.io/iptv/index.category.m3u"
    const val BY_LANGUAGE_URL = "https://iptv-org.github.io/iptv/index.language.m3u"
    const val BY_COUNTRY_URL = "https://iptv-org.github.io/iptv/index.country.m3u"

    // Static JSON API endpoints from iptv-org/api
    const val API_BASE = "https://iptv-org.github.io/api/"
    const val API_CHANNELS = "${API_BASE}channels.json"
    const val API_STREAMS = "${API_BASE}streams.json"
    const val API_LOGOS = "${API_BASE}logos.json"
    const val API_GUIDES = "${API_BASE}guides.json"

    val playlists = listOf(
        IptvPlaylist("bd", "Bangladesh", "https://iptv-org.github.io/iptv/countries/bd.m3u"),
        IptvPlaylist("ben", "Bengali", "https://iptv-org.github.io/iptv/languages/ben.m3u"),
        IptvPlaylist("news", "News", "https://iptv-org.github.io/iptv/categories/news.m3u"),
        IptvPlaylist("sports", "Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
        IptvPlaylist("movies", "Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u"),
        IptvPlaylist("entertainment", "Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u"),
        IptvPlaylist("kids", "Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u"),
        IptvPlaylist("music", "Music", "https://iptv-org.github.io/iptv/categories/music.m3u"),
        IptvPlaylist("documentary", "Documentary", "https://iptv-org.github.io/iptv/categories/documentary.m3u"),
        IptvPlaylist("comedy", "Comedy", "https://iptv-org.github.io/iptv/categories/comedy.m3u"),
        IptvPlaylist("animation", "Animation", "https://iptv-org.github.io/iptv/categories/animation.m3u"),
        IptvPlaylist("all", "All Channels", ALL_CHANNELS_URL)
    )
}
```

## Step 3: M3uParser.kt (Supports `#EXTVLCOPT` Headers & Labels)

```kotlin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class TvChannel(
    val id: String,
    val name: String,
    val logoUrl: String?,
    val group: String,
    val streamUrl: String,
    val referrer: String? = null,
    val userAgent: String? = null,
    val isGeoBlocked: Boolean = false,
    val isNot24x7: Boolean = false
)

object M3uParser {
    private val client = OkHttpClient()
    private val tvgLogoRegex = Regex("""tvg-logo="([^"]*)"""")
    private val groupTitleRegex = Regex("""group-title="([^"]*)"""")
    private val tvgIdRegex = Regex("""tvg-id="([^"]*)"""")

    suspend fun fetchChannels(playlistUrl: String): List<TvChannel> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(playlistUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                parse(body)
            }
        }

    fun parse(m3uContent: String): List<TvChannel> {
        val channels = mutableListOf<TvChannel>()
        val lines = m3uContent.lineSequence().map { it.trim() }.toList()

        var currentName = ""
        var currentLogo: String? = null
        var currentGroup = "General"
        var currentId = ""
        var currentReferrer: String? = null
        var currentUserAgent: String? = null
        var isGeoBlocked = false
        var isNot24x7 = false

        for (line in lines) {
            if (line.isBlank()) continue

            when {
                line.startsWith("#EXTINF") -> {
                    val commaIndex = line.lastIndexOf(',')
                    val rawTitle = if (commaIndex != -1 && commaIndex + 1 < line.length) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        "Unknown Channel"
                    }

                    isGeoBlocked = rawTitle.contains("[Geo-blocked]", ignoreCase = true)
                    isNot24x7 = rawTitle.contains("[Not 24/7]", ignoreCase = true)
                    currentName = rawTitle
                        .replace("[Geo-blocked]", "", ignoreCase = true)
                        .replace("[Not 24/7]", "", ignoreCase = true)
                        .trim()

                    currentLogo = tvgLogoRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    currentGroup = groupTitleRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "General"
                    currentId = tvgIdRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: currentName
                    currentReferrer = null
                    currentUserAgent = null
                }

                line.startsWith("#EXTVLCOPT:http-referrer=", ignoreCase = true) -> {
                    currentReferrer = line.substringAfter('=').trim().takeIf { it.isNotBlank() }
                }

                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> {
                    currentUserAgent = line.substringAfter('=').trim().takeIf { it.isNotBlank() }
                }

                !line.startsWith("#") && (
                    line.startsWith("http://") ||
                    line.startsWith("https://") ||
                    line.startsWith("rtsp://")
                ) -> {
                    channels.add(
                        TvChannel(
                            id = if (currentId.isNotBlank()) currentId else line,
                            name = if (currentName.isNotBlank()) currentName else "Live Channel",
                            logoUrl = currentLogo,
                            group = currentGroup,
                            streamUrl = line,
                            referrer = currentReferrer,
                            userAgent = currentUserAgent,
                            isGeoBlocked = isGeoBlocked,
                            isNot24x7 = isNot24x7
                        )
                    )
                    currentName = ""
                    currentLogo = null
                    currentGroup = "General"
                    currentId = ""
                    currentReferrer = null
                    currentUserAgent = null
                    isGeoBlocked = false
                    isNot24x7 = false
                }
            }
        }

        return channels
    }
}
```

## Step 4: LiveTvPlayerScreen.kt (Media3 ExoPlayer with Custom Headers)

```kotlin
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
@Composable
fun LiveTvPlayerScreen(channel: TvChannel) {
    val context = LocalContext.current
    var isBuffering by remember(channel.streamUrl) { mutableStateOf(true) }
    var hasError by remember(channel.streamUrl) { mutableStateOf(false) }

    val exoPlayer = remember(channel.streamUrl, channel.userAgent, channel.referrer) {
        val httpFactory = DefaultHttpDataSource.Factory().apply {
            setAllowCrossProtocolRedirects(true)
            channel.userAgent?.let { setUserAgent(it) }
            channel.referrer?.let { setDefaultRequestProperties(mapOf("Referer" to it)) }
        }

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                playWhenReady = true
            }
    }

    LaunchedEffect(exoPlayer, channel.streamUrl) {
        isBuffering = true
        hasError = false
        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(channel.streamUrl)))
        exoPlayer.prepare()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = (state == Player.STATE_BUFFERING)
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                hasError = true
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasError) {
            Text(
                text = "This channel is currently unavailable. Please try another channel.",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                    }
                },
                update = { view ->
                    view.player = exoPlayer
                }
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color(0xFFE50914),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}
```
