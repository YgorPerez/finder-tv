package com.nuvio.tv.finder

import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonResource
import org.junit.Assert.*
import org.junit.Test

class FinderAddonTest {
    private fun addon(id: String, resource: String) = Addon(
        id, id, version = "1", description = null, logo = null, baseUrl = "https://example.org",
        catalogs = emptyList(), types = emptyList(), resources = listOf(AddonResource(resource, emptyList(), null))
    )

    @Test fun onlyBootstrapMissingTorrentSources() {
        assertEquals("https://torrentio.strem.fun/manifest.json", missingFinderManifest(emptyList()))
        assertNotNull(missingFinderManifest(listOf(addon("cinemeta", "meta"), addon("youtube", "stream"))))
        assertNull(missingFinderManifest(listOf(addon("org.stremio.torrentio", "stream"))))
        assertNull(missingFinderManifest(listOf(addon("comet", "stream"))))
    }
}
