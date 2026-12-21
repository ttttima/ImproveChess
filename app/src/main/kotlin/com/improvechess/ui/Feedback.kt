package com.improvechess.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class MoveSound { MOVE, CAPTURE, CHECK, GAME_END }

/**
 * Move sounds and haptics. Sounds are synthesised (a short woody "tock") so the app ships no
 * audio assets; each is a tiny static [AudioTrack].
 */
class Feedback(private val context: Context) {
    private val rate = 22050
    private val tracks = HashMap<MoveSound, AudioTrack?>()

    private fun synth(sound: MoveSound): ShortArray {
        val (freq, ms, noise, gain) = when (sound) {
            MoveSound.MOVE -> Quad(420.0, 70, 0.35, 0.55)
            MoveSound.CAPTURE -> Quad(300.0, 110, 0.6, 0.75)
            MoveSound.CHECK -> Quad(660.0, 120, 0.2, 0.5)
            MoveSound.GAME_END -> Quad(520.0, 380, 0.05, 0.45)
        }
        val n = rate * ms / 1000
        val rnd = Random(7)
        return ShortArray(n) { i ->
            val t = i.toDouble() / rate
            val env = exp(-t * if (sound == MoveSound.GAME_END) 9.0 else 55.0)
            val tone = sin(2 * PI * freq * t) + 0.4 * sin(2 * PI * freq * 2.01 * t)
            val v = (tone * (1 - noise) + (rnd.nextDouble() * 2 - 1) * noise) * env * gain
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private data class Quad(val a: Double, val b: Int, val c: Double, val d: Double)

    private fun track(sound: MoveSound): AudioTrack? = tracks.getOrPut(sound) {
        runCatching {
            val data = synth(sound)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
                .also { it.write(data, 0, data.size) }
        }.getOrNull()
    }

    fun play(sound: MoveSound) {
        val t = track(sound) ?: return
        runCatching {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    fun vibrate(strong: Boolean) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(VibrationEffect.createPredefined(if (strong) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_TICK))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(if (strong) 30 else 12, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
