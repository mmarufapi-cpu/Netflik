package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * Configures a lightweight global Coil ImageLoader so scrolling movie grids and
 * hero banners stay smooth and low-memory on mid-range and older Android phones.
 */
class NetflikApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(SvgDecoder.Factory())
            }
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(160)
            .build()
    }
}
