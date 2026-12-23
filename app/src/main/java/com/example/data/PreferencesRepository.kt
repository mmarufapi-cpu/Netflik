package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import com.example.ui.theme.AccentColorOption
import com.example.ui.theme.AppFontOption
import com.example.ui.theme.AppearanceConfig
import com.example.ui.theme.HeroFontOption
import com.example.ui.theme.HeroTitleMode
import com.example.ui.theme.TextScaleOption
import java.io.IOException

private val Context.streambertDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "streambert_prefs"
)

class PreferencesRepository(private val context: Context) {

    private companion object {
        val KEY_WATCHLIST = stringPreferencesKey("watchlist_json")
        val KEY_HISTORY = stringPreferencesKey("history_json")
        val KEY_LAST_SOURCE = stringPreferencesKey("last_source_id")
        val KEY_RECENT_SEARCHES = stringPreferencesKey("recent_searches_json")
        val KEY_TV_RECENT_SEARCHES = stringPreferencesKey("tv_recent_searches_json")
        val KEY_TMDB_TOKEN = stringPreferencesKey("custom_tmdb_token")
        val KEY_AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val KEY_PROFILE_INDEX = intPreferencesKey("profile_index")
        val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_LAST_MODE = stringPreferencesKey("last_app_mode")
        val KEY_TV_FAVORITES = stringPreferencesKey("tv_favorites_json")
        val KEY_TV_AUTO_SWITCH = booleanPreferencesKey("tv_auto_switch")
        val KEY_PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val KEY_PREFERRED_SUBTITLE_LANG = stringPreferencesKey("preferred_subtitle_lang")
        val KEY_ENGAGEMENT_REMINDERS = booleanPreferencesKey("engagement_reminders_enabled")
        val KEY_LAST_APP_OPEN_MS = longPreferencesKey("last_app_open_ms")
        val KEY_LAST_REMINDER_INDEX = intPreferencesKey("last_reminder_index")
        val KEY_NOTIF_PROMPT_SHOWN = booleanPreferencesKey("notif_prompt_shown")
        val KEY_APP_FONT = stringPreferencesKey("custom_app_font")
        val KEY_HERO_FONT = stringPreferencesKey("custom_hero_font")
        val KEY_HERO_TITLE_MODE = stringPreferencesKey("custom_hero_title_mode")
        val KEY_ACCENT_COLOR = stringPreferencesKey("custom_accent_color")
        val KEY_TEXT_SCALE = stringPreferencesKey("custom_text_scale")
        val KEY_SCROLL_ANIMATIONS = booleanPreferencesKey("custom_scroll_animations")
        val KEY_HERO_AUTO_ROTATE = booleanPreferencesKey("custom_hero_auto_rotate")
        const val MAX_HISTORY = 15
        const val MAX_SEARCHES = 8
    }

    private val safeData: Flow<Preferences> = context.streambertDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val watchlist: Flow<List<MediaItem>> = safeData.map { prefs ->
        decodeMediaList(prefs[KEY_WATCHLIST])
    }

    val watchHistory: Flow<List<WatchHistoryEntry>> = safeData.map { prefs ->
        decodeHistoryList(prefs[KEY_HISTORY])
    }

    val preferredSourceId: Flow<String> = safeData.map { prefs ->
        prefs[KEY_LAST_SOURCE] ?: "auto"
    }

    val recentSearches: Flow<List<String>> = safeData.map { prefs ->
        decodeStringList(prefs[KEY_RECENT_SEARCHES])
    }

    val tvRecentSearches: Flow<List<String>> = safeData.map { prefs ->
        decodeStringList(prefs[KEY_TV_RECENT_SEARCHES])
    }

    val customTmdbToken: Flow<String> = safeData.map { prefs ->
        prefs[KEY_TMDB_TOKEN].orEmpty()
    }

