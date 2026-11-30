package dev.w9.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val moscow = ZoneId.of("Europe/Moscow")

    private fun at(text: String, zone: ZoneId = moscow): ZonedDateTime = LocalDateTime.parse(text).atZone(zone)

    private fun alarm(hour: Int, minute: Int, days: Days = Days.ONCE, skipAt: Long = 0L) =
        Alarm(id = 1, hour = hour, minute = minute, days = days, skipAt = skipAt)

    @Test fun oneTimeLaterToday() {
        assertEquals(at("2026-11-30T07:30"), Schedule.nextFire(alarm(7, 30), at("2026-11-30T06:00")))
    }

    @Test fun oneTimeAlreadyPassedRingsTomorrow() {
        assertEquals(at("2026-12-01T07:30"), Schedule.nextFire(alarm(7, 30), at("2026-11-30T08:00")))
    }

    @Test fun theSameMinuteIsAlreadyPast() {
        // The receiver runs at the alarm's own time: the next one is a day later, never now.
        assertEquals(at("2026-12-01T07:30"), Schedule.nextFire(alarm(7, 30), at("2026-11-30T07:30")))
    }

    @Test fun weekdaysSkipTheWeekend() {
        // 2026-12-04 is a Friday.
        val friday = at("2026-12-04T08:00")
        assertEquals(DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertEquals(at("2026-12-07T07:00"), Schedule.nextFire(alarm(7, 0, Days.WEEKDAYS), friday))
    }

    @Test fun singleDayAWeekAhead() {
        // Monday 2026-11-30, alarm on Mondays at 07:00, after it rang: next Monday.
        val days = Days.of(DayOfWeek.MONDAY)
        assertEquals(at("2026-12-07T07:00"), Schedule.nextFire(alarm(7, 0, days), at("2026-11-30T07:00:01")))
    }

    @Test fun weekendsFromMidweek() {
        assertEquals(at("2026-12-05T09:00"), Schedule.nextFire(alarm(9, 0, Days.WEEKENDS), at("2026-12-02T10:00")))
    }

    @Test fun springForwardGapRingsWhenTheClocksJump() {
        // Berlin: 2026-03-29 02:00 jumps to 03:00. An alarm at 02:30 rings at 03:00, not 03:30.
        val next = Schedule.nextFire(alarm(2, 30, Days.EVERY_DAY), at("2026-03-29T01:00", berlin))
        assertEquals(at("2026-03-29T03:00", berlin).toInstant(), next.toInstant())
    }

    @Test fun springForwardDayKeepsOtherTimes() {
        val next = Schedule.nextFire(alarm(7, 0, Days.EVERY_DAY), at("2026-03-29T01:00", berlin))
        assertEquals(LocalDateTime.parse("2026-03-29T07:00"), next.toLocalDateTime())
        assertEquals(2, next.offset.totalSeconds / 3600)
    }

    @Test fun fallBackOverlapRingsOnlyOnce() {
        // Berlin: 2026-10-25 03:00 goes back to 02:00, so 02:30 happens twice.
        val first = Schedule.nextFire(alarm(2, 30, Days.EVERY_DAY), at("2026-10-25T01:00", berlin))
        assertEquals(2, first.offset.totalSeconds / 3600) // the first 02:30, summer time
        // Right after it rang, the second 02:30 an hour later must not ring again.
        val after = first.plusSeconds(1)
        val next = Schedule.nextFire(alarm(2, 30, Days.EVERY_DAY), after)
        assertEquals(LocalDateTime.parse("2026-10-26T02:30"), next.toLocalDateTime())
    }

    @Test fun fallBackDayAlarmAfterOverlapIsOnLocalTime() {
        val next = Schedule.nextFire(alarm(7, 0), at("2026-10-25T01:00", berlin))
        assertEquals(LocalDateTime.parse("2026-10-25T07:00"), next.toLocalDateTime())
        assertEquals(1, next.offset.totalSeconds / 3600)
    }

    @Test fun skippedOccurrenceIsPassedOver() {
        val now = at("2026-11-30T06:00")
        val today = Schedule.nextFire(alarm(7, 0, Days.EVERY_DAY), now)
        val skipped = alarm(7, 0, Days.EVERY_DAY, skipAt = today.toInstant().toEpochMilli())
        assertEquals(at("2026-12-01T07:00"), Schedule.nextFire(skipped, now))
    }

    @Test fun snoozeIsMinutesFromNow() {
        val now = Instant.parse("2026-11-30T04:30:15Z")
        assertEquals(Instant.parse("2026-11-30T04:40:15Z"), Schedule.snoozeUntil(now, 10))
    }

    @Test fun untilText() {
        val base = 1_000_000_000L
        assertEquals("in less than a minute", Schedule.untilText(base, base))
        assertEquals("in 5 min", Schedule.untilText(base, base + 5 * 60_000))
        assertEquals("in 1 min", Schedule.untilText(base, base + 20_000))
        assertEquals("in 7 h 30 min", Schedule.untilText(base, base + (7 * 60 + 30) * 60_000L))
        assertEquals("in 2 days 3 h", Schedule.untilText(base, base + (51 * 60 + 10) * 60_000L))
        assertTrue(Schedule.untilText(base, base + 24 * 3600_000L).startsWith("in 1 day"))
    }
}
