package com.personal.tilesurge.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.personal.tilesurge.R
import com.personal.tilesurge.core.Attack
import com.personal.tilesurge.core.Goal
import kotlin.math.cos
import kotlin.math.sin

/** The game's colours. */
object Palette {
    /** The backdrops the shop sells: top and bottom colour of each. */
    val BACKDROP_NAMES = arrayOf("Indigo", "Ocean", "Forest", "Ember", "Midnight", "Plum", "Tiled wall", "Aurora", "Starlight")
    private val BACKDROPS = arrayOf(
        intArrayOf(0xFF1D1846.toInt(), 0xFF0C0A20.toInt()),
        intArrayOf(0xFF0F3552.toInt(), 0xFF06131F.toInt()),
        intArrayOf(0xFF153D2E.toInt(), 0xFF07140F.toInt()),
        intArrayOf(0xFF4A1D2A.toInt(), 0xFF170810.toInt()),
        intArrayOf(0xFF14161F.toInt(), 0xFF040407.toInt()),
        intArrayOf(0xFF3D1B52.toInt(), 0xFF140820.toInt()),
    )
    var backdrop = 0
        set(v) {
            field = v.coerceIn(0, BACKDROP_NAMES.size - 1)
        }

    /** The number [Scenery] knows a backdrop by. */
    fun sceneOf(backdrop: Int): Int = when (backdrop) {
        6 -> Scenery.PATIO
        7 -> Scenery.AURORA
        8 -> Scenery.STARLIGHT
        else -> -backdrop
    }
    fun backdropTop(i: Int): Int = BACKDROPS[i][0]
    fun backdropBottom(i: Int): Int = BACKDROPS[i][1]
    const val WELL = 0xE608071A.toInt()
    const val WELL_LINE = 0x10FFFFFF
    const val PANEL = 0xFF272158.toInt()
    const val PANEL_DARK = 0xFF15112F.toInt()
    const val PANEL_LIGHT = 0xFF3A3280.toInt()
    const val OUTLINE = 0xFF4E45A0.toInt()
    const val TEXT = 0xFFF6F3FF.toInt()
    const val TEXT_DIM = 0xFFACA5DC.toInt()
    const val TEXT_DARK = 0xFF2A1B05.toInt()
    const val ACCENT = 0xFFFFC53D.toInt()
    const val ACCENT_DARK = 0xFFC8860B.toInt()
    const val ACCENT_LIGHT = 0xFFFFE08A.toInt()
    const val TEAL = 0xFF4FD8CC.toInt()
    const val TEAL_DARK = 0xFF1F8F8C.toInt()
    const val DANGER = 0xFFFF5D5D.toInt()
    const val GOOD = 0xFF62E08E.toInt()
    const val SHADE = 0xB3070616.toInt()

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * (color ushr 24)).toInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    /** Like [mix], but [a] keeps its own transparency. */
    fun mixKeepAlpha(a: Int, b: Int, t: Float): Int = (mix(a, b, t) and 0x00FFFFFF) or (a and 0xFF000000.toInt())

    /** A colour between [a] and [b]; [t] 0 gives [a], 1 gives [b]. */
    fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val x = (a ushr shift) and 0xFF
            val y = (b ushr shift) and 0xFF
            return (x + (y - x) * u).toInt() and 0xFF
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}

/** Shared paints, fonts and small drawing helpers. Everything on screen is drawn through this. */
class Ui(context: Context) {
    val bold: Typeface = font(context, R.font.fredoka_700)
    val semi: Typeface = font(context, R.font.fredoka_600)

    /** Pixels per layout unit. A phone screen is about 360 units wide; set by the view when it is measured. */
    var unit = context.resources.displayMetrics.density

    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val rect = RectF()
    val path = Path()

    private fun font(context: Context, id: Int): Typeface = try {
        context.resources.getFont(id)
    } catch (e: Exception) {
        Typeface.DEFAULT_BOLD
    }

    /** Draws [s] with its vertical middle at [y]. */
    fun text(
        c: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.CENTER,
        face: Typeface = bold,
    ) {
        val p = textPaint
        p.typeface = face
        p.textSize = size
        p.color = color
        p.textAlign = align
        p.style = Paint.Style.FILL
        p.shader = null
        c.drawText(s, x, y - (p.ascent() + p.descent()) / 2f, p)
    }

