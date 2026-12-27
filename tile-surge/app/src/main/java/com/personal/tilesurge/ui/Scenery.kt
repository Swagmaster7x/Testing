package com.personal.tilesurge.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.personal.tilesurge.core.Rng
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Something light that drifts over a scene: snow, petals, sparks. */
enum class Drift { NONE, SNOW, PETALS, EMBERS, BUBBLES, FIREFLIES, RAIN, DUST, TWINKLE }

/**
 * The pictures behind the game: one for each world, and the ones the shop sells. They are dark on purpose, so that
 * the tiles and the writing stand out.
 *
 * A scene is painted once, at half size or less, into a bitmap, and only that is drawn every frame. The last few are
 * kept, so paging through the map does not paint them again.
 */
class Scenery {
    private class Ready(val scene: Int, val w: Int, val h: Int, val picture: Bitmap)

    /** Newest last. Shared with the painting thread, so only touched while holding the lock on it. */
    private val ready = ArrayList<Ready>()
    private val stamp = Paint(Paint.FILTER_BITMAP_FLAG)
    private val spot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dst = android.graphics.RectF()

    fun drift(scene: Int): Drift = when (scene) {
        1, PATIO -> Drift.PETALS
        3 -> Drift.PETALS
        4 -> Drift.SNOW
        5 -> Drift.DUST
        2, 6 -> Drift.EMBERS
        7 -> Drift.BUBBLES
        8 -> Drift.DUST
        9 -> Drift.FIREFLIES
        10, 12, STARLIGHT, AURORA -> Drift.TWINKLE
        11 -> Drift.RAIN
        else -> Drift.NONE
    }

    /** Draws scene [scene] to fill [width] by [height], shifted sideways by [dx]. */
    fun draw(c: Canvas, scene: Int, width: Float, height: Float, dx: Float = 0f) {
        val b = picture(scene, width.toInt(), height.toInt())
        dst.set(dx, 0f, dx + width, height)
        c.drawBitmap(b, null, dst, stamp)
    }

    /**
     * Paints a scene ahead of time on a thread of its own, so that the first frame it is wanted on is not a slow one.
     */
    fun warm(scene: Int, width: Float, height: Float) {
        val w = width.toInt()
        val h = height.toInt()
        if (w <= 0 || h <= 0 || find(scene, w, h) != null) return
        PAINTERS.execute {
            if (find(scene, w, h) == null) keep(Ready(scene, w, h, paint(scene, w, h)))
        }
    }

    private fun find(scene: Int, w: Int, h: Int): Bitmap? = synchronized(ready) {
        val i = ready.indexOfFirst { it.scene == scene && it.w == w && it.h == h }
        if (i < 0) return null
        // the one in use is the last to be dropped
        if (i != ready.size - 1) ready.add(ready.removeAt(i))
        ready.last().picture
    }

    private fun keep(r: Ready) = synchronized(ready) {
        if (ready.none { it.scene == r.scene && it.w == r.w && it.h == r.h }) {
            if (ready.size >= KEEP) ready.removeAt(0)
            ready += r
        }
    }

    private fun picture(scene: Int, w: Int, h: Int): Bitmap =
        find(scene, w, h) ?: paint(scene, w, h).also { keep(Ready(scene, w, h, it)) }

    /** A new picture of [scene], [w] by [h] or that shape at a smaller size. The caller keeps it. */
    fun paint(scene: Int, w: Int, h: Int): Bitmap {
        val shrink = max(1f, max(w, h) / MAX_SIDE)
        val b = Bitmap.createBitmap(max(1, (w / shrink).toInt()), max(1, (h / shrink).toInt()), Bitmap.Config.ARGB_8888)
        ScenePainter(Canvas(b), scene, b.width.toFloat(), b.height.toFloat()).paint()
        // hands it to the graphics chip now, and not on the frame that first shows it
        b.prepareToDraw()
        return b
    }

