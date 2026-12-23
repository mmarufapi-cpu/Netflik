package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.download.HlsMovieDownloader
import com.example.ui.theme.DevicePerformance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Configures an adaptive global Coil ImageLoader (scaled RAM/disk caches, RGB_565 on low-RAM
 * hardware, connection pooling, redirects & SVG support) so TMDB posters, episode stills, cast
 * photos, and channel logos load quickly without exhausting memory on low-end TV boxes or older
 * Android phones. Also warms lightweight brand drawables and initializes downloads off the main thread.
 */
class NetflikApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Keep cold launch main-thread path ultra-light on slow CPUs / TV boxes
        appScope.launch {
            HlsMovieDownloader.init(this@NetflikApplication)
        }
        prewarmUiBrandAssets()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { imageLoader.memoryCache?.trimMemory(level) }
        }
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
        val isLowEnd = DevicePerformance.isLowEndDevice(this)
        val dispatcher = Dispatcher().apply {
            maxRequests = if (isLowEnd) 16 else 48
            maxRequestsPerHost = if (isLowEnd) 6 else 16
        }
        val connectionPool = if (isLowEnd) {
            ConnectionPool(6, 90, TimeUnit.SECONDS)
        } else {
            ConnectionPool(16, 2, TimeUnit.MINUTES)
        }
        val okHttpClient = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(connectionPool)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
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
                    .maxSizePercent(if (isLowEnd) 0.15 else 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(if (isLowEnd) 48L * 1024L * 1024L else 96L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(isLowEnd)
            .components {
                add(SvgDecoder.Factory())
            }
            .respectCacheHeaders(false)
            .crossfade(if (isLowEnd) 0 else 150)
            .build()
    }
}
