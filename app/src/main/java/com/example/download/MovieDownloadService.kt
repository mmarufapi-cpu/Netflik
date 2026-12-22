package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class MovieDownloadService : Service() {

    companion object {
        const val CHANNEL_PROGRESS_ID = "netflik_downloads_progress"
        const val CHANNEL_ALERTS_ID = "netflik_downloads_alerts"
        const val ACTION_START = "com.example.action.START_DOWNLOAD"
        const val ACTION_CANCEL = "com.example.action.CANCEL_DOWNLOAD"

        const val EXTRA_URL = "extra_url"
        const val EXTRA_VARIANT_URL = "extra_variant_url"
        const val EXTRA_NAME = "extra_name"
        const val EXTRA_TMDB_ID = "extra_tmdb_id"
        const val EXTRA_MEDIA_TYPE = "extra_media_type"
        const val EXTRA_SEASON = "extra_season"
        const val EXTRA_EPISODE = "extra_episode"
        const val EXTRA_POSTER = "extra_poster"
        const val EXTRA_HEADERS = "extra_headers"
        const val EXTRA_SUBTITLES = "extra_subtitles"
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"
        const val EXTRA_OPEN_DOWNLOADS = "extra_open_downloads"

        private const val NETFLIK_RED = 0xFFE50914.toInt()
        private const val TMDB_THUMB_BASE = "https://image.tmdb.org/t/p/w185"

        fun start(
            context: Context,
            m3u8Url: String,
            name: String,
            tmdbId: String? = null,
            mediaType: String = "movie",
            season: Int? = null,
            episode: Int? = null,
            posterPath: String? = null,
            preferredVariantUrl: String? = null,
            headers: StreamHeaders = StreamSniffer.getHeaders(m3u8Url),
            subtitles: ArrayList<SubtitleItem> = arrayListOf(),
        ) {
            val intent = Intent(context, MovieDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_URL, m3u8Url)
                putExtra(EXTRA_VARIANT_URL, preferredVariantUrl)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_TMDB_ID, tmdbId)
                putExtra(EXTRA_MEDIA_TYPE, mediaType)
                if (season != null) putExtra(EXTRA_SEASON, season)
                if (episode != null) putExtra(EXTRA_EPISODE, episode)
                putExtra(EXTRA_POSTER, posterPath)
                putExtra(EXTRA_HEADERS, headers)
                putExtra(EXTRA_SUBTITLES, subtitles)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context, downloadId: String) {
            HlsMovieDownloader.cancelAndDelete(downloadId)
            val intent = Intent(context, MovieDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            runCatching { context.startService(intent) }
        }
    }

    private lateinit var notificationManager: NotificationManager
    private lateinit var prefsRepository: PreferencesRepository
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private val posterCache = ConcurrentHashMap<String, Bitmap>()
    private var defaultBrandIcon: Bitmap? = null
    private var lastBrandIconDark: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        HlsMovieDownloader.init(this)
        prefsRepository = PreferencesRepository(this)
        notificationManager = getSystemService(NotificationManager::class.java)
        refreshBrandIconIfNeeded()
        createChannels()
    }

    override fun onDestroy() {
        imageExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                refreshBrandIconIfNeeded()
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val preferredVariantUrl = intent.getStringExtra(EXTRA_VARIANT_URL)
                val name = intent.getStringExtra(EXTRA_NAME) ?: "Movie"
                val tmdbId = intent.getStringExtra(EXTRA_TMDB_ID)
                val mediaType = intent.getStringExtra(EXTRA_MEDIA_TYPE) ?: "movie"
                val season = if (intent.hasExtra(EXTRA_SEASON)) intent.getIntExtra(EXTRA_SEASON, 1) else null
                val episode = if (intent.hasExtra(EXTRA_EPISODE)) intent.getIntExtra(EXTRA_EPISODE, 1) else null
                val poster = intent.getStringExtra(EXTRA_POSTER)
                @Suppress("DEPRECATION")
                val headers = intent.getSerializableExtra(EXTRA_HEADERS) as? StreamHeaders
                    ?: StreamSniffer.getHeaders(url)
                @Suppress("DEPRECATION", "UNCHECKED_CAST")
                val subtitles = intent.getSerializableExtra(EXTRA_SUBTITLES) as? ArrayList<SubtitleItem>
                    ?: arrayListOf()

                val notifId = (preferredVariantUrl ?: url).hashCode().let { if (it == 0) 1001 else kotlin.math.abs(it) }
                val cachedPoster = poster?.let { posterCache[it] } ?: defaultBrandIcon
                val initialNotification = buildProgressNotification(
                    title = name,
                    text = "Preparing download…",
                    progress = 0,
                    downloadId = null,
                    largeIcon = cachedPoster,
                    notifId = notifId,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(notifId, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(notifId, initialNotification)
                }

                // Fetch real movie/episode poster asynchronously so notifications display artwork + Netflik theme
                if (!poster.isNullOrBlank() && !posterCache.containsKey(poster)) {
                    imageExecutor.execute {
                        val bmp = fetchPosterBitmap(poster)
                        if (bmp != null) {
                            posterCache[poster] = bmp
                        }
                    }
                }

                HlsMovieDownloader.startDownload(
                    context = this,
                    m3u8Url = url,
                    name = name,
                    headers = headers,
                    tmdbId = tmdbId,
                    mediaType = mediaType,
                    season = season,
                    episode = episode,
                    posterPath = poster,
                    preferredVariantUrl = preferredVariantUrl,
                    subtitles = subtitles,
                ) { entry ->
                    val artwork = (entry.posterPath ?: poster)?.let { posterCache[it] } ?: defaultBrandIcon
                    when (entry.status) {
                        DownloadStatus.DOWNLOADING -> {
                            val text = buildList {
                                add("${entry.progress}%")
                                if (entry.speed.isNotBlank()) add(entry.speed)
                                if (entry.eta.isNotBlank()) add(entry.eta)
                            }.joinToString(" • ")
                            notifySafe(
                                notifId,
                                buildProgressNotification(
                                    title = entry.name,
                                    text = text,
                                    progress = entry.progress,
                                    downloadId = entry.id,
                                    largeIcon = artwork,
                                    notifId = notifId,
                                ),
                            )
                        }
                        DownloadStatus.COMPLETED -> {
                            val alertId = notifId + 1
                            notificationManager.cancel(notifId)
                            notifySafe(
                                alertId,
                                buildFinishedNotification(
                                    title = entry.name,
                                    text = "Download complete • Saved offline (${entry.size})",
                                    isSuccess = true,
                                    largeIcon = artwork,
                                    notifId = alertId,
                                ),
                            )
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf(startId)
                        }
                        DownloadStatus.ERROR -> {
                            val alertId = notifId + 1
                            notificationManager.cancel(notifId)
                            notifySafe(
                                alertId,
                                buildFinishedNotification(
                                    title = entry.name,
                                    text = "Download failed: ${entry.lastMessage}",
                                    isSuccess = false,
                                    largeIcon = artwork,
                                    notifId = alertId,
                                ),
                            )
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf(startId)
                        }
                    }
                }
            }
            ACTION_CANCEL -> {
                val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
                if (downloadId != null) {
                    HlsMovieDownloader.cancelAndDelete(downloadId)
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun openLibraryPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notifySafe(id: Int, notification: Notification) {
        try {
            notificationManager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
        downloadId: String?,
        largeIcon: Bitmap?,
        notifId: Int,
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_stat_netflik)
            .setColor(NETFLIK_RED)
            .setContentTitle(title)
            .setContentText(text)
            .setLargeIcon(largeIcon)
            .setContentIntent(openLibraryPendingIntent(notifId))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setProgress(100, progress, progress == 0)

        if (downloadId != null) {
            val cancelIntent = Intent(this, MovieDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            val pendingCancel = PendingIntent.getService(
                this,
                downloadId.hashCode(),
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", pendingCancel)
        }
        return builder.build()
    }

    private fun buildFinishedNotification(
        title: String,
        text: String,
        isSuccess: Boolean,
        largeIcon: Bitmap?,
        notifId: Int,
    ): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ALERTS_ID)
            .setSmallIcon(R.drawable.ic_stat_netflik)
            .setColor(NETFLIK_RED)
            .setSubText(if (isSuccess) "Downloaded" else "Failed")
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setLargeIcon(largeIcon)
            .setContentIntent(openLibraryPendingIntent(notifId))
            .setCategory(
                if (isSuccess) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_ERROR
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
    }

    private fun resolveIsDarkTheme(): Boolean {
        val mode = runCatching { runBlocking { prefsRepository.themeMode.first() } }.getOrDefault("dark")
        return when (mode.lowercase()) {
            "light" -> false
            "system" -> {
                val nightFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
            else -> true
        }
    }

    private fun refreshBrandIconIfNeeded() {
        val isDark = resolveIsDarkTheme()
        if (defaultBrandIcon == null || lastBrandIconDark != isDark) {
            defaultBrandIcon = loadBrandLogoBitmap(isDark)
            lastBrandIconDark = isDark
        }
    }

    private fun loadBrandLogoBitmap(isDark: Boolean): Bitmap? = runCatching {
        val raw = BitmapFactory.decodeResource(resources, R.drawable.logo_netflik_n) ?: return@runCatching null
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFF141418.toInt() else 0xFFF2F2F7.toInt()
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = if (isDark) 0x26FFFFFF else 0x1A000000
        }
        val rect = RectF(1.5f, 1.5f, size - 1.5f, size - 1.5f)
        canvas.drawRoundRect(rect, 38f, 38f, bgPaint)
        canvas.drawRoundRect(rect, 38f, 38f, strokePaint)
        val pad = 32f
        val dst = RectF(pad, pad, size - pad, size - pad)
        canvas.drawBitmap(raw, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (!raw.isRecycled) raw.recycle()
        out
    }.getOrNull()

    private fun fetchPosterBitmap(posterPath: String): Bitmap? = runCatching {
        val fullUrl = when {
            posterPath.startsWith("http://", true) || posterPath.startsWith("https://", true) -> posterPath
            posterPath.startsWith("/") -> "$TMDB_THUMB_BASE$posterPath"
            else -> "$TMDB_THUMB_BASE/$posterPath"
        }
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 6000
            doInput = true
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) return@runCatching null
            val raw = conn.inputStream.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
            cropCenterSquareRounded(raw, 192, 24f)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun cropCenterSquareRounded(src: Bitmap, targetSize: Int, cornerRadius: Float): Bitmap {
        val side = minOf(src.width, src.height)
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val path = android.graphics.Path().apply {
            addRoundRect(RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat()), cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
        canvas.drawBitmap(
            src,
            Rect(left, top, left + side, top + side),
            RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat()),
            paint,
        )
        if (!src.isRecycled) src.recycle()
        return out
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Netflik Download Progress",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows active movie and episode download progress."
                setShowBadge(false)
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                "Netflik Download Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifies when a movie or episode finishes downloading or fails."
                enableLights(true)
                lightColor = NETFLIK_RED
            }
            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(alertChannel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
