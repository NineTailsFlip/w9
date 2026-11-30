package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.autofill.AutofillManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import life.furrer.nine.core.ui.Dimens
import life.furrer.nine.core.ui.HintBar
import life.furrer.nine.core.ui.NineActivity
import life.furrer.nine.core.ui.Palette
import life.furrer.nine.core.ui.dp

/** One line of text — an alarm's or a timer's label — typed with the phone's keyboard (K9). OK
 *  keeps it, Back leaves it as it was. As C9's name entry: the field is kept out of Autofill, and
 *  OK and Back are taken before the field can swallow them. */
class LabelActivity : NineActivity() {

    private lateinit var editText: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val heading = TextView(this).apply {
            text = intent.getStringExtra(EXTRA_TITLE) ?: "Label"
            textSize = 13f
            setTextColor(Palette.GRAY_MUTED)
            setPadding(dp(Dimens.SIDE_PADDING_DP), dp(16), dp(Dimens.SIDE_PADDING_DP), dp(6))
        }
        editText = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine()
            textSize = 18f
            setTextColor(Color.WHITE)
            hint = "Label"
            setHintTextColor(Palette.GRAY_FAINT)
            setPadding(dp(Dimens.SIDE_PADDING_DP), dp(6), dp(Dimens.SIDE_PADDING_DP), dp(6))
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            setText(savedInstanceState?.getString(STATE_TEXT) ?: intent.getStringExtra(EXTRA_TEXT).orEmpty())
            setSelection(text.length)
        }
        val hintBar = HintBar(this).apply { setText("ok keep · clear delete · ‹ cancel") }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Palette.BLACK)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                addView(heading)
                addView(editText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(View(this@LabelActivity), LinearLayout.LayoutParams(0, 0, 1f))
                addView(hintBar)
            },
        )
        editText.requestFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TEXT, editText.text.toString())
    }

    override fun onDestroy() {
        super.onDestroy()
        getSystemService(AutofillManager::class.java)?.cancel()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    getSystemService(AutofillManager::class.java)?.cancel()
                    setResult(RESULT_OK, Intent().putExtra(EXTRA_TEXT, editText.text.toString().trim()))
                    finish()
                }
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    getSystemService(AutofillManager::class.java)?.cancel()
                    finish()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_TEXT = "text"
        private const val EXTRA_TITLE = "title"
        private const val STATE_TEXT = "text"

        fun intent(context: Context, title: String, text: String): Intent =
            Intent(context, LabelActivity::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
    }
}
