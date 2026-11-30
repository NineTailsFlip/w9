package dev.w9.ring

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/** Two short beeps a second, made in code: what rings when the chosen sound can't be played —
 *  a deleted ringtone, or the media storage still locked after a restart before the first
 *  unlock. Needs no file, so an alarm always makes a sound. */
class Beeper(attributes: AudioAttributes) {
    private val track: AudioTrack

    init {
        val samples = ShortArray(RATE)
        tone(samples, 0, 140)
        tone(samples, 230, 370)
        track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, samples.size, -1)
    }

    fun play() = track.play()

    fun setVolume(volume: Float) {
        track.setVolume(volume)
    }

    fun release() {
        runCatching { track.stop() }
        track.release()
    }

    private fun tone(samples: ShortArray, fromMs: Int, toMs: Int) {
        val from = RATE * fromMs / 1000
        val to = RATE * toMs / 1000
        val fade = RATE / 200
        for (i in from until to) {
            val edge = minOf(i - from, to - i).coerceAtMost(fade).toDouble() / fade
            samples[i] = (sin(2 * PI * FREQUENCY * i / RATE) * edge * 0.7 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private companion object {
        const val RATE = 22_050
        const val FREQUENCY = 1_760.0
    }
}
