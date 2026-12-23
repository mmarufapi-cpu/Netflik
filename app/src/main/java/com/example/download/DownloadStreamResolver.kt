package com.example.download

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.player.AdBlocker
import com.example.player.StreamSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Lightweight offscreen WebView sniffer that visits the title's StreamSources embed URLs
 * in order, filters ad hosts via AdBlocker, captures the first real .m3u8 (or .mp4) URL
 * plus request headers and .vtt subtitles, and probes real HLS quality variants.
 */
object DownloadStreamResolver {

    private const val PER_SOURCE_TIMEOUT_MS = 11_000L

    suspend fun resolve(
        context: Context,
        tmdbId: Int,
        imdbId: String?,
        isMovie: Boolean,
        season: Int = 1,
        episode: Int = 1,
        onStatus: (String) -> Unit = {},
    ): ResolvedDownloadStream? {
        val candidates = StreamSources.sources.mapNotNull { src ->
            if (!isMovie && src.movieOnly) return@mapNotNull null
            val idValue = when (src.idType) {
                "imdb" -> imdbId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                "tmdb" -> tmdbId.toString()
                else -> return@mapNotNull null
            }
            val url = StreamSources.getEmbedUrl(
                sourceId = src.id,
                isMovie = isMovie,
                id = idValue,
                season = season,
                episode = episode,
            ) ?: return@mapNotNull null
            src.label to url
        }

        for ((label, embedUrl) in candidates) {
            onStatus("Checking $label…")
            val sniffed = sniffSingleSource(context.applicationContext, embedUrl, label)
            if (sniffed != null) {
                onStatus("Checking qualities…")
                val qualities = HlsMovieDownloader.probeQualities(sniffed.streamUrl, sniffed.headers)
                return sniffed.copy(qualities = qualities)
            }
        }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffSingleSource(
        appContext: Context,
        embedUrl: String,
        sourceLabel: String,
    ): ResolvedDownloadStream? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val finished = AtomicBoolean(false)
            val handler = Handler(Looper.getMainLooper())
            val subtitles = java.util.Collections.synchronizedList(mutableListOf<SubtitleItem>())
            var capturedMp4: Pair<String, StreamHeaders>? = null
            var webView: WebView? = null

            fun cleanup() {
                handler.removeCallbacksAndMessages(null)
                StreamSniffer.onM3u8Found = null
                StreamSniffer.onMp4Found = null
                StreamSniffer.onSubtitleFound = null
                runCatching {
                    webView?.stopLoading()
                    webView?.loadUrl("about:blank")
                    webView?.onPause()
                    webView?.removeAllViews()
                    webView?.destroy()
                }
                webView = null
            }

            fun finish(result: ResolvedDownloadStream?) {
                if (finished.compareAndSet(false, true)) {
                    cleanup()
                    if (cont.isActive) cont.resume(result)
                }
            }

            StreamSniffer.onM3u8Found = { url, headers ->
                finish(
                    ResolvedDownloadStream(
                        streamUrl = url,
                        headers = headers.copy(
                            referer = headers.referer.ifBlank { embedUrl },
                            origin = headers.origin.ifBlank { StreamSniffer.extractOrigin(embedUrl) },
                        ),
                        subtitles = subtitles.distinctBy { it.url },
                        qualities = emptyList(),
                        sourceLabel = sourceLabel,
                    )
                )
            }

            StreamSniffer.onMp4Found = { url, headers ->
                if (capturedMp4 == null) {
                    capturedMp4 = url to headers.copy(
                        referer = headers.referer.ifBlank { embedUrl },
                        origin = headers.origin.ifBlank { StreamSniffer.extractOrigin(embedUrl) },
                    )
                }
            }

            StreamSniffer.onSubtitleFound = { url, lang ->
                if (subtitles.none { it.url == url }) {
                    subtitles.add(SubtitleItem(url = url, lang = lang))
                }
            }

            val view = runCatching {
                WebView(appContext).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString =
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            if (request == null) return null
                            if (AdBlocker.isBlocked(request.url?.host)) {
                                return AdBlocker.emptyResponse()
                            }
                            StreamSniffer.inspectRequest(request, embedUrl)
                            return null
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            // Gentle tap/play nudge so lazy embed players request their .m3u8 manifest
                            view?.evaluateJavascript(
                                """
                                (function() {
                                  try {
                                    var v = document.querySelector('video');
                                    if (v) { v.muted = true; v.play().catch(function(){}); }
                                    var btn = document.querySelector('button[class*="play"], .play-button, .vjs-big-play-button, #play');
                                    if (btn) btn.click();
                                  } catch(e) {}
                                })();
                                """.trimIndent(),
                                null,
                            )
                        }
                    }
                    loadUrl(embedUrl)
                }
            }.getOrNull()

            if (view == null) {
                finish(null)
                return@suspendCancellableCoroutine
            }
            webView = view

            val timeoutRunnable = Runnable {
                val mp4 = capturedMp4
                if (mp4 != null) {
                    finish(
                        ResolvedDownloadStream(
                            streamUrl = mp4.first,
                            headers = mp4.second,
                            subtitles = subtitles.distinctBy { it.url },
                            qualities = emptyList(),
                            sourceLabel = sourceLabel,
                        )
                    )
                } else {
                    finish(null)
                }
            }
            handler.postDelayed(timeoutRunnable, PER_SOURCE_TIMEOUT_MS)

            cont.invokeOnCancellation {
                handler.post { cleanup() }
            }
        }
    }
}
