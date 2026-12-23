package com.example.data

import com.example.player.StreamSources
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class MediaItem(
    val id: Int,
    val mediaType: String, // "movie" or "tv"
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: String?,
    val voteAverage: Double,
    val voteCount: Int = 0,
    val genreIds: List<Int> = emptyList(),
    val originalLanguage: String? = null,
    val popularity: Double = 0.0,
) {
    val isMovie: Boolean get() = mediaType != "tv"

    val posterUrl: String?
        get() = posterPath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_IMG_BASE}$it" }

    val heroPosterUrl: String?
        get() = posterPath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_POSTER_HERO_BASE}$it" }

    val backdropUrl: String?
        get() = backdropPath?.takeIf { it.isNotBlank() }
            ?.let { "${StreamSources.TMDB_BACKDROP_BASE}$it" }
            ?: heroPosterUrl
            ?: posterUrl

    val year: String
        get() = releaseDate?.take(4)?.takeIf { it.length == 4 } ?: ""

    val formattedRating: String
        get() = if (voteAverage > 0.0) String.format(Locale.US, "%.1f", voteAverage) else "NR"

    val uniqueKey: String
        get() = "${mediaType}_$id"

    val formattedReleaseDate: String?
        get() {
            val raw = releaseDate?.trim()?.take(10) ?: return null
            if (raw.length != 10 || raw[4] != '-' || raw[7] != '-') return null
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    isLenient = false
                }.parse(raw)
            }.getOrNull() ?: return null
            return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(parsed)
        }

    val isUpcoming: Boolean
        get() {
            val raw = releaseDate?.trim()?.take(10) ?: return false
            if (raw.length != 10 || raw[4] != '-' || raw[7] != '-') return false
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    isLenient = false
                }.parse(raw)
            }.getOrNull() ?: return false
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            return parsed.time > todayStart
        }
}

data class CastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profilePath: String?,
) {
    val profileUrl: String?
        get() = profilePath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_IMG_BASE}$it" }
}

data class SeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val posterPath: String?,
)

data class TrailerItem(
    val key: String,
    val name: String,
    val site: String,
    val type: String,
    val official: Boolean = false,
) {
    val youtubeUrl: String
        get() = "https://www.youtube.com/watch?v=$key"

    val thumbnailUrl: String
        get() = "https://img.youtube.com/vi/$key/hqdefault.jpg"
}

data class MediaDetail(
    val item: MediaItem,
    val genres: List<String>,
    val runtimeMinutes: Int?,
    val numberOfSeasons: Int?,
    val numberOfEpisodes: Int?,
    val status: String?,
    val tagline: String?,
    val imdbId: String?,
    val seasons: List<SeasonSummary>,
    val cast: List<CastMember> = emptyList(),
    val trailers: List<TrailerItem> = emptyList(),
    val logoPath: String? = null,
) {
    val logoUrl: String?
        get() = logoPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }

    val isUpcoming: Boolean
        get() {
            if (item.isUpcoming) return true
            val st = status?.trim()?.lowercase(Locale.US) ?: return false
            return st in setOf("planned", "in production", "post production", "rumored")
        }

    val formattedDuration: String?
        get() = when {
            item.isMovie && runtimeMinutes != null && runtimeMinutes > 0 -> {
                val hours = runtimeMinutes / 60
                val mins = runtimeMinutes % 60
                if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
            }
            !item.isMovie && numberOfSeasons != null && numberOfSeasons > 0 -> {
                val label = if (numberOfSeasons == 1) "Season" else "Seasons"
                "$numberOfSeasons $label"
            }
            else -> null
        }
}

data class EpisodeItem(
    val episodeNumber: Int,
    val seasonNumber: Int,
    val name: String,
    val overview: String,
    val stillPath: String?,
    val runtime: Int?,
    val airDate: String?,
    val voteAverage: Double,
) {
    val stillUrl: String?
        get() = stillPath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_IMG_BASE}$it" }
}

data class WatchHistoryEntry(
    val item: MediaItem,
    val season: Int = 1,
    val episode: Int = 1,
    val sourceId: String = "vidrift",
    val updatedAt: Long = System.currentTimeMillis(),
)

data class HomeFeedData(
    val featured: MediaItem?,
    val topRated: List<MediaItem>,
    val trendingMovies: List<MediaItem>,
    val trendingTv: List<MediaItem>,
    val kidsItems: List<MediaItem>,
    val recommended: List<MediaItem>,
    val recommendedFromTitle: String?,
    val nowPlayingMovies: List<MediaItem> = emptyList(),
    val popularMovies: List<MediaItem> = emptyList(),
    val popularTv: List<MediaItem> = emptyList(),
    val airingTodayTv: List<MediaItem> = emptyList(),
)

