package dev.w9.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import dev.w9.ring.RingController
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerScheduler
import dev.w9.timer.TimerStore

/** Everything AlarmManager and the notifications' buttons send: an alarm or a timer going off,
 *  snooze and stop, the timers' and the stopwatch's buttons. Not exported: only W9's own
 *  PendingIntents reach it. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getIntExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_FIRE_ALARM -> {
                // Holds the CPU from here until the ring service takes its own wake lock.
                holdWakeLock(app)
                val alarm = AlarmScheduler.onFired(app, id) ?: return
                RingController.ringAlarm(app, alarm)
            }
            ACTION_FIRE_TIMER -> {
                holdWakeLock(app)
                val timer = TimerStore.timer(app, id) ?: return
                if (timer.state != TimerItem.State.RUNNING) return
                TimerStore.put(app, timer.ringing())
                TimerScheduler.sync(app)
                RingController.ringTimer(app, id)
            }
            ACTION_SNOOZE -> RingController.snoozeAlarm(app, id, minutes = intent.getIntExtra(EXTRA_MINUTES, 0))
            ACTION_DISMISS -> RingController.dismissAlarm(app, id)
            ACTION_STOP_TIMER -> RingController.stopTimer(app, id)
            ACTION_TIMER_PAUSE -> TimerScheduler.startOrPause(app, id)
            ACTION_TIMER_PLUS_MINUTE -> {
                if (TimerStore.timer(app, id)?.state == TimerItem.State.RINGING) RingController.timerPlusMinute(app, id) else TimerScheduler.plusMinute(app, id)
            }
            ACTION_TIMER_RESET -> TimerScheduler.reset(app, id)
            ACTION_STOPWATCH_PAUSE -> TimerScheduler.stopwatchStartOrPause(app)
            ACTION_STOPWATCH_LAP -> TimerScheduler.stopwatchLap(app)
        }
    }

    companion object {
        const val ACTION_FIRE_ALARM = "dev.w9.action.FIRE_ALARM"
        const val ACTION_FIRE_TIMER = "dev.w9.action.FIRE_TIMER"
        const val ACTION_SNOOZE = "dev.w9.action.SNOOZE"
        const val ACTION_DISMISS = "dev.w9.action.DISMISS"
        const val ACTION_STOP_TIMER = "dev.w9.action.STOP_TIMER"
        const val ACTION_TIMER_PAUSE = "dev.w9.action.TIMER_PAUSE"
        const val ACTION_TIMER_PLUS_MINUTE = "dev.w9.action.TIMER_PLUS_MINUTE"
        const val ACTION_TIMER_RESET = "dev.w9.action.TIMER_RESET"
        const val ACTION_STOPWATCH_PAUSE = "dev.w9.action.STOPWATCH_PAUSE"
        const val ACTION_STOPWATCH_LAP = "dev.w9.action.STOPWATCH_LAP"
        const val EXTRA_ID = "id"
        const val EXTRA_MINUTES = "minutes"

        private var wakeLock: PowerManager.WakeLock? = null

        private fun holdWakeLock(context: Context) {
            val lock = wakeLock ?: context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "W9:fire")
                .apply { setReferenceCounted(false) }
                .also { wakeLock = it }
            lock.acquire(30_000L)
        }

        fun releaseWakeLock() {
            wakeLock?.takeIf { it.isHeld }?.release()
        }
    }
}
