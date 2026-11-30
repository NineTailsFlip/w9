package dev.w9.ring

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import dev.w9.Notifications
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmScheduler
import dev.w9.alarm.AlarmStore
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerScheduler
import dev.w9.timer.TimerStore

/** What is ringing right now: alarms and timers, newest last — the screen and the sound are the
 *  newest one's, and stopping it shows the one before. [RingService] keeps the phone awake and
 *  makes the sound while anything rings; [RingActivity] shows it. */
object RingController {

    sealed interface Item {
        val startedAt: Long
    }

    data class AlarmRing(val alarm: Alarm, override val startedAt: Long) : Item
    data class TimerRing(val timerId: Int, override val startedAt: Long) : Item

    private val items = mutableListOf<Item>()
    private val listeners = mutableListOf<() -> Unit>()

    var service: RingService? = null

    /** Set while [RingActivity] is on screen, and when it last was: closing the lid acts only
     *  on an alarm the user saw. */
    var activityVisible = false
    var activityHiddenAt = 0L

    val current: List<Item> get() = items.toList()
    val top: Item? get() = items.lastOrNull()
    fun isRinging(): Boolean = items.isNotEmpty()
    fun isRinging(alarmId: Int): Boolean = items.any { it is AlarmRing && it.alarm.id == alarmId }

    fun addListener(listener: () -> Unit) { listeners += listener }
    fun removeListener(listener: () -> Unit) { listeners -= listener }

    fun ringAlarm(context: Context, alarm: Alarm) {
        items.removeAll { it is AlarmRing && it.alarm.id == alarm.id }
        items += AlarmRing(alarm, SystemClock.elapsedRealtime())
        Notifications.cancelMissed(context, alarm.id)
        changed(context)
    }

    fun ringTimer(context: Context, timerId: Int) {
        items.removeAll { it is TimerRing && it.timerId == timerId }
        items += TimerRing(timerId, SystemClock.elapsedRealtime())
        changed(context)
    }

    /** Snoozes alarm [alarmId] for [minutes] (0: its own snooze length). Returns false when it
     *  isn't ringing. */
    fun snoozeAlarm(context: Context, alarmId: Int, minutes: Int = 0): Boolean {
        val item = items.firstOrNull { it is AlarmRing && it.alarm.id == alarmId } as AlarmRing? ?: return false
        items.remove(item)
        AlarmScheduler.snooze(context, alarmId, if (minutes > 0) minutes else item.alarm.snoozeMinutes)
        changed(context)
        return true
    }

    /** Stops alarm [alarmId], ringing or snoozed. */
    fun dismissAlarm(context: Context, alarmId: Int) {
        items.removeAll { it is AlarmRing && it.alarm.id == alarmId }
        AlarmScheduler.dismiss(context, alarmId)
        changed(context)
    }

    fun stopTimer(context: Context, timerId: Int) {
        items.removeAll { it is TimerRing && it.timerId == timerId }
        if (TimerStore.timer(context, timerId)?.state == TimerItem.State.RINGING) TimerScheduler.reset(context, timerId)
        changed(context)
    }

    fun timerPlusMinute(context: Context, timerId: Int) {
        items.removeAll { it is TimerRing && it.timerId == timerId }
        TimerScheduler.plusMinute(context, timerId)
        changed(context)
    }

    /** A key's or the lid's [action] on [item]. */
    fun act(context: Context, item: Item, action: RingAction) {
        when (item) {
            is AlarmRing -> when (action) {
                RingAction.DISMISS -> dismissAlarm(context, item.alarm.id)
                RingAction.SNOOZE -> snoozeAlarm(context, item.alarm.id)
                RingAction.PLUS_MINUTE, RingAction.NONE -> {}
            }
            is TimerRing -> when (action) {
                RingAction.DISMISS, RingAction.SNOOZE -> stopTimer(context, item.timerId)
                RingAction.PLUS_MINUTE -> timerPlusMinute(context, item.timerId)
                RingAction.NONE -> {}
            }
        }
    }

    /** Rang for the whole auto-silence time with no one there: stopped, and a notification says
     *  it was missed. */
    fun autoSilence(context: Context, item: Item) {
        if (item !in items) return
        items.remove(item)
        when (item) {
            is AlarmRing -> {
                AlarmScheduler.dismiss(context, item.alarm.id)
                Notifications.showMissed(context, item.alarm)
            }
            is TimerRing -> {
                val timer = TimerStore.timer(context, item.timerId)
                if (timer?.state == TimerItem.State.RINGING) TimerScheduler.reset(context, item.timerId)
                if (timer != null) Notifications.showMissedTimer(context, timer)
            }
        }
        changed(context)
    }

    /** Ringing alarms snoozed (SNOOZE_ALARM): returns how many. */
    fun snoozeAll(context: Context, minutes: Int): Int {
        val alarms = items.filterIsInstance<AlarmRing>()
        alarms.forEach { snoozeAlarm(context, it.alarm.id, minutes) }
        return alarms.size
    }

    private fun changed(context: Context) {
        val app = context.applicationContext
        val running = service
        if (items.isNotEmpty()) {
            if (running != null) running.refresh() else app.startForegroundService(Intent(app, RingService::class.java))
        } else {
            running?.stopRinging()
        }
        AlarmStore.notifyChanged()
        listeners.toList().forEach { it() }
    }

    /** For the tests: nothing rings. */
    fun clearForTest() {
        items.clear()
        service = null
    }
}
