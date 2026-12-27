package com.personal.tilesurge.ui

import android.graphics.Canvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** How a boss is standing right now. */
class BossPose(
    /** 1 just after a blow, fading to 0. */
    val hurt: Float = 0f,
    /** 0..1: how close its next attack is. */
    val wind: Float = 0f,
    val rage: Boolean = false,
    /** 0 standing, 1 flat out. */
    val down: Float = 0f,
    /** 1 as it lets an attack go, fading to 0. */
    val strike: Float = 0f,
)

/**
 * The twelve bosses, one to a world, drawn from plain shapes in a box about 100 units across.
 * [draw] stands one on the point ([x], [y]), [size] tall.
 */
class BossArt {
    private val pen = Pen()

    private companion object {
        const val INK = 0xFF1B1730.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val RED = 0xFFFF4B4B.toInt()
        const val CREAM = 0xFFFFF3D9.toInt()
        const val COBALT = 0xFF2456B8.toInt()
        const val OCHRE = 0xFFF0AE2B.toInt()
    }

    fun draw(c: Canvas, world: Int, x: Float, y: Float, size: Float, clock: Int, pose: BossPose = BossPose()) {
        c.save()
        val shake = pose.hurt * sin(clock * 2.1f) * 5f + pose.wind * pose.wind * pose.wind * sin(clock * 1.3f) * 1.6f
        c.translate(x + shake * size / 100f, y)
        c.scale(size / 100f, size / 100f)
        pen.c = c
        pen.tint = pose.hurt * 0.75f
        pen.tintColor = WHITE
        pen.oval(0f, 0f, 36f, 5f, 0x46000000)
        // it breathes, crouches as the attack comes on, and lunges when it lets go
        val breath = sin(clock * 0.06f) * 0.015f
        val crouch = pose.wind * 0.07f
        val lunge = pose.strike * 0.14f
        if (pose.down > 0f) {
            c.translate(0f, -6f * sin(pose.down * PI.toFloat()))
            c.rotate(82f * pose.down, 0f, -12f)
        }
        c.scale(1f + breath + crouch - lunge * 0.4f, 1f - breath - crouch + lunge)
        when (world) {
            1 -> stump(clock, pose)
            2 -> chimney(clock, pose)
            3 -> bull(clock, pose)
            4 -> snowBeast(clock, pose)
            5 -> bee(clock, pose)
            6 -> boiler(clock, pose)
            7 -> octopus(clock, pose)
            8 -> beetle(clock, pose)
            9 -> owl(clock, pose)
            10 -> crystal(clock, pose)
            11 -> cloud(clock, pose)
            else -> eclipse(clock, pose)
        }
        pen.tint = 0f
        c.restore()
        if (pose.down >= 1f) stars(c, x, y, size, clock)
    }

    /** Little stars going round over a beaten boss. */
    private fun stars(c: Canvas, x: Float, y: Float, size: Float, clock: Int) {
        pen.c = c
        for (i in 0..2) {
            val a = clock * 0.08f + i * 2.094f
            pen.star(x + size * 0.12f + cos(a) * size * 0.24f, y - size * 0.62f + sin(a) * size * 0.06f, size * 0.055f, size * 0.024f, 5, OCHRE)
        }
    }

    /**
     * A pair of eyes with heavy brows, the part all of them share.
     * @param r the size of the whites
     * @param gap from the middle to each eye
     */
    private fun eyes(y: Float, gap: Float, r: Float, pose: BossPose, clock: Int, brow: Int = INK, white: Int = WHITE, pupil: Int = INK) {
        for (s in SIDES) {
            val x = s * gap
            if (pose.down > 0.4f) {
                // out cold
                pen.line(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, r * 0.34f, brow)
                pen.line(x + r * 0.6f, y - r * 0.6f, x - r * 0.6f, y + r * 0.6f, r * 0.34f, brow)
                continue
            }
            if (pose.hurt > 0.35f) {
                // screwed up tight
                pen.polyLine(r * 0.34f, brow, x + s * r * 0.8f, y - r * 0.6f, x - s * r * 0.5f, y, x + s * r * 0.8f, y + r * 0.6f)
                continue
            }
            val blink = clock % 230 in 0..5
            pen.dot(x, y, r, if (pose.rage) 0xFFFFE27A.toInt() else white)
            if (blink) {
                pen.line(x - r, y, x + r, y, r * 0.4f, brow)
            } else {
                // it looks down and to the left, at the player's side
                pen.dot(x - r * 0.28f, y + r * 0.14f, r * (if (pose.rage) 0.36f else 0.5f), if (pose.rage) 0xFFC2182B.toInt() else pupil)
                pen.dot(x - r * 0.44f, y - r * 0.06f, r * 0.16f, WHITE)
            }
            // the brow comes down as it winds up
            val drop = r * (0.15f + 0.35f * pose.wind + (if (pose.rage) 0.25f else 0f))
            pen.line(x + s * r * 1.15f, y - r * 1.25f, x - s * r * 0.95f, y - r * 1.05f + drop, r * 0.42f, brow)
        }
    }

