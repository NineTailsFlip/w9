package dev.w9

import android.app.Notification
import dev.w9.alarm.Alarm
import dev.w9.ring.RingController
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerStore
import life.furrer.nine.core.util.OuterScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The ringing notification tells the outer screen which keys do what: the main key stops, the
 *  side keys follow the side-keys setting as they do on the ringing screen. */
@RunWith(RobolectricTestRunner::class)
class NotificationsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        RingController.clearForTest()
        TimerStore.put(context, TimerItem(id = 3, lengthMs = 5 * 60_000L, state = TimerItem.State.RINGING))
    }

    private fun alarm(side: Prefs.KeyAction): Notification {
        Prefs.setSideKeys(context, side)
        return Notifications.ringing(context, RingController.AlarmRing(Alarm(id = 7, hour = 7, minute = 30), 0L))
    }

    private fun timer(side: Prefs.KeyAction): Notification {
        Prefs.setSideKeys(context, side)
        return Notifications.ringing(context, RingController.TimerRing(3, 0L))
    }

    /** The titles of the main and side keys' actions, null for none. */
    private fun keys(notification: Notification): Pair<String?, String?> {
        val extras = notification.extras
        val main = extras.getInt(OuterScreen.EXTRA_MAIN_ACTION, -1)
        val side = extras.getInt(OuterScreen.EXTRA_SIDE_ACTION, -2)
        return notification.actions.getOrNull(main)?.title?.toString() to
            (if (side == -1) null else notification.actions[side].title.toString())
    }

    @Test fun alarmActionsAreSnoozeThenStop() {
        assertEquals(listOf("Snooze", "Stop"), alarm(Prefs.KeyAction.SNOOZE).actions.map { it.title.toString() })
    }

    @Test fun alarmSideKeysSnoozeByDefault() {
        assertEquals("Stop" to "Snooze", keys(alarm(Prefs.KeyAction.SNOOZE)))
    }

    @Test fun alarmSideKeysStopWhenSetTo() {
        assertEquals("Stop" to "Stop", keys(alarm(Prefs.KeyAction.DISMISS)))
    }

    @Test fun alarmSideKeysDoNothingWhenSetTo() {
        val notification = alarm(Prefs.KeyAction.NOTHING)
        assertEquals("Stop" to null, keys(notification))
        assertEquals(-1, notification.extras.getInt(OuterScreen.EXTRA_SIDE_ACTION, 0))
    }

    @Test fun timerActionsAreStopThenPlusMinute() {
        assertEquals(listOf("Stop", "+1 min"), timer(Prefs.KeyAction.SNOOZE).actions.map { it.title.toString() })
    }

    @Test fun timerSideKeysStopWhenSetToSnooze() {
        assertEquals("Stop" to "Stop", keys(timer(Prefs.KeyAction.SNOOZE)))
    }

    @Test fun timerSideKeysStopWhenSetToStop() {
        assertEquals("Stop" to "Stop", keys(timer(Prefs.KeyAction.DISMISS)))
    }

    @Test fun timerSideKeysDoNothingWhenSetTo() {
        val notification = timer(Prefs.KeyAction.NOTHING)
        assertEquals("Stop" to null, keys(notification))
        assertEquals(-1, notification.extras.getInt(OuterScreen.EXTRA_SIDE_ACTION, 0))
    }

    @Test fun theUnsetSettingIsSnooze() {
        val notification = Notifications.ringing(context, RingController.AlarmRing(Alarm(id = 7, hour = 7, minute = 30), 0L))
        assertEquals("Stop" to "Snooze", keys(notification))
    }

    @Test fun keepsItsOwnTitle() {
        val extras = alarm(Prefs.KeyAction.SNOOZE).extras
        assertNull(extras.getCharSequence(OuterScreen.EXTRA_TITLE))
        assertNotNull(extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    @Test fun nothingRingingSetsNoKeys() {
        val extras = Notifications.ringing(context, null).extras
        assertFalse(extras.containsKey(OuterScreen.EXTRA_MAIN_ACTION))
        assertFalse(extras.containsKey(OuterScreen.EXTRA_SIDE_ACTION))
    }
}