    /** The light things in the air. Drawn afresh every frame, so there are not many of them. */
    fun drawDrift(c: Canvas, scene: Int, width: Float, height: Float, clock: Int, u: Float) {
        val kind = drift(scene)
        if (kind == Drift.NONE) return
        spot.style = Paint.Style.FILL
        for (i in 0 until PIECES) {
            // each piece has its own place, pace and size, worked out from its number
            val a = (i * 0.6180340f) % 1f
            val b = (i * 0.7548777f) % 1f
            val pace = 0.5f + b
            when (kind) {
                Drift.SNOW, Drift.PETALS -> {
                    val t = (clock * 0.0011f * pace + a) % 1f
                    val x = (b * width + sin(clock * 0.012f * pace + i) * 18f * u) % width
                    spot.color = Palette.withAlpha(if (kind == Drift.SNOW) 0xFFEAF6FF.toInt() else if (scene == 1) 0xFFB8F0A8.toInt() else 0xFFFF9DB4.toInt(), 0.5f)
                    if (kind == Drift.SNOW) {
                        c.drawCircle(x, t * height, (1f + 1.6f * a) * u, spot)
                    } else {
                        c.save()
                        c.rotate(clock * pace + i * 40f, x, t * height)
                        c.drawOval(x - 3.4f * u, t * height - 1.8f * u, x + 3.4f * u, t * height + 1.8f * u, spot)
                        c.restore()
                    }
                }
                Drift.EMBERS, Drift.BUBBLES -> {
                    val t = 1f - (clock * 0.0014f * pace + a) % 1f
                    val x = b * width + sin(clock * 0.02f * pace + i) * 10f * u
                    if (kind == Drift.EMBERS) {
                        spot.color = Palette.withAlpha(0xFFFFA04D.toInt(), 0.65f * t)
                        c.drawCircle(x, t * height, (0.8f + a) * u, spot)
                    } else {
                        spot.color = 0x3AC9F2FF
                        c.drawCircle(x, t * height, (2f + 4f * a) * u, spot)
                        spot.color = 0x66FFFFFF
                        c.drawCircle(x - (0.7f + 1.3f * a) * u, t * height - (0.7f + 1.3f * a) * u, (0.6f + a) * u, spot)
                    }
                }
                Drift.FIREFLIES, Drift.DUST -> {
                    val x = (a + 0.06f * sin(clock * 0.007f * pace + i)) * width
                    val y = (0.25f + 0.7f * b + 0.04f * cos(clock * 0.009f * pace + i * 2f)) * height
                    val glow = 0.5f + 0.5f * sin(clock * 0.04f * pace + i * 1.7f)
                    spot.color = Palette.withAlpha(0xFFFFE27A.toInt(), 0.16f * glow)
                    c.drawCircle(x, y, 6f * u, spot)
                    spot.color = Palette.withAlpha(0xFFFFF0B0.toInt(), 0.75f * glow)
                    c.drawCircle(x, y, 1.4f * u, spot)
                }
                Drift.TWINKLE -> {
                    val glow = sin(clock * 0.03f * pace + i * 2.1f)
                    if (glow > 0f) {
                        spot.color = Palette.withAlpha(0xFFFFFFFF.toInt(), 0.8f * glow)
                        c.drawCircle(a * width, b * height, (0.7f + 0.9f * glow) * u, spot)
                    }
                }
                Drift.RAIN -> {
                    val t = (clock * 0.018f * pace + a) % 1f
                    val x = b * width * 1.1f - t * 24f * u
                    spot.color = 0x4DAFD4FF
                    spot.strokeWidth = 1.2f * u
                    c.drawLine(x, t * height, x - 4f * u, t * height + 15f * u, spot)
                }
                Drift.NONE -> Unit
            }
        }
    }

    companion object {
        /** Scenes 1 to 12 are the worlds; 0 and below are the plain backdrops (0, -1, -2...). */
        const val PATIO = 101
        const val AURORA = 102
        const val STARLIGHT = 103

        /** The longer side of a painted scene, in pixels. It is stretched to fit: a backdrop may be a little soft. */
        private const val MAX_SIDE = 1100f
        private const val KEEP = 5
        private const val PIECES = 16

        /** One painter at a time, at a low priority: it must not take anything from the game. */
        private val PAINTERS = java.util.concurrent.Executors.newSingleThreadExecutor { job ->
            Thread(job, "scenery").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }
}

/** Paints one scene onto [c], [w] by [h]. Everything it uses is its own, so it can work on any thread. */
private class ScenePainter(c: Canvas, private val scene: Int, private val w: Float, private val h: Float) {
    private val pen = Pen().also { it.c = c }
    private val rng = Rng(scene * 977L)

    fun paint() {
        when (scene) {
            1 -> clover()
            2 -> rooftops()
            3 -> patio()
            4 -> frost()
            5 -> honey()
            6 -> ironworks()
            7 -> coral()
            8 -> dunes()
            9 -> woods()
            10 -> cavern()
            11 -> storm()
            12 -> starfall()
            Scenery.PATIO -> tiledWall()
            Scenery.AURORA -> aurora()
            Scenery.STARLIGHT -> starlight()
            else -> plain(scene)
        }
    }

    private fun rnd(): Float = rng.nextInt(10000) / 10000f

    private fun sky(vararg colors: Long) {
        val p = pen.paint
        p.style = Paint.Style.FILL
        p.color = 0xFF000000.toInt()
        p.shader = LinearGradient(0f, 0f, 0f, h, IntArray(colors.size) { colors[it].toInt() }, null, Shader.TileMode.CLAMP)
        pen.c.drawRect(0f, 0f, w, h, p)
        p.shader = null
    }

    private fun glow(x: Float, y: Float, r: Float, color: Long, alpha: Float = 1f) {
        val p = pen.paint
        val k = Palette.withAlpha(color.toInt(), alpha)
        p.style = Paint.Style.FILL
        p.color = 0xFF000000.toInt()
        p.shader = RadialGradient(x, y, r, k, k and 0x00FFFFFF, Shader.TileMode.CLAMP)
        pen.c.drawCircle(x, y, r, p)
        p.shader = null
    }

    private fun stars(n: Int, down: Float) {
        for (i in 0 until n) pen.dot(rnd() * w, rnd() * h * down, w * (0.0012f + 0.003f * rnd()), Palette.withAlpha(0xFFFFFFFF.toInt(), 0.25f + 0.5f * rnd()))
    }

    /** Rolling ground: a wavy edge about [y] of the way down, everything under it filled. */
    private fun hills(y: Float, swell: Float, waves: Float, phase: Float, color: Long) {
        pen.shape(color.toInt()) {
            moveTo(0f, h)
            var x = 0f
            while (x <= w * 1.02f) {
                val t = x / w
                lineTo(x, h * y + sin(t * waves * 6.28f + phase) * h * swell + sin(t * waves * 13f + phase * 2f) * h * swell * 0.25f)
                x += w / 60f
            }
            lineTo(w * 1.02f, h)
            close()
        }
    }

