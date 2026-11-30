package dev.w9.api

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import dev.w9.Prefs
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmScheduler
import dev.w9.alarm.AlarmStore
import dev.w9.alarm.Days
import dev.w9.ring.RingController
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerScheduler
import dev.w9.timer.TimerStore
import dev.w9.ui.AlarmEditActivity
import dev.w9.ui.AlarmsActivity
import dev.w9.ui.Format
import dev.w9.ui.TimerNewActivity
import dev.w9.ui.TimersActivity

/** The android.provider.AlarmClock intents other apps (and voice assistants, and adb) use:
 *  SET_ALARM, SET_TIMER, SHOW_ALARMS, SHOW_TIMERS, DISMISS_ALARM, SNOOZE_ALARM, DISMISS_TIMER.
 *  Does the work and says what to tell the user and which screen to open, if any. */
object ClockApi {

    data class Result(val message: String?, val open: Intent? = null)

    fun handle(context: Context, intent: Intent): Result = when (intent.action) {
        AlarmClock.ACTION_SET_ALARM -> setAlarm(context, intent)
        AlarmClock.ACTION_SET_TIMER -> setTimer(context, intent)
        AlarmClock.ACTION_SHOW_ALARMS -> Result(null, AlarmsActivity.intent(context))
        AlarmClock.ACTION_SHOW_TIMERS -> Result(null, TimersActivity.intent(context))
        AlarmClock.ACTION_DISMISS_ALARM -> dismissAlarm(context, intent)
        AlarmClock.ACTION_SNOOZE_ALARM -> snoozeAlarm(context, intent)
        AlarmClock.ACTION_DISMISS_TIMER -> dismissTimer(context)
        else -> Result(null)
    }

    private fun setAlarm(context: Context, intent: Intent): Result {
        if (!intent.hasExtra(AlarmClock.EXTRA_HOUR)) {
            return Result(null, AlarmEditActivity.newIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
        val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
        if (hour !in 0..23 || minute !in 0..59) return Result("Not a time: $hour:$minute")
        val days = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS)?.let { Days.fromCalendarDays(it) } ?: Days.ONCE
        val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim()
        val sound = when (val ringtone = intent.getStringExtra(AlarmClock.EXTRA_RINGTONE)) {
            null -> null
            AlarmClock.VALUE_RINGTONE_SILENT -> Alarm.SILENT
            else -> ringtone
        }
        val existing = AlarmStore.all(context).firstOrNull {
            it.hour == hour && it.minute == minute && it.days == days && it.label == label
        }
        val alarm = existing?.copy(enabled = true, skipAt = 0L) ?: Alarm(
            id = AlarmStore.nextId(context),
            hour = hour,
            minute = minute,
            days = days,
            label = label,
            sound = sound,
            soundTitle = if (sound != null && sound != Alarm.SILENT) "chosen by another app" else "",
            vibrate = intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true),
            snoozeMinutes = Prefs.defaultSnooze(context),
        )
        AlarmStore.put(context, alarm)
        AlarmScheduler.scheduleAll(context)
        val message = AlarmScheduler.inText(context, alarm) ?: "Alarm set"
        return Result(message, if (skipUi(intent)) null else AlarmsActivity.intent(context))
    }

    private fun setTimer(context: Context, intent: Intent): Result {
        if (!intent.hasExtra(AlarmClock.EXTRA_LENGTH)) {
            return Result(null, TimerNewActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
        if (seconds < 1 || seconds * 1000L > TimerItem.MAX_LENGTH_MS) return Result("Not a timer length: $seconds s")
        val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim()
        val timer = TimerScheduler.create(context, seconds * 1000L, label, start = true)
        return Result("Timer started: " + Format.lengthWords(timer.lengthMs), if (skipUi(intent)) null else TimersActivity.intent(context))
    }

    /** Which alarms a DISMISS_ALARM means; without a search mode, the ringing ones, else the
     *  snoozed ones. */
    fun matching(context: Context, intent: Intent): List<Alarm> {
        val alarms = AlarmStore.all(context)
        val live = alarms.filter { it.enabled || AlarmStore.snoozedUntil(context, it.id) > 0L || RingController.isRinging(it.id) }
        return when (intent.getStringExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE)) {
            AlarmClock.ALARM_SEARCH_MODE_ALL -> live
            AlarmClock.ALARM_SEARCH_MODE_NEXT -> listOfNotNull(AlarmScheduler.next(context)?.first)
            AlarmClock.ALARM_SEARCH_MODE_TIME -> {
                var hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
                val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
                if (intent.hasExtra(AlarmClock.EXTRA_IS_PM) && hour in 1..12) {
                    val pm = intent.getBooleanExtra(AlarmClock.EXTRA_IS_PM, false)
                    hour = (hour % 12) + if (pm) 12 else 0
                }
                live.filter { it.hour == hour && it.minute == minute }
            }
            AlarmClock.ALARM_SEARCH_MODE_LABEL -> {
                val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim()
                if (label.isEmpty()) emptyList() else live.filter { it.label.equals(label, ignoreCase = true) }
            }
            else -> {
                val ringing = live.filter { RingController.isRinging(it.id) }
                ringing.ifEmpty { live.filter { AlarmStore.snoozedUntil(context, it.id) > 0L } }
            }
        }
    }

    private fun dismissAlarm(context: Context, intent: Intent): Result {
        val alarms = matching(context, intent)
        if (alarms.isEmpty()) {
            return Result("No alarm to stop", if (intent.hasExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE)) null else AlarmsActivity.intent(context))
        }
        val said = mutableListOf<String>()
        for (alarm in alarms) {
            val time = Format.timeOfDay(context, alarm.hour, alarm.minute)
            when {
                RingController.isRinging(alarm.id) || AlarmStore.snoozedUntil(context, alarm.id) > 0L -> {
                    RingController.dismissAlarm(context, alarm.id)
                    said += "$time stopped"
                }
                !alarm.days.isOnce -> {
                    AlarmScheduler.skipNext(context, alarm)
                    said += "$time skipped once"
                }
                else -> {
                    AlarmStore.put(context, alarm.copy(enabled = false))
                    AlarmScheduler.scheduleAll(context)
                    said += "$time off"
                }
            }
        }
        return Result("Alarm " + said.joinToString(", "))
    }

    private fun snoozeAlarm(context: Context, intent: Intent): Result {
        val minutes = intent.getIntExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, 0).coerceIn(0, 60)
        val count = RingController.snoozeAll(context, minutes)
        return Result(if (count == 0) "No alarm is ringing" else "Snoozed" + if (minutes > 0) " for $minutes min" else "")
    }

    private fun dismissTimer(context: Context): Result {
        val ringing = TimerStore.timers(context).filter { it.state == TimerItem.State.RINGING }
        ringing.forEach { RingController.stopTimer(context, it.id) }
        return Result(if (ringing.isEmpty()) "No timer is ringing" else "Timer stopped")
    }

    private fun skipUi(intent: Intent): Boolean = intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
}
