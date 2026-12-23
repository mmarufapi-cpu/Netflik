package com.example.ui.theme

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.compositionLocalOf

/**
 * Lightweight hardware capability helper used to tune memory caches, decoding,
 * playback buffering, and GPU-heavy decorative animations for low-RAM TV boxes,
 * older phones, and budget tablets/Chromebooks without degrading flagship quality.
 */
object DevicePerformance {
    @Volatile
    private var cachedIsLowEnd: Boolean? = null

    private const val LOW_RAM_BYTES_THRESHOLD = 2_500_000_000L // ~2.5 GB total RAM
    private const val LOW_HEAP_CLASS_MB = 192

    fun isLowEndDevice(context: Context): Boolean {
        cachedIsLowEnd?.let { return it }
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowEnd = if (am != null) {
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            am.isLowRamDevice ||
                (memInfo.totalMem in 1..LOW_RAM_BYTES_THRESHOLD) ||
                (memInfo.totalMem <= 0L && am.memoryClass <= LOW_HEAP_CLASS_MB)
        } else {
            false
        }
        cachedIsLowEnd = isLowEnd
        return isLowEnd
    }
}

val LocalIsLowEndDevice = compositionLocalOf { false }