    private fun peaks(y: Float, tall: Float, n: Int, color: Long, snow: Long = 0) {
        for (i in -1..n) {
            val cx = (i + 0.5f + (rnd() - 0.5f) * 0.5f) * w / n
            val top = h * y - h * tall * (0.55f + 0.45f * rnd())
            val half = w / n * (0.8f + 0.4f * rnd())
            pen.poly(color.toInt(), cx - half, h, cx - half, h * y, cx, top, cx + half, h * y, cx + half, h)
            if (snow != 0L) {
                val k = 0.34f
                val sy = top + (h * y - top) * k
                pen.poly(snow.toInt(), cx, top, cx + half * k, sy, cx + half * k * 0.4f, sy - (sy - top) * 0.2f, cx, sy + (sy - top) * 0.12f, cx - half * k * 0.5f, sy - (sy - top) * 0.22f, cx - half * k, sy)
            }
        }
    }

    // ---- 1 Clover Hills
    private fun clover() {
        sky(0xFF14314A, 0xFF1D5560, 0xFF2E7A62, 0xFF1D5A3C)
        glow(w * 0.78f, h * 0.17f, w * 0.5f, 0xFFFFE9A8, 0.4f)
        pen.dot(w * 0.78f, h * 0.17f, w * 0.085f, 0xFFFFF0BF.toInt())
        stars(22, 0.3f)
        hills(0.56f, 0.03f, 1.1f, 0.4f, 0xFF23655A)
        hills(0.66f, 0.035f, 0.9f, 2.4f, 0xFF1D5A46)
        hills(0.78f, 0.03f, 1.3f, 4.2f, 0xFF174B36)
        hills(0.90f, 0.02f, 1.6f, 1.0f, 0xFF103A29)
        for (i in 0 until 16) {
            val x = rnd() * w
            val y = h * (0.80f + 0.19f * rnd())
            val s = w * (0.012f + 0.016f * rnd())
            pen.line(x, y, x + s * 0.3f, y + s * 3f, s * 0.35f, 0xFF2C7A4B.toInt())
            for (k in 0..2) pen.dot(x + cos(k * 2.094f - 1.57f) * s, y + sin(k * 2.094f - 1.57f) * s, s * 0.95f, 0xFF3B9A5C.toInt())
        }
    }

    // ---- 2 Rooftop Row
    private fun rooftops() {
        sky(0xFF1A1440, 0xFF3A2160, 0xFF7A3A6A, 0xFF8E4A52)
        stars(34, 0.4f)
        pen.dot(w * 0.24f, h * 0.15f, w * 0.075f, 0xFFF7E3C2.toInt())
        pen.dot(w * 0.27f, h * 0.142f, w * 0.066f, 0xFF291A4C.toInt())
        for (row in 0..2) {
            val base = 0.62f + row * 0.13f
            val color = longArrayOf(0xFF4B2A62, 0xFF36204F, 0xFF24173B)[row].toInt()
            var x = -w * 0.05f
            while (x < w) {
                val bw = w * (0.14f + 0.12f * rnd())
                val top = h * (base - 0.11f * rnd())
                pen.rect(x, top, x + bw, h, color)
                if (rng.nextInt(3) == 0) pen.rect(x, top - h * 0.008f, x + bw, top, color) else pen.poly(color, x - w * 0.012f, top, x + bw / 2f, top - h * 0.035f, x + bw + w * 0.012f, top)
                if (rng.nextInt(2) == 0) pen.rect(x + bw * 0.68f, top - h * 0.045f, x + bw * 0.82f, top, color)
                // some windows still lit
                val s = w * 0.022f
                var wy = top + s * 1.6f
                while (wy < h * (base + 0.13f)) {
                    var wx = x + s
                    while (wx < x + bw - s * 1.6f) {
                        if (rng.nextInt(3) == 0) pen.rect(wx, wy, wx + s, wy + s * 1.3f, Palette.withAlpha(0xFFFFC76B.toInt(), 0.35f + 0.15f * row))
                        wx += s * 2f
                    }
                    wy += s * 2.8f
                }
                x += bw + w * 0.008f
            }
        }
    }

    /** One painted wall tile, [s] across, with its corner at ([x], [y]). The corners join up from tile to tile. */
    private fun wallTile(x: Float, y: Float, s: Float, odd: Boolean, dim: Float) {
        val night = 0xFF10204A.toInt()
        fun k(color: Long) = Palette.mix(color.toInt(), night, dim)
        pen.rect(x, y, x + s, y + s, k(0xFFF5EAD0))
        val cx = x + s / 2f
        val cy = y + s / 2f
        for (sx in 0..1) for (sy in 0..1) {
            val c = pen.c
            c.save()
            c.clipRect(x, y, x + s, y + s)
            pen.dot(x + sx * s, y + sy * s, s * 0.34f, k(0xFF1F4FB4))
            pen.dot(x + sx * s, y + sy * s, s * 0.24f, k(0xFFF5EAD0))
            pen.dot(x + sx * s, y + sy * s, s * 0.15f, k(0xFFEBA81E))
            c.restore()
        }
        if (odd) {
            pen.star(cx, cy, s * 0.36f, s * 0.2f, 8, k(0xFFD0492C))
            pen.dot(cx, cy, s * 0.11f, k(0xFFF5EAD0))
        } else {
            for (i in 0 until 4) {
                val a = i * PI.toFloat() / 2f
                pen.dot(cx + cos(a) * s * 0.18f, cy + sin(a) * s * 0.18f, s * 0.13f, k(0xFF2E8B84))
            }
            pen.dot(cx, cy, s * 0.1f, k(0xFFEBA81E))
        }
        pen.frame(x, y, x + s, y + s, s * 0.03f, k(0xFF8FA0C4))
    }

