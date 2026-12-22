package com.example.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class MovieDownloadService : Service() {

    companion object {
        const val CHANNEL_ID = "movie_downloads_channel"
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

    override fun onCreate() {
        super.onCreate()
        HlsMovieDownloader.init(this)
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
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
                val initialNotification = buildNotification(name, "Starting…", 0, null)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(notifId, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(notifId, initialNotification)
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
                    when (entry.status) {
                        DownloadStatus.DOWNLOADING -> {
                            val text = buildString {
                                append(entry.lastMessage)
                                if (entry.speed.isNotBlank()) append(" • ${entry.speed}")
                            }
                            notifySafe(
                                notifId,
                                buildNotification(entry.name, text, entry.progress, entry.id),
                            )
                        }
                        DownloadStatus.COMPLETED -> {
                            notifySafe(
                                notifId,
                                buildFinishedNotification(entry.name, "Saved (${entry.size})", isSuccess = true),
                            )
                            stopForeground(STOP_FOREGROUND_DETACH)
                            stopSelf(startId)
                        }
                        DownloadStatus.ERROR -> {
                            notifySafe(
                                notifId,
                                buildFinishedNotification(entry.name, "Failed: ${entry.lastMessage}", isSuccess = false),
                            )
                            stopForeground(STOP_FOREGROUND_DETACH)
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

    private fun notifySafe(id: Int, notification: Notification) {
        try {
            notificationManager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int,
        downloadId: String?,
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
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
    ): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(
                if (isSuccess) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Movie Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows download progress, completion, and failure alerts."
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
