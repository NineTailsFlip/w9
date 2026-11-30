package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import dev.w9.Prefs
import dev.w9.alarm.Alarm
import dev.w9.alarm.AlarmScheduler
import dev.w9.alarm.AlarmStore
import dev.w9.alarm.Days
import dev.w9.alarm.Schedule
import dev.w9.ring.RingController
import life.furrer.nine.core.settings.openNineSettings
import life.furrer.nine.core.ui.Dimens
import life.furrer.nine.core.ui.HintBar
import life.furrer.nine.core.ui.LongPressKey
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.ui.MenuSheet
import life.furrer.nine.core.ui.NineActivity
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.applyRowSelectionStyle
import life.furrer.nine.core.ui.dp
import org.json.JSONObject
import java.time.ZonedDateTime

/** A new alarm or an existing one: the time typed on the number keys, the days it repeats on
 *  (1 = Monday … 7 = Sunday on the Repeat row), its label, sound, vibration and snooze length.
 *  Back saves, as in C9's editors; the `*` menu discards or deletes. Saving turns the alarm on. */
class AlarmEditActivity : NineActivity() {

    private enum class Field { TIME, REPEAT, LABEL, SOUND, VIBRATE, SNOOZE }

    private lateinit var draft: Alarm
    private var isNew = false
    private var original: Alarm? = null
    private var selected = Field.TIME
    private val entry = TimeEntry()

