package com.personal.tilesurge.ui

import android.graphics.Canvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** How the mascot is feeling. */
enum class Mood { HAPPY, CHEER, WORRY, SAD, SLEEP, WOW }

/**
 * Teja, the little gecko that lives on the tiles. Drawn from plain shapes, like everything else here.
 *
 * [draw] stands it on a point: ([x], [y]) is the ground under the middle of its feet, and [size] is how tall it is.
 */
class Mascot {
    private val pen = Pen()

    private companion object {
        const val SKIN = 0xFF5FDDA2.toInt()
        const val SKIN_DARK = 0xFF2FA57A.toInt()
        const val SKIN_LIGHT = 0xFF9BF2C6.toInt()
        const val SPOT = 0xFFF6A84B.toInt()
        const val BELLY = 0xFFFFF1CF.toInt()
        const val BLUSH = 0xB3FF8F86.toInt()
        const val INK = 0xFF1D2340.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val MARK = 0xFFFFC53D.toInt()
        const val MARK_DOT = 0xFFE8623F.toInt()
        const val MOUTH = 0xFF8C2F45.toInt()
        const val TONGUE = 0xFFFF8F9C.toInt()
    }

    /**
     * @param clock a frame counter: breathing, blinking, hopping
     * @param look where the eyes point, -1 left to 1 right
     */
    fun draw(c: Canvas, x: Float, y: Float, size: Float, mood: Mood, clock: Int, look: Float = 0f) {
        val hop = when (mood) {
            Mood.CHEER -> abs(sin(clock * 0.16f)) * 12f
            else -> 0f
        }
        val breath = sin(clock * (if (mood == Mood.SLEEP) 0.035f else 0.07f))
        val shiver = if (mood == Mood.WORRY) sin(clock * 0.9f) * 0.9f else 0f
        c.save()
        c.translate(x + shiver * size / 100f, y)
        c.scale(size / 100f, size / 100f)
        pen.c = c
        // its shadow stays on the ground while it hops
        pen.oval(0f, 0f, 27f - hop * 0.6f, 4f, 0x40000000)
        c.translate(0f, -hop)

        tail(clock)
        // back feet
        for (s in SIDES) foot(s * 19f, -4f, s)
        // body
        c.save()
        c.scale(1f + breath * 0.012f, 1f - breath * 0.018f)
        pen.oval(0f, -23f, 23f, 24f, SKIN_DARK)
        pen.oval(0f, -24f, 22f, 23f, SKIN)
        pen.oval(0f, -20f, 14.5f, 17f, BELLY)
        c.restore()
        arms(mood, clock)

        c.save()
        c.translate(0f, breath * 0.7f + (if (mood == Mood.SAD || mood == Mood.SLEEP) 3f else 0f))
        head(mood, clock, look)
        c.restore()
        c.restore()
    }

    /** Just the head, for the readouts: ([x], [y]) is its middle, [size] its width. */
    fun face(c: Canvas, x: Float, y: Float, size: Float, mood: Mood, clock: Int, look: Float = 0f) {
        c.save()
        c.translate(x, y)
        c.scale(size / 74f, size / 74f)
        c.translate((if (mood == Mood.WORRY) sin(clock * 0.9f) * 0.9f else 0f), 62f - (if (mood == Mood.CHEER) abs(sin(clock * 0.16f)) * 5f else 0f))
        pen.c = c
        head(mood, clock, look)
        c.restore()
    }

    private fun tail(clock: Int) {
        // a spiral of circles, fat at the body and thin at the tip
        val sway = sin(clock * 0.05f) * 4f
        for (pass in 0..1) for (i in 0..26) {
            val t = i / 26f
            val a = (0.35f + t * 4.7f)
            val r = 17f * (1f - t * 0.72f)
            val cx = 33f + sway * t
            val px = cx - cos(a) * r
            val py = -18f + sin(a) * r * 0.95f - t * 2f
            val w = 7.6f * (1f - t * 0.55f)
            if (pass == 0) pen.dot(px, py + 1.4f, w, SKIN_DARK) else pen.dot(px, py, w * 0.93f, if (i % 6 >= 4) SPOT else SKIN)
        }
    }

    private fun foot(x: Float, y: Float, side: Float) {
        pen.oval(x, y, 11f, 5.6f, SKIN_DARK)
        pen.oval(x, y - 1f, 10.4f, 5f, SKIN)
        for (i in -1..1) pen.dot(x + side * 2f + i * 6.2f, y + 1.6f, 3.1f, SKIN_LIGHT)
    }

    private fun arms(mood: Mood, clock: Int) {
        for (s in SIDES) {
            val handX: Float
            val handY: Float
            when (mood) {
                Mood.CHEER -> {
                    handX = s * 34f
                    handY = -56f + sin(clock * 0.32f + s) * 3f
                }
                Mood.WORRY -> {
                    handX = s * 9f
                    handY = -36f
                }
                Mood.WOW -> {
                    handX = s * 31f
                    handY = -34f
                }
                else -> {
                    handX = s * 22f
                    handY = -20f
                }
            }
            pen.line(s * 17f, -32f, handX, handY, 8f, SKIN_DARK)
            pen.line(s * 17f, -33f, handX, handY - 0.8f, 6.8f, SKIN)
            for (i in -1..1) pen.dot(handX + i * 3.4f, handY - 1f - (if (i == 0) 2.2f else 0f), 2.7f, SKIN_LIGHT)
        }
    }

