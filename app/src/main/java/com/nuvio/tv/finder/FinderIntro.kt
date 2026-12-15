package com.nuvio.tv.finder

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.provider.Settings
import android.view.KeyEvent
import androidx.annotation.RawRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal class FinderIntro(@param:RawRes private val chime: Int) {
    private var playing by mutableStateOf(false)
    private var skippedKey: Int? = null

    fun start(context: Context) = start(
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    )

    fun start(animationScale: Float) {
        skippedKey = null
        playing = animationScale > 0f
    }

    fun stop() {
        playing = false
    }

    // Swallow the matching key-up too: OK must not select the profile underneath.
    fun consumeKey(action: Int, key: Int): Boolean {
        if (skippedKey == key) {
            if (action == KeyEvent.ACTION_UP) skippedKey = null
            return true
        }
        if (!playing || action != KeyEvent.ACTION_DOWN || !isSkipKey(key)) return false
        skippedKey = key
        stop()
        return true
    }

    // Audio is optional. Bound preparation so a slow audio service cannot hold the first screen.
    private suspend fun SoundPool.playChime(context: Context) {
        val ready = CompletableDeferred<Int>()
        setOnLoadCompleteListener { _, id, status -> ready.complete(if (status == 0) id else 0) }
        if (runCatching { load(context, chime, 1) }.getOrDefault(0) == 0) return
        val id = withTimeoutOrNull(80) { ready.await() } ?: return
        if (id != 0 && playing) runCatching { play(id, 1f, 1f, 1, 0, 1f) }
    }

    @Composable
    fun Overlay(enabled: Boolean) {
        if (!playing) return
        if (!enabled) {
            LaunchedEffect(Unit) { stop() }
            return
        }

        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var progress by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
            val sound = runCatching {
                SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                ).build()
            }.getOrNull()
            try {
                sound?.playChime(context)
                val start = withFrameNanos { it }
                while (progress < 1f) {
                    progress = withFrameNanos { (it - start) / 1_400_000_000f }
                }
                stop()
            } finally {
                sound?.release()
            }
        }
        FinderRibbon { progress }
    }
}

private fun isSkipKey(key: Int): Boolean = when (key) {
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_UP_RIGHT,
    KeyEvent.KEYCODE_DPAD_DOWN_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A,
    KeyEvent.KEYCODE_BACK -> true
    else -> false
}

// Same 16-unit paths, transform origins and fractional timings as Finder's web intro.
private val velvet = Color(0xFF130C10)
private val fold = Color(0xFFD42855)
private val ease = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@JvmInline
internal value class RibbonFrame(val progress: Float) {
    private fun unfold(start: Float) = ease.transform(((progress - start) / 0.24f).coerceIn(0f, 1f))

    val stem get() = unfold(0.04f)
    val top get() = unfold(0.22f)
    val middle get() = unfold(0.34f)
    val shade get() = 0.35f * unfold(0.40f)
    val opacity get() = ((1f - progress) / 0.28f).coerceIn(0f, 1f)
}

@Composable
private fun FinderRibbon(progress: () -> Float) {
    val stem = remember { PathParser().parsePathString("M3 5 7 1V13L3 15Z").toPath() }
    val shade = remember { PathParser().parsePathString("M3 5 7 1V7ZM3 10 7 7V12Z").toPath() }
    val top = remember { PathParser().parsePathString("M3 5 7 1H15L13 5Z").toPath() }
    val middle = remember { PathParser().parsePathString("M3 10 7 7H13L11.5 10Z").toPath() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = RibbonFrame(progress()).opacity }.background(velvet)) {
        val frame = RibbonFrame(progress())
        val unit = size.minDimension * 0.22f / 16f
        translate(center.x - 8 * unit, center.y - 8 * unit) {
            scale(unit, unit, Offset.Zero) {
                scale(1f, frame.stem, Offset(5f, 15f)) { drawPath(stem, Color(0xFFA80F3A)) }
                drawPath(shade, velvet, alpha = frame.shade)
                scale(frame.top, 1f, Offset(3f, 3f)) { drawPath(top, fold) }
                scale(frame.middle, 1f, Offset(3f, 8.5f)) { drawPath(middle, fold) }
            }
        }
    }
}
