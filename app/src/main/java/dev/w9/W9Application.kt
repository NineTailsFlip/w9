package dev.w9

import android.app.Application
import io.github.ninetailsflip.update.Updates
import life.furrer.nine.core.KeyHelp
import life.furrer.nine.core.Nine
import life.furrer.nine.core.NineApp
import life.furrer.nine.core.NineSurface

class W9Application : Application() {
    override fun onCreate() {
        super.onCreate()
        Nine.init(w9App)
        Updates.init(this, "NineTailsFlip/w9")
        Notifications.createChannels(this)
    }
}

private val w9App = NineApp(
    id = "w9",
    name = "W9",
    tagline = "The clock on 9 keys",
    settingsActivity = SettingsActivity::class.java,
    websiteUrl = "https://github.com/NineTailsFlip/w9",
    sourceUrl = "https://github.com/NineTailsFlip/w9",
    trackerUrl = "https://github.com/NineTailsFlip/w9/issues",
    surfaces = listOf(
        NineSurface(
            id = "",
            name = "Clock",
            introText = """
                W9 is the clock of the Nine apps: alarms, timers, a stopwatch and a world clock,
                for a keypad phone with no touchscreen.

                The first screen shows the time and the next alarm; 1 to 4 open the alarms, the
                timers, the stopwatch and the world clock.

                Alarms: type a time on the number keys to add one ("7" "3" "0" is 07:30). In the
                editor, 1 to 7 on the Repeat row choose Monday to Sunday. "#" turns an alarm on or
                off, Clear deletes it.

                When an alarm rings, over the lock screen too: OK or the green key stops it; Back,
                the red key, the left soft key, the side keys or closing the lid snooze it.
                Settings → Alarms changes what the side keys and the lid do.

                Timers: type a length ("5" "0" "0" is 5:00) and OK starts it; several can run at
                once. The stopwatch takes laps with "#".
            """.trimIndent(),
            keyMap = listOf(
                KeyHelp("— Clock —", ""),
                KeyHelp("1–4", "Alarms, timers, stopwatch, world clock."),
                KeyHelp("*", "Open the menu: new alarm, new timer, settings."),
                KeyHelp("Hold *", "Open Settings."),
                KeyHelp("— Alarms —", ""),
                KeyHelp("0–9", "Type a time: a new alarm at it."),
                KeyHelp("OK", "Edit the alarm."),
                KeyHelp("#", "Turn it on or off."),
                KeyHelp("Clear", "Delete it."),
                KeyHelp("— Alarm editor —", ""),
                KeyHelp("0–9", "Type the time; on Repeat, 1–7 choose Monday–Sunday."),
                KeyHelp("Left / Right", "One minute earlier/later; the next choice."),
                KeyHelp("OK", "Change the row."),
                KeyHelp("Back", "Save."),
                KeyHelp("— Ringing —", ""),
                KeyHelp("OK / green", "Stop."),
                KeyHelp("Back / red / left soft key", "Snooze an alarm, stop a timer."),
                KeyHelp("Side keys, closing the lid", "Snooze (Settings → Alarms)."),
                KeyHelp("#", "A ringing timer: one more minute."),
                KeyHelp("— Timers —", ""),
                KeyHelp("0–9", "Type a length: a new timer."),
                KeyHelp("OK", "Start, pause, stop."),
                KeyHelp("#", "Reset."),
                KeyHelp("Clear", "Delete."),
                KeyHelp("— Stopwatch —", ""),
                KeyHelp("OK", "Start, pause."),
                KeyHelp("#", "Lap."),
                KeyHelp("Clear", "Reset."),
                KeyHelp("— World clock —", ""),
                KeyHelp("OK", "Add a city (type its name)."),
                KeyHelp("Clear", "Remove the city."),
            ),
        ),
    ),
)
