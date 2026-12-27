package com.personal.tilesurge.ui

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * The one place tones are worked out, for the sound effects and the music. The waves are read out of tables made
 * once, and a note's glide and fade are carried from sample to sample by multiplying. That is several times
 * quicker than working out a sine and a power for every sample, and it is what the first launch spends its time on.
 */
internal object Waves {
    const val RATE = 22050
    const val SINE = 0
    const val TRIANGLE = 1
    const val SQUARE = 2

    private const val BITS = 12
    private const val SIZE = 1 shl BITS
    private const val MASK = SIZE - 1
    private val TABLES = Array(3) { shape ->
        FloatArray(SIZE) { i ->
            val s = sin(2.0 * PI * i / SIZE)
            when (shape) {
                TRIANGLE -> (2.0 / PI * asin(s)).toFloat()
                SQUARE -> if (s >= 0) 0.6f else -0.6f
                else -> s.toFloat()
            }
        }
    }

    /**
     * Adds a tone of [n] samples into [data] from [start], gliding from [f0] to [f1] hertz.
     * @param fade how fast it dies away: about 3 rings on, 6 is a short pluck
     * @param attack samples it takes to come in, and [release] to go out, so nothing clicks
     * @param wrap what runs past the end carries on at the start, so that a loop joins without a gap
     */
    fun tone(data: FloatArray, start: Int, n: Int, f0: Double, f1: Double, volume: Float, shape: Int, fade: Float, attack: Float, release: Float, wrap: Boolean = false) {
        val table = TABLES[shape]
        var phase = 0.0
        var step = f0 / RATE * SIZE
        val glide = (f1 / f0).pow(1.0 / n)
        var level = volume.toDouble()
        val decay = exp(-fade.toDouble() / n)
        val glides = f0 != f1
        var at = start
        for (i in 0 until n) {
            if (at >= data.size) {
                if (!wrap) break
                at -= data.size
            }
            if (glides) step *= glide
            phase += step
            var v = table[phase.toInt() and MASK] * level.toFloat()
            if (i < attack) v *= i / attack
            if (n - i < release) v *= (n - i) / release
            data[at] += v
            level *= decay
            at++
        }
    }

    /** 16-bit mono samples as a complete WAV file. */
    fun wav(pcm: ShortArray): ByteArray {
        val bytes = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + pcm.size * 2)
        bytes.put("WAVE".toByteArray(Charsets.US_ASCII))
        bytes.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16)
        bytes.putShort(1).putShort(1) // PCM, mono
        bytes.putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        bytes.put("data".toByteArray(Charsets.US_ASCII)).putInt(pcm.size * 2)
        bytes.asShortBuffer().put(pcm)
        return bytes.array()
    }
}
