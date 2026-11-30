package dev.w9.api

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/** Takes the AlarmClock intents ([ClockApi]) without a screen of its own: does what was asked,
 *  says so in a toast, opens the screen that shows it unless asked not to (EXTRA_SKIP_UI). */
open class ClockApiActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val result = ClockApi.handle(this, intent)
        result.message?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show() }
        result.open?.let { startActivity(it) }
        finish()
    }
}

/** The same for SHOW_ALARMS and SHOW_TIMERS, which open a screen and change nothing: any app may
 *  send them, without the SET_ALARM permission the others need. */
class ShowClockActivity : ClockApiActivity()