    private fun grin(y: Float, w: Float, h: Float, pose: BossPose, teeth: Int = WHITE, dark: Int = 0xFF46182B.toInt()) {
        val open = h * (0.7f + 0.3f * pose.wind + 0.8f * pose.strike)
        if (pose.down > 0.4f || pose.hurt > 0.35f) {
            pen.oval(0f, y + h * 0.4f, w * 0.34f, h * 0.55f, dark)
            return
        }
        pen.chord(0f, y, w, open, 0f, 180f, dark)
        for (i in -1..1) pen.poly(teeth, i * w * 0.5f - w * 0.16f, y, i * w * 0.5f + w * 0.16f, y, i * w * 0.5f, y + open * 0.42f)
    }

    // ---- 1 Old Stumpy: a tree stump with a mossy cap
    private fun stump(clock: Int, p: BossPose) {
        val bark = 0xFF9A6540.toInt()
        val dark = 0xFF6B4229.toInt()
        for (s in SIDES) pen.poly(dark, s * 22f, -18f, s * 42f, 0f, s * 14f, 0f)
        pen.shape(dark) { moveTo(-31f, 0f); cubicTo(-27f, -20f, -27f, -40f, -28f, -66f); lineTo(28f, -66f); cubicTo(27f, -40f, 27f, -20f, 31f, 0f); close() }
        pen.shape(bark) { moveTo(-27f, -1f); cubicTo(-23f, -20f, -24f, -40f, -25f, -66f); lineTo(22f, -66f); cubicTo(21f, -40f, 21f, -20f, 24f, -1f); close() }
        for (x in floatArrayOf(-17f, 15f)) pen.line(x, -14f, x + 1f, -4f, 2.4f, dark)
        // branches for arms
        for (s in SIDES) {
            val lift = -12f - 10f * p.wind - 14f * p.strike + sin(clock * 0.07f + s) * 2f
            pen.line(s * 24f, -34f, s * 42f, -34f + lift, 6f, dark)
            pen.line(s * 34f, -34f + lift * 0.55f, s * 44f, -30f + lift * 0.3f, 4f, dark)
            pen.oval(s * 45f, -38f + lift, 6f, 3.6f, 0xFF7CC45C.toInt())
        }
        // moss, and the rings on top
        pen.oval(0f, -66f, 29f, 9f, dark)
        pen.oval(0f, -67f, 26f, 7.4f, 0xFFE0B982.toInt())
        pen.ring(0f, -67f, 17f, 4.6f, 1.6f, bark)
        pen.ring(0f, -67f, 8f, 2.2f, 1.6f, bark)
        for (i in 0..4) pen.dot(-26f + i * 13f, -61f + (i % 2) * 3f, 6.6f, 0xFF5FA846.toInt())
        for (i in 0..3) pen.dot(-20f + i * 13f, -63f + (i % 2) * 2f, 4.2f, 0xFF8BD162.toInt())
        // a clover on a stalk
        val sway = sin(clock * 0.05f) * 3f
        pen.line(8f, -69f, 9f + sway, -84f, 2.2f, 0xFF5FA846.toInt())
        for (a in 0..2) pen.dot(9f + sway + cos(a * 2.094f - 1.57f) * 5f, -88f + sin(a * 2.094f - 1.57f) * 5f, 4.8f, 0xFF7CC45C.toInt())
        eyes(-42f, 11f, 8f, p, clock, dark)
        grin(-26f, 13f, 12f, p, CREAM)
    }

