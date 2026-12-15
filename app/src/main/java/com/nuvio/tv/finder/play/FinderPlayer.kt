package com.nuvio.tv.finder.play

import android.content.Context
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.finder.api.FinderFilm
import com.nuvio.tv.finder.api.FinderFilmKind
import com.nuvio.tv.finder.api.FinderProfile
import com.nuvio.tv.finder.api.FinderTvApi
import com.nuvio.tv.ui.navigation.Screen
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** The player's first frame, for Finder playback to act on. */
object FinderPlaybackEvents {
    @Volatile
    internal var listener: ((contentId: String?) -> Unit)? = null

    fun firstFrame(contentId: String?) {
        listener?.invoke(contentId)
    }
}

/** Where a Finder play goes; the nav host collects and navigates. */
object FinderPlayRoutes {
    private val requests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val routes: SharedFlow<String> = requests.asSharedFlow()

    internal fun open(route: String) {
        requests.tryEmit(route)
    }
}

/** The TV's quality setting (#1815), kept on the device for every profile. */
@Singleton
class FinderQualitySettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("finder_quality", Context.MODE_PRIVATE)

    fun read() = FinderQualityPreference(
        maxResolution = prefs.getInt(MAX_RESOLUTION, 2160),
        hdr = prefs.getBoolean(HDR, true),
        maxSizeGb = prefs.getFloat(MAX_SIZE_GB, 0f).toDouble()
    )

    fun write(value: FinderQualityPreference) {
        prefs.edit()
            .putInt(MAX_RESOLUTION, value.maxResolution)
            .putBoolean(HDR, value.hdr)
            .putFloat(MAX_SIZE_GB, value.maxSizeGb.toFloat())
            .apply()
    }

    private companion object {
        const val MAX_RESOLUTION = "max_resolution"
        const val HDR = "hdr"
        const val MAX_SIZE_GB = "max_size_gb"
    }
}

/**
 * Plays a Finder recommendation with no choice of stream, audio or subtitle (#1815): the Casa's
 * debrid, the add-ons' streams in the Finder's order, the next stream on failure or after
 * [STARTUP_TIMEOUT_SECONDS] without a frame, and the list only when every source failed.
 */
@Singleton
class FinderPlayer @Inject constructor(
    private val api: FinderTvApi,
    private val playerSettings: PlayerSettingsDataStore,
    private val quality: FinderQualitySettings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    /**
     * [profiles] are who is watching, whoever chose the film first; their Perfil de reprodução
     * picks the audio and subtitles. With [session], the first frame marks the film as the
     * Sessão's Hoje é este.
     */
    fun play(film: FinderFilm, profiles: List<FinderProfile>, session: String? = null) {
        val plan = FinderPlaybackPlan.of(profiles)
        job?.cancel()
        job = scope.launch {
            FinderDebridKey.set(api.debrid())
            FinderStreamOrder.ranking = FinderStreamRanking(quality.read(), plan.audio)
            apply(plan)
            FinderPlaybackEvents.listener = session?.let { tonight(it, film.imdbId) }
            FinderPlayRoutes.open(routeFor(film))
        }
    }

    private fun tonight(session: String, film: String): (String?) -> Unit {
        var sent = false
        return { contentId ->
            if (!sent && contentId == film) {
                sent = true
                scope.launch { api.confirmTonight(session, film) }
            }
        }
    }

    private suspend fun apply(plan: FinderPlaybackPlan) = with(playerSettings) {
        // ExoPlayer stays pinned: the subtitle sync taps are Exo-only, and switching engines on
        // an error would stop the source fallback.
        setPlayerPreference(PlayerPreference.INTERNAL)
        setInternalPlayerEngine(InternalPlayerEngine.EXOPLAYER)
        setAutoSwitchInternalPlayerOnError(false)
        setStreamAutoPlayMode(StreamAutoPlayMode.FIRST_STREAM)
        setStreamAutoPlaySource(StreamAutoPlaySource.ALL_SOURCES)
        setStreamAutoPlayFallbackOnFailure(true)
        setStreamAutoPlayFallbackMaxSources(MAX_FALLBACK_SOURCES)
        setStreamAutoPlayFallbackStartupTimeoutSeconds(STARTUP_TIMEOUT_SECONDS)
        setPreferredAudioLanguage(plan.audioLanguage)
        setSecondaryPreferredAudioLanguage(plan.secondaryAudioLanguage)
        setSubtitlePreferredLanguage(plan.subtitleLanguage)
        setUseForcedSubtitles(plan.subtitlesOnlyWhenAudioDiffers)
        setSubtitleSize(plan.subtitleSizePercent)
        setSubtitleTextColor(plan.subtitleTextColor)
    }

    private fun routeFor(film: FinderFilm): String = when (film.kind) {
        FinderFilmKind.FILM -> Screen.Stream.createRoute(
            videoId = film.imdbId,
            contentType = "movie",
            title = film.title,
            contentId = film.imdbId,
            contentName = film.title,
            returnToHomeOnBack = true
        )
        // A show starts where its details screen resumes it, with the same autoplay.
        FinderFilmKind.SHOW -> Screen.Detail.createRoute(
            itemId = film.imdbId,
            itemType = "series",
            returnToHomeOnBack = true,
            playOnLoad = true
        )
    }

    companion object {
        /** Seconds without a first frame before the next stream (map #1802: ~10 s). */
        const val STARTUP_TIMEOUT_SECONDS = 10

        /** Further sources after the first; the player's maximum. */
        const val MAX_FALLBACK_SOURCES = PlayerSettings.MAX_SOURCE_FALLBACK_MAX_SOURCES
    }
}
