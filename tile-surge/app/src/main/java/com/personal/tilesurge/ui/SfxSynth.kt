package com.personal.tilesurge.ui

import kotlin.math.tanh

enum class Sfx {
    TAP, SWAP, LAND, MATCH, POP, COMBO, CHAIN, ROW, WARN, LEVEL, LINE, READY, GO, OVER, CLEAR, BREAK, POWER, THUD, FEVER,
    BOSS_HIT, BOSS_BLOCK, BOSS_ATTACK, BOSS_RAGE, BOSS_DOWN, STAR }

/**
 * Makes every sound in the game out of a few tones: no recordings, no audio files.
 * (No Android code here, so the plain unit tests can check each sound.)
 */
object SfxSynth {
    const val RATE = Waves.RATE

    /** Bump when a sound changes, so phones drop the old cached files. */
    const val VERSION = 2

    private const val SINE = Waves.SINE
    private const val TRIANGLE = Waves.TRIANGLE
    private const val SQUARE = Waves.SQUARE

    /** The sound as 16-bit mono samples at [RATE]. */
    fun pcm(s: Sfx): ShortArray = design(s).pcm()

    /** The sound as a complete WAV file. */
    fun wav(s: Sfx): ByteArray = Waves.wav(pcm(s))

    private fun design(s: Sfx): Clip = when (s) {
        Sfx.TAP -> Clip(70).tone(0, 60, 700f, 640f, 0.45f, SINE, 5f)
        Sfx.SWAP -> Clip(80).tone(0, 55, 480f, 820f, 0.34f, TRIANGLE, 4f).noise(0, 20, 0.05f)
        Sfx.LAND -> Clip(120).tone(0, 110, 150f, 78f, 0.55f, SINE, 5f).noise(0, 14, 0.10f)
        Sfx.MATCH -> Clip(230).tone(0, 200, 880f, 880f, 0.26f, SINE, 4f).tone(40, 180, 1320f, 1320f, 0.22f, SINE, 4f)
        Sfx.POP -> Clip(140).tone(0, 120, 430f, 880f, 0.50f, SINE, 5f).tone(0, 40, 1300f, 1700f, 0.10f, TRIANGLE, 6f)
        Sfx.COMBO -> Clip(330)
            .tone(0, 110, 1046f, 1046f, 0.26f, TRIANGLE, 3.5f)
            .tone(65, 110, 1318f, 1318f, 0.26f, TRIANGLE, 3.5f)
            .tone(130, 190, 1568f, 1568f, 0.28f, TRIANGLE, 3.5f)
        Sfx.CHAIN -> Clip(470)
            .tone(0, 110, 784f, 784f, 0.26f, TRIANGLE, 3f)
            .tone(60, 110, 1046f, 1046f, 0.26f, TRIANGLE, 3f)
            .tone(120, 110, 1318f, 1318f, 0.26f, TRIANGLE, 3f)
            .tone(180, 280, 1568f, 1568f, 0.28f, TRIANGLE, 3.5f)
            .tone(180, 280, 2093f, 2093f, 0.12f, SINE, 3.5f)
        Sfx.ROW -> Clip(70).tone(0, 60, 250f, 320f, 0.28f, TRIANGLE, 5f)
        Sfx.WARN -> Clip(250).tone(0, 80, 940f, 940f, 0.22f, SQUARE, 1.5f).tone(120, 80, 940f, 940f, 0.22f, SQUARE, 1.5f)
        Sfx.LEVEL -> Clip(340).tone(0, 130, 1318f, 1318f, 0.26f, TRIANGLE, 3f).tone(110, 220, 1760f, 1760f, 0.28f, TRIANGLE, 3.5f)
        Sfx.LINE -> Clip(520)
            .tone(0, 140, 784f, 784f, 0.26f, TRIANGLE, 3f)
            .tone(120, 380, 1175f, 1175f, 0.28f, TRIANGLE, 3.5f)
            .tone(120, 380, 1568f, 1568f, 0.14f, SINE, 3.5f)
        Sfx.BREAK -> Clip(180).noise(5, 60, 0.20f).tone(0, 150, 620f, 210f, 0.36f, SQUARE, 4f)
        Sfx.POWER -> Clip(420).tone(0, 380, 300f, 1900f, 0.30f, TRIANGLE, 2.5f).tone(60, 340, 450f, 2850f, 0.14f, SINE, 2.5f).noise(0, 90, 0.10f)
        Sfx.THUD -> Clip(220).tone(0, 200, 110f, 52f, 0.70f, SINE, 4f).noise(5, 40, 0.18f)
        Sfx.FEVER -> Clip(520)
            .tone(0, 140, 784f, 784f, 0.26f, TRIANGLE, 3f).tone(100, 140, 988f, 988f, 0.26f, TRIANGLE, 3f)
            .tone(200, 140, 1175f, 1175f, 0.26f, TRIANGLE, 3f).tone(300, 210, 1568f, 1568f, 0.30f, TRIANGLE, 3f)
        // a drum and a crack
        Sfx.BOSS_HIT -> Clip(240).tone(0, 210, 190f, 62f, 0.62f, SINE, 4f).tone(0, 90, 720f, 240f, 0.22f, SQUARE, 5f).noise(4, 50, 0.20f)
        // a dull clang
        Sfx.BOSS_BLOCK -> Clip(300).tone(0, 280, 1240f, 1220f, 0.20f, TRIANGLE, 5f).tone(0, 280, 1870f, 1850f, 0.14f, SINE, 5f).tone(0, 60, 420f, 380f, 0.24f, SQUARE, 5f)
        // a growl that swells, then lands
        Sfx.BOSS_ATTACK -> Clip(520)
            .tone(0, 260, 92f, 190f, 0.34f, SQUARE, 0.6f).tone(0, 260, 97f, 201f, 0.26f, TRIANGLE, 0.6f)
            .tone(250, 260, 150f, 46f, 0.62f, SINE, 3f).noise(255, 90, 0.22f)
        Sfx.BOSS_RAGE -> Clip(760)
            .tone(0, 240, 120f, 240f, 0.30f, SQUARE, 0.5f).tone(200, 240, 140f, 300f, 0.30f, SQUARE, 0.5f)
            .tone(420, 330, 300f, 70f, 0.42f, TRIANGLE, 1.6f).tone(420, 330, 150f, 40f, 0.42f, SINE, 1.6f)
        Sfx.BOSS_DOWN -> Clip(1100)
            .tone(0, 420, 520f, 130f, 0.34f, TRIANGLE, 1.2f).tone(400, 260, 130f, 48f, 0.66f, SINE, 3f).noise(405, 120, 0.24f)
            .tone(620, 160, 784f, 784f, 0.24f, TRIANGLE, 3f).tone(730, 160, 1046f, 1046f, 0.24f, TRIANGLE, 3f).tone(840, 250, 1568f, 1568f, 0.26f, TRIANGLE, 3f)
        Sfx.STAR -> Clip(300).tone(0, 280, 1318f, 1318f, 0.28f, TRIANGLE, 4f).tone(30, 260, 1976f, 1976f, 0.18f, SINE, 4f)
        Sfx.READY -> Clip(200).tone(0, 180, 660f, 660f, 0.32f, TRIANGLE, 3f)
        Sfx.GO -> Clip(420).tone(0, 400, 990f, 990f, 0.34f, TRIANGLE, 3f).tone(0, 400, 1485f, 1485f, 0.10f, SINE, 3f)
        Sfx.OVER -> Clip(1000)
            .tone(0, 190, 440f, 430f, 0.34f, TRIANGLE, 2.5f)
            .tone(170, 190, 349f, 340f, 0.34f, TRIANGLE, 2.5f)
            .tone(340, 190, 294f, 286f, 0.34f, TRIANGLE, 2.5f)
            .tone(510, 470, 220f, 196f, 0.38f, TRIANGLE, 3f)
            .tone(510, 470, 110f, 98f, 0.20f, SINE, 3f)
        Sfx.CLEAR -> Clip(1150)
            .tone(0, 130, 523f, 523f, 0.26f, TRIANGLE, 2.5f)
            .tone(100, 130, 659f, 659f, 0.26f, TRIANGLE, 2.5f)
            .tone(200, 130, 784f, 784f, 0.26f, TRIANGLE, 2.5f)
            .tone(300, 130, 1046f, 1046f, 0.26f, TRIANGLE, 2.5f)
            .tone(400, 720, 1318f, 1318f, 0.24f, TRIANGLE, 3f)
            .tone(400, 720, 1046f, 1046f, 0.18f, SINE, 3f)
            .tone(400, 720, 784f, 784f, 0.16f, SINE, 3f)
    }