    // ---- 2 Sootsworth: a brick chimney in a top hat of smoke
    private fun chimney(clock: Int, p: BossPose) {
        val brick = 0xFFB5533C.toInt()
        val dark = 0xFF7E3427.toInt()
        val puff = (clock % 100) / 100f
        for (i in 0..3) {
            val t = (puff + i / 4f) % 1f
            pen.dot(sin(t * 6f + i) * 8f, -84f - t * 24f, 7f + t * 9f, Palette.withAlpha(0xFF5B5668.toInt(), (1f - t) * 0.85f))
        }
        pen.rect(-26f, -72f, 26f, 0f, dark, 4f)
        pen.rect(-24f, -72f, 21f, -2f, brick, 3f)
        for (r in 0..6) {
            val y = -12f - r * 10f
            pen.line(-23f, y, 20f, y, 1.4f, dark)
            for (k in 0..2) {
                val bx = -14f + k * 15f + (if (r % 2 == 0) 0f else 7f)
                if (bx < 20f) pen.line(bx, y, bx, y + 9f, 1.4f, dark)
            }
        }
        pen.rect(-32f, -82f, 32f, -70f, dark, 3f)
        pen.rect(-30f, -82f, 28f, -73f, 0xFFD2694D.toInt(), 3f)
        for (s in SIDES) {
            val reach = 14f + 6f * p.strike
            pen.line(s * 24f, -30f, s * (26f + reach), -26f - 12f * p.wind, 6f, 0xFF4A4557.toInt())
            pen.dot(s * (28f + reach), -26f - 12f * p.wind, 5.6f, 0xFF35313F.toInt())
        }
        pen.rect(-20f, -52f, 20f, -30f, 0xFF3A2530.toInt(), 8f)
        eyes(-41f, 9.5f, 7f, p, clock, 0xFF241018.toInt(), 0xFFFFD46B.toInt())
        // a grate for a mouth, with the fire behind it
        pen.rect(-15f, -22f, 15f, -8f, 0xFF2A1520.toInt(), 4f)
        val glow = 0.6f + 0.4f * sin(clock * 0.2f)
        pen.rect(-12f, -19f + 4f * (1f - p.wind), 12f, -9f, Palette.mix(0xFFE4572E.toInt(), 0xFFFFC53D.toInt(), glow), 3f)
        for (i in -1..1) pen.line(i * 7f, -21f, i * 7f, -9f, 2.4f, 0xFF2A1520.toInt())
    }

    // ---- 3 Don Baldosa: a little ceramic bull, glazed like a painted tile
    private fun bull(clock: Int, p: BossPose) {
        val shade = 0xFFD9CBB0.toInt()
        // legs and body
        for (x in floatArrayOf(-20f, -8f, 10f, 22f)) {
            pen.rect(x - 5f, -16f, x + 5f, 0f, shade, 3f)
            pen.rect(x - 5f, -5f, x + 5f, 0f, COBALT, 2f)
        }
        val swish = sin(clock * 0.09f) * 8f
        pen.stroke(3.4f, COBALT) { moveTo(30f, -36f); quadTo(46f, -36f, 42f + swish * 0.4f, -14f + swish * 0.2f) }
        pen.dot(42f + swish * 0.4f, -12f + swish * 0.2f, 4.4f, COBALT)
        pen.oval(2f, -30f, 32f, 20f, shade)
        pen.oval(1f, -32f, 31f, 19f, CREAM)
        // the painting on its flank
        for (k in 0..3) {
            val a = k * PI.toFloat() / 2f
            pen.oval(20f + cos(a) * 6f, -33f + sin(a) * 6f, 4f, 4f, COBALT)
        }
        pen.dot(20f, -33f, 3.4f, OCHRE)
        // a paw at the ground before it charges
        val nod = 5f * p.wind + 8f * p.strike
        val c = pen.c
        c.save()
        c.translate(-6f - 6f * p.strike, nod)
        for (s in SIDES) {
            pen.shape(shade) { moveTo(s * 18f, -62f); quadTo(s * 42f, -64f, s * 38f, -86f); quadTo(s * 30f, -72f, s * 14f, -72f); close() }
            pen.shape(OCHRE) { moveTo(s * 37f, -78f); lineTo(s * 38f, -86f); lineTo(s * 33f, -79f); close() }
            pen.oval(s * 28f, -56f, 8f, 4.6f, shade)
        }
        pen.oval(0f, -53f, 25f, 22f, shade)
        pen.oval(0f, -54.5f, 24f, 21f, CREAM)
        // a tile on the forehead
        pen.poly(COBALT, 0f, -77f, 8f, -69f, 0f, -61f, -8f, -69f)
        pen.star(0f, -69f, 5.4f, 2f, 4, OCHRE)
        eyes(-55f, 11f, 6.6f, p, clock, COBALT)
        pen.oval(0f, -40f, 14f, 9f, 0xFFE9A28F.toInt())
        for (s in SIDES) pen.oval(s * 5.4f, -41f, 2.4f, 3f, 0xFF8E4438.toInt())
        pen.arc(0f, -35.5f, 4.6f, 4.6f, -10f, 200f, 2f, OCHRE)
        // steam when it means it
        if (p.wind > 0.6f || p.rage) for (s in SIDES) {
            val t = (clock % 24) / 24f
            pen.dot(s * (12f + 16f * t), -40f - 4f * t, 2f + 4f * t, Palette.withAlpha(WHITE, 0.8f * (1f - t)))
        }
        c.restore()
    }

