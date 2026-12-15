package com.nuvio.tv.finder.play

import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FinderStreamRankingTest {
    private fun stream(
        title: String,
        name: String = "Torrentio",
        hash: String = title.hashCode().toUInt().toString(16),
        cache: StreamDebridCacheState? = null,
        size: Long? = null
    ) = Stream(
        name = name,
        title = title,
        description = null,
        url = null,
        ytId = null,
        infoHash = hash,
        fileIdx = null,
        externalUrl = null,
        behaviorHints = size?.let { StreamBehaviorHints(null, null, null, null, videoSize = it) },
        addonName = "Torrentio",
        addonLogo = null,
        debridCacheStatus = cache?.let { StreamDebridCacheStatus("torbox", "TorBox", it) }
    )

    private val portuguese = FinderAudioPreference(preferred = "pt-BR", fallback = "en")

    private fun order(
        streams: List<Stream>,
        quality: FinderQualityPreference = FinderQualityPreference(),
        audio: FinderAudioPreference = portuguese
    ) = FinderStreamRanking(quality, audio).orderStreams(streams).map { it.title }

    @Test fun cachedOnTheDebridComesBeforeAnyQuality() {
        val unknown = stream("Film.2019.2160p.WEB-DL.HDR")
        val notCached = stream("Film.2019.2160p.REMUX.HDR", cache = StreamDebridCacheState.NOT_CACHED)
        val cached = stream("Film.2019.720p.WEBRip", cache = StreamDebridCacheState.CACHED)
        assertEquals(
            listOf(cached.title, unknown.title, notCached.title),
            order(listOf(unknown, notCached, cached))
        )
    }

    @Test fun addonCacheMarksCountAsCached() {
        val download = stream("Film.2019.2160p.WEB-DL", name = "[RD download] Torrentio\n4k")
        val plus = stream("Film.2019.1080p.WEB-DL", name = "[RD+] Torrentio\n1080p")
        val bolt = stream("Film.2019.720p.WEB-DL", name = "⚡ Comet 720p")
        assertEquals(
            listOf(plus.title, bolt.title, download.title),
            order(listOf(download, plus, bolt))
        )
    }

    @Test fun theTvsQualityCapsResolutionAndSize() {
        val uhd = stream("Film.2019.2160p.WEB-DL", size = 40L * GIB)
        val big = stream("Film.2019.1080p.REMUX", size = 30L * GIB)
        val fits = stream("Film.2019.1080p.WEB-DL", size = 8L * GIB)
        val small = stream("Film.2019.720p.WEB-DL", size = 2L * GIB)
        val tv = FinderQualityPreference(maxResolution = 1080, maxSizeGb = 20.0)
        assertEquals(
            listOf(fits.title, small.title, big.title, uhd.title),
            order(listOf(uhd, big, fits, small), quality = tv)
        )
        assertEquals(
            listOf(uhd.title, big.title, fits.title, small.title),
            order(listOf(small, fits, big, uhd))
        )
    }

    @Test fun hdrFollowsTheTvSetting() {
        val sdr = stream("Film.2019.2160p.WEB-DL.x265")
        val hdr = stream("Film.2019.2160p.WEB-DL.HDR10.x265")
        assertEquals(listOf(hdr.title, sdr.title), order(listOf(sdr, hdr)))
        assertEquals(
            listOf(sdr.title, hdr.title),
            order(listOf(hdr, sdr), quality = FinderQualityPreference(hdr = false))
        )
    }

    @Test fun audioLanguageFromTheProfileAfterQuality() {
        val english = stream("Film.2019.1080p.WEB-DL.ENG")
        val untagged = stream("Film.2019.1080p.WEB-DL")
        val dual = stream("Film.2019.1080p.WEB-DL.DUAL")
        val dubbed = stream("Film.2019.1080p.WEB-DL.DUBLADO")
        val flag = stream("Film 2019 1080p 🇧🇷")
        val french = stream("Film.2019.1080p.WEB-DL.FRENCH")
        val uhdEnglish = stream("Film.2019.2160p.WEB-DL.ENG")
        // The flag and the dubbed release tie, so they keep the order they arrived in.
        assertEquals(
            listOf(uhdEnglish, flag, dubbed, dual, english, untagged, french).map { it.title },
            order(listOf(french, untagged, english, dual, uhdEnglish, flag, dubbed))
        )
        val englishFirst = FinderAudioPreference(preferred = "en", fallback = "pt-BR")
        assertEquals(
            listOf(english.title, dual.title, dubbed.title, untagged.title),
            order(listOf(untagged, dubbed, dual, english), audio = englishFirst)
        )
    }

    @Test fun seedersThenSizeBreakTheRest() {
        val few = stream("Film.2019.1080p.WEB-DL 👤 3 💾 9 GB")
        val many = stream("Film.2019.1080p.WEB-DL 👤 250 💾 4 GB")
        val noCount = stream("Film.2019.1080p.WEB-DL 💾 12 GB")
        val bigger = stream("Film.2019.1080p.WEB-DL 👤 3 💾 14 GB")
        assertEquals(
            listOf(many.title, bigger.title, few.title, noCount.title),
            order(listOf(noCount, few, many, bigger))
        )
    }

    private companion object {
        const val GIB = 1024L * 1024L * 1024L
    }
}
