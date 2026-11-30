package dev.w9.timer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric for org.json, which the plain JVM's android.jar only stubs.
@RunWith(RobolectricTestRunner::class)
class TimerItemTest {
    private val fiveMinutes = TimerItem(1, 300_000L)

    @Test fun runsDownAndPauses() {
        val running = fiveMinutes.start(nowElapsed = 1_000, nowWall = 50_000)
        assertEquals(TimerItem.State.RUNNING, running.state)
        assertEquals(300_000L, running.remaining(1_000))
        assertEquals(240_000L, running.remaining(61_000))
        val paused = running.pause(61_000)
        assertEquals(240_000L, paused.remaining(500_000))
        val again = paused.start(600_000, 650_000)
        assertEquals(840_000L, again.endsAtElapsed)
    }

    @Test fun plusMinute() {
        val running = fiveMinutes.start(0, 0).plusMinute(10_000, 10_000)
        assertEquals(360_000L, running.remaining(0))
        val rang = running.ringing().plusMinute(400_000, 400_000)
        assertEquals(TimerItem.State.RUNNING, rang.state)
        assertEquals(60_000L, rang.remaining(400_000))
        assertEquals(360_000L, fiveMinutes.plusMinute(0, 0).lengthMs)
    }

    @Test fun resetGoesBackToTheLength() {
        val reset = fiveMinutes.start(0, 0).ringing().reset()
        assertEquals(TimerItem.State.IDLE, reset.state)
        assertEquals(300_000L, reset.remaining(999_999))
    }

    @Test fun ringingCountsPastTheEnd() {
        val rang = fiveMinutes.start(0, 0).ringing()
        assertEquals(-12_000L, rang.remaining(312_000))
    }

    @Test fun rebootKeepsTheWallClockEnd() {
        val running = fiveMinutes.start(nowElapsed = 900_000, nowWall = 10_000_000)
        // The phone restarted 100 s later: the elapsed clock is at 20 s.
        val after = running.afterReboot(nowElapsed = 20_000, nowWall = 10_100_000)
        assertEquals(200_000L, after.remaining(20_000))
    }

    @Test fun timeChangeMovesOnlyTheWallCopy() {
        val running = fiveMinutes.start(nowElapsed = 0, nowWall = 10_000_000)
        val after = running.afterTimeChange(nowElapsed = 60_000, nowWall = 99_000_000)
        assertEquals(running.endsAtElapsed, after.endsAtElapsed)
        assertEquals(99_000_000L + 240_000L, after.endsAtWall)
    }

    @Test fun stopwatchLapsAndPauses() {
        var watch = Stopwatch().start(1_000, 1_000)
        watch = watch.lap(11_000)
        watch = watch.lap(16_000)
        watch = watch.pause(20_000)
        assertFalse(watch.running)
        assertEquals(19_000L, watch.elapsed(99_999))
        assertEquals(listOf(Triple(2, 5_000L, 15_000L), Triple(1, 10_000L, 10_000L)), watch.lapRows())
        watch = watch.start(100_000, 100_000)
        assertEquals(24_000L, watch.elapsed(105_000))
        assertTrue(watch.reset().isReset)
        assertEquals(watch, Stopwatch.fromJson(watch.toJson()))
    }

    @Test fun jsonRoundTrip() {
        val timer = TimerItem(4, 90_000L, "Tea").start(5, 6)
        assertEquals(timer, TimerItem.fromJson(timer.toJson()))
    }
}
