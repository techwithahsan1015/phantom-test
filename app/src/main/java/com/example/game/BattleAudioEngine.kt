package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight procedural sci-fi audio feedback engine using AudioTrack.
 * Produces crisp futuristic pulse shot, hit confirm, reload, and elimination sounds
 * with zero external audio files required.
 */
class BattleAudioEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050

    @Volatile
    var enabled: Boolean = true

    fun playLaserShot() = playToneSweep(startHz = 1150f, endHz = 210f, durationMs = 110, gain = 0.28f)

    fun playHitConfirm() = playToneSweep(startHz = 1600f, endHz = 2200f, durationMs = 75, gain = 0.25f)

    fun playDamageTaken() = playToneSweep(startHz = 260f, endHz = 95f, durationMs = 160, gain = 0.34f)

    fun playReload() {
        if (!enabled) return
        scope.launch {
            synthesize(startHz = 360f, endHz = 520f, durationMs = 80, gain = 0.2f)
            kotlinx.coroutines.delay(90)
            synthesize(startHz = 620f, endHz = 980f, durationMs = 90, gain = 0.22f)
        }
    }

    fun playElimination() {
        if (!enabled) return
        scope.launch {
            synthesize(startHz = 523f, endHz = 784f, durationMs = 95, gain = 0.28f)
            kotlinx.coroutines.delay(60)
            synthesize(startHz = 784f, endHz = 1046f, durationMs = 140, gain = 0.3f)
        }
    }

    fun playEmptyClick() = playToneSweep(startHz = 600f, endHz = 420f, durationMs = 40, gain = 0.14f)

    private fun playToneSweep(startHz: Float, endHz: Float, durationMs: Int, gain: Float) {
        if (!enabled) return
        scope.launch { synthesize(startHz, endHz, durationMs, gain) }
    }

    private fun synthesize(startHz: Float, endHz: Float, durationMs: Int, gain: Float) {
        val sampleCount = (sampleRate * durationMs) / 1000
        if (sampleCount <= 0) return
        val pcm = ShortArray(sampleCount)
        var phase = 0.0
        for (i in 0 until sampleCount) {
            val t = i.toFloat() / sampleCount
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val envelope = exp(-t * 4.2f)
            val sample = (sin(phase) * envelope * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = sample.toShort()
        }
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(pcm.size * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
            track.stop()
            track.release()
        } catch (_: Exception) {
            // Audio hardware may be unavailable in headless preview environments
        }
    }
}
