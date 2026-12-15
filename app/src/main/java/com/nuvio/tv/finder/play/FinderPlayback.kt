package com.nuvio.tv.finder.play

import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.finder.api.FinderDebridCredential
import com.nuvio.tv.finder.watch.FinderTracking
import com.nuvio.tv.ui.screens.player.audiosync.AudioSyncSettings
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncSubtitleKey
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One in-memory overlay for a Finder route and its source retries. */
internal object FinderPlayback {
    class Session(
        val film: String,
        val plan: FinderPlaybackPlan,
        val credential: FinderDebridCredential?,
        val ranking: FinderStreamRanking,
        val onFrame: (() -> Unit)?
    ) {
        private val scores = ConcurrentHashMap<Pair<String, AutoSyncSubtitleKey>, Double>()

        fun record(source: String, key: AutoSyncSubtitleKey, confidence: Double) {
            scores[source to key] = confidence
        }

        fun confidence(source: String, key: AutoSyncSubtitleKey) = scores[source to key]
    }

    private val active = MutableStateFlow<Session?>(null)
    val current = active.asStateFlow()

    fun begin(session: Session) {
        AudioSyncSettings.playbackDefaults(true)
        active.value = session
    }

    fun destination(contentId: String?) {
        if (active.value?.film != contentId) end()
    }

    fun end() {
        if (active.value == null) return
        active.value = null
        AudioSyncSettings.playbackDefaults(false)
        FinderTracking.reset()
    }

    fun firstFrame(contentId: String?) {
        active.value?.takeIf { it.film == contentId }?.onFrame?.invoke()
    }

    fun settings(stored: PlayerSettings, session: Session? = current.value): PlayerSettings {
        val plan = session?.plan ?: return stored
        fun SubtitleStyleSettings.forPlayback() = copy(
            preferredLanguage = plan.subtitleLanguage,
            isPreferredLanguageSystemDefault = false,
            useForcedSubtitles = plan.subtitlesOnlyWhenAudioDiffers,
            size = plan.subtitleSizePercent,
            textColor = plan.subtitleTextColor
        )
        return stored.copy(
            playerPreference = PlayerPreference.INTERNAL,
            internalPlayerEngine = InternalPlayerEngine.EXOPLAYER,
            autoSwitchInternalPlayerOnError = false,
            streamAutoPlayMode = StreamAutoPlayMode.FIRST_STREAM,
            streamAutoPlaySource = StreamAutoPlaySource.ALL_SOURCES,
            streamAutoPlayFallbackOnFailure = true,
            streamAutoPlayFallbackMaxSources = FinderAutoplayPlayer.MAX_FALLBACK_SOURCES,
            streamAutoPlayFallbackStartupTimeoutSeconds = FinderAutoplayPlayer.STARTUP_TIMEOUT_SECONDS,
            preferredAudioLanguage = plan.audioLanguage,
            secondaryPreferredAudioLanguage = plan.secondaryAudioLanguage,
            subtitleStyle = stored.subtitleStyle.forPlayback(),
            assSubtitleStyle = stored.assSubtitleStyle.forPlayback()
        )
    }
}
