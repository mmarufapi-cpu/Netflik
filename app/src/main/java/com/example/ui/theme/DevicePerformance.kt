package com.example.ui.theme

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.compositionLocalOf

/**
 * Lightweight hardware capability helper used to tune memory caches, decoding,
 * playback buffering, and GPU-heavy decorative animations for low-RAM TV boxes,
 * older phones, and budget tablets/Chromebooks without degrading flagship quality.
 */
object DevicePerformance {
    @Volatile
    private var cachedIsLowEnd: Boolean? = null

    @Volatile
    private var cachedIsTv: Boolean? = null

    @Volatile
    private var cachedIsTvOrChromebook: Boolean? = null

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

    fun isTelevisionDevice(context: Context): Boolean {
        cachedIsTv?.let { return it }
        val appContext = context.applicationContext
        val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val result = isTvMode || hasLeanback
        cachedIsTv = result
        return result
    }

    fun isTvOrChromebookDevice(context: Context): Boolean {
        cachedIsTvOrChromebook?.let { return it }
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTv = isTelevisionDevice(appContext)
        val isChromeOs = pm.hasSystemFeature("org.chromium.arc") ||
            pm.hasSystemFeature("org.chromium.arc.device_management")
        val isDesktopPc = pm.hasSystemFeature("android.hardware.type.pc") ||
            uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_DESK
        val result = isTv || isChromeOs || isDesktopPc
        cachedIsTvOrChromebook = result
        return result
    }
}

val LocalIsLowEndDevice = compositionLocalOf { false }
val LocalIsTelevisionDevice = compositionLocalOf { false }
val LocalIsTvOrChromebookDevice = compositionLocalOf { false }
