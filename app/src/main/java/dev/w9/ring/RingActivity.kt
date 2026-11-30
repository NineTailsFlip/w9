package dev.w9.ring

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dev.w9.Prefs
import dev.w9.timer.TimerStore
import dev.w9.ui.Format
import life.furrer.nine.core.ui.HintBar
import life.furrer.nine.core.ui.NineActivity
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.dp
import java.time.LocalTime

/** The ringing screen, over the lock screen and turning the screen on: the time, what rings, and
 *  which keys stop or snooze it (see [RingKeys]). It closes itself when nothing rings any more. */
class RingActivity : NineActivity() {

    private lateinit var kind: TextView
    private lateinit var clock: TextView
    private lateinit var label: TextView
    private lateinit var detail: TextView
    private lateinit var hintBar: HintBar
    private val handler = Handler(Looper.getMainLooper())
    private val listener: () -> Unit = { render() }

    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        kind = text(16f, Palette.GRAY_DIM)
        clock = text(64f, Palette.WHITE)
        label = text(22f, Palette.WHITE)
        detail = text(15f, Palette.GRAY_DIM)
        hintBar = HintBar(this)
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Palette.BLACK)
                addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
                addView(kind)
                addView(clock)
                addView(label)
                addView(detail)
                addView(View(context), LinearLayout.LayoutParams(0, 0, 1.4f))
                addView(hintBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            },
        )
    }

    private fun text(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(16), dp(4), dp(16), dp(4))
    }

    override fun onResume() {
        super.onResume()
        RingController.activityVisible = true
        RingController.addListener(listener)
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        RingController.activityVisible = false
        RingController.activityHiddenAt = SystemClock.elapsedRealtime()
        RingController.removeListener(listener)
        handler.removeCallbacks(tick)
    }

    private fun render() {
        val item = RingController.top
        if (item == null) {
            finish()
            return
        }
        val now = LocalTime.now()
        val more = RingController.current.size - 1
        val also = if (more > 0) " · $more more" else ""
        when (item) {
            is RingController.AlarmRing -> {
                kind.text = "Alarm$also"
                clock.text = Format.timeOfDay(this, now.hour, now.minute)
                label.text = item.alarm.label
                label.visibility = if (item.alarm.label.isEmpty()) View.GONE else View.VISIBLE
                detail.text = "Snooze ${item.alarm.snoozeMinutes} min"
                val side = Prefs.sideKeys(this).label
                hintBar.setText("ok stop · ‹ snooze · side keys $side")
            }
            is RingController.TimerRing -> {
                val timer = TimerStore.timer(this, item.timerId)
                kind.text = "Timer$also"
                clock.text = timer?.let { Format.countdown(it.remaining(SystemClock.elapsedRealtime())) } ?: ""
                label.text = timer?.label?.ifEmpty { null } ?: (timer?.let { Format.lengthWords(it.lengthMs) } ?: "")
                label.visibility = View.VISIBLE
                detail.text = "Time's up"
                hintBar.setText("ok stop · # +1 min")
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val item = RingController.top ?: return super.dispatchKeyEvent(event)
        val action = RingKeys.action(event.keyCode, item is RingController.TimerRing, Prefs.sideKeys(this))
            ?: return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) RingController.act(this, item, action)
        return true
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, RingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
