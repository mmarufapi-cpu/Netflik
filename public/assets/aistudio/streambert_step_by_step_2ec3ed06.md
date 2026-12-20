# Android App Integration Guide (Step-by-Step)

> All code and comments in this file are in English. Follow one step at a time.

## Step 1: Permissions and Dependencies

Add the internet permission to `AndroidManifest.xml`:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

Add these dependencies to your module `build.gradle.kts` (adjust versions to match your project):

```kotlin
implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("io.coil-kt:coil-compose:2.6.0")
implementation("androidx.datastore:datastore-preferences:1.1.1")
```

## Step 2: TMDB API Endpoints Reference

```javascript
// Base URLs
const TMDB_BASE = "https://api.themoviedb.org/3";
const IMG_BASE = "https://image.tmdb.org/t/p";
const ANILIST_API = "https://graphql.anilist.co";

// HomePage - Top Rated Movies and TV (merged and interleaved)
Promise.all([
  tmdbFetch("/movie/top_rated?page=1", apiKey),
  tmdbFetch("/tv/top_rated?page=1", apiKey),
]).then(([moviesData, tvData]) => {
  const movies = (moviesData.results || []).slice(0, 8).map((i) => ({ ...i, media_type: "movie" }));
  const tv = (tvData.results || []).slice(0, 8).map((i) => ({ ...i, media_type: "tv" }));
  const merged = [];
  const max = Math.max(movies.length, tv.length);
  for (let i = 0; i < max; i++) {
    if (movies[i]) merged.push(movies[i]);
    if (tv[i]) merged.push(tv[i]);
  }
  setTopRatedItems(merged);
});

// HomePage - Recommendations with fallback to /similar
const getRecommendations = async (type, sourceId, apiKey) => {
  const data = await tmdbFetch(`/${type}/${sourceId}/recommendations`, apiKey);
  const results = (data.results || []).map((i) => ({ ...i, media_type: type }));
  if (results.length > 0) return results;
  const fallback = await tmdbFetch(`/${type}/${sourceId}/similar`, apiKey);
  return (fallback.results || []).map((i) => ({ ...i, media_type: type }));
};

// SearchModal - Global multi search (excluding person entries)
const data = await tmdbFetch(`/search/multi?query=${encodeURIComponent(query)}&page=1`, apiKey);
const results = (data.results || []).filter((r) => r.media_type !== "person").slice(0, 12);

// Trending endpoints
// Movies: /trending/movie/week
// TV:     /trending/tv/week
```

## Step 3: StreamSources.kt

```kotlin
import android.net.Uri

data class PlayerSource(
    val id: String,
    val label: String,
    val idType: String = "tmdb", // "tmdb", "imdb", or "kinopoisk"
    val movieOnly: Boolean = false,
    val params: Map<String, String> = emptyMap(),
    val movieUrl: (String) -> String,
    val tvUrl: ((String, Int, Int) -> String)? = null,
)

object StreamSources {
    const val TMDB_BASE = "https://api.themoviedb.org/3"
    const val TMDB_IMG_BASE = "https://image.tmdb.org/t/p/w500"
    const val TMDB_BACKDROP_BASE = "https://image.tmdb.org/t/p/original"
    const val ANILIST_API = "https://graphql.anilist.co"

    // Replace with your own free TMDB Read Access Token
    const val TMDB_READ_TOKEN = "PASTE_YOUR_TMDB_READ_ACCESS_TOKEN_HERE"

    val sources = listOf(
        PlayerSource(
            id = "vidrift",
            label = "Source 1",
            params = mapOf("title" to "true", "hide" to "next,episodes,cast"),
            movieUrl = { id -> "https://embed.vidrift.net/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://embed.vidrift.net/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidsrc",
            label = "Source 2",
            params = mapOf("autoplay" to "1"),
            movieUrl = { id -> "https://vsembed.su/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://vsembed.su/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidfast",
            label = "Source 3",
            params = mapOf(
                "autoPlay" to "true",
                "poster" to "true",
                "title" to "true",
                "pip" to "hide"
            ),
            movieUrl = { id -> "https://vidfast.vc/movie/$id" },
            tvUrl = { id, s, e -> "https://vidfast.vc/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidlove",
            label = "Source 4",
            params = mapOf(
                "autoplay" to "true",
                "autonext" to "false",
                "hidenextbutton" to "true"
            ),
            movieUrl = { id -> "https://player.vidlove.cc/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://player.vidlove.cc/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "aether",
            label = "Source 5",
            movieUrl = { id -> "https://aether.ist/media/tmdb-movie-$id" },
            tvUrl = { id, s, e -> "https://aether.ist/media/tmdb-tv-$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidnest",
            label = "Source 6",
            movieUrl = { id -> "https://vidnest.fun/movie/$id" },
            tvUrl = { id, s, e -> "https://vidnest.fun/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "devideosrc",
            label = "Source 7 (DE)",
            idType = "imdb",
            params = mapOf("autoplay" to "1", "muted" to "0"),
            movieUrl = { imdbId -> "https://devideosrc.co/custom/movie/$imdbId" },
            tvUrl = { imdbId, s, e -> "https://devideosrc.co/custom/serial/$imdbId/$s/$e" }
        ),
        PlayerSource(
            id = "frembed",
            label = "Source 8 (FR)",
            movieUrl = { id -> "https://frembed.uno/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://frembed.uno/embed/serie/$id?sa=$s&epi=$e" }
        ),
        PlayerSource(
            id = "kinohub",
            label = "Source 9 (RU)",
            idType = "kinopoisk",
            movieOnly = true,
            movieUrl = { kpId -> "https://on.kinohub.vip/movie/$kpId" }
        )
    )

    fun getEmbedUrl(
        sourceId: String,
        isMovie: Boolean,
        id: String,
        season: Int = 1,
        episode: Int = 1
    ): String? {
        val src = sources.find { it.id == sourceId } ?: sources.first()
        val base = if (isMovie) {
            src.movieUrl(id)
        } else {
            src.tvUrl?.invoke(id, season, episode) ?: return null
        }

        val builder = Uri.parse(base).buildUpon()
        src.params.forEach { (k, v) -> builder.appendQueryParameter(k, v) }
        return builder.build().toString()
    }
}
```

## Step 4: EmbedPlayerScreen.kt (WebView + AdBlocker)

```kotlin
import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
fun EmbedPlayerScreen(embedUrl: String) {
    val allowedHost = Uri.parse(embedUrl).host?.lowercase()

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                // Block popup windows
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false

                // Block unwanted automatic file downloads
                setDownloadListener { _, _, _, _, _ -> }

                webChromeClient = WebChromeClient()

                webViewClient = object : WebViewClient() {
                    // Block ad and tracker network requests
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val host = request?.url?.host
                        if (AdBlocker.isBlocked(host)) {
                            return AdBlocker.emptyResponse()
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    // Block redirects to external ad domains
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val host = request?.url?.host?.lowercase() ?: return true
                        if (AdBlocker.isBlocked(host)) return true
                        return allowedHost != null && !host.endsWith(allowedHost)
                    }

                    // Hide common overlay elements after page load
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(AdBlocker.HIDE_OVERLAYS_JS, null)
                    }
                }

                loadUrl(embedUrl)
            }
        },
        update = { webView ->
            if (webView.url != embedUrl) {
                webView.loadUrl(embedUrl)
            }
        }
    )
}
```
