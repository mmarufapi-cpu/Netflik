package com.example.data

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Structured search intent parsed from a user's natural query
 * (e.g., "horror movie", "hindi thriller series 2024", "korean zombie drama").
 */
data class SearchIntent(
    val rawQuery: String,
    val normalizedQuery: String,
    val cleanedQuery: String,
    val mediaTypeFilter: String?, // "movie", "tv", or null
    val movieGenreIds: List<Int>,
    val tvGenreIds: List<Int>,
    val genreLabels: List<String>,
    val languageCode: String?,
    val languageLabel: String?,
    val year: Int?,
    val originCountryCode: String? = null,
    val originCountryLabel: String? = null,
    val yearStart: Int? = null,
    val yearEnd: Int? = null,
) {
    val hasDiscoveryFilters: Boolean
        get() = movieGenreIds.isNotEmpty() || tvGenreIds.isNotEmpty() ||
            languageCode != null || originCountryCode != null ||
            year != null || (yearStart != null && yearEnd != null)

    val isPureDiscoveryQuery: Boolean
        get() = hasDiscoveryFilters && (cleanedQuery.isBlank() || mediaTypeFilter != null && cleanedQuery.length <= 2)

    val summaryLabel: String?
        get() {
            val parts = buildList {
                originCountryLabel?.let(::add)
                languageLabel?.takeIf { !it.equals(originCountryLabel, ignoreCase = true) }?.let(::add)
                genreLabels.take(2).forEach(::add)
                when {
                    year != null -> add(year.toString())
                    yearStart != null -> add("${yearStart}s")
                }
                when (mediaTypeFilter) {
                    "movie" -> add("Movies")
                    "tv" -> add("Series")
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
}

private data class GenreAlias(
    val label: String,
    val movieIds: List<Int>,
    val tvIds: List<Int>,
)

/**
 * Smart search query parser, typo-tolerant fallback generator, and
 * metadata-aware multi-signal ranker (title + overview + genre + language + year + popularity).
 */
object SearchFuzzyMatcher {

    private val quickSuggestionCatalog = listOf(
        "Action Movies", "Horror Movies", "Comedy Movies", "Thriller Movies", "Romantic Movies",
        "Sci-Fi Movies", "Crime Series", "Documentary", "Animation", "Anime", "K-Drama",
        "Bangladesh", "Bangla Movies", "Dhallywood", "India", "Bollywood", "Hindi Movies",
        "South Indian", "Tamil Movies", "Telugu Movies", "Malayalam Movies", "Pakistan",
        "South Korea", "Korean Movies", "Japan", "Japanese Movies", "China", "C-Drama",
        "Turkey", "Turkish Drama", "USA", "Hollywood", "UK", "British Series", "France",
        "Spain", "Spanish Series", "Germany", "Italy", "Iran", "Thailand", "Indonesia",
        "90s Movies", "2000s Movies", "2010s Movies", "2020s Movies", "Mumbai", "Dhaka", "Tokyo", "Seoul",
    )

    fun suggestKeywords(rawPrefix: String, limit: Int = 4): List<String> {
        val q = rawPrefix.trim().lowercase()
        if (q.length < 2) return emptyList()
        val starts = quickSuggestionCatalog.filter { it.lowercase().startsWith(q) && !it.equals(rawPrefix.trim(), true) }
        val contains = quickSuggestionCatalog.filter {
            !it.lowercase().startsWith(q) && it.lowercase().contains(q) && !it.equals(rawPrefix.trim(), true)
        }
        return (starts + contains).distinctBy { it.lowercase() }.take(limit)
    }

    private val movieTypeWords = setOf("movie", "movies", "film", "films", "cinema", "flick", "flicks", "bollywood", "hollywood", "tollywood", "kollywood")
    private val tvTypeWords = setOf("series", "show", "shows", "tv", "webseries", "drama", "dramas", "kdrama", "season", "episode", "ep", "episodes", "sitcom")

    private val fillerWords = setOf(
        "movie", "movies", "film", "films", "cinema", "flick", "flicks",
        "series", "show", "shows", "tv", "webseries", "season", "ep", "episode", "episodes",
        "full", "hd", "4k", "watch", "online", "free", "download", "new", "latest",
        "best", "top", "popular", "good", "hit", "superhit", "latest", "trending",
        "dubbed", "sub", "subtitle", "subtitles", "in", "of", "for", "with", "about",
        "the", "a", "an", "and", "or", "all", "list", "please", "me", "find",
        "bollywood", "hollywood", "tollywood", "kollywood", "kdrama", "cdrama",
    )

    private val languageAliases: Map<String, Pair<String, String>> = mapOf(
        "hindi" to ("hi" to "Hindi"),
        "bollywood" to ("hi" to "Hindi"),
        "bangla" to ("bn" to "Bangla"),
        "bengali" to ("bn" to "Bangla"),
        "tollywood" to ("bn" to "Bangla"),
        "english" to ("en" to "English"),
        "hollywood" to ("en" to "English"),
        "tamil" to ("ta" to "Tamil"),
        "kollywood" to ("ta" to "Tamil"),
        "telugu" to ("te" to "Telugu"),
        "malayalam" to ("ml" to "Malayalam"),
        "kannada" to ("kn" to "Kannada"),
        "urdu" to ("ur" to "Urdu"),
        "korean" to ("ko" to "Korean"),
        "kdrama" to ("ko" to "Korean"),
        "japanese" to ("ja" to "Japanese"),
        "anime" to ("ja" to "Japanese"),
        "chinese" to ("zh" to "Chinese"),
        "mandarin" to ("zh" to "Chinese"),
        "cdrama" to ("zh" to "Chinese"),
        "spanish" to ("es" to "Spanish"),
        "french" to ("fr" to "French"),
        "german" to ("de" to "German"),
        "italian" to ("it" to "Italian"),
        "turkish" to ("tr" to "Turkish"),
        "arabic" to ("ar" to "Arabic"),
        "thai" to ("th" to "Thai"),
        "russian" to ("ru" to "Russian"),
        "portuguese" to ("pt" to "Portuguese"),
        "indonesian" to ("id" to "Indonesian"),
        "persian" to ("fa" to "Persian"),
        "iranian" to ("fa" to "Persian"),
        "punjabi" to ("pa" to "Punjabi"),
        "marathi" to ("mr" to "Marathi"),
        "gujarati" to ("gu" to "Gujarati"),
        "vietnamese" to ("vi" to "Vietnamese"),
        "filipino" to ("tl" to "Filipino"),
        "tagalog" to ("tl" to "Filipino"),
        "malay" to ("ms" to "Malay"),
        "swedish" to ("sv" to "Swedish"),
        "norwegian" to ("no" to "Norwegian"),
        "danish" to ("da" to "Danish"),
        "dutch" to ("nl" to "Dutch"),
        "polish" to ("pl" to "Polish"),
        "greek" to ("el" to "Greek"),
        "hebrew" to ("he" to "Hebrew"),
    )

    // Country / origin / region / industry aliases mapped to ISO 3166-1 alpha-2 codes (TMDB with_origin_country)
    private val countryAliases: Map<String, Pair<String, String>> = mapOf(
        "india" to ("IN" to "India"),
        "indian" to ("IN" to "India"),
        "bollywood" to ("IN" to "India"),
        "southindian" to ("IN" to "South India"),
        "kollywood" to ("IN" to "India"),
        "mollywood" to ("IN" to "India"),
        "sandalwood" to ("IN" to "India"),
        "mumbai" to ("IN" to "India"),
        "delhi" to ("IN" to "India"),
        "kolkata" to ("IN" to "India"),
        "kerala" to ("IN" to "India"),
        "punjab" to ("IN" to "India"),
        "chennai" to ("IN" to "India"),
        "hyderabad" to ("IN" to "India"),
        "bangladesh" to ("BD" to "Bangladesh"),
        "bangladeshi" to ("BD" to "Bangladesh"),
        "dhallywood" to ("BD" to "Bangladesh"),
        "dhaka" to ("BD" to "Bangladesh"),
        "bd" to ("BD" to "Bangladesh"),
        "korea" to ("KR" to "South Korea"),
        "korean" to ("KR" to "South Korea"),
        "southkorea" to ("KR" to "South Korea"),
        "kdrama" to ("KR" to "South Korea"),
        "seoul" to ("KR" to "South Korea"),
        "busan" to ("KR" to "South Korea"),
        "japan" to ("JP" to "Japan"),
        "japanese" to ("JP" to "Japan"),
        "jdrama" to ("JP" to "Japan"),
        "tokyo" to ("JP" to "Japan"),
        "osaka" to ("JP" to "Japan"),
        "china" to ("CN" to "China"),
        "chinese" to ("CN" to "China"),
        "cdrama" to ("CN" to "China"),
        "beijing" to ("CN" to "China"),
        "shanghai" to ("CN" to "China"),
        "hongkong" to ("HK" to "Hong Kong"),
        "taiwan" to ("TW" to "Taiwan"),
        "taiwanese" to ("TW" to "Taiwan"),
        "thailand" to ("TH" to "Thailand"),
        "thai" to ("TH" to "Thailand"),
        "bangkok" to ("TH" to "Thailand"),
        "indonesia" to ("ID" to "Indonesia"),
        "indonesian" to ("ID" to "Indonesia"),
        "jakarta" to ("ID" to "Indonesia"),
        "philippines" to ("PH" to "Philippines"),
        "filipino" to ("PH" to "Philippines"),
        "pinoy" to ("PH" to "Philippines"),
        "malaysia" to ("MY" to "Malaysia"),
        "malaysian" to ("MY" to "Malaysia"),
        "vietnam" to ("VN" to "Vietnam"),
        "vietnamese" to ("VN" to "Vietnam"),
        "pakistan" to ("PK" to "Pakistan"),
        "pakistani" to ("PK" to "Pakistan"),
        "lollywood" to ("PK" to "Pakistan"),
        "karachi" to ("PK" to "Pakistan"),
        "lahore" to ("PK" to "Pakistan"),
        "srilanka" to ("LK" to "Sri Lanka"),
        "nepal" to ("NP" to "Nepal"),
        "nepali" to ("NP" to "Nepal"),
        "iran" to ("IR" to "Iran"),
        "iranian" to ("IR" to "Iran"),
        "turkey" to ("TR" to "Turkey"),
        "turkish" to ("TR" to "Turkey"),
        "istanbul" to ("TR" to "Turkey"),
        "egypt" to ("EG" to "Egypt"),
        "egyptian" to ("EG" to "Egypt"),
        "cairo" to ("EG" to "Egypt"),
        "dubai" to ("AE" to "UAE"),
        "uae" to ("AE" to "UAE"),
        "saudi" to ("SA" to "Saudi Arabia"),
        "usa" to ("US" to "USA"),
        "us" to ("US" to "USA"),
        "america" to ("US" to "USA"),
        "american" to ("US" to "USA"),
        "hollywood" to ("US" to "USA"),
        "newyork" to ("US" to "USA"),
        "california" to ("US" to "USA"),
        "texas" to ("US" to "USA"),
        "miami" to ("US" to "USA"),
        "chicago" to ("US" to "USA"),
        "uk" to ("GB" to "UK"),
        "britain" to ("GB" to "UK"),
        "british" to ("GB" to "UK"),
        "england" to ("GB" to "UK"),
        "english" to ("GB" to "UK"),
        "london" to ("GB" to "UK"),
        "scotland" to ("GB" to "UK"),
        "ireland" to ("IE" to "Ireland"),
        "irish" to ("IE" to "Ireland"),
        "canada" to ("CA" to "Canada"),
        "canadian" to ("CA" to "Canada"),
        "toronto" to ("CA" to "Canada"),
        "australia" to ("AU" to "Australia"),
        "australian" to ("AU" to "Australia"),
        "sydney" to ("AU" to "Australia"),
        "newzealand" to ("NZ" to "New Zealand"),
        "france" to ("FR" to "France"),
        "french" to ("FR" to "France"),
        "paris" to ("FR" to "France"),
        "spain" to ("ES" to "Spain"),
        "spanish" to ("ES" to "Spain"),
        "madrid" to ("ES" to "Spain"),
        "mexico" to ("MX" to "Mexico"),
        "mexican" to ("MX" to "Mexico"),
        "brazil" to ("BR" to "Brazil"),
        "brazilian" to ("BR" to "Brazil"),
        "argentina" to ("AR" to "Argentina"),
        "colombia" to ("CO" to "Colombia"),
        "colombian" to ("CO" to "Colombia"),
        "germany" to ("DE" to "Germany"),
        "german" to ("DE" to "Germany"),
        "berlin" to ("DE" to "Germany"),
        "italy" to ("IT" to "Italy"),
        "italian" to ("IT" to "Italy"),
        "rome" to ("IT" to "Italy"),
        "russia" to ("RU" to "Russia"),
        "russian" to ("RU" to "Russia"),
        "moscow" to ("RU" to "Russia"),
        "poland" to ("PL" to "Poland"),
        "polish" to ("PL" to "Poland"),
        "sweden" to ("SE" to "Sweden"),
        "swedish" to ("SE" to "Sweden"),
        "norway" to ("NO" to "Norway"),
        "norwegian" to ("NO" to "Norway"),
        "denmark" to ("DK" to "Denmark"),
        "danish" to ("DK" to "Denmark"),
        "netherlands" to ("NL" to "Netherlands"),
        "dutch" to ("NL" to "Netherlands"),
        "nigeria" to ("NG" to "Nigeria"),
        "nollywood" to ("NG" to "Nigeria"),
        "southafrica" to ("ZA" to "South Africa"),
    )

    private val genreAliases: Map<String, GenreAlias> = mapOf(
        "horror" to GenreAlias("Horror", listOf(27), listOf(9648, 27)),
        "scary" to GenreAlias("Horror", listOf(27), listOf(9648)),
        "ghost" to GenreAlias("Horror", listOf(27), listOf(9648)),
        "zombie" to GenreAlias("Horror", listOf(27), listOf(10765, 9648)),
        "action" to GenreAlias("Action", listOf(28), listOf(10759)),
        "fight" to GenreAlias("Action", listOf(28), listOf(10759)),
        "adventure" to GenreAlias("Adventure", listOf(12), listOf(10759)),
        "comedy" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "funny" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "sitcom" to GenreAlias("Comedy", listOf(35), listOf(35)),
        "drama" to GenreAlias("Drama", listOf(18), listOf(18)),
        "emotional" to GenreAlias("Drama", listOf(18), listOf(18)),
        "thriller" to GenreAlias("Thriller", listOf(53), listOf(9648, 80)),
        "suspense" to GenreAlias("Thriller", listOf(53), listOf(9648)),
        "mystery" to GenreAlias("Mystery", listOf(9648), listOf(9648)),
        "crime" to GenreAlias("Crime", listOf(80), listOf(80)),
        "detective" to GenreAlias("Crime", listOf(80, 9648), listOf(80, 9648)),
        "mafia" to GenreAlias("Crime", listOf(80), listOf(80)),
        "gangster" to GenreAlias("Crime", listOf(80), listOf(80)),
        "scifi" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "science" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "space" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "alien" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "robot" to GenreAlias("Sci-Fi", listOf(878), listOf(10765)),
        "romance" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "romantic" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "love" to GenreAlias("Romance", listOf(10749), listOf(18)),
        "animation" to GenreAlias("Animation", listOf(16), listOf(16)),
        "animated" to GenreAlias("Animation", listOf(16), listOf(16)),
        "cartoon" to GenreAlias("Animation", listOf(16), listOf(16, 10762)),
        "anime" to GenreAlias("Anime", listOf(16), listOf(16)),
        "family" to GenreAlias("Family", listOf(10751), listOf(10751)),
        "kids" to GenreAlias("Kids", listOf(10751, 16), listOf(10762, 16)),
        "fantasy" to GenreAlias("Fantasy", listOf(14), listOf(10765)),
        "magic" to GenreAlias("Fantasy", listOf(14), listOf(10765)),
        "documentary" to GenreAlias("Documentary", listOf(99), listOf(99)),
        "history" to GenreAlias("History", listOf(36), listOf(10768, 99)),
        "historical" to GenreAlias("History", listOf(36), listOf(10768)),
        "war" to GenreAlias("War", listOf(10752), listOf(10768)),
        "western" to GenreAlias("Western", listOf(37), listOf(37)),
        "music" to GenreAlias("Music", listOf(10402), listOf(10402)),
        "musical" to GenreAlias("Music", listOf(10402), listOf(10402)),
        "biopic" to GenreAlias("Drama", listOf(18, 36), listOf(18)),
        "superhero" to GenreAlias("Action", listOf(28, 878), listOf(10759, 10765)),
        "spy" to GenreAlias("Thriller", listOf(28, 53), listOf(10759, 9648)),
        "heist" to GenreAlias("Crime", listOf(80, 53), listOf(80)),
        "survival" to GenreAlias("Thriller", listOf(12, 53), listOf(10759)),
        "disaster" to GenreAlias("Action", listOf(28, 12), listOf(10759)),
        "vampire" to GenreAlias("Horror", listOf(27, 14), listOf(10765, 9648)),
        "psychological" to GenreAlias("Thriller", listOf(53, 9648), listOf(9648)),
        "dark" to GenreAlias("Thriller", listOf(53, 80), listOf(80, 9648)),
        "reality" to GenreAlias("Reality", listOf(99), listOf(10764)),
        "talk" to GenreAlias("Talk", listOf(99), listOf(10767)),
    )

    private val compoundSuffixes = listOf(
        "man", "woman", "boy", "girl", "pool", "wars", "land", "world",
        "house", "club", "game", "games", "ring", "rings", "book", "dark",
        "night", "day", "time", "life", "love", "dead", "star", "black",
    )

    // Common misspellings across genres, languages, media words, and popular titles
    private val commonTypoFixes: Map<String, String> = mapOf(
        "horor" to "horror",
        "horrer" to "horror",
        "hrror" to "horror",
        "comdy" to "comedy",
        "comdey" to "comedy",
        "comady" to "comedy",
        "thriler" to "thriller",
        "thrillr" to "thriller",
        "acton" to "action",
        "actin" to "action",
        "aciton" to "action",
        "romnce" to "romance",
        "romanc" to "romance",
        "romntic" to "romantic",
        "drsma" to "drama",
        "drma" to "drama",
        "animaton" to "animation",
        "animtion" to "animation",
        "anmation" to "animation",
        "documentry" to "documentary",
        "documntary" to "documentary",
        "fantsy" to "fantasy",
        "fantcy" to "fantasy",
        "mystry" to "mystery",
        "mistary" to "mystery",
        "advnture" to "adventure",
        "adventer" to "adventure",
        "scfy" to "scifi",
        "sify" to "scifi",
        "scify" to "scifi",
        "carton" to "cartoon",
        "anmie" to "anime",
        "animie" to "anime",
        "korian" to "korean",
        "koren" to "korean",
        "bangl" to "bangla",
        "bengli" to "bengali",
        "bngla" to "bangla",
        "hndi" to "hindi",
        "hindee" to "hindi",
        "bolywood" to "bollywood",
        "bollywod" to "bollywood",
        "holywood" to "hollywood",
        "hollywod" to "hollywood",
        "jpanese" to "japanese",
        "japnese" to "japanese",
        "chines" to "chinese",
        "spnish" to "spanish",
        "turksh" to "turkish",
        "englsh" to "english",
        "movi" to "movie",
        "moive" to "movie",
        "mvoie" to "movie",
        "moivs" to "movies",
        "movis" to "movies",
        "flim" to "film",
        "seris" to "series",
        "sereis" to "series",
        "seres" to "series",
        "shwo" to "show",
        "avengars" to "avengers",
        "avngers" to "avengers",
        "avnegers" to "avengers",
        "avengres" to "avengers",
        "avengerz" to "avengers",
        "domsdy" to "doomsday",
        "doomsdy" to "doomsday",
        "spidermn" to "spider man",
        "spidrman" to "spider man",
        "spiedrman" to "spider man",
        "spiderman" to "spider man",
        "batmn" to "batman",
        "btman" to "batman",
        "suprman" to "superman",
        "supeman" to "superman",
        "ironmn" to "iron man",
        "deadpol" to "deadpool",
        "dedpool" to "deadpool",
        "wolveirne" to "wolverine",
        "wolvrn" to "wolverine",
        "intersteler" to "interstellar",
        "interstelar" to "interstellar",
        "intrstellar" to "interstellar",
        "incepshon" to "inception",
        "incption" to "inception",
        "opnheimer" to "oppenheimer",
        "openheimer" to "oppenheimer",
        "strnger" to "stranger",
        "strangr" to "stranger",
        "brakng" to "breaking",
        "breking" to "breaking",
        "jrasic" to "jurassic",
        "jurasc" to "jurassic",
        "poter" to "potter",
        "wik" to "wick",
        "jokr" to "joker",
        "squd" to "squid",
        "thron" to "thrones",
        "hiest" to "heist",
        "mony" to "money",
        "prision" to "prison",
        "wednsday" to "wednesday",
        "peky" to "peaky",
        "blndrs" to "blinders",
        "sherlok" to "sherlock",
        "frends" to "friends",
        "avatr" to "avatar",
        "gladiatr" to "gladiator",
        "titanik" to "titanic",
        "nruto" to "naruto",
        "slayr" to "slayer",
        "atack" to "attack",
        "titn" to "titan",
        "lki" to "loki",
        "drgn" to "dragon",
        "kfg" to "kgf",
        "pushp" to "pushpa",
        "jwan" to "jawan",
        "pathan" to "pathaan",
        "dngal" to "dangal",
        "bahubli" to "baahubali",
    )

    fun applyTypoCorrections(normalized: String): String {
        if (normalized.isBlank()) return ""
        return normalized
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { tok -> commonTypoFixes[tok] ?: tok }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun <T> fuzzyMatchKey(token: String, keys: Collection<String>, minSimilarity: Double = 0.78): String? {
        if (token.length < 4) return null
        var bestKey: String? = null
        var bestScore = minSimilarity
        for (key in keys) {
            if (key.length < 4) continue
            if (kotlin.math.abs(key.length - token.length) > 2) continue
            val s = similarity(token, key)
            if (s >= bestScore) {
                bestScore = s
                bestKey = key
            }
        }
        return bestKey
    }

    fun normalizeQuery(raw: String): String {
        return raw.lowercase()
            .replace("sci-fi", "scifi")
            .replace("sci fi", "scifi")
            .replace("k-drama", "kdrama")
            .replace("k drama", "kdrama")
            .replace("c-drama", "cdrama")
            .replace("j-drama", "jdrama")
            .replace("web series", "webseries")
            .replace("south indian", "southindian")
            .replace("south korea", "southkorea")
            .replace("south africa", "southafrica")
            .replace("new york", "newyork")
            .replace("new zealand", "newzealand")
            .replace("hong kong", "hongkong")
            .replace("sri lanka", "srilanka")
            .replace("saudi arabia", "saudi")
            .replace("united states", "usa")
            .replace("united kingdom", "uk")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Parses genre, language, year, media-type intent, and cleaned keyword terms from a raw search string.
     */
    fun parseIntent(rawQuery: String): SearchIntent {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isBlank()) {
            return SearchIntent(
                rawQuery = rawQuery,
                normalizedQuery = "",
                cleanedQuery = "",
                mediaTypeFilter = null,
                movieGenreIds = emptyList(),
                tvGenreIds = emptyList(),
                genreLabels = emptyList(),
                languageCode = null,
                languageLabel = null,
                year = null,
            )
        }

        val corrected = applyTypoCorrections(normalized)
        val tokens = corrected.split(" ").filter { it.isNotBlank() }

        var hasMovie = false
        var hasTv = false
        var languageCode: String? = null
        var languageLabel: String? = null
        var originCountryCode: String? = null
        var originCountryLabel: String? = null
        var year: Int? = null
        var yearStart: Int? = null
        var yearEnd: Int? = null
        val movieGenres = LinkedHashSet<Int>()
        val tvGenres = LinkedHashSet<Int>()
        val genreLabels = LinkedHashSet<String>()
        val remainingTokens = mutableListOf<String>()

        for (tok in tokens) {
            var consumed = false

            if (tok.matches(Regex("^(19[5-9]\\d|20[0-3]\\d)$"))) {
                year = tok.toIntOrNull()
                consumed = true
            } else if (tok.matches(Regex("^(\\d0s|19[5-9]0s|20[0-2]0s)$"))) {
                val baseDecade = when {
                    tok.length == 3 -> {
                        val d = tok.take(2).toIntOrNull() ?: 0
                        if (d >= 50) 1900 + d else 2000 + d
                    }
                    else -> tok.take(4).toIntOrNull()
                }
                if (baseDecade != null) {
                    yearStart = baseDecade
                    yearEnd = baseDecade + 9
                    consumed = true
                }
            }

            if (tok in movieTypeWords) {
                hasMovie = true
                consumed = true
            } else if (tok in tvTypeWords) {
                hasTv = true
                consumed = true
            } else if (tok.length >= 4 && !consumed) {
                if (fuzzyMatchKey<Unit>(tok, movieTypeWords, 0.80) != null) {
                    hasMovie = true
                    consumed = true
                } else if (fuzzyMatchKey<Unit>(tok, tvTypeWords, 0.80) != null) {
                    hasTv = true
                    consumed = true
                }
            }

            val exactCountry = countryAliases[tok]
            if (exactCountry != null) {
                if (originCountryCode == null) {
                    originCountryCode = exactCountry.first
                    originCountryLabel = exactCountry.second
                }
                consumed = true
            } else if (!consumed && tok.length >= 5) {
                fuzzyMatchKey<Unit>(tok, countryAliases.keys, 0.82)?.let { matchedKey ->
                    countryAliases[matchedKey]?.let { (code, label) ->
                        if (originCountryCode == null) {
                            originCountryCode = code
                            originCountryLabel = label
                        }
                        consumed = true
                    }
                }
            }

            val exactLang = languageAliases[tok]
            if (exactLang != null) {
                if (languageCode == null) {
                    languageCode = exactLang.first
                    languageLabel = exactLang.second
                }
                consumed = true
            } else if (!consumed && tok.length >= 5) {
                fuzzyMatchKey<Unit>(tok, languageAliases.keys, 0.80)?.let { matchedKey ->
                    languageAliases[matchedKey]?.let { (code, label) ->
                        if (languageCode == null) {
                            languageCode = code
                            languageLabel = label
                        }
                        consumed = true
                    }
                }
            }

            val exactGenre = genreAliases[tok]
            if (exactGenre != null) {
                movieGenres.addAll(exactGenre.movieIds)
                tvGenres.addAll(exactGenre.tvIds)
                genreLabels.add(exactGenre.label)
                consumed = true
            } else if (!consumed && tok.length >= 5) {
                fuzzyMatchKey<Unit>(tok, genreAliases.keys, 0.78)?.let { matchedKey ->
                    genreAliases[matchedKey]?.let { alias ->
                        movieGenres.addAll(alias.movieIds)
                        tvGenres.addAll(alias.tvIds)
                        genreLabels.add(alias.label)
                        consumed = true
                    }
                }
            }

            if (tok in fillerWords) {
                consumed = true
            }

            if (!consumed) {
                remainingTokens.add(tok)
            }
        }

        val mediaTypeFilter = when {
            hasMovie && !hasTv -> "movie"
            hasTv && !hasMovie -> "tv"
            else -> null
        }

        val cleaned = remainingTokens.joinToString(" ").trim()
        return SearchIntent(
            rawQuery = rawQuery,
            normalizedQuery = normalized,
            cleanedQuery = cleaned,
            mediaTypeFilter = mediaTypeFilter,
            movieGenreIds = movieGenres.toList(),
            tvGenreIds = tvGenres.toList(),
            genreLabels = genreLabels.toList(),
            languageCode = languageCode,
            languageLabel = languageLabel,
            year = year,
            originCountryCode = originCountryCode,
            originCountryLabel = originCountryLabel,
            yearStart = yearStart,
            yearEnd = yearEnd,
        )
    }

    fun stripFillerWords(normalized: String): String {
        val tokens = normalized.split(" ").filter { it.isNotBlank() }
        val filtered = tokens.filterNot { it in fillerWords }
        return if (filtered.isNotEmpty()) filtered.joinToString(" ") else normalized
    }

    fun collapseRepeatedLetters(input: String): String {
        return input.replace(Regex("(.)\\1{2,}"), "$1$1")
            .replace(Regex("(.)\\1"), "$1")
    }

    /**
     * Generates a prioritized, deduplicated list of fallback TMDB search queries
     * to recover from typos, missing vowels, extra letters, or joined words.
     */
    fun buildFallbackQueries(rawQuery: String): List<String> {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isBlank()) return emptyList()

        val stripped = stripFillerWords(normalized)
        val corrected = applyTypoCorrections(stripped)
        val candidates = LinkedHashSet<String>()

        fun addCandidate(q: String) {
            val clean = q.trim()
            if (clean.length >= 2 && clean != normalized && clean != rawQuery.trim().lowercase()) {
                candidates.add(clean)
            }
        }

        if (corrected != stripped) addCandidate(corrected)
        if (stripped != normalized) addCandidate(stripped)

        val collapsed = collapseRepeatedLetters(corrected)
        if (collapsed != corrected) addCandidate(collapsed)

        val tokens = stripped.split(" ").filter { it.length >= 2 }
        for (token in tokens) {
            for (suffix in compoundSuffixes) {
                if (token.length > suffix.length + 2 && token.endsWith(suffix)) {
                    val split = token.removeSuffix(suffix) + " " + suffix
                    addCandidate(stripped.replace(token, split))
                }
            }
        }

        val phoneticVariants = listOf(
            stripped.replace("ph", "f"),
            stripped.replace("ck", "k"),
            stripped.replace("ee", "i"),
            stripped.replace("oo", "u"),
            stripped.replace("z", "s"),
            stripped.replace("y", "i"),
            stripped.replace("k", "c"),
            stripped.replace("a", "e"),
            stripped.replace("e", "a"),
        )
        phoneticVariants.forEach { addCandidate(it) }

        tokens.filter { it.length >= 3 }
            .sortedByDescending { it.length }
            .forEach { token ->
                addCandidate(token)
                val collapsedTok = collapseRepeatedLetters(token)
                if (collapsedTok.length >= 3) addCandidate(collapsedTok)
            }

        val primaryWord = tokens.maxByOrNull { it.length } ?: stripped
        if (primaryWord.length >= 5) {
            addCandidate(primaryWord.take(max(4, (primaryWord.length * 0.65).toInt())))
            addCandidate(primaryWord.take(4))
        } else if (primaryWord.length == 4) {
            addCandidate(primaryWord.take(3))
        }

        if (primaryWord.length >= 6) {
            addCandidate(primaryWord.drop(2))
        }

        return candidates.toList().take(10)
    }

    /**
     * Finds the strongest matching known title from the in-memory catalog to correct heavy typos
     * (e.g., "avnegers domsdy" -> "Avengers: Doomsday").
     */
    fun findBestTitleCorrection(rawQuery: String, catalog: List<MediaItem>): String? {
        val cleaned = stripFillerWords(applyTypoCorrections(normalizeQuery(rawQuery)))
        if (cleaned.length < 3 || catalog.isEmpty()) return null
        var bestTitle: String? = null
        var bestScore = 0.0
        var bestPop = 0.0
        for (item in catalog) {
            val s = scoreMatch(cleaned, item.title)
            if (s >= 0.58 && (s > bestScore || (s == bestScore && item.popularity > bestPop))) {
                bestScore = s
                bestPop = item.popularity
                bestTitle = item.title
            }
        }
        val normTitle = bestTitle?.let(::normalizeQuery).orEmpty()
        return if (bestTitle != null && normTitle != normalizeQuery(rawQuery)) bestTitle else null
    }

    /**
     * Multi-signal ranking score combining title similarity, metadata alignment
     * (overview tokens, genres, language, year, media type), and authority/popularity.
     */
    fun scoreMetadataMatch(
        intent: SearchIntent,
        item: MediaItem,
        isFromPersonCredit: Boolean = false,
        isFromDiscovery: Boolean = false,
    ): Double {
        val queryForTitle = intent.cleanedQuery.ifBlank { intent.normalizedQuery }
        val titleScore = if (queryForTitle.isNotBlank()) scoreMatch(queryForTitle, item.title) else 0.0

        // Overview metadata keyword bonus
        var overviewScore = 0.0
        if (item.overview.isNotBlank() && queryForTitle.length >= 3) {
            val overviewNorm = normalizeQuery(item.overview)
            val qTokens = queryForTitle.split(" ").filter { it.length >= 3 }
            if (qTokens.isNotEmpty()) {
                val matched = qTokens.count { overviewNorm.contains(it) }
                overviewScore = (matched.toDouble() / qTokens.size.toDouble()) * 0.35
            }
        }

        // Metadata filter alignment bonus
        var metaBonus = 0.0
        if (intent.mediaTypeFilter != null && item.mediaType == intent.mediaTypeFilter) {
            metaBonus += 0.22
        }
        if (intent.languageCode != null && item.originalLanguage.equals(intent.languageCode, ignoreCase = true)) {
            metaBonus += 0.28
        }
        if (intent.year != null && item.year == intent.year.toString()) {
            metaBonus += 0.24
        } else if (intent.yearStart != null && intent.yearEnd != null) {
            val itemYear = item.year.toIntOrNull()
            if (itemYear != null && itemYear in intent.yearStart..intent.yearEnd) {
                metaBonus += 0.22
            }
        }
        val wantedGenres = if (item.isMovie) intent.movieGenreIds else intent.tvGenreIds
        if (wantedGenres.isNotEmpty() && item.genreIds.any { it in wantedGenres }) {
            metaBonus += 0.32
        }
        if (isFromPersonCredit) {
            metaBonus += 0.38
        }
        if (isFromDiscovery && intent.hasDiscoveryFilters) {
            metaBonus += 0.28
        }

        // Popularity & rating authority tie-breaker (like major streaming apps)
        val popularityBoost = (ln(item.popularity.coerceAtLeast(1.0)) * 0.045).coerceAtMost(0.28)
        val voteBoost = (ln((item.voteCount + 1).toDouble()) * 0.032).coerceAtMost(0.24)
        val ratingBoost = (item.voteAverage / 10.0) * 0.08

        return titleScore + overviewScore + metaBonus + popularityBoost + voteBoost + ratingBoost
    }

    /**
     * Scores how well a media title matches a user's query in [0.0, 1.0].
     */
    fun scoreMatch(rawQuery: String, title: String): Double {
        val q = stripFillerWords(normalizeQuery(rawQuery))
        val t = normalizeQuery(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        if (t == q) return 1.0
        if (t.startsWith(q)) return 0.95
        if (t.contains(q)) return 0.88

        val qNoSpace = q.replace(" ", "")
        val tNoSpace = t.replace(" ", "")
        if (tNoSpace == qNoSpace) return 0.96
        if (tNoSpace.contains(qNoSpace)) return 0.84

        val fullEdit = similarity(qNoSpace, tNoSpace)
        val bigramSim = diceSimilarity(qNoSpace, tNoSpace)
        val skeletonSim = similarity(consonantSkeleton(qNoSpace), consonantSkeleton(tNoSpace))

        val qTokens = q.split(" ").filter { it.length >= 2 }
        val tTokens = t.split(" ").filter { it.length >= 2 }
        val tokenScore = if (qTokens.isNotEmpty() && tTokens.isNotEmpty()) {
            qTokens.map { qt ->
                tTokens.maxOf { tt ->
                    when {
                        tt == qt -> 1.0
                        tt.startsWith(qt) || qt.startsWith(tt) -> 0.85
                        else -> max(
                            similarity(qt, tt),
                            similarity(consonantSkeleton(qt), consonantSkeleton(tt)) * 0.92,
                        )
                    }
                }
            }.average()
        } else {
            0.0
        }

        return maxOf(
            fullEdit * 0.95,
            tokenScore * 0.93,
            (bigramSim * 0.55 + skeletonSim * 0.45) * 0.90,
        ).coerceIn(0.0, 1.0)
    }

    private fun consonantSkeleton(s: String): String {
        val noVowels = s.replace(Regex("[aeiouy]"), "")
        return collapseRepeatedLetters(noVowels.ifEmpty { s })
    }

    private fun diceSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) {
            return if (a == b) 1.0 else 0.0
        }
        val aBigrams = HashMap<String, Int>()
        for (i in 0 until a.length - 1) {
            val bg = a.substring(i, i + 2)
            aBigrams[bg] = (aBigrams[bg] ?: 0) + 1
        }
        var overlap = 0
        for (i in 0 until b.length - 1) {
            val bg = b.substring(i, i + 2)
            val count = aBigrams[bg] ?: 0
            if (count > 0) {
                overlap++
                aBigrams[bg] = count - 1
            }
        }
        return (2.0 * overlap) / ((a.length - 1) + (b.length - 1))
    }

    private fun similarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = damerauLevenshtein(a, b)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    /**
     * Optimal String Alignment (Damerau-Levenshtein) treats adjacent transpositions
     * (e.g., "spiedr" -> "spider", "moive" -> "movie") as a single typo instead of two.
     */
    private fun damerauLevenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val n = a.length
        val m = b.length
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, d[i - 2][j - 2] + 1)
                }
                d[i][j] = best
            }
        }
        return d[n][m]
    }
}
