package com.nuvio.tv.finder.play

import com.nuvio.tv.finder.api.FinderPlaybackProfile
import com.nuvio.tv.finder.api.FinderProfile
import com.nuvio.tv.finder.api.FinderSubtitleSize
import com.nuvio.tv.finder.api.FinderSubtitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderPlaybackPlanTest {
    private val iara = FinderProfile(
        slug = "iara",
        name = "Iara",
        playback = FinderPlaybackProfile(
            preferredAudioLanguage = "en",
            fallbackAudioLanguage = "ja",
            subtitleLanguage = "pt-BR",
            subtitlesOnlyWhenAudioDiffers = false,
            subtitleSize = FinderSubtitleSize.LARGE,
            subtitleStyle = FinderSubtitleStyle.YELLOW
        )
    )
    private val teo = FinderProfile(slug = "teo", name = "Teo", playback = FinderPlaybackProfile())

    @Test fun whoeverChoseDrivesLanguage() {
        val plan = FinderPlaybackPlan.of(listOf(iara, teo))
        assertEquals("en", plan.audioLanguage)
        assertEquals("ja", plan.fallbackAudioLanguage)
        assertEquals("pt-br", plan.subtitleLanguage)
        assertFalse(plan.subtitlesOnlyWhenAudioDiffers)
        assertEquals(130, plan.subtitleSizePercent)
        assertEquals(0xFFFFEB3B.toInt(), plan.subtitleTextColor)
        assertEquals(FinderAudioPreference("en", "ja"), plan.audio)
    }

    @Test fun defaultsMatchTheFinderProfile() {
        val plan = FinderPlaybackPlan.of(listOf(teo, iara))
        assertEquals("pt-br", plan.audioLanguage)
        assertEquals("en", plan.fallbackAudioLanguage)
        assertEquals("pt-br", plan.subtitleLanguage)
        assertTrue(plan.subtitlesOnlyWhenAudioDiffers)
        assertEquals(100, plan.subtitleSizePercent)
        assertEquals(0xFFFFFFFF.toInt(), plan.subtitleTextColor)
    }

    @Test fun theSameFallbackAsThePreferredAddsNoSecondLanguage() {
        val one = teo.copy(playback = FinderPlaybackProfile(fallbackAudioLanguage = "pt-BR"))
        assertNull(FinderPlaybackPlan.of(listOf(one)).secondaryAudioLanguage)
        assertEquals("en", FinderPlaybackPlan.of(listOf(teo)).secondaryAudioLanguage)
    }

    @Test(expected = IllegalArgumentException::class)
    fun noProfileNoPlan() {
        FinderPlaybackPlan.of(emptyList())
    }
}
