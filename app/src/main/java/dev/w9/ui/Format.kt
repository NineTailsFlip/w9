package dev.w9.ui

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** How W9 writes times: the phone's 12/24-hour choice for times of day; timers and the stopwatch
 *  as clocks ("4:59", "1:02:03", "02:15.3"). */
object Format {

    fun is24Hour(context: Context): Boolean = DateFormat.is24HourFormat(context)

    fun timeOfDay(hour: Int, minute: Int, use24Hour: Boolean): String =
        if (use24Hour) {
            "%02d:%02d".format(hour, minute)
        } else {
            val h = if (hour % 12 == 0) 12 else hour % 12
            "%d:%02d %s".format(h, minute, if (hour < 12) "AM" else "PM")
        }

    fun timeOfDay(context: Context, hour: Int, minute: Int): String = timeOfDay(hour, minute, is24Hour(context))

    fun timeOfDay(context: Context, millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(millis).atZone(zone)
        return timeOfDay(context, time.hour, time.minute)
    }

    /** "today", "tomorrow", or the weekday — when an alarm at [at] rings, seen from [now]. */
    fun dayFrom(now: ZonedDateTime, at: ZonedDateTime): String {
        val days = at.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()
        return when {
            days <= 0L -> "today"
            days == 1L -> "tomorrow"
            days < 7L -> at.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            else -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + at.dayOfMonth + " " +
                at.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        }
    }

    /** "Tuesday, 30 November". */
    fun longDate(date: LocalDate): String =
        date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ", " + date.dayOfMonth + " " +
            date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** A countdown: "4:59", "1:02:03"; past its end "−0:12". Rounded up to the second, so a
     *  timer shows 5:00 when started and 0:01 in its last second. */
    fun countdown(ms: Long): String {
        val negative = ms < 0
        val totalSeconds = if (negative) abs(ms) / 1000 else (ms + 999) / 1000
        val text = clock(totalSeconds)
        return if (negative) "−$text" else text
    }

    /** "5:00", "1:30:00": a length. */
    fun clock(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds / 60) % 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** The stopwatch, to a tenth: "02:15.3", "1:02:15.3". */
    fun stopwatch(ms: Long): String {
        val tenths = (ms / 100) % 10
        val totalSeconds = ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds / 60) % 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d.%d".format(h, m, s, tenths) else "%02d:%02d.%d".format(m, s, tenths)
    }

    /** "5 min", "1 h 30 min", "45 s": a timer's length in words, for notifications. */
    fun lengthWords(ms: Long): String {
        val totalSeconds = ms / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds / 60) % 60
        val s = totalSeconds % 60
        return buildList {
            if (h > 0) add("$h h")
            if (m > 0) add("$m min")
            if (s > 0) add("$s s")
        }.joinToString(" ").ifEmpty { "0 s" }
    }

    /** A city's time against the phone's: "same time", "+6 h", "−2 h 30 min". */
    fun offsetFrom(home: ZonedDateTime, there: ZonedDateTime): String {
        val minutes = (there.offset.totalSeconds - home.offset.totalSeconds) / 60
        if (minutes == 0) return "same time"
        val sign = if (minutes > 0) "+" else "−"
        val h = abs(minutes) / 60
        val m = abs(minutes) % 60
        return sign + listOfNotNull(if (h > 0) "$h h" else null, if (m > 0) "$m min" else null).joinToString(" ")
    }
}
