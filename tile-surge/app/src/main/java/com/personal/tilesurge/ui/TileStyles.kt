package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.personal.tilesurge.ui.TileArt.Companion.BASE
import com.personal.tilesurge.ui.TileArt.Companion.BLOCK
import com.personal.tilesurge.ui.TileArt.Companion.DARK
import com.personal.tilesurge.ui.TileArt.Companion.LIGHT
import com.personal.tilesurge.ui.TileArt.Companion.Style
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The tile sets that are more than a change of colour. Each tile is painted once into a bitmap, so these can
 * take as many strokes as they like. Everything is laid out on a tile 100 units across.
 */
class TileStyles {
    private val pen = Pen()
    private val matrix = Matrix()
    private val moved = Path()

    private companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GLAZE = 0xFFFBF3E0.toInt()
        const val GLAZE_SHADE = 0xFFD8C9A8.toInt()
        const val COBALT = 0xFF1F4FB4.toInt()
        const val OCHRE = 0xFFEBA81E.toInt()

        /** The pixel tiles' pictures: `#` white, `+` the light shade, `.` the tile itself. */
        val PIXELS = arrayOf(
            arrayOf("..........", "....#.....", "....##....", "...###.#..", "..#####...", "..######..", ".###++##..", ".##++++#..", "..#++++...", "...####..."), // flame
            arrayOf("..........", "......###.", "....#####.", "...####+#.", "..####+##.", "..###+###.", "..##+###..", "..#+###...", ".#........", ".........."), // leaf
            arrayOf("..........", "....##....", "....##....", "...####...", "..######..", "..#####+..", ".######+#.", ".#####+##.", "..######..", "...####..."), // drop
            arrayOf("..........", ".....###..", "....###...", "...###....", "..######..", "....###...", "...###....", "..###.....", "..#.......", ".........."), // bolt
            arrayOf("..........", "...###....", "..###.....", ".###......", ".###......", ".###......", ".####...#.", "..#######.", "...#####..", ".........."), // moon
            arrayOf("..........", "....#.....", ".#..#..#..", "..#.#.#...", "...###....", ".#######..", "...###....", "..#.#.#...", ".#..#..#..", "....#....."), // frost
        )
    }

    fun paint(c: Canvas, style: Style, kind: Int, size: Float) {
        c.save()
        c.scale(size / 100f, size / 100f)
        pen.c = c
        when (style) {
            Style.AZULEJO -> azulejo(kind)
            Style.GLASS -> glass(kind)
            Style.PIXEL -> pixel(kind)
            Style.FELT -> felt(kind)
            Style.WOOD -> wood(kind)
            Style.GLOSSY -> Unit
        }
        c.restore()
    }

    private fun gradient(l: Float, t: Float, r: Float, b: Float, radius: Float, from: Int, to: Int) {
        val p = pen.paint
        p.style = Paint.Style.FILL
        p.color = WHITE
        p.shader = LinearGradient(0f, t, 0f, b, from, to, Shader.TileMode.CLAMP)
        pen.c.drawRoundRect(l, t, r, b, radius, radius, p)
        p.shader = null
    }

    /** The game's own symbol for [kind], scaled to a box [box] wide round ([cx], [cy]). */
    private fun symbol(kind: Int, cx: Float, cy: Float, box: Float, color: Int, grow: Float = 2f, detail: Int = 0) {
        matrix.reset()
        matrix.setScale(box / 100f, box / 100f)
        matrix.postTranslate(cx - box / 2f, cy - box / 2f)
        TileArt.SYMBOL[kind].transform(matrix, moved)
        pen.path.set(moved)
        if (kind == 6) {
            pen.strokePath(6f + grow, color)
        } else {
            pen.fillPath(color)
            if (grow > 0f) pen.strokePath(grow, color)
        }
        val d = TileArt.DETAIL[kind]
        if (detail != 0 && d != null) {
            d.transform(matrix, moved)
            pen.path.set(moved)
            if (kind == 1) pen.fillPath(detail) else pen.strokePath(3.6f, detail)
        }
    }

    // ------------------------------------------------------------ azulejo

    /**
     * Spanish glazed tiles: tin-white glaze, a painted band in the tile's own colour, a quarter flower in each
     * corner that makes a whole one where four tiles meet, and a different ornament in the middle of each kind.
     */
    private fun azulejo(kind: Int) {
        val l = 2.5f
        val r = 97.5f
        pen.rect(l, l + 3f, r, r, if (kind == BLOCK) 0xFF5E6070.toInt() else GLAZE_SHADE, 7f)
        if (kind == BLOCK) {
            // an unglazed slab of stone
            gradient(l, l, r, r - 4f, 7f, 0xFFA7A9B5.toInt(), 0xFF8C8F9E.toInt())
            pen.frame(13f, 13f, 87f, 83f, 3f, 0xFF6D7080.toInt(), 4f)
            for (x in floatArrayOf(22f, 78f)) for (y in floatArrayOf(22f, 74f)) pen.dot(x, y, 3.4f, 0xFF6D7080.toInt())
            pen.line(32f, 40f, 68f, 40f, 5f, 0xFF6D7080.toInt())
            pen.line(32f, 56f, 68f, 56f, 5f, 0xFF6D7080.toInt())
            return
        }
        val ink = BASE[kind]
        val deep = DARK[kind]
        val c = pen.c
        gradient(l, l, r, r - 4f, 7f, 0xFFFFFBF0.toInt(), GLAZE)
        c.save()
        pen.path.rewind()
        pen.path.addRoundRect(l, l, r, r - 4f, 7f, 7f, Path.Direction.CW)
        c.clipPath(pen.path)
        // the field: the kind's colour, with a scalloped white medallion let into it
        pen.rect(0f, 0f, 100f, 100f, ink)
        val other = if (kind == 3) OCHRE else COBALT
        val my = 48f
        for (sx in 0..1) for (sy in 0..1) {
            val x = if (sx == 0) l else r
            val y = if (sy == 0) l else r - 4f
            pen.dot(x, y, 25f, GLAZE)
            pen.dot(x, y, 20f, other)
            pen.dot(x, y, 15f, GLAZE)
            pen.dot(x, y, 10f, if (kind == 4) 0xFFD0492C.toInt() else OCHRE)
        }
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f
            pen.dot(50f + cos(a) * 24f, my + sin(a) * 24f, 12.5f, GLAZE)
        }
        pen.dot(50f, my, 28f, GLAZE)
        when (kind) {
            1 -> { // an eight-pointed star of two squares
                pen.star(50f, my, 30f, 20f, 8, ink, -90f)
                pen.star(50f, my, 18f, 11.5f, 8, GLAZE, -90f)
                pen.dot(50f, my, 6.4f, COBALT)
            }
            2 -> { // four leaves
                for (i in 0 until 4) {
                    c.save()
                    c.rotate(45f + 90f * i, 50f, my)
                    pen.shape(ink) { moveTo(50f, my - 2f); cubicTo(35f, my - 14f, 40f, my - 30f, 50f, my - 34f); cubicTo(60f, my - 30f, 65f, my - 14f, 50f, my - 2f); close() }
                    pen.line(50f, my - 9f, 50f, my - 25f, 2.6f, GLAZE)
                    c.restore()
                }
                pen.dot(50f, my, 7f, OCHRE)
            }
            3 -> { // a cross of tulips
                for (i in 0 until 4) {
                    c.save()
                    c.rotate(90f * i, 50f, my)
                    pen.shape(ink) { moveTo(45f, my); lineTo(45f, my - 12f); quadTo(35f, my - 17f, 37f, my - 32f); quadTo(44f, my - 29f, 50f, my - 35f); quadTo(56f, my - 29f, 63f, my - 32f); quadTo(65f, my - 17f, 55f, my - 12f); lineTo(55f, my); close() }
                    pen.dot(50f, my - 21f, 3.6f, OCHRE)
                    c.restore()
                }
                pen.star(50f, my, 9f, 4f, 4, GLAZE, -45f)
            }
            4 -> { // the sun
                pen.star(50f, my, 33f, 19f, 12, ink, -90f)
                pen.dot(50f, my, 17.5f, GLAZE)
                pen.dot(50f, my, 14f, 0xFFE07A22.toInt())
                pen.dot(50f, my, 9f, 0xFFFFD45E.toInt())
            }
            5 -> { // a diamond in a diamond, with a bud at each point
                pen.poly(ink, 50f, my - 31f, 76f, my, 50f, my + 31f, 24f, my)
                pen.poly(GLAZE, 50f, my - 20f, 67f, my, 50f, my + 20f, 33f, my)
                pen.poly(ink, 50f, my - 12f, 60f, my, 50f, my + 12f, 40f, my)
                pen.dot(50f, my, 3.4f, OCHRE)
            }
            6 -> { // a pinwheel of waves
                for (i in 0 until 4) {
                    c.save()
                    c.rotate(90f * i, 50f, my)
                    pen.shape(ink) { moveTo(50f, my); cubicTo(40f, my - 8f, 38f, my - 28f, 56f, my - 32f); cubicTo(74f, my - 32f, 76f, my - 14f, 64f, my - 12f); cubicTo(68f, my - 20f, 58f, my - 24f, 54f, my - 16f); cubicTo(52f, my - 10f, 54f, my - 4f, 50f, my); close() }
                    c.restore()
                }
                pen.dot(50f, my, 6f, OCHRE)
            }
        }
        pen.frame(l + 1.5f, l + 1.5f, r - 1.5f, r - 5.5f, 3.4f, deep, 6f)
        // the glaze catches the light
        pen.shape(0x38FFFFFF) { moveTo(l, l); lineTo(62f, l); lineTo(l, 62f); close() }
        c.restore()
    }

    // ------------------------------------------------------------ stained glass

    private fun glass(kind: Int) {
        val lead = 0xFF1C1A26.toInt()
        pen.rect(2f, 2f, 98f, 98f, lead, 12f)
        val c = pen.c
        c.save()
        pen.path.rewind()
        pen.path.addRoundRect(7f, 7f, 93f, 93f, 8f, 8f, Path.Direction.CW)
        c.clipPath(pen.path)
        // panes round the middle, no two next to each other the same shade
        val cx = 50f
        val cy = 50f
        val panes = 8
        for (i in 0 until panes) {
            val a = (i - 0.5f) * 2f * PI.toFloat() / panes
            val b = (i + 0.5f) * 2f * PI.toFloat() / panes
            val shade = when {
                kind == BLOCK -> if (i % 2 == 0) 0xFF7E8296.toInt() else 0xFF676B80.toInt()
                i % 4 == 0 -> LIGHT[kind]
                i % 2 == 0 -> Palette.mix(BASE[kind], WHITE, 0.16f)
                i % 4 == 1 -> BASE[kind]
                else -> Palette.mix(BASE[kind], 0xFF000000.toInt(), 0.18f)
            }
            pen.poly(shade, cx, cy, cx + cos(a) * 90f, cy + sin(a) * 90f, cx + cos(b) * 90f, cy + sin(b) * 90f)
        }
        for (i in 0 until panes) {
            val a = (i - 0.5f) * 2f * PI.toFloat() / panes
            pen.line(cx, cy, cx + cos(a) * 90f, cy + sin(a) * 90f, 4f, lead)
        }
        // light coming through from behind
        val p = pen.paint
        p.style = Paint.Style.FILL
        p.color = WHITE
        p.shader = RadialGradient(38f, 30f, 70f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 100f, 100f, p)
        p.shader = null
        c.restore()
        if (kind == BLOCK) {
            for (y in floatArrayOf(36f, 64f)) pen.line(20f, y, 80f, y, 9f, lead)
            return
        }
        symbol(kind, 50f, 50f, 66f, lead, if (kind == 6) 9f else 10f)
        symbol(kind, 50f, 50f, 66f, 0xFFFFFBEB.toInt(), 0f, BASE[kind])
    }

    // ------------------------------------------------------------ pixels

    private fun pixel(kind: Int) {
        val s = 10f
        fun px(x: Int, y: Int, w: Int, h: Int, color: Int) = pen.rect(x * s, y * s, (x + w) * s + 0.3f, (y + h) * s + 0.3f, color)
        pen.paint.isAntiAlias = false
        px(1, 0, 8, 10, DARK[kind])
        px(0, 1, 10, 8, DARK[kind])
        px(1, 0, 8, 9, BASE[kind])
        px(0, 1, 10, 7, BASE[kind])
        px(1, 0, 8, 1, LIGHT[kind])
        px(0, 1, 1, 6, LIGHT[kind])
        if (kind == BLOCK) {
            px(2, 3, 6, 1, DARK[kind])
            px(2, 6, 6, 1, DARK[kind])
        } else {
            val rows = PIXELS[kind - 1]
            // half-size pixels, so the pictures have room to be read
            val q = 7.6f
            val ox = 12f
            val oy = 8f
            for (pass in 0..1) for ((y, row) in rows.withIndex()) for ((x, ch) in row.withIndex()) {
                if (ch == '.') continue
                val color = if (pass == 0) DARK[kind] else if (ch == '#') WHITE else LIGHT[kind]
                val dy = if (pass == 0) q * 0.6f else 0f
                pen.rect(ox + x * q, oy + y * q + dy, ox + (x + 1) * q + 0.4f, oy + (y + 1) * q + 0.4f + dy, color)
            }
        }
        pen.paint.isAntiAlias = true
    }

    // ------------------------------------------------------------ felt

    private fun felt(kind: Int) {
        val c = pen.c
        pen.rect(4f, 9f, 96f, 97f, DARK[kind], 24f)
        gradient(4f, 4f, 96f, 92f, 24f, Palette.mix(BASE[kind], WHITE, 0.14f), BASE[kind])
        // a nap of short hairs, always in the same places
        var seed = 12345 + kind
        fun next(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 16) and 0x7FFF) / 32768f
        }
        c.save()
        pen.path.rewind()
        pen.path.addRoundRect(4f, 4f, 96f, 92f, 24f, 24f, Path.Direction.CW)
        c.clipPath(pen.path)
        for (i in 0 until 120) {
            val x = 6f + next() * 88f
            val y = 6f + next() * 84f
            val a = next() * 6.28f
            pen.line(x, y, x + cos(a) * 5f, y + sin(a) * 5f, 0.9f, if (i % 2 == 0) 0x22FFFFFF else 0x1A000000)
        }
        c.restore()
        // running stitch round the edge
        val stitch = Palette.mix(BASE[kind], WHITE, 0.62f)
        pen.paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f, 7.2f), 0f)
        pen.frame(12.5f, 12f, 87.5f, 84f, 2.8f, stitch, 17f)
        pen.paint.pathEffect = null
        if (kind == BLOCK) {
            // a big button
            pen.dot(50f, 50f, 23f, DARK[kind])
            pen.dot(50f, 47.5f, 23f, LIGHT[kind])
            pen.ring(50f, 47.5f, 17f, 17f, 2.4f, DARK[kind])
            for (x in floatArrayOf(43f, 57f)) for (y in floatArrayOf(41f, 54f)) pen.dot(x, y, 3.6f, DARK[kind])
            return
        }
        // a cut-out patch sewn on
        val puff = if (kind == 6) 1f else 6f
        symbol(kind, 50f, 50.5f, 56f, Palette.withAlpha(DARK[kind], 0.7f), puff + 1f)
        symbol(kind, 50f, 48f, 56f, 0xFFFFF7E8.toInt(), puff, BASE[kind])
    }

    // ------------------------------------------------------------ wood

    private fun wood(kind: Int) {
        val pale = 0xFFF0CE97.toInt()
        val grain = 0xFFD5A766.toInt()
        val shade = 0xFFA97843.toInt()
        val c = pen.c
        pen.rect(3f, 7f, 97f, 97f, if (kind == BLOCK) 0xFF4E5163.toInt() else shade, 13f)
        if (kind == BLOCK) {
            // a crate of old planks
            gradient(3f, 3f, 97f, 91f, 13f, 0xFF9A9CAC.toInt(), 0xFF7F8294.toInt())
            for (y in floatArrayOf(32f, 61f)) pen.line(8f, y, 92f, y, 4f, 0xFF585B6E.toInt())
            for (x in floatArrayOf(16f, 84f)) for (y in floatArrayOf(18f, 47f, 76f)) pen.dot(x, y, 3f, 0xFF585B6E.toInt())
            return
        }
        gradient(3f, 3f, 97f, 91f, 13f, 0xFFFADFB0.toInt(), pale)
        c.save()
        pen.path.rewind()
        pen.path.addRoundRect(3f, 3f, 97f, 91f, 13f, 13f, Path.Direction.CW)
        c.clipPath(pen.path)
        for (i in 0..7) {
            val y = 6f + i * 12f
            pen.stroke(1.6f, grain) { moveTo(0f, y); cubicTo(30f, y + 7f * sin(i * 1.7f + kind), 60f, y - 6f * cos(i * 1.3f + kind), 100f, y + 3f) }
        }
        c.restore()
        // a painted panel let into the block, with the picture on it
        pen.rect(13f, 12f, 87f, 84f, DARK[kind], 10f)
        gradient(13f, 15f, 87f, 84f, 10f, LIGHT[kind], BASE[kind])
        symbol(kind, 50f, 51f, 56f, Palette.withAlpha(DARK[kind], 0.8f), 3f)
        symbol(kind, 50f, 48.5f, 56f, 0xFFFFF6E0.toInt(), 2f, BASE[kind])
    }
}
