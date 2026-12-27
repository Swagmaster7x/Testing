package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.personal.tilesurge.core.Attack
import com.personal.tilesurge.core.BossEventType
import com.personal.tilesurge.core.BossFight
import kotlin.math.abs
import kotlin.math.sin

/**
 * The ring beside the well in a boss fight: the boss, the mascot facing it, the boss's health, and what it is about to
 * do. Each clear sends a spark flying from the well to the boss, and the blow lands when the spark does.
 */
class BossArena(private val app: App, val fight: BossFight) {
    private val ui = app.ui
    val rect = RectF()

    private var hurt = 0f
    private var strike = 0f
    private var down = 0f

    /** The health the bar shows (it follows the blows as they land) and the paler bar that trails behind it. */
    private var shown = fight.health.toFloat()
    private var trail = shown

    /** A blow on its way. Sent by the player it flies to the boss; sent by the boss ([damage] 0) it flies to the well. */
    private class Orb(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val damage: Int, val color: Int) {
        var age = 0
    }

    private class Note(val text: String, val color: Int, val size: Float) {
        var age = 0
    }

    private val orbs = ArrayList<Orb>()
    private val notes = ArrayList<Note>()

    // where things stand; worked out by [place]
    private var bossX = 0f
    private var bossY = 0f
    private var bossSize = 0f
    private var petX = 0f
    private var petY = 0f
    private var petSize = 0f
    private val upright: Boolean get() = rect.height() > rect.width()

    /** True once the beaten boss is flat on its back. */
    val isFlat: Boolean get() = down >= 1f

    fun place(l: Float, t: Float, r: Float, b: Float) {
        val u = ui.unit
        rect.set(l, t, r, b)
        if (upright) {
            bossSize = minOf(rect.width() * 0.92f, rect.height() * 0.34f)
            bossX = rect.centerX()
            bossY = t + bossSize + 14f * u
            petSize = minOf(rect.width() * 0.5f, rect.height() * 0.17f)
            petX = rect.centerX()
            petY = b - 12f * u
        } else {
            bossSize = rect.height() * 0.98f
            bossX = r - 46f * u
            bossY = b - 7f * u
            petSize = rect.height() * 0.62f
            petX = l + 30f * u
            petY = b - 8f * u
        }
    }

    /**
     * Shows what the fight has done since the last call, and moves everything on by a frame.
     * @param fromX where the last clear was, and [fromY]; [wellX], [wellY] the middle of the well
     */
    fun tick(fromX: Float, fromY: Float, wellX: Float, wellY: Float, onAttack: (Attack) -> Unit, onRage: () -> Unit) {
        for (e in fight.events) {
            when (e.type) {
                BossEventType.HIT -> orbs += Orb(fromX, fromY, bossX, bossY - bossSize * 0.45f, e.a, Palette.ACCENT_LIGHT)
                BossEventType.BLOCKED -> {
                    note("BLOCKED", Palette.TEAL, 12f)
                    app.sound.play(Sfx.BOSS_BLOCK)
                }
                BossEventType.STAGGER -> Unit
                BossEventType.ATTACK -> {
                    strike = 1f
                    app.sound.play(Sfx.BOSS_ATTACK)
                    app.buzz(strong = true)
                    val a = e.attack ?: continue
                    if (a != Attack.SHIELD) orbs += Orb(bossX, bossY - bossSize * 0.45f, wellX, wellY, 0, Palette.DANGER)
                    onAttack(a)
                }
                BossEventType.RAGE -> {
                    strike = 1f
                    app.sound.play(Sfx.BOSS_RAGE)
                    app.buzz(strong = true)
                    onRage()
                }
                BossEventType.DOWN -> Unit
            }
        }
        fight.events.clear()

        var i = orbs.size - 1
        while (i >= 0) {
            val o = orbs[i]
            if (++o.age >= FLIGHT) {
                orbs.removeAt(i)
                if (o.damage > 0) land(o.damage)
            }
            i--
        }
        i = notes.size - 1
        while (i >= 0) {
            if (++notes[i].age >= NOTE_FRAMES) notes.removeAt(i)
            i--
        }
        hurt = maxOf(0f, hurt - 0.06f)
        strike = maxOf(0f, strike - 0.045f)
        if (trail > shown) trail = maxOf(shown, trail - maxOf(0.35f, (trail - shown) * 0.06f))
        if (fight.isDown && orbs.none { it.damage > 0 } && down < 1f) {
            if (down == 0f) {
                app.sound.play(Sfx.BOSS_DOWN)
                app.buzz(strong = true)
            }
            down = minOf(1f, down + 0.03f)
        }
        // a last warning before it lets go
        if (!fight.isDown && fight.chargeNeeded - fight.charge == 60) app.sound.play(Sfx.WARN, rate = 0.7f, volume = 0.6f)
    }

