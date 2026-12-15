package com.nuvio.tv.finder.subtitles

import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.ui.screens.player.SubtitleSyncCue
import com.nuvio.tv.ui.screens.player.SubtitleSyncAction
import com.nuvio.tv.ui.screens.player.SubtitleSyncPanelState
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncState
import com.nuvio.tv.ui.screens.player.subtitleSyncActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FinderSubtitleTest {
    private fun sub(id: String, lang: String, supplied: Boolean = false) =
        Subtitle(id, "https://example.org/$id", lang, "provider", null, isStreamProvided = supplied)

    @Test fun profileLanguageThenFullDialogueThenReleaseMatch() {
        val english = sub("en", "en", true)
        val forced = sub("forced", "pt-br", true)
        val generic = sub("pt", "pt-br")
        val release = sub("release", "pt-br", true)
        val choices = listOf(english, forced, generic, release)
        assertEquals(release, bestSubtitle(choices, listOf("pt-br", "en")))
        assertEquals(english, bestSubtitle(choices, listOf("en", "pt-br")))
        assertEquals(generic, bestSubtitle(choices.dropLast(1), listOf("pt-br")))
        assertNull(bestSubtitle(choices, listOf("de")))
        assertNull(bestSubtitle(choices, emptyList()))
    }

    @Test fun syncConfidenceBeatsProviderOrderAndStreamHintsWithinTheProfileLanguage() {
        val supplied = sub("release", "pt-br", true)
        val better = sub("better", "pt-br")
        val scores = mapOf("release" to 0.6, "better" to 0.94, "forced" to 1.0, "en" to 1.0)
        val choices = listOf(supplied, sub("forced", "pt-br"), sub("en", "en"), better)
        assertEquals(better, bestSubtitle(choices, listOf("pt-br", "en")) { scores[it.id] })
    }

    @Test fun downloadWaitsForTiming() {
        val panel = SubtitleSyncPanelState("url", true, null, canChooseBest = true, canDownload = true)
        fun actions(state: AutoSyncState) = subtitleSyncActions(panel, state, null, false)
        assertEquals(listOf(SubtitleSyncAction.BEST, SubtitleSyncAction.DISABLE), actions(AutoSyncState.IN_PROGRESS))
        assertEquals(
            listOf(SubtitleSyncAction.BEST, SubtitleSyncAction.DOWNLOAD, SubtitleSyncAction.DISABLE),
            actions(AutoSyncState.SYNCED)
        )
    }

    @Test fun exportsRenderedTimingClippingAndRenumberingAfterManualDelay() {
        val cues = listOf(
            SubtitleSyncCue(100, 900, "Gone"),
            SubtitleSyncCue(900, 2350, "Não!\nÉ aqui."),
            SubtitleSyncCue(3601000, 3602100, "Fim")
        )
        assertEquals(
            "1\n00:00:00,000 --> 00:00:01,350\nNão!\nÉ aqui.\n\n2\n01:00:00,000 --> 01:00:01,100\nFim\n\n",
            syncedSrt(cues, -1000)
        )
    }
}
