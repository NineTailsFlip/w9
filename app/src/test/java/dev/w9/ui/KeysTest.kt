package dev.w9.ui

import android.view.KeyEvent
import dev.w9.alarm.AlarmStore
import dev.w9.alarm.Days
import dev.w9.ring.RingActivity
import dev.w9.ring.RingController
import dev.w9.timer.TimerStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek

/** The screens' keys: typing an alarm's time and days, the list's shortcuts, the ringing
 *  screen's stop and snooze. */
@RunWith(RobolectricTestRunner::class)
class KeysTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        RingController.clearForTest()
    }

    private fun press(activity: android.app.Activity, keyCode: Int) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun digits(activity: android.app.Activity, text: String) {
        text.forEach { press(activity, KeyEvent.KEYCODE_0 + it.digitToInt()) }
    }

    @Test fun typeATimeAndDaysThenBackSaves() {
        val editor = Robolectric.buildActivity(AlarmEditActivity::class.java, AlarmEditActivity.newIntent(context)).setup().get()
        digits(editor, "0645")
        press(editor, KeyEvent.KEYCODE_DPAD_DOWN) // Repeat
        digits(editor, "135") // Monday, Wednesday, Friday
        press(editor, KeyEvent.KEYCODE_BACK)
        assertTrue(editor.isFinishing)
        val alarm = AlarmStore.all(context).single()
        assertEquals(6, alarm.hour)
        assertEquals(45, alarm.minute)
        assertEquals(Days.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), alarm.days)
        assertTrue(alarm.enabled)
    }

    @Test fun aDigitOnTheListStartsANewAlarmWithIt() {
        val list = Robolectric.buildActivity(AlarmsActivity::class.java).setup().get()
        press(list, KeyEvent.KEYCODE_7)
        val started = shadowOf(list).nextStartedActivity
        assertEquals(AlarmEditActivity::class.java.name, started.component?.className)
        val editor = Robolectric.buildActivity(AlarmEditActivity::class.java, started).setup().get()
        digits(editor, "30")
        press(editor, KeyEvent.KEYCODE_ENTER)
        press(editor, KeyEvent.KEYCODE_BACK)
        val alarm = AlarmStore.all(context).single()
        assertEquals(7 to 30, alarm.hour to alarm.minute)
    }

    @Test fun leftAndRightMoveTheTimeByAMinute() {
        val editor = Robolectric.buildActivity(AlarmEditActivity::class.java, AlarmEditActivity.newIntent(context)).setup().get()
        press(editor, KeyEvent.KEYCODE_DPAD_LEFT)
        press(editor, KeyEvent.KEYCODE_BACK)
        assertEquals(6 to 59, AlarmStore.all(context).single().let { it.hour to it.minute })
    }

    @Test fun hashTurnsAnAlarmOffAndClearDeletesAfterAsking() {
        AlarmStore.put(context, dev.w9.alarm.Alarm(1, 8, 0))
        val list = Robolectric.buildActivity(AlarmsActivity::class.java).setup().get()
        press(list, KeyEvent.KEYCODE_DPAD_DOWN) // past "New alarm"
        press(list, KeyEvent.KEYCODE_POUND)
        assertFalse(AlarmStore.get(context, 1)!!.enabled)
        press(list, KeyEvent.KEYCODE_DEL)
        assertEquals(1, AlarmStore.all(context).size) // asked, not done
        press(list, KeyEvent.KEYCODE_1) // "1 Delete" on the numbered sheet
        assertTrue(AlarmStore.all(context).isEmpty())
    }

    @Test fun okStopsTheRingingAlarm() {
        val alarm = dev.w9.alarm.Alarm(1, 8, 0, Days.EVERY_DAY)
        AlarmStore.put(context, alarm)
        RingController.ringAlarm(context, alarm)
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        press(screen, KeyEvent.KEYCODE_ENTER)
        assertFalse(RingController.isRinging())
        assertEquals(0L, AlarmStore.snoozedUntil(context, 1))
        assertTrue(screen.isFinishing)
    }

    @Test fun backAndTheRedKeySnooze() {
        for (key in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ENDCALL, KeyEvent.KEYCODE_VOLUME_UP)) {
            val alarm = dev.w9.alarm.Alarm(1, 8, 0, snoozeMinutes = 5)
            AlarmStore.put(context, alarm)
            AlarmStore.clearSnooze(context, 1)
            RingController.ringAlarm(context, alarm)
            val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
            val before = System.currentTimeMillis()
            press(screen, key)
            assertFalse(RingController.isRinging())
            val until = AlarmStore.snoozedUntil(context, 1)
            assertTrue("key $key", until >= before + 5 * 60_000L && until < before + 5 * 60_000L + 5_000L)
        }
    }

    @Test fun aDigitDoesNothingToTheRingingAlarm() {
        val alarm = dev.w9.alarm.Alarm(1, 8, 0)
        AlarmStore.put(context, alarm)
        RingController.ringAlarm(context, alarm)
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        press(screen, KeyEvent.KEYCODE_5)
        press(screen, KeyEvent.KEYCODE_DPAD_UP)
        assertTrue(RingController.isRinging(1))
    }

    @Test fun withoutNotificationsHomeAsksFirst() {
        shadowOf(context).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val home = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        press(home, KeyEvent.KEYCODE_1)
        assertEquals(null, shadowOf(home).nextStartedActivity)
        press(home, KeyEvent.KEYCODE_ENTER)
        assertEquals(
            listOf(android.Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(home).lastRequestedPermission?.requestedPermissions?.toList(),
        )
    }

    @Test fun typingALengthStartsATimer() {
        val entry = Robolectric.buildActivity(TimerNewActivity::class.java, TimerNewActivity.intent(context)).setup().get()
        digits(entry, "130")
        press(entry, KeyEvent.KEYCODE_ENTER)
        assertTrue(entry.isFinishing)
        assertEquals(90_000L, TimerStore.timers(context).single().lengthMs)
    }

    @Test fun homeDigitsOpenTheParts() {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val home = Robolectric.buildActivity(HomeActivity::class.java).setup().get()
        val expected = listOf(AlarmsActivity::class.java, TimersActivity::class.java, StopwatchActivity::class.java, WorldClockActivity::class.java)
        expected.forEachIndexed { index, activity ->
            press(home, KeyEvent.KEYCODE_1 + index)
            assertEquals(activity.name, shadowOf(home).nextStartedActivity.component?.className)
        }
    }
}
