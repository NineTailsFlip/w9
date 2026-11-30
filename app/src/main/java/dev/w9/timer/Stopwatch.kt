package dev.w9.timer

import org.json.JSONArray
import org.json.JSONObject

/** The stopwatch: time gathered in earlier runs plus, while it runs, the time since it was last
 *  started. [laps] are the total times at each lap, oldest first. Pure, like [TimerItem]. */
data class Stopwatch(
    val accumulatedMs: Long = 0L,
    val startedAtElapsed: Long = 0L,
    val startedAtWall: Long = 0L,
    val running: Boolean = false,
    val laps: List<Long> = emptyList(),
) {
    val isReset: Boolean get() = !running && accumulatedMs == 0L && laps.isEmpty()

    fun elapsed(nowElapsed: Long): Long =
        accumulatedMs + if (running) (nowElapsed - startedAtElapsed).coerceAtLeast(0) else 0L

    fun start(nowElapsed: Long, nowWall: Long): Stopwatch =
        if (running) this else copy(running = true, startedAtElapsed = nowElapsed, startedAtWall = nowWall)

    fun pause(nowElapsed: Long): Stopwatch =
        if (!running) this else copy(running = false, accumulatedMs = elapsed(nowElapsed))

    fun lap(nowElapsed: Long): Stopwatch = if (!running) this else copy(laps = laps + elapsed(nowElapsed))

    fun reset(): Stopwatch = Stopwatch()

    /** Each lap's own length, newest first, with its number: what the screen lists. */
    fun lapRows(): List<Triple<Int, Long, Long>> =
        laps.mapIndexed { index, total -> Triple(index + 1, total - (laps.getOrNull(index - 1) ?: 0L), total) }.reversed()

    fun afterReboot(nowElapsed: Long, nowWall: Long): Stopwatch =
        if (!running) this else copy(startedAtElapsed = nowElapsed - (nowWall - startedAtWall).coerceAtLeast(0))

    fun toJson(): JSONObject = JSONObject()
        .put("accumulated", accumulatedMs)
        .put("startedAtElapsed", startedAtElapsed)
        .put("startedAtWall", startedAtWall)
        .put("running", running)
        .put("laps", JSONArray().apply { laps.forEach { put(it) } })

    companion object {
        fun fromJson(json: JSONObject): Stopwatch {
            val laps = json.optJSONArray("laps")
            return Stopwatch(
                accumulatedMs = json.optLong("accumulated", 0L),
                startedAtElapsed = json.optLong("startedAtElapsed", 0L),
                startedAtWall = json.optLong("startedAtWall", 0L),
                running = json.optBoolean("running", false),
                laps = if (laps == null) emptyList() else (0 until laps.length()).map { laps.getLong(it) },
            )
        }
    }
}
