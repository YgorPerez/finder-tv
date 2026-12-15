package com.nuvio.tv.finder.subtitles

import com.nuvio.tv.finder.play.FinderPlayback
import com.nuvio.tv.ui.screens.player.audiosync.SubtitleAudioAligner.Estimate

// Adapt Stremio's minimum evidence and relative peak margin to Nuvio's 32 ms
// speech grid. Require a stronger peak than Stremio (0.3) for a short cue list.
// The tracker still checks both halves, competing rates, speech time and edges.
internal fun Estimate.hasDistinctDialoguePeak(): Boolean =
    FinderPlayback.current.value != null && cueCount >= 6 && peak >= 0.45 && prominence >= 0.35 * peak
