package dev.w9.ui

import android.content.Context
import android.content.Intent
import dev.w9.ring.RingController
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerScheduler
import dev.w9.timer.TimerStore
import life.furrer.nine.core.ui.MenuItem

/** The timers, several at once. OK starts or pauses one (stops a ringing one), `#` resets it,
 *  Clear deletes it, typing a length starts a new one. */
class TimersActivity : ListScreen() {

    override val screenTitle = "Timers"
    override val tickMs = 250L

    override fun listen(listener: () -> Unit) = TimerStore.addListener(listener)
    override fun unlisten(listener: () -> Unit) = TimerStore.removeListener(listener)

    override fun buildRows(): List<Row> {
        val now = TimerStore.nowElapsed()
        return listOf(Row("New timer", "or type its length", key = NEW)) + TimerStore.timers(this).map { timer ->
            val state = when (timer.state) {
                TimerItem.State.RUNNING -> "running"
                TimerItem.State.PAUSED -> "paused"
                TimerItem.State.RINGING -> "time's up"
                TimerItem.State.IDLE -> "ready"
            }
            Row(
                title = Format.countdown(timer.remaining(now)),
                detail = listOf(state, Format.lengthWords(timer.lengthMs), timer.label).filter { it.isNotEmpty() }.joinToString(" · "),
                key = timer.id,
                dim = timer.state == TimerItem.State.IDLE || timer.state == TimerItem.State.PAUSED,
                big = true,
            )
        }
    }

    private fun timerOf(row: Row?): TimerItem? = (row?.key as? Int)?.let { TimerStore.timer(this, it) }

    override fun hint(row: Row?): String {
        val timer = timerOf(row) ?: return "ok new · 0-9 type a length · * menu"
        return when (timer.state) {
            TimerItem.State.RUNNING -> "ok pause · # reset · clear delete"
            TimerItem.State.RINGING -> "ok stop · clear delete"
            else -> "ok start · # reset · clear delete"
        }
    }

    override fun onOpen(row: Row) {
        val timer = timerOf(row)
        when {
            timer == null -> startActivity(TimerNewActivity.intent(this))
            timer.state == TimerItem.State.RINGING -> RingController.stopTimer(this, timer.id)
            else -> TimerScheduler.startOrPause(this, timer.id)
        }
    }

    override fun onDigit(digit: Int, row: Row?) {
        startActivity(TimerNewActivity.intent(this, firstDigit = digit))
    }

    override fun onHash(row: Row?) {
        val timer = timerOf(row) ?: return
        if (timer.state == TimerItem.State.RINGING) RingController.stopTimer(this, timer.id) else TimerScheduler.reset(this, timer.id)
    }

    override fun onClear(row: Row?) {
        timerOf(row)?.let { confirmDelete(it) }
    }

    override fun menuItems(row: Row?): List<MenuItem> {
        val items = mutableListOf(MenuItem("New timer") { startActivity(TimerNewActivity.intent(this)) })
        val timer = timerOf(row) ?: return items
        items += when (timer.state) {
            TimerItem.State.RUNNING -> MenuItem("Pause") { TimerScheduler.startOrPause(this, timer.id) }
            TimerItem.State.RINGING -> MenuItem("Stop") { RingController.stopTimer(this, timer.id) }
            else -> MenuItem("Start") { TimerScheduler.startOrPause(this, timer.id) }
        }
        items += MenuItem("+1 minute") {
            if (timer.state == TimerItem.State.RINGING) RingController.timerPlusMinute(this, timer.id) else TimerScheduler.plusMinute(this, timer.id)
        }
        if (timer.state != TimerItem.State.IDLE) items += MenuItem("Reset") { onHash(row) }
        items += MenuItem("Label") { startActivityForResult(LabelActivity.intent(this, "Timer label", timer.label), REQUEST_LABEL + timer.id) }
        items += MenuItem("Delete") { confirmDelete(timer) }
        return items
    }

    private fun confirmDelete(timer: TimerItem) {
        menuSheet.confirm("Delete the ${Format.lengthWords(timer.lengthMs)} timer?", "Delete") {
            if (timer.state == TimerItem.State.RINGING) RingController.stopTimer(this, timer.id)
            TimerScheduler.delete(this, timer.id)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || requestCode < REQUEST_LABEL) return
        val label = data?.getStringExtra(LabelActivity.EXTRA_TEXT) ?: return
        TimerStore.update(this, requestCode - REQUEST_LABEL) { it.copy(label = label) }
        TimerScheduler.sync(this)
    }

    companion object {
        private const val NEW = "new"
        private const val REQUEST_LABEL = 1000

        fun intent(context: Context): Intent =
            Intent(context, TimersActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
