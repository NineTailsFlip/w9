package dev.w9.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.w9.Notifications
import dev.w9.ui.AlarmsActivity
import java.time.Instant
import java.time.ZonedDateTime

/** Puts every alarm into AlarmManager with setAlarmClock — the kind of alarm Android never delays
 *  or batches, wakes the phone from Doze for, and shows as the next alarm (the status bar and the
 *  lock screen read it from getNextAlarmClock). Called after every change to the alarms and on
 *  restart, a change of time or time zone and an update of the app. */
object AlarmScheduler {
    private const val KEY_SCHEDULED = "scheduled_alarm_ids"

    /** When [alarm] rings next: its snooze if snoozed, else its next time if on, else never. */
    fun fireTime(context: Context, alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()): Long? {
        val snoozed = AlarmStore.snoozedUntil(context, alarm.id)
        if (snoozed > 0L) return snoozed
        if (!alarm.enabled) return null
        return Schedule.nextFire(alarm, now).toInstant().toEpochMilli()
    }

    /** The alarm that rings first, and when. */
    fun next(context: Context, now: ZonedDateTime = ZonedDateTime.now()): Pair<Alarm, Long>? =
        AlarmStore.all(context)
            .mapNotNull { alarm -> fireTime(context, alarm, now)?.let { alarm to it } }
            .minByOrNull { it.second }

    // USE_EXACT_ALARM, which lint doesn't count: a clock app's own, granted at install.
    @SuppressLint("MissingPermission")
    fun scheduleAll(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java)
        val now = ZonedDateTime.now()
        val nowMillis = now.toInstant().toEpochMilli()
        AlarmStore.dropStaleSnoozes(app)
        val alarms = clearPassedSkips(app, AlarmStore.all(app), nowMillis)
        val scheduled = mutableSetOf<Int>()
        for (alarm in alarms) {
            val at = fireTime(app, alarm, now)
            val operation = fireIntent(app, alarm.id)
            if (at == null) {
                manager.cancel(operation)
                continue
            }
            val info = AlarmManager.AlarmClockInfo(at, AlarmsActivity.pendingIntent(app))
            try {
                manager.setAlarmClock(info, operation)
                scheduled += alarm.id
            } catch (e: SecurityException) {
                // No exact alarms allowed: USE_EXACT_ALARM is granted at install, so only a user
                // who took it away gets here. Settings says so.
                android.util.Log.w("W9", "Exact alarms not allowed", e)
            }
        }
        // Alarms deleted since the last time: their PendingIntents are cancelled by id.
        val before = AlarmStore.state(app).getString(KEY_SCHEDULED, "").orEmpty()
            .split(',').mapNotNull { it.toIntOrNull() }
        for (id in before) if (id !in scheduled) manager.cancel(fireIntent(app, id))
        AlarmStore.state(app).edit().putString(KEY_SCHEDULED, scheduled.joinToString(",")).apply()
        Notifications.showSnoozed(app)
    }

    /** A skip whose occurrence has passed has done its job. */
    private fun clearPassedSkips(context: Context, alarms: List<Alarm>, nowMillis: Long): List<Alarm> =
        alarms.map { alarm ->
            if (alarm.skipAt != 0L && alarm.skipAt <= nowMillis) alarm.copy(skipAt = 0L).also { AlarmStore.put(context, it) } else alarm
        }

    /** The occurrence of [alarm] after the one that would ring next, to skip it ("Skip next"). */
    fun skipNext(context: Context, alarm: Alarm) {
        val next = Schedule.nextFire(alarm.copy(skipAt = 0L), ZonedDateTime.now())
        AlarmStore.put(context, alarm.copy(skipAt = next.toInstant().toEpochMilli()))
        scheduleAll(context)
    }

    /** What the list and the toasts say: "Alarm in 7 h 30 min". */
    fun inText(context: Context, alarm: Alarm): String? {
        val at = fireTime(context, alarm) ?: return null
        return "Alarm " + Schedule.untilText(System.currentTimeMillis(), at)
    }

    private fun fireIntent(context: Context, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE_ALARM).putExtra(AlarmReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Called when alarm [id] goes off: a one-time alarm turns itself off, a snooze is used up,
     *  and the alarm's next time is scheduled straight away — so if anything goes wrong while it
     *  rings, tomorrow's is already set. Returns the alarm to ring, or null if it shouldn't. */
    fun onFired(context: Context, id: Int, nowMillis: Long = System.currentTimeMillis()): Alarm? {
        val alarm = AlarmStore.get(context, id) ?: return null
        val snoozed = AlarmStore.snoozedUntil(context, id) > 0L
        if (!alarm.enabled && !snoozed) return null
        AlarmStore.clearSnooze(context, id)
        if (alarm.days.isOnce && alarm.enabled) AlarmStore.put(context, alarm.copy(enabled = false))
        scheduleAll(context)
        return alarm
    }

    /** Ringing alarm [id] snoozed for [minutes]. */
    fun snooze(context: Context, id: Int, minutes: Int, now: Instant = Instant.now()) {
        AlarmStore.setSnooze(context, id, Schedule.snoozeUntil(now, minutes).toEpochMilli())
        scheduleAll(context)
    }

    /** Ringing or snoozed alarm [id] dismissed. */
    fun dismiss(context: Context, id: Int) {
        AlarmStore.clearSnooze(context, id)
        scheduleAll(context)
    }
}
