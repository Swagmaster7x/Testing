package com.personal.tilesurge.ui

import kotlin.math.pow
import kotlin.math.tanh

/** The game's two tunes: an easy-going one, and a faster, darker one for the bosses. */
enum class Tune(val beatsPerMinute: Double) { MAIN(108.0), BOSS(146.0) }

/**
 * The background tunes: sixteen bars each, written for this game and built from plain tones, like the sound effects.
 * A bass, a rippling chord, and a simple melody on top. They loop.
 * (No Android code here, so the plain unit tests can check it.)
 */
object MusicSynth {
    const val RATE = Waves.RATE
    const val VERSION = 1
    private const val BEATS_PER_BAR = 4

    /** Each bar's chord as three notes (MIDI numbers, middle C = 60). */
    private val CHORDS = arrayOf(
        intArrayOf(48, 52, 55), intArrayOf(45, 48, 52), intArrayOf(41, 45, 48), intArrayOf(43, 47, 50),
        intArrayOf(48, 52, 55), intArrayOf(40, 43, 47), intArrayOf(41, 45, 48), intArrayOf(43, 47, 50),
        intArrayOf(45, 48, 52), intArrayOf(41, 45, 48), intArrayOf(48, 52, 55), intArrayOf(43, 47, 50),
        intArrayOf(45, 48, 52), intArrayOf(41, 45, 48), intArrayOf(43, 47, 50), intArrayOf(48, 52, 55),
    )