    // ---- 4 Brumble: a heap of snow with a scarf
    private fun snowBeast(clock: Int, p: BossPose) {
        val snow = 0xFFEAF4FF.toInt()
        val shade = 0xFFB3D0EE.toInt()
        for (s in SIDES) {
            val lift = -8f - 22f * p.wind - 14f * p.strike
            pen.line(s * 28f, -34f, s * 43f, -34f + lift, 15f, shade)
            pen.dot(s * 44f, -36f + lift, 9.6f, snow)
            for (k in -1..1) pen.poly(0xFF8FC7F2.toInt(), s * 44f + k * 5f - 2f, -44f + lift, s * 44f + k * 5f + 2f, -44f + lift, s * 44f + k * 5f, -51f + lift)
        }
        pen.shape(shade) { moveTo(-36f, 0f); cubicTo(-42f, -34f, -30f, -78f, 0f, -80f); cubicTo(30f, -78f, 42f, -34f, 36f, 0f); close() }
        pen.shape(snow) { moveTo(-33f, -2f); cubicTo(-38f, -34f, -28f, -76f, -2f, -78f); cubicTo(24f, -76f, 34f, -34f, 29f, -2f); close() }
        // tufts
        for (i in 0..3) pen.poly(snow, -22f + i * 12f, -72f + abs(i - 1.5f) * 4f, -16f + i * 12f, -86f + abs(i - 1.5f) * 6f, -8f + i * 12f, -72f + abs(i - 1.5f) * 4f)
        for (s in SIDES) pen.poly(0xFF7FB6E6.toInt(), s * 16f, -70f, s * 30f, -88f, s * 27f, -62f)
        pen.oval(0f, -50f, 23f, 17f, 0xFF9CC6EC.toInt())
        eyes(-54f, 10f, 7.6f, p, clock, 0xFF28507E.toInt())
        grin(-42f, 13f, 11f, p)
        // the scarf
        pen.rect(-31f, -30f, 28f, -21f, 0xFFD8434E.toInt(), 5f)
        val flap = sin(clock * 0.1f) * 3f
        pen.poly(0xFFB12F3C.toInt(), 10f, -25f, 21f, -25f, 23f + flap, -6f, 12f + flap, -6f)
        for (i in 0..2) pen.line(-22f + i * 14f, -29f, -19f + i * 14f, -22f, 3f, 0xFFFFB4B0.toInt())
    }

    // ---- 5 Bumblethud: a very large bee with a very small crown
    private fun bee(clock: Int, p: BossPose) {
        val hover = sin(clock * 0.12f) * 4f - 12f
        val c = pen.c
        c.save()
        c.translate(0f, hover)
        val beat = sin(clock * 1.7f)
        for (s in SIDES) {
            pen.oval(s * 28f, -62f - beat * 5f, 21f, 12f + beat * 4f, 0x99DDF3FF.toInt())
            pen.oval(s * 25f, -44f + beat * 3f, 14f, 8f + beat * 2f, 0x80DDF3FF.toInt())
        }
        // the sting swings forward as it winds up
        pen.poly(0xFF4A3420.toInt(), -5f, -10f, 5f, -10f, -8f * p.wind - 10f * p.strike, 6f + 4f * p.strike)
        pen.oval(0f, -36f, 32f, 29f, 0xFFC98414.toInt())
        pen.oval(-1f, -37.5f, 31f, 27.5f, 0xFFFFC83A.toInt())
        pen.chord(0f, -36f, 31f, 28f, 25f, 130f, 0xFF4A3420.toInt())
        pen.chord(0f, -38f, 29f, 24f, 42f, 96f, 0xFFFFC83A.toInt())
        for (s in SIDES) pen.oval(s * 21f, -31f, 5f, 3.4f, 0x99FF8A5C.toInt())
        for (s in SIDES) {
            pen.stroke(2.6f, 0xFF4A3420.toInt()) { moveTo(s * 9f, -62f); quadTo(s * 13f, -78f, s * 22f, -76f) }
            pen.dot(s * 23f, -76f, 3.8f, 0xFF4A3420.toInt())
        }
        // the crown
        pen.poly(0xFFFFE9A6.toInt(), -10f, -64f, -12f, -76f, -5f, -70f, 0f, -79f, 5f, -70f, 12f, -76f, 10f, -64f)
        pen.dot(0f, -68f, 2.2f, RED)
        eyes(-43f, 11.5f, 8.2f, p, clock, 0xFF4A3420.toInt())
        grin(-30f, 9f, 7f, p, CREAM)
        c.restore()
    }

