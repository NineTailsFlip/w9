package dev.w9.timer

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import dev.w9.alarm.AlarmStore
import org.json.JSONArray
import org.json.JSONObject

/** The timers and the stopwatch, in the state file (not in backups: a running timer belongs to
 *  this phone). Changes go through here; [dev.w9.timer.TimerScheduler] keeps AlarmManager and the
 *  notifications in step. */
// commit(), as AlarmStore: written from receivers that may be the last thing the process does.
@SuppressLint("ApplySharedPref")
object TimerStore {
    private const val KEY_TIMERS = "timers"
    private const val KEY_STOPWATCH = "stopwatch"

    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(listener: () -> Unit) { listeners += listener }
    fun removeListener(listener: () -> Unit) { listeners -= listener }
    private fun notifyChanged() { listeners.toList().forEach { it() } }

    private fun prefs(context: Context) = AlarmStore.state(context)

    fun timers(context: Context): List<TimerItem> {
        val raw = prefs(context).getString(KEY_TIMERS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { runCatching { TimerItem.fromJson(array.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun timer(context: Context, id: Int): TimerItem? = timers(context).firstOrNull { it.id == id }

    fun nextId(context: Context): Int = (timers(context).maxOfOrNull { it.id } ?: 0) + 1

    /** Adds [timer] at the end, or replaces the one with its id in place. */
    fun put(context: Context, timer: TimerItem) {
        val list = timers(context).toMutableList()
        val index = list.indexOfFirst { it.id == timer.id }
        if (index >= 0) list[index] = timer else list += timer
        writeTimers(context, list)
    }

    fun update(context: Context, id: Int, change: (TimerItem) -> TimerItem): TimerItem? {
        val timer = timer(context, id) ?: return null
        val changed = change(timer)
        put(context, changed)
        return changed
    }

    fun delete(context: Context, id: Int) {
        writeTimers(context, timers(context).filter { it.id != id })
    }

    fun writeTimers(context: Context, timers: List<TimerItem>) {
        val array = JSONArray()
        timers.forEach { array.put(it.toJson()) }
        prefs(context).edit().putString(KEY_TIMERS, array.toString()).commit()
        notifyChanged()
    }

    fun stopwatch(context: Context): Stopwatch {
        val raw = prefs(context).getString(KEY_STOPWATCH, null) ?: return Stopwatch()
        return runCatching { Stopwatch.fromJson(JSONObject(raw)) }.getOrDefault(Stopwatch())
    }

    fun setStopwatch(context: Context, stopwatch: Stopwatch) {
        prefs(context).edit().putString(KEY_STOPWATCH, stopwatch.toJson().toString()).commit()
        notifyChanged()
    }

    fun nowElapsed(): Long = SystemClock.elapsedRealtime()
    fun nowWall(): Long = System.currentTimeMillis()
}