    /** The melody, bar by bar: beat it starts on, how many beats it lasts, which note. */
    private val TUNE: Array<Array<DoubleArray>> = arrayOf(
        arrayOf(n(0.0, 1.0, 76), n(1.0, 1.0, 79), n(2.0, 2.0, 81)),
        arrayOf(n(0.0, 1.0, 79), n(1.0, 1.0, 76), n(2.0, 2.0, 72)),
        arrayOf(n(0.0, 1.0, 69), n(1.0, 1.0, 72), n(2.0, 1.0, 74), n(3.0, 1.0, 72)),
        arrayOf(n(0.0, 2.0, 74), n(2.0, 2.0, 71)),
        arrayOf(n(0.0, 1.0, 76), n(1.0, 1.0, 79), n(2.0, 2.0, 84)),
        arrayOf(n(0.0, 1.0, 83), n(1.0, 1.0, 79), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 1.0, 77), n(1.0, 1.0, 81), n(2.0, 1.0, 79), n(3.0, 1.0, 77)),
        arrayOf(n(0.0, 3.0, 74)),
        arrayOf(n(0.0, 1.5, 81), n(1.5, 0.5, 79), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 1.0, 77), n(1.0, 1.0, 81), n(2.0, 2.0, 84)),
        arrayOf(n(0.0, 1.0, 79), n(1.0, 1.0, 76), n(2.0, 1.0, 79), n(3.0, 1.0, 84)),
        arrayOf(n(0.0, 2.0, 83), n(2.0, 2.0, 86)),
        arrayOf(n(0.0, 1.0, 84), n(1.0, 1.0, 81), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 1.0, 77), n(1.0, 1.0, 79), n(2.0, 2.0, 81)),
        arrayOf(n(0.0, 1.0, 79), n(1.0, 1.0, 83), n(2.0, 1.0, 86), n(3.0, 1.0, 83)),
        arrayOf(n(0.0, 3.0, 84)),
    )

    private val BOSS_CHORDS = arrayOf(
        intArrayOf(45, 48, 52), intArrayOf(45, 48, 52), intArrayOf(41, 45, 48), intArrayOf(43, 47, 50),
        intArrayOf(45, 48, 52), intArrayOf(45, 48, 52), intArrayOf(41, 45, 48), intArrayOf(40, 44, 47),
        intArrayOf(38, 41, 45), intArrayOf(45, 48, 52), intArrayOf(40, 44, 47), intArrayOf(45, 48, 52),
        intArrayOf(38, 41, 45), intArrayOf(41, 45, 48), intArrayOf(40, 44, 47), intArrayOf(40, 44, 47),
    )
    private val BOSS_TUNE: Array<Array<DoubleArray>> = arrayOf(
        arrayOf(n(0.0, 0.5, 69), n(0.5, 0.5, 72), n(1.0, 1.0, 76), n(2.0, 0.5, 74), n(2.5, 0.5, 72), n(3.0, 1.0, 71)),
        arrayOf(n(0.0, 0.5, 69), n(0.5, 0.5, 72), n(1.0, 1.0, 77), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 0.5, 77), n(0.5, 0.5, 76), n(1.0, 1.0, 74), n(2.0, 0.5, 72), n(2.5, 0.5, 74), n(3.0, 1.0, 77)),
        arrayOf(n(0.0, 1.0, 79), n(1.0, 1.0, 74), n(2.0, 2.0, 71)),
        arrayOf(n(0.0, 0.5, 69), n(0.5, 0.5, 72), n(1.0, 1.0, 76), n(2.0, 0.5, 81), n(2.5, 0.5, 79), n(3.0, 1.0, 76)),
        arrayOf(n(0.0, 1.0, 74), n(1.0, 1.0, 72), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 0.5, 77), n(0.5, 0.5, 81), n(1.0, 1.0, 84), n(2.0, 0.5, 81), n(2.5, 0.5, 77), n(3.0, 1.0, 76)),
        arrayOf(n(0.0, 1.5, 76), n(1.5, 0.5, 74), n(2.0, 2.0, 68)),
        arrayOf(n(0.0, 1.0, 77), n(1.0, 1.0, 81), n(2.0, 1.0, 86), n(3.0, 1.0, 84)),
        arrayOf(n(0.0, 1.0, 81), n(1.0, 1.0, 76), n(2.0, 2.0, 72)),
        arrayOf(n(0.0, 1.0, 80), n(1.0, 1.0, 76), n(2.0, 1.0, 83), n(3.0, 1.0, 80)),
        arrayOf(n(0.0, 2.0, 81), n(2.0, 2.0, 76)),
        arrayOf(n(0.0, 0.5, 86), n(0.5, 0.5, 84), n(1.0, 1.0, 81), n(2.0, 1.0, 77), n(3.0, 1.0, 81)),
        arrayOf(n(0.0, 0.5, 84), n(0.5, 0.5, 81), n(1.0, 1.0, 77), n(2.0, 2.0, 81)),
        arrayOf(n(0.0, 1.0, 83), n(1.0, 1.0, 80), n(2.0, 1.0, 76), n(3.0, 1.0, 74)),
        arrayOf(n(0.0, 0.5, 76), n(0.5, 0.5, 77), n(1.0, 0.5, 76), n(1.5, 0.5, 74), n(2.0, 2.0, 71)),
    )

    private fun n(start: Double, beats: Double, note: Int) = doubleArrayOf(start, beats, note.toDouble())

    private fun hertz(note: Double): Double = 440.0 * 2.0.pow((note - 69.0) / 12.0)

    val seconds: Double get() = seconds(Tune.MAIN)

    fun seconds(tune: Tune): Double = CHORDS.size * BEATS_PER_BAR * 60.0 / tune.beatsPerMinute

    fun pcm(tune: Tune = Tune.MAIN): ShortArray {
        val beat = 60.0 / tune.beatsPerMinute
        val total = (seconds(tune) * RATE).toInt()
        val data = FloatArray(total)

        fun tone(startBeat: Double, beats: Double, note: Double, volume: Float, shape: Int, fade: Float, to: Double = note) {
            Waves.tone(data, (startBeat * beat * RATE).toInt(), (beats * beat * RATE).toInt(), hertz(note), hertz(to), volume, shape, fade,
                attack = RATE * 0.010f, release = RATE * 0.030f, wrap = true)
        }

        for (bar in 0 until CHORDS.size) {
            val b0 = bar * BEATS_PER_BAR.toDouble()
            if (tune == Tune.MAIN) {
                val chord = CHORDS[bar]
                // bass: the root, low, on the first and third beats
                tone(b0, 1.8, chord[0] - 12.0, 0.20f, Waves.TRIANGLE, 1.6f)
                tone(b0 + 2.0, 1.8, chord[0] - 12.0, 0.16f, Waves.TRIANGLE, 1.6f)
                // the chord, rippled in half-beats an octave up
                for (i in RIPPLE.indices) tone(b0 + i * 0.5, 0.6, chord[RIPPLE[i]] + 12.0, 0.085f, Waves.SINE, 3.0f)
                // the melody
                for (note in TUNE[bar]) tone(b0 + note[0], note[1], note[2], 0.11f, Waves.TRIANGLE, 1.4f)
            } else {
                val chord = BOSS_CHORDS[bar]
                // a bass that never lets up, an octave jump on every other half-beat
                for (i in 0 until 8) tone(b0 + i * 0.5, 0.45, chord[0] - (if (i % 2 == 0) 12.0 else 0.0), 0.17f, Waves.TRIANGLE, 2.2f)
                for (i in 0 until 8) tone(b0 + i * 0.5, 0.4, chord[(i * 2) % 3] + 12.0, 0.06f, Waves.SINE, 3.0f)
                for (note in BOSS_TUNE[bar]) {
                    tone(b0 + note[0], note[1], note[2], 0.10f, Waves.TRIANGLE, 1.2f)
                    tone(b0 + note[0], note[1], note[2] - 12.0, 0.030f, Waves.SQUARE, 1.6f)
                }
                // drums: a thump on the beat, a tick between
                for (i in 0 until 4) {
                    tone(b0 + i, 0.35, 45.0, 0.26f, Waves.SINE, 3.5f, to = 26.0)
                    tone(b0 + i + 0.5, 0.08, 100.0, 0.05f, Waves.SQUARE, 4.0f, to = 88.0)
                }
            }
        }
        return ShortArray(total) { i -> (tanh(data[i] * 1.3f) * 30000f).toInt().coerceIn(-32767, 32767).toShort() }
    }

    private val RIPPLE = intArrayOf(0, 1, 2, 1, 0, 1, 2, 1)

    fun wav(tune: Tune = Tune.MAIN): ByteArray = Waves.wav(pcm(tune))
}
