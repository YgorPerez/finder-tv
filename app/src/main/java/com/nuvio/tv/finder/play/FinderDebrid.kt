package com.nuvio.tv.finder.play

import com.nuvio.tv.core.debrid.DebridProviders
import com.nuvio.tv.data.local.DebridSettingsDataStore
import com.nuvio.tv.domain.model.DebridSettings
import com.nuvio.tv.finder.api.FinderDebridCredential
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The Nuvio resolver for a Finder debrid service; null for one Nuvio cannot resolve (AllDebrid). */
fun finderDebridProviderId(service: String): String? = when (service.trim().lowercase()) {
    "real-debrid", "realdebrid" -> DebridProviders.REAL_DEBRID_ID
    "torbox" -> DebridProviders.TORBOX_ID
    "premiumize" -> DebridProviders.PREMIUMIZE_ID
    else -> null
}

/**
 * The Casa's key on top of the profile's own debrid settings, for resolving streams only. It
 * becomes the active resolver; the stored keys stay as they are.
 */
fun DebridSettings.withFinderDebrid(credential: FinderDebridCredential?): DebridSettings {
    val providerId = credential?.let { finderDebridProviderId(it.service) } ?: return this
    return when (providerId) {
        DebridProviders.REAL_DEBRID_ID -> copy(realDebridApiKey = credential.key)
        DebridProviders.TORBOX_ID -> copy(torboxApiKey = credential.key)
        else -> copy(premiumizeApiKey = credential.key)
    }.copy(enabled = true, preferredResolverProviderId = providerId, finderProviderId = providerId)
}

/** The debrid settings playback resolves with: the profile's, with the Casa's key when there is one. */
fun DebridSettingsDataStore.playbackSettings(): Flow<DebridSettings> =
    settings.combine(FinderPlayback.current) { stored, session -> stored.withFinderDebrid(session?.credential) }
