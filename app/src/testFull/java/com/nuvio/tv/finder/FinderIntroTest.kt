package com.nuvio.tv.finder

import android.view.KeyEvent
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
}
