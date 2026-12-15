package com.nuvio.tv.finder.subtitles

import com.google.gson.JsonParser
import com.nuvio.tv.finder.play.*
import org.junit.After
import org.junit.Before
import com.nuvio.tv.core.player.SubtitleCharsetDetector
import com.nuvio.tv.ui.screens.player.audiosync.AudioSyncTracker
import com.nuvio.tv.ui.screens.player.audiosync.SpeechTimeline
import com.nuvio.tv.ui.screens.player.audiosync.SubtitleSpeechTrack
import com.nuvio.tv.ui.screens.player.audiosync.SubtitleAudioAligner
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncSubtitleCueParser
import com.nuvio.tv.ui.screens.player.autosync.AutoSyncTimelineRetimer
import java.io.DataInputStream
import kotlin.math.abs
import kotlin.math.roundToLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// LeoPerez8/stremio-autosync, confidence-bank (synthetic only). No TV dumps or URLs.
class SubtitleBankTest {
    @Before fun startFinder() {
        val audio = FinderAudioPreference("pt-BR", "en")
        val plan = FinderPlaybackPlan(audio, "pt-br", "en", "pt-br", true, 100, -1)
        val ranking = FinderStreamRanking(FinderQualityPreference(), audio)
        FinderPlayback.begin(FinderPlayback.Session("fixture", plan, null, ranking, null))
    }

    @After fun stopFinder() = FinderPlayback.end()

    private val delays = listOf(-12300, -800, 0, 2340, 27500)
    private val positives = delays.map { "synthetic-$it" } + "pal"
    private val controls = listOf("z-ambiguous", "z-fixture-unrelated", "z-low-dialogue", "z-unrelated")

    private fun resource(name: String) = checkNotNull(javaClass.getResourceAsStream("/subtitle-bank/$name"))
    private fun cues(name: String) = AutoSyncSubtitleCueParser.parse(resource("$name.srt").bufferedReader().use { it.readText() })

    private fun truth(name: String) = resource("$name.truth.json").bufferedReader().use {
        JsonParser.parseReader(it).asJsonObject
    }

    @Test fun replayHeardSpeech() {
        val misses = mutableListOf<String>()
        for (name in positives + controls) {
            val track = SubtitleSpeechTrack.fromCues(cues(name).map { Triple(it.startTimeMs, it.endTimeMs, it.text) })
            val tracker = AudioSyncTracker(track)
            val timeline = SpeechTimeline()
            val (end, energy) = DataInputStream(resource("$name.env")).use { input ->
                input.readLong()
                input.readLong() to FloatArray(input.readInt()) { input.readFloat() }.takeLast(9000)
            }
            // DumpReplay uses the last 90 s. Reproduce Aligner.speech's +/-1.5 s local
            // mean, then sample at the centre of each Media3 speech frame (32 ms).
            val start = end - energy.size * 10L
            val prefix = energy.runningFold(0.0) { sum, value -> sum + value }
            for (frame in ((start + 31) / 32).toInt() until (end / 32).toInt()) {
                val i = ((frame * 32L + 16 - start) / 10).toInt()
                val lo = maxOf(i - 150, 0)
                val hi = minOf(i + 151, energy.size)
                timeline.record(frame, if (energy[i] > (prefix[hi] - prefix[lo]) / (hi - lo)) 1f else 0f)
            }
            tracker.update(timeline, end)
            val at = (start + end) / 2
            val actual = tracker.model?.delayUsAt(at * 1000)?.div(1000)
            val truth = truth(name)
            // max_confidence marks a negative control, even when its file also
            // supplies a delay (the low-dialogue clip).
            val expected = if (truth.has("max_confidence")) null else
                at - ((at - truth["delay_ms"].asLong) / truth["rate"].asDouble).roundToLong()
            println("$name expected=$expected actual=$actual model=${tracker.model} reason=${tracker.waitingReason}")
            val passed = if (expected == null) actual == null else actual != null && abs(expected - actual) <= 300
            if (!passed) misses += name
        }
        assertTrue("Misses: $misses", misses.isEmpty())
    }

    @Test fun embeddedReference() {
        for (name in positives) {
            val source = cues(name)
            val truth = truth(name)
            val rate = truth["rate"].asDouble
            val delay = truth["delay_ms"].asLong
            fun media(ms: Long) = (ms * rate).roundToLong() + delay
            val reference = source.map { it.copy(startTimeMs = media(it.startTimeMs), endTimeMs = media(it.endTimeMs)) }
                .filter { it.startTimeMs >= 0 }
            val result = checkNotNull(AutoSyncTimelineRetimer.retime(reference, source, 1.0, 0.0, discoverAlignment = true)) { name }
            val errors = result.cues.map { abs(it.startTimeMs - media(it.originalStartTimeMs)) }.sorted()
            assertTrue(name, errors[errors.size / 2] <= 300)
        }
    }

    @Test fun rateSearchBothDirections() {
        // RateSearchTest accepts a locally correct shift for the 0.1% ratios:
        // the drift across 90 seconds is too small to demand a stretch.
        val source = cues("synthetic-2340")
        val video = SubtitleSpeechTrack.fromCues(source.map { Triple(it.startTimeMs, it.endTimeMs, it.text) })
        val speech = video.render(19000, 22000, 1.0).map { it.toFloat() }.toFloatArray()
        val atMs = 20500 * 32.0
        for (ratio in listOf(25.0 / 24, 25.0 * 1001 / 24000, 1.001)) {
            for (rate in listOf(ratio, 1 / ratio)) {
                val track = SubtitleSpeechTrack.fromCues(source.map {
                    Triple((it.startTimeMs / rate).roundToLong(), (it.endTimeMs / rate).roundToLong(), it.text)
                })
                val estimate = checkNotNull(SubtitleAudioAligner.estimate(
                    speech, 19000, track, minShiftMs = -60000.0, maxShiftMs = 60000.0, detectorBiasMs = 0.0
                ))
                assertEquals(atMs, atMs / rate * estimate.scale + estimate.shiftMs, 300.0)
                if (abs(rate - 1) > 0.01) assertEquals(rate, estimate.scale, 0.002)
            }
        }
    }

    @Test fun portugueseEncoding() {
        val line = "Não é só ação – há coração!"
        for (encoding in listOf("windows-1252", "UTF-8")) {
            assertEquals(line, SubtitleCharsetDetector.decode(line.toByteArray(charset(encoding)), languageHint = "pt-BR"))
        }
    }
}
