package com.example.tv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class IptvPlaylist(
    val id: String,
    val title: String,
    val url: String,
)

object IptvPlaylists {
    // Public playlists generated daily by iptv-org/iptv
    const val ALL_CHANNELS_URL = "https://iptv-org.github.io/iptv/index.m3u"
    const val BY_CATEGORY_URL = "https://iptv-org.github.io/iptv/index.category.m3u"

    // Static JSON API endpoints from iptv-org/api
    const val API_BASE = "https://iptv-org.github.io/api/"
    const val API_CHANNELS = "${API_BASE}channels.json"
    const val API_COUNTRIES = "${API_BASE}countries.json"
    const val API_LANGUAGES = "${API_BASE}languages.json"

    // Fallback category playlists (all non-NSFW iptv-org categories) if the full index fails or is incomplete
    val fallbackCategoryPlaylists = listOf(
        IptvPlaylist("general", "General", "https://iptv-org.github.io/iptv/categories/general.m3u"),
        IptvPlaylist("news", "News", "https://iptv-org.github.io/iptv/categories/news.m3u"),
        IptvPlaylist("sports", "Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u"),
        IptvPlaylist("movies", "Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u"),
        IptvPlaylist("series", "Series", "https://iptv-org.github.io/iptv/categories/series.m3u"),
        IptvPlaylist("entertainment", "Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u"),
        IptvPlaylist("kids", "Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u"),
        IptvPlaylist("animation", "Animation", "https://iptv-org.github.io/iptv/categories/animation.m3u"),
        IptvPlaylist("music", "Music", "https://iptv-org.github.io/iptv/categories/music.m3u"),
        IptvPlaylist("documentary", "Documentary", "https://iptv-org.github.io/iptv/categories/documentary.m3u"),
        IptvPlaylist("comedy", "Comedy", "https://iptv-org.github.io/iptv/categories/comedy.m3u"),
        IptvPlaylist("classic", "Classic", "https://iptv-org.github.io/iptv/categories/classic.m3u"),
        IptvPlaylist("education", "Education", "https://iptv-org.github.io/iptv/categories/education.m3u"),
        IptvPlaylist("science", "Science", "https://iptv-org.github.io/iptv/categories/science.m3u"),
        IptvPlaylist("culture", "Culture", "https://iptv-org.github.io/iptv/categories/culture.m3u"),
        IptvPlaylist("lifestyle", "Lifestyle", "https://iptv-org.github.io/iptv/categories/lifestyle.m3u"),
        IptvPlaylist("cooking", "Cooking", "https://iptv-org.github.io/iptv/categories/cooking.m3u"),
        IptvPlaylist("travel", "Travel", "https://iptv-org.github.io/iptv/categories/travel.m3u"),
        IptvPlaylist("outdoor", "Outdoor", "https://iptv-org.github.io/iptv/categories/outdoor.m3u"),
        IptvPlaylist("auto", "Auto", "https://iptv-org.github.io/iptv/categories/auto.m3u"),
        IptvPlaylist("business", "Business", "https://iptv-org.github.io/iptv/categories/business.m3u"),
        IptvPlaylist("family", "Family", "https://iptv-org.github.io/iptv/categories/family.m3u"),
        IptvPlaylist("public", "Public", "https://iptv-org.github.io/iptv/categories/public.m3u"),
        IptvPlaylist("legislative", "Legislative", "https://iptv-org.github.io/iptv/categories/legislative.m3u"),
        IptvPlaylist("religious", "Religious", "https://iptv-org.github.io/iptv/categories/religious.m3u"),
        IptvPlaylist("relax", "Relax", "https://iptv-org.github.io/iptv/categories/relax.m3u"),
        IptvPlaylist("shop", "Shop", "https://iptv-org.github.io/iptv/categories/shop.m3u"),
        IptvPlaylist("weather", "Weather", "https://iptv-org.github.io/iptv/categories/weather.m3u"),
    )
}

private data class ChannelApiMeta(
    val name: String,
    val countryCode: String,
    val category: String,
    val languageCode: String,
    val isNsfw: Boolean,
)

