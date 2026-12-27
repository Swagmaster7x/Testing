package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * A small box of drawing tools for the pictures: the mascot, the bosses, the scenery and the fancier tiles.
 * Everything is flat shapes in whatever units the canvas has been scaled to. [tint] washes every colour drawn
 * towards [tintColor] (a boss flashes white when it is hit).
 */
class Pen {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val path = Path()
    private val box = RectF()
    lateinit var c: Canvas
    var tint = 0f
    var tintColor = 0xFFFFFFFF.toInt()

    private fun use(color: Int, stroke: Float = 0f) {
        paint.shader = null
        paint.color = if (tint > 0f) Palette.mixKeepAlpha(color, tintColor, tint) else color
        if (stroke > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
        } else {
            paint.style = Paint.Style.FILL
        }
    }

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
        use(color)
        box.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(box, paint)
    }

    fun ring(cx: Float, cy: Float, rx: Float, ry: Float, width: Float, color: Int) {
        use(color, width)
        box.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawOval(box, paint)
    }

    fun dot(cx: Float, cy: Float, r: Float, color: Int) {
        use(color)
        c.drawCircle(cx, cy, r, paint)
    }

    fun rect(l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = 0f) {
        use(color)
        box.set(l, t, r, b)
        if (radius > 0f) c.drawRoundRect(box, radius, radius, paint) else c.drawRect(box, paint)
    }

    fun frame(l: Float, t: Float, r: Float, b: Float, width: Float, color: Int, radius: Float = 0f) {
        use(color, width)
        box.set(l, t, r, b)
        c.drawRoundRect(box, radius, radius, paint)
    }

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        use(color, width)
        c.drawLine(x1, y1, x2, y2, paint)
    }

    fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, sweep: Float, width: Float, color: Int) {
        use(color, width)
        box.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawArc(box, from, sweep, false, paint)
    }

    /** A filled slice of an oval, closed along its chord: half-moons, mouths, domes. */
    fun chord(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, sweep: Float, color: Int) {
        path.rewind()
        box.set(cx - rx, cy - ry, cx + rx, cy + ry)
        path.addArc(box, from, sweep)
        path.close()
        use(color)
        c.drawPath(path, paint)
    }

    /** A filled polygon through x, y, x, y... */
    fun poly(color: Int, vararg xy: Float) {
        trace(xy, true)
        use(color)
        c.drawPath(path, paint)
    }

    fun polyLine(width: Float, color: Int, vararg xy: Float) {
        trace(xy, false)
        use(color, width)
        c.drawPath(path, paint)
    }

    private fun trace(xy: FloatArray, close: Boolean) {
        path.rewind()
        path.moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) {
            path.lineTo(xy[i], xy[i + 1])
            i += 2
        }
        if (close) path.close()
    }

    /** Fills whatever [build] draws. */
    inline fun shape(color: Int, build: Path.() -> Unit) {
        path.rewind()
        path.build()
        fillPath(color)
    }

    inline fun stroke(width: Float, color: Int, build: Path.() -> Unit) {
        path.rewind()
        path.build()
        strokePath(width, color)
    }

    fun fillPath(color: Int) {
        use(color)
        c.drawPath(path, paint)
    }

    fun strokePath(width: Float, color: Int) {
        use(color, width)
        c.drawPath(path, paint)
    }

    /** A star or a cog: [points] tips at [outer], and dips between them at [inner]. */
    fun star(cx: Float, cy: Float, outer: Float, inner: Float, points: Int, color: Int, turn: Float = -90f) {
        path.rewind()
        for (i in 0 until points * 2) {
            val a = Math.toRadians(turn + 180.0 * i / points)
            val r = if (i % 2 == 0) outer else inner
            val x = cx + (cos(a) * r).toFloat()
            val y = cy + (sin(a) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fillPath(color)
    }
}
