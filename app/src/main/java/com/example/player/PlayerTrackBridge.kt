package com.example.player

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class PlayerTrackInfo(
    val index: Int,
    val label: String,
    val language: String,
    val active: Boolean,
) {
    val displayName: String
        get() = PlayerTrackBridge.formatLanguageName(label, language)
}

data class PlayerTracksSnapshot(
    val audioTracks: List<PlayerTrackInfo> = emptyList(),
    val subtitleTracks: List<PlayerTrackInfo> = emptyList(),
    val playbackRate: Float = 1.0f,
    val hasAccessibleVideo: Boolean = false,
)

data class LanguageOption(
    val code: String,
    val displayName: String,
)

/**
 * Simple human-readable language mapping and safe JS bridge scripts for
 * scanning/selecting audio tracks, subtitle tracks, and playback speed,
 * plus locking preferred audio so embeds don't randomly change languages.
 */
object PlayerTrackBridge {

    val commonAudioOptions = listOf(
        LanguageOption("original", "Original"),
        LanguageOption("en", "English"),
        LanguageOption("bn", "Bengali"),
        LanguageOption("hi", "Hindi"),
        LanguageOption("es", "Spanish"),
        LanguageOption("fr", "French"),
        LanguageOption("de", "German"),
        LanguageOption("ja", "Japanese"),
        LanguageOption("ko", "Korean"),
        LanguageOption("ar", "Arabic"),
        LanguageOption("ru", "Russian"),
        LanguageOption("zh", "Chinese"),
    )

    val commonSubtitleOptions = listOf(
        LanguageOption("off", "Off"),
        LanguageOption("en", "English"),
        LanguageOption("bn", "Bengali"),
        LanguageOption("hi", "Hindi"),
        LanguageOption("es", "Spanish"),
        LanguageOption("fr", "French"),
        LanguageOption("de", "German"),
        LanguageOption("ar", "Arabic"),
        LanguageOption("ja", "Japanese"),
        LanguageOption("ko", "Korean"),
        LanguageOption("ru", "Russian"),
        LanguageOption("zh", "Chinese"),
    )