    private fun land(damage: Int) {
        shown = maxOf(fight.health.toFloat(), shown - damage)
        hurt = 1f
        note("−$damage", if (damage >= 12) Palette.ACCENT else 0xFFFFFFFF.toInt(), if (damage >= 12) 21f else 15f)
        app.sound.play(Sfx.BOSS_HIT, rate = if (damage >= 12) 0.85f else 1.15f, volume = if (damage >= 12) 1f else 0.7f)
    }

    private fun note(text: String, color: Int, size: Float) {
        if (notes.size >= 5) notes.removeAt(0)
        notes += Note(text, color, size)
    }

    fun draw(c: Canvas, clock: Int, mood: Mood) {
        val u = ui.unit
        val r = rect
        ui.roundRect(c, r.left, r.top + 2f * u, r.right, r.bottom + 2f * u, 14f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.9f))
        ui.roundRect(c, r.left, r.top, r.right, r.bottom, 14f * u, Palette.withAlpha(if (fight.raging) 0xFF4A1C3E.toInt() else Palette.PANEL, 0.92f))
        val pulse = 0.5f + 0.5f * sin(clock * 0.2f)
        ui.roundRectLine(c, r.left, r.top, r.right, r.bottom, 14f * u,
            if (fight.raging) Palette.mix(Palette.OUTLINE, Palette.DANGER, 0.5f + 0.5f * pulse) else Palette.OUTLINE, 1.4f * u)

        val left = if (fight.isDown) 0f else fight.charge.toFloat() / fight.chargeNeeded
        ui.mascot.draw(c, petX, petY, petSize, mood, clock, if (upright) 0f else 1f)
        ui.bosses.draw(c, fight.def.world, bossX, bossY, bossSize, clock,
            BossPose(hurt = hurt, wind = left, rage = fight.raging && !fight.isDown, down = down, strike = strike))
        if (fight.shield > 0) {
            // a bubble, thin at the end of its time
            val fade = minOf(1f, fight.shield / 60f)
            val rad = bossSize * 0.56f
            ui.fill.shader = null
            ui.fill.color = Palette.withAlpha(Palette.TEAL, (0.16f + 0.06f * pulse) * fade)
            c.drawCircle(bossX, bossY - bossSize * 0.46f, rad, ui.fill)
            ui.line.pathEffect = null
            ui.line.color = Palette.withAlpha(Palette.TEAL, 0.9f * fade)
            ui.line.strokeWidth = 2.4f * u
            c.drawCircle(bossX, bossY - bossSize * 0.46f, rad, ui.line)
        }
        if (upright) drawBars(c, r.left + 12f * u, r.right - 12f * u, bossY + 20f * u, clock)
        else drawBars(c, r.left + 60f * u, r.right - 94f * u, r.top + 15f * u, clock)

