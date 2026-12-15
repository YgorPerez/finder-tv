package com.nuvio.tv.finder

import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.repository.AddonRepository
import kotlinx.coroutines.flow.first

// Stremio manifests advertise "stream" for both HTTP and torrent sources, without
// a transport flag. Check the provider and description as well as the resource.
internal fun missingFinderManifest(addons: List<Addon>): String? {
    val torrent = addons.any { addon ->
        addon.resources.any { it.name.equals("stream", ignoreCase = true) } &&
            listOf(addon.id, addon.name, addon.baseUrl.substringBefore('?'), addon.description.orEmpty()).any {
                it.contains("torrent", true) || it.contains("comet", true) || it.contains("mediafusion", true) ||
                    it.contains("peerflix", true) || it.contains("knightcrawler", true)
            }
    }
    return if (torrent) null else "https://torrentio.strem.fun/manifest.json"
}

internal suspend fun AddonRepository.ensureFinderStreams() {
    installedAddonsLoaded.first { it }
    missingFinderManifest(getInstalledAddons().first())?.let { addAddon(it) }
}
