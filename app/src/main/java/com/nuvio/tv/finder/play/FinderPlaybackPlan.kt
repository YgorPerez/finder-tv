package com.nuvio.tv.finder.play

import com.nuvio.tv.finder.api.FinderProfile

/**
 * The player settings one Finder playback writes, from the Perfil de reprodução of whoever chose
 * the film (the first profile, map #1802). Language codes are the player's (`pt-br`, `en`).
 *
 * [subtitlesOnlyWhenAudioDiffers] is the player's forced-subtitle mode: when the audio is in the
 * subtitle language, only forced subtitles show; otherwise the full ones do.
 */
data class FinderPlaybackPlan(
    val audio: FinderAudioPreference,
    val audioLanguage: String,
    val fallbackAudioLanguage: String,
    val subtitleLanguage: String,
    val subtitlesOnlyWhenAudioDiffers: Boolean,
    val subtitleSizePercent: Int,
    val subtitleTextColor: Int
) {
    /** The player's second audio choice; none when it repeats the first. */
    val secondaryAudioLanguage: String?
        get() = fallbackAudioLanguage.takeIf { it != audioLanguage }

    companion object {
        fun of(profiles: List<FinderProfile>): FinderPlaybackPlan {
            val chooser = requireNotNull(profiles.firstOrNull()) { "Finder playback needs a profile" }.playbackProfile
            return FinderPlaybackPlan(
                audio = FinderAudioPreference(chooser.preferredAudioLanguage, chooser.fallbackAudioLanguage),
                audioLanguage = playerLanguage(chooser.preferredAudioLanguage),
                fallbackAudioLanguage = playerLanguage(chooser.fallbackAudioLanguage),
                subtitleLanguage = playerLanguage(chooser.subtitleLanguage),
                subtitlesOnlyWhenAudioDiffers = chooser.subtitlesOnlyWhenAudioDiffers,
                subtitleSizePercent = when (chooser.subtitleSize) {
                    "small" -> 80
                    "large" -> 130
                    else -> 100
                },
                subtitleTextColor = when (chooser.subtitleStyle) {
                    "yellow" -> 0xFFFFEB3B
                    "cyan" -> 0xFF4DD0E1
                    "green" -> 0xFF8BC34A
                    else -> 0xFFFFFFFF
                }.toInt()
            )
        }

        /** `pt-BR` is the player's `pt-br`; the other Finder codes are already its own. */
        private fun playerLanguage(code: String) = code.trim().lowercase()
    }
}