    // ---- 3 Patio del Sol: a courtyard at dusk
    private fun patio() {
        sky(0xFF2A1A4E, 0xFF7A3358, 0xFFD0693F, 0xFFE39A4E)
        glow(w * 0.5f, h * 0.36f, w * 0.7f, 0xFFFFD98A, 0.55f)
        pen.dot(w * 0.5f, h * 0.36f, w * 0.12f, 0xFFFFE7AE.toInt())
        stars(18, 0.2f)
        // far hills with cypresses
        hills(0.52f, 0.012f, 1.2f, 0.6f, 0xFF7B3B52)
        for (i in 0..5) pen.oval(w * (0.08f + 0.17f * i), h * 0.49f, w * 0.014f, h * 0.035f, 0xFF5B2B45.toInt())
        // the white wall with its arches, dim in the evening
        val wall = 0xFF6B4560.toInt()
        val edge = 0xFF8C5D6E.toInt()
        val top = h * 0.44f
        val c = pen.c
        pen.path.rewind()
        pen.path.addRect(0f, top, w, h, android.graphics.Path.Direction.CW)
        for (i in 0..2) {
            val x0 = w * (0.05f + 0.32f * i)
            val aw = w * 0.26f
            val spring = top + h * 0.10f
            pen.path.addArc(x0, spring - aw / 2f, x0 + aw, spring + aw / 2f, 180f, 180f)
            pen.path.addRect(x0, spring - 0.5f, x0 + aw, h * 0.74f, android.graphics.Path.Direction.CCW)
        }
        pen.path.fillType = android.graphics.Path.FillType.EVEN_ODD
        pen.fillPath(wall)
        pen.path.fillType = android.graphics.Path.FillType.WINDING
        for (i in 0..2) {
            val x0 = w * (0.05f + 0.32f * i)
            val aw = w * 0.26f
            val spring = top + h * 0.10f
            pen.arc(x0 + aw / 2f, spring, aw / 2f, aw / 2f, 180f, 180f, w * 0.016f, edge)
            // a lamp in each arch
            glow(x0 + aw / 2f, spring - aw * 0.1f, w * 0.09f, 0xFFFFD98A, 0.55f)
            pen.line(x0 + aw / 2f, spring - aw / 2f, x0 + aw / 2f, spring - aw * 0.16f, w * 0.004f, edge)
            pen.rect(x0 + aw / 2f - w * 0.014f, spring - aw * 0.16f, x0 + aw / 2f + w * 0.014f, spring, 0xFFFFDF9A.toInt(), w * 0.004f)
        }
        // roof tiles along the top
        var x = 0f
        val rt = w * 0.05f
        while (x < w) {
            pen.chord(x + rt / 2f, top, rt / 2f, rt * 0.6f, 180f, 180f, 0xFF9C4534.toInt())
            x += rt
        }
        pen.rect(0f, top - 1f, w, top + h * 0.006f, 0xFF7C3329.toInt())
        // the painted tiles along the foot of the wall
        val s = w / 9f
        for (row in 0..1) for (i in 0..8) wallTile(i * s, h * 0.74f + row * s, s, (i + row) % 2 == 0, 0.48f)
        val floor = h * 0.74f + 2 * s
        pen.rect(0f, floor, w, h, 0xFF54303F.toInt())
        var y = floor
        var step = h * 0.018f
        while (y < h) {
            pen.line(0f, y, w, y, w * 0.003f, 0xFF6E4350.toInt())
            y += step
            step *= 1.3f
        }
        for (i in -6..6) pen.line(w / 2f + i * w * 0.12f, floor, w / 2f + i * w * 0.34f, h, w * 0.003f, 0xFF6E4350.toInt())
        // pots of geraniums
        for (px in floatArrayOf(0.09f, 0.91f)) {
            val cx = w * px
            val by = floor + h * 0.035f
            for (k in 0..8) pen.dot(cx + (rnd() - 0.5f) * w * 0.13f, by - h * 0.05f - rnd() * h * 0.04f, w * 0.022f, 0xFF2F6B4A.toInt())
            for (k in 0..6) pen.dot(cx + (rnd() - 0.5f) * w * 0.12f, by - h * 0.055f - rnd() * h * 0.045f, w * 0.014f, 0xFFD8465A.toInt())
            pen.poly(0xFFB05A3A.toInt(), cx - w * 0.05f, by - h * 0.035f, cx + w * 0.05f, by - h * 0.035f, cx + w * 0.035f, by, cx - w * 0.035f, by)
            pen.rect(cx - w * 0.056f, by - h * 0.042f, cx + w * 0.056f, by - h * 0.031f, 0xFFC96F48.toInt(), 2f)
        }
        c.drawColor(0x26100828)
    }

    // ---- 4 Frostfall
    private fun frost() {
        sky(0xFF0E2348, 0xFF1D4676, 0xFF4C86AE, 0xFF7FB0C8)
        stars(40, 0.35f)
        glow(w * 0.2f, h * 0.14f, w * 0.35f, 0xFFCDEBFF, 0.35f)
        pen.dot(w * 0.2f, h * 0.14f, w * 0.06f, 0xFFE8F6FF.toInt())
        peaks(0.60f, 0.26f, 3, 0xFF3A6C98, 0xFFBBDDF0)
        peaks(0.72f, 0.20f, 4, 0xFF27517C, 0xFF9CC8E2)
        hills(0.76f, 0.02f, 1.1f, 1f, 0xFF7CA9C4)
        for (i in 0 until 9) pine(rnd() * w, h * (0.80f + 0.04f * rnd()), h * (0.07f + 0.05f * rnd()), 0xFF1D4560, true)
        hills(0.88f, 0.016f, 1.4f, 3f, 0xFF5E90B0)
    }