        for (n in notes) {
            val t = n.age.toFloat() / NOTE_FRAMES
            val y = bossY - bossSize * 0.62f - 26f * u * t
            ui.outlinedText(c, n.text, bossX - 4f * u, y, n.size * u * (if (n.age < 6) 0.7f + 0.3f * n.age / 6f else 1f),
                Palette.withAlpha(n.color, minOf(1f, (1f - t) * 3f)), Palette.withAlpha(Palette.PANEL_DARK, minOf(1f, (1f - t) * 3f)), 5f * u)
        }
    }

    /** Its name, its health, and what is coming next with a ring that fills until it does. */
    private fun drawBars(c: Canvas, l: Float, r: Float, y: Float, clock: Int) {
        val u = ui.unit
        val w = r - l
        val name = fight.def.name
        ui.text(c, name, l, y, ui.fitSize(name, 15f * u, w), Palette.TEXT, Paint.Align.LEFT)
        val t = y + 12f * u
        val h = 12f * u
        ui.roundRect(c, l, t, r, t + h, h / 2f, Palette.PANEL_DARK)
        val pale = w * trail / fight.maxHealth
        if (pale > h) ui.roundRect(c, l, t, l + pale, t + h, h / 2f, 0xCCFFE9D0.toInt())
        val now = w * shown / fight.maxHealth
        if (now > h) ui.roundRect(c, l, t, l + now, t + h, h / 2f, if (fight.raging) Palette.DANGER else 0xFFE8476A.toInt())
        ui.text(c, shown.toInt().toString(), l + w / 2f, t + h / 2f, 9.5f * u, 0xFFFFFFFF.toInt(), face = ui.semi)

        val cy = t + h + 19f * u
        val rad = 12.5f * u
        val cx = l + rad
        val f = if (fight.isDown) 0f else fight.charge.toFloat() / fight.chargeNeeded
        val soon = f > 0.78f
        val color = if (soon) Palette.DANGER else Palette.ACCENT
        ui.fill.shader = null
        ui.fill.color = Palette.PANEL_DARK
        c.drawCircle(cx, cy, rad, ui.fill)
        ui.line.pathEffect = null
        ui.line.strokeWidth = 3f * u
        ui.line.color = color
        ui.rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        if (f > 0.01f) c.drawArc(ui.rect, -90f, 360f * f, false, ui.line)
        val beat = if (soon) 1f + 0.12f * abs(sin(clock * 0.3f)) else 1f
        ui.icon(c, fight.next.icon(), cx, cy, 14f * u * beat, color)
        val tx = cx + rad + 8f * u
        val shielded = fight.shield > 0
        val top = if (shielded) "SHIELD ${(fight.shield + 59) / 60}" else if (soon) "HERE IT COMES" else "NEXT"
        val low = if (shielded) "chains and combos" else fight.next.label
        ui.text(c, top, tx, cy - 6f * u, ui.fitSize(top, 9f * u, r - tx, ui.semi), if (shielded) Palette.TEAL else if (soon) Palette.DANGER else Palette.TEXT_DIM, Paint.Align.LEFT, ui.semi)
        ui.text(c, low, tx, cy + 6.5f * u, ui.fitSize(low, 13f * u, r - tx), Palette.TEXT, Paint.Align.LEFT)
    }

    /** The blows in flight, over everything else. */
    fun drawOrbs(c: Canvas) {
        val u = ui.unit
        ui.fill.shader = null
        for (o in orbs) {
            for (k in 0..4) {
                val t = ((o.age + ui.ahead - k * 0.9f) / FLIGHT).coerceIn(0f, 1f)
                val e = t * t * (3f - 2f * t)
                // it bows out to one side on the way
                val x = o.x0 + (o.x1 - o.x0) * e + sin(t * 3.14f) * 26f * u * (if (o.x0 < o.x1) -1 else 1)
                val y = o.y0 + (o.y1 - o.y0) * e
                val big = if (o.damage >= 12 || o.damage == 0) 7f else 5f
                ui.fill.color = Palette.withAlpha(o.color, 1f - k * 0.19f)
                c.drawCircle(x, y, (big - k * 0.8f) * u, ui.fill)
            }
        }
    }

    private companion object {
        const val FLIGHT = 18
        const val NOTE_FRAMES = 52
    }
}