enum class HomeTab(
    val label: String,
    val movieGenreIds: List<Int> = emptyList(),
    val tvGenreIds: List<Int> = emptyList(),
    val allowedMovieGenres: Set<Int> = movieGenreIds.toSet(),
    val allowedTvGenres: Set<Int> = tvGenreIds.toSet(),
    val excludeMovieGenres: String? = null,
    val excludeTvGenres: String? = null,
    val tvKeywordQuery: String? = null,
    val isMovieOnly: Boolean = false,
    val isTvOnly: Boolean = false,
) {
    ALL("All"),
    ACTION(
        label = "Action",
        movieGenreIds = listOf(28),
        tvGenreIds = listOf(10759),
        excludeMovieGenres = "10762",
        excludeTvGenres = "10762",
    ),
    COMEDY(
        label = "Comedy",
        movieGenreIds = listOf(35),
        tvGenreIds = listOf(35),
        excludeMovieGenres = "27,10752",
        excludeTvGenres = "10768",
    ),
    DRAMA(
        label = "Drama",
        movieGenreIds = listOf(18),
        tvGenreIds = listOf(18),
        excludeMovieGenres = "10762,16",
        excludeTvGenres = "10762,16,10764,10767",
    ),
    THRILLER(
        label = "Thriller",
        movieGenreIds = listOf(53),
        tvGenreIds = listOf(9648, 80),
        allowedTvGenres = setOf(9648, 80),
        excludeMovieGenres = "16,10751,35",
        excludeTvGenres = "16,10762,10751,35",
    ),
    SCI_FI(
        label = "Sci-Fi",
        movieGenreIds = listOf(878),
        tvGenreIds = listOf(10765),
        excludeMovieGenres = "10762",
        excludeTvGenres = "10762",
    ),
    HORROR(
        label = "Horror",
        movieGenreIds = listOf(27),
        tvGenreIds = listOf(9648),
        allowedTvGenres = setOf(9648, 10765, 18),
        excludeMovieGenres = "16,10751,10749",
        excludeTvGenres = "16,10762,10751,35",
        tvKeywordQuery = "horror",
    ),
    ROMANCE(
        label = "Romance",
        movieGenreIds = listOf(10749),
        tvGenreIds = listOf(18),
        allowedTvGenres = setOf(18, 35, 10749),
        excludeMovieGenres = "27,10752,80",
        excludeTvGenres = "80,9648,10768,10762,16",
        tvKeywordQuery = "romance",
    ),
    ANIMATION(
        label = "Animation",
        movieGenreIds = listOf(16),
        tvGenreIds = listOf(16),
    ),
    DOCUMENTARY(
        label = "Documentary",
        movieGenreIds = listOf(99),
        tvGenreIds = listOf(99),
    ),
    KIDS(
        label = "Kids",
        movieGenreIds = listOf(10751, 16),
        tvGenreIds = listOf(10762),
        allowedMovieGenres = setOf(10751, 16),
        allowedTvGenres = setOf(10762, 16, 10751),
        excludeMovieGenres = "27,53,80,10752",
        excludeTvGenres = "80,9648,10768",
    ),
    MOVIE(
        label = "Movie",
        isMovieOnly = true,
    ),
    TV_SHOW(
        label = "TV show",
        isTvOnly = true,
    );

    val includeMovies: Boolean get() = !isTvOnly
    val includeTv: Boolean get() = !isMovieOnly

    fun matchesStrict(item: MediaItem): Boolean {
        if (this == ALL) return true
        if (isMovieOnly) return item.isMovie
        if (isTvOnly) return !item.isMovie
        // Genre tabs: strictly check media type genre list when TMDB returned genreIds
        val ids = item.genreIds
        if (ids.isEmpty()) return true
        return if (item.isMovie) {
            ids.any { it in allowedMovieGenres }
        } else {
            ids.any { it in allowedTvGenres }
        }
    }
}

data class HomeTabSection(
    val key: String,
    val title: String,
    val items: List<MediaItem>,
    val showTypeBadge: Boolean = false,
)

data class HomeTabFeedData(
    val tab: HomeTab,
    val heroItems: List<MediaItem>,
    val sections: List<HomeTabSection>,
)

data class PersonDetail(
    val id: Int,
    val name: String,
    val biography: String,
    val birthday: String?,
    val deathday: String?,
    val placeOfBirth: String?,
    val knownForDepartment: String?,
    val profilePath: String?,
    val credits: List<MediaItem>,
) {
    val profileUrl: String?
        get() = profilePath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_IMG_BASE}$it" }
}

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data object MissingToken : ApiResult<Nothing>
    data class Error(val message: String) : ApiResult<Nothing>
}
