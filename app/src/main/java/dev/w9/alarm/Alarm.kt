package dev.w9.alarm

import org.json.JSONObject

/** One alarm as the user set it. What it is doing right now — snoozed, ringing — lives in
 *  [AlarmStore]'s state, not here, so a backup restores the alarms without stale snoozes.
 *
 *  [sound] is null for the phone's default alarm sound, [SILENT] for none, or a ringtone URI;
 *  [soundTitle] is that sound's name as it was when chosen, so the list never has to ask the
 *  media provider. [skipAt] is the one occurrence (epoch ms) the user skipped, or 0. */
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Days = Days.ONCE,
    val label: String = "",
    val sound: String? = null,
    val soundTitle: String = "",
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    val enabled: Boolean = true,
    val skipAt: Long = 0L,
) {
    val minutesOfDay: Int get() = hour * 60 + minute

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("hour", hour)
        .put("minute", minute)
        .put("days", days.bits)
        .put("label", label)
        .put("sound", sound ?: JSONObject.NULL)
        .put("soundTitle", soundTitle)
        .put("vibrate", vibrate)
        .put("snooze", snoozeMinutes)
        .put("enabled", enabled)
        .put("skipAt", skipAt)

    companion object {
        const val SILENT = "silent"
        val SNOOZE_CHOICES = listOf(1, 2, 3, 5, 10, 15, 20, 30)

        fun fromJson(json: JSONObject): Alarm = Alarm(
            id = json.getInt("id"),
            hour = json.getInt("hour").coerceIn(0, 23),
            minute = json.getInt("minute").coerceIn(0, 59),
            days = Days(json.optInt("days", 0) and Days.EVERY_DAY.bits),
            label = json.optString("label", ""),
            sound = if (json.isNull("sound")) null else json.optString("sound").ifEmpty { null },
            soundTitle = json.optString("soundTitle", ""),
            vibrate = json.optBoolean("vibrate", true),
            snoozeMinutes = json.optInt("snooze", 10).coerceIn(1, 60),
            enabled = json.optBoolean("enabled", true),
            skipAt = json.optLong("skipAt", 0L),
        )
    }
}
