package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.w9.timer.TimerScheduler
import dev.w9.timer.TimerStore
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.dp

/** The stopwatch, to a tenth of a second, and its laps, newest first. OK starts and pauses, `#`
 *  takes a lap, Clear resets (asking first). It keeps running with the screen closed; a
 *  notification shows it. */
class StopwatchActivity : ListScreen() {

    private lateinit var time: TextView
    private lateinit var state: TextView

    override val screenTitle = "Stopwatch"
    override val tickMs = 100L

    override fun listen(listener: () -> Unit) = TimerStore.addListener(listener)
    override fun unlisten(listener: () -> Unit) = TimerStore.removeListener(listener)

    override fun createHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(18), 0, dp(10))
        time = TextView(context).apply {
            textSize = 44f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.WHITE)
        }
        state = TextView(context).apply {
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.GRAY_MUTED)
        }
        addView(time)
        addView(state)
    }

    override fun buildRows(): List<Row> {
        val stopwatch = TimerStore.stopwatch(this)
        time.text = Format.stopwatch(stopwatch.elapsed(TimerStore.nowElapsed()))
        state.text = when {
            stopwatch.running -> "running"
            stopwatch.isReset -> "stopwatch"
            else -> "paused"
        }
        return stopwatch.lapRows().map { (number, length, total) ->
            Row("Lap $number   ${Format.stopwatch(length)}", Format.stopwatch(total), key = number)
        }
    }

    override fun hint(row: Row?): String {
        val stopwatch = TimerStore.stopwatch(this)
        return when {
            stopwatch.running -> "ok pause · # lap"
            stopwatch.isReset -> "ok start"
            else -> "ok go on · clear reset"
        }
    }

    override fun onOk(row: Row?) = TimerScheduler.stopwatchStartOrPause(this)

    override fun onHash(row: Row?) = TimerScheduler.stopwatchLap(this)

    override fun onClear(row: Row?) {
        val stopwatch = TimerStore.stopwatch(this)
        if (stopwatch.isReset) return
        if (stopwatch.running) TimerScheduler.stopwatchStartOrPause(this)
        menuSheet.confirm("Reset the stopwatch${if (stopwatch.laps.isEmpty()) "" else " and its ${stopwatch.laps.size} laps"}?", "Reset") {
            TimerScheduler.stopwatchReset(this)
        }
    }

    override fun menuItems(row: Row?): List<MenuItem> {
        val stopwatch = TimerStore.stopwatch(this)
        return listOfNotNull(
            MenuItem(if (stopwatch.running) "Pause" else if (stopwatch.isReset) "Start" else "Go on") { onOk(row) },
            if (stopwatch.running) MenuItem("Lap") { onHash(row) } else null,
            if (!stopwatch.isReset) MenuItem("Reset") { onClear(row) } else null,
        )
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, StopwatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