    private fun pine(x: Float, y: Float, tall: Float, color: Long, snow: Boolean) {
        for (k in 0..2) {
            val ty = y - tall * (0.25f + 0.25f * k)
            val half = tall * (0.30f - 0.07f * k)
            pen.poly(color.toInt(), x - half, ty, x, ty - tall * 0.42f, x + half, ty)
            if (snow) pen.poly(0xFFA9CFE4.toInt(), x - half * 0.42f, ty - tall * 0.24f, x, ty - tall * 0.42f, x + half * 0.42f, ty - tall * 0.24f)
        }
        pen.rect(x - tall * 0.03f, y - tall * 0.25f, x + tall * 0.03f, y, 0xFF2A2430.toInt())
    }

    // ---- 5 Honey Meadow
    private fun honey() {
        sky(0xFF38204A, 0xFF7E4038, 0xFFC27A2C, 0xFF8A5A1E)
        glow(w * 0.5f, h * 0.44f, w * 0.75f, 0xFFFFD87A, 0.45f)
        // honeycomb hanging in the sky
        val r = w * 0.075f
        for (row in 0..5) for (i in 0..7) {
            val x = i * r * 1.74f + (if (row % 2 == 0) 0f else r * 0.87f)
            val y = row * r * 1.5f
            if (rnd() < 0.42f + 0.1f * row) continue
            hex(x, y, r * 0.9f, Palette.withAlpha(0xFFFFB93D.toInt(), 0.16f + 0.14f * rnd()))
        }
        hills(0.62f, 0.02f, 1.2f, 0.5f, 0xFF7A4C22)
        hills(0.72f, 0.022f, 0.9f, 2.4f, 0xFF5E4A1E)
        hills(0.84f, 0.02f, 1.4f, 4f, 0xFF43401C)
        for (i in 0 until 15) {
            val near = i / 15f
            val x = rnd() * w
            val y = h * (0.70f + 0.25f * near)
            val s = w * (0.018f + 0.028f * near)
            pen.line(x, y, x + s * 0.2f, y + s * 4.4f, s * 0.24f, 0xFF4C5A24.toInt())
            pen.oval(x + s * 0.7f, y + s * 2.6f, s * 0.7f, s * 0.28f, 0xFF5B6E2A.toInt())
            pen.star(x, y, s * 1.35f, s * 0.8f, 12, 0xFFE0A02A.toInt())
            pen.dot(x, y, s * 0.62f, 0xFF5B3418.toInt())
        }
    }

    private fun hex(x: Float, y: Float, r: Float, color: Int) {
        pen.path.rewind()
        for (k in 0..5) {
            val a = k * PI.toFloat() / 3f + PI.toFloat() / 6f
            if (k == 0) pen.path.moveTo(x + cos(a) * r, y + sin(a) * r) else pen.path.lineTo(x + cos(a) * r, y + sin(a) * r)
        }
        pen.path.close()
        pen.fillPath(color)
    }

    // ---- 6 The Ironworks
    private fun ironworks() {
        sky(0xFF1B1420, 0xFF3A1D22, 0xFF7A3020, 0xFFB0501E)
        glow(w * 0.5f, h, w * 0.9f, 0xFFFF9A3D, 0.5f)
        for (i in 0..3) {
            val x = w * (0.1f + 0.25f * i + 0.05f * rnd())
            val top = h * (0.34f + 0.1f * rnd())
            pen.poly(0xFF2C1A22.toInt(), x - w * 0.045f, h, x - w * 0.03f, top, x + w * 0.03f, top, x + w * 0.045f, h)
            pen.rect(x - w * 0.036f, top - h * 0.008f, x + w * 0.036f, top + h * 0.004f, 0xFF45262A.toInt())
            for (k in 0..4) pen.dot(x + w * 0.03f * k, top - h * 0.03f * (k + 0.5f), w * (0.03f + 0.014f * k), Palette.withAlpha(0xFF5B4048.toInt(), 0.5f - 0.08f * k))
        }
        for (g in arrayOf(floatArrayOf(0.1f, 0.72f, 0.2f), floatArrayOf(0.88f, 0.66f, 0.26f), floatArrayOf(0.5f, 0.92f, 0.3f), floatArrayOf(0.24f, 0.93f, 0.13f))) {
            gear(w * g[0], h * g[1], w * g[2], if (g[2] > 0.22f) 0xFF241820 else 0xFF35212A)
        }
    }

    private fun gear(x: Float, y: Float, r: Float, color: Long) {
        val teeth = 12
        for (i in 0 until teeth) {
            pen.c.save()
            pen.c.rotate(360f * i / teeth, x, y)
            pen.rect(x - r * 0.12f, y - r * 1.14f, x + r * 0.12f, y - r * 0.8f, color.toInt(), r * 0.03f)
            pen.c.restore()
        }
        pen.ring(x, y, r * 0.74f, r * 0.74f, r * 0.42f, color.toInt())
        for (i in 0..2) {
            val a = i * PI.toFloat() / 3f
            pen.line(x - cos(a) * r * 0.6f, y - sin(a) * r * 0.6f, x + cos(a) * r * 0.6f, y + sin(a) * r * 0.6f, r * 0.12f, color.toInt())
        }
        pen.dot(x, y, r * 0.2f, color.toInt())
    }

