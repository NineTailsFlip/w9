package dev.w9.ui

/** A time of day typed on the number keys, hours first, always 24-hour: "7" "3" "0" is 07:30
 *  (a first digit above 2 can only be an hour of its own), "2" "3" "4" "5" is 23:45, and a key
 *  that can't make a time is refused. OK takes what has been typed: "7" alone is 07:00, "7" "3"
 *  is 07:30. Pure, for the tests. */
class TimeEntry {
    private val digits = mutableListOf<Int>()

    /** The leading 0 of "0d", put in for a first digit of 3–9, goes with that digit. */
    private var autoZero = false

    val isEmpty: Boolean get() = digits.isEmpty()
    val isComplete: Boolean get() = digits.size == 4

    /** Types [digit]; false if it can't continue a time (the key does nothing). A fifth digit
     *  starts a new time. */
    fun type(digit: Int): Boolean {
        when (digits.size) {
            0 -> if (digit <= 2) {
                digits += digit
            } else {
                digits += 0
                digits += digit
                autoZero = true
            }
            1 -> {
                val hour = digits[0] * 10 + digit
                when {
                    hour <= 23 -> digits += digit
                    // "2" "5": 02:5–, the 2 was an hour of its own.
                    digit <= 5 -> {
                        digits.add(0, 0)
                        digits += digit
                        autoZero = true
                    }
                    else -> return false
                }
            }
            2 -> if (digit <= 5) digits += digit else return false
            3 -> digits += digit
            else -> {
                clear()
                return type(digit)
            }
        }
        return true
    }

    fun backspace() {
        if (digits.isEmpty()) return
        digits.removeAt(digits.size - 1)
        if (digits.size == 1 && autoZero) {
            digits.clear()
            autoZero = false
        }
    }

    fun clear() {
        digits.clear()
        autoZero = false
    }

    /** "07:3–", "––:––". */
    fun display(): String {
        fun at(index: Int) = digits.getOrNull(index)?.toString() ?: "–"
        return at(0) + at(1) + ":" + at(2) + at(3)
    }

    /** The hour and minute typed so far, or null if nothing is. */
    fun result(): Pair<Int, Int>? = when (digits.size) {
        0 -> null
        1 -> digits[0] to 0
        2 -> digits[0] * 10 + digits[1] to 0
        3 -> digits[0] * 10 + digits[1] to digits[2] * 10
        else -> digits[0] * 10 + digits[1] to digits[2] * 10 + digits[3]
    }
}

/** A timer's length typed on the number keys, pushed in from the right as on a microwave: "5"
 *  "0" "0" is 5:00, "1" "3" "0" "0" "0" is 1:30:00. Up to six digits (99:59:59). Minutes and
 *  seconds above 59 count on: "9" "0" is 1:30. Pure, for the tests. */
class DurationEntry(initialDigits: String = "") {
    var digits: String = initialDigits.filter { it.isDigit() }.trimStart('0').take(MAX_DIGITS)
        private set

    val isEmpty: Boolean get() = digits.isEmpty()

    fun type(digit: Int): Boolean {
        if (digits.length >= MAX_DIGITS || (digits.isEmpty() && digit == 0)) return false
        digits += digit.toString()
        return true
    }

    fun backspace() {
        digits = digits.dropLast(1)
    }

    fun clear() {
        digits = ""
    }

    private fun fields(): Triple<Int, Int, Int> {
        val padded = digits.padStart(MAX_DIGITS, '0')
        return Triple(padded.substring(0, 2).toInt(), padded.substring(2, 4).toInt(), padded.substring(4, 6).toInt())
    }

    /** "00:05:00": the fields as typed. */
    fun display(): String {
        val (h, m, s) = fields()
        return "%02d:%02d:%02d".format(h, m, s)
    }

    fun millis(): Long {
        val (h, m, s) = fields()
        return (h * 3600L + m * 60L + s) * 1000L
    }

    companion object {
        const val MAX_DIGITS = 6

        /** The digits that show [ms] again: 5:00 is "500". */
        fun digitsFor(ms: Long): String {
            val total = ms / 1000
            val h = (total / 3600).coerceAtMost(99)
            val m = (total / 60) % 60
            val s = total % 60
            return "%02d%02d%02d".format(h, m, s).trimStart('0')
        }
    }
}
