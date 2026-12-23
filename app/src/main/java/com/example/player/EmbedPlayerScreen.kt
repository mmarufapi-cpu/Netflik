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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
        if (cleanHost in blockedHosts) return true
        return blockedHosts.any { blocked -> cleanHost.endsWith(".$blocked") }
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

    // Keep subtitle/caption/settings menus cleanly above video play/pause/skip overlays
    // without calling stopPropagation() (preserves React 18+ delegated click handling).
    const val PLAYER_MENU_GUARD_JS = """
        (function() {
            if (window.__netflikMenuGuardApplied) return;
            window.__netflikMenuGuardApplied = true;

            var MENU_SEL = '[role="menu"], [role="dialog"], [role="listbox"], [data-radix-popper-content-wrapper], [data-floating-ui-portal], .vjs-menu, .plyr__menu__container, .jw-settings-menu, .art-setting-panel, .art-selector-list, .shaka-overflow-menu, .shaka-text-languages, .shaka-resolutions, [class*="subtitle" i][class*="menu" i], [class*="caption" i][class*="menu" i], [class*="settings" i][class*="menu" i], [class*="settings-panel" i], [class*="quality" i][class*="menu" i]';
            var PLAY_OVERLAY_SEL = '.vjs-big-play-button, .plyr__control--overlaid, .jw-display-icon-container, .jw-display, .art-state, [class*="big-play" i], [class*="center-play" i], [class*="center-controls" i], [class*="play-overlay" i]';

            function applyToDoc(doc) {
                if (!doc || !doc.head || doc.getElementById('netflik-menu-guard-style')) return;
                var st = doc.createElement('style');
                st.id = 'netflik-menu-guard-style';
                st.textContent =
                    MENU_SEL + ' { z-index: 2147483000 !important; pointer-events: auto !important; isolation: isolate !important; } ' +
                    'html[data-netflik-menu-open="1"] ' + PLAY_OVERLAY_SEL + ' { z-index: 1 !important; pointer-events: none !important; opacity: 0 !important; transition: opacity 120ms ease !important; }';
                doc.head.appendChild(st);

                function isVisibleMenu(el) {
                    if (!el || el.nodeType !== 1) return false;
                    var cs = doc.defaultView ? doc.defaultView.getComputedStyle(el) : null;
                    if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') <= 0.05) return false;
                    var r = el.getBoundingClientRect();
                    return r.width > 40 && r.height > 30;
                }

                function syncMenuFlag() {
                    try {
                        var nodes = doc.querySelectorAll(MENU_SEL);
                        var open = false;
                        for (var i = 0; i < nodes.length; i++) {
                            var n = nodes[i];
                            if (isVisibleMenu(n)) {
                                open = true;
                                break;
                            }
                        }
                        if (open) {
                            doc.documentElement.setAttribute('data-netflik-menu-open', '1');
                        } else {
                            doc.documentElement.removeAttribute('data-netflik-menu-open');
                        }
                    } catch (e) {}
                }

                var timer = null;
                function scheduleSync() {
                    if (timer) return;
                    timer = (doc.defaultView || window).setTimeout(function() {
                        timer = null;
                        syncMenuFlag();
                    }, 220);
                }

                try {
                    var obs = new MutationObserver(scheduleSync);
                    obs.observe(doc.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['hidden', 'aria-hidden', 'aria-expanded', 'data-state'] });
                } catch (e) {}
                doc.addEventListener('click', function() { setTimeout(syncMenuFlag, 60); }, true);
                syncMenuFlag();
            }

            applyToDoc(document);
            try {
                var frames = document.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                    try {
                        if (frames[i].contentDocument) applyToDoc(frames[i].contentDocument);
                        frames[i].addEventListener('load', function() {
                            try { if (this.contentDocument) applyToDoc(this.contentDocument); } catch (e) {}
                        });
                    } catch (e) {}
                }
            } catch (e) {}
        })();
    """
    // Passively observe HTML5 video playback state for unified Netflik Play/Pause UI
    const val PLAYBACK_STATE_OBSERVER_JS = """
        (function() {
            if (window.__netflikPlaybackObsApplied) return;
            window.__netflikPlaybackObsApplied = true;
            window.__netflikVideoState = 'UNKNOWN';

            function bindVideo(v) {
                if (!v || v.__netflikBound) return;
                v.__netflikBound = true;
                v.addEventListener('play', function() { window.__netflikVideoState = 'PLAYING'; });
                v.addEventListener('playing', function() { window.__netflikVideoState = 'PLAYING'; });
                v.addEventListener('pause', function() { window.__netflikVideoState = 'PAUSED'; });
                v.addEventListener('ended', function() { window.__netflikVideoState = 'PAUSED'; });
                v.addEventListener('canplay', function() {
                    if (window.__netflikVideoState === 'UNKNOWN') {
                        window.__netflikVideoState = v.paused ? 'PAUSED' : 'PLAYING';
                    }
                });
                v.addEventListener('error', function() { window.__netflikVideoState = 'DEAD_ERROR'; });
            }

            var boundCount = 0;
            function scan(doc) {
                if (!doc) return;
                try {
                    var vids = doc.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        if (!vids[i].__netflikBound) boundCount++;
                        bindVideo(vids[i]);
                    }
                    var frames = doc.querySelectorAll('iframe');
                    for (var j = 0; j < frames.length; j++) {
                        try {
                            if (frames[j].contentDocument) scan(frames[j].contentDocument);
                        } catch (e) {}
                    }
                } catch (e) {}
            }

            scan(document);
            if (boundCount === 0) {
                try {
                    var scanTimer = null;
                    var mo = new MutationObserver(function() {
                        if (scanTimer) return;
                        scanTimer = setTimeout(function() {
                            scanTimer = null;
                            scan(document);
                            if (boundCount > 0) {
                                try { mo.disconnect(); } catch (e) {}
                            }
                        }, 450);
                    });
                    mo.observe(document.documentElement, { childList: true, subtree: true });
                } catch (e) {}
            }
        })();
    """

    // Probe the active embed page to detect dead/404/empty streams vs working players
    const val PROBE_STREAM_JS = """
        (function() {
            try {
                var hasVideoError = false;
                var foundVideo = false;
                var result = null;

                function inspectDoc(doc) {
                    if (!doc) return;
                    try {
                        var vids = doc.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            var v = vids[i];
                            foundVideo = true;
                            if (v.error) {
                                hasVideoError = true;
                                continue;
                            }
                            if (!v.paused && !v.ended && v.readyState >= 2) {
                                result = 'PLAYING';
                                return;
                            }
                            if (v.paused && (v.currentTime > 0 || v.readyState >= 2)) {
                                if (!result) result = 'PAUSED';
                            } else if (v.readyState >= 1) {
                                if (!result) result = 'READY';
                            }
                        }
                        var frames = doc.querySelectorAll('iframe');
                        for (var j = 0; j < frames.length; j++) {
                            try {
                                if (frames[j].contentDocument) {
                                    inspectDoc(frames[j].contentDocument);
                                    if (result === 'PLAYING') return;
                                }
                            } catch (e) {}
                        }
                    } catch (e) {}
                }

                inspectDoc(document);
                if (result === 'PLAYING' || result === 'PAUSED' || result === 'READY') {
                    return result;
                }
                if (hasVideoError && !result) {
                    return 'DEAD_ERROR';
                }

                var deadPhrases = [
                    'video not found', 'movie not found', 'media not found', 'content not found',
                    'content not available', 'this video is unavailable', 'video is unavailable',
                    'media is unavailable', 'this one won\'t play', 'won\'t play right now',
                    'every source we have', 'failed to respond', 'all sources failed',
                    'no working source', 'no working stream', 'no sources found',
                    'no streams available', 'no stream available', 'error loading player',
                    'failed to load media', 'failed to load video', 'failed to load stream',
                    'could not load', 'couldn\'t load', 'unable to play', 'cannot play',
                    'can\'t play', 'not available right now', 'temporarily unavailable',
                    'stream not found', 'episode not found', 'source not found',
                    'source unavailable', 'sources unavailable', 'file was deleted',
                    'has been removed', 'bad gateway', 'service unavailable',
                    'origin is unreachable', 'error 404', '404 not found', 'page not found',
                    'error 500', 'error 502', 'error 503', 'error 504', '502 bad gateway',
                    '503 service', '504 gateway', 'something went wrong'
                ];

                function normalizeText(str) {
                    return (str || '')
                        .replace(/[\u2018\u2019\u02BC]/g, '\'')
                        .replace(/\s+/g, ' ')
                        .trim()
                        .toLowerCase();
                }

                function docHasDeadText(doc, docTitle) {
                    try {
                        var t = normalizeText(docTitle || doc.title || '');
                        var b = normalizeText(doc.body && doc.body.innerText ? doc.body.innerText : '');
                        var looksLikeErrorPage = b.length < 1800 ||
                            t.indexOf('404') !== -1 ||
                            t.indexOf('not found') !== -1 ||
                            t.indexOf('bad gateway') !== -1 ||
                            t.indexOf('502') !== -1 ||
                            t.indexOf('503') !== -1 ||
                            t.indexOf('504') !== -1;
                        if (!looksLikeErrorPage) return false;
                        for (var k = 0; k < deadPhrases.length; k++) {
                            if (b.indexOf(deadPhrases[k]) !== -1 || t.indexOf(deadPhrases[k]) !== -1) {
                                return true;
                            }
                        }
                        if (b.indexOf('try again') !== -1 && b.indexOf('reload player') !== -1) {
                            return true;
                        }
                        var frames = doc.querySelectorAll('iframe');
                        for (var fi = 0; fi < frames.length; fi++) {
                            try {
                                if (frames[fi].contentDocument && docHasDeadText(frames[fi].contentDocument, '')) {
                                    return true;
                                }
                            } catch (e) {}
                        }
                    } catch (e) {}
                    return false;
                }

                if (docHasDeadText(document, document.title || '')) {
                    return 'DEAD_ERROR';
                }

                var bodyText = normalizeText(document.body && document.body.innerText ? document.body.innerText : '');
                var hasLargeIframe = false;
                var allFrames = document.querySelectorAll('iframe');
                for (var f = 0; f < allFrames.length; f++) {
                    var r = allFrames[f].getBoundingClientRect();
                    var src = (allFrames[f].getAttribute('src') || '').toLowerCase();
                    if (r.width >= 180 && r.height >= 100 && src !== 'about:blank') {
                        hasLargeIframe = true;
                        break;
                    }
                }
                if (hasLargeIframe) return 'IFRAME_READY';

                if (!foundVideo && bodyText.length < 30 && allFrames.length === 0) {
                    return 'EMPTY';
                }
                return 'LOADING';
            } catch (e) {
                return 'LOADING';
            }
        })();
    """
}

