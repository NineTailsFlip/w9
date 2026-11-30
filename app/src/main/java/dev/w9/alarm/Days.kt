package dev.w9.alarm

import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** The days an alarm repeats on, as a bit set: bit 0 is Monday … bit 6 Sunday (DayOfWeek.value - 1).
 *  0 is an alarm that rings once. On the keypad, 1 is Monday and 7 is Sunday. */
@JvmInline
value class Days(val bits: Int) {

    val isOnce: Boolean get() = bits == 0

    operator fun contains(day: DayOfWeek): Boolean = bits and (1 shl (day.value - 1)) != 0

    fun toggle(day: DayOfWeek): Days = Days(bits xor (1 shl (day.value - 1)))

    /** "Once", "Every day", "Weekdays", "Weekends", or "Mon, Wed, Fri". */
    fun label(): String = when (bits) {
        0 -> "Once"
        EVERY_DAY.bits -> "Every day"
        WEEKDAYS.bits -> "Weekdays"
        WEEKENDS.bits -> "Weekends"
        else -> DayOfWeek.entries.filter { it in this }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
    }

    /** The day letters in keypad order, chosen ones in capitals: "MTWTF··" style, for the editor. */
    fun keypadLine(): String = DayOfWeek.entries.joinToString(" ") { day ->
        val name = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(2)
        if (day in this) name else "··"
    }

    /** Left/Right and OK on the Repeat row step through these. */
    fun nextPreset(direction: Int): Days {
        val index = PRESETS.indexOf(this)
        val next = if (index < 0) (if (direction > 0) 0 else PRESETS.size - 1) else (index + direction + PRESETS.size) % PRESETS.size
        return PRESETS[next]
    }

    companion object {
        val ONCE = Days(0)
        val EVERY_DAY = Days(0b1111111)
        val WEEKDAYS = Days(0b0011111)
        val WEEKENDS = Days(0b1100000)
        private val PRESETS = listOf(ONCE, EVERY_DAY, WEEKDAYS, WEEKENDS)

        fun of(vararg days: DayOfWeek): Days = Days(days.fold(0) { bits, day -> bits or (1 shl (day.value - 1)) })

        /** From the java.util.Calendar day numbers AlarmClock.EXTRA_DAYS uses (SUNDAY = 1 …
         *  SATURDAY = 7). */
        fun fromCalendarDays(days: Collection<Int>): Days = Days(
            days.fold(0) { bits, calendarDay ->
                if (calendarDay !in 1..7) bits else bits or (1 shl (DayOfWeek.SUNDAY.plus((calendarDay - 1).toLong()).value - 1))
            },
        )

        /** The keypad's 1 (Monday) … 7 (Sunday), or null for any other digit. */
        fun dayForDigit(digit: Int): DayOfWeek? = if (digit in 1..7) DayOfWeek.of(digit) else null
    }
}
