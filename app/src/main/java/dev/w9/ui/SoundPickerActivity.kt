package dev.w9.ui

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import dev.w9.alarm.Alarm
import dev.w9.ring.Player
import life.furrer.nine.core.ui.MenuItem
import life.furrer.nine.core.util.Async

/** The phone's alarm sounds and ringtones, as a W9 list: the selected one plays (on the alarm
 *  volume) after a moment, OK chooses it, Back keeps the old one. Returns [EXTRA_SOUND] (null for
 *  the default alarm sound, [Alarm.SILENT] for none) and [EXTRA_TITLE]. */
class SoundPickerActivity : ListScreen() {

    private data class Sound(val value: String?, val title: String, val group: String)

    private var sounds: List<Sound> = listOf(Sound(null, "Default alarm sound", ""), Sound(Alarm.SILENT, "Silent", ""))
    private val handler = Handler(Looper.getMainLooper())
    private var preview: MediaPlayer? = null
    private var placed = false

    override val screenTitle = "Sound"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        Async.run({ load(app) }) { loaded ->
            if (isDestroyed) return@run
            sounds = sounds.take(2) + loaded
            refresh()
            if (!placed) {
                placed = true
                select(keyOf(intent.getStringExtra(EXTRA_CURRENT)))
            }
        }
    }

    private fun load(context: Context): List<Sound> = buildList {
        for ((type, group) in listOf(RingtoneManager.TYPE_ALARM to "alarm sound", RingtoneManager.TYPE_RINGTONE to "ringtone")) {
            try {
                val manager = RingtoneManager(context).apply { setType(type) }
                val cursor = manager.cursor
                while (cursor.moveToNext()) {
                    val uri = manager.getRingtoneUri(cursor.position) ?: continue
                    add(Sound(uri.toString(), cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX), group))
                }
            } catch (e: Exception) {
                android.util.Log.w("W9", "Couldn't list the sounds", e)
            }
        }
    }

    private fun keyOf(value: String?): String = value ?: DEFAULT_KEY

    override fun buildRows(): List<Row> = sounds.map { Row(it.title, it.group, key = keyOf(it.value)) }

    override fun hint(row: Row?): String = "ok choose · ‹ cancel"

    override fun menuItems(row: Row?): List<MenuItem> = listOfNotNull(row?.let { MenuItem("Choose") { onOpen(it) } })

    override fun onOpen(row: Row) {
        val sound = sounds.firstOrNull { keyOf(it.value) == row.key } ?: return
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SOUND, sound.value).putExtra(EXTRA_TITLE, sound.title))
        finish()
    }

    override fun onSelectionChanged(row: Row?) {
        stopPreview()
        val sound = sounds.firstOrNull { keyOf(it.value) == row?.key } ?: return
        if (sound.value == Alarm.SILENT) return
        handler.postDelayed({ play(sound.value?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI) }, PREVIEW_DELAY_MS)
    }

    private fun play(uri: Uri) {
        stopPreview()
        val player = MediaPlayer()
        try {
            player.setAudioAttributes(Player.ATTRIBUTES)
            player.setDataSource(this, uri)
            player.prepare()
            player.start()
            preview = player
        } catch (e: Exception) {
            player.release()
        }
    }

    private fun stopPreview() {
        handler.removeCallbacksAndMessages(null)
        preview?.let { runCatching { it.stop() }; it.release() }
        preview = null
    }

    override fun onPause() {
        super.onPause()
        stopPreview()
    }

    companion object {
        const val EXTRA_SOUND = "sound"
        const val EXTRA_TITLE = "title"
        private const val EXTRA_CURRENT = "current"
        private const val DEFAULT_KEY = "default"
        private const val PREVIEW_DELAY_MS = 600L

        fun intent(context: Context, current: String?): Intent =
            Intent(context, SoundPickerActivity::class.java).putExtra(EXTRA_CURRENT, current)
    }
}
