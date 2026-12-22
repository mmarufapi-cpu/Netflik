package com.example.download

import java.io.Serializable

enum class DownloadStatus {
    DOWNLOADING,
    COMPLETED,
    ERROR,
}

data class StreamHeaders(
    val referer: String = "",
    val origin: String = "",
    val userAgent: String = "",
) : Serializable

data class SubtitleItem(
    val url: String,
    val lang: String = "unknown",
    val name: String? = null,
    val fileId: String? = null,
) : Serializable

data class SubtitlePath(
    val lang: String,
    val path: String,
    val fileId: String? = null,
) : Serializable

data class VideoQualityOption(
    val label: String,
    val detail: String,
    val url: String,
    val height: Int,
    val bandwidth: Long,
) : Serializable

data class ResolvedDownloadStream(
    val streamUrl: String,
    val headers: StreamHeaders,
    val subtitles: List<SubtitleItem>,
    val qualities: List<VideoQualityOption>,
    val sourceLabel: String,
)

data class DownloadEntry(
    val id: String,
    val name: String,
    val m3u8Url: String,
    val downloadPath: String,
    val filePath: String? = null,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val progress: Int = 0,
    val speed: String = "",
    val eta: String = "",
    val size: String = "",
    val totalFragments: Int = 0,
    val completedFragments: Int = 0,
    val lastMessage: String = "Starting…",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val tmdbId: String? = null,
    val mediaType: String? = "movie",
    val season: Int? = null,
    val episode: Int? = null,
    val posterPath: String? = null,
    val subtitles: List<SubtitleItem> = emptyList(),
    val subtitlePaths: List<SubtitlePath> = emptyList(),
)