    // ---- 7 Coral Deep
    private fun coral() {
        sky(0xFF0C5A78, 0xFF0A3F68, 0xFF0A2750, 0xFF0A1838)
        for (i in 0..4) {
            val x = w * (0.1f + 0.22f * i)
            pen.poly(0x14BFF4FF, x, 0f, x + w * 0.09f, 0f, x + w * 0.02f, h * 0.8f, x - w * 0.24f, h * 0.8f)
        }
        // a small shoal
        for (i in 0..8) {
            val x = w * (0.15f + 0.7f * rnd())
            val y = h * (0.25f + 0.25f * rnd())
            val s = w * 0.013f
            pen.oval(x, y, s * 1.5f, s * 0.8f, 0xFF1E6A8E.toInt())
            pen.poly(0xFF1E6A8E.toInt(), x + s, y, x + s * 2.4f, y - s * 0.9f, x + s * 2.4f, y + s * 0.9f)
        }
        hills(0.80f, 0.022f, 1f, 1f, 0xFF123A5E)
        for (i in 0 until 11) {
            val x = w * (0.02f + 0.096f * i) + rnd() * w * 0.03f
            val tall = h * (0.06f + 0.13f * rnd())
            val base = h * 0.93f
            when (i % 3) {
                0 -> { // weed
                    pen.stroke(w * 0.018f, 0xFF1D7A6C.toInt()) { moveTo(x, base); cubicTo(x + w * 0.05f, base - tall * 0.4f, x - w * 0.05f, base - tall * 0.8f, x + w * 0.02f, base - tall * 1.3f) }
                }
                1 -> { // branching coral
                    val k = 0xFFB34A78.toInt()
                    pen.line(x, base, x, base - tall * 0.7f, w * 0.02f, k)
                    for (s in SIDES) pen.polyLine(w * 0.016f, k, x, base - tall * 0.3f, x + s * w * 0.045f, base - tall * 0.55f, x + s * w * 0.045f, base - tall * 0.85f)
                }
                else -> for (k in 0..4) pen.dot(x + (rnd() - 0.5f) * w * 0.08f, base - tall * 0.25f * rnd(), w * 0.026f, 0xFFC4683E.toInt())
            }
        }
        hills(0.92f, 0.012f, 1.5f, 4f, 0xFF0C2442)
    }

    // ---- 8 Dune Sea
    private fun dunes() {
        sky(0xFF1C1748, 0xFF53296A, 0xFFB0555E, 0xFFDE8E54)
        stars(40, 0.35f)
        glow(w * 0.7f, h * 0.24f, w * 0.5f, 0xFFFFE3B0, 0.35f)
        pen.dot(w * 0.7f, h * 0.24f, w * 0.13f, 0xFFFFE9C4.toInt())
        // far-off stone
        pen.poly(0xFF7A3E62.toInt(), w * 0.06f, h * 0.6f, w * 0.22f, h * 0.46f, w * 0.38f, h * 0.6f)
        pen.poly(0xFF63315A.toInt(), w * 0.22f, h * 0.46f, w * 0.38f, h * 0.6f, w * 0.25f, h * 0.6f)
        hills(0.60f, 0.024f, 0.8f, 0.5f, 0xFF8E4A56)
        hills(0.70f, 0.030f, 0.7f, 2.6f, 0xFF74384E)
        hills(0.82f, 0.028f, 0.9f, 4.4f, 0xFF562A44)
        hills(0.93f, 0.016f, 1.2f, 1.2f, 0xFF3A1E38)
        for (cx in floatArrayOf(0.14f, 0.86f)) {
            val x = w * cx
            val y = h * 0.84f
            val s = w * 0.05f
            val k = 0xFF2F4A44.toInt()
            pen.line(x, y, x, y - s * 3f, s * 0.62f, k)
            pen.polyLine(s * 0.44f, k, x, y - s * 1.1f, x - s, y - s * 1.2f, x - s, y - s * 2.1f)
            pen.polyLine(s * 0.44f, k, x, y - s * 1.6f, x + s, y - s * 1.7f, x + s, y - s * 2.5f)
        }
    }

    // ---- 9 Lantern Woods
    private fun woods() {
        sky(0xFF0B1A2C, 0xFF10303A, 0xFF174A42, 0xFF0E2C28)
        stars(26, 0.3f)
        for (row in 0..2) {
            val color = longArrayOf(0xFF1C4A48, 0xFF14383A, 0xFF0C2529)[row].toInt()
            for (i in 0..(5 - row)) {
                val x = w * ((i + rnd() * 0.7f) / (5f - row))
                val tw = w * (0.028f + 0.022f * row)
                pen.poly(color, x - tw * 1.5f, h, x - tw * 0.6f, h * 0.7f, x - tw * 0.5f, 0f, x + tw * 0.5f, 0f, x + tw * 0.6f, h * 0.7f, x + tw * 1.5f, h)
                pen.line(x, h * (0.28f + 0.14f * rnd()), x + w * 0.14f * (if (i % 2 == 0) 1 else -1), h * (0.2f + 0.1f * rnd()), tw * 0.4f, color)
            }
        }
        for (i in 0..6) {
            val x = w * (0.08f + 0.14f * i)
            val y = h * (0.16f + 0.42f * rnd())
            pen.line(x, 0f, x, y, w * 0.0025f, 0xFF2D5A50.toInt())
            glow(x, y + w * 0.03f, w * 0.15f, 0xFFFFC76B, 0.5f)
            pen.oval(x, y + w * 0.03f, w * 0.022f, w * 0.028f, 0xFFFFB650.toInt())
            pen.oval(x, y + w * 0.03f, w * 0.010f, w * 0.026f, 0xFFFFE2A0.toInt())
            pen.rect(x - w * 0.01f, y - w * 0.002f, x + w * 0.01f, y + w * 0.006f, 0xFF7A3E2A.toInt())
        }
        hills(0.90f, 0.018f, 1.6f, 2f, 0xFF0A1E1F)
        for (i in 0..5) {
            val x = rnd() * w
            val s = w * (0.014f + 0.012f * rnd())
            pen.rect(x - s * 0.3f, h * 0.92f, x + s * 0.3f, h * 0.92f + s * 1.6f, 0xFFB9A98C.toInt())
            pen.chord(x, h * 0.92f, s, s, 180f, 180f, 0xFFA8433F.toInt())
        }
    }

