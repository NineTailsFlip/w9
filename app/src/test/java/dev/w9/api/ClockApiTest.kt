package dev.w9.api

import android.app.AlarmManager
import android.content.Intent
import android.provider.AlarmClock
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmStore
import dev.w9.alarm.Days
import dev.w9.ring.RingController
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerStore
import dev.w9.ui.AlarmEditActivity
import dev.w9.ui.AlarmsActivity
import dev.w9.ui.TimerNewActivity
import dev.w9.ui.TimersActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
class ClockApiTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        RingController.clearForTest()
    }

    private fun setAlarm(hour: Int?, minute: Int = 0, build: Intent.() -> Unit = {}): ClockApi.Result {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
        if (hour != null) intent.putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
        intent.build()
        return ClockApi.handle(context, intent)
    }

    @Test fun setAlarmWithEverything() {
        val result = setAlarm(6, 45) {
            putExtra(AlarmClock.EXTRA_MESSAGE, "Gym")
            putExtra(AlarmClock.EXTRA_DAYS, arrayListOf(Calendar.MONDAY, Calendar.WEDNESDAY))
            putExtra(AlarmClock.EXTRA_VIBRATE, false)
            putExtra(AlarmClock.EXTRA_RINGTONE, AlarmClock.VALUE_RINGTONE_SILENT)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        val alarm = AlarmStore.all(context).single()
        assertEquals(6, alarm.hour)
        assertEquals(45, alarm.minute)
        assertEquals("Gym", alarm.label)
        assertEquals(Days.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), alarm.days)
        assertFalse(alarm.vibrate)
        assertEquals(Alarm.SILENT, alarm.sound)
        assertTrue(alarm.enabled)
        assertTrue(result.message!!.startsWith("Alarm in"))
        assertNull(result.open)
        assertNotNull(context.getSystemService(AlarmManager::class.java).nextAlarmClock)
    }

    @Test fun setAlarmShowsTheListUnlessToldNot() {
        val result = setAlarm(7, 30)
        assertEquals(AlarmsActivity::class.java.name, result.open?.component?.className)
    }

    @Test fun theSameAlarmTwiceIsOneAlarm() {
        setAlarm(7, 30)
        val first = AlarmStore.all(context).single()
        AlarmStore.put(context, first.copy(enabled = false))
        setAlarm(7, 30)
        val again = AlarmStore.all(context).single()
        assertEquals(first.id, again.id)
        assertTrue(again.enabled)
    }

    @Test fun setAlarmWithoutATimeOpensTheEditor() {
        val result = setAlarm(null)
        assertEquals(AlarmEditActivity::class.java.name, result.open?.component?.className)
        assertTrue(AlarmStore.all(context).isEmpty())
    }

    @Test fun setAlarmRefusesANonTime() {
        setAlarm(25, 0)
        setAlarm(7, 60)
        assertTrue(AlarmStore.all(context).isEmpty())
    }

    @Test fun setTimerStartsATimer() {
        val result = ClockApi.handle(
            context,
            Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, 300).putExtra(AlarmClock.EXTRA_MESSAGE, "Eggs"),
        )
        val timer = TimerStore.timers(context).single()
        assertEquals(300_000L, timer.lengthMs)
        assertEquals("Eggs", timer.label)
        assertEquals(TimerItem.State.RUNNING, timer.state)
        assertEquals("Timer started: 5 min", result.message)
        assertEquals(TimersActivity::class.java.name, result.open?.component?.className)
        assertEquals(1, shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }

    @Test fun setTimerWithoutALengthOpensTheEntry() {
        val result = ClockApi.handle(context, Intent(AlarmClock.ACTION_SET_TIMER))
        assertEquals(TimerNewActivity::class.java.name, result.open?.component?.className)
        assertTrue(TimerStore.timers(context).isEmpty())
    }

    @Test fun showIntents() {
        assertEquals(AlarmsActivity::class.java.name, ClockApi.handle(context, Intent(AlarmClock.ACTION_SHOW_ALARMS)).open?.component?.className)
        assertEquals(TimersActivity::class.java.name, ClockApi.handle(context, Intent(AlarmClock.ACTION_SHOW_TIMERS)).open?.component?.className)
    }

    @Test fun dismissTheRingingAlarm() {
        setAlarm(7, 30)
        val alarm = AlarmStore.all(context).single()
        RingController.ringAlarm(context, alarm)
        assertTrue(RingController.isRinging(alarm.id))
        val result = ClockApi.handle(context, Intent(AlarmClock.ACTION_DISMISS_ALARM))
        assertFalse(RingController.isRinging())
        assertTrue(result.message!!.contains("stopped"))
    }

    @Test fun dismissByTimeAndByLabel() {
        setAlarm(7, 30) { putExtra(AlarmClock.EXTRA_MESSAGE, "Work") }
        setAlarm(9, 0) { putExtra(AlarmClock.EXTRA_DAYS, arrayListOf(Calendar.SATURDAY)) }
        ClockApi.handle(
            context,
            Intent(AlarmClock.ACTION_DISMISS_ALARM)
                .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "work"),
        )
        assertFalse(AlarmStore.all(context).first { it.hour == 7 }.enabled)

        ClockApi.handle(
            context,
            Intent(AlarmClock.ACTION_DISMISS_ALARM)
                .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                .putExtra(AlarmClock.EXTRA_HOUR, 9)
                .putExtra(AlarmClock.EXTRA_IS_PM, false),
        )
        // A repeating alarm isn't turned off: only its next time is skipped.
        val saturday = AlarmStore.all(context).first { it.hour == 9 }
        assertTrue(saturday.enabled)
        assertTrue(saturday.skipAt != 0L)
    }

    @Test fun dismissPmTimes() {
        setAlarm(19, 15)
        val matched = ClockApi.matching(
            context,
            Intent(AlarmClock.ACTION_DISMISS_ALARM)
                .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                .putExtra(AlarmClock.EXTRA_HOUR, 7)
                .putExtra(AlarmClock.EXTRA_MINUTES, 15)
                .putExtra(AlarmClock.EXTRA_IS_PM, true),
        )
        assertEquals(1, matched.size)
    }

    @Test fun snoozeTheRingingAlarm() {
        setAlarm(7, 30)
        val alarm = AlarmStore.all(context).single()
        assertEquals("No alarm is ringing", ClockApi.handle(context, Intent(AlarmClock.ACTION_SNOOZE_ALARM)).message)
        RingController.ringAlarm(context, alarm)
        val before = System.currentTimeMillis()
        val result = ClockApi.handle(context, Intent(AlarmClock.ACTION_SNOOZE_ALARM).putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, 3))
        assertEquals("Snoozed for 3 min", result.message)
        assertFalse(RingController.isRinging())
        val until = AlarmStore.snoozedUntil(context, alarm.id)
        assertTrue(until >= before + 3 * 60_000L && until < before + 3 * 60_000L + 5_000L)
    }

    @Test fun theApiActivityDoesItAndCloses() {
        val intent = Intent(context, ClockApiActivity::class.java)
            .setAction(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, 8)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val activity = Robolectric.buildActivity(ClockApiActivity::class.java, intent).create().get()
        assertTrue(activity.isFinishing)
        assertEquals(8, AlarmStore.all(context).single().hour)
    }
}