    private fun head(mood: Mood, clock: Int, look: Float) {
        // the bumps its eyes sit in, then the wide head
        for (s in SIDES) {
            pen.dot(s * 23f, -71f, 15.2f, SKIN_DARK)
            pen.dot(s * 23f, -72f, 14.4f, SKIN)
        }
        pen.oval(0f, -60.5f, 37f, 24f, SKIN_DARK)
        pen.oval(0f, -62f, 36f, 23.5f, SKIN)
        pen.oval(0f, -77f, 20f, 9f, SKIN)
        pen.oval(0f, -75f, 18f, 8f, SKIN_LIGHT.withAlpha(0.45f))
        // the spots every gecko has
        for (s in SIDES) {
            pen.dot(s * 9f, -82f, 2.5f, SPOT)
            pen.dot(s * 34f, -61f, 2.3f, SPOT)
            pen.dot(s * 31f, -48.5f, 1.8f, SPOT)
        }
        // the mark on its forehead: a tiny painted tile
        pen.star(0f, -72f, 7.2f, 3.1f, 4, MARK)
        pen.dot(0f, -72f, 2f, MARK_DOT)
        for (s in SIDES) pen.oval(s * 24f, -52f, 6.2f, 4f, BLUSH)
        // nostrils
        for (s in SIDES) pen.dot(s * 3.4f, -61.5f, 0.9f, SKIN_DARK)

        val blink = mood == Mood.SLEEP || (mood != Mood.WOW && clock % 210 < 7)
        for (s in SIDES) {
            val ex = s * 22.5f
            val ey = -71f
            when {
                mood == Mood.CHEER -> {
                    pen.dot(ex, ey, 12.4f, WHITE)
                    pen.arc(ex, ey + 3.5f, 6.6f, 7f, 200f, 140f, 3.2f, INK)
                }
                blink -> {
                    pen.dot(ex, ey, 12.4f, SKIN_LIGHT)
                    pen.arc(ex, ey - 2f, 7f, 5.5f, 20f, 140f, 2.8f, INK)
                }
                else -> {
                    pen.dot(ex, ey, 12.4f, WHITE)
                    val pupil = if (mood == Mood.WORRY) 5.2f else if (mood == Mood.WOW) 6.2f else 8.4f
                    val px = ex + look.coerceIn(-1f, 1f) * 3.2f - s * 1.4f
                    val py = ey + (if (mood == Mood.SAD) 2.6f else 0.8f)
                    pen.dot(px, py, pupil, INK)
                    pen.dot(px - pupil * 0.32f, py - pupil * 0.38f, pupil * 0.36f, WHITE)
                    pen.dot(px + pupil * 0.36f, py + pupil * 0.38f, pupil * 0.17f, 0xCCFFFFFF.toInt())
                    if (mood == Mood.SAD || mood == Mood.WORRY) {
                        // a lid slanting down to the outside
                        pen.line(ex - s * 9f, ey - 14.5f, ex + s * 10f, ey - 9.5f, 3f, SKIN_DARK)
                    }
                }
            }
        }
        when (mood) {
            Mood.HAPPY -> pen.arc(0f, -59f, 13f, 9f, 25f, 130f, 2.8f, INK)
            Mood.CHEER, Mood.WOW -> {
                if (mood == Mood.CHEER) {
                    pen.chord(0f, -56.5f, 13f, 12f, 0f, 180f, MOUTH)
                    pen.chord(0f, -49.5f, 7.5f, 5.5f, 180f, 180f, TONGUE)
                } else {
                    pen.oval(0f, -50.5f, 5.5f, 6.5f, MOUTH)
                }
            }
            Mood.WORRY -> pen.polyLine(2.8f, INK, -10f, -50f, -5f, -53f, 0f, -50f, 5f, -53f, 10f, -50f)
            Mood.SAD -> pen.arc(0f, -44f, 10f, 8f, 215f, 110f, 2.8f, INK)
            Mood.SLEEP -> pen.arc(0f, -56f, 6f, 5f, 20f, 140f, 2.6f, INK)
        }
        if (mood == Mood.WORRY) {
            // a bead of sweat runs down
            val t = (clock % 60) / 60f
            drop(41f, -78f + 14f * t, 3.4f, 0xFF9ADBFF.toInt().withAlpha(1f - t))
        }
        if (mood == Mood.SAD) drop(31f, -58f + (clock % 90) / 90f * 14f, 3f, 0xFF9ADBFF.toInt())
        if (mood == Mood.SLEEP) {
            for (i in 0..2) {
                val t = ((clock + i * 40) % 120) / 120f
                val sx = 34f + 14f * t
                val sy = -84f - 24f * t
                val k = 3f + 3.5f * t
                pen.polyLine(2f, WHITE.withAlpha(sin(t * PI.toFloat())), sx, sy, sx + k, sy, sx, sy + k, sx + k, sy + k)
            }
        }
    }

    private fun drop(x: Float, y: Float, r: Float, color: Int) {
        pen.dot(x, y, r, color)
        pen.poly(color, x - r * 0.86f, y - r * 0.5f, x, y - r * 2.1f, x + r * 0.86f, y - r * 0.5f)
    }

    private fun Int.withAlpha(a: Float) = Palette.withAlpha(this, a)
}

internal val SIDES = floatArrayOf(-1f, 1f)