    /** Like [text], with a dark edge so it reads over the tiles. */
    fun outlinedText(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, edge: Int, edgeWidth: Float) {
        val p = textPaint
        p.typeface = bold
        p.textSize = size
        p.textAlign = Paint.Align.CENTER
        p.shader = null
        val base = y - (p.ascent() + p.descent()) / 2f
        p.style = Paint.Style.STROKE
        p.strokeWidth = edgeWidth
        p.strokeJoin = Paint.Join.ROUND
        p.color = edge
        c.drawText(s, x, base, p)
        p.style = Paint.Style.FILL
        p.color = color
        c.drawText(s, x, base, p)
    }

    fun textWidth(s: String, size: Float, face: Typeface = bold): Float {
        textPaint.typeface = face
        textPaint.textSize = size
        return textPaint.measureText(s)
    }

    /** The largest size up to [size] at which [s] fits in [maxWidth]. */
    fun fitSize(s: String, size: Float, maxWidth: Float, face: Typeface = bold): Float {
        val w = textWidth(s, size, face)
        return if (w <= maxWidth || w <= 0f) size else size * maxWidth / w
    }

    /** A paragraph already broken into lines for a given width and size. */
    private class Wrapped(val text: String, val width: Float, val size: Float, val face: Typeface, val lines: List<String>)

    /** The few paragraphs on screen are wrapped once and remembered, not worked out again every frame. */
    private val wrapped = ArrayList<Wrapped>()

