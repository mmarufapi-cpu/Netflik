package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PreferencesRepository
import com.example.download.MovieDownloadService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.util.Calendar

/**
 * Schedules and delivers tasteful daily local engagement reminders using AlarmManager
 * (inexact repeating, zero extra libraries, zero exact-alarm permission required).
 */
class EngagementReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = PreferencesRepository(context)
            val enabled = runCatching { runBlocking { prefs.engagementRemindersEnabled.first() } }.getOrDefault(true)
            if (enabled) EngagementReminderScheduler.schedule(context)
            return
        }
        if (action != ACTION_SHOW_REMINDER) return

        val prefs = PreferencesRepository(context)
        val enabled = runCatching { runBlocking { prefs.engagementRemindersEnabled.first() } }.getOrDefault(true)
        if (!enabled) return

        // Respect Android 13+ notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        // Skip if the user opened the app recently (within 18 hours)
        val lastOpen = runCatching { runBlocking { prefs.lastAppOpenMs.first() } }.getOrDefault(0L)
        val now = System.currentTimeMillis()
        if (lastOpen > 0L && (now - lastOpen) < MIN_GAP_AFTER_OPEN_MS) return

        // Rotate across varied, natural prompts so notifications never feel repetitive
        val lastIdx = runCatching { runBlocking { prefs.lastReminderIndex.first() } }.getOrDefault(-1)
        val nextIdx = (lastIdx + 1) % PROMPTS.size
        val prompt = PROMPTS[nextIdx]
        runCatching { runBlocking { prefs.setLastReminderIndex(nextIdx) } }

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            when (prompt.target) {
                ReminderTarget.TV -> putExtra(EXTRA_OPEN_TV_MODE, true)
                ReminderTarget.DOWNLOADS -> putExtra(MovieDownloadService.EXTRA_OPEN_DOWNLOADS, true)
                ReminderTarget.HOME -> putExtra(EXTRA_OPEN_HOME, true)
            }
        }
        val contentPending = PendingIntent.getActivity(
            context,
            REMINDER_NOTIF_ID + nextIdx,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isDark = resolveIsDarkTheme(context, prefs)
        val largeIcon = loadBrandLogoBitmap(context, isDark)

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS_ID)
            .setSmallIcon(R.drawable.ic_stat_netflik)
            .setColor(NETFLIK_RED)
            .setSubText(prompt.subLabel)
            .setContentTitle(prompt.title)
            .setContentText(prompt.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(prompt.body))
            .setLargeIcon(largeIcon)
            .setContentIntent(contentPending)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching { nm.notify(REMINDER_NOTIF_ID, notification) }
    }

    private fun resolveIsDarkTheme(context: Context, prefs: PreferencesRepository): Boolean {
        val mode = runCatching { runBlocking { prefs.themeMode.first() } }.getOrDefault("dark")
        return when (mode.lowercase()) {
            "light" -> false
            "system" -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
            else -> true
        }
    }

    private fun loadBrandLogoBitmap(context: Context, isDark: Boolean): Bitmap? = runCatching {
        val raw = BitmapFactory.decodeResource(context.resources, R.drawable.logo_netflik_n) ?: return@runCatching null
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFF141418.toInt() else 0xFFF2F2F7.toInt()
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = if (isDark) 0x26FFFFFF else 0x1A000000
        }
        val rect = RectF(1.5f, 1.5f, size - 1.5f, size - 1.5f)
        canvas.drawRoundRect(rect, 38f, 38f, bgPaint)
        canvas.drawRoundRect(rect, 38f, 38f, strokePaint)
        val pad = 32f
        val dst = RectF(pad, pad, size - pad, size - pad)
        canvas.drawBitmap(raw, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (!raw.isRecycled) raw.recycle()
        out
    }.getOrNull()

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_REMINDERS_ID,
                "Picks & Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Occasional movie night picks, trending shows, and live TV reminders."
                enableLights(true)
                lightColor = NETFLIK_RED
            }
            nm.createNotificationChannel(channel)
        }
    }

    private enum class ReminderTarget { HOME, TV, DOWNLOADS }

    private data class ReminderPrompt(
        val subLabel: String,
        val title: String,
        val body: String,
        val target: ReminderTarget,
    )

    companion object {
        const val CHANNEL_REMINDERS_ID = "netflik_engagement_reminders"
        const val ACTION_SHOW_REMINDER = "com.example.action.SHOW_ENGAGEMENT_REMINDER"
        const val EXTRA_OPEN_HOME = "extra_open_home"
        const val EXTRA_OPEN_TV_MODE = "extra_open_tv_mode"
        private const val REMINDER_NOTIF_ID = 7001
        private const val NETFLIK_RED = 0xFFE50914.toInt()
        private const val MIN_GAP_AFTER_OPEN_MS = 8L * 60L * 60L * 1000L

        private val PROMPTS = listOf(
            ReminderPrompt(
                subLabel = "Tonight's pick",
                title = "Ready for a movie night?",
                body = "Fresh trending movies and top-rated shows are waiting for you.",
                target = ReminderTarget.HOME,
            ),
            ReminderPrompt(
                subLabel = "Live TV",
                title = "Channels are live right now",
                body = "Jump into Live TV for sports, news, and entertainment.",
                target = ReminderTarget.TV,
            ),
            ReminderPrompt(
                subLabel = "For you",
                title = "Continue where you left off",
                body = "Pick up your latest watch or explore something new today.",
                target = ReminderTarget.HOME,
            ),
            ReminderPrompt(
                subLabel = "Trending",
                title = "New titles are climbing today",
                body = "Check out official trailers and what everyone is watching right now.",
                target = ReminderTarget.HOME,
            ),
            ReminderPrompt(
                subLabel = "Offline",
                title = "Watching on the go?",
                body = "Check your saved downloads or grab something for later.",
                target = ReminderTarget.DOWNLOADS,
            ),
            ReminderPrompt(
                subLabel = "Fresh picks",
                title = "Something great is playing",
                body = "Explore top-rated movies, series, and live channels in seconds.",
                target = ReminderTarget.HOME,
            ),
        )
    }
}

object EngagementReminderScheduler {
    private const val REQUEST_CODE = 7100

    fun schedule(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = reminderPendingIntent(context)

        // Fire roughly every 12 hours starting at the next 10:00 AM or 8:00 PM local slot
        val cal = Calendar.getInstance().apply {
            val nowMs = System.currentTimeMillis()
            val morning = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val evening = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            timeInMillis = when {
                morning.timeInMillis > nowMs + 60_000L -> morning.timeInMillis
                evening.timeInMillis > nowMs + 60_000L -> evening.timeInMillis
                else -> {
                    morning.add(Calendar.DAY_OF_YEAR, 1)
                    morning.timeInMillis
                }
            }
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            AlarmManager.INTERVAL_HALF_DAY,
            pending,
        )
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(reminderPendingIntent(context))
    }

    private fun reminderPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, EngagementReminderReceiver::class.java).apply {
            action = EngagementReminderReceiver.ACTION_SHOW_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