    // ---- 6 Boilerplate: a walking boiler
    private fun boiler(clock: Int, p: BossPose) {
        val steel = 0xFF7F8CA3.toInt()
        val dark = 0xFF4C566B.toInt()
        for (s in SIDES) {
            pen.rect(s * 16f - 7f, -14f, s * 16f + 7f, 0f, dark, 3f)
            // piston arms
            val push = 8f * p.wind + 10f * p.strike
            pen.line(s * 28f, -40f, s * 40f, -40f + push, 7f, dark)
            pen.rect(s * 41f - 8f, -40f + push, s * 41f + 8f, -26f + push, steel, 4f)
            pen.rect(s * 41f - 8f, -30f + push, s * 41f + 8f, -26f + push, OCHRE, 2f)
        }
        // chimney pipes, puffing
        for (k in 0..1) {
            val x = -13f + k * 26f
            pen.rect(x - 5f, -88f, x + 5f, -68f, dark, 2f)
            pen.rect(x - 7f, -90f, x + 7f, -85f, steel, 2f)
            val t = ((clock + k * 25) % 50) / 50f
            pen.dot(x, -92f - 14f * t, 3f + 6f * t, Palette.withAlpha(0xFFE8ECF5.toInt(), 0.7f * (1f - t)))
        }
        pen.rect(-32f, -72f, 32f, -10f, dark, 16f)
        pen.rect(-31f, -72f, 28f, -13f, steel, 15f)
        pen.rect(-24f, -69f, -10f, -66f, 0x66FFFFFF, 2f)
        for (s in SIDES) for (y in floatArrayOf(-62f, -20f)) pen.dot(s * 23f, y, 2.4f, dark)
        // the pressure gauge climbs to the red as the attack comes on
        pen.dot(18f, -24f, 7.4f, CREAM)
        pen.arc(18f, -24f, 5.4f, 5.4f, -40f, 60f, 2f, RED)
        val a = Math.toRadians(150.0 + 220.0 * p.wind).toFloat()
        pen.line(18f, -24f, 18f + cos(a) * 5f, -24f + sin(a) * 5f, 1.6f, INK)
        pen.rect(-22f, -58f, 22f, -38f, 0xFF2D3446.toInt(), 9f)
        eyes(-48f, 10f, 6.6f, p, clock, 0xFF161B28.toInt(), 0xFFFFB13D.toInt(), 0xFF6B2A0A.toInt())
        // the furnace door
        pen.rect(-20f, -31f, 8f, -16f, 0xFF2D3446.toInt(), 4f)
        val glow = 0.5f + 0.5f * sin(clock * 0.24f)
        pen.rect(-17f, -28f, 5f, -18f, Palette.mix(0xFFE4572E.toInt(), 0xFFFFD25E.toInt(), glow * (0.4f + 0.6f * p.wind)), 3f)
        for (i in 0..2) pen.line(-13f + i * 7f, -29f, -13f + i * 7f, -17f, 2f, 0xFF2D3446.toInt())
    }

