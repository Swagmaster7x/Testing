package com.personal.tilesurge.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * The six tiles. Each has its own colour and its own symbol, so they can be told apart by shape alone:
 * 1 flame, 2 leaf, 3 drop, 4 bolt, 5 moon, 6 frost.
 *
 * Tiles are drawn once into bitmaps at the board's cell size and stamped from there every frame.
 */
class TileArt {

    companion object {
        const val KINDS = 6

        /** The blocker's place in the sprite list, after the six tiles. */
        const val BLOCK = 7

        /**
         * The tile sets. Each is six base colours, from which lighter and darker shades are worked out, and a
         * way of drawing. Their order is what is saved, so new ones go at the end.
         */
        class Theme(val name: String, val style: Style, vararg val bases: Long)

        /** How a set is drawn: the plain glossy tile, or one of the painted looks in [TileStyles]. */
        enum class Style { GLOSSY, AZULEJO, GLASS, PIXEL, FELT, WOOD }

        val THEMES = listOf(
            Theme("Classic", Style.GLOSSY, 0xFFEF4F50, 0xFF2EB866, 0xFF3A8DEE, 0xFFF2AE1C, 0xFF9163E8, 0xFF27BDC6),
            Theme("Candy", Style.GLOSSY, 0xFFFF7FA8, 0xFF6FD28E, 0xFF6DB6F7, 0xFFF7C64F, 0xFFBE96F5, 0xFF6FD8D4),
            Theme("Neon", Style.GLOSSY, 0xFFFF2E63, 0xFF00C853, 0xFF2979FF, 0xFFFFC400, 0xFFD500F9, 0xFF00B8D4),
            Theme("Dusk", Style.GLOSSY, 0xFFC96B5B, 0xFF7FA36B, 0xFF5B7FA6, 0xFFC9A24B, 0xFF8B6FAE, 0xFF5FA6A0),
            Theme("Ice", Style.GLOSSY, 0xFFE46A9A, 0xFF3FB9A0, 0xFF3F7FE0, 0xFF9FB8D8, 0xFF7A6AE0, 0xFF35B8E0),
            Theme("Gold", Style.GLOSSY, 0xFFD9534A, 0xFF8AA83A, 0xFF3F86A8, 0xFFE0A820, 0xFF9A5AA8, 0xFFC98A3A),
            Theme("Azulejo", Style.AZULEJO, 0xFFD0492C, 0xFF3F8F46, 0xFF1F4FB4, 0xFFEBA81E, 0xFF7E3F98, 0xFF1FA6A6),
            Theme("Stained glass", Style.GLASS, 0xFFE0353F, 0xFF27A85A, 0xFF2C6BE0, 0xFFF5B21E, 0xFF8E3FD0, 0xFF1FB5C4),
            Theme("Pixel", Style.PIXEL, 0xFFE8483F, 0xFF3FB34A, 0xFF3D7BEA, 0xFFF2B63A, 0xFF9455DB, 0xFF33B9C0),
            Theme("Felt", Style.FELT, 0xFFE0605E, 0xFF5DAE6B, 0xFF5B8FD9, 0xFFEDB648, 0xFFA079D6, 0xFF4DB7B5),
            Theme("Toy blocks", Style.WOOD, 0xFFD9553F, 0xFF5E9E46, 0xFF3E7CC0, 0xFFE3A52C, 0xFF8A5CB8, 0xFF2FA39B),
        )
        const val AZULEJO = 6
        const val GLASS = 7

        /** Which tile set is in use. Sprites notice a change the next time they are prepared or stamped. */
        var theme = 0
            set(v) {
                field = v.coerceIn(0, THEMES.size - 1)
                BASE = shades(0f)
                LIGHT = shades(0.36f)
                DARK = shades(-0.34f)
            }

        private fun shades(amount: Float): IntArray = IntArray(BLOCK + 1) { k ->
            val base = when (k) {
                0 -> 0
                BLOCK -> 0xFF858AA0.toInt()
                else -> THEMES[theme].bases[k - 1].toInt()
            }
            if (k == 0) 0 else if (amount >= 0f) Palette.mix(base, 0xFFFFFFFF.toInt(), amount) else Palette.mix(base, 0xFF000000.toInt(), -amount)
        }

        var BASE = shades(0f)
            private set
        var LIGHT = shades(0.36f)
            private set
        var DARK = shades(-0.34f)
            private set

        /** The white part of each symbol, in a 100 x 100 box. */
        internal val SYMBOL: Array<Path> = Array(KINDS + 1) { symbol(it) }

        /** The tinted detail drawn over the symbol (a flame's core, a leaf's vein, a drop's shine). */
        internal val DETAIL: Array<Path?> = Array(KINDS + 1) { detail(it) }

        private fun symbol(kind: Int): Path = Path().apply {
            when (kind) {
                1 -> { // flame
                    moveTo(50f, 10f)
                    cubicTo(55f, 30f, 81f, 40f, 79f, 64f)
                    cubicTo(78f, 80f, 65f, 91f, 50f, 91f)
                    cubicTo(35f, 91f, 21f, 80f, 21f, 63f)
                    cubicTo(21f, 52f, 27f, 43f, 34f, 35f)
                    cubicTo(35f, 45f, 39f, 51f, 45f, 52f)
                    cubicTo(41f, 37f, 43f, 23f, 50f, 10f)
                    close()
                }
                2 -> { // leaf
                    moveTo(19f, 81f)
                    cubicTo(15f, 48f, 40f, 20f, 84f, 16f)
                    cubicTo(82f, 60f, 54f, 85f, 19f, 81f)
                    close()
                }
                3 -> { // drop
                    moveTo(50f, 9f)
                    cubicTo(54f, 20f, 80f, 44f, 80f, 63f)
                    cubicTo(80f, 80f, 66f, 92f, 50f, 92f)
                    cubicTo(34f, 92f, 20f, 80f, 20f, 63f)
                    cubicTo(20f, 44f, 46f, 20f, 50f, 9f)
                    close()
                }
                4 -> { // bolt
                    moveTo(61f, 7f)
                    lineTo(23f, 55f)
                    lineTo(46f, 55f)
                    lineTo(37f, 93f)
                    lineTo(79f, 41f)
                    lineTo(55f, 41f)
                    close()
                }
                5 -> { // moon
                    val outer = Path().apply { addCircle(46f, 52f, 37f, Path.Direction.CW) }
                    val bite = Path().apply { addCircle(63f, 40f, 31f, Path.Direction.CW) }
                    op(outer, bite, Path.Op.DIFFERENCE)
                }
                6 -> { // frost: six arms, each with a pair of short branches (stroked, not filled)
                    for (i in 0 until 6) {
                        val a = Math.toRadians(90.0 + 60.0 * i)
                        val dx = cos(a).toFloat()
                        val dy = -sin(a).toFloat()
                        moveTo(50f, 50f)
                        lineTo(50f + dx * 40f, 50f + dy * 40f)
                        for (side in intArrayOf(-1, 1)) {
                            val b = a + side * Math.toRadians(52.0)
                            val bx = 50f + dx * 24f
                            val by = 50f + dy * 24f
                            moveTo(bx, by)
                            lineTo(bx + cos(b).toFloat() * 14f, by - sin(b).toFloat() * 14f)
                        }
                    }
                }
            }
        }

        private fun detail(kind: Int): Path? = when (kind) {
            1 -> Path().apply { // the flame's core
                moveTo(50f, 56f)
                cubicTo(56f, 65f, 63f, 69f, 62f, 77f)
                cubicTo(61f, 84f, 56f, 87f, 50f, 87f)
                cubicTo(44f, 87f, 39f, 84f, 38f, 77f)
                cubicTo(37f, 69f, 44f, 65f, 50f, 56f)
                close()
            }
            2 -> Path().apply { // the leaf's vein (stroked)
                moveTo(26f, 74f)
                cubicTo(38f, 60f, 52f, 46f, 70f, 32f)
            }
            3 -> Path().apply { // the drop's shine (stroked)
                moveTo(33f, 64f)
                cubicTo(33f, 73f, 39f, 80f, 48f, 81f)
            }
            else -> null
        }

        private fun isStroked(kind: Int) = kind == 6
        private fun isDetailStroked(kind: Int) = kind == 2 || kind == 3

        /** Tints for the moments a tile is not shown plain. */
        val FLASH: ColorFilter = LightingColorFilter(0xFFFFFFFF.toInt(), 0x00808080)
        val LIT: ColorFilter = LightingColorFilter(0xFFFFFFFF.toInt(), 0x00343434)
        val DIM: ColorFilter = LightingColorFilter(0xFF4E4C70.toInt(), 0)
        val GREY: ColorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            setSaturation(0f)
            postConcat(ColorMatrix().apply { setScale(0.62f, 0.62f, 0.70f, 1f) })
        })
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val styles = TileStyles()
    private val stamp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val scaled = Path()
    private val rect = RectF()
    private val dst = RectF()

    /** One tile set painted at one size. The menus and the game use different sizes, so the last few are kept. */
    private class Sprites(val size: Int, val theme: Int, val of: Array<Bitmap?>)

    private val made = ArrayList<Sprites>()
    private var sprites = Sprites(0, -1, arrayOfNulls(BLOCK + 1))

    /** The face gradients for the size last painted with [paintTile]. */
    private var gradientSize = 0f
    private var gradientTheme = -1
    private val gradients = arrayOfNulls<Shader>(BLOCK + 1)

    /** Makes sure the bitmaps match the board's cell size. Cheap to call when nothing changed. */
    fun prepare(cellPx: Int) {
        if (cellPx <= 0 || (cellPx == sprites.size && sprites.theme == theme)) return
        val old = made.firstOrNull { it.size == cellPx && it.theme == theme }
        if (old != null) {
            sprites = old
            return
        }
        sprites = Sprites(cellPx, theme, Array(BLOCK + 1) { kind ->
            if (kind == 0) return@Array null
            val bmp = Bitmap.createBitmap(cellPx, cellPx, Bitmap.Config.ARGB_8888)
            paintTile(Canvas(bmp), kind, 0f, 0f, cellPx.toFloat())
            bmp.prepareToDraw()
            bmp
        })
        if (made.size >= 4) made.removeAt(0)
        made += sprites
    }

    /**
     * Stamps tile [kind] with its top-left at [left], [top], [width] by [height] pixels
     * (the two differ only while a tile squashes as it lands).
     */
    fun stamp(c: Canvas, kind: Int, left: Float, top: Float, width: Float, height: Float, filter: ColorFilter?, alpha: Int = 255) {
        if (sprites.theme != theme) prepare(sprites.size)
        val bmp = sprites.of[kind] ?: return
        stamp.colorFilter = filter
        stamp.alpha = alpha
        dst.set(left, top, left + width, top + height)
        c.drawBitmap(bmp, null, dst, stamp)
    }

    /** The six tiles of another set in a row, [size] pixels each and [gap] apart, without changing the set in use. */
    fun preview(set: Int, size: Int, gap: Int): Bitmap {
        val b = Bitmap.createBitmap(maxOf(1, KINDS * size + (KINDS - 1) * gap), maxOf(1, size), Bitmap.Config.ARGB_8888)
        val used = theme
        theme = set
        val c = Canvas(b)
        for (k in 1..KINDS) paintTile(c, k, ((k - 1) * (size + gap)).toFloat(), 0f, size.toFloat())
        theme = used
        return b
    }

    /** Draws tile [kind] straight from its shapes at any size. For menus, where only a few are on screen. */
    fun paintTile(c: Canvas, kind: Int, left: Float, top: Float, size: Float) {
        c.save()
        c.translate(left, top)
        paintAtOrigin(c, kind, size)
        c.restore()
    }

    private fun paintAtOrigin(c: Canvas, kind: Int, size: Float) {
        val style = THEMES[theme].style
        if (style != Style.GLOSSY) {
            styles.paint(c, style, kind, size)
            return
        }
        val left = 0f
        val top = 0f
        val pad = size * 0.04f
        val radius = size * 0.21f
        val lip = size * 0.075f
        val l = left + pad
        val t = top + pad
        val r = left + size - pad
        val b = top + size - pad
        if (gradientSize != size || gradientTheme != theme) {
            gradientSize = size
            gradientTheme = theme
            gradients.fill(null)
        }

        // the darker edge the tile stands on
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = DARK[kind]
        rect.set(l, t + lip, r, b)
        c.drawRoundRect(rect, radius, radius, paint)

        // the face
        paint.shader = gradients[kind]
            ?: LinearGradient(0f, t, 0f, b - lip, LIGHT[kind], BASE[kind], Shader.TileMode.CLAMP).also { gradients[kind] = it }
        rect.set(l, t, r, b - lip)
        c.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // a soft shine across the top
        paint.color = 0x30FFFFFF
        rect.set(l + size * 0.07f, t + size * 0.045f, r - size * 0.07f, t + size * 0.30f)
        c.drawRoundRect(rect, radius * 0.66f, radius * 0.66f, paint)

        if (kind == BLOCK) {
            // a blocker is a plain slab with two grooves across it
            paint.color = Palette.withAlpha(DARK[kind], 0.55f)
            for (i in 1..2) {
                val y = t + (b - lip - t) * i / 3f
                rect.set(l + size * 0.14f, y - size * 0.022f, r - size * 0.14f, y + size * 0.022f)
                c.drawRoundRect(rect, size * 0.02f, size * 0.02f, paint)
            }
            return
        }
        // the symbol: a shadow first, then white, then its tinted detail
        val box = size * 0.60f
        val ox = left + (size - box) / 2f
        val oy = top + (size - lip - box) / 2f
        matrix.reset()
        matrix.setScale(box / 100f, box / 100f)
        matrix.postTranslate(ox, oy + size * 0.028f)
        SYMBOL[kind].transform(matrix, scaled)
        symbolPaint(kind, size, Palette.withAlpha(DARK[kind], 0.75f))
        c.drawPath(scaled, paint)

        matrix.postTranslate(0f, -size * 0.028f)
        SYMBOL[kind].transform(matrix, scaled)
        symbolPaint(kind, size, 0xFFFFFFFF.toInt())
        c.drawPath(scaled, paint)

        val detail = DETAIL[kind]
        if (detail != null) {
            detail.transform(matrix, scaled)
            if (isDetailStroked(kind)) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = size * 0.036f
                paint.strokeCap = Paint.Cap.ROUND
            } else {
                paint.style = Paint.Style.FILL
            }
            paint.color = if (kind == 1) LIGHT[4] else BASE[kind]
            c.drawPath(scaled, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun symbolPaint(kind: Int, size: Float, color: Int) {
        paint.color = color
        if (isStroked(kind)) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = size * 0.062f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
        } else {
            // a hairline of the same colour rounds off sharp corners
            paint.style = Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = size * 0.02f
            paint.strokeJoin = Paint.Join.ROUND
        }
    }

    /** Ice over a frozen tile. */
    fun drawFrozen(c: Canvas, left: Float, top: Float, w: Float, h: Float) {
        val pad = w * 0.04f
        val radius = w * 0.21f
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = 0x8CCFEFFF.toInt()
        rect.set(left + pad, top + pad, left + w - pad, top + h - pad)
        c.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * 0.05f
        paint.color = 0xE6FFFFFF.toInt()
        c.drawRoundRect(rect, radius, radius, paint)
        paint.strokeCap = Paint.Cap.ROUND
        c.drawLine(left + w * 0.22f, top + h * 0.40f, left + w * 0.40f, top + h * 0.22f, paint)
        c.drawLine(left + w * 0.60f, top + h * 0.78f, left + w * 0.78f, top + h * 0.60f, paint)
        paint.style = Paint.Style.FILL
    }

    /** A splash of ink that hides what a tile is. [alpha] fades it out as it dries; [seed] makes each one its own shape. */
    fun drawInk(c: Canvas, left: Float, top: Float, w: Float, h: Float, alpha: Float, seed: Int) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = Palette.withAlpha(0xFF17122E.toInt(), alpha)
        rect.set(left + w * 0.03f, top + h * 0.03f, left + w * 0.97f, top + h * 0.97f)
        c.drawRoundRect(rect, w * 0.24f, w * 0.24f, paint)
        paint.color = Palette.withAlpha(0xFF33265E.toInt(), alpha)
        for (i in 0 until 4) {
            val a = seed * 1.3f + i * 1.7f
            c.drawCircle(left + w * (0.5f + 0.24f * kotlin.math.cos(a)), top + h * (0.5f + 0.24f * kotlin.math.sin(a)), w * (0.09f + 0.05f * ((seed + i) % 3)), paint)
        }
        paint.color = Palette.withAlpha(0x99FFFFFF.toInt(), alpha)
        c.drawCircle(left + w * 0.30f, top + h * 0.27f, w * 0.055f, paint)
    }

    /** The glow round a surge tile. [beat] 0..1 makes it throb. */
    fun drawPower(c: Canvas, left: Float, top: Float, w: Float, h: Float, beat: Float, alpha: Float = 1f) {
        val pad = w * 0.02f
        val radius = w * 0.22f
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * (0.07f + 0.03f * beat)
        paint.color = Palette.withAlpha(0xFFFFFFFF.toInt(), alpha * (0.75f + 0.25f * beat))
        rect.set(left + pad, top + pad, left + w - pad, top + h - pad)
        c.drawRoundRect(rect, radius, radius, paint)
        paint.strokeWidth = w * 0.03f
        paint.color = Palette.withAlpha(Palette.ACCENT, alpha)
        c.drawRoundRect(rect, radius, radius, paint)
        // arrows out to both sides: the whole row goes
        paint.style = Paint.Style.FILL
        paint.color = Palette.withAlpha(0xFFFFFFFF.toInt(), alpha)
        val cy = top + h * 0.5f
        for (side in intArrayOf(-1, 1)) {
            val x = left + w * 0.5f + side * w * 0.40f
            scaled.rewind()
            scaled.moveTo(x + side * w * 0.09f, cy)
            scaled.lineTo(x - side * w * 0.03f, cy - h * 0.10f)
            scaled.lineTo(x - side * w * 0.03f, cy + h * 0.10f)
            scaled.close()
            c.drawPath(scaled, paint)
        }
    }
}
