package com.example.app.download

import android.webkit.WebResourceRequest
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

object StreamSniffer {
    private val streamHeadersMap = ConcurrentHashMap<String, StreamHeaders>()

    var onM3u8Found: ((url: String, headers: StreamHeaders) -> Unit)? = null
    var onSubtitleFound: ((url: String, lang: String) -> Unit)? = null

    fun inspectRequest(request: WebResourceRequest, pageUrl: String = "") {
        val url = request.url?.toString() ?: return
        val lower = url.lowercase()

        when {
            lower.contains(".m3u8") -> {
                if (!streamHeadersMap.containsKey(url)) {
                    val reqHeaders = request.requestHeaders ?: emptyMap()
                    val referer = reqHeaders.getIgnoreCase("referer") ?: pageUrl
                    val origin = reqHeaders.getIgnoreCase("origin") ?: extractOrigin(pageUrl)
                    val userAgent = reqHeaders.getIgnoreCase("user-agent").orEmpty()

                    // Cookies are intentionally not captured
                    val meta = StreamHeaders(
                        referer = referer,
                        origin = origin,
                        userAgent = userAgent
                    )
                    streamHeadersMap[url] = meta
                    onM3u8Found?.invoke(url, meta)
                }
            }
            lower.contains(".vtt") -> {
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

    private fun Map<String, String>.getIgnoreCase(key: String): String? {
        return entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
    }

    private fun extractOrigin(url: String): String {
        return try {
            val uri = URI(url)
            if (uri.scheme != null && uri.host != null) {
                "${uri.scheme}://${uri.host}"
            } else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractSubtitleLang(url: String): String {
        val match = Regex("[._-]([a-z]{2,3})(?:[._-]|\\.vtt)", RegexOption.IGNORE_CASE)
            .find(url)
        return match?.groupValues?.getOrNull(1)?.lowercase() ?: "unknown"
    }
}