internal data class RawM3uEntry(
    val id: String,
    val baseId: String,
    val name: String,
    val logoUrl: String?,
    val group: String,
    val stream: TvStreamLink,
)

object M3uParser {
    private val tvgLogoRegex = Regex("""tvg-logo="([^"]*)"""")
    private val groupTitleRegex = Regex("""group-title="([^"]*)"""")
    private val tvgIdRegex = Regex("""tvg-id="([^"]*)"""")
    private val qualityRegex = Regex("""\b(4K|2160p|1080p|720p|576p|480p|360p|FHD|HD|SD)\b""", RegexOption.IGNORE_CASE)

    internal fun parseRaw(m3uContent: String, fallbackGroup: String = "General"): List<RawM3uEntry> {
        val entries = mutableListOf<RawM3uEntry>()
        var currentName = ""
        var currentLogo: String? = null
        var currentGroup = fallbackGroup
        var currentId = ""
        var currentReferrer: String? = null
        var currentUserAgent: String? = null
        var isGeoBlocked = false
        var isNot24x7 = false
        var detectedQuality = "SD"

        m3uContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isBlank()) return@forEach

            when {
                line.startsWith("#EXTINF") -> {
                    val commaIndex = line.lastIndexOf(',')
                    val rawTitle = if (commaIndex != -1 && commaIndex + 1 < line.length) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        "Live Channel"
                    }

                    isGeoBlocked = rawTitle.contains("[Geo-blocked]", ignoreCase = true)
                    isNot24x7 = rawTitle.contains("[Not 24/7]", ignoreCase = true)

                    val qMatch = qualityRegex.find(rawTitle)?.groupValues?.getOrNull(1)?.uppercase()
                    detectedQuality = when (qMatch) {
                        "4K", "2160P" -> "4K"
                        "1080P", "FHD" -> "FHD"
                        "720P", "HD" -> "HD"
                        else -> "SD"
                    }

                    currentName = rawTitle
                        .replace("[Geo-blocked]", "", ignoreCase = true)
                        .replace("[Not 24/7]", "", ignoreCase = true)
                        .replace(Regex("""\(\d{3,4}p\)""", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                        .ifBlank { "Live Channel" }

                    currentLogo = tvgLogoRegex.find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    currentGroup = groupTitleRegex.find(line)?.groupValues?.getOrNull(1)
                        ?.substringBefore(";")
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: fallbackGroup
                    currentId = tvgIdRegex.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    currentReferrer = null
                    currentUserAgent = null
                }

                line.startsWith("#EXTVLCOPT:http-referrer=", ignoreCase = true) -> {
                    currentReferrer = line.substringAfter('=')
                        .trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()
                        .takeIf { it.isNotBlank() }
                }

                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> {
                    currentUserAgent = line.substringAfter('=')
                        .trim()
                        .removeSurrounding("\"")
                        .removeSurrounding("'")
                        .trim()
                        .takeIf { it.isNotBlank() }
                }

                !line.startsWith("#") && (
                    line.startsWith("http://", true) ||
                        line.startsWith("https://", true) ||
                        line.startsWith("rtsp://", true)
                    ) -> {
                    val baseId = currentId.substringBefore("@").trim()
                    val urlQuality = if (detectedQuality == "SD") {
                        when {
                            line.contains("1080", true) -> "FHD"
                            line.contains("720", true) -> "HD"
                            else -> "SD"
                        }
                    } else {
                        detectedQuality
                    }
                    val groupKey = baseId.ifBlank {
                        // Preserve Unicode letters/digits so non-Latin channels (Bengali, Hindi, Arabic, CJK, etc.) never collide
                        currentName.lowercase().replace(Regex("""[^\p{L}\p{N}]"""), "")
                    }.ifBlank { line }

                    entries.add(
                        RawM3uEntry(
                            id = groupKey,
                            baseId = baseId,
                            name = currentName.ifBlank { "Live Channel" },
                            logoUrl = currentLogo,
                            group = currentGroup.ifBlank { fallbackGroup },
                            stream = TvStreamLink(
                                url = line,
                                quality = urlQuality,
                                referrer = currentReferrer,
                                userAgent = currentUserAgent,
                                isGeoBlocked = isGeoBlocked,
                                isNot24x7 = isNot24x7,
                            ),
                        )
                    )
                    currentName = ""
                    currentLogo = null
                    currentGroup = fallbackGroup
                    currentId = ""
                    currentReferrer = null
                    currentUserAgent = null
                    isGeoBlocked = false
                    isNot24x7 = false
                    detectedQuality = "SD"
                }
            }
        }
        return entries
    }
}

class IptvRepository(
    private val cacheDir: File? = null,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 24
                maxRequestsPerHost = 8
            }
        )
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    private companion object {
        const val CACHE_FILE_NAME = "iptv_channels_cache.json"
        const val DISK_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
    }