    // ---- 10 Crystal Cavern
    private fun cavern() {
        sky(0xFF150E36, 0xFF2A1A60, 0xFF23357E, 0xFF0F1A48)
        glow(w * 0.5f, h * 0.55f, w * 0.8f, 0xFF7CC8FF, 0.32f)
        fun shard(x: Float, y: Float, tall: Float, wide: Float, lean: Float, a: Long, b: Long) {
            val tipX = x + lean
            pen.poly(a.toInt(), x - wide, y, tipX, y - tall, x, y)
            pen.poly(b.toInt(), x, y, tipX, y - tall, x + wide, y)
        }
        for (i in 0 until 9) { // hanging from the roof
            val x = w * (i / 8f)
            shard(x, 0f, -h * (0.07f + 0.13f * rnd()), w * 0.05f, (rnd() - 0.5f) * w * 0.08f, 0xFF2E2468, 0xFF1F1850)
        }
        for (i in 0 until 14) {
            val x = rnd() * w
            val pink = i % 3 == 0
            shard(x, h * (0.88f + 0.08f * rnd()), h * (0.10f + 0.20f * rnd()), w * (0.03f + 0.03f * rnd()), (x - w / 2f) * 0.22f,
                if (pink) 0xFF9A4FB8 else 0xFF4386C8, if (pink) 0xFF6A348E else 0xFF2B5C9E)
        }
        hills(0.93f, 0.02f, 2f, 1f, 0xFF120C30)
    }

    // ---- 11 Stormwatch
    private fun storm() {
        sky(0xFF121A2E, 0xFF26344E, 0xFF3E5570, 0xFF22364A)
        for (row in 0..3) for (i in 0..5) {
            pen.oval(w * (i * 0.2f + 0.1f * rnd()), h * (0.03f + 0.07f * row + 0.02f * rnd()), w * (0.16f + 0.08f * rnd()), h * 0.045f, longArrayOf(0xFF1A243A, 0xFF22304A, 0xFF2B3B57, 0xFF354866)[row].toInt())
        }
        // a fork of lightning
        val x = w * 0.27f
        glow(x, h * 0.4f, w * 0.42f, 0xFFFFF2B0, 0.25f)
        pen.polyLine(w * 0.011f, 0xFFFFF0A8.toInt(), x, h * 0.26f, x - w * 0.05f, h * 0.35f, x + w * 0.015f, h * 0.36f, x - w * 0.04f, h * 0.47f)
        pen.polyLine(w * 0.006f, 0xFFFFF0A8.toInt(), x + w * 0.015f, h * 0.36f, x + w * 0.07f, h * 0.43f)
        // the lighthouse on its rock
        val lx = w * 0.78f
        pen.poly(0x33FFF3B8, lx, h * 0.475f, -w * 0.1f, h * 0.36f, -w * 0.1f, h * 0.56f)
        pen.poly(0xFF1A2434.toInt(), lx - w * 0.2f, h * 0.76f, lx - w * 0.09f, h * 0.66f, lx + w * 0.1f, h * 0.65f, w * 1.1f, h * 0.76f)
        pen.poly(0xFFB9C4D2.toInt(), lx - w * 0.05f, h * 0.67f, lx - w * 0.034f, h * 0.49f, lx + w * 0.034f, h * 0.49f, lx + w * 0.05f, h * 0.67f)
        for (k in 0..1) {
            val t = h * (0.53f + 0.065f * k)
            pen.poly(0xFFA9443F.toInt(), lx - w * (0.0375f + 0.006f * k), t, lx + w * (0.0375f + 0.006f * k), t, lx + w * (0.041f + 0.006f * k), t + h * 0.032f, lx - w * (0.041f + 0.006f * k), t + h * 0.032f)
        }
        pen.rect(lx - w * 0.026f, h * 0.462f, lx + w * 0.026f, h * 0.49f, 0xFFFFE9A0.toInt())
        pen.poly(0xFF7A3230.toInt(), lx - w * 0.036f, h * 0.462f, lx, h * 0.44f, lx + w * 0.036f, h * 0.462f)
        hills(0.74f, 0.010f, 2.4f, 0.4f, 0xFF2A4560)
        hills(0.82f, 0.013f, 1.9f, 2.4f, 0xFF20384F)
        hills(0.91f, 0.014f, 1.6f, 4f, 0xFF162A3E)
    }