    // ---- 7 Captain Blot: an octopus with a hat
    private fun octopus(clock: Int, p: BossPose) {
        val skin = 0xFFE0669B.toInt()
        val dark = 0xFFA53F74.toInt()
        for (i in 0..5) {
            val s = if (i < 3) -1f else 1f
            val k = (i % 3)
            val wave = sin(clock * 0.08f + i * 1.1f) * 4f
            val far = 16f + k * 11f + 6f * p.strike
            val up = (if (k == 2) 18f * p.wind + 10f * p.strike else 0f)
            pen.stroke(9.5f - k, dark) { moveTo(s * 8f, -22f); quadTo(s * (far * 0.8f), -26f - k * 3f - up, s * far, -4f + wave * 0.4f - up) }
            pen.stroke(7f - k, skin) { moveTo(s * 8f, -23f); quadTo(s * (far * 0.8f), -27f - k * 3f - up, s * far, -5f + wave * 0.4f - up) }
            pen.dot(s * far, -4f + wave * 0.4f - up, 4.6f - k * 0.5f, 0xFFFFB3CF.toInt())
        }
        pen.oval(0f, -48f, 30f, 32f, dark)
        pen.oval(-1f, -49.5f, 29f, 30.5f, skin)
        for (d in arrayOf(floatArrayOf(-18f, -62f, 4f), floatArrayOf(-23f, -52f, 2.6f), floatArrayOf(19f, -36f, 3.4f))) pen.dot(d[0], d[1], d[2], 0xFFF59BC0.toInt())
        // the captain's hat
        pen.shape(0xFF24315E.toInt()) { moveTo(-27f, -70f); quadTo(0f, -96f, 27f, -70f); close() }
        pen.rect(-29f, -73f, 29f, -67f, 0xFF16204A.toInt(), 3f)
        pen.star(0f, -78f, 6f, 2.6f, 5, OCHRE)
        eyes(-50f, 11f, 8.6f, p, clock, dark)
        // it blows ink
        val o = 4f + 3f * p.wind + 4f * p.strike
        pen.oval(0f, -32f, o, o * 0.9f, 0xFF3B1238.toInt())
        pen.ring(0f, -32f, o + 1.4f, o * 0.9f + 1.4f, 2f, dark)
        if (p.wind > 0.7f) pen.dot(0f, -24f + (clock % 20) * 0.6f, 2.4f, 0xFF231338.toInt())
    }

    // ---- 8 Scarabash: a beetle with a sunny shell
    private fun beetle(clock: Int, p: BossPose) {
        val shell = 0xFF2BA58F.toInt()
        val dark = 0xFF14695E.toInt()
        for (s in SIDES) for (k in 0..2) {
            val step = sin(clock * 0.14f + k * 2f + s) * 2f
            pen.polyLine(4.6f, 0xFF3B2C4A.toInt(), s * 18f, -24f + k * 5f, s * (34f + k * 3f), -30f + k * 9f + step, s * (38f + k * 3f), 0f)
        }
        // the shell lifts as it winds up, and shows the wings
        val lift = 6f * p.wind + 8f * p.strike
        for (s in SIDES) {
            pen.shape(dark) { moveTo(0f, -84f - lift); cubicTo(s * (40f + lift), -84f, s * (42f + lift), -26f, s * (8f + lift), -14f); lineTo(0f, -20f); close() }
            pen.shape(shell) { moveTo(s * 1f, -82f - lift); cubicTo(s * (36f + lift), -81f, s * (38f + lift), -28f, s * (8f + lift), -17f); lineTo(s * 1f, -22f); close() }
            pen.shape(0x55FFFFFF) { moveTo(s * 10f, -74f - lift); quadTo(s * 27f, -66f, s * 28f, -48f); quadTo(s * 20f, -62f, s * 10f, -66f - lift); close() }
        }
        pen.dot(0f, -66f - lift, 9f, OCHRE)
        for (i in 0..7) {
            val a = i * 0.785f + clock * 0.01f
            pen.line(cos(a) * 11f, -66f - lift + sin(a) * 11f, cos(a) * 15f, -66f - lift + sin(a) * 15f, 2.4f, OCHRE)
        }
        // the head, with its horn
        pen.oval(0f, -26f, 23f, 18f, 0xFF2E2340.toInt())
        pen.oval(0f, -27.5f, 22f, 16.5f, 0xFF57437A.toInt())
        pen.shape(0xFFCDB8EE.toInt()) { moveTo(-5f, -42f); quadTo(-4f, -58f - 6f * p.strike, 6f, -62f - 6f * p.strike); quadTo(4f, -50f, 6f, -42f); close() }
        eyes(-29f, 10.5f, 7.4f, p, clock, 0xFF1D1430.toInt())
        grin(-19f, 10f, 8f, p, OCHRE)
    }