    private fun wrap(s: String, maxWidth: Float, size: Float, face: Typeface): List<String> {
        for (w in wrapped) if (w.width == maxWidth && w.size == size && w.face === face && w.text == s) return w.lines
        val lines = ArrayList<String>()
        for (block in s.split('\n')) {
            val line = StringBuilder()
            for (word in block.split(' ')) {
                val trial = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && textWidth(trial, size, face) > maxWidth) {
                    lines += line.toString()
                    line.setLength(0)
                    line.append(word)
                } else {
                    line.setLength(0)
                    line.append(trial)
                }
            }
            lines += line.toString()
        }
        if (wrapped.size >= 12) wrapped.removeAt(0)
        wrapped += Wrapped(s, maxWidth, size, face, lines)
        return lines
    }

    /**
     * Draws [s] wrapped to [maxWidth], centred on [cx], first line's middle at [top].
     * Returns the y just below the last line. A line break in [s] starts a new line.
     */
    fun paragraph(c: Canvas, s: String, cx: Float, top: Float, maxWidth: Float, size: Float, color: Int, face: Typeface = semi): Float {
        val lineHeight = size * 1.36f
        var y = top
        for (line in wrap(s, maxWidth, size, face)) {
            text(c, line, cx, y, size, color, Paint.Align.CENTER, face)
            y += lineHeight
        }
        return y - lineHeight + size * 0.7f
    }

    fun roundRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        fill.shader = null
        fill.color = color
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, radius, radius, fill)
    }

    fun roundRectLine(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int, width: Float) {
        line.color = color
        line.strokeWidth = width
        line.pathEffect = null
        rect.set(l, t, r, b)
        c.drawRoundRect(rect, radius, radius, line)
    }

    /** A raised card: the shape every panel and readout sits on. */
    fun card(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float = 12f * unit) {
        roundRect(c, l, t + 2f * unit, r, b + 2f * unit, radius, Palette.PANEL_DARK)
        roundRect(c, l, t, r, b, radius, Palette.PANEL)
        roundRectLine(c, l, t, r, b, radius, Palette.OUTLINE, 1.2f * unit)
    }

    val scenery = Scenery()
    val mascot = Mascot()
    val bosses = BossArt()

    /** Frames since the app opened: what makes the snow fall and the mascot breathe on every screen. */
    var clock = 0

    /** How far the frame being drawn is past the last tick, 0..1. Always 0 on a 60 Hz screen. */
    var ahead = 0f

    /**
     * The backdrop behind every screen: the player's own, or the scenery of [world] if one is given.
     */
    fun background(c: Canvas, w: Float, h: Float, world: Int = 0) {
        val scene = if (world > 0) world else Palette.sceneOf(Palette.backdrop)
        scenery.draw(c, scene, w, h)
        scenery.drawDrift(c, scene, w, h, clock, unit)
    }

    // ------------------------------------------------------------ icons

    fun icon(c: Canvas, which: Icon, cx: Float, cy: Float, size: Float, color: Int) {
        val s = size / 2f
        fill.shader = null
        fill.color = color
        line.color = color
        line.pathEffect = null
        line.strokeWidth = size * 0.14f
        path.rewind()
        when (which) {
            Icon.PAUSE -> {
                roundRect(c, cx - s * 0.62f, cy - s * 0.72f, cx - s * 0.16f, cy + s * 0.72f, s * 0.16f, color)
                roundRect(c, cx + s * 0.16f, cy - s * 0.72f, cx + s * 0.62f, cy + s * 0.72f, s * 0.16f, color)
            }
            Icon.BACK -> {
                path.moveTo(cx + s * 0.28f, cy - s * 0.62f)
                path.lineTo(cx - s * 0.34f, cy)
                path.lineTo(cx + s * 0.28f, cy + s * 0.62f)
                c.drawPath(path, line)
            }
            Icon.NEXT -> {
                path.moveTo(cx - s * 0.28f, cy - s * 0.62f)
                path.lineTo(cx + s * 0.34f, cy)
                path.lineTo(cx - s * 0.28f, cy + s * 0.62f)
                c.drawPath(path, line)
            }
            Icon.UP -> {
                path.moveTo(cx - s * 0.62f, cy + s * 0.28f)
                path.lineTo(cx, cy - s * 0.34f)
                path.lineTo(cx + s * 0.62f, cy + s * 0.28f)
                c.drawPath(path, line)
            }
            Icon.MINUS -> c.drawLine(cx - s * 0.55f, cy, cx + s * 0.55f, cy, line)
            Icon.PLUS -> {
                c.drawLine(cx - s * 0.55f, cy, cx + s * 0.55f, cy, line)
                c.drawLine(cx, cy - s * 0.55f, cx, cy + s * 0.55f, line)
            }
            Icon.SOUND_ON, Icon.SOUND_OFF -> {
                // a speaker...
                path.moveTo(cx - s * 0.80f, cy - s * 0.26f)
                path.lineTo(cx - s * 0.46f, cy - s * 0.26f)
                path.lineTo(cx - s * 0.02f, cy - s * 0.66f)
                path.lineTo(cx - s * 0.02f, cy + s * 0.66f)
                path.lineTo(cx - s * 0.46f, cy + s * 0.26f)
                path.lineTo(cx - s * 0.80f, cy + s * 0.26f)
                path.close()
                c.drawPath(path, fill)
                line.strokeWidth = size * 0.10f
                if (which == Icon.SOUND_ON) {
                    // ...with two waves
                    rect.set(cx - s * 0.20f, cy - s * 0.36f, cx + s * 0.38f, cy + s * 0.36f)
                    c.drawArc(rect, -50f, 100f, false, line)
                    rect.set(cx - s * 0.30f, cy - s * 0.66f, cx + s * 0.80f, cy + s * 0.66f)
                    c.drawArc(rect, -50f, 100f, false, line)
                } else {
                    // ...crossed out
                    c.drawLine(cx + s * 0.28f, cy - s * 0.30f, cx + s * 0.84f, cy + s * 0.30f, line)
                    c.drawLine(cx + s * 0.84f, cy - s * 0.30f, cx + s * 0.28f, cy + s * 0.30f, line)
                }
            }
            Icon.BUZZ_ON, Icon.BUZZ_OFF -> {
                // a phone...
                line.strokeWidth = size * 0.10f
                rect.set(cx - s * 0.30f, cy - s * 0.66f, cx + s * 0.30f, cy + s * 0.66f)
                c.drawRoundRect(rect, s * 0.14f, s * 0.14f, line)
                if (which == Icon.BUZZ_ON) {
                    // ...shaking
                    c.drawLine(cx - s * 0.60f, cy - s * 0.30f, cx - s * 0.60f, cy + s * 0.30f, line)
                    c.drawLine(cx + s * 0.60f, cy - s * 0.30f, cx + s * 0.60f, cy + s * 0.30f, line)
                    c.drawLine(cx - s * 0.88f, cy - s * 0.14f, cx - s * 0.88f, cy + s * 0.14f, line)
                    c.drawLine(cx + s * 0.88f, cy - s * 0.14f, cx + s * 0.88f, cy + s * 0.14f, line)
                } else {
                    c.drawLine(cx - s * 0.80f, cy + s * 0.70f, cx + s * 0.80f, cy - s * 0.70f, line)
                }
            }
            Icon.LOCK -> {
                roundRect(c, cx - s * 0.52f, cy - s * 0.08f, cx + s * 0.52f, cy + s * 0.70f, s * 0.16f, color)
                line.strokeWidth = size * 0.11f
                rect.set(cx - s * 0.32f, cy - s * 0.66f, cx + s * 0.32f, cy + s * 0.20f)
                c.drawArc(rect, 180f, 180f, false, line)
            }
            Icon.STAR -> {
                for (i in 0 until 10) {
                    val a = Math.toRadians(-90.0 + 36.0 * i)
                    val rad = if (i % 2 == 0) s else s * 0.45f
                    val x = cx + (Math.cos(a) * rad).toFloat()
                    val y = cy + (Math.sin(a) * rad).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, fill)
            }
            Icon.MUSIC_ON, Icon.MUSIC_OFF -> {
                // two notes joined by a beam
                c.drawCircle(cx - s * 0.42f, cy + s * 0.48f, s * 0.24f, fill)
                c.drawCircle(cx + s * 0.38f, cy + s * 0.34f, s * 0.24f, fill)
                line.strokeWidth = size * 0.09f
                c.drawLine(cx - s * 0.22f, cy + s * 0.48f, cx - s * 0.22f, cy - s * 0.52f, line)
                c.drawLine(cx + s * 0.58f, cy + s * 0.34f, cx + s * 0.58f, cy - s * 0.66f, line)
                line.strokeWidth = size * 0.13f
                c.drawLine(cx - s * 0.22f, cy - s * 0.52f, cx + s * 0.58f, cy - s * 0.66f, line)
                if (which == Icon.MUSIC_OFF) {
                    line.strokeWidth = size * 0.10f
                    c.drawLine(cx - s * 0.80f, cy + s * 0.80f, cx + s * 0.80f, cy - s * 0.80f, line)
                }
            }
            Icon.CHECK -> {
                path.moveTo(cx - s * 0.56f, cy + s * 0.02f)
                path.lineTo(cx - s * 0.14f, cy + s * 0.44f)
                path.lineTo(cx + s * 0.60f, cy - s * 0.40f)
                c.drawPath(path, line)
            }
            Icon.MAP -> {
                // a flag on a hill
                line.strokeWidth = size * 0.11f
                c.drawLine(cx - s * 0.30f, cy - s * 0.74f, cx - s * 0.30f, cy + s * 0.40f, line)
                path.moveTo(cx - s * 0.30f, cy - s * 0.78f)
                path.lineTo(cx + s * 0.62f, cy - s * 0.42f)
                path.lineTo(cx - s * 0.30f, cy - s * 0.06f)
                path.close()
                c.drawPath(path, fill)
                rect.set(cx - s * 0.86f, cy + s * 0.30f, cx + s * 0.86f, cy + s * 1.20f)
                c.drawArc(rect, 180f, 180f, true, fill)
            }
            Icon.INFINITY -> {
                line.strokeWidth = size * 0.13f
                for (i in 0..32) {
                    val a = i / 32f * 6.2832f
                    val d = 1f + sin(a) * sin(a)
                    val x = cx + s * 0.86f * cos(a) / d
                    val y = cy + s * 1.1f * sin(a) * cos(a) / d
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                c.drawPath(path, line)
            }
            Icon.SWORDS -> {
                line.strokeWidth = size * 0.11f
                for (k in SIDES) {
                    c.drawLine(cx - k * s * 0.62f, cy - s * 0.66f, cx + k * s * 0.40f, cy + s * 0.36f, line)
                    c.drawLine(cx + k * s * 0.12f, cy + s * 0.56f, cx + k * s * 0.60f, cy + s * 0.08f, line)
                    c.drawLine(cx + k * s * 0.42f, cy + s * 0.38f, cx + k * s * 0.68f, cy + s * 0.68f, line)
                }
            }
            Icon.PUZZLE -> {
                roundRect(c, cx - s * 0.70f, cy - s * 0.36f, cx + s * 0.36f, cy + s * 0.70f, s * 0.12f, color)
                c.drawCircle(cx - s * 0.17f, cy - s * 0.48f, s * 0.24f, fill)
                c.drawCircle(cx + s * 0.50f, cy + s * 0.17f, s * 0.24f, fill)
            }
            Icon.TIMER -> {
                line.strokeWidth = size * 0.11f
                c.drawCircle(cx, cy + s * 0.12f, s * 0.60f, line)
                c.drawLine(cx, cy + s * 0.12f, cx + s * 0.24f, cy - s * 0.12f, line)
                c.drawLine(cx - s * 0.20f, cy - s * 0.80f, cx + s * 0.20f, cy - s * 0.80f, line)
            }
            Icon.CALENDAR -> {
                line.strokeWidth = size * 0.10f
                rect.set(cx - s * 0.68f, cy - s * 0.52f, cx + s * 0.68f, cy + s * 0.72f)
                c.drawRoundRect(rect, s * 0.16f, s * 0.16f, line)
                c.drawLine(cx - s * 0.66f, cy - s * 0.14f, cx + s * 0.66f, cy - s * 0.14f, line)
                for (k in SIDES) c.drawLine(cx + k * s * 0.34f, cy - s * 0.76f, cx + k * s * 0.34f, cy - s * 0.42f, line)
                roundRect(c, cx - s * 0.06f, cy + s * 0.12f, cx + s * 0.40f, cy + s * 0.50f, s * 0.08f, color)
            }
            Icon.TARGET -> {
                line.strokeWidth = size * 0.10f
                c.drawCircle(cx, cy, s * 0.72f, line)
                c.drawCircle(cx, cy, s * 0.38f, line)
                c.drawCircle(cx, cy, s * 0.13f, fill)
            }
            Icon.BAG -> {
                roundRect(c, cx - s * 0.64f, cy - s * 0.28f, cx + s * 0.64f, cy + s * 0.76f, s * 0.20f, color)
                line.strokeWidth = size * 0.10f
                rect.set(cx - s * 0.32f, cy - s * 0.78f, cx + s * 0.32f, cy + s * 0.10f)
                c.drawArc(rect, 180f, 180f, false, line)
            }
            Icon.HELP -> {
                line.strokeWidth = size * 0.13f
                rect.set(cx - s * 0.40f, cy - s * 0.74f, cx + s * 0.40f, cy + s * 0.06f)
                c.drawArc(rect, 180f, 245f, false, line)
                c.drawLine(cx, cy + s * 0.04f, cx, cy + s * 0.22f, line)
                c.drawCircle(cx, cy + s * 0.62f, s * 0.12f, fill)
            }
            Icon.COIN -> {
                c.drawCircle(cx, cy, s * 0.80f, fill)
                fill.color = Palette.withAlpha(0xFF000000.toInt(), 0.28f)
                rect.set(cx - s * 0.18f, cy - s * 0.42f, cx + s * 0.18f, cy + s * 0.42f)
                c.drawRoundRect(rect, s * 0.08f, s * 0.08f, fill)
            }
            Icon.HORNS -> {
                // a small horned head
                c.drawCircle(cx, cy + s * 0.18f, s * 0.54f, fill)
                for (k in SIDES) {
                    path.rewind()
                    path.moveTo(cx + k * s * 0.20f, cy - s * 0.26f)
                    path.quadTo(cx + k * s * 0.72f, cy - s * 0.26f, cx + k * s * 0.72f, cy - s * 0.82f)
                    path.quadTo(cx + k * s * 0.98f, cy - s * 0.18f, cx + k * s * 0.46f, cy + s * 0.10f)
                    path.close()
                    c.drawPath(path, fill)
                }
                fill.color = Palette.withAlpha(0xFF000000.toInt(), 0.45f)
                for (k in SIDES) c.drawCircle(cx + k * s * 0.21f, cy + s * 0.12f, s * 0.11f, fill)
            }
            Icon.LINE -> {
                line.strokeWidth = size * 0.12f
                c.drawLine(cx - s * 0.72f, cy + s * 0.56f, cx + s * 0.72f, cy + s * 0.56f, line)
                path.moveTo(cx - s * 0.44f, cy - s * 0.02f)
                path.lineTo(cx, cy - s * 0.52f)
                path.lineTo(cx + s * 0.44f, cy - s * 0.02f)
                c.drawPath(path, line)
            }
            Icon.BRICK -> {
                roundRect(c, cx - s * 0.74f, cy - s * 0.52f, cx + s * 0.74f, cy - s * 0.06f, s * 0.10f, color)
                roundRect(c, cx - s * 0.74f, cy + s * 0.08f, cx - s * 0.08f, cy + s * 0.54f, s * 0.10f, color)
                roundRect(c, cx + s * 0.08f, cy + s * 0.08f, cx + s * 0.74f, cy + s * 0.54f, s * 0.10f, color)
            }
            Icon.LINK -> {
                line.strokeWidth = size * 0.12f
                c.save()
                c.rotate(-40f, cx, cy)
                rect.set(cx - s * 0.84f, cy - s * 0.27f, cx + s * 0.12f, cy + s * 0.27f)
                c.drawRoundRect(rect, s * 0.27f, s * 0.27f, line)
                rect.set(cx - s * 0.12f, cy - s * 0.27f, cx + s * 0.84f, cy + s * 0.27f)
                c.drawRoundRect(rect, s * 0.27f, s * 0.27f, line)
                c.restore()
            }
            Icon.HOURGLASS -> {
                line.strokeWidth = size * 0.11f
                for (k in SIDES) {
                    c.drawLine(cx - s * 0.52f, cy + k * s * 0.74f, cx + s * 0.52f, cy + k * s * 0.74f, line)
                    path.moveTo(cx - s * 0.36f, cy + k * s * 0.66f)
                    path.lineTo(cx + s * 0.36f, cy + k * s * 0.66f)
                    path.lineTo(cx, cy)
                    path.close()
                }
                c.drawPath(path, fill)
            }
            Icon.BASKET -> {
                path.moveTo(cx - s * 0.76f, cy - s * 0.10f)
                path.lineTo(cx + s * 0.76f, cy - s * 0.10f)
                path.lineTo(cx + s * 0.50f, cy + s * 0.70f)
                path.lineTo(cx - s * 0.50f, cy + s * 0.70f)
                path.close()
                c.drawPath(path, fill)
                line.strokeWidth = size * 0.10f
                rect.set(cx - s * 0.44f, cy - s * 0.74f, cx + s * 0.44f, cy + s * 0.50f)
                c.drawArc(rect, 190f, 160f, false, line)
            }
            Icon.FLAKE -> {
                line.strokeWidth = size * 0.10f
                for (i in 0..2) {
                    val a = i * 1.0472f + 0.5236f
                    c.drawLine(cx - cos(a) * s * 0.76f, cy - sin(a) * s * 0.76f, cx + cos(a) * s * 0.76f, cy + sin(a) * s * 0.76f, line)
                }
                c.drawCircle(cx, cy, s * 0.20f, fill)
            }
            Icon.COMBO -> for (i in 0..3) {
                val x = cx + (if (i % 2 == 0) -1 else 1) * s * 0.38f
                val y = cy + (if (i < 2) -1 else 1) * s * 0.38f
                roundRect(c, x - s * 0.31f, y - s * 0.31f, x + s * 0.31f, y + s * 0.31f, s * 0.12f, color)
            }
            Icon.SHUFFLE -> {
                line.strokeWidth = size * 0.11f
                for (k in SIDES) {
                    path.moveTo(cx - s * 0.74f, cy + k * s * 0.40f)
                    path.cubicTo(cx, cy + k * s * 0.40f, cx - s * 0.10f, cy - k * s * 0.40f, cx + s * 0.62f, cy - k * s * 0.40f)
                    path.moveTo(cx + s * 0.42f, cy - k * s * 0.40f - s * 0.24f)
                    path.lineTo(cx + s * 0.70f, cy - k * s * 0.40f)
                    path.lineTo(cx + s * 0.42f, cy - k * s * 0.40f + s * 0.24f)
                }
                c.drawPath(path, line)
            }
            Icon.INK -> {
                c.drawCircle(cx, cy, s * 0.46f, fill)
                for (i in 0..5) {
                    val a = i * 1.0472f + 0.3f
                    val d = if (i % 2 == 0) 0.62f else 0.50f
                    c.drawCircle(cx + cos(a) * s * d, cy + sin(a) * s * d, s * (if (i % 2 == 0) 0.16f else 0.22f), fill)
                }
            }
            Icon.HURRY -> {
                for (k in 0..1) {
                    val x = cx - s * 0.62f + k * s * 0.64f
                    path.moveTo(x, cy - s * 0.52f)
                    path.lineTo(x + s * 0.66f, cy)
                    path.lineTo(x, cy + s * 0.52f)
                    path.close()
                }
                c.drawPath(path, fill)
            }
            Icon.SHIELD -> {
                path.moveTo(cx, cy - s * 0.78f)
                path.lineTo(cx + s * 0.62f, cy - s * 0.52f)
                path.cubicTo(cx + s * 0.62f, cy + s * 0.20f, cx + s * 0.34f, cy + s * 0.60f, cx, cy + s * 0.80f)
                path.cubicTo(cx - s * 0.34f, cy + s * 0.60f, cx - s * 0.62f, cy + s * 0.20f, cx - s * 0.62f, cy - s * 0.52f)
                path.close()
                c.drawPath(path, fill)
            }
        }
    }
}

