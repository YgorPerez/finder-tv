package com.nuvio.tv.finder.subtitles

import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.ui.screens.player.PlayerSubtitleUtils
import com.nuvio.tv.ui.screens.player.SubtitleSyncCue
import java.util.Locale

// Seed the player's reference/audio search. Stable ties preserve provider order.
internal fun bestSubtitle(
    choices: List<Subtitle>,
    targets: List<String>,
    confidence: (Subtitle) -> Double? = { null }
): Subtitle? =
    targets.firstNotNullOfOrNull { target ->
        choices.asSequence()
            .filter { PlayerSubtitleUtils.matchesLanguageCode(it.lang, target) }
            .filterNot { it.isForcedSubtitle() }
            .maxWithOrNull(compareBy<Subtitle> { confidence(it) }.thenBy { it.isStreamProvided })
    }

internal fun Subtitle.isForcedSubtitle() =
    listOfNotNull(id, url, addonName, label).any { it.contains("forced", ignoreCase = true) }

internal fun syncedSrt(cues: List<SubtitleSyncCue>, delayMs: Long): String = buildString {
    var index = 0
    for (cue in cues) {
        val start = maxOf(0, cue.startTimeMs + delayMs)
        val end = cue.endTimeMs + delayMs
        if (end <= start || cue.text.isBlank()) continue
        appendLine(++index)
        appendLine("${timestamp(start)} --> ${timestamp(end)}")
        appendLine(cue.text.trim())
        appendLine()
    }
}

private fun timestamp(ms: Long) = String.format(
    Locale.ROOT, "%02d:%02d:%02d,%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000
)