    // ---- 12 Starfall
    private fun starfall() {
        sky(0xFF08061A, 0xFF1A0F3E, 0xFF35185A, 0xFF120A2C)
        glow(w * 0.2f, h * 0.35f, w * 0.7f, 0xFF7A3FC0, 0.35f)
        glow(w * 0.85f, h * 0.62f, w * 0.6f, 0xFF2F6BC0, 0.32f)
        stars(150, 1f)
        val px = w * 0.76f
        val py = h * 0.2f
        val r = w * 0.13f
        pen.dot(px, py, r, 0xFFC97A4A.toInt())
        pen.c.save()
        pen.path.rewind()
        pen.path.addCircle(px, py, r, android.graphics.Path.Direction.CW)
        pen.c.clipPath(pen.path)
        for (k in 0..3) pen.oval(px, py - r * 0.7f + k * r * 0.46f, r * 1.2f, r * 0.12f, if (k % 2 == 0) 0xFFE2A066.toInt() else 0xFFA85C40.toInt())
        pen.dot(px + r * 0.5f, py + r * 0.35f, r * 1.25f, 0x33100828)
        pen.c.restore()
        pen.c.save()
        pen.c.rotate(-18f, px, py)
        pen.arc(px, py, r * 1.75f, r * 0.4f, -20f, 220f, r * 0.12f, 0xFFE9CFA0.toInt())
        pen.c.restore()
        pen.dot(w * 0.16f, h * 0.74f, w * 0.055f, 0xFF5B7FC8.toInt())
        pen.dot(w * 0.175f, h * 0.748f, w * 0.055f, 0x55100828)
        for (i in 0..4) {
            val x = w * (0.1f + 0.8f * rnd())
            val y = h * (0.1f + 0.75f * rnd())
            val len = w * (0.10f + 0.09f * rnd())
            pen.line(x, y, x + len, y - len * 0.6f, w * 0.004f, 0x66FFE9B0)
            pen.dot(x, y, w * 0.007f, 0xFFFFF3CF.toInt())
        }
    }

    // ------------------------------------------------------------ the shop's

    /** A wall of painted tiles from edge to edge, by night. */
    private fun tiledWall() {
        sky(0xFF14285A, 0xFF0C1836)
        val s = w / 6f
        var row = 0
        while (row * s < h) {
            for (i in 0..5) wallTile(i * s, row * s, s, (i + row) % 2 == 0, 0.78f)
            row++
        }
        val p = pen.paint
        p.color = 0xFF000000.toInt()
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x99081028.toInt(), 0x33081028, 0x99081028.toInt()), null, Shader.TileMode.CLAMP)
        pen.c.drawRect(0f, 0f, w, h, p)
        p.shader = null
    }

    private fun aurora() {
        sky(0xFF06122A, 0xFF0A2140, 0xFF0C2A3E, 0xFF081420)
        stars(70, 0.7f)
        val p = pen.paint
        for (band in 0..2) {
            val color = longArrayOf(0xFF4DF0B0, 0xFF5FC8FF, 0xFFB07CFF)[band].toInt()
            var x = 0f
            while (x < w) {
                val t = x / w
                val y = h * (0.20f + 0.09f * band) + sin(t * 5f + band * 1.4f) * h * 0.05f + sin(t * 11f + band) * h * 0.015f
                val tall = h * (0.17f + 0.05f * sin(t * 17f + band * 2f))
                p.style = Paint.Style.FILL
                p.color = 0xFF000000.toInt()
                p.shader = LinearGradient(0f, y - tall, 0f, y + tall * 0.3f, intArrayOf(color and 0x00FFFFFF, Palette.withAlpha(color, 0.30f), color and 0x00FFFFFF), floatArrayOf(0f, 0.8f, 1f), Shader.TileMode.CLAMP)
                pen.c.drawRect(x, y - tall, x + w / 80f + 0.5f, y + tall * 0.3f, p)
                x += w / 80f
            }
        }
        p.shader = null
        peaks(0.80f, 0.14f, 4, 0xFF0C2236)
        peaks(0.88f, 0.10f, 5, 0xFF081726)
    }

    private fun starlight() {
        sky(0xFF070B1E, 0xFF131A44, 0xFF241C52, 0xFF0A0A20)
        glow(w * 0.7f, h * 0.3f, w * 0.7f, 0xFF4A4FC0, 0.30f)
        stars(170, 1f)
        // a few constellations
        for (k in 0..2) {
            var x = w * (0.12f + 0.3f * k)
            var y = h * (0.14f + 0.28f * k)
            for (i in 0..3) {
                val nx = x + w * (0.05f + 0.10f * rnd())
                val ny = y + h * 0.06f * (rnd() - 0.4f)
                pen.line(x, y, nx, ny, w * 0.002f, 0x55CFE0FF)
                pen.dot(x, y, w * 0.007f, 0xFFE8F0FF.toInt())
                x = nx
                y = ny
            }
            pen.dot(x, y, w * 0.007f, 0xFFE8F0FF.toInt())
        }
    }

    /** One of the plain two-colour backdrops, with large faint tiles leaning in the corners. */
    private fun plain(scene: Int) {
        val i = -scene
        sky(Palette.backdropTop(i).toLong(), Palette.backdropBottom(i).toLong())
        val s = w * 0.42f
        for (g in arrayOf(floatArrayOf(-0.35f * s, h * 0.10f, s, -12f), floatArrayOf(w - s * 0.55f, h * 0.30f, s * 0.8f, 16f), floatArrayOf(w * 0.08f, h * 0.68f, s * 0.7f, 10f), floatArrayOf(w - s * 0.5f, h * 0.86f, s * 0.9f, -8f))) {
            pen.c.save()
            pen.c.rotate(g[3], g[0] + g[2] / 2f, g[1] + g[2] / 2f)
            pen.rect(g[0], g[1], g[0] + g[2], g[1] + g[2], 0x0AFFFFFF, g[2] * 0.22f)
            pen.frame(g[0], g[1], g[0] + g[2], g[1] + g[2], w * 0.004f, 0x0EFFFFFF, g[2] * 0.22f)
            pen.c.restore()
        }
    }
}