    // ---- 9 Hootenanny: an owl with lantern eyes
    private fun owl(clock: Int, p: BossPose) {
        val coat = 0xFF6A4FA3.toInt()
        val dark = 0xFF43306F.toInt()
        for (s in SIDES) {
            val open = 14f * p.wind + 26f * p.strike + sin(clock * 0.05f) * 1.5f
            pen.shape(dark) { moveTo(s * 20f, -62f); quadTo(s * (38f + open), -52f - open * 0.6f, s * (32f + open * 0.7f), -10f - open * 0.5f); quadTo(s * 24f, -16f, s * 18f, -14f); close() }
            for (k in 0..1) pen.line(s * (25f + open * 0.4f + k * 3f), -40f + k * 9f - open * 0.3f, s * (29f + open * 0.6f), -28f + k * 9f - open * 0.4f, 2.6f, 0xFF8E74C9.toInt())
            for (k in -1..1) pen.oval(s * 10f + k * 4.6f, -1.5f, 2.6f, 4f, OCHRE)
        }
        pen.shape(dark) { moveTo(-29f, -20f); cubicTo(-34f, -60f, -30f, -76f, -30f, -94f); quadTo(-14f, -80f, 0f, -80f); quadTo(14f, -80f, 30f, -94f); cubicTo(30f, -76f, 34f, -60f, 29f, -20f); cubicTo(24f, 2f, -24f, 2f, -29f, -20f); close() }
        pen.shape(coat) { moveTo(-27f, -21f); cubicTo(-31f, -60f, -28f, -74f, -27f, -88f); quadTo(-13f, -77f, 0f, -77f); quadTo(13f, -77f, 26f, -88f); cubicTo(27f, -74f, 30f, -60f, 26f, -21f); cubicTo(21f, -1f, -22f, -1f, -27f, -21f); close() }
        pen.oval(0f, -20f, 17f, 17f, 0xFFD9C6F2.toInt())
        for (r in 0..2) for (k in 0..2 - r % 2) pen.arc(-9f + k * 9f + (r % 2) * 4.5f, -29f + r * 9f, 4f, 3.4f, 10f, 160f, 1.8f, coat)
        // great round lantern eyes
        val glow = 0.75f + 0.25f * sin(clock * 0.08f) + 0.3f * p.wind
        for (s in SIDES) {
            pen.dot(s * 13f, -56f, 16.5f, Palette.withAlpha(0xFFFFD978.toInt(), 0.25f * glow))
            pen.dot(s * 13f, -56f, 13f, dark)
        }
        eyes(-56f, 13f, 10.6f, p, clock, 0xFF2A1D4C.toInt(), 0xFFFFE08A.toInt())
        pen.poly(OCHRE, -4.4f, -47f, 4.4f, -47f, 0f, -38f - 2f * p.strike)
    }

    // ---- 10 Big Facet: a pile of living crystal
    private fun crystal(clock: Int, p: BossPose) {
        val mid = 0xFF6FB7F2.toInt()
        val light = 0xFFBFE6FF.toInt()
        val deep = 0xFF3C6FC0.toInt()
        val pink = 0xFFE38BE8.toInt()
        // spikes behind
        val grow = 5f * p.wind + 9f * p.strike
        for (s in SIDES) {
            pen.poly(pink, s * 10f, -50f, s * (30f + grow * 0.5f), -90f - grow, s * 30f, -44f)
            pen.poly(0xFFB65FC4.toInt(), s * 20f, -48f, s * (30f + grow * 0.5f), -90f - grow, s * 30f, -44f)
        }
        // arms of loose crystal
        for (s in SIDES) {
            val y = -30f + sin(clock * 0.06f + s) * 3f - 12f * p.wind
            pen.poly(deep, s * 36f, y - 10f, s * 47f, y, s * 40f, y + 13f, s * 31f, y + 3f)
            pen.poly(mid, s * 36f, y - 10f, s * 41f, y + 1f, s * 40f, y + 13f, s * 31f, y + 3f)
        }
        // body: facets
        pen.poly(deep, -30f, -12f, -34f, -46f, -14f, -76f, 14f, -76f, 34f, -46f, 30f, -12f, 14f, 0f, -14f, 0f)
        pen.poly(mid, -30f, -12f, -34f, -46f, -14f, -76f, -8f, -44f, -14f, 0f)
        pen.poly(light, -14f, -76f, 14f, -76f, 9f, -46f, -8f, -44f)
        pen.poly(0xFF5B9CE4.toInt(), 14f, -76f, 34f, -46f, 9f, -46f)
        pen.poly(0xFF4E88D6.toInt(), -8f, -44f, 9f, -46f, 14f, 0f, -14f, 0f)
        pen.poly(0x66FFFFFF, -24f, -50f, -15f, -66f, -13f, -48f)
        // a glint runs over it now and then
        val g = (clock % 150) / 150f
        if (g < 0.3f) pen.star(-20f + g * 130f, -66f + g * 60f, 8f * sin(g / 0.3f * PI.toFloat()), 1.6f, 4, WHITE)
        pen.rect(-22f, -48f, 22f, -27f, 0xFF24407E.toInt(), 6f)
        eyes(-37f, 10.5f, 7.2f, p, clock, 0xFF14264F.toInt(), 0xFFE6F6FF.toInt())
        pen.polyLine(3f, 0xFF14264F.toInt(), -10f, -17f, -5f, -13f - 3f * p.strike, 0f, -17f, 5f, -13f - 3f * p.strike, 10f, -17f)
    }