    val autoplayNext: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_AUTOPLAY_NEXT] ?: true
    }

    val profileIndex: Flow<Int> = safeData.map { prefs ->
        prefs[KEY_PROFILE_INDEX] ?: 0
    }

    val darkMode: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_DARK_MODE] ?: true
    }

    val themeMode: Flow<String> = safeData.map { prefs ->
        prefs[KEY_THEME_MODE] ?: when (prefs[KEY_DARK_MODE]) {
            false -> "light"
            true -> "dark"
            null -> "dark"
        }
    }

    val lastAppMode: Flow<String> = safeData.map { prefs ->
        val raw = prefs[KEY_LAST_MODE]
        if (raw == "tv") "tv" else "movie"
    }

    val tvFavorites: Flow<Set<String>> = safeData.map { prefs ->
        decodeStringList(prefs[KEY_TV_FAVORITES]).toSet()
    }

    val tvAutoSwitch: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_TV_AUTO_SWITCH] ?: true
    }

    val preferredAudioLang: Flow<String> = safeData.map { prefs ->
        prefs[KEY_PREFERRED_AUDIO_LANG] ?: "original"
    }

    val preferredSubtitleLang: Flow<String> = safeData.map { prefs ->
        prefs[KEY_PREFERRED_SUBTITLE_LANG] ?: "off"
    }

    val engagementRemindersEnabled: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_ENGAGEMENT_REMINDERS] ?: true
    }

    val lastAppOpenMs: Flow<Long> = safeData.map { prefs ->
        prefs[KEY_LAST_APP_OPEN_MS] ?: 0L
    }

    val lastReminderIndex: Flow<Int> = safeData.map { prefs ->
        prefs[KEY_LAST_REMINDER_INDEX] ?: -1
    }

    val notificationPromptShown: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_NOTIF_PROMPT_SHOWN] ?: false
    }

    val appearanceConfig: Flow<AppearanceConfig> = safeData.map { prefs ->
        val theme = prefs[KEY_THEME_MODE] ?: when (prefs[KEY_DARK_MODE]) {
            false -> "light"
            else -> "dark"
        }
        AppearanceConfig(
            themeMode = theme,
            appFont = AppFontOption.fromId(prefs[KEY_APP_FONT]),
            heroFont = HeroFontOption.fromId(prefs[KEY_HERO_FONT]),
            heroTitleMode = HeroTitleMode.fromId(prefs[KEY_HERO_TITLE_MODE]),
            accentColor = AccentColorOption.fromId(prefs[KEY_ACCENT_COLOR]),
            textScale = TextScaleOption.fromId(prefs[KEY_TEXT_SCALE]),
            scrollAnimations = prefs[KEY_SCROLL_ANIMATIONS] ?: true,
            heroAutoRotate = prefs[KEY_HERO_AUTO_ROTATE] ?: true,
        )
    }

    suspend fun setAppFont(option: AppFontOption) {
        context.streambertDataStore.edit { it[KEY_APP_FONT] = option.id }
    }

    suspend fun setHeroFont(option: HeroFontOption) {
        context.streambertDataStore.edit { it[KEY_HERO_FONT] = option.id }
    }

    suspend fun setHeroTitleMode(mode: HeroTitleMode) {
        context.streambertDataStore.edit { it[KEY_HERO_TITLE_MODE] = mode.id }
    }

    suspend fun setAccentColor(option: AccentColorOption) {
        context.streambertDataStore.edit { it[KEY_ACCENT_COLOR] = option.id }
    }

    suspend fun setTextScale(option: TextScaleOption) {
        context.streambertDataStore.edit { it[KEY_TEXT_SCALE] = option.id }
    }

    suspend fun setScrollAnimations(enabled: Boolean) {
        context.streambertDataStore.edit { it[KEY_SCROLL_ANIMATIONS] = enabled }
    }

    suspend fun setHeroAutoRotate(enabled: Boolean) {
        context.streambertDataStore.edit { it[KEY_HERO_AUTO_ROTATE] = enabled }
    }

    suspend fun resetAppearanceDefaults() {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = "dark"
            prefs[KEY_DARK_MODE] = true
            prefs[KEY_APP_FONT] = AppFontOption.DM_SANS.id
            prefs[KEY_HERO_FONT] = HeroFontOption.BEBAS_NEUE.id
            prefs[KEY_HERO_TITLE_MODE] = HeroTitleMode.LOGO_OR_TEXT.id
            prefs[KEY_ACCENT_COLOR] = AccentColorOption.NETFLIK_RED.id
            prefs[KEY_TEXT_SCALE] = TextScaleOption.NORMAL.id
            prefs[KEY_SCROLL_ANIMATIONS] = true
            prefs[KEY_HERO_AUTO_ROTATE] = true
        }
    }

    suspend fun setEngagementRemindersEnabled(enabled: Boolean) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_ENGAGEMENT_REMINDERS] = enabled
        }
    }

    suspend fun recordAppOpen(nowMs: Long = System.currentTimeMillis()) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_LAST_APP_OPEN_MS] = nowMs
        }
    }

    suspend fun setLastReminderIndex(index: Int) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_LAST_REMINDER_INDEX] = index
        }
    }

    suspend fun markNotificationPromptShown() {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_NOTIF_PROMPT_SHOWN] = true
        }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_AUTOPLAY_NEXT] = enabled
        }
    }

    suspend fun setProfileIndex(index: Int) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_PROFILE_INDEX] = index
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_DARK_MODE] = enabled
            prefs[KEY_THEME_MODE] = if (enabled) "dark" else "light"
        }
    }

    suspend fun setThemeMode(mode: String) {
        val safe = when (mode.lowercase()) {
            "light" -> "light"
            "dark" -> "dark"
            else -> "system"
        }
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = safe
            if (safe == "dark") prefs[KEY_DARK_MODE] = true
            if (safe == "light") prefs[KEY_DARK_MODE] = false
        }
    }

    suspend fun setLastAppMode(mode: String) {
        val safe = if (mode.equals("tv", ignoreCase = true)) "tv" else "movie"
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_LAST_MODE] = safe
        }
    }

    suspend fun toggleTvFavorite(channelId: String) {
        context.streambertDataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_TV_FAVORITES]).toMutableList()
            if (current.contains(channelId)) {
                current.removeAll { it == channelId }
            } else {
                current.add(0, channelId)
            }
            prefs[KEY_TV_FAVORITES] = JSONArray(current).toString()
        }
    }

    suspend fun setTvAutoSwitch(enabled: Boolean) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_TV_AUTO_SWITCH] = enabled
        }
    }

    suspend fun setPreferredAudioLang(lang: String) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_AUDIO_LANG] = lang.ifBlank { "original" }
        }
    }

    suspend fun setPreferredSubtitleLang(lang: String) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_SUBTITLE_LANG] = lang.ifBlank { "off" }
        }
    }

    suspend fun saveTmdbToken(token: String) {
        val cleaned = normalizeToken(token)
        context.streambertDataStore.edit { prefs ->
            if (cleaned.isBlank()) {
                prefs.remove(KEY_TMDB_TOKEN)
            } else {
                prefs[KEY_TMDB_TOKEN] = cleaned
            }
        }
    }

    suspend fun clearTmdbToken() {
        context.streambertDataStore.edit { prefs ->
            prefs.remove(KEY_TMDB_TOKEN)
        }
    }

    private fun normalizeToken(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
    }

    suspend fun toggleWatchlist(item: MediaItem) {
        context.streambertDataStore.edit { prefs ->
            val current = decodeMediaList(prefs[KEY_WATCHLIST]).toMutableList()
            val idx = current.indexOfFirst { it.uniqueKey == item.uniqueKey }
            if (idx >= 0) {
                current.removeAt(idx)
            } else {
                current.add(0, item)
            }
            prefs[KEY_WATCHLIST] = encodeMediaList(current)
        }
    }

    suspend fun recordWatchHistory(
        item: MediaItem,
        season: Int,
        episode: Int,
        sourceId: String,
    ) {
        context.streambertDataStore.edit { prefs ->
            val current = decodeHistoryList(prefs[KEY_HISTORY]).toMutableList()
            current.removeAll { it.item.uniqueKey == item.uniqueKey }
            current.add(
                0,
                WatchHistoryEntry(
                    item = item,
                    season = season,
                    episode = episode,
                    sourceId = sourceId,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            prefs[KEY_HISTORY] = encodeHistoryList(current.take(MAX_HISTORY))
            prefs[KEY_LAST_SOURCE] = sourceId
        }
    }

    suspend fun savePreferredSource(sourceId: String) {
        context.streambertDataStore.edit { prefs ->
            prefs[KEY_LAST_SOURCE] = sourceId
        }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        context.streambertDataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(clean, ignoreCase = true) }
            current.add(0, clean)
            prefs[KEY_RECENT_SEARCHES] = JSONArray(current.take(MAX_SEARCHES)).toString()
        }
    }

    suspend fun removeRecentSearch(query: String) {
        val clean = query.trim()
        context.streambertDataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(clean, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCHES] = JSONArray(current).toString()
        }
    }

    suspend fun clearRecentSearches() {
        context.streambertDataStore.edit { prefs ->
            prefs.remove(KEY_RECENT_SEARCHES)
        }
    }

    suspend fun addTvRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        context.streambertDataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_TV_RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(clean, ignoreCase = true) }
            current.add(0, clean)
            prefs[KEY_TV_RECENT_SEARCHES] = JSONArray(current.take(MAX_SEARCHES)).toString()
        }
    }

    suspend fun removeTvRecentSearch(query: String) {
        val clean = query.trim()
        context.streambertDataStore.edit { prefs ->
            val current = decodeStringList(prefs[KEY_TV_RECENT_SEARCHES]).toMutableList()
            current.removeAll { it.equals(clean, ignoreCase = true) }
            prefs[KEY_TV_RECENT_SEARCHES] = JSONArray(current).toString()
        }
    }

    suspend fun clearTvRecentSearches() {
        context.streambertDataStore.edit { prefs ->
            prefs.remove(KEY_TV_RECENT_SEARCHES)
        }
    }

    private fun encodeMediaList(items: List<MediaItem>): String {
        val arr = JSONArray()
        items.forEach { arr.put(encodeMediaItem(it)) }
        return arr.toString()
    }

    private fun decodeMediaList(raw: String?): List<MediaItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    decodeMediaItem(arr.optJSONObject(i))?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeMediaItem(item: MediaItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("mediaType", item.mediaType)
        put("title", item.title)
        put("overview", item.overview)
        put("posterPath", item.posterPath ?: "")
        put("backdropPath", item.backdropPath ?: "")
        put("releaseDate", item.releaseDate ?: "")
        put("voteAverage", item.voteAverage)
        put("voteCount", item.voteCount)
    }

    private fun decodeMediaItem(obj: JSONObject?): MediaItem? {
        if (obj == null) return null
        val id = obj.optInt("id", -1)
        val title = obj.optString("title")
        if (id <= 0 || title.isBlank()) return null
        return MediaItem(
            id = id,
            mediaType = obj.optString("mediaType", "movie"),
            title = title,
            overview = obj.optString("overview"),
            posterPath = obj.optString("posterPath").takeIf { it.isNotBlank() },
            backdropPath = obj.optString("backdropPath").takeIf { it.isNotBlank() },
            releaseDate = obj.optString("releaseDate").takeIf { it.isNotBlank() },
            voteAverage = obj.optDouble("voteAverage", 0.0),
            voteCount = obj.optInt("voteCount", 0),
        )
    }

    private fun encodeHistoryList(entries: List<WatchHistoryEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("item", encodeMediaItem(entry.item))
                    put("season", entry.season)
                    put("episode", entry.episode)
                    put("sourceId", entry.sourceId)
                    put("updatedAt", entry.updatedAt)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeHistoryList(raw: String?): List<WatchHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val item = decodeMediaItem(obj.optJSONObject("item")) ?: continue
                    add(
                        WatchHistoryEntry(
                            item = item,
                            season = obj.optInt("season", 1),
                            episode = obj.optInt("episode", 1),
                            sourceId = obj.optString("sourceId", "auto"),
                            updatedAt = obj.optLong("updatedAt", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }
}
