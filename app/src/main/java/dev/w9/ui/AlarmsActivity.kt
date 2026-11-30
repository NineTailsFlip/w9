package dev.w9.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmScheduler
import dev.w9.alarm.AlarmStore
import dev.w9.ring.RingController
import life.furrer.nine.core.ui.MenuItem
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** The alarms, by time of day. OK edits, `#` turns one on or off, Clear deletes (asking first),
 *  and typing a time starts a new alarm at it. */
class AlarmsActivity : ListScreen() {

    override val screenTitle = "Alarms"
    override val tickMs = 30_000L

    override fun listen(listener: () -> Unit) = AlarmStore.addListener(listener)
    override fun unlisten(listener: () -> Unit) = AlarmStore.removeListener(listener)

    override fun buildRows(): List<Row> {
        val now = ZonedDateTime.now()
        return listOf(Row("New alarm", "or type its time", key = NEW)) + AlarmStore.all(this).map { alarm ->
            Row(
                title = Format.timeOfDay(this, alarm.hour, alarm.minute),
                detail = detail(alarm, now),
                key = alarm.id,
                dim = !alarm.enabled && AlarmStore.snoozedUntil(this, alarm.id) == 0L,
                big = true,
            )
        }
    }

    private fun detail(alarm: Alarm, now: ZonedDateTime): String {
        val parts = mutableListOf<String>()
        val snoozed = AlarmStore.snoozedUntil(this, alarm.id)
        when {
            RingController.isRinging(alarm.id) -> parts += "ringing"
            snoozed > 0L -> parts += "snoozed until " + Format.timeOfDay(this, snoozed)
            !alarm.enabled -> parts += "off"
            else -> {
                val at = AlarmScheduler.fireTime(this, alarm, now)
                if (at != null) {
                    val day = Format.dayFrom(now, Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
                    parts += if (alarm.days.isOnce) day else alarm.days.label() + (if (alarm.skipAt != 0L) " · next skipped" else "")
                }
            }
        }
        if (!alarm.days.isOnce && !alarm.enabled && snoozed == 0L) parts += alarm.days.label()
        if (alarm.label.isNotEmpty()) parts += alarm.label
        return parts.joinToString(" · ")
    }

    override fun hint(row: Row?): String = when (row?.key) {
        NEW, null -> "ok new · 0-9 type a time · * menu"
        else -> "ok edit · # on/off · clear delete · * menu"
    }

    private fun alarmOf(row: Row?): Alarm? = (row?.key as? Int)?.let { AlarmStore.get(this, it) }

    override fun onOpen(row: Row) {
        val alarm = alarmOf(row)
        startActivity(if (alarm == null) AlarmEditActivity.newIntent(this) else AlarmEditActivity.editIntent(this, alarm.id))
    }

    override fun onDigit(digit: Int, row: Row?) {
        startActivity(AlarmEditActivity.newIntent(this, firstDigit = digit))
    }

    override fun onHash(row: Row?) {
        alarmOf(row)?.let { toggle(it) }
    }

    override fun onClear(row: Row?) {
        alarmOf(row)?.let { confirmDelete(it) }
    }

    override fun menuItems(row: Row?): List<MenuItem> {
        val alarm = alarmOf(row)
        val items = mutableListOf(MenuItem("New alarm") { startActivity(AlarmEditActivity.newIntent(this)) })
        if (alarm != null) {
            val snoozed = AlarmStore.snoozedUntil(this, alarm.id) > 0L
            items += MenuItem("Edit") { startActivity(AlarmEditActivity.editIntent(this, alarm.id)) }
            items += MenuItem(if (alarm.enabled) "Turn off" else "Turn on") { toggle(alarm) }
            if (snoozed) items += MenuItem("Stop the snooze") { RingController.dismissAlarm(this, alarm.id) }
            if (alarm.enabled && !alarm.days.isOnce && !snoozed) {
                items += if (alarm.skipAt != 0L) {
                    MenuItem("Don't skip the next one") {
                        AlarmStore.put(this, alarm.copy(skipAt = 0L))
                        AlarmScheduler.scheduleAll(this)
                    }
                } else {
                    MenuItem("Skip the next one") {
                        AlarmScheduler.skipNext(this, alarm)
                        AlarmStore.get(this, alarm.id)?.let { toast(AlarmScheduler.inText(this, it)) }
                    }
                }
            }
            items += MenuItem("Delete") { confirmDelete(alarm) }
        }
        return items
    }

    private fun toggle(alarm: Alarm) {
        val on = !alarm.enabled
        AlarmStore.put(this, alarm.copy(enabled = on, skipAt = 0L))
        if (!on) AlarmStore.clearSnooze(this, alarm.id)
        AlarmScheduler.scheduleAll(this)
        toast(if (on) AlarmStore.get(this, alarm.id)?.let { AlarmScheduler.inText(this, it) } else "Alarm off")
    }

    private fun confirmDelete(alarm: Alarm) {
        val name = Format.timeOfDay(this, alarm.hour, alarm.minute) + if (alarm.label.isEmpty()) "" else " (${alarm.label})"
        menuSheet.confirm("Delete the alarm at $name?", "Delete") {
            if (RingController.isRinging(alarm.id)) RingController.dismissAlarm(this, alarm.id)
            AlarmStore.delete(this, alarm.id)
            AlarmScheduler.scheduleAll(this)
        }
    }

    private fun toast(text: String?) {
        if (text != null) Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val NEW = "new"

        fun intent(context: Context): Intent =
            Intent(context, AlarmsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

        /** What the status bar's and the lock screen's next alarm opens. */
        fun pendingIntent(context: Context): PendingIntent =
            PendingIntent.getActivity(context, 2, intent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