    // ---- 11 Thunderhead: a storm cloud with a temper
    private fun cloud(clock: Int, p: BossPose) {
        val c = pen.c
        val hover = sin(clock * 0.05f) * 3f
        val dark = Palette.mix(0xFF4A5674.toInt(), 0xFF2A2F4C.toInt(), p.wind)
        val face = Palette.mix(0xFF7C8AAE.toInt(), 0xFF4B5479.toInt(), p.wind)
        c.save()
        c.translate(0f, hover)
        // bolts underneath, the size of them says how close the next attack is
        for (i in -1..1) {
            val k = 0.55f + 0.45f * p.wind + 0.6f * p.strike
            val x = i * 19f
            val on = (clock / 7 + i) % 5 != 0
            pen.poly(if (on) 0xFFFFD84D.toInt() else 0xFFFFF6C9.toInt(), x + 3f, -25f, x - 5f, -25f + 14f * k, x, -25f + 14f * k, x - 4f, -25f + 25f * k, x + 7f, -25f + 10f * k, x + 1.5f, -25f + 10f * k, x + 7f, -25f)
        }
        val puffs = arrayOf(floatArrayOf(-28f, -38f, 15f), floatArrayOf(28f, -38f, 15f), floatArrayOf(-14f, -56f, 19f), floatArrayOf(13f, -58f, 21f), floatArrayOf(0f, -38f, 21f), floatArrayOf(0f, -70f, 14f))
        for (q in puffs) pen.dot(q[0], q[1] + 2f, q[2] + 1.6f, dark)
        for (q in puffs) pen.dot(q[0] - 1f, q[1], q[2], face)
        pen.oval(-12f, -68f, 9f, 5f, 0x40FFFFFF)
        eyes(-50f, 12f, 8.2f, p, clock, 0xFF1B2038.toInt())
        grin(-37f, 13f, 9f, p)
        c.restore()
        // rain
        for (i in 0..4) {
            val t = ((clock * 2 + i * 23) % 60) / 60f
            pen.line(-26f + i * 13f, -20f + 18f * t, -28f + i * 13f, -14f + 18f * t, 2f, Palette.withAlpha(0xFF9ADBFF.toInt(), 1f - t))
        }
    }

    // ---- 12 The Eclipse: a dark moon with a burning rim
    private fun eclipse(clock: Int, p: BossPose) {
        val c = pen.c
        c.save()
        c.translate(0f, sin(clock * 0.04f) * 4f - 6f)
        val turn = clock * 0.35f
        val flare = 6f * p.wind + 10f * p.strike + sin(clock * 0.11f) * 1.5f
        pen.star(0f, -46f, 47f + flare, 34f, 14, if (p.rage) 0xFFFF5A3C.toInt() else 0xFFFF9A3D.toInt(), turn)
        pen.star(0f, -46f, 42f + flare * 0.6f, 33f, 14, 0xFFFFD25E.toInt(), -turn)
        pen.dot(0f, -46f, 35f, 0xFFFFF0C2.toInt())
        pen.dot(0f, -46f, 33f, 0xFF1A1238.toInt())
        pen.dot(-3f, -48f, 29.5f, 0xFF2C1F5C.toInt())
        for (d in arrayOf(floatArrayOf(-19f, -62f, 5f), floatArrayOf(18f, -28f, 6f), floatArrayOf(-22f, -34f, 3f), floatArrayOf(17f, -66f, 3.4f))) pen.dot(d[0], d[1], d[2], 0xFF3E2C7C.toInt())
        eyes(-51f, 11.5f, 8.6f, p, clock, 0xFFFFB13D.toInt(), 0xFFFFE9A6.toInt(), 0xFF7A1030.toInt())
        grin(-36f, 16f, 12f, p, 0xFFFFE9A6.toInt(), 0xFF0C0720.toInt())
        // little moons that swing round it
        for (i in 0..2) {
            val a = clock * 0.03f + i * 2.094f
            pen.dot(cos(a) * 45f, -46f + sin(a) * 15f, 5f, 0xFFB9A6F2.toInt())
            pen.dot(cos(a) * 45f - 1.4f, -47.4f + sin(a) * 15f, 3f, 0xFFE4DAFF.toInt())
        }
        c.restore()
    }
}