enum class Icon {
    PAUSE, BACK, NEXT, UP, MINUS, PLUS, SOUND_ON, SOUND_OFF, BUZZ_ON, BUZZ_OFF, LOCK, CHECK, STAR, MUSIC_ON, MUSIC_OFF,

    // ways to play, and places to go
    MAP, INFINITY, SWORDS, PUZZLE, TIMER, CALENDAR, TARGET, BAG, HELP, COIN, HORNS,

    // what stages ask for and bosses do
    LINE, BRICK, LINK, HOURGLASS, BASKET, FLAKE, COMBO, SHUFFLE, INK, HURRY, SHIELD,
}

/** The picture for what a stage asks for. */
fun Goal.icon(): Icon = when (this) {
    Goal.LINE -> Icon.LINE
    Goal.BREAK -> Icon.BRICK
    Goal.CHAINS -> Icon.LINK
    Goal.SURVIVE -> Icon.HOURGLASS
    Goal.COLLECT -> Icon.BASKET
    Goal.THAW -> Icon.FLAKE
    Goal.COMBOS -> Icon.COMBO
    Goal.RUSH -> Icon.TIMER
}

fun Attack.icon(): Icon = when (this) {
    Attack.BLOCKS -> Icon.BRICK
    Attack.FREEZE -> Icon.FLAKE
    Attack.SHOVE -> Icon.UP
    Attack.SHUFFLE -> Icon.SHUFFLE
    Attack.INK -> Icon.INK
    Attack.HURRY -> Icon.HURRY
    Attack.SHIELD -> Icon.SHIELD
}

