package dev.w9.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryTest {
    private fun time(vararg digits: Int): TimeEntry = TimeEntry().apply { digits.forEach { type(it) } }

    @Test fun hoursFirst() {
        assertEquals(7 to 30, time(7, 3, 0).result())
        assertEquals(7 to 30, time(0, 7, 3, 0).result())
        assertEquals(23 to 45, time(2, 3, 4, 5).result())
        assertEquals(12 to 5, time(1, 2, 0, 5).result())
    }

    @Test fun partialTimes() {
        assertNull(TimeEntry().result())
        assertEquals(7 to 0, time(7).result())
        assertEquals(1 to 0, time(1).result())
        assertEquals(18 to 0, time(1, 8).result())
        assertEquals(6 to 40, time(6, 4).result())
    }

    @Test fun impossibleKeysAreRefused() {
        val entry = time(1, 2)
        assertFalse(entry.type(6)) // 12:6– can't be
        assertEquals("12:––", entry.display())
        val late = time(2)
        assertFalse(late.type(7)) // 27 and 02:7– both impossible
        assertTrue(late.type(5)) // 02:5–
        assertEquals("02:5–", late.display())
    }

    @Test fun backspaceTakesTheAutomaticZeroToo() {
        val entry = time(7)
        assertEquals("07:––", entry.display())
        entry.backspace()
        assertTrue(entry.isEmpty)
        val full = time(1, 9, 3, 0)
        full.backspace()
        assertEquals("19:3–", full.display())
    }

    @Test fun aFifthDigitStartsAgain() {
        val entry = time(1, 2, 3, 0)
        assertTrue(entry.isComplete)
        entry.type(8)
        assertEquals(8 to 0, entry.result())
    }

    @Test fun durationsPushInFromTheRight() {
        val entry = DurationEntry()
        listOf(5, 0, 0).forEach { entry.type(it) }
        assertEquals("00:05:00", entry.display())
        assertEquals(300_000L, entry.millis())
        listOf(1, 2, 3).forEach { entry.type(it) }
        assertEquals("50:01:23", entry.display())
        assertFalse(entry.type(4)) // six digits at most
        assertEquals((50 * 3600L + 60 + 23) * 1000L, entry.millis())
    }

    @Test fun durationOddFieldsCountOn() {
        val entry = DurationEntry()
        listOf(9, 0).forEach { entry.type(it) }
        assertEquals(90_000L, entry.millis())
        assertFalse(DurationEntry().type(0)) // no leading zero
        entry.backspace()
        assertEquals(9_000L, entry.millis())
    }

    @Test fun digitsForALength() {
        assertEquals("500", DurationEntry.digitsFor(300_000L))
        assertEquals("13000", DurationEntry.digitsFor(5_400_000L))
        assertEquals(5_400_000L, DurationEntry(DurationEntry.digitsFor(5_400_000L)).millis())
    }
}
