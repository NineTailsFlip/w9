package dev.w9.alarm

import android.app.AlarmManager
import dev.w9.ring.RingController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class AlarmSchedulerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(AlarmManager::class.java)

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        RingController.clearForTest()
    }

    /** An alarm [minutesAhead] from now (never across midnight in a way that matters here). */
    private fun alarmIn(id: Int, minutesAhead: Long, days: Days = Days.ONCE): Pair<Alarm, Long> {
        val at = ZonedDateTime.now().plusMinutes(minutesAhead).withSecond(0).withNano(0)
        val alarm = Alarm(id, at.hour, at.minute, days)
        AlarmStore.put(context, alarm)
        return alarm to Schedule.nextFire(alarm, ZonedDateTime.now()).toInstant().toEpochMilli()
    }

    @Test fun theNextAlarmIsShownToTheSystem() {
        val (_, early) = alarmIn(1, 90)
        alarmIn(2, 300)
        AlarmScheduler.scheduleAll(context)
        assertEquals(early, manager.nextAlarmClock?.triggerTime)
        assertEquals(2, shadowOf(manager).scheduledAlarms.size)
    }

    @Test fun anAlarmTurnedOffOrDeletedIsTakenOut() {
        val (alarm, _) = alarmIn(1, 60)
        AlarmScheduler.scheduleAll(context)
        assertNotNull(manager.nextAlarmClock)
        AlarmStore.put(context, alarm.copy(enabled = false))
        AlarmScheduler.scheduleAll(context)
        assertNull(manager.nextAlarmClock)

        alarmIn(2, 60)
        AlarmScheduler.scheduleAll(context)
        assertNotNull(manager.nextAlarmClock)
        AlarmStore.delete(context, 2)
        AlarmScheduler.scheduleAll(context)
        assertNull(manager.nextAlarmClock)
    }

    @Test fun aOneTimeAlarmTurnsItselfOffWhenItRings() {
        val (alarm, _) = alarmIn(1, 60)
        AlarmScheduler.scheduleAll(context)
        assertNotNull(AlarmScheduler.onFired(context, alarm.id))
        assertFalse(AlarmStore.get(context, alarm.id)!!.enabled)
        assertNull(manager.nextAlarmClock)
        // A second, stray delivery rings nothing.
        assertNull(AlarmScheduler.onFired(context, alarm.id))
    }

    @Test fun aRepeatingAlarmIsAlreadySetForNextTimeWhileItRings() {
        val (alarm, _) = alarmIn(1, 0, Days.EVERY_DAY)
        AlarmScheduler.onFired(context, alarm.id)
        assertTrue(AlarmStore.get(context, alarm.id)!!.enabled)
        val next = manager.nextAlarmClock!!.triggerTime
        assertTrue(next > System.currentTimeMillis() + 23 * 3600_000L)
    }

    @Test fun snoozeRingsAgainAfterItsMinutesAndStopEndsIt() {
        val (alarm, _) = alarmIn(1, 0)
        AlarmScheduler.onFired(context, alarm.id)
        val now = Instant.now()
        AlarmScheduler.snooze(context, alarm.id, 10, now)
        assertEquals(now.plusSeconds(600).toEpochMilli(), manager.nextAlarmClock?.triggerTime)
        // The snoozed one-time alarm rings again although it's off for good.
        assertNotNull(AlarmScheduler.onFired(context, alarm.id))
        assertEquals(0L, AlarmStore.snoozedUntil(context, alarm.id))

        AlarmScheduler.snooze(context, alarm.id, 5, now)
        AlarmScheduler.dismiss(context, alarm.id)
        assertEquals(0L, AlarmStore.snoozedUntil(context, alarm.id))
        assertNull(manager.nextAlarmClock)
    }

    @Test fun skipNextPassesOverOneDay() {
        val (alarm, first) = alarmIn(1, 120, Days.EVERY_DAY)
        AlarmScheduler.skipNext(context, alarm)
        // A day later (give or take an hour, should the clocks change in between).
        val gap = manager.nextAlarmClock!!.triggerTime - first
        assertTrue(gap in 23 * 3600_000L..25 * 3600_000L)
    }

    @Test fun nextPicksTheEarliestIncludingSnoozes() {
        val (late, _) = alarmIn(1, 300)
        val (_, early) = alarmIn(2, 100)
        assertEquals(2, AlarmScheduler.next(context)?.first?.id)
        val snoozeAt = System.currentTimeMillis() + 5 * 60_000L
        AlarmStore.setSnooze(context, late.id, snoozeAt)
        assertEquals(late.id to snoozeAt, AlarmScheduler.next(context)?.let { it.first.id to it.second })
        assertTrue(snoozeAt < early)
    }
}
