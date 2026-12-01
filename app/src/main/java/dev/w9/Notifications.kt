package dev.w9

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmReceiver
import dev.w9.alarm.AlarmStore
import dev.w9.ring.RingAction
import dev.w9.ring.RingActivity
import dev.w9.ring.RingController
import dev.w9.ring.RingKeys
import dev.w9.timer.Stopwatch
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerStore
import dev.w9.ui.AlarmsActivity
import dev.w9.ui.Format
import dev.w9.ui.StopwatchActivity
import dev.w9.ui.TimersActivity
import life.furrer.nine.core.util.OuterScreen

/** W9's notifications: the ringing one (its full-screen intent is what puts the alarm over the
 *  lock screen), a snoozed alarm, a missed one, each running timer and the running stopwatch. */
object Notifications {
    const val ID_RINGING = 1
    private const val ID_STOPWATCH = 2
    private const val ID_SNOOZED_BASE = 1_000
    private const val ID_MISSED_BASE = 2_000
    private const val ID_TIMER_BASE = 3_000
    private const val ID_MISSED_TIMER_BASE = 4_000

    private const val CHANNEL_RINGING = "ringing"
    private const val CHANNEL_STATUS = "status"
    private const val CHANNEL_MISSED = "missed"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_RINGING, "Ringing alarms and timers", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shows the alarm over the lock screen. W9 plays the sound itself."
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CHANNEL_STATUS, "Snoozed alarms, timers, stopwatch", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CHANNEL_MISSED, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                },
            ),
        )
    }

    fun notify(context: Context, id: Int, notification: Notification) {
        if (!context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) return
        try {
            context.getSystemService(NotificationManager::class.java).notify(id, notification)
        } catch (e: SecurityException) {
            android.util.Log.w("W9", "No notification permission", e)
        }
    }

    private fun cancel(context: Context, id: Int) = context.getSystemService(NotificationManager::class.java).cancel(id)

    private fun builder(context: Context, channel: String): Notification.Builder =
        Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_alarm)

    private fun broadcast(context: Context, action: String, id: Int, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(AlarmReceiver.EXTRA_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun activity(context: Context, intent: Intent, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    // ── Ringing ────────────────────────────────────────────────────────────────────────────

    fun ringing(context: Context, item: RingController.Item?): Notification {
        val screen = activity(context, RingActivity.intent(context), 1)
        val builder = builder(context, CHANNEL_RINGING)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        when (item) {
            is RingController.AlarmRing -> {
                val alarm = item.alarm
                builder.setContentTitle("Alarm · " + Format.timeOfDay(context, alarm.hour, alarm.minute))
                    .setContentText(alarm.label.ifEmpty { "Snooze ${alarm.snoozeMinutes} min" })
                    .addAction(Notification.Action.Builder(null, "Snooze", broadcast(context, AlarmReceiver.ACTION_SNOOZE, alarm.id, 10_000 + alarm.id)).build())
                    .addAction(Notification.Action.Builder(null, "Stop", broadcast(context, AlarmReceiver.ACTION_DISMISS, alarm.id, 20_000 + alarm.id)).build())
                outerKeys(context, builder, isTimer = false, stop = 1, snooze = 0)
            }
            is RingController.TimerRing -> {
                val timer = TimerStore.timer(context, item.timerId)
                builder.setContentTitle("Time's up")
                    .setContentText(timer?.label?.ifEmpty { null } ?: timer?.let { "Timer · " + Format.lengthWords(it.lengthMs) } ?: "Timer")
                    .addAction(Notification.Action.Builder(null, "Stop", broadcast(context, AlarmReceiver.ACTION_STOP_TIMER, item.timerId, 30_000 + item.timerId)).build())
                    .addAction(Notification.Action.Builder(null, "+1 min", broadcast(context, AlarmReceiver.ACTION_TIMER_PLUS_MINUTE, item.timerId, 40_000 + item.timerId)).build())
                outerKeys(context, builder, isTimer = true, stop = 0, snooze = -1)
            }
            null -> builder.setContentTitle("Alarm")
        }
        return builder.build()
    }

    /** The keys of a flip phone's outer screen, which work with the lid closed: the main key stops,
     *  the side keys do what they do on the ringing screen ([RingKeys.fromSetting]: for a timer
     *  "snooze" stops it). [stop] and [snooze] are those actions' indexes, -1 for none. */
    private fun outerKeys(context: Context, builder: Notification.Builder, isTimer: Boolean, stop: Int, snooze: Int) {
        val side = when (RingKeys.fromSetting(Prefs.sideKeys(context), isTimer)) {
            RingAction.DISMISS -> stop
            RingAction.SNOOZE -> snooze
            RingAction.PLUS_MINUTE, RingAction.NONE -> -1
        }
        OuterScreen.keys(builder, main = stop, side = side)
    }

    // ── Snoozed and missed alarms ──────────────────────────────────────────────────────────

    /** One notification per snoozed alarm, with Stop; gone when it isn't snoozed any more. */
    fun showSnoozed(context: Context) {
        for (alarm in AlarmStore.all(context)) {
            val until = AlarmStore.snoozedUntil(context, alarm.id)
            val id = ID_SNOOZED_BASE + alarm.id
            if (until <= 0L || RingController.isRinging(alarm.id)) {
                cancel(context, id)
                continue
            }
            notify(
                context,
                id,
                builder(context, CHANNEL_STATUS)
                    .setCategory(Notification.CATEGORY_ALARM)
                    .setContentTitle("Snoozed" + if (alarm.label.isEmpty()) "" else " · ${alarm.label}")
                    .setContentText("Rings again at " + Format.timeOfDay(context, until))
                    .setOngoing(true)
                    .setContentIntent(AlarmsActivity.pendingIntent(context))
                    .addAction(Notification.Action.Builder(null, "Stop", broadcast(context, AlarmReceiver.ACTION_DISMISS, alarm.id, 50_000 + alarm.id)).build())
                    .build(),
            )
        }
    }

    fun showMissed(context: Context, alarm: Alarm) {
        notify(
            context,
            ID_MISSED_BASE + alarm.id,
            builder(context, CHANNEL_MISSED)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentTitle("Missed alarm · " + Format.timeOfDay(context, alarm.hour, alarm.minute))
                .setContentText(alarm.label.ifEmpty { "It rang for ${Prefs.autoSilenceMinutes(context)} min and stopped." })
                .setAutoCancel(true)
                .setContentIntent(AlarmsActivity.pendingIntent(context))
                .build(),
        )
    }

    fun cancelMissed(context: Context, alarmId: Int) = cancel(context, ID_MISSED_BASE + alarmId)

    fun showMissedTimer(context: Context, timer: TimerItem) {
        notify(
            context,
            ID_MISSED_TIMER_BASE + timer.id,
            builder(context, CHANNEL_MISSED)
                .setContentTitle("Timer ended · " + Format.lengthWords(timer.lengthMs))
                .setContentText(timer.label.ifEmpty { "It rang for ${Prefs.autoSilenceMinutes(context)} min and stopped." })
                .setAutoCancel(true)
                .setContentIntent(activity(context, TimersActivity.intent(context), 3))
                .build(),
        )
    }

    // ── Timers and the stopwatch ───────────────────────────────────────────────────────────

    /** A notification for each running or paused timer, counting down. */
    fun showTimers(context: Context, timers: List<TimerItem>) {
        val nowElapsed = SystemClock.elapsedRealtime()
        for (timer in timers) {
            val id = ID_TIMER_BASE + timer.id
            if (timer.state != TimerItem.State.RUNNING && timer.state != TimerItem.State.PAUSED) {
                cancel(context, id)
                continue
            }
            val running = timer.state == TimerItem.State.RUNNING
            val builder = builder(context, CHANNEL_STATUS)
                .setCategory(Notification.CATEGORY_STOPWATCH)
                .setContentTitle(timer.label.ifEmpty { "Timer · " + Format.lengthWords(timer.lengthMs) })
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSortKey("timer${timer.id}")
                .setContentIntent(activity(context, TimersActivity.intent(context), 3))
                .addAction(Notification.Action.Builder(null, if (running) "Pause" else "Resume", broadcast(context, AlarmReceiver.ACTION_TIMER_PAUSE, timer.id, 60_000 + timer.id)).build())
                .addAction(Notification.Action.Builder(null, "+1 min", broadcast(context, AlarmReceiver.ACTION_TIMER_PLUS_MINUTE, timer.id, 70_000 + timer.id)).build())
                .addAction(Notification.Action.Builder(null, "Reset", broadcast(context, AlarmReceiver.ACTION_TIMER_RESET, timer.id, 80_000 + timer.id)).build())
            if (running) {
                builder.setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
                    .setWhen(System.currentTimeMillis() + timer.remaining(nowElapsed))
            } else {
                builder.setShowWhen(false).setContentText("Paused · " + Format.countdown(timer.remaining(nowElapsed)) + " left")
            }
            notify(context, id, builder.build())
        }
    }

    fun cancelTimer(context: Context, timerId: Int) = cancel(context, ID_TIMER_BASE + timerId)

    fun showStopwatch(context: Context, stopwatch: Stopwatch) {
        if (stopwatch.isReset) {
            cancel(context, ID_STOPWATCH)
            return
        }
        val elapsed = stopwatch.elapsed(SystemClock.elapsedRealtime())
        val builder = builder(context, CHANNEL_STATUS)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setContentTitle("Stopwatch")
            .setOngoing(stopwatch.running)
            .setOnlyAlertOnce(true)
            .setContentIntent(activity(context, StopwatchActivity.intent(context), 4))
            .addAction(Notification.Action.Builder(null, if (stopwatch.running) "Pause" else "Resume", broadcast(context, AlarmReceiver.ACTION_STOPWATCH_PAUSE, 0, 90_000)).build())
        if (stopwatch.running) {
            builder.addAction(Notification.Action.Builder(null, "Lap", broadcast(context, AlarmReceiver.ACTION_STOPWATCH_LAP, 0, 90_001)).build())
                .setUsesChronometer(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() - elapsed)
        } else {
            builder.setShowWhen(false).setContentText("Paused · " + Format.stopwatch(elapsed))
        }
        if (stopwatch.laps.isNotEmpty()) builder.setSubText("${stopwatch.laps.size} laps")
        notify(context, ID_STOPWATCH, builder.build())
    }
}
