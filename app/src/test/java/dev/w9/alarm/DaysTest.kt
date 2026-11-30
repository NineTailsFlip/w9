package dev.w9.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek
import java.util.Calendar

// Robolectric for org.json, which the plain JVM's android.jar only stubs.
@RunWith(RobolectricTestRunner::class)
class DaysTest {
    @Test fun labels() {
        assertEquals("Once", Days.ONCE.label())
        assertEquals("Every day", Days.EVERY_DAY.label())
        assertEquals("Weekdays", Days.WEEKDAYS.label())
        assertEquals("Weekends", Days.WEEKENDS.label())
        assertEquals("Mon, Wed, Fri", Days.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY).label())
    }

    @Test fun keypadDigitsAreMondayToSunday() {
        assertEquals(DayOfWeek.MONDAY, Days.dayForDigit(1))
        assertEquals(DayOfWeek.SUNDAY, Days.dayForDigit(7))
        assertEquals(null, Days.dayForDigit(8))
        assertEquals(null, Days.dayForDigit(0))
    }

    @Test fun toggleTwiceIsNoChange() {
        val days = Days.WEEKDAYS.toggle(DayOfWeek.SATURDAY)
        assertTrue(DayOfWeek.SATURDAY in days)
        assertEquals(Days.WEEKDAYS, days.toggle(DayOfWeek.SATURDAY))
        assertFalse(DayOfWeek.SUNDAY in days)
    }

    @Test fun calendarDaysFromTheIntent() {
        val days = Days.fromCalendarDays(listOf(Calendar.SUNDAY, Calendar.MONDAY, Calendar.SATURDAY))
        assertEquals(Days.of(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.SATURDAY), days)
        assertEquals(Days.WEEKDAYS, Days.fromCalendarDays((Calendar.MONDAY..Calendar.FRIDAY).toList()))
    }

    @Test fun presetsCycle() {
        assertEquals(Days.EVERY_DAY, Days.ONCE.nextPreset(1))
        assertEquals(Days.WEEKENDS, Days.ONCE.nextPreset(-1))
        assertEquals(Days.ONCE, Days.WEEKENDS.nextPreset(1))
        assertEquals(Days.ONCE, Days.of(DayOfWeek.TUESDAY).nextPreset(1))
    }

    @Test fun alarmJsonRoundTrip() {
        val alarm = Alarm(3, 6, 45, Days.WEEKDAYS, "Work", "content://media/internal/audio/media/12", "Argon", false, 5, true, 1234L)
        assertEquals(alarm, Alarm.fromJson(alarm.toJson()))
        val silent = alarm.copy(sound = Alarm.SILENT)
        assertEquals(silent, Alarm.fromJson(silent.toJson()))
        val default = alarm.copy(sound = null)
        assertEquals(default, Alarm.fromJson(default.toJson()))
    }
}
