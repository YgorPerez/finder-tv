package com.nuvio.tv.finder.api

/** What a film or a TV show is in the Finder catalog. */
enum class FinderFilmKind { FILM, SHOW }

/** A title the Finder recommended, by its IMDb id. */
data class FinderFilm(
    val imdbId: String,
    val kind: FinderFilmKind,
    val title: String
)

enum class FinderSubtitleSize { SMALL, MEDIUM, LARGE }

enum class FinderSubtitleStyle { WHITE, YELLOW, CYAN, GREEN }

/**
 * A Pessoa's Perfil de reprodução (filmes #1811), as `/api/tv/perfis` gives it. Languages are the
 * Finder's codes (`pt-BR`, `en`, `es`...); the defaults are the Finder's.
 */
data class FinderPlaybackProfile(
    val preferredAudioLanguage: String = "pt-BR",
    val fallbackAudioLanguage: String = "en",
    val subtitleLanguage: String = "pt-BR",
    val subtitlesOnlyWhenAudioDiffers: Boolean = true,
    val subtitleSize: FinderSubtitleSize = FinderSubtitleSize.MEDIUM,
    val subtitleStyle: FinderSubtitleStyle = FinderSubtitleStyle.WHITE
)

/** A member of the Casa the TV is paired with. */
data class FinderProfile(
    val slug: String,
    val name: String,
    val playback: FinderPlaybackProfile = FinderPlaybackProfile()
)
