package dev.w9.timer

import org.json.JSONObject

/** One countdown. While it runs, its end is kept on the elapsed-time clock, which a change of the
 *  phone's time can't move, and also on the wall clock, to pick it up again after a restart (the
 *  elapsed clock starts over at boot). Pure: every function takes the current time. */
data class TimerItem(
    val id: Int,
    val lengthMs: Long,
    val label: String = "",
    val state: State = State.IDLE,
    /** What is left while [State.IDLE] or [State.PAUSED]. */
    val remainingMs: Long = lengthMs,
    val endsAtElapsed: Long = 0L,
    val endsAtWall: Long = 0L,
) {
    enum class State { IDLE, RUNNING, PAUSED, RINGING }

    /** Negative once a ringing timer is past its end. */
    fun remaining(nowElapsed: Long): Long = when (state) {
        State.RUNNING, State.RINGING -> endsAtElapsed - nowElapsed
        State.IDLE, State.PAUSED -> remainingMs
    }

    fun start(nowElapsed: Long, nowWall: Long): TimerItem {
        val left = if (state == State.IDLE || remainingMs <= 0) lengthMs else remainingMs
        return copy(state = State.RUNNING, endsAtElapsed = nowElapsed + left, endsAtWall = nowWall + left)
    }

    fun pause(nowElapsed: Long): TimerItem =
        if (state != State.RUNNING) this else copy(state = State.PAUSED, remainingMs = (endsAtElapsed - nowElapsed).coerceAtLeast(0))

    fun reset(): TimerItem = copy(state = State.IDLE, remainingMs = lengthMs, endsAtElapsed = 0L, endsAtWall = 0L)

    fun ringing(): TimerItem = copy(state = State.RINGING)

    /** One more minute: a running or ringing timer runs on a minute from where it is (from now,
     *  for one that already rang), a paused or idle one has a minute more left. */
    fun plusMinute(nowElapsed: Long, nowWall: Long): TimerItem = when (state) {
        State.RUNNING -> copy(endsAtElapsed = endsAtElapsed + MINUTE, endsAtWall = endsAtWall + MINUTE)
        State.RINGING -> copy(state = State.RUNNING, endsAtElapsed = nowElapsed + MINUTE, endsAtWall = nowWall + MINUTE)
        State.PAUSED -> copy(remainingMs = remainingMs + MINUTE)
        State.IDLE -> copy(remainingMs = remainingMs + MINUTE, lengthMs = lengthMs + MINUTE)
    }

    /** After a restart: the elapsed clock started over, the wall clock didn't. */
    fun afterReboot(nowElapsed: Long, nowWall: Long): TimerItem = when (state) {
        State.RUNNING, State.RINGING -> copy(endsAtElapsed = nowElapsed + (endsAtWall - nowWall))
        else -> this
    }

    /** After the phone's time changed: the elapsed clock is right, the wall copy follows it. */
    fun afterTimeChange(nowElapsed: Long, nowWall: Long): TimerItem = when (state) {
        State.RUNNING, State.RINGING -> copy(endsAtWall = nowWall + (endsAtElapsed - nowElapsed))
        else -> this
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("length", lengthMs)
        .put("label", label)
        .put("state", state.name)
        .put("remaining", remainingMs)
        .put("endsAtElapsed", endsAtElapsed)
        .put("endsAtWall", endsAtWall)

    companion object {
        const val MINUTE = 60_000L
        const val MAX_LENGTH_MS = (99 * 3600 + 59 * 60 + 59) * 1000L

        fun fromJson(json: JSONObject): TimerItem = TimerItem(
            id = json.getInt("id"),
            lengthMs = json.getLong("length"),
            label = json.optString("label", ""),
            state = State.entries.firstOrNull { it.name == json.optString("state") } ?: State.IDLE,
            remainingMs = json.optLong("remaining", json.getLong("length")),
            endsAtElapsed = json.optLong("endsAtElapsed", 0L),
            endsAtWall = json.optLong("endsAtWall", 0L),
        )
    }
}
