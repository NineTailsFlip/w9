package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.w9.timer.TimerItem
import dev.w9.timer.TimerScheduler
import life.furrer.nine.core.ui.HintBar
import life.furrer.nine.core.ui.LongPressKey
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.ui.MenuSheet
import life.furrer.nine.core.ui.NineActivity
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.dp
import life.furrer.nine.core.settings.openNineSettings

/** A new timer: its length typed on the number keys, pushed in from the right ("5" "0" "0" is
 *  5:00, see [DurationEntry]); OK starts it. */
class TimerNewActivity : NineActivity() {

    private val entry = DurationEntry()
    private var label = ""
    private lateinit var lengthView: TextView
    private lateinit var labelView: TextView
    private lateinit var hintBar: HintBar
    private lateinit var menuSheet: MenuSheet
    private val starKey = LongPressKey(::openMenu) { openNineSettings() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getString(STATE_DIGITS)?.forEach { entry.type(it.digitToInt()) }
        label = savedInstanceState?.getString(STATE_LABEL).orEmpty()
        if (savedInstanceState == null) intent.getIntExtra(EXTRA_FIRST_DIGIT, -1).takeIf { it >= 0 }?.let { entry.type(it) }

        val heading = TextView(this).apply {
            text = "New timer"
            textSize = 13f
            setTextColor(Palette.GRAY_MUTED)
            setPadding(dp(16), dp(12), dp(16), dp(6))
        }
        lengthView = TextView(this).apply {
            textSize = 44f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.WHITE)
        }
        val units = TextView(this).apply {
            text = "h      min      s"
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.GRAY_MUTED)
        }
        labelView = TextView(this).apply {
            textSize = 15f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(Palette.GRAY_DIM)
            setPadding(dp(16), dp(10), dp(16), 0)
        }
        hintBar = HintBar(this)
        menuSheet = MenuSheet(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(heading)
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(lengthView)
            addView(units)
            addView(labelView)
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1.3f))
            addView(hintBar)
        }
        setContentView(
            FrameLayout(this).apply {
                setBackgroundColor(Palette.BLACK)
                addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(menuSheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            },
        )
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DIGITS, entry.digits)
        outState.putString(STATE_LABEL, label)
    }

    override fun onPause() {
        super.onPause()
        starKey.reset()
    }

    private fun render() {
        lengthView.text = entry.display()
        labelView.text = label
        hintBar.setText(if (entry.isEmpty) "0-9 type the length · ‹ cancel" else "ok start · clear undo · ‹ cancel")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (menuSheet.interceptKeyEvent(event)) return true
        if (event.keyCode == KeyEvent.KEYCODE_STAR) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> starKey.onDown(event.repeatCount)
                KeyEvent.ACTION_UP -> starKey.onUp()
            }
            return true
        }
        val handled = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL,
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> true
            else -> false
        }
        if (!handled) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (event.repeatCount == 0) start()
                KeyEvent.KEYCODE_BACK -> if (event.repeatCount == 0) finish()
                KeyEvent.KEYCODE_DEL -> entry.backspace()
                else -> if (event.repeatCount == 0) entry.type(event.keyCode - KeyEvent.KEYCODE_0)
            }
            if (!isFinishing) render()
        }
        return true
    }

    private fun start() {
        if (entry.millis() < 1000L) return
        TimerScheduler.create(this, entry.millis().coerceAtMost(TimerItem.MAX_LENGTH_MS), label, start = true)
        finish()
    }

    private fun openMenu() {
        menuSheet.show(
            listOf(
                MenuItem("Start", enabled = !entry.isEmpty) { start() },
                MenuItem("Label") { startActivityForResult(LabelActivity.intent(this, "Timer label", label), REQUEST_LABEL) },
                MenuItem("Cancel") { finish() },
                MenuItem("Settings") { openNineSettings() },
            ),
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_LABEL && resultCode == RESULT_OK) label = data?.getStringExtra(LabelActivity.EXTRA_TEXT).orEmpty()
        render()
    }

    companion object {
        private const val EXTRA_FIRST_DIGIT = "first_digit"
        private const val STATE_DIGITS = "digits"
        private const val STATE_LABEL = "label"
        private const val REQUEST_LABEL = 1

        fun intent(context: Context, firstDigit: Int = -1): Intent =
            Intent(context, TimerNewActivity::class.java).putExtra(EXTRA_FIRST_DIGIT, firstDigit)
    }
}
