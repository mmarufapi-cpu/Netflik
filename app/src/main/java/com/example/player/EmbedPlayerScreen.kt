package com.example.player

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

object AdBlocker {
    // Domain list derived from Streambert BLOCKED_HOSTS
    private val blockedHosts = setOf(
        "google-analytics.com",
        "analytics.google.com",
        "googletagmanager.com",
        "googletagservices.com",
        "doubleclick.net",
        "adservice.google.com",
        "adservice.google.de",
        "pagead2.googlesyndication.com",
        "stats.g.doubleclick.net",
        "fonts.googleapis.com",
        "fonts.gstatic.com",
        "googleapis.com",
        "gstatic.com",
        "cdn.adx1.com",
        "intelligenceadx.com",
        "adsco.re",
        "mc.yandex.com",
        "mc.yandex.ru",
        "bvtpk.com",
        "my.rtmark.net",
        "b7510.com",
        "gt.unbrownunflat.com",
        "im.malocacomals.com",
        "users.videasy.net",
        "nf.sixmossin.com",
        "realizationnewestfangs.com",
        "acscdn.com",
        "lt.taloseempest.com",
        "pl26708123.profitableratecpm.com",
        "preferencenail.com",
        "protrafficinspector.com",
        "s10.histats.com",
        "weirdopt.com",
        "cloudflareinsights.com",
        "kettledroopingcontinuation.com",
        "wayfarerorthodox.com",
        "woxaglasuy.net",
        "adeptspiritual.com",
        "www.calculating-laugh.com",
        "amavhxdlofklxjg.xyz",
        "7jtjubf8p5kq7x3z2.u3qleufcm6vure326ktfpbj.cfd",
        "5mq.get64t9vqg8pnbex1y463o.rest",
        "usrpubtrk.com",
        "adexchangeclear.com",
        "rzjzjnavztycv.online",
        "tmstr4.cloudnestra.com",
        "tmstr4.neonhorizonworkshops.com",
        "hameltnoummos.com",
        "ancillammmm.com",
        "hubeamily.com",
        "llvpn.com",
        "americanacademyofthermology.org",
        "d2pf0ys5xus6n.cloudfront.net",
        "gillyspencie.com",
        "soakysecrets.com",
        "mdstats.info",
        "ads-twitter.com",
        "connatix.com",
        "imasdk.googleapis.com",
        "jwpltx.com",
        "improving.duckduckgo.com",
        "openfpcdn.io",
        "phruk.org",
        "welcomingexpulsion.com",
        "pgo99.com",
        "todditehexarch.com",
        "uniolaicecaps.com",
        "alloha.tv",
        "pc.alloviewroll.com",
        "yadro.ru",
        "getaim.org",
        "myangular.life",
        "rstprgapipt.com",
        "veselchaga.link",
        "webvisor.org",
        "datariaarpent.com",
        "gamesrevenue.com",
        "73ed366d3137ec936bd60b1184467776.com",
        "shankedunwindy.cyou",
        "908df012d9bb72e6d26b41054588d758.com",
        "asemquips.cfd",
        "epicgameshubham.com",
        "tantrajoni.cfd",
        "thatdisform.cyou",
        "vdrk.site",
        "aarems.org",
        "aerionvel.com",
        "cdn4ads.com",
        "directyp.org",
        "fakerstoterframing.qpon",
        "karthliunstagy.com",
        "nresystems.com",
        "sainwertapr.com",
        "pxltag.com",
        "runative-syndicate.com",
        "saidairakas.com",
        "coiffesreal.qpon",
        "solarcyclonesky.com",
        "bawrelcuttail.com",
        "tabaxirethnize.cyou",
        "thyriswh.cyou",
        "ukankingwithea.com",
        "uuidksinc.net",
        "blockadsnot.com",
        "canseealltheugline.org",
        "eifitcannotke.org",
        "embercascademaple.com",
        "bancadeltempoidea.org",
        "1158060716.rsc.cdn77.org",
        "facebook.com",
        "tryedesign.com",
        "ahacdn.me",
        "autorepairworcester.com",
        "aelwynvel.com",
        "cometslourdy.cfd",
        "pusleybrand.cyou",
        "luugy.com",
        "nimbusgrovelodge.com",
        "brushetenglandagacant.qpon",
        "hyaloidsatury.com",
        "stummelbeelbow.com",
        "mgid.com",
        "deedwaifpleas.org",
        "pushaffiliate.net",
        "imp-mintads.site",
        "oceanicdreamcove.com",
        "xadsmart.com",
        "srvqk3.com",
        "1376341044.rsc.cdn77.org",
        "adright.xml-v4.ak-is2.net",
        "csp-reporting.cloudflare.com",
        "cysyjucymudity.com",
        "pncloudfl.com",
        "cruzswim.org",
        "darnobedienceupscale.com",
        "derricknationtop.com",
        "e89d45b16370ee7e43daeaf6ce8d9547.com",
        "tsyndicate.com",
        "rapidadexchange.com",
        "cepesbritons.qpon",
        "sarplerlacunes.qpon",
        "usrpubtrck.com",
        "ixiondartman.com",
        "varnishtala.cyou",
        "1037973644.rsc.cdn77.org",
        "cdn.pncloudfl.com.cdn.cloudflare.net"
    )

