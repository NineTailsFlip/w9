package dev.w9.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import dev.w9.alarm.Alarm

/** The sound and the vibration of whatever rings, on the alarm stream (Do Not Disturb lets it
 *  through as it lets alarms through). An alarm rings at full volume: the alarm stream is turned
 *  all the way up when it starts. The sound can rise from quiet to full over a few seconds if
 *  Settings asks for it. During a call it only beeps quietly. */
class Player(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private var media: MediaPlayer? = null
    private var beeper: Beeper? = null
    private var focus: AudioFocusRequest? = null
    private var vibrating = false
    private var rampStart = 0L
    private var rampMs = 0L

    private val ramp = object : Runnable {
        override fun run() {
            val progress = ((SystemClock.elapsedRealtime() - rampStart).toFloat() / rampMs).coerceIn(0f, 1f)
            // Loudness follows the square of the amplitude: a square ramp sounds even.
            setVolume((progress * progress).coerceAtLeast(MIN_VOLUME))
            if (progress < 1f) handler.postDelayed(this, RAMP_STEP_MS)
        }
    }

    fun start(sound: String?, vibrate: Boolean, gradualSeconds: Int) {
        stop()
        val inCall = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
        if (sound != Alarm.SILENT) {
            requestFocus()
            if (inCall) {
                beeper = Beeper(ATTRIBUTES).apply { setVolume(IN_CALL_VOLUME); play() }
            } else {
                alarmStreamAtFull()
                media = createMediaPlayer(sound?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI)
                if (media == null) beeper = Beeper(ATTRIBUTES).apply { play() }
                if (gradualSeconds > 0) {
                    rampStart = SystemClock.elapsedRealtime()
                    rampMs = gradualSeconds * 1000L
                    setVolume(MIN_VOLUME)
                    handler.post(ramp)
                } else {
                    setVolume(1f)
                }
            }
        }
        if (vibrate) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 700, 700), 0),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
            )
            vibrating = true
        }
    }

    fun stop() {
        handler.removeCallbacks(ramp)
        media?.let { player -> runCatching { player.stop() }; player.release() }
        media = null
        beeper?.release()
        beeper = null
        if (vibrating) context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.cancel()
        vibrating = false
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun alarmStreamAtFull() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0) }
                .onFailure { Log.w("W9", "Can't turn the alarm volume up", it) }
        }
    }

    private fun setVolume(volume: Float) {
        media?.setVolume(volume, volume)
        beeper?.setVolume(volume)
    }

    private fun createMediaPlayer(uri: Uri): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(ATTRIBUTES)
            player.setDataSource(context, uri)
            player.isLooping = true
            player.prepare()
            player.start()
            player
        } catch (e: Exception) {
            Log.w("W9", "Can't play $uri, beeping instead", e)
            player.release()
            null
        }
    }

    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ATTRIBUTES)
            .build()
        audio.requestAudioFocus(request)
        focus = request
    }

    companion object {
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        private const val MIN_VOLUME = 0.02f
        private const val IN_CALL_VOLUME = 0.12f
        private const val RAMP_STEP_MS = 200L
    }
}
