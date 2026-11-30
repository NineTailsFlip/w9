package dev.w9.timer

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.w9.Notifications
import dev.w9.alarm.AlarmReceiver

/** Keeps AlarmManager and the notifications in step with the timers and the stopwatch. A running
 *  timer ends with an exact alarm on the elapsed-time clock, which a change of the phone's time
 *  doesn't move. */
object TimerScheduler {
    private const val REQUEST_BASE = 100_000

    // USE_EXACT_ALARM, which lint doesn't count: a clock app's own, granted at install.
    @SuppressLint("MissingPermission")
    fun sync(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java)
        val timers = TimerStore.timers(app)
        for (timer in timers) {
            val operation = fireIntent(app, timer.id)
            if (timer.state == TimerItem.State.RUNNING) {
                try {
                    manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endsAtElapsed, operation)
                } catch (e: SecurityException) {
                    android.util.Log.w("W9", "Exact alarms not allowed", e)
                }
            } else {
                manager.cancel(operation)
            }
        }
        Notifications.showTimers(app, timers)
        Notifications.showStopwatch(app, TimerStore.stopwatch(app))
    }

    /** A timer that is gone. */
    fun cancel(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(fireIntent(context, id))
        Notifications.cancelTimer(context, id)
    }

    private fun fireIntent(context: Context, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_BASE + id,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE_TIMER).putExtra(AlarmReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    // ── What the screens, the notifications and the intents do ─────────────────────────────

    fun create(context: Context, lengthMs: Long, label: String, start: Boolean): TimerItem {
        var timer = TimerItem(TimerStore.nextId(context), lengthMs.coerceIn(1000L, TimerItem.MAX_LENGTH_MS), label)
        if (start) timer = timer.start(TimerStore.nowElapsed(), TimerStore.nowWall())
        TimerStore.put(context, timer)
        sync(context)
        return timer
    }

    fun startOrPause(context: Context, id: Int) {
        TimerStore.update(context, id) { timer ->
            when (timer.state) {
                TimerItem.State.RUNNING -> timer.pause(TimerStore.nowElapsed())
                TimerItem.State.RINGING -> timer
                else -> timer.start(TimerStore.nowElapsed(), TimerStore.nowWall())
            }
        }
        sync(context)
    }

    fun reset(context: Context, id: Int) {
        TimerStore.update(context, id) { it.reset() }
        sync(context)
    }

    fun plusMinute(context: Context, id: Int) {
        TimerStore.update(context, id) { it.plusMinute(TimerStore.nowElapsed(), TimerStore.nowWall()) }
        sync(context)
    }

    fun delete(context: Context, id: Int) {
        TimerStore.delete(context, id)
        cancel(context, id)
        sync(context)
    }

    // ── The stopwatch ──────────────────────────────────────────────────────────────────────

    fun stopwatchStartOrPause(context: Context) {
        val stopwatch = TimerStore.stopwatch(context)
        TimerStore.setStopwatch(
            context,
            if (stopwatch.running) stopwatch.pause(TimerStore.nowElapsed()) else stopwatch.start(TimerStore.nowElapsed(), TimerStore.nowWall()),
        )
        sync(context)
    }

    fun stopwatchLap(context: Context) {
        TimerStore.setStopwatch(context, TimerStore.stopwatch(context).lap(TimerStore.nowElapsed()))
        sync(context)
    }

    fun stopwatchReset(context: Context) {
        TimerStore.setStopwatch(context, Stopwatch())
        sync(context)
    }

    /** After a restart: the elapsed clock started over. A timer that should have ended while the
     *  phone was off ends now. */
    fun afterReboot(context: Context) {
        val nowElapsed = TimerStore.nowElapsed()
        val nowWall = TimerStore.nowWall()
        TimerStore.writeTimers(
            context,
            TimerStore.timers(context).map { timer ->
                // A timer that was ringing when the phone went off isn't any more.
                if (timer.state == TimerItem.State.RINGING) timer.reset() else timer.afterReboot(nowElapsed, nowWall)
            },
        )
        TimerStore.setStopwatch(context, TimerStore.stopwatch(context).afterReboot(nowElapsed, nowWall))
        sync(context)
    }

    fun afterTimeChange(context: Context) {
        val nowElapsed = TimerStore.nowElapsed()
        val nowWall = TimerStore.nowWall()
        TimerStore.writeTimers(context, TimerStore.timers(context).map { it.afterTimeChange(nowElapsed, nowWall) })
        val stopwatch = TimerStore.stopwatch(context)
        if (stopwatch.running) TimerStore.setStopwatch(context, stopwatch.copy(startedAtWall = nowWall - (nowElapsed - stopwatch.startedAtElapsed)))
        sync(context)
    }
}