    val speedOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    fun formatLanguageName(rawLabel: String?, rawCode: String?): String {
        val code = rawCode.orEmpty().trim().lowercase()
        val label = rawLabel.orEmpty().trim()

        val friendlyByCode = when (code.substringBefore("-").substringBefore("_")) {
            "en", "eng" -> "English"
            "bn", "ben" -> "Bengali"
            "hi", "hin" -> "Hindi"
            "es", "spa" -> "Spanish"
            "fr", "fra", "fre" -> "French"
            "de", "deu", "ger" -> "German"
            "it", "ita" -> "Italian"
            "pt", "por" -> "Portuguese"
            "ru", "rus" -> "Russian"
            "ar", "ara" -> "Arabic"
            "ja", "jpn" -> "Japanese"
            "ko", "kor" -> "Korean"
            "zh", "zho", "chi" -> "Chinese"
            "tr", "tur" -> "Turkish"
            "ta", "tam" -> "Tamil"
            "te", "tel" -> "Telugu"
            "ml", "mal" -> "Malayalam"
            "ur", "urd" -> "Urdu"
            "id", "ind" -> "Indonesian"
            "th", "tha" -> "Thai"
            "fa", "per", "fas" -> "Persian"
            else -> null
        }

        if (label.isNotBlank() && label.length > 3 && !label.matches(Regex("^track\\s*\\d+$", RegexOption.IGNORE_CASE))) {
            return label.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        if (friendlyByCode != null) return friendlyByCode
        if (label.isNotBlank()) return label
        if (code.isNotBlank()) {
            val localeName = runCatching { Locale(code).displayLanguage }.getOrNull().orEmpty()
            if (localeName.isNotBlank() && !localeName.equals(code, ignoreCase = true)) {
                return localeName
            }
            return code.uppercase(Locale.US)
        }
        return "Track"
    }

    // Gentle CSS cleanup so same-origin embed subtitle/settings menus stay clean & easy to read
    const val SIMPLIFY_MENUS_JS = """
        (function() {
            function applyToDoc(doc) {
                if (!doc || !doc.head || doc.getElementById('netflik-simple-menu-style')) return;
                var st = doc.createElement('style');
                st.id = 'netflik-simple-menu-style';
                st.textContent =
                    '[role="menu"], [role="listbox"], .vjs-menu-content, .plyr__menu__container, .jw-settings-menu, .art-setting-panel, .art-selector-list { ' +
                    '  border-radius: 14px !important; backdrop-filter: blur(12px) !important; max-height: 68vh !important; overflow-y: auto !important; ' +
                    '} ' +
                    '[role="menuitem"], [role="option"], .vjs-menu-item, .plyr__menu__container button, .jw-settings-content-item, .art-selector-item { ' +
                    '  min-height: 40px !important; font-size: 14px !important; padding: 8px 14px !important; border-radius: 8px !important; ' +
                    '}';
                doc.head.appendChild(st);
            }
            applyToDoc(document);
            try {
                var frames = document.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                    try {
                        if (frames[i].contentDocument) applyToDoc(frames[i].contentDocument);
                    } catch (e) {}
                }
            } catch (e) {}
        })();
    """

    const val SCAN_TRACKS_JS = """
        (function() {
            var out = { audio: [], subs: [], rate: 1.0, hasVideo: false };
            function collect(doc) {
                if (!doc) return;
                try {
                    var vids = doc.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        var v = vids[i];
                        out.hasVideo = true;
                        if (typeof v.playbackRate === 'number' && v.playbackRate > 0) {
                            out.rate = v.playbackRate;
                        }
                        if (v.audioTracks && v.audioTracks.length > 0 && out.audio.length === 0) {
                            for (var a = 0; a < v.audioTracks.length; a++) {
                                var at = v.audioTracks[a];
                                out.audio.push({
                                    index: a,
                                    label: at.label || '',
                                    language: at.language || '',
                                    active: !!at.enabled
                                });
                            }
                        }
                        if (v.textTracks && v.textTracks.length > 0 && out.subs.length === 0) {
                            for (var t = 0; t < v.textTracks.length; t++) {
                                var tt = v.textTracks[t];
                                var kind = (tt.kind || '').toLowerCase();
                                if (kind === 'metadata' || kind === 'chapters') continue;
                                out.subs.push({
                                    index: t,
                                    label: tt.label || '',
                                    language: tt.language || '',
                                    active: tt.mode === 'showing'
                                });
                            }
                        }
                        if (out.audio.length > 0 && out.subs.length > 0) return;
                    }
                    var frames = doc.querySelectorAll('iframe');
                    for (var j = 0; j < frames.length; j++) {
                        try {
                            if (frames[j].contentDocument) collect(frames[j].contentDocument);
                        } catch (e) {}
                    }
                } catch (e) {}
            }
            collect(document);
            return JSON.stringify(out);
        })();
    """

    fun buildLanguageLockJs(preferredAudioLang: String, preferredSubLang: String): String {
        val safeAudio = preferredAudioLang.lowercase().replace("'", "")
        val safeSub = preferredSubLang.lowercase().replace("'", "")
        return """
            (function() {
                window.__netflikPreferredAudio = '$safeAudio';
                window.__netflikPreferredSub = '$safeSub';

                function langMatches(trackLang, trackLabel, target) {
                    if (!target || target === 'original' || target === 'off') return false;
                    var tl = (trackLang || '').toLowerCase();
                    var lb = (trackLabel || '').toLowerCase();
                    return tl === target || tl.indexOf(target + '-') === 0 || tl.indexOf(target + '_') === 0 || lb.indexOf(target) !== -1;
                }

                function enforce(v) {
                    try {
                        var prefA = window.__netflikPreferredAudio;
                        if (prefA && prefA !== 'original' && v.audioTracks && v.audioTracks.length > 1) {
                            var matchA = -1;
                            for (var i = 0; i < v.audioTracks.length; i++) {
                                if (langMatches(v.audioTracks[i].language, v.audioTracks[i].label, prefA)) {
                                    matchA = i;
                                    break;
                                }
                            }
                            if (matchA >= 0 && !v.audioTracks[matchA].enabled) {
                                for (var j = 0; j < v.audioTracks.length; j++) {
                                    v.audioTracks[j].enabled = (j === matchA);
                                }
                            }
                        }
                        var prefS = window.__netflikPreferredSub;
                        if (prefS && v.textTracks && v.textTracks.length > 0) {
                            if (prefS === 'off') {
                                for (var s = 0; s < v.textTracks.length; s++) {
                                    var k = (v.textTracks[s].kind || '').toLowerCase();
                                    if (k !== 'metadata' && k !== 'chapters') v.textTracks[s].mode = 'disabled';
                                }
                            } else {
                                var matchS = -1;
                                for (var m = 0; m < v.textTracks.length; m++) {
                                    if (langMatches(v.textTracks[m].language, v.textTracks[m].label, prefS)) {
                                        matchS = m;
                                        break;
                                    }
                                }
                                if (matchS >= 0) {
                                    for (var n = 0; n < v.textTracks.length; n++) {
                                        var kd = (v.textTracks[n].kind || '').toLowerCase();
                                        if (kd === 'metadata' || kd === 'chapters') continue;
                                        v.textTracks[n].mode = (n === matchS) ? 'showing' : 'disabled';
                                    }
                                }
                            }
                        }
                    } catch (e) {}
                }

                function scan(doc) {
                    if (!doc) return;
                    try {
                        var vids = doc.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            var v = vids[i];
                            enforce(v);
                            if (!v.__netflikLangGuard) {
                                v.__netflikLangGuard = true;
                                v.addEventListener('loadedmetadata', function() { enforce(this); });
                                v.addEventListener('canplay', function() { enforce(this); });
                                if (v.audioTracks && v.audioTracks.addEventListener) {
                                    v.audioTracks.addEventListener('addtrack', function() { enforce(v); });
                                    v.audioTracks.addEventListener('change', function() {
                                        if (window.__netflikPreferredAudio && window.__netflikPreferredAudio !== 'original') {
                                            setTimeout(function() { enforce(v); }, 80);
                                        }
                                    });
                                }
                            }
                        }
                        var frames = doc.querySelectorAll('iframe');
                        for (var j = 0; j < frames.length; j++) {
                            try {
                                if (frames[j].contentDocument) scan(frames[j].contentDocument);
                            } catch (e) {}
                        }
                    } catch (e) {}
                }
                scan(document);
            })();
        """.trimIndent()
    }

    fun buildSelectAudioJs(selector: String): String {
        val safe = selector.lowercase().replace("'", "")
        val isIndex = safe.toIntOrNull() != null
        return """
            (function() {
                window.__netflikPreferredAudio = '$safe';
                function apply(doc) {
                    if (!doc) return false;
                    try {
                        var vids = doc.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            var tracks = vids[i].audioTracks;
                            if (!tracks || tracks.length === 0) continue;
                            var matched = false;
                            for (var j = 0; j < tracks.length; j++) {
                                var hit = ${if (isIndex) "j === $safe" else "((tracks[j].language||'').toLowerCase().indexOf('$safe') === 0 || (tracks[j].label||'').toLowerCase().indexOf('$safe') !== -1)"};
                                if (hit) {
                                    for (var k = 0; k < tracks.length; k++) tracks[k].enabled = (k === j);
                                    window.__netflikPreferredAudio = (tracks[j].language || '$safe').toLowerCase();
                                    matched = true;
                                    break;
                                }
                            }
                            if (matched) return true;
                        }
                        var frames = doc.querySelectorAll('iframe');
                        for (var f = 0; f < frames.length; f++) {
                            try { if (frames[f].contentDocument && apply(frames[f].contentDocument)) return true; } catch (e) {}
                        }
                    } catch (e) {}
                    return false;
                }
                apply(document);
            })();
        """.trimIndent()
    }

    fun buildSelectSubtitleJs(selector: String): String {
        val safe = selector.lowercase().replace("'", "")
        val isOff = safe == "off"
        val isIndex = safe.toIntOrNull() != null
        return """
            (function() {
                window.__netflikPreferredSub = '$safe';
                function apply(doc) {
                    if (!doc) return;
                    try {
                        var vids = doc.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            var tracks = vids[i].textTracks;
                            if (!tracks || tracks.length === 0) continue;
                            for (var j = 0; j < tracks.length; j++) {
                                var kd = (tracks[j].kind || '').toLowerCase();
                                if (kd === 'metadata' || kd === 'chapters') continue;
                                if ($isOff) {
                                    tracks[j].mode = 'disabled';
                                } else {
                                    var hit = ${if (isIndex) "j === $safe" else "((tracks[j].language||'').toLowerCase().indexOf('$safe') === 0 || (tracks[j].label||'').toLowerCase().indexOf('$safe') !== -1)"};
                                    tracks[j].mode = hit ? 'showing' : 'disabled';
                                }
                            }
                        }
                        var frames = doc.querySelectorAll('iframe');
                        for (var f = 0; f < frames.length; f++) {
                            try { if (frames[f].contentDocument) apply(frames[f].contentDocument); } catch (e) {}
                        }
                    } catch (e) {}
                }
                apply(document);
            })();
        """.trimIndent()
    }

    fun buildPlaybackSpeedJs(speed: Float): String = """
        (function() {
            var rate = $speed;
            function apply(doc) {
                if (!doc) return;
                try {
                    var vids = doc.querySelectorAll('video');
                    for (var i = 0; i < vids.length; i++) {
                        vids[i].playbackRate = rate;
                    }
                    var frames = doc.querySelectorAll('iframe');
                    for (var f = 0; f < frames.length; f++) {
                        try { if (frames[f].contentDocument) apply(frames[f].contentDocument); } catch (e) {}
                    }
                } catch (e) {}
            }
            apply(document);
        })();
    """.trimIndent()

    fun parseSnapshot(rawEvaluateResult: String?): PlayerTracksSnapshot {
        if (rawEvaluateResult.isNullOrBlank() || rawEvaluateResult == "null") {
            return PlayerTracksSnapshot()
        }
        return runCatching {
            val unquoted = if (rawEvaluateResult.startsWith("\"") && rawEvaluateResult.endsWith("\"")) {
                JSONObject("{\"v\":$rawEvaluateResult}").getString("v")
            } else {
                rawEvaluateResult
            }
            val json = JSONObject(unquoted)
            val audioArr = json.optJSONArray("audio") ?: JSONArray()
            val subArr = json.optJSONArray("subs") ?: JSONArray()
            val audio = buildList {
                for (i in 0 until audioArr.length()) {
                    val o = audioArr.optJSONObject(i) ?: continue
                    add(
                        PlayerTrackInfo(
                            index = o.optInt("index", i),
                            label = o.optString("label"),
                            language = o.optString("language"),
                            active = o.optBoolean("active", false),
                        )
                    )
                }
            }
            val subs = buildList {
                for (i in 0 until subArr.length()) {
                    val o = subArr.optJSONObject(i) ?: continue
                    add(
                        PlayerTrackInfo(
                            index = o.optInt("index", i),
                            label = o.optString("label"),
                            language = o.optString("language"),
                            active = o.optBoolean("active", false),
                        )
                    )
                }
            }
            PlayerTracksSnapshot(
                audioTracks = audio,
                subtitleTracks = subs,
                playbackRate = json.optDouble("rate", 1.0).toFloat().coerceIn(0.5f, 2.5f),
                hasAccessibleVideo = json.optBoolean("hasVideo", false),
            )
        }.getOrDefault(PlayerTracksSnapshot())
    }
}
