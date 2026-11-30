package dev.w9.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.w9.timer.TimerScheduler

/** Puts the alarms back into AlarmManager whenever Android forgets them or their times move: a
 *  restart (already before the first unlock — W9 keeps its data in device-protected storage), an
 *  update of W9, a change of the time or the time zone, exact alarms allowed again. */
class SystemEventsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED -> {
                // Both arrive after a restart with a PIN; the second finds everything done.
                if (bootHandled(app)) {
                    AlarmScheduler.scheduleAll(app)
                    TimerScheduler.sync(app)
                } else {
                    TimerScheduler.afterReboot(app)
                    AlarmScheduler.scheduleAll(app)
                }
            }
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                TimerScheduler.afterTimeChange(app)
                AlarmScheduler.scheduleAll(app)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                AlarmScheduler.scheduleAll(app)
                TimerScheduler.sync(app)
            }
        }
    }

    /** True if this boot was already handled: the boot count Android keeps is the one saved. */
    @SuppressLint("ApplySharedPref") // read again by the next boot broadcast, maybe in another process
    private fun bootHandled(context: Context): Boolean {
        val count = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
        val state = AlarmStore.state(context)
        if (count != -1 && state.getInt(KEY_BOOT_COUNT, -2) == count) return true
        state.edit().putInt(KEY_BOOT_COUNT, count).commit()
        return false
    }

    private companion object {
        const val KEY_BOOT_COUNT = "boot_count"
    }
}
