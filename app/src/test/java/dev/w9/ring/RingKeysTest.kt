package dev.w9.ring

import android.view.KeyEvent
import dev.w9.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingKeysTest {
    private fun alarm(key: Int, side: Prefs.KeyAction = Prefs.KeyAction.SNOOZE) = RingKeys.action(key, isTimer = false, sideKeys = side)
    private fun timer(key: Int, side: Prefs.KeyAction = Prefs.KeyAction.SNOOZE) = RingKeys.action(key, isTimer = true, sideKeys = side)

    @Test fun okAndGreenStop() {
        for (key in listOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_CALL)) {
            assertEquals(RingAction.DISMISS, alarm(key))
            assertEquals(RingAction.DISMISS, timer(key))
        }
    }

    @Test fun backRedAndSoftKeySnoozeAnAlarmAndStopATimer() {
        for (key in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ENDCALL, KeyEvent.KEYCODE_MENU)) {
            assertEquals(RingAction.SNOOZE, alarm(key))
            assertEquals(RingAction.DISMISS, timer(key))
        }
    }

    @Test fun sideKeysFollowTheSetting() {
        for (key in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_CAMERA)) {
            assertEquals(RingAction.SNOOZE, alarm(key))
            assertEquals(RingAction.DISMISS, alarm(key, Prefs.KeyAction.DISMISS))
            assertEquals(RingAction.NONE, alarm(key, Prefs.KeyAction.NOTHING))
            assertEquals(RingAction.DISMISS, timer(key))
        }
    }

    @Test fun digitsAndTheDPadDoNothingButAreTaken() {
        for (key in listOf(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_STAR)) {
            assertEquals(RingAction.NONE, alarm(key))
        }
        assertEquals(RingAction.NONE, alarm(KeyEvent.KEYCODE_POUND))
        assertEquals(RingAction.PLUS_MINUTE, timer(KeyEvent.KEYCODE_POUND))
    }

    @Test fun powerKeysPassThrough() {
        for (key in listOf(KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP, KeyEvent.KEYCODE_HOME)) {
            assertNull(alarm(key))
        }
    }
}
