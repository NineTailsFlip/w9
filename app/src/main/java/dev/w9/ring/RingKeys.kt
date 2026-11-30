package dev.w9.ring

import android.view.KeyEvent
import dev.w9.Prefs

enum class RingAction { DISMISS, SNOOZE, PLUS_MINUTE, NONE }

/** What a key does on the ringing screen. Pure, for the tests.
 *
 *  - OK and the green key stop it.
 *  - Back, the red key and the left soft key snooze an alarm, stop a timer — a half-asleep press
 *    of the "go away" keys never turns an alarm off for the day.
 *  - The side keys (volume, camera) do what Settings says, snooze by default.
 *  - `#` gives a timer one more minute.
 *  - Every other key is taken and does nothing, so a key pressed in the dark can't open anything
 *    behind the alarm. Only the power-like keys (power, the lid, Home) pass through: those turn
 *    the screen off, which [RingService] hears on its own. Null means "not ours". */
object RingKeys {

    fun action(keyCode: Int, isTimer: Boolean, sideKeys: Prefs.KeyAction): RingAction? = when (keyCode) {
        KeyEvent.KEYCODE_CALL, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> RingAction.DISMISS
        KeyEvent.KEYCODE_ENDCALL, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DEL ->
            if (isTimer) RingAction.DISMISS else RingAction.SNOOZE
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_FOCUS -> fromSetting(sideKeys, isTimer)
        KeyEvent.KEYCODE_POUND -> if (isTimer) RingAction.PLUS_MINUTE else RingAction.NONE
        KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_SLEEP, KeyEvent.KEYCODE_WAKEUP, KeyEvent.KEYCODE_HOME -> null
        else -> RingAction.NONE
    }

    /** What closing the lid or the red key (both turn the screen off) does. */
    fun fromSetting(setting: Prefs.KeyAction, isTimer: Boolean): RingAction = when (setting) {
        Prefs.KeyAction.SNOOZE -> if (isTimer) RingAction.DISMISS else RingAction.SNOOZE
        Prefs.KeyAction.DISMISS -> RingAction.DISMISS
        Prefs.KeyAction.NOTHING -> RingAction.NONE
    }
}
