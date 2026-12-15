package com.nuvio.tv.finder

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderIntroTest {
    private val intro = FinderIntro(0)

    @Test
    fun `a skip consumes the press including repeat and release only once`() {
        for (key in listOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_UP_RIGHT,
            KeyEvent.KEYCODE_DPAD_DOWN_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT
        )) {
            intro.start(1f)
            assertFalse(intro.consumeKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN))
            assertTrue(intro.consumeKey(KeyEvent.ACTION_DOWN, key))
            assertTrue(intro.consumeKey(KeyEvent.ACTION_DOWN, key))
            assertTrue(intro.consumeKey(KeyEvent.ACTION_UP, key))
            assertFalse(intro.consumeKey(KeyEvent.ACTION_DOWN, key))
        }
    }

    @Test
    fun `disabled animation or a stopped intro leaves the remote alone`() {
        intro.start(0f)
        assertFalse(intro.consumeKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        intro.start(1f)
        intro.stop()
        assertFalse(intro.consumeKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test
    fun `the stem rises first and the finished ribbon holds before fading`() {
        assertTrue(RibbonFrame(0.18f).stem > 0f)
        assertEquals(0f, RibbonFrame(0.18f).top, 0f)
        assertTrue(RibbonFrame(0.30f).top > 0f)
        assertEquals(0f, RibbonFrame(0.30f).middle, 0f)
        assertEquals(1f, RibbonFrame(0.65f).middle, 0.001f)
        assertEquals(1f, RibbonFrame(0.72f).opacity, 0.001f)
        assertEquals(0.5f, RibbonFrame(0.86f).opacity, 0.001f)
        assertEquals(0f, RibbonFrame(1f).opacity, 0f)
    }
}
