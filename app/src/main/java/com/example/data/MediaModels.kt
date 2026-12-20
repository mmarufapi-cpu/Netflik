package com.example.data

import com.example.player.StreamSources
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
) {
    val isMovie: Boolean get() = mediaType != "tv"

    val posterUrl: String?
        get() = posterPath?.takeIf { it.isNotBlank() }?.let { "${StreamSources.TMDB_IMG_BASE}$it" }

    val backdropUrl: String?
        get() = backdropPath?.takeIf { it.isNotBlank() }
            ?.let { "${StreamSources.TMDB_BACKDROP_BASE}$it" }
            ?: posterUrl

    val year: String
        get() = releaseDate?.take(4)?.takeIf { it.length == 4 } ?: ""

    val formattedRating: String
        get() = if (voteAverage > 0.0) String.format(Locale.US, "%.1f", voteAverage) else "NR"

    val uniqueKey: String
        get() = "${mediaType}_$id"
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
) {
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
)

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data object MissingToken : ApiResult<Nothing>
    data class Error(val message: String) : ApiResult<Nothing>
}
