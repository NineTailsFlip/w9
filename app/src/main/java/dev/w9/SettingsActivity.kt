package dev.w9

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmScheduler
import dev.w9.timer.TimerScheduler
import dev.w9.ui.AlarmEditActivity
import dev.w9.ui.SoundPickerActivity
import io.github.ninetailsflip.update.updatesSection
import life.furrer.nine.core.NineSurface
import life.furrer.nine.core.settings.NineSettingsActivity
import life.furrer.nine.core.settings.SettingsScreen

/** W9's Settings: how alarms ring, the timers' sound, what Android has to allow for an alarm to
 *  ring; Theme, Backup (the alarms and cities with the settings) and About come from :core. */
class SettingsActivity : NineSettingsActivity() {

    override fun buildAppSections(screen: SettingsScreen, surface: NineSurface) {
        val audio = getSystemService(AudioManager::class.java)
        screen.section("Alarms") {
            intRange(
                label = "Alarm volume",
                min = audio.getStreamMinVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1),
                max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM),
                get = { audio.getStreamVolume(AudioManager.STREAM_ALARM) },
                set = { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, AudioManager.FLAG_PLAY_SOUND) },
                render = { "$it of ${audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)}" },
            )
            choice(
                label = "Getting louder",
                options = { Prefs.GRADUAL_CHOICES },
                get = { Prefs.gradualSeconds(this@SettingsActivity) },
                set = { it?.let { seconds -> Prefs.setGradualSeconds(this@SettingsActivity, seconds) } },
                render = { if (it == 0) "off" else "over $it s" },
            )
            choice(
                label = "Stops by itself after",
                options = { Prefs.AUTO_SILENCE_CHOICES },
                get = { Prefs.autoSilenceMinutes(this@SettingsActivity) },
                set = { it?.let { minutes -> Prefs.setAutoSilenceMinutes(this@SettingsActivity, minutes) } },
                render = { if (it == 0) "never" else "$it min" },
            )
            choice(
                label = "Snooze for new alarms",
                options = { Alarm.SNOOZE_CHOICES },
                get = { Prefs.defaultSnooze(this@SettingsActivity) },
                set = { it?.let { minutes -> Prefs.setDefaultSnooze(this@SettingsActivity, minutes) } },
                render = { "$it min" },
            )
            choice(
                label = "Side keys",
                options = { Prefs.KeyAction.entries },
                get = { Prefs.sideKeys(this@SettingsActivity) },
                set = { it?.let { action -> Prefs.setSideKeys(this@SettingsActivity, action) } },
                render = { it.label },
            )
            choice(
                label = "Closing the lid, red key",
                options = { Prefs.KeyAction.entries },
                get = { Prefs.screenOff(this@SettingsActivity) },
                set = { it?.let { action -> Prefs.setScreenOff(this@SettingsActivity, action) } },
                render = { it.label },
            )
        }
        screen.section("Timers") {
            action("Sound", value = { AlarmEditActivity.soundName(Prefs.timerSound(this@SettingsActivity), Prefs.timerSoundTitle(this@SettingsActivity)) }) {
                @Suppress("DEPRECATION")
                startActivityForResult(SoundPickerActivity.intent(this@SettingsActivity, Prefs.timerSound(this@SettingsActivity)), REQUEST_TIMER_SOUND)
            }
            toggle(
                label = "Vibrate",
                get = { Prefs.timerVibrate(this@SettingsActivity) },
                set = { Prefs.setTimerVibrate(this@SettingsActivity, it) },
                on = "on",
                off = "off",
            )
        }
        screen.section("Android") {
            action("Notifications", value = { if (notificationsAllowed()) "allowed" else "off — alarms can't ring" }) {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            action("Over the lock screen", value = { if (fullScreenAllowed()) "allowed" else "off — only a notification" }) {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
            }
            action("Exact alarms", value = { if (exactAllowed()) "allowed" else "off — alarms can be late" }) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
        }
        updatesSection(screen, this, ::refresh)
    }

    private fun notificationsAllowed(): Boolean = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    private fun fullScreenAllowed(): Boolean = getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    private fun exactAllowed(): Boolean = getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_TIMER_SOUND) {
            if (resultCode == RESULT_OK && data != null) {
                Prefs.setTimerSound(this, data.getStringExtra(SoundPickerActivity.EXTRA_SOUND), data.getStringExtra(SoundPickerActivity.EXTRA_TITLE).orEmpty())
            }
            refresh()
            return
        }
        // An imported backup brings its own alarms: they ring from now on.
        AlarmScheduler.scheduleAll(this)
        TimerScheduler.sync(this)
    }

    private companion object {
        const val REQUEST_TIMER_SOUND = 7001
    }
}