    @Volatile
    private var cachedChannels: List<TvChannel>? = null

    private fun cacheFile(): File? = cacheDir?.let { File(it, CACHE_FILE_NAME) }

    fun isDiskCacheFresh(): Boolean {
        val file = cacheFile() ?: return false
        if (!file.exists() || file.length() == 0L) return false
        return (System.currentTimeMillis() - file.lastModified()) < DISK_CACHE_TTL_MS
    }

    suspend fun loadCachedChannels(allowStale: Boolean = true): List<TvChannel>? =
        withContext(Dispatchers.IO) {
            cachedChannels?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            val file = cacheFile() ?: return@withContext null
            if (!file.exists() || file.length() == 0L) return@withContext null
            if (!allowStale && (System.currentTimeMillis() - file.lastModified()) >= DISK_CACHE_TTL_MS) {
                return@withContext null
            }
            val parsed = runCatching { readDiskCache(file) }.getOrNull()?.takeIf { it.isNotEmpty() }
            if (parsed != null) {
                cachedChannels = parsed
            }
            parsed
        }

    private fun writeDiskCache(channels: List<TvChannel>) {
        val file = cacheFile() ?: return
        runCatching {
            val arr = JSONArray()
            for (ch in channels) {
                val streamsArr = JSONArray()
                for (s in ch.streams) {
                    streamsArr.put(
                        JSONObject().apply {
                            put("u", s.url)
                            put("q", s.quality)
                            if (!s.referrer.isNullOrBlank()) put("r", s.referrer)
                            if (!s.userAgent.isNullOrBlank()) put("ua", s.userAgent)
                            if (s.isGeoBlocked) put("g", true)
                            if (s.isNot24x7) put("n", true)
                        }
                    )
                }
                arr.put(
                    JSONObject().apply {
                        put("id", ch.id)
                        put("name", ch.name)
                        if (!ch.logoUrl.isNullOrBlank()) put("logo", ch.logoUrl)
                        put("cat", ch.category)
                        if (ch.country.isNotBlank()) put("co", ch.country)
                        if (ch.language.isNotBlank()) put("la", ch.language)
                        put("s", streamsArr)
                        if (ch.isGeoBlocked) put("g", true)
                        if (ch.isNot24x7) put("n", true)
                    }
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString())
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    private fun readDiskCache(file: File): List<TvChannel> {
        val raw = file.readText()
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<TvChannel>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val sArr = obj.optJSONArray("s") ?: continue
            val streams = ArrayList<TvStreamLink>(sArr.length())
            for (j in 0 until sArr.length()) {
                val so = sArr.optJSONObject(j) ?: continue
                val url = so.optString("u")
                if (url.isBlank()) continue
                streams.add(
                    TvStreamLink(
                        url = url,
                        quality = so.optString("q", "SD"),
                        referrer = so.optString("r").takeIf { it.isNotBlank() },
                        userAgent = so.optString("ua").takeIf { it.isNotBlank() },
                        isGeoBlocked = so.optBoolean("g", false),
                        isNot24x7 = so.optBoolean("n", false),
                    )
                )
            }
            if (streams.isEmpty()) continue
            out.add(
                TvChannel(
                    id = obj.optString("id"),
                    name = obj.optString("name", "Live Channel"),
                    logoUrl = obj.optString("logo").takeIf { it.isNotBlank() },
                    category = obj.optString("cat", "General"),
                    country = obj.optString("co", ""),
                    language = obj.optString("la", ""),
                    streams = streams,
                    isGeoBlocked = obj.optBoolean("g", false),
                    isNot24x7 = obj.optBoolean("n", false),
                )
            )
        }
        return out
    }

    private suspend fun fetchString(url: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "NetflikTV/1.0 (Android)")
            .build()
        try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                res.body?.string()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadChannels(forceRefresh: Boolean = false): List<TvChannel> = withContext(Dispatchers.Default) {
        if (!forceRefresh) {
            cachedChannels?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
            loadCachedChannels(allowStale = false)?.let { return@withContext it }
        }

        val (rawEntries, countriesBody, languagesBody, channelsMetaBody) = coroutineScope {
            val m3uDeferred = async(Dispatchers.IO) { fetchString(IptvPlaylists.ALL_CHANNELS_URL) }
            val channelsMetaDeferred = async(Dispatchers.IO) { fetchString(IptvPlaylists.API_CHANNELS) }
            val countriesDeferred = async(Dispatchers.IO) { fetchString(IptvPlaylists.API_COUNTRIES) }
            val languagesDeferred = async(Dispatchers.IO) { fetchString(IptvPlaylists.API_LANGUAGES) }

            var parsed = m3uDeferred.await()?.let { M3uParser.parseRaw(it) }.orEmpty()

            // Secondary index fallback if index.m3u fails or returns suspiciously few entries
            if (parsed.size < 500) {
                val byCatParsed = fetchString(IptvPlaylists.BY_CATEGORY_URL)
                    ?.let { M3uParser.parseRaw(it) }
                    .orEmpty()
                if (byCatParsed.size > parsed.size) {
                    parsed = byCatParsed
                }
            }

            // Fallback to all non-NSFW category playlists if both main indices failed
            if (parsed.isEmpty()) {
                val fallbackJobs = IptvPlaylists.fallbackCategoryPlaylists.map { pl ->
                    async(Dispatchers.IO) {
                        val body = fetchString(pl.url)
                        if (body != null) M3uParser.parseRaw(body, fallbackGroup = pl.title) else emptyList()
                    }
                }
                parsed = fallbackJobs.flatMap { it.await() }
            }

            if (parsed.isEmpty()) {
                throw IOException("Unable to load IPTV playlists. Check your connection and retry.")
            }

            Quadruple(
                parsed,
                countriesDeferred.await(),
                languagesDeferred.await(),
                channelsMetaDeferred.await(),
            )
        }

        // Parse real iptv-org metadata off the main thread
        val countriesMap = parseNameMap(countriesBody, codeKey = "code", nameKey = "name")
        val languagesMap = parseNameMap(languagesBody, codeKey = "code", nameKey = "name")
        val channelsMetaMap = parseChannelsMeta(channelsMetaBody)

        val grouped = LinkedHashMap<String, MutableList<RawM3uEntry>>()
        for (entry in rawEntries) {
            // Skip NSFW channels automatically if metadata marks them
            val meta = channelsMetaMap[entry.baseId]
            if (meta?.isNsfw == true) continue
            grouped.getOrPut(entry.id) { mutableListOf() }.add(entry)
        }

        val channels = grouped.mapNotNull { (groupId, list) ->
            val first = list.firstOrNull() ?: return@mapNotNull null
            val meta = channelsMetaMap[first.baseId]
            val logo = list.firstNotNullOfOrNull { it.logoUrl }
            val uniqueStreams = list.map { it.stream }.distinctBy { it.url }
            if (uniqueStreams.isEmpty()) return@mapNotNull null

            // Prefer working non-geo-blocked & HD streams first in Auto order
            val orderedStreams = uniqueStreams.sortedWith(
                compareBy<TvStreamLink> { it.isGeoBlocked }
                    .thenBy { it.isNot24x7 }
                    .thenByDescending { it.isHd }
            )

            // Resolve country & language strictly from real iptv-org channel metadata (never fabricated)
            val resolvedCountry = meta?.countryCode
                ?.takeIf { it.isNotBlank() }
                ?.let { code -> countriesMap[code] ?: countriesMap[code.uppercase()] ?: code.uppercase() }
                .orEmpty()

            val resolvedLanguage = meta?.languageCode
                ?.takeIf { it.isNotBlank() }
                ?.let { code -> languagesMap[code] ?: languagesMap[code.lowercase()] ?: "" }
                .orEmpty()

            val rawCategory = first.group.takeIf { it.isNotBlank() && !it.equals("Undefined", true) }
                ?: meta?.category?.takeIf { it.isNotBlank() }
                ?: "General"

            val cleanCategory = rawCategory.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase() else it.toString()
            }

            TvChannel(
                id = groupId,
                name = meta?.name?.takeIf { it.isNotBlank() } ?: first.name,
                logoUrl = logo,
                category = cleanCategory,
                country = resolvedCountry,
                language = resolvedLanguage,
                streams = orderedStreams,
                isGeoBlocked = orderedStreams.all { it.isGeoBlocked },
                isNot24x7 = orderedStreams.all { it.isNot24x7 },
            )
        }.sortedWith(
            compareBy<TvChannel> { it.isGeoBlocked }
                .thenByDescending { !it.logoUrl.isNullOrBlank() }
                .thenByDescending { it.hasBackupLinks }
                .thenByDescending { it.hasHd }
                .thenBy { it.name.lowercase() }
        )

        // Guard against a partial/glitched upstream fetch suddenly wiping out a healthy cached channel list
        val existingCache = cachedChannels ?: withContext(Dispatchers.IO) {
            cacheFile()?.takeIf { it.exists() && it.length() > 0L }
                ?.let { runCatching { readDiskCache(it) }.getOrNull() }
        }
        val finalChannels = if (
            !existingCache.isNullOrEmpty() &&
            existingCache.size >= 1000 &&
            channels.size < (existingCache.size * 0.6).toInt()
        ) {
            val freshById = channels.associateBy { it.id }
            val merged = LinkedHashMap<String, TvChannel>(existingCache.size + channels.size)
            for (ch in channels) merged[ch.id] = ch
            for (old in existingCache) {
                if (!freshById.containsKey(old.id)) {
                    merged[old.id] = old
                }
            }
            merged.values.toList().sortedWith(
                compareBy<TvChannel> { it.isGeoBlocked }
                    .thenByDescending { !it.logoUrl.isNullOrBlank() }
                    .thenByDescending { it.hasBackupLinks }
                    .thenByDescending { it.hasHd }
                    .thenBy { it.name.lowercase() }
            )
        } else {
            channels
        }

        cachedChannels = finalChannels
        withContext(Dispatchers.IO) { writeDiskCache(finalChannels) }
        finalChannels
    }

    private fun parseNameMap(jsonText: String?, codeKey: String, nameKey: String): Map<String, String> {
        if (jsonText.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(jsonText)
            val map = HashMap<String, String>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString(codeKey).trim()
                val name = obj.optString(nameKey).trim()
                if (code.isNotBlank() && name.isNotBlank()) {
                    map[code] = name
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun parseChannelsMeta(jsonText: String?): Map<String, ChannelApiMeta> {
        if (jsonText.isNullOrBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(jsonText)
            val map = HashMap<String, ChannelApiMeta>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                val categories = obj.optJSONArray("categories")
                val languages = obj.optJSONArray("languages")
                val firstCat = categories?.optString(0)?.takeIf { it.isNotBlank() }.orEmpty()
                val firstLang = languages?.optString(0)?.takeIf { it.isNotBlank() }.orEmpty()
                map[id] = ChannelApiMeta(
                    name = obj.optString("name").trim(),
                    countryCode = obj.optString("country").trim(),
                    category = firstCat,
                    languageCode = firstLang,
                    isNsfw = obj.optBoolean("is_nsfw", false),
                )
            }
            map
        }.getOrDefault(emptyMap())
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
