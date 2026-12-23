package com.example.download

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object HlsMovieDownloader {

    private const val DEFAULT_SUBTITLE_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/121.0"
    private const val DEFAULT_MEDIA_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private const val MAX_RETRIES = 3

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val keyCache = ConcurrentHashMap<String, ByteArray>()

    private lateinit var store: DownloadStore
    private var initialized = false

    private val _downloads = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val downloads: StateFlow<List<DownloadEntry>> = _downloads.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            store = DownloadStore(context.applicationContext)
            _downloads.value = store.loadDownloads()
            initialized = true
        }
    }

    /**
     * Fetches the real HLS master playlist and returns available quality variants.
     * Returns an empty list if the stream is a direct MP4, media playlist, or has fewer than 2 variants.
     */
    suspend fun probeQualities(
        streamUrl: String,
        headers: StreamHeaders,
    ): List<VideoQualityOption> = withContext(Dispatchers.IO) {
        val clean = streamUrl.lowercase().substringBefore("?")
        if (!clean.contains(".m3u8")) return@withContext emptyList()
        return@withContext try {
            val req = buildRequest(streamUrl, headers)
            probeClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val text = res.body?.string().orEmpty()
                if (!text.contains("#EXT-X-STREAM-INF")) return@use emptyList()
                parseQualityVariants(streamUrl, text)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseQualityVariants(baseUrl: String, text: String): List<VideoQualityOption> {
        val lines = text.lines().map { it.trim() }
        val raw = mutableListOf<VideoQualityOption>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val bandwidth = Regex("BANDWIDTH=(\\d+)")
                    .find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val resMatch = Regex("RESOLUTION=(\\d+)x(\\d+)")
                    .find(line)
                val width = resMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val height = resMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
                val nextLine = lines.drop(i + 1)
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                if (nextLine != null) {
                    val resolved = resolveUrl(baseUrl, nextLine)
                    val label = when {
                        height > 0 -> "${height}p"
                        bandwidth > 0 -> "${(bandwidth / 1000L)} kbps"
                        else -> "Stream ${raw.size + 1}"
                    }
                    val mbps = if (bandwidth > 0) {
                        String.format("%.1f Mbps", bandwidth / 1_000_000.0)
                    } else ""
                    val detail = listOfNotNull(
                        if (width > 0 && height > 0) "${width}x${height}" else null,
                        mbps.takeIf { it.isNotEmpty() },
                    ).joinToString(" • ")
                    raw.add(
                        VideoQualityOption(
                            label = label,
                            detail = detail,
                            url = resolved,
                            height = height,
                            bandwidth = bandwidth,
                        )
                    )
                }
            }
            i++
        }
        // Keep highest bitrate per distinct resolution label and sort descending
        return raw
            .groupBy { it.label }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.bandwidth } }
            .sortedWith(compareByDescending<VideoQualityOption> { it.height }.thenByDescending { it.bandwidth })
    }

    fun startDownload(
        context: Context,
        m3u8Url: String,
        name: String,
        headers: StreamHeaders = StreamSniffer.getHeaders(m3u8Url),
        downloadDir: File = File(context.getExternalFilesDir(null), "Movies"),
        tmdbId: String? = null,
        mediaType: String? = "movie",
        season: Int? = null,
        episode: Int? = null,
        posterPath: String? = null,
        preferredVariantUrl: String? = null,
        subtitles: List<SubtitleItem> = emptyList(),
        onProgress: ((DownloadEntry) -> Unit)? = null,
    ): String {
        init(context)
        if (!downloadDir.exists()) downloadDir.mkdirs()

        val id = UUID.randomUUID().toString()
        val targetUrl = preferredVariantUrl?.takeIf { it.isNotBlank() } ?: m3u8Url
        val entry = DownloadEntry(
            id = id,
            name = name,
            m3u8Url = m3u8Url,
            downloadPath = downloadDir.absolutePath,
            status = DownloadStatus.DOWNLOADING,
            progress = 0,
            lastMessage = "Starting…",
            startedAt = System.currentTimeMillis(),
            tmdbId = tmdbId,
            mediaType = mediaType,
            season = season,
            episode = episode,
            posterPath = posterPath,
            subtitles = subtitles,
        )

        // Remove stale entries for the exact same movie or TV episode
        val filtered = _downloads.value.filterNot { d ->
            d.id != id &&
                !d.tmdbId.isNullOrBlank() &&
                d.tmdbId == entry.tmdbId &&
                d.mediaType == entry.mediaType &&
                d.season == entry.season &&
                d.episode == entry.episode
        }
        _downloads.value = listOf(entry) + filtered
        onProgress?.invoke(entry)

        val job = scope.launch {
            try {
                val lowerUrl = targetUrl.lowercase().substringBefore("?")
                val fileBaseName = buildUniqueFileName(name, tmdbId, mediaType, season, episode)
                val outputFile = if (lowerUrl.endsWith(".mp4")) {
                    downloadDirectMp4(id, targetUrl, fileBaseName, downloadDir, headers, onProgress)
                } else {
                    downloadHls(id, targetUrl, fileBaseName, downloadDir, headers, onProgress)
                }

                // Download subtitles separately after video completes
                val savedSubs = if (subtitles.isNotEmpty()) {
                    downloadSubtitles(outputFile, subtitles)
                } else {
                    emptyList()
                }

                val sizeText = formatBytes(outputFile.length())
                updateEntry(id, onProgress) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 100,
                        speed = "",
                        eta = "",
                        size = sizeText,
                        filePath = outputFile.absolutePath,
                        completedAt = System.currentTimeMillis(),
                        lastMessage = "Saved ($sizeText)",
                        subtitlePaths = savedSubs,
                    )
                }
                cleanupTempFiles(downloadDir, id)
                if (initialized) store.saveDownloads(_downloads.value)
            } catch (e: kotlinx.coroutines.CancellationException) {
                cleanupTempFiles(downloadDir, id)
                throw e
            } catch (e: Exception) {
                cleanupTempFiles(downloadDir, id)
                updateEntry(id, onProgress) {
                    it.copy(
                        status = DownloadStatus.ERROR,
                        speed = "",
                        eta = "",
                        completedAt = System.currentTimeMillis(),
                        lastMessage = e.message ?: "Download failed",
                    )
                }
            } finally {
                activeJobs.remove(id)
            }
        }

        activeJobs[id] = job
        return id
    }

    fun cancelAndDelete(id: String) {
        val entry = _downloads.value.firstOrNull { it.id == id }
        activeJobs.remove(id)?.cancel()

        entry?.let { dl ->
            dl.filePath?.let { path -> File(path).deleteSafely() }
            dl.subtitlePaths.forEach { sp -> File(sp.path).deleteSafely() }
            cleanupTempFiles(File(dl.downloadPath), id)
        }

        _downloads.value = _downloads.value.filterNot { it.id == id }
        if (initialized) store.saveDownloads(_downloads.value)
    }

    fun deleteAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        _downloads.value.forEach { dl ->
            dl.filePath?.let { File(it).deleteSafely() }
            dl.subtitlePaths.forEach { File(it.path).deleteSafely() }
            cleanupTempFiles(File(dl.downloadPath))
        }
        _downloads.value = emptyList()
        if (initialized) store.saveDownloads(_downloads.value)
    }

    private fun buildUniqueFileName(
        name: String,
        tmdbId: String?,
        mediaType: String?,
        season: Int?,
        episode: Int?,
    ): String {
        val suffix = if (mediaType == "tv" && season != null && episode != null) {
            " S${season}E${episode}"
        } else {
            ""
        }
        val idPart = tmdbId?.takeIf { it.isNotBlank() }?.let { "_$it" }.orEmpty()
        return sanitizeFileName("$name$suffix$idPart")
    }

    private suspend fun downloadDirectMp4(
        id: String,
        url: String,
        safeName: String,
        downloadDir: File,
        headers: StreamHeaders,
        onProgress: ((DownloadEntry) -> Unit)?,
    ): File = withContext(Dispatchers.IO) {
        val tempFile = File(downloadDir, "$id.part")
        val finalFile = File(downloadDir, "$safeName.mp4")

        val request = buildRequest(url, headers)
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} downloading MP4")
            }
            val body = response.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            val startTime = System.currentTimeMillis()
            var lastNotify = 0L

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (!isActive) throw kotlinx.coroutines.CancellationException()
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastNotify > 400L) {
                            lastNotify = now
                            val elapsedSec = ((now - startTime) / 1000.0).coerceAtLeast(0.1)
                            val speedBps = (downloaded / elapsedSec).toLong()
                            val pct = if (totalBytes > 0) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            } else 0
                            val etaText = if (totalBytes > 0 && speedBps > 0 && elapsedSec >= 1.0) {
                                val remainingBytes = (totalBytes - downloaded).coerceAtLeast(0L)
                                formatEta(remainingBytes / speedBps)
                            } else ""
                            updateEntry(id, onProgress) {
                                it.copy(
                                    progress = pct,
                                    size = if (totalBytes > 0) formatBytes(totalBytes) else formatBytes(downloaded),
                                    speed = "${formatBytes(speedBps)}/s",
                                    eta = etaText,
                                    lastMessage = if (totalBytes > 0) {
                                        "$pct% of ${formatBytes(totalBytes)}"
                                    } else {
                                        "Downloaded ${formatBytes(downloaded)}"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        finalFile
    }

    private suspend fun downloadHls(
        id: String,
        m3u8Url: String,
        safeName: String,
        downloadDir: File,
        headers: StreamHeaders,
        onProgress: ((DownloadEntry) -> Unit)?,
    ): File = withContext(Dispatchers.IO) {
        var playlistUrl = m3u8Url
        var playlistText = fetchTextWithRetry(playlistUrl, headers)

        // If still a master playlist, pick the highest bandwidth variant
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val bestVariant = pickBestVariant(playlistUrl, playlistText)
                ?: throw IllegalStateException("No playable variant found in master playlist")
            playlistUrl = bestVariant
            playlistText = fetchTextWithRetry(playlistUrl, headers)
        }

        val parsed = parseMediaPlaylist(playlistUrl, playlistText)
        if (parsed.segments.isEmpty()) {
            throw IllegalStateException("No video segments found in playlist")
        }

        val total = parsed.segments.size
        updateEntry(id, onProgress) {
            it.copy(
                totalFragments = total,
                completedFragments = 0,
                lastMessage = "HLS: $total fragments",
            )
        }

        val isFmp4 = parsed.initSegmentUrl != null
        val ext = if (isFmp4) ".mp4" else ".ts"
        val tempFile = File(downloadDir, "$id.part")
        val finalFile = File(downloadDir, "$safeName$ext")

        var totalBytesDownloaded = 0L
        val startTime = System.currentTimeMillis()
        var lastNotify = 0L

        BufferedOutputStream(FileOutputStream(tempFile), 64 * 1024).use { output ->
            // Write fMP4 init segment first if present
            parsed.initSegmentUrl?.let { initUrl ->
                val initBytes = fetchBytesWithRetry(initUrl, headers) { _, _ -> }
                output.write(initBytes)
                totalBytesDownloaded += initBytes.size
            }

            parsed.segments.forEachIndexed { index, segment ->
                if (!isActive) throw kotlinx.coroutines.CancellationException()

                var data = fetchBytesWithRetry(segment.url, headers) { attempt, max ->
                    updateEntry(id, onProgress) {
                        it.copy(
                            speed = "0 MB/s",
                            lastMessage = "Retrying… ($attempt/$max)",
                        )
                    }
                }

                // Decrypt AES-128 segment if encrypted
                val keyInfo = segment.key
                if (keyInfo != null && keyInfo.method.equals("AES-128", ignoreCase = true)) {
                    val keyBytes = keyCache.getOrPut(keyInfo.uri) {
                        fetchBytesWithRetry(keyInfo.uri, headers) { _, _ -> }
                    }
                    val ivBytes = keyInfo.iv ?: sequenceNumberToIv(segment.sequenceNumber)
                    data = decryptAes128(data, keyBytes, ivBytes)
                }

                output.write(data)
                totalBytesDownloaded += data.size

                val completed = index + 1
                val now = System.currentTimeMillis()
                if (now - lastNotify > 350L || completed == total) {
                    lastNotify = now
                    val elapsedSec = ((now - startTime) / 1000.0).coerceAtLeast(0.1)
                    val speedBps = (totalBytesDownloaded / elapsedSec).toLong()
                    val pct = ((completed * 100) / total).coerceIn(0, 99)
                    val remainingFrags = (total - completed).coerceAtLeast(0)
                    val etaText = if (completed >= 2 && remainingFrags > 0 && elapsedSec >= 1.0) {
                        val avgSecPerFrag = elapsedSec / completed
                        formatEta((remainingFrags * avgSecPerFrag).toLong())
                    } else ""
                    updateEntry(id, onProgress) {
                        it.copy(
                            progress = pct,
                            completedFragments = completed,
                            totalFragments = total,
                            size = formatBytes(totalBytesDownloaded),
                            speed = "${formatBytes(speedBps)}/s",
                            eta = etaText,
                            lastMessage = "Fragment $completed / $total",
                        )
                    }
                }
            }
            output.flush()
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        finalFile
    }

    private data class HlsKey(val method: String, val uri: String, val iv: ByteArray?)
    private data class HlsSegment(val url: String, val sequenceNumber: Long, val key: HlsKey?)
    private data class ParsedPlaylist(val initSegmentUrl: String?, val segments: List<HlsSegment>)

    private fun pickBestVariant(baseUrl: String, text: String): String? {
        val lines = text.lines().map { it.trim() }
        var bestBandwidth = -1L
        var bestUrl: String? = null
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val nextLine = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                if (nextLine != null && bw >= bestBandwidth) {
                    bestBandwidth = bw
                    bestUrl = resolveUrl(baseUrl, nextLine)
                }
            }
            i++
        }
        return bestUrl
    }

    private fun parseMediaPlaylist(baseUrl: String, text: String): ParsedPlaylist {
        val lines = text.lines().map { it.trim() }
        var mediaSeq = 0L
        var currentKey: HlsKey? = null
        var initSegmentUrl: String? = null
        val segments = mutableListOf<HlsSegment>()

        for (line in lines) {
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.substringAfter(":").toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                    if (uri != null) initSegmentUrl = resolveUrl(baseUrl, uri)
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    val method = Regex("METHOD=([^,]+)").find(line)?.groupValues?.get(1) ?: "NONE"
                    if (method.equals("NONE", ignoreCase = true)) {
                        currentKey = null
                    } else {
                        val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                        val ivHex = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)
                        if (uri != null) {
                            currentKey = HlsKey(
                                method = method,
                                uri = resolveUrl(baseUrl, uri),
                                iv = ivHex?.let { hexToBytes(it) },
                            )
                        }
                    }
                }
                !line.startsWith("#") -> {
                    segments.add(
                        HlsSegment(
                            url = resolveUrl(baseUrl, line),
                            sequenceNumber = mediaSeq + segments.size,
                            key = currentKey,
                        )
                    )
                }
            }
        }
        return ParsedPlaylist(initSegmentUrl, segments)
    }

    private fun downloadSubtitles(videoFile: File, subtitles: List<SubtitleItem>): List<SubtitlePath> {
        val knownExts = setOf(".vtt", ".srt", ".ass", ".ssa", ".sub", ".idx")
        val videoBase = videoFile.absolutePath.substringBeforeLast(".")
        val langCounter = mutableMapOf<String, Int>()
        val results = mutableListOf<SubtitlePath>()

        subtitles.forEach { sub ->
            try {
                val cleanUrl = sub.url.substringBefore("?").substringBefore("#")
                val urlExt = cleanUrl.substringAfterLast(".", "")
                    .lowercase()
                    .let { if (it.isNotEmpty()) ".$it" else "" }
                val nameExt = sub.name?.substringAfterLast(".", "")
                    ?.lowercase()
                    ?.let { if (it.isNotEmpty()) ".$it" else "" } ?: ""
                val ext = when {
                    knownExts.contains(urlExt) -> urlExt
                    knownExts.contains(nameExt) -> nameExt
                    else -> ".vtt"
                }

                val safeLang = sub.lang.replace(Regex("[^a-zA-Z0-9_-]"), "").ifEmpty { "unknown" }
                val idx = langCounter.getOrDefault(safeLang, 0)
                langCounter[safeLang] = idx + 1
                val suffix = if (idx > 0) ".$idx" else ""
                val destFile = File("$videoBase.$safeLang$suffix$ext")

                val origin = try {
                    val u = URI(sub.url)
                    "${u.scheme}://${u.host}"
                } catch (_: Exception) {
                    ""
                }

                val req = Request.Builder()
                    .url(sub.url)
                    .header("User-Agent", DEFAULT_SUBTITLE_UA)
                    .apply { if (origin.isNotEmpty()) header("Referer", origin) }
                    .header("Accept", "*/*")
                    .build()

                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        res.body?.byteStream()?.use { input ->
                            FileOutputStream(destFile).use { output -> input.copyTo(output) }
                        }
                        results.add(SubtitlePath(sub.lang, destFile.absolutePath, sub.fileId))
                    }
                }
            } catch (_: Exception) {
            }
        }
        return results
    }

    private suspend fun fetchTextWithRetry(url: String, headers: StreamHeaders): String {
        return fetchBytesWithRetry(url, headers) { _, _ -> }.toString(Charsets.UTF_8)
    }

    private suspend fun fetchBytesWithRetry(
        url: String,
        headers: StreamHeaders,
        onRetry: (attempt: Int, max: Int) -> Unit,
    ): ByteArray {
        var lastError: Exception? = null
        for (attempt in 1..MAX_RETRIES) {
            try {
                client.newCall(buildRequest(url, headers)).execute().use { res ->
                    if (!res.isSuccessful) {
                        throw IllegalStateException("HTTP ${res.code}")
                    }
                    return res.body?.bytes() ?: throw IllegalStateException("Empty body")
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt < MAX_RETRIES) {
                    onRetry(attempt, MAX_RETRIES)
                    delay(1000L * attempt)
                }
            }
        }
        throw lastError ?: IllegalStateException("Failed to fetch $url")
    }

    private fun buildRequest(url: String, headers: StreamHeaders): Request {
        val ua = headers.userAgent.ifBlank { DEFAULT_MEDIA_UA }
        return Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .apply {
                if (headers.referer.isNotBlank()) header("Referer", headers.referer)
                if (headers.origin.isNotBlank()) header("Origin", headers.origin)
            }
            .build()
    }

    private fun resolveUrl(baseUrl: String, relative: String): String {
        return try {
            URI(baseUrl).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }

    private fun decryptAes128(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun sequenceNumberToIv(seq: Long): ByteArray {
        return ByteBuffer.allocate(16).putLong(8, seq).array()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.padStart(32, '0').takeLast(32)
        return ByteArray(16) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[<>:\"/\\\\|?*\\x00-\\x1f]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { "movie_${System.currentTimeMillis()}" }
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_000_000_000L -> String.format("%.2f GB", bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> String.format("%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000L -> String.format("%.1f KB", bytes / 1_000.0)
            else -> "$bytes B"
        }
    }

    private fun formatEta(seconds: Long): String {
        val safe = seconds.coerceAtLeast(1L)
        return when {
            safe < 60L -> "~${safe}s left"
            safe < 600L -> {
                val mins = safe / 60L
                val secs = safe % 60L
                if (secs > 0L) "~${mins}m ${secs}s left" else "~${mins}m left"
            }
            safe < 3600L -> "~${safe / 60L}m left"
            else -> {
                val hrs = safe / 3600L
                val mins = (safe % 3600L) / 60L
                if (mins > 0L) "~${hrs}h ${mins}m left" else "~${hrs}h left"
            }
        }
    }

    private fun cleanupTempFiles(dir: File, onlyForId: String? = null) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            val n = file.name
            val isTemp = n.endsWith(".part") || n.endsWith(".tmp") || n.contains(".part-")
            if (isTemp && (onlyForId == null || n.startsWith(onlyForId))) {
                file.deleteSafely()
            }
        }
    }

    private fun File.deleteSafely() {
        try {
            if (exists()) delete()
        } catch (_: Exception) {
        }
    }

    private fun updateEntry(
        id: String,
        onProgress: ((DownloadEntry) -> Unit)?,
        transform: (DownloadEntry) -> DownloadEntry,
    ) {
        var updated: DownloadEntry? = null
        _downloads.value = _downloads.value.map { entry ->
            if (entry.id == id) {
                transform(entry).also { updated = it }
            } else {
                entry
            }
        }
        updated?.let { onProgress?.invoke(it) }
    }
}
