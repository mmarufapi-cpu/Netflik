package com.example.player

import android.net.Uri
import com.example.BuildConfig

data class PlayerSource(
    val id: String,
    val label: String,
    val idType: String = "tmdb", // "tmdb", "imdb", or "kinopoisk"
    val movieOnly: Boolean = false,
    val params: Map<String, String> = emptyMap(),
    val movieUrl: (String) -> String,
    val tvUrl: ((String, Int, Int) -> String)? = null,
)

object StreamSources {
    const val TMDB_BASE = "https://api.themoviedb.org/3"
    const val TMDB_IMG_BASE = "https://image.tmdb.org/t/p/w500"
    const val TMDB_POSTER_HERO_BASE = "https://image.tmdb.org/t/p/w780"
    const val TMDB_BACKDROP_BASE = "https://image.tmdb.org/t/p/w1280"
    const val ANILIST_API = "https://graphql.anilist.co"

    // Loaded from .env via Secrets Gradle Plugin (configure TMDB_READ_TOKEN in AI Studio Secrets)
    val TMDB_READ_TOKEN: String
        get() = BuildConfig.TMDB_READ_TOKEN

    val sources = listOf(
        PlayerSource(
            id = "vidrift",
            label = "Stream 1",
            params = mapOf("title" to "true", "hide" to "next,episodes,cast"),
            movieUrl = { id -> "https://embed.vidrift.net/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://embed.vidrift.net/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidsrc",
            label = "Stream 2",
            params = mapOf("autoplay" to "1"),
            movieUrl = { id -> "https://vsembed.su/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://vsembed.su/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidfast",
            label = "Stream 3",
            params = mapOf(
                "autoPlay" to "true",
                "poster" to "true",
                "title" to "true",
                "pip" to "hide"
            ),
            movieUrl = { id -> "https://vidfast.vc/movie/$id" },
            tvUrl = { id, s, e -> "https://vidfast.vc/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidlove",
            label = "Stream 4",
            params = mapOf(
                "autoplay" to "true",
                "autonext" to "false",
                "hidenextbutton" to "true"
            ),
            movieUrl = { id -> "https://player.vidlove.cc/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://player.vidlove.cc/embed/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "aether",
            label = "Stream 5",
            movieUrl = { id -> "https://aether.ist/media/tmdb-movie-$id" },
            tvUrl = { id, s, e -> "https://aether.ist/media/tmdb-tv-$id/$s/$e" }
        ),
        PlayerSource(
            id = "vidnest",
            label = "Stream 6",
            movieUrl = { id -> "https://vidnest.fun/movie/$id" },
            tvUrl = { id, s, e -> "https://vidnest.fun/tv/$id/$s/$e" }
        ),
        PlayerSource(
            id = "devideosrc",
            label = "Stream 7 (DE)",
            idType = "imdb",
            params = mapOf("autoplay" to "1", "muted" to "0"),
            movieUrl = { imdbId -> "https://devideosrc.co/custom/movie/$imdbId" },
            tvUrl = { imdbId, s, e -> "https://devideosrc.co/custom/serial/$imdbId/$s/$e" }
        ),
        PlayerSource(
            id = "frembed",
            label = "Stream 8 (FR)",
            movieUrl = { id -> "https://frembed.uno/embed/movie/$id" },
            tvUrl = { id, s, e -> "https://frembed.uno/embed/serie/$id?sa=$s&epi=$e" }
        ),
        PlayerSource(
            id = "kinohub",
            label = "Stream 9 (RU)",
            idType = "kinopoisk",
            movieOnly = true,
            movieUrl = { kpId -> "https://on.kinohub.vip/movie/$kpId" }
        )
    )

    fun getEmbedUrl(
        sourceId: String,
        isMovie: Boolean,
        id: String,
        season: Int = 1,
        episode: Int = 1
    ): String? {
        val src = sources.find { it.id == sourceId } ?: sources.first()
        val base = if (isMovie) {
            src.movieUrl(id)
        } else {
            src.tvUrl?.invoke(id, season, episode) ?: return null
        }

        val builder = Uri.parse(base).buildUpon()
        src.params.forEach { (k, v) -> builder.appendQueryParameter(k, v) }
        return builder.build().toString()
    }
}
