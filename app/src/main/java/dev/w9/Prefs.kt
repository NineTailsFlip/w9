package dev.w9

import android.content.Context
import android.content.SharedPreferences
import life.furrer.nine.core.prefs.NinePrefs

/** W9's settings, in the same prefs file as core's so Settings' Backup exports them together
 *  with the alarms and the cities. Only Strings, Ints and Booleans: what a backup carries
 *  unchanged.
 *
 *  The app keeps its files in device-protected storage (the manifest's
 *  defaultToDeviceProtectedStorage), so an alarm rings after a restart before the PIN is typed. */
object Prefs {
    private const val KEY_SNOOZE = "default_snooze_minutes"
    private const val KEY_AUTO_SILENCE = "auto_silence_minutes"
    private const val KEY_GRADUAL = "gradual_volume_seconds"
    private const val KEY_SIDE_KEYS = "side_keys"
    private const val KEY_SCREEN_OFF = "screen_off_while_ringing"
    private const val KEY_TIMER_SOUND = "timer_sound"
    private const val KEY_TIMER_SOUND_TITLE = "timer_sound_title"
    private const val KEY_TIMER_VIBRATE = "timer_vibrate"

    val AUTO_SILENCE_CHOICES = listOf(1, 5, 10, 15, 20, 30, 0)
    val GRADUAL_CHOICES = listOf(0, 5, 10, 15, 30, 60)

    /** What a key or closing the lid does to a ringing alarm (a timer only stops). */
    enum class KeyAction(val label: String) { SNOOZE("snooze"), DISMISS("stop"), NOTHING("nothing") }

    fun of(context: Context): SharedPreferences = NinePrefs.of(context)

    /** What a new alarm starts with. */
    fun defaultSnooze(context: Context): Int = of(context).getInt(KEY_SNOOZE, 10)
    fun setDefaultSnooze(context: Context, minutes: Int) = of(context).edit().putInt(KEY_SNOOZE, minutes).apply()

    /** Minutes an alarm or timer rings before it stops by itself; 0 is never. */
    fun autoSilenceMinutes(context: Context): Int = of(context).getInt(KEY_AUTO_SILENCE, 10)
    fun setAutoSilenceMinutes(context: Context, minutes: Int) = of(context).edit().putInt(KEY_AUTO_SILENCE, minutes).apply()

    /** Seconds the sound takes to rise to full volume; 0 starts at full volume. */
    fun gradualSeconds(context: Context): Int = of(context).getInt(KEY_GRADUAL, 10)
    fun setGradualSeconds(context: Context, seconds: Int) = of(context).edit().putInt(KEY_GRADUAL, seconds).apply()

    /** The volume keys and the camera key on the side. */
    fun sideKeys(context: Context): KeyAction = action(of(context).getString(KEY_SIDE_KEYS, null), KeyAction.SNOOZE)
    fun setSideKeys(context: Context, value: KeyAction) = of(context).edit().putString(KEY_SIDE_KEYS, value.name).apply()

    /** Closing the lid or the red key, both of which turn the screen off. */
    fun screenOff(context: Context): KeyAction = action(of(context).getString(KEY_SCREEN_OFF, null), KeyAction.SNOOZE)
    fun setScreenOff(context: Context, value: KeyAction) = of(context).edit().putString(KEY_SCREEN_OFF, value.name).apply()

    /** Like [dev.w9.alarm.Alarm.sound]: null is the default alarm sound. */
    fun timerSound(context: Context): String? = of(context).getString(KEY_TIMER_SOUND, null)
    fun timerSoundTitle(context: Context): String = of(context).getString(KEY_TIMER_SOUND_TITLE, "").orEmpty()
    fun setTimerSound(context: Context, sound: String?, title: String) {
        of(context).edit().putString(KEY_TIMER_SOUND, sound).putString(KEY_TIMER_SOUND_TITLE, title).apply()
    }

    fun timerVibrate(context: Context): Boolean = of(context).getBoolean(KEY_TIMER_VIBRATE, true)
    fun setTimerVibrate(context: Context, on: Boolean) = of(context).edit().putBoolean(KEY_TIMER_VIBRATE, on).apply()

    private fun action(saved: String?, default: KeyAction): KeyAction =
        KeyAction.entries.firstOrNull { it.name == saved } ?: default
}
