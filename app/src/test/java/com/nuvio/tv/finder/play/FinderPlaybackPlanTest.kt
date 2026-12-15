package com.nuvio.tv.finder.play

import com.nuvio.tv.finder.api.Avatar
import com.nuvio.tv.finder.api.FinderProfile
import com.nuvio.tv.finder.api.PlaybackProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderPlaybackPlanTest {
    /** The Finder's defaults (filmes #1811). */
    private val defaults = PlaybackProfile(
        preferredAudioLanguage = "pt-BR",
        fallbackAudioLanguage = "en",
        subtitleLanguage = "pt-BR",
        subtitlesOnlyWhenAudioDiffers = true,
        subtitleSize = "medium",
        subtitleStyle = "white"
    )
    private val iara = FinderProfile(
        person = "iara",
        name = "Iara",
        avatar = Avatar("I", 1),
        playbackProfile = defaults.copy(
            preferredAudioLanguage = "en",
            fallbackAudioLanguage = "ja",
            subtitlesOnlyWhenAudioDiffers = false,
            subtitleSize = "large",
            subtitleStyle = "yellow"
        )
    )
    private val teo = FinderProfile(person = "teo", name = "Teo", avatar = Avatar("T", 2), playbackProfile = defaults)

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
        val one = teo.copy(playbackProfile = defaults.copy(fallbackAudioLanguage = "pt-BR"))
        assertNull(FinderPlaybackPlan.of(listOf(one)).secondaryAudioLanguage)
        assertEquals("en", FinderPlaybackPlan.of(listOf(teo)).secondaryAudioLanguage)
    }

    @Test(expected = IllegalArgumentException::class)
    fun noProfileNoPlan() {
        FinderPlaybackPlan.of(emptyList())
    }
}
