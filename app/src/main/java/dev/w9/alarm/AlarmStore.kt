package dev.w9.alarm

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import dev.w9.Prefs
import org.json.JSONArray

/** The alarms (in the backed-up prefs file) and what each is doing now (in a state file of its
 *  own, left out of backups): when a snoozed alarm rings again. Every change goes through here
 *  and then [AlarmScheduler.scheduleAll]; screens listen with [addListener]. */
// commit(), not apply(): an alarm's state is written from a receiver that may be the last thing the
// process does, and the next read must see it.
@SuppressLint("ApplySharedPref")
object AlarmStore {
    private const val KEY_ALARMS = "alarms"
    private const val STATE = "w9_state"
    private const val SNOOZE_PREFIX = "snooze_"

    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(listener: () -> Unit) { listeners += listener }
    fun removeListener(listener: () -> Unit) { listeners -= listener }
    fun notifyChanged() { listeners.toList().forEach { it() } }

    fun state(context: Context): SharedPreferences = context.getSharedPreferences(STATE, Context.MODE_PRIVATE)

    /** Sorted by time of day, as the list shows them. */
    fun all(context: Context): List<Alarm> {
        val raw = Prefs.of(context).getString(KEY_ALARMS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                runCatching { Alarm.fromJson(array.getJSONObject(index)) }.getOrNull()
            }.sortedWith(compareBy({ it.minutesOfDay }, { it.id }))
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun get(context: Context, id: Int): Alarm? = all(context).firstOrNull { it.id == id }

    fun nextId(context: Context): Int = (all(context).maxOfOrNull { it.id } ?: 0) + 1

    /** Adds [alarm], or replaces the one with its id. */
    fun put(context: Context, alarm: Alarm) {
        write(context, all(context).filter { it.id != alarm.id } + alarm)
    }

    fun delete(context: Context, id: Int) {
        write(context, all(context).filter { it.id != id })
        clearSnooze(context, id)
    }

    private fun write(context: Context, alarms: List<Alarm>) {
        val array = JSONArray()
        alarms.forEach { array.put(it.toJson()) }
        Prefs.of(context).edit().putString(KEY_ALARMS, array.toString()).commit()
        notifyChanged()
    }

    /** Epoch ms when snoozed alarm [id] rings again, or 0. */
    fun snoozedUntil(context: Context, id: Int): Long = state(context).getLong(SNOOZE_PREFIX + id, 0L)

    fun setSnooze(context: Context, id: Int, untilMillis: Long) {
        state(context).edit().putLong(SNOOZE_PREFIX + id, untilMillis).commit()
        notifyChanged()
    }

    fun clearSnooze(context: Context, id: Int) {
        if (!state(context).contains(SNOOZE_PREFIX + id)) return
        state(context).edit().remove(SNOOZE_PREFIX + id).commit()
        notifyChanged()
    }

    /** Snoozes of alarms that are gone (deleted, or replaced by an imported backup). */
    fun dropStaleSnoozes(context: Context) {
        val ids = all(context).map { it.id }.toSet()
        val state = state(context)
        val stale = state.all.keys.filter { it.startsWith(SNOOZE_PREFIX) && it.removePrefix(SNOOZE_PREFIX).toIntOrNull() !in ids }
        if (stale.isNotEmpty()) state.edit().apply { stale.forEach { remove(it) } }.commit()
    }
}
