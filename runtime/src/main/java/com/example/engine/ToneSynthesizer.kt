package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pure offline sine-wave synthesizer using Android's AudioTrack.
 * Requires zero bundled audio assets or network access.
 */
object ToneSynthesizer {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  @Volatile var enabled: Boolean = true

  fun playTone(frequencyHz: Double = 587.33, durationMs: Int = 140) {
    if (!enabled) return
    val freq = frequencyHz.coerceIn(110.0, 2200.0)
    val durMs = durationMs.coerceIn(40, 800)
    scope.launch {
      runCatching {
        val sampleRate = 22050
        val count = (sampleRate * durMs) / 1000
        val samples = ShortArray(count)
        for (i in 0 until count) {
          val t = i.toDouble() / sampleRate
          val envelope = exp(-4.5 * i / count)
          val wave = sin(2.0 * PI * freq * t)
          samples[i] = (wave * envelope * Short.MAX_VALUE * 0.35).toInt().toShort()
        }
        val minBuf =
          AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
          )
        val bufferBytes = maxOf(minBuf, samples.size * 2)
        val track =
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
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.play()
        kotlinx.coroutines.delay(durMs.toLong() + 40L)
        track.stop()
        track.release()
      }
    }
  }
}
