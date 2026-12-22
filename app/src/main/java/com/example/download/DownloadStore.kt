package com.example.download

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class DownloadStore(context: Context) {

    private val storeFile = File(context.filesDir, "downloads.json")

    @Synchronized
    fun loadDownloads(): MutableList<DownloadEntry> {
        if (!storeFile.exists()) return mutableListOf()
        return try {
            val jsonArray = JSONArray(storeFile.readText(Charsets.UTF_8))
            val parsed = mutableListOf<DownloadEntry>()
            for (i in 0 until jsonArray.length()) {
                val entry = jsonArray.getJSONObject(i).toDownloadEntry()
                val fileExists = !entry.filePath.isNullOrBlank() && File(entry.filePath).exists()
                if (entry.status == DownloadStatus.COMPLETED && fileExists) {
                    parsed.add(entry)
                }
            }
            // Deduplicate: keep only the newest entry per (tmdbId, mediaType, season, episode)
            val seen = LinkedHashMap<String, DownloadEntry>()
            parsed.sortedByDescending { it.completedAt ?: it.startedAt }
                .forEach { d ->
                    val key = if (!d.tmdbId.isNullOrBlank() && !d.mediaType.isNullOrBlank()) {
                        "${d.tmdbId}|${d.mediaType}|${d.season ?: ""}|${d.episode ?: ""}"
                    } else {
                        d.id
                    }
                    if (!seen.containsKey(key)) seen[key] = d
                }
            seen.values.toMutableList()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    @Synchronized
    fun saveDownloads(downloads: List<DownloadEntry>) {
        try {
            // Only persist completed entries (mirrors user's DownloadStore)
            val toSave = downloads.filter {
                it.status != DownloadStatus.DOWNLOADING && it.status != DownloadStatus.ERROR
            }
            val array = JSONArray()
            toSave.forEach { array.put(it.toJson()) }
            storeFile.writeText(array.toString(2), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    private fun DownloadEntry.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("m3u8Url", m3u8Url)
        put("downloadPath", downloadPath)
        put("filePath", filePath ?: JSONObject.NULL)
        put("status", status.name.lowercase())
        put("progress", progress)
        put("speed", speed)
        put("eta", eta)
        put("size", size)
        put("totalFragments", totalFragments)
        put("completedFragments", completedFragments)
        put("lastMessage", lastMessage)
        put("startedAt", startedAt)
        put("completedAt", completedAt ?: JSONObject.NULL)
        put("tmdbId", tmdbId ?: JSONObject.NULL)
        put("mediaType", mediaType ?: JSONObject.NULL)
        put("season", season ?: JSONObject.NULL)
        put("episode", episode ?: JSONObject.NULL)
        put("posterPath", posterPath ?: JSONObject.NULL)
        put("subtitlePaths", JSONArray().apply {
            subtitlePaths.forEach { sp ->
                put(JSONObject().apply {
                    put("lang", sp.lang)
                    put("path", sp.path)
                    put("file_id", sp.fileId ?: JSONObject.NULL)
                })
            }
        })
    }

    private fun JSONObject.toDownloadEntry(): DownloadEntry {
        val subs = mutableListOf<SubtitlePath>()
        val subArray = optJSONArray("subtitlePaths")
        if (subArray != null) {
            for (i in 0 until subArray.length()) {
                val obj = subArray.getJSONObject(i)
                subs.add(
                    SubtitlePath(
                        lang = obj.optString("lang", "unknown"),
                        path = obj.optString("path", ""),
                        fileId = if (obj.isNull("file_id")) null else obj.optString("file_id"),
                    )
                )
            }
        }
        return DownloadEntry(
            id = optString("id"),
            name = optString("name"),
            m3u8Url = optString("m3u8Url"),
            downloadPath = optString("downloadPath"),
            filePath = if (isNull("filePath")) null else optString("filePath"),
            status = when (optString("status")) {
                "completed" -> DownloadStatus.COMPLETED
                "error" -> DownloadStatus.ERROR
                else -> DownloadStatus.DOWNLOADING
            },
            progress = optInt("progress", 0),
            speed = optString("speed", ""),
            eta = optString("eta", ""),
            size = optString("size", ""),
            totalFragments = optInt("totalFragments", 0),
            completedFragments = optInt("completedFragments", 0),
            lastMessage = optString("lastMessage", ""),
            startedAt = optLong("startedAt", 0L),
            completedAt = if (isNull("completedAt")) null else optLong("completedAt"),
            tmdbId = if (isNull("tmdbId")) null else optString("tmdbId"),
            mediaType = if (isNull("mediaType")) null else optString("mediaType"),
            season = if (isNull("season")) null else optInt("season"),
            episode = if (isNull("episode")) null else optInt("episode"),
            posterPath = if (isNull("posterPath")) null else optString("posterPath"),
            subtitlePaths = subs,
        )
    }
}