enum class StreamProbeState {
    LOADING,
    READY,
    IFRAME_READY,
    PLAYING,
    PAUSED,
    DEAD_ERROR,
    EMPTY;

    companion object {
        fun fromJsValue(raw: String?): StreamProbeState {
            val clean = raw?.trim()?.removeSurrounding("\"")?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean } ?: LOADING
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbedPlayerScreen(
    embedUrl: String,
    modifier: Modifier = Modifier,
    reloadKey: Int = 0,
    playPauseSignal: Int = 0,
    probeSignal: Int = 0,
    scanTracksSignal: Int = 0,
    selectAudioSignal: Pair<Int, String> = 0 to "",
    selectSubtitleSignal: Pair<Int, String> = 0 to "",
    playbackSpeedSignal: Pair<Int, Float> = 0 to 1.0f,
    preferredAudioLang: String = "original",
    preferredSubtitleLang: String = "off",
    seekSignal: Pair<Int, Int> = 0 to 0,
    onAdBlocked: () -> Unit = {},
    onProgressChanged: (Int) -> Unit = {},
    onPageReady: () -> Unit = {},
    onPlaybackStateChanged: (Boolean) -> Unit = {},
    onProbeResult: (StreamProbeState) -> Unit = {},
    onTracksScanned: (PlayerTracksSnapshot) -> Unit = {},
    onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit = { _, _ -> },
    onHideCustomView: () -> Unit = {},
    onLoadError: (String) -> Unit = {},
) {
    // Keep currentAllowedHost fresh (normalized without leading www.) whenever the user switches embed streams
    val currentEmbedUrl by rememberUpdatedState(embedUrl)
    val currentAllowedHost by rememberUpdatedState(
        runCatching { Uri.parse(embedUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnAdBlocked by rememberUpdatedState(onAdBlocked)
    val currentOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val currentOnPageReady by rememberUpdatedState(onPageReady)
    val currentOnPlaybackStateChanged by rememberUpdatedState(onPlaybackStateChanged)
    val currentOnProbeResult by rememberUpdatedState(onProbeResult)
    val currentOnTracksScanned by rememberUpdatedState(onTracksScanned)
    val currentPreferredAudio by rememberUpdatedState(preferredAudioLang)
    val currentPreferredSub by rememberUpdatedState(preferredSubtitleLang)
    val currentOnShowCustomView by rememberUpdatedState(onShowCustomView)
    val currentOnHideCustomView by rememberUpdatedState(onHideCustomView)
    val currentOnLoadError by rememberUpdatedState(onLoadError)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(reloadKey) {
        if (reloadKey > 0) {
            webViewRef?.apply {
                stopLoading()
                loadUrl(currentEmbedUrl)
            }
        }
    }

    LaunchedEffect(playPauseSignal) {
        if (playPauseSignal > 0) {
            val js = """
                (function() {
                    var handled = false;
                    var finalState = 'TOGGLED';
                    function tryToggle(doc) {
                        if (!doc) return;
                        try {
                            var vids = doc.querySelectorAll('video');
                            for (var i = 0; i < vids.length; i++) {
                                var v = vids[i];
                                if (v.paused || v.ended) {
                                    var p = v.play();
                                    if (p && typeof p.catch === 'function') p.catch(function(){});
                                    finalState = 'PLAYING';
                                } else {
                                    v.pause();
                                    finalState = 'PAUSED';
                                }
                                handled = true;
                                return;
                            }
                            var frames = doc.querySelectorAll('iframe');
                            for (var j = 0; j < frames.length; j++) {
                                try {
                                    if (frames[j].contentDocument) {
                                        tryToggle(frames[j].contentDocument);
                                        if (handled) return;
                                    }
                                } catch (e) {}
                            }
                        } catch (e) {}
                    }
                    tryToggle(document);
                    if (!handled) {
                        var ev = new KeyboardEvent('keydown', { key: ' ', code: 'Space', keyCode: 32, which: 32, bubbles: true, cancelable: true });
                        (document.activeElement || document.body || document).dispatchEvent(ev);
                        document.dispatchEvent(ev);
                        window.dispatchEvent(ev);
                    }
                    return finalState;
                })();
            """.trimIndent()
            webViewRef?.evaluateJavascript(js) { raw ->
                when (raw?.trim()?.removeSurrounding("\"")) {
                    "PLAYING" -> currentOnPlaybackStateChanged(true)
                    "PAUSED" -> currentOnPlaybackStateChanged(false)
                }
            }
        }
    }

    LaunchedEffect(probeSignal) {
        if (probeSignal > 0) {
            webViewRef?.evaluateJavascript(AdBlocker.PROBE_STREAM_JS) { raw ->
                val state = StreamProbeState.fromJsValue(raw)
                if (state == StreamProbeState.PLAYING) {
                    currentOnPlaybackStateChanged(true)
                } else if (state == StreamProbeState.PAUSED) {
                    currentOnPlaybackStateChanged(false)
                }
                currentOnProbeResult(state)
            }
        }
    }

    LaunchedEffect(scanTracksSignal) {
        if (scanTracksSignal > 0) {
            webViewRef?.evaluateJavascript(PlayerTrackBridge.SCAN_TRACKS_JS) { raw ->
                currentOnTracksScanned(PlayerTrackBridge.parseSnapshot(raw))
            }
        }
    }

    LaunchedEffect(selectAudioSignal.first) {
        if (selectAudioSignal.first > 0 && selectAudioSignal.second.isNotBlank()) {
            webViewRef?.evaluateJavascript(
                PlayerTrackBridge.buildSelectAudioJs(selectAudioSignal.second),
                null,
            )
            webViewRef?.evaluateJavascript(PlayerTrackBridge.SCAN_TRACKS_JS) { raw ->
                currentOnTracksScanned(PlayerTrackBridge.parseSnapshot(raw))
            }
        }
    }

    LaunchedEffect(selectSubtitleSignal.first) {
        if (selectSubtitleSignal.first > 0 && selectSubtitleSignal.second.isNotBlank()) {
            webViewRef?.evaluateJavascript(
                PlayerTrackBridge.buildSelectSubtitleJs(selectSubtitleSignal.second),
                null,
            )
            webViewRef?.evaluateJavascript(PlayerTrackBridge.SCAN_TRACKS_JS) { raw ->
                currentOnTracksScanned(PlayerTrackBridge.parseSnapshot(raw))
            }
        }
    }

    LaunchedEffect(playbackSpeedSignal.first) {
        if (playbackSpeedSignal.first > 0) {
            webViewRef?.evaluateJavascript(
                PlayerTrackBridge.buildPlaybackSpeedJs(playbackSpeedSignal.second),
                null,
            )
        }
    }

    LaunchedEffect(preferredAudioLang, preferredSubtitleLang) {
        webViewRef?.evaluateJavascript(
            PlayerTrackBridge.buildLanguageLockJs(preferredAudioLang, preferredSubtitleLang),
            null,
        )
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

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    webViewRef?.evaluateJavascript(
                        "(function(){try{document.querySelectorAll('video').forEach(function(v){v.pause();});}catch(e){}})();",
                        null,
                    )
                    webViewRef?.onPause()
                }
                Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                // Some embed hosts reject WebView's default "; wv" token
                val defaultUa = settings.userAgentString
                if (!defaultUa.isNullOrBlank() && defaultUa.contains("; wv")) {
                    settings.userAgentString = defaultUa.replace("; wv", "")
                }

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
                        val url = view?.url.orEmpty()
                        if (url.isBlank() || url == "about:blank") return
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
                        val blocked = allowed != null && host != allowed && !host.endsWith(".$allowed")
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
                            val reqUrl = request.url?.toString().orEmpty()
                            if (reqUrl.isBlank() || reqUrl == "about:blank") return
                            val reqHost = request.url?.host?.lowercase()
                            val allowed = currentAllowedHost
                            if (allowed != null && reqHost != null && reqHost != allowed && !reqHost.endsWith(".$allowed")) return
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
                            val reqUrl = request.url?.toString().orEmpty()
                            if (reqUrl.isBlank() || reqUrl == "about:blank") return
                            val reqHost = request.url?.host?.lowercase()
                            val allowed = currentAllowedHost
                            if (allowed != null && reqHost != null && reqHost != allowed && !reqHost.endsWith(".$allowed")) return
                            view?.post { currentOnLoadError("HTTP ${errorResponse?.statusCode}") }
                        }
                    }

                    // Hide common overlay elements, guard menus, and observe playback after page load
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (url.isNullOrBlank() || url == "about:blank") return
                        val finishedHost = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()
                        val allowed = currentAllowedHost
                        if (allowed != null && finishedHost != null && finishedHost != allowed && !finishedHost.endsWith(".$allowed")) return
                        view?.evaluateJavascript(AdBlocker.HIDE_OVERLAYS_JS, null)
                        view?.evaluateJavascript(AdBlocker.PLAYER_MENU_GUARD_JS, null)
                        view?.evaluateJavascript(PlayerTrackBridge.SIMPLIFY_MENUS_JS, null)
                        view?.evaluateJavascript(AdBlocker.PLAYBACK_STATE_OBSERVER_JS, null)
                        view?.evaluateJavascript(
                            PlayerTrackBridge.buildLanguageLockJs(currentPreferredAudio, currentPreferredSub),
                            null,
                        )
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
                webView.clearHistory()
                webView.loadUrl("about:blank")
                webView.post {
                    if (webView.tag == embedUrl) {
                        webView.loadUrl(embedUrl)
                    }
                }
            }
        }
    )
}
