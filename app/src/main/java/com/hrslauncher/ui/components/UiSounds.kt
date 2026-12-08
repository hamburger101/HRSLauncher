package com.hrslauncher.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Soft navigation sounds, synthesized at startup (no bundled audio). */
object UiSounds {
    private const val RATE = 44100
    private var pool: SoundPool? = null
    private val ids = IntArray(4)
    private var lastMove = 0L

    @Volatile
    var enabled = true

    fun init(context: Context) {
        val app = context.applicationContext
        Thread {
            try {
                val p = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
                val dir = File(app.cacheDir, "sfx").apply { mkdirs() }
                listOf(moveTone(), selectTone(), backTone(), startTone()).forEachIndexed { i, samples ->
                    val f = File(dir, "sfx_$i.wav")
                    f.writeBytes(wav(samples))
                    ids[i] = p.load(f.absolutePath, 1)
                }
                pool = p
            } catch (e: Exception) {
                Log.w("UiSounds", "Sounds unavailable", e)
            }
        }.start()
    }

    private fun play(index: Int, volume: Float) {
        if (!enabled) return
        val p = pool ?: return
        if (ids[index] != 0) p.play(ids[index], volume, volume, 1, 0, 1f)
    }

    fun move() {
        val now = SystemClock.uptimeMillis()
        // Also merges the double tick of focus passing through another element on its way back.
        if (now - lastMove < 90) return
        lastMove = now
        play(0, 0.22f)
    }

    fun select() = play(1, 0.4f)
    fun back() = play(2, 0.32f)
    fun start() = play(3, 0.5f)

    private fun tone(durationMs: Int, decay: Float, amp: Float, freq: (progress: Float) -> Float): ShortArray {
        val n = RATE * durationMs / 1000
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toFloat() / RATE
            phase += 2 * PI * freq(i.toFloat() / n) / RATE
            val env = min(1f, t / 0.003f) * exp(-t * decay)
            (sin(phase) * env * amp * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun moveTone() = tone(45, 90f, 0.35f) { 2400f }
    private fun selectTone() = tone(110, 28f, 0.4f) { p -> if (p < 0.4f) 1320f else 1760f }
    private fun backTone() = tone(90, 35f, 0.35f) { p -> 990f - 300f * p }

    /** A soft rising arpeggio for the boot screen. */
    private fun startTone(): ShortArray {
        val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
        val total = RATE * 900 / 1000
        val mix = FloatArray(total)
        notes.forEachIndexed { k, f ->
            val start = k * RATE * 90 / 1000
            for (i in start until total) {
                val t = (i - start).toFloat() / RATE
                val env = min(1f, t / 0.01f) * exp(-t * 4.5f)
                mix[i] += (sin(2 * PI * f * t) * env * 0.18f).toFloat()
            }
        }
        return ShortArray(total) { (mix[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
    }

    private fun wav(samples: ShortArray): ByteArray {
        val dataLen = samples.size * 2
        val bb = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()); bb.putInt(36 + dataLen); bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1)
        bb.putInt(RATE); bb.putInt(RATE * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(dataLen)
        samples.forEach { bb.putShort(it) }
        return bb.array()
    }
}
