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
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ReleaseReminderEntry(
    val uniqueKey: String,
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val releaseDate: String?,
    val triggerAtMs: Long,
)

/**
 * Persists user-requested release reminders for upcoming movies/series and delivers
 * a local notification on release day (restored automatically after reboot).
 * Uses AlarmManager.setAndAllowWhileIdle so no exact-alarm permission is required.
 */
class ReleaseReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            ReleaseReminderStore.rescheduleAll(context)
            return
        }
        if (action != ACTION_NOTIFY_RELEASE) return

        val uniqueKey = intent.getStringExtra(EXTRA_UNIQUE_KEY) ?: return
        val entry = ReleaseReminderStore.findByKey(context, uniqueKey) ?: return
        // Remove delivered reminder so it never fires twice
        ReleaseReminderStore.remove(context, uniqueKey, cancelAlarm = false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val encodedTitle = Uri.encode(entry.title)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            this.action = Intent.ACTION_VIEW
            data = Uri.parse("netflik://watch?type=${entry.mediaType}&id=${entry.tmdbId}&title=$encodedTitle")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            entry.uniqueKey.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bodyText = if (entry.mediaType == "tv") {
            "${entry.title} premieres today. Tap to check it out on Netflik."
        } else {
            "${entry.title} releases today. Tap to check it out on Netflik."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_RELEASE_ID)
            .setSmallIcon(R.drawable.ic_stat_netflik)
            .setColor(NETFLIK_RED)
            .setSubText("Release Alert")
            .setContentTitle("${entry.title} is out now")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(contentPending)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching { nm.notify(NOTIF_BASE_ID + (entry.uniqueKey.hashCode() and 0x0FFF), notification) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_RELEASE_ID,
                "Release Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notifications when upcoming movies or shows you followed are released."
                enableLights(true)
                lightColor = NETFLIK_RED
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_RELEASE_ID = "netflik_release_alerts"
        const val ACTION_NOTIFY_RELEASE = "com.example.action.NOTIFY_UPCOMING_RELEASE"
        const val EXTRA_UNIQUE_KEY = "extra_unique_key"
        private const val NOTIF_BASE_ID = 8000
        private const val NETFLIK_RED = 0xFFE50914.toInt()
    }
}

object ReleaseReminderStore {
    private const val PREFS_NAME = "netflik_release_reminders"
    private const val KEY_ENTRIES = "entries_json"

    fun isScheduled(context: Context, uniqueKey: String): Boolean {
        return loadAll(context).any { it.uniqueKey == uniqueKey }
    }

    fun findByKey(context: Context, uniqueKey: String): ReleaseReminderEntry? {
        return loadAll(context).firstOrNull { it.uniqueKey == uniqueKey }
    }

    /**
     * Saves a reminder and schedules an AlarmManager notification for 9:00 AM local time
     * on the release date when a valid future date is known.
     * Returns the scheduled trigger time in millis (0L if date is TBD).
     */
    fun schedule(context: Context, item: MediaItem): Long {
        val triggerMs = computeReleaseTriggerMs(item.releaseDate)
        val entry = ReleaseReminderEntry(
            uniqueKey = item.uniqueKey,
            tmdbId = item.id,
            mediaType = item.mediaType,
            title = item.title,
            releaseDate = item.releaseDate,
            triggerAtMs = triggerMs,
        )
        val updated = loadAll(context).filterNot { it.uniqueKey == entry.uniqueKey } + entry
        saveAll(context, updated)
        if (triggerMs > System.currentTimeMillis()) {
            scheduleAlarm(context, entry)
        }
        return triggerMs
    }

    fun remove(context: Context, uniqueKey: String, cancelAlarm: Boolean = true) {
        val updated = loadAll(context).filterNot { it.uniqueKey == uniqueKey }
        saveAll(context, updated)
        if (cancelAlarm) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            am.cancel(buildPendingIntent(context, uniqueKey))
        }
    }

    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        val all = loadAll(context)
        val kept = mutableListOf<ReleaseReminderEntry>()
        for (entry in all) {
            if (entry.triggerAtMs == 0L) {
                kept.add(entry)
            } else if (entry.triggerAtMs > now) {
                kept.add(entry)
                scheduleAlarm(context, entry)
            }
        }
        if (kept.size != all.size) {
            saveAll(context, kept)
        }
    }

    private fun computeReleaseTriggerMs(releaseDate: String?): Long {
        val raw = releaseDate?.trim()?.take(10) ?: return 0L
        if (raw.length != 10 || raw[4] != '-' || raw[7] != '-') return 0L
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
            }.parse(raw)
        }.getOrNull() ?: return 0L
        val cal = Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return if (cal.timeInMillis > System.currentTimeMillis()) cal.timeInMillis else 0L
    }

    private fun scheduleAlarm(context: Context, entry: ReleaseReminderEntry) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = buildPendingIntent(context, entry.uniqueKey)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.triggerAtMs, pending)
        } else {
            am.set(AlarmManager.RTC_WAKEUP, entry.triggerAtMs, pending)
        }
    }

    private fun buildPendingIntent(context: Context, uniqueKey: String): PendingIntent {
        val intent = Intent(context, ReleaseReminderReceiver::class.java).apply {
            action = ReleaseReminderReceiver.ACTION_NOTIFY_RELEASE
            putExtra(ReleaseReminderReceiver.EXTRA_UNIQUE_KEY, uniqueKey)
        }
        return PendingIntent.getBroadcast(
            context,
            uniqueKey.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun loadAll(context: Context): List<ReleaseReminderEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("uniqueKey").takeIf { it.isNotBlank() } ?: continue
                    add(
                        ReleaseReminderEntry(
                            uniqueKey = key,
                            tmdbId = obj.optInt("tmdbId"),
                            mediaType = obj.optString("mediaType", "movie"),
                            title = obj.optString("title", "Upcoming title"),
                            releaseDate = obj.optString("releaseDate").takeIf { it.isNotBlank() },
                            triggerAtMs = obj.optLong("triggerAtMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAll(context: Context, entries: List<ReleaseReminderEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("uniqueKey", e.uniqueKey)
                    put("tmdbId", e.tmdbId)
                    put("mediaType", e.mediaType)
                    put("title", e.title)
                    put("releaseDate", e.releaseDate ?: "")
                    put("triggerAtMs", e.triggerAtMs)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, arr.toString())
            .apply()
    }
}
