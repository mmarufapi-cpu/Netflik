package com.example.download

import android.net.Uri
import android.webkit.WebResourceRequest
import com.example.player.AdBlocker
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

object StreamSniffer {
    private val streamHeadersMap = ConcurrentHashMap<String, StreamHeaders>()

    var onM3u8Found: ((url: String, headers: StreamHeaders) -> Unit)? = null
    var onMp4Found: ((url: String, headers: StreamHeaders) -> Unit)? = null
    var onSubtitleFound: ((url: String, lang: String) -> Unit)? = null

    fun inspectRequest(request: WebResourceRequest, pageUrl: String = "") {
        val uri = request.url ?: return
        val host = uri.host
        if (AdBlocker.isBlocked(host)) return

        val url = uri.toString()
        val lowerPath = (uri.path ?: url.substringBefore("?")).lowercase()
        val lowerFull = url.lowercase()

        when {
            lowerFull.contains(".m3u8") -> {
                if (!isLikelyAdMedia(lowerFull) && !streamHeadersMap.containsKey(url)) {
                    val meta = extractHeaders(request, pageUrl)
                    streamHeadersMap[url] = meta
                    onM3u8Found?.invoke(url, meta)
                }
            }
            lowerPath.endsWith(".mp4") -> {
                if (!isLikelyAdMedia(lowerFull) && !streamHeadersMap.containsKey(url)) {
                    val meta = extractHeaders(request, pageUrl)
                    streamHeadersMap[url] = meta
                    onMp4Found?.invoke(url, meta)
                }
            }
            lowerFull.contains(".vtt") || lowerPath.endsWith(".srt") -> {
                onSubtitleFound?.invoke(url, extractSubtitleLang(url))
            }
        }
    }

    fun inspectUrl(url: String, headers: StreamHeaders) {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return
        if (AdBlocker.isBlocked(parsed.host)) return
        val lowerPath = (parsed.path ?: url.substringBefore("?")).lowercase()
        val lowerFull = url.lowercase()

        when {
            lowerFull.contains(".m3u8") && !isLikelyAdMedia(lowerFull) -> {
                if (!streamHeadersMap.containsKey(url)) {
                    streamHeadersMap[url] = headers
                    onM3u8Found?.invoke(url, headers)
                }
            }
            lowerPath.endsWith(".mp4") && !isLikelyAdMedia(lowerFull) -> {
                if (!streamHeadersMap.containsKey(url)) {
                    streamHeadersMap[url] = headers
                    onMp4Found?.invoke(url, headers)
                }
            }
            lowerFull.contains(".vtt") || lowerPath.endsWith(".srt") -> {
                onSubtitleFound?.invoke(url, extractSubtitleLang(url))
            }
        }
    }

    fun getHeaders(url: String): StreamHeaders {
        return streamHeadersMap[url] ?: StreamHeaders()
    }

    fun clear() {
        streamHeadersMap.clear()
    }

    private fun extractHeaders(request: WebResourceRequest, pageUrl: String): StreamHeaders {
        val reqHeaders = request.requestHeaders ?: emptyMap()
        val referer = reqHeaders.getIgnoreCase("referer") ?: pageUrl
        val origin = reqHeaders.getIgnoreCase("origin") ?: extractOrigin(pageUrl)
        val userAgent = reqHeaders.getIgnoreCase("user-agent").orEmpty()
        // Cookies are intentionally not captured
        return StreamHeaders(
            referer = referer,
            origin = origin,
            userAgent = userAgent,
        )
    }

    private fun isLikelyAdMedia(lowerUrl: String): Boolean {
        return lowerUrl.contains("/ads/") ||
            lowerUrl.contains("doubleclick") ||
            lowerUrl.contains("vast") ||
            lowerUrl.contains("preroll") ||
            lowerUrl.contains("thumb") ||
            lowerUrl.contains("preview") ||
            lowerUrl.contains("trailer_ad")
    }

    private fun Map<String, String>.getIgnoreCase(key: String): String? {
        return entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
    }

    fun extractOrigin(url: String): String {
        return try {
            val uri = URI(url)
            if (uri.scheme != null && uri.host != null) {
                "${uri.scheme}://${uri.host}"
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractSubtitleLang(url: String): String {
        val match = Regex("[._-]([a-z]{2,3})(?:[._-]|\\.(?:vtt|srt))", RegexOption.IGNORE_CASE)
            .find(url)
        return match?.groupValues?.getOrNull(1)?.lowercase() ?: "unknown"
    }
}