enum class ButtonStyle {
    /** The main action on a screen: amber. */
    PRIMARY,

    /** Everything else. */
    PLAIN,

    /** A chosen option in a row of options. */
    SELECTED,
}

/** A button drawn by the game itself. Screens lay these out, and [Scene] handles pressing them. */
class Button(var label: String, var style: ButtonStyle = ButtonStyle.PLAIN, val onClick: () -> Unit) {
    val rect = RectF()
    var icon: Icon? = null

    /** A smaller second line under the label. */
    var note: String? = null

    /** If 0 or more, three stars are drawn under the label with this many lit, instead of [note]. */
    var stars = -1
    var pressed = false
    var enabled = true
    var visible = true

    /** Label size in layout units; 0 picks one from the button's height. */
    var textUnits = 0f

    /** If set, [icon] is drawn in a patch of this colour at the left, and the writing starts beside it. */
    var chip = 0

    /** Something to notice: a dot in the corner. */
    var dot = false

    /** A bar along the bottom, 0..1; below 0 there is none. */
    var progress = -1f

    fun set(l: Float, t: Float, r: Float, b: Float) = rect.set(l, t, r, b)

    /** True if a touch at [x], [y] is on the button. A little slack around the edge helps small buttons. */
    fun hit(x: Float, y: Float, slack: Float): Boolean =
        visible && enabled && x >= rect.left - slack && x <= rect.right + slack && y >= rect.top - slack && y <= rect.bottom + slack

