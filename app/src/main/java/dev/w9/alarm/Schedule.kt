package dev.w9.alarm

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** When an alarm rings next: plain java.time, no Android, so the tests can walk it through
 *  daylight-saving changes and repeat days.
 *
 *  - The next time of day after [now] on one of the alarm's days (any day for a one-time alarm).
 *  - A time the clocks skip in spring (02:30 when 02:00 jumps to 03:00) rings the moment they
 *    jump, not an hour late.
 *  - A time that happens twice in autumn rings the first time only.
 *  - [Alarm.skipAt], the one occurrence the user skipped, is passed over. */
object Schedule {

    fun nextFire(alarm: Alarm, now: ZonedDateTime): ZonedDateTime {
        val next = nextFire(alarm.hour, alarm.minute, alarm.days, now)
        if (alarm.skipAt != 0L && next.toInstant().toEpochMilli() == alarm.skipAt) {
            return nextFire(alarm.hour, alarm.minute, alarm.days, next)
        }
        return next
    }

    fun nextFire(hour: Int, minute: Int, days: Days, now: ZonedDateTime): ZonedDateTime {
        val zone = now.zone
        var date = now.toLocalDate()
        // Today and the next 7 days always contain one of the days of a repeating alarm, and
        // the 8th day covers a time that already passed today.
        repeat(9) {
            if (days.isOnce || date.dayOfWeek in days) {
                val candidate = at(LocalDateTime.of(date, LocalTime.of(hour, minute)), zone)
                if (candidate.isAfter(now)) return candidate
            }
            date = date.plusDays(1)
        }
        error("No day for $days")
    }

    /** [local] in [zone]: the earlier of two times in an overlap, the end of the jump in a gap. */
    fun at(local: LocalDateTime, zone: ZoneId): ZonedDateTime {
        val rules = zone.rules
        if (rules.getValidOffsets(local).isEmpty()) {
            val transition = rules.getTransition(local)
            return ZonedDateTime.ofInstant(transition.instant, zone)
        }
        return ZonedDateTime.ofLocal(local, zone, null)
    }

    /** Snoozing rings again [minutes] after [now], to the second. */
    fun snoozeUntil(now: Instant, minutes: Int): Instant = now.plusSeconds(minutes * 60L)

    /** "in 7 h 30 min", "in 5 min", "in less than a minute", "in 2 days 3 h". */
    fun untilText(fromMillis: Long, toMillis: Long): String {
        val totalMinutes = ((toMillis - fromMillis + 59_999) / 60_000).coerceAtLeast(0)
        if (totalMinutes < 1) return "in less than a minute"
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes / 60) % 24
        val minutes = totalMinutes % 60
        val parts = buildList {
            if (days > 0) add(if (days == 1L) "1 day" else "$days days")
            if (hours > 0) add("$hours h")
            if (minutes > 0 && days == 0L) add("$minutes min")
        }
        return "in " + parts.joinToString(" ")
    }
}
