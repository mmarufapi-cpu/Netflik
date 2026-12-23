package com.example

import android.app.Application
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.download.HlsMovieDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Configures a reliable global Coil ImageLoader (proper timeouts, redirects & User-Agent)
 * so TMDB posters, episode stills, cast photos, and SVG/PNG channel logos load consistently,
 * and pre-warms lightweight UI-only brand drawables at launch for instant rendering.
 */
class NetflikApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        HlsMovieDownloader.init(this)
        prewarmUiBrandAssets()
    }

    private fun prewarmUiBrandAssets() {
        val drawables = listOf(
            R.drawable.logo_netflik_n,
            R.drawable.logo_netflik_wordmark,
            R.drawable.logo_netflik_wordmark_light,
            R.drawable.logo_netflik_tv,
            R.drawable.logo_netflik_tv_light,
        )
        appScope.launch {
            drawables.forEach { resId ->
                runCatching { ContextCompat.getDrawable(this@NetflikApplication, resId) }
                runCatching {
                    val req = ImageRequest.Builder(this@NetflikApplication)
                        .data(resId)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .build()
                    imageLoader.enqueue(req)
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        }
        val okHttpClient = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .build()
                chain.proceed(req)
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(SvgDecoder.Factory())
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }
}