    fun draw(c: Canvas, ui: Ui) {
        if (!visible) return
        val u = ui.unit
        val h = rect.height()
        val radius = minOf(h * 0.32f, 16f * u)
        val lip = minOf(4f * u, h * 0.12f)
        val face: Int
        val edge: Int
        val ink: Int
        when (style) {
            ButtonStyle.PRIMARY -> {
                face = Palette.ACCENT
                edge = Palette.ACCENT_DARK
                ink = Palette.TEXT_DARK
            }
            ButtonStyle.SELECTED -> {
                face = Palette.TEAL
                edge = Palette.TEAL_DARK
                ink = 0xFF06272A.toInt()
            }
            ButtonStyle.PLAIN -> {
                face = Palette.PANEL_LIGHT
                edge = Palette.PANEL_DARK
                ink = Palette.TEXT
            }
        }
        val alpha = if (enabled) 1f else 0.38f
        val down = if (pressed && enabled) lip else 0f
        // the edge the button sits on, then the face, pushed down while pressed
        ui.roundRect(c, rect.left, rect.top + lip, rect.right, rect.bottom, radius, Palette.withAlpha(edge, alpha))
        ui.roundRect(c, rect.left, rect.top + down, rect.right, rect.bottom - lip + down, radius, Palette.withAlpha(face, alpha))
        if (style == ButtonStyle.PLAIN) {
            ui.roundRectLine(c, rect.left, rect.top + down, rect.right, rect.bottom - lip + down, radius,
                Palette.withAlpha(Palette.OUTLINE, alpha), 1.2f * u)
        }
        val cx = rect.centerX()
        // the words move up a little to make room for a bar
        val cy = rect.top + down + (h - lip) / 2f - (if (progress >= 0f) 5f * u else 0f)
        val inkA = Palette.withAlpha(ink, alpha)
        val ic = icon
        if (ic != null && label.isEmpty()) {
            ui.icon(c, ic, cx, cy, minOf(rect.width(), h - lip) * 0.52f, inkA)
            return
        }
        val size = (if (textUnits > 0f) textUnits * u else (h - lip) * 0.40f)
        val fitted = ui.fitSize(label, size, rect.width() - 16f * u)
        if (stars >= 0) {
            ui.text(c, label, cx, cy - size * 0.36f, fitted, inkA)
            val star = size * 0.62f
            for (i in 0 until 3) {
                val color = if (i < stars) Palette.ACCENT else Palette.withAlpha(ink, alpha * 0.22f)
                ui.icon(c, Icon.STAR, cx + (i - 1) * star * 1.15f, cy + size * 0.66f, star, color)
            }
            return
        }
        val n = note
        if (dot) {
            ui.fill.shader = null
            ui.fill.color = Palette.DANGER
            c.drawCircle(rect.right - 7f * u, rect.top + down + 7f * u, 5f * u, ui.fill)
        }
        if (progress >= 0f) {
            val l = rect.left + 14f * u
            val r = rect.right - 14f * u
            val y = rect.bottom - lip + down - 11f * u
            ui.roundRect(c, l, y, r, y + 5f * u, 2.5f * u, Palette.withAlpha(ink, 0.22f))
            if (progress > 0.02f) ui.roundRect(c, l, y, l + (r - l) * progress.coerceAtMost(1f), y + 5f * u, 2.5f * u, Palette.withAlpha(ink, 0.85f))
        }
        if (chip != 0 && ic != null) {
            val k = minOf(h - lip - 14f * u, 40f * u)
            val l = rect.left + 8f * u
            ui.roundRect(c, l, cy - k / 2f, l + k, cy + k / 2f, k * 0.30f, Palette.withAlpha(chip, alpha))
            ui.icon(c, ic, l + k / 2f, cy, k * 0.62f, Palette.withAlpha(0xFFFFFFFF.toInt(), alpha))
            val tx = l + k + 9f * u
            val room = rect.right - 8f * u - tx
            val ty = if (n == null) cy else cy - size * 0.40f
            ui.text(c, label, tx, ty, ui.fitSize(label, size, room), inkA, Paint.Align.LEFT)
            if (n != null) {
                ui.text(c, n, tx, cy + size * 0.58f, ui.fitSize(n, size * 0.70f, room, ui.semi), Palette.withAlpha(ink, alpha * 0.72f), Paint.Align.LEFT, ui.semi)
            }
            return
        }
        if (n == null) {
            ui.text(c, label, cx, cy, fitted, inkA)
        } else {
            ui.text(c, label, cx, cy - size * 0.36f, fitted, inkA)
            val noteSize = ui.fitSize(n, size * 0.52f, rect.width() - 16f * u, ui.semi)
            ui.text(c, n, cx, cy + size * 0.62f, noteSize, Palette.withAlpha(ink, alpha * 0.75f), face = ui.semi)
        }
    }
}
