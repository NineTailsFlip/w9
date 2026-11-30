package dev.w9.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.w9.alarm.AlarmScheduler
import dev.w9.alarm.AlarmStore
import dev.w9.alarm.Schedule
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerStore
import dev.w9.world.WorldClocks
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.PermissionScreen
import life.furrer.nine.core.ui.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** The launcher entry: the time, big, the date and the next alarm; under them Alarms, Timers,
 *  Stopwatch and World clock, each with how it stands (1–4 open them). */
class HomeActivity : ListScreen() {

    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var next: TextView
    private lateinit var permission: PermissionScreen

    override val screenTitle = "Clock"
    override val tickMs = 1_000L

    override fun listen(listener: () -> Unit) {
        AlarmStore.addListener(listener)
        TimerStore.addListener(listener)
    }

    override fun unlisten(listener: () -> Unit) {
        AlarmStore.removeListener(listener)
        TimerStore.removeListener(listener)
    }

    override fun createHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(14), 0, dp(10))
        clock = TextView(context).apply {
            textSize = 56f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.WHITE)
        }
        date = TextView(context).apply {
            textSize = 14f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.GRAY_DIM)
        }
        next = TextView(context).apply {
            textSize = 14f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.GRAY_DIM)
            setPadding(0, dp(4), 0, 0)
        }
        addView(clock)
        addView(date)
        addView(next)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permission = PermissionScreen(this).apply {
            onGrant = { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS) }
            onLeave = { finish() }
        }
        root.addView(permission, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            permission.hide()
        } else {
            permission.show(
                "Clock rings through a notification: it is what puts the alarm over the lock screen and " +
                    "turns the screen on. Allow notifications, or the alarms and timers can't ring.",
            )
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (permission.interceptKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun buildRows(): List<Row> {
        val now = ZonedDateTime.now()
        val time = LocalTime.now()
        clock.text = Format.timeOfDay(this, time.hour, time.minute)
        date.text = Format.longDate(LocalDate.now())
        val upcoming = AlarmScheduler.next(this, now)
        next.text = upcoming?.let { (_, at) ->
            val when_ = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
            "⏰ " + Format.dayFrom(now, when_) + " " + Format.timeOfDay(this, at) + " · " + Schedule.untilText(System.currentTimeMillis(), at)
        } ?: "No alarm set"

        val alarms = AlarmStore.all(this)
        val on = alarms.count { it.enabled || AlarmStore.snoozedUntil(this, it.id) > 0L }
        val timers = TimerStore.timers(this)
        val nowElapsed = TimerStore.nowElapsed()
        val active = timers.filter { it.state == TimerItem.State.RUNNING || it.state == TimerItem.State.RINGING }
            .sortedBy { it.remaining(nowElapsed) }
        val stopwatch = TimerStore.stopwatch(this)
        val cities = WorldClocks.all(this)
        return listOf(
            Row("1 Alarms", if (alarms.isEmpty()) "none" else "$on of ${alarms.size} on", key = 1),
            Row(
                "2 Timers",
                when {
                    active.isNotEmpty() -> Format.countdown(active.first().remaining(nowElapsed)) + if (active.size > 1) " · ${active.size} running" else " left"
                    timers.isEmpty() -> "none"
                    else -> "${timers.size} ready"
                },
                key = 2,
            ),
            Row(
                "3 Stopwatch",
                when {
                    stopwatch.running -> Format.stopwatch(stopwatch.elapsed(nowElapsed)).substringBefore('.') + " running"
                    stopwatch.isReset -> "—"
                    else -> Format.stopwatch(stopwatch.elapsed(nowElapsed)) + " paused"
                },
                key = 3,
            ),
            Row(
                "4 World clock",
                if (cities.isEmpty()) "add a city" else cities.take(2).joinToString(" · ") { it.name + " " + WorldClockActivity.time(this, it, now) },
                key = 4,
            ),
        )
    }

    override fun hint(row: Row?): String = "1-4 or ok open · * menu"

    override fun onOpen(row: Row) = open(row.key as Int)

    override fun onDigit(digit: Int, row: Row?) {
        if (digit in 1..4) open(digit)
    }

    private fun open(section: Int) {
        startActivity(
            when (section) {
                1 -> Intent(this, AlarmsActivity::class.java)
                2 -> Intent(this, TimersActivity::class.java)
                3 -> Intent(this, StopwatchActivity::class.java)
                else -> Intent(this, WorldClockActivity::class.java)
            },
        )
    }

    override fun menuItems(row: Row?): List<MenuItem> = listOf(
        MenuItem("New alarm") { startActivity(AlarmEditActivity.newIntent(this)) },
        MenuItem("New timer") { startActivity(TimerNewActivity.intent(this)) },
    )

    companion object {
        private const val REQUEST_NOTIFICATIONS = 1

        fun intent(context: Context): Intent = Intent(context, HomeActivity::class.java)
    }
}
