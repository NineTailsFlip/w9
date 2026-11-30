package dev.w9.world

import android.content.Context
import dev.w9.Prefs
import org.json.JSONArray
import org.json.JSONObject

/** The cities on the world clock, in the user's order, in the backed-up prefs file. */
object WorldClocks {
    private const val KEY = "world_cities"

    fun all(context: Context): List<City> {
        val raw = Prefs.of(context).getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                City(json.getString("name"), json.optString("country"), json.getString("zone"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, city: City) {
        if (all(context).any { it.name == city.name && it.zoneId == city.zoneId }) return
        write(context, all(context) + city)
    }

    fun remove(context: Context, index: Int) {
        write(context, all(context).filterIndexed { i, _ -> i != index })
    }

    /** Moves the city at [index] one place up (-1) or down (1). */
    fun move(context: Context, index: Int, direction: Int) {
        val list = all(context).toMutableList()
        val target = index + direction
        if (index !in list.indices || target !in list.indices) return
        list.add(target, list.removeAt(index))
        write(context, list)
    }

    private fun write(context: Context, cities: List<City>) {
        val array = JSONArray()
        cities.forEach { array.put(JSONObject().put("name", it.name).put("country", it.country).put("zone", it.zoneId)) }
        Prefs.of(context).edit().putString(KEY, array.toString()).apply()
    }
}