    fun isBlocked(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val cleanHost = host.lowercase()
        return blockedHosts.any { blocked ->
            cleanHost == blocked || cleanHost.endsWith(".$blocked")
        }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    // Inject CSS to hide common popup and ad overlays
    const val HIDE_OVERLAYS_JS = """
        (function() {
            var style = document.createElement('style');
            style.innerHTML = '.popup-selector, #overlay-id, [class*="popup-ad"], [id*="popup-ad"], .ad-banner, .adsbygoogle { display: none !important; visibility: hidden !important; pointer-events: none !important; }';
            document.head.appendChild(style);
        })();
    """
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbedPlayerScreen(
    embedUrl: String,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
    seekSignal: Pair<Int, Int> = 0 to 0,
    onAdBlocked: () -> Unit = {},
    onProgressChanged: (Int) -> Unit = {},
    onPageReady: () -> Unit = {},
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit = { _, _ -> },
    onHideCustomView: () -> Unit = {},
    onLoadError: (String) -> Unit = {},
) {
    // Keep currentAllowedHost fresh whenever the user switches embed sources
    val currentAllowedHost by rememberUpdatedState(Uri.parse(embedUrl).host?.lowercase())
    val currentOnAdBlocked by rememberUpdatedState(onAdBlocked)
    val currentOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val currentOnPageReady by rememberUpdatedState(onPageReady)
    val currentOnShowCustomView by rememberUpdatedState(onShowCustomView)
    val currentOnHideCustomView by rememberUpdatedState(onHideCustomView)
    val currentOnLoadError by rememberUpdatedState(onLoadError)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(reloadKey) {
        if (reloadKey > 0) {
            webViewRef?.reload()
        }
    }

    LaunchedEffect(seekSignal.first) {
        val delta = seekSignal.second
        if (seekSignal.first > 0 && delta != 0) {
            val key = if (delta < 0) "ArrowLeft" else "ArrowRight"
            val keyCode = if (delta < 0) 37 else 39
            val js = """
                (function() {
                    var delta = $delta;
                    var seeked = false;
                    function trySeek(doc) {
                        try {
                            var vids = doc.querySelectorAll('video');
                            for (var i = 0; i < vids.length; i++) {
                                var v = vids[i];
                                var d = isFinite(v.duration) && v.duration > 0 ? v.duration : 1e9;
                                v.currentTime = Math.max(0, Math.min(d, (v.currentTime || 0) + delta));
                                seeked = true;
                            }
                            var frames = doc.querySelectorAll('iframe');
                            for (var j = 0; j < frames.length; j++) {
                                try {
                                    if (frames[j].contentDocument) trySeek(frames[j].contentDocument);
                                } catch (e) {}
                            }
                        } catch (e) {}
                    }
                    trySeek(document);
                    if (!seeked) {
                        var ev = new KeyboardEvent('keydown', { key: '$key', code: '$key', keyCode: $keyCode, which: $keyCode, bubbles: true, cancelable: true });
                        (document.activeElement || document).dispatchEvent(ev);
                        document.dispatchEvent(ev);
                        window.dispatchEvent(ev);
                    }
                })();
            """.trimIndent()
            webViewRef?.evaluateJavascript(js, null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                onPause()
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(android.graphics.Color.BLACK)

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.allowContentAccess = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                runCatching {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                }

                // Block popup windows
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false

                // Block unwanted automatic file downloads
                setDownloadListener { _, _, _, _, _ -> }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        currentOnProgressChanged(newProgress)
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view != null && callback != null) {
                            currentOnShowCustomView(view, callback)
                        }
                    }

                    override fun onHideCustomView() {
                        currentOnHideCustomView()
                    }
                }

                webViewClient = object : WebViewClient() {
                    // Block ad and tracker network requests
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val host = request?.url?.host
                        if (AdBlocker.isBlocked(host)) {
                            view?.post { currentOnAdBlocked() }
                            return AdBlocker.emptyResponse()
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    // Block redirects to external ad domains and non-http schemes; allow player internal subframes
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase()
                        if (scheme != "http" && scheme != "https") return true

                        val host = request.url?.host?.lowercase() ?: return true
                        if (AdBlocker.isBlocked(host)) {
                            currentOnAdBlocked()
                            return true
                        }
                        if (!request.isForMainFrame) {
                            return false
                        }
                        val allowed = currentAllowedHost
                        val blocked = allowed != null && !host.endsWith(allowed)
                        if (blocked) {
                            currentOnAdBlocked()
                        }
                        return blocked
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            val msg = error?.description?.toString().orEmpty().ifBlank { "Stream failed" }
                            view?.post { currentOnLoadError(msg) }
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                            view?.post { currentOnLoadError("HTTP ${errorResponse?.statusCode}") }
                        }
                    }

                    // Hide common overlay elements after page load
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(AdBlocker.HIDE_OVERLAYS_JS, null)
                        view?.post { currentOnPageReady() }
                    }
                }

                tag = embedUrl
                loadUrl(embedUrl)
                webViewRef = this
            }
        },
        update = { webView ->
            webViewRef = webView
            if (webView.tag != embedUrl) {
                webView.tag = embedUrl
                webView.stopLoading()
                webView.loadUrl(embedUrl)
            }
        }
    )
}