    private lateinit var heading: TextView
    private lateinit var scroll: ScrollView
    private lateinit var hintBar: HintBar
    private lateinit var menuSheet: MenuSheet
    private val rowViews = mutableMapOf<Field, TextView>()
    private val starKey = LongPressKey(::openMenu) { openNineSettings() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(EXTRA_ID, -1)
        original = if (id >= 0) AlarmStore.get(this, id) else null
        isNew = original == null
        draft = savedInstanceState?.getString(STATE_DRAFT)?.let { Alarm.fromJson(JSONObject(it)) }
            ?: original
            ?: Alarm(id = AlarmStore.nextId(this), hour = 7, minute = 0, snoozeMinutes = Prefs.defaultSnooze(this))
        if (savedInstanceState == null) intent.getIntExtra(EXTRA_FIRST_DIGIT, -1).takeIf { it >= 0 }?.let { entry.type(it) }

        heading = TextView(this).apply {
            textSize = 13f
            setTextColor(Palette.GRAY_MUTED)
            setPadding(dp(Dimens.SIDE_PADDING_DP), dp(12), dp(Dimens.SIDE_PADDING_DP), dp(6))
        }
        val rowsColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (field in Field.entries) {
            val view = TextView(this).apply {
                textSize = if (field == Field.TIME) 40f else 16f
                setPadding(dp(Dimens.SIDE_PADDING_DP), dp(Dimens.ROW_VERTICAL_PADDING_DP), dp(Dimens.SIDE_PADDING_DP), dp(Dimens.ROW_VERTICAL_PADDING_DP))
            }
            rowViews[field] = view
            rowsColumn.addView(view)
        }
        scroll = ScrollView(this).apply {
            addView(rowsColumn)
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        hintBar = HintBar(this)
        menuSheet = MenuSheet(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(heading)
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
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
        commitEntry()
        outState.putString(STATE_DRAFT, draft.toJson().toString())
    }

    override fun onPause() {
        super.onPause()
        starKey.reset()
    }

    private fun render() {
        val preview = entry.result()?.let { (h, m) -> draft.copy(hour = h, minute = m) } ?: draft
        val next = Schedule.nextFire(preview.copy(skipAt = 0L), ZonedDateTime.now()).toInstant().toEpochMilli()
        heading.text = (if (isNew) "New alarm" else "Alarm") + " · rings " + Schedule.untilText(System.currentTimeMillis(), next)
        for ((field, view) in rowViews) {
            view.text = when (field) {
                Field.TIME -> if (entry.isEmpty) Format.timeOfDay(this, draft.hour, draft.minute) else entry.display()
                Field.REPEAT -> "Repeat: ${draft.days.label()}\n${draft.days.keypadLine()}"
                Field.LABEL -> "Label: ${draft.label.ifEmpty { "none" }}"
                Field.SOUND -> "Sound: ${soundName(draft.sound, draft.soundTitle)}"
                Field.VIBRATE -> "Vibrate: ${if (draft.vibrate) "on" else "off"}"
                Field.SNOOZE -> "Snooze: ${draft.snoozeMinutes} min"
            }
            view.applyRowSelectionStyle(field == selected)
        }
        rowViews[selected]?.let { row -> scroll.post { scroll.smoothScrollTo(0, (row.top - row.height).coerceAtLeast(0)) } }
        hintBar.setText(
            when (selected) {
                Field.TIME -> if (entry.isEmpty) "0-9 type the time · ‹› ±1 min · ‹ save" else "ok done · clear undo · ‹ save"
                Field.REPEAT -> "1-7 Mon-Sun · ok/‹› preset · ‹ save"
                Field.LABEL, Field.SOUND -> "ok change · ‹ save · * menu"
                Field.VIBRATE, Field.SNOOZE -> "ok/‹› change · ‹ save · * menu"
            },
        )
    }

    /** Puts what was typed into the draft, if anything. */
    private fun commitEntry() {
        entry.result()?.let { (h, m) -> draft = draft.copy(hour = h, minute = m) }
        entry.clear()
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
        if (!handles(event.keyCode)) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) onKey(event.keyCode, event.repeatCount)
        return true
    }

    private fun handles(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DEL,
        KeyEvent.KEYCODE_POUND, in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> true
        else -> false
    }

    /** One key press, for the tests too. */
    internal fun onKey(keyCode: Int, repeatCount: Int = 0) {
        val first = repeatCount == 0
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> move(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> move(1)
            KeyEvent.KEYCODE_DPAD_LEFT -> adjust(-1, repeatCount)
            KeyEvent.KEYCODE_DPAD_RIGHT -> adjust(1, repeatCount)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (first) ok()
            KeyEvent.KEYCODE_BACK -> if (first) save()
            KeyEvent.KEYCODE_DEL -> if (selected == Field.TIME) entry.backspace()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> if (first) digit(keyCode - KeyEvent.KEYCODE_0)
        }
        if (!isFinishing) render()
    }

    private fun move(direction: Int) {
        commitEntry()
        val fields = Field.entries
        selected = fields[(selected.ordinal + direction + fields.size) % fields.size]
    }

    private fun adjust(direction: Int, repeatCount: Int) {
        when (selected) {
            Field.TIME -> {
                commitEntry()
                val step = if (repeatCount > 8) 5 else 1
                val minutes = Math.floorMod(draft.minutesOfDay + direction * step, 24 * 60)
                draft = draft.copy(hour = minutes / 60, minute = minutes % 60)
            }
            Field.REPEAT -> draft = draft.copy(days = draft.days.nextPreset(direction))
            Field.VIBRATE -> draft = draft.copy(vibrate = !draft.vibrate)
            Field.SNOOZE -> draft = draft.copy(snoozeMinutes = cycle(Alarm.SNOOZE_CHOICES, draft.snoozeMinutes, direction))
            Field.LABEL, Field.SOUND -> {}
        }
    }

    private fun ok() {
        when (selected) {
            Field.TIME -> commitEntry()
            Field.REPEAT -> draft = draft.copy(days = draft.days.nextPreset(1))
            Field.LABEL -> startActivityForResult(LabelActivity.intent(this, "Label", draft.label), REQUEST_LABEL)
            Field.SOUND -> startActivityForResult(SoundPickerActivity.intent(this, draft.sound), REQUEST_SOUND)
            Field.VIBRATE, Field.SNOOZE -> adjust(1, 0)
        }
    }

    private fun digit(digit: Int) {
        when (selected) {
            Field.TIME -> {
                entry.type(digit)
                if (entry.isComplete) commitEntry()
            }
            Field.REPEAT -> Days.dayForDigit(digit)?.let { draft = draft.copy(days = draft.days.toggle(it)) }
            else -> {}
        }
    }

    private fun openMenu() {
        commitEntry()
        render()
        val items = mutableListOf(
            MenuItem("Save") { save() },
            MenuItem(if (isNew) "Don't add it" else "Discard the changes") { finish() },
        )
        original?.let { alarm ->
            items += MenuItem("Delete") {
                menuSheet.confirm("Delete the alarm at ${Format.timeOfDay(this, alarm.hour, alarm.minute)}?", "Delete") {
                    if (RingController.isRinging(alarm.id)) RingController.dismissAlarm(this, alarm.id)
                    AlarmStore.delete(this, alarm.id)
                    AlarmScheduler.scheduleAll(this)
                    finish()
                }
            }
        }
        items += MenuItem("Settings") { openNineSettings() }
        menuSheet.show(items)
    }

    /** Saves and leaves. A changed time or new days start afresh: no snooze, no skip. */
    internal fun save() {
        commitEntry()
        val before = original
        val retimed = before == null || before.hour != draft.hour || before.minute != draft.minute || before.days != draft.days
        val saved = draft.copy(enabled = true, skipAt = if (retimed) 0L else draft.skipAt)
        AlarmStore.put(this, saved)
        if (retimed) AlarmStore.clearSnooze(this, saved.id)
        AlarmScheduler.scheduleAll(this)
        AlarmScheduler.inText(this, saved)?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            REQUEST_LABEL -> draft = draft.copy(label = data.getStringExtra(LabelActivity.EXTRA_TEXT).orEmpty().trim())
            REQUEST_SOUND -> draft = draft.copy(
                sound = data.getStringExtra(SoundPickerActivity.EXTRA_SOUND),
                soundTitle = data.getStringExtra(SoundPickerActivity.EXTRA_TITLE).orEmpty(),
            )
        }
        render()
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_FIRST_DIGIT = "first_digit"
        private const val STATE_DRAFT = "draft"
        private const val REQUEST_LABEL = 1
        private const val REQUEST_SOUND = 2

        fun newIntent(context: Context, firstDigit: Int = -1): Intent =
            Intent(context, AlarmEditActivity::class.java).putExtra(EXTRA_FIRST_DIGIT, firstDigit)

        fun editIntent(context: Context, id: Int): Intent =
            Intent(context, AlarmEditActivity::class.java).putExtra(EXTRA_ID, id)

        fun <T> cycle(choices: List<T>, current: T, direction: Int): T {
            val index = choices.indexOf(current)
            if (index < 0) return choices.first()
            return choices[(index + direction + choices.size) % choices.size]
        }

        fun soundName(sound: String?, title: String): String = when (sound) {
            null -> "default"
            Alarm.SILENT -> "silent"
            else -> title.ifEmpty { "chosen sound" }
        }
    }
}