    /** A short stretch of sound that tones can be added into. */
    private class Clip(ms: Int) {
        private val data = FloatArray(RATE * ms / 1000)

        /**
         * Adds a tone that glides from [f0] to [f1] hertz.
         * @param fade how fast it dies away: about 3 rings on, 6 is a short pluck
         */
        fun tone(startMs: Int, ms: Int, f0: Float, f1: Float, volume: Float, shape: Int, fade: Float): Clip {
            Waves.tone(data, RATE * startMs / 1000, RATE * ms / 1000, f0.toDouble(), f1.toDouble(), volume, shape, fade,
                attack = RATE * 0.004f, release = RATE * 0.006f)
            return this
        }

        /** Adds a short hiss, for the click at the start of a thud or a swipe. */
        fun noise(startMs: Int, ms: Int, volume: Float): Clip {
            val start = RATE * startMs / 1000
            val n = RATE * ms / 1000
            var seed = 0x2545F491
            for (i in 0 until n) {
                val at = start + i
                if (at >= data.size) break
                seed = seed * 1103515245 + 12345
                val r = ((seed ushr 16) and 0x7FFF) / 16384f - 1f
                data[at] += r * volume * (1f - i.toFloat() / n)
            }
            return this
        }

        /** A gentle limiter, so stacked tones never clip harshly. */
        fun pcm(): ShortArray = ShortArray(data.size) { i ->
            (tanh(data[i] * 1.2f) * 32000f).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
