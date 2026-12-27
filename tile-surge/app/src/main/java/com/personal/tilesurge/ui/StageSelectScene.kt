package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import com.personal.tilesurge.core.Bosses
import com.personal.tilesurge.core.Puzzles
import com.personal.tilesurge.core.Stages
import kotlin.math.abs
import kotlin.math.sin

/**
 * The map of Stage Clear, a world to a page with its boss at the foot, or (with [puzzles]) the pages of puzzles.
 * Swipe, or tap the arrows, to turn the page. Each stage opens when the one before it has been cleared.
 */
class StageSelectScene(app: App, private val puzzles: Boolean = false, page: Int = -1) : Scene(app) {

    private val count = if (puzzles) Puzzles.COUNT else Stages.COUNT
    private val done = if (puzzles) app.prefs.puzzlesSolved else app.prefs.stagesCleared

    /** The first number on each page, and the last. */
    private val pages: List<IntRange> =
        if (puzzles) (1..count step PUZZLES_PER_PAGE).map { it..minOf(count, it + PUZZLES_PER_PAGE - 1) }
        else Stages.worlds.map { it.first..it.last }

    var page = 0
        private set
    private var shift = 0f
    private var from = 0

    internal val backButton = Button("") { app.go(TitleScene(app)) }.apply { icon = Icon.BACK }
    internal val previousButton = Button("") { turn(-1) }.apply { icon = Icon.BACK }
    internal val nextButton = Button("") { turn(1) }.apply { icon = Icon.NEXT }
    internal val stageButtons = (1..count).map { n ->
        Button("") { app.go(PlayScene(app, if (puzzles) Setup.Puzzle(n) else Setup.Stage(n))) }
    }
    internal val bossButtons = if (puzzles) emptyList() else Bosses.all.map { b -> Button(b.name) { app.go(PlayScene(app, Setup.Boss(b.world))) } }

    private val stars = IntArray(count)
    private val pageStars = IntArray(pages.size)
    private var titleY = 0f
    private var headTop = 0f

    /** Where the current swipe began, or -1. */
    private var swipeX = -1f
    private var swiped = false

    init {
        for ((i, b) in stageButtons.withIndex()) {
            val n = i + 1
            val open = if (puzzles) app.prefs.isPuzzleOpen(n) else app.prefs.isUnlocked(n)
            b.label = n.toString()
            when {
                !open -> {
                    b.icon = Icon.LOCK
                    b.enabled = false
                }
                n <= done -> if (puzzles) b.note = "solved" else {
                    stars[i] = Stages.get(n).stars(app.prefs.bestStageFrames(n))
                    b.stars = stars[i]
                }
                else -> {
                    b.note = if (puzzles) Puzzles.get(n).moves.let { if (it == 1) "1 move" else "$it moves" } else "next"
                    b.style = ButtonStyle.PRIMARY
                }
            }
        }
        for ((p, r) in pages.withIndex()) pageStars[p] = r.sumOf { stars[it - 1] }
        for ((i, b) in bossButtons.withIndex()) {
            val open = app.prefs.isBossOpen(i + 1)
            b.enabled = open
            b.style = if (open && !app.prefs.bossBeaten(i + 1)) ButtonStyle.PRIMARY else ButtonStyle.PLAIN
        }
        buttons += listOf(backButton, previousButton, nextButton)
        buttons += stageButtons
        buttons += bossButtons
        // open on the page with the next thing to do, unless told where to open
        val next = if (page >= 0) page else {
            val waiting = if (puzzles) -1 else Stages.worlds.indexOfFirst { done >= it.last && !app.prefs.bossBeaten(it.number) }
            val at = pages.indexOfFirst { minOf(count, done + 1) in it }
            // a boss skipped long ago does not drag the player back; one that bars the way does
            if (waiting >= 0 && !app.prefs.isUnlocked(minOf(count, done + 1))) waiting else at
        }
        this.page = next.coerceIn(pages.indices)
        showPage()
    }

    private fun showPage() {
        for ((i, b) in stageButtons.withIndex()) b.visible = i + 1 in pages[page]
        for ((i, b) in bossButtons.withIndex()) b.visible = i == page
        previousButton.visible = page > 0
        nextButton.visible = page < pages.size - 1
    }

    internal fun turn(by: Int) {
        val to = page + by
        if (to !in pages.indices) return
        from = page
        page = to
        // slides the rest of the way in over the next few frames
        shift = by.toFloat()
        showPage()
    }

    override fun layout() {
        val top = safe.top + 12f * u
        backButton.set(colLeft + 12f * u, top, colLeft + 60f * u, top + 48f * u)
        titleY = top + 24f * u
        headTop = top + 60f * u
        val headH = 58f * u
        previousButton.set(colLeft + 12f * u, headTop + 5f * u, colLeft + 52f * u, headTop + headH - 5f * u)
        nextButton.set(colRight - 52f * u, headTop + 5f * u, colRight - 12f * u, headTop + headH - 5f * u)

        val l = colLeft + 18f * u
        val r = colRight - 18f * u
        val gridTop = headTop + headH + 16f * u
        val dotsTop = safe.bottom - 26f * u
        val gap = 9f * u
        val bossH = if (puzzles) 0f else 92f * u
        val gridBottom = dotsTop - 12f * u - (if (puzzles) 0f else bossH + 12f * u)
        val w = (r - l - gap * (COLS - 1)) / COLS
        for (range in pages) {
            val rows = (range.count() + COLS - 1) / COLS
            val h = minOf(74f * u, (gridBottom - gridTop - gap * (rows - 1)) / rows)
            for (n in range) {
                val i = n - range.first
                val x = l + (i % COLS) * (w + gap)
                val y = gridTop + (i / COLS) * (h + gap)
                stageButtons[n - 1].set(x, y, x + w, y + h)
                stageButtons[n - 1].textUnits = 18f
            }
            if (!puzzles) {
                val y = gridTop + rows * (h + gap) + 3f * u
                bossButtons[pages.indexOf(range)].set(l, y, r, minOf(y + bossH, dotsTop - 8f * u))
            }
        }
    }

    override fun tick() {
        // have the neighbouring worlds painted before they are swiped to
        if (!puzzles && shift == 0f && width > 0f) for (p in intArrayOf(page - 1, page + 1)) if (p in pages.indices) ui.scenery.warm(p + 1, width, height)
        if (shift != 0f) {
            shift *= 0.74f
            if (abs(shift) < 0.004f) shift = 0f
        }
    }

    override fun onBack(): Boolean {
        app.go(TitleScene(app))
        return true
    }

    /** A sideways swipe anywhere turns the page; a tap still presses the button under it. */
    override fun onTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = e.x
                swiped = false
            }
            MotionEvent.ACTION_MOVE -> if (!swiped && swipeX >= 0f && abs(e.x - swipeX) > 36f * u) {
                swiped = true
                releaseButtons()
                app.sound.play(Sfx.SWAP, volume = 0.6f)
                turn(if (e.x < swipeX) 1 else -1)
            }
        }
        return if (swiped) true else touchButtons(e)
    }

    override fun draw(c: Canvas) {
        val move = shift * width
        if (puzzles) {
            ui.background(c, width, height)
        } else if (shift != 0f) {
            // the two worlds slide past together
            ui.scenery.draw(c, from + 1, width, height, move - (if (shift > 0) width else -width))
            ui.scenery.draw(c, page + 1, width, height, move)
        } else {
            ui.background(c, width, height, page + 1)
        }
        val cx = safe.centerX()
        ui.outlinedText(c, if (puzzles) "PUZZLE" else "STAGE CLEAR", cx, titleY, 26f * u, Palette.TEXT, Palette.PANEL_DARK, 6f * u)
        backButton.draw(c, ui)
        if (!puzzles) {
            val total = pageStars.sum()
            val s = Format.number(total)
            ui.text(c, s, colRight - 18f * u, titleY, 15f * u, Palette.ACCENT, Paint.Align.RIGHT)
            ui.icon(c, Icon.STAR, colRight - 28f * u - ui.textWidth(s, 15f * u), titleY, 15f * u, Palette.ACCENT)
        }
        if (shift != 0f) {
            c.save()
            c.translate(move - (if (shift > 0) width else -width), 0f)
            drawPage(c, from)
            c.restore()
        }
        c.save()
        c.translate(move, 0f)
        drawPage(c, page)
        c.restore()
        previousButton.draw(c, ui)
        nextButton.draw(c, ui)
        // which page this is
        val gap = minOf(18f * u, (colRight - colLeft - 60f * u) / pages.size)
        for (i in pages.indices) {
            ui.fill.shader = null
            ui.fill.color = if (i == page) Palette.ACCENT else Palette.withAlpha(0xFFFFFFFF.toInt(), 0.35f)
            c.drawCircle(cx + (i - (pages.size - 1) / 2f) * gap, safe.bottom - 14f * u, (if (i == page) 4.5f else 3f) * u, ui.fill)
        }
    }

    private fun drawPage(c: Canvas, p: Int) {
        val range = pages[p]
        val cx = safe.centerX()
        val l = colLeft + 60f * u
        val r = colRight - 60f * u
        val headH = 58f * u
        ui.card(c, l, headTop, r, headTop + headH, 16f * u)
        if (puzzles) {
            ui.text(c, "${range.first} to ${range.last}", cx, headTop + 20f * u, 18f * u, Palette.TEXT)
            val word = "${range.count { it <= done }} of ${range.count()} solved"
            ui.text(c, word, cx, headTop + 41f * u, 12f * u, Palette.TEXT_DIM, face = ui.semi)
        } else {
            val world = Stages.worlds[p]
            ui.text(c, "WORLD ${world.number}", cx, headTop + 13f * u, 10.5f * u, Palette.ACCENT, face = ui.semi)
            ui.text(c, world.name, cx, headTop + 29f * u, ui.fitSize(world.name, 18f * u, r - l - 20f * u), Palette.TEXT)
            val word = "${pageStars[p]} / ${world.size * 3}"
            val tw = ui.textWidth(word, 11f * u, ui.semi)
            ui.icon(c, Icon.STAR, cx - tw / 2f - 3f * u, headTop + 47f * u, 11f * u, Palette.ACCENT)
            ui.text(c, word, cx + 6f * u, headTop + 47f * u, 11f * u, Palette.TEXT_DIM, face = ui.semi)
        }
        for (n in range) drawNode(c, n)
        if (!puzzles) drawBoss(c, p)
        // the mascot stands on whatever is next
        val next = range.firstOrNull { stageButtons[it - 1].style == ButtonStyle.PRIMARY } ?: return
        val b = stageButtons[next - 1].rect
        ui.mascot.draw(c, b.right - 10f * u, b.top + 9f * u, 40f * u, Mood.CHEER, ui.clock / 2)
    }

    private fun drawNode(c: Canvas, n: Int) {
        val b = stageButtons[n - 1]
        val r = b.rect
        val next = b.style == ButtonStyle.PRIMARY
        val down = if (b.pressed) 3f * u else 0f
        val lip = 4f * u
        val radius = 14f * u
        val face = if (next) Palette.ACCENT else if (b.enabled) Palette.PANEL_LIGHT else Palette.withAlpha(Palette.PANEL, 0.72f)
        val edge = if (next) Palette.ACCENT_DARK else Palette.withAlpha(Palette.PANEL_DARK, if (b.enabled) 1f else 0.72f)
        val ink = if (next) Palette.TEXT_DARK else if (b.enabled) Palette.TEXT else Palette.withAlpha(Palette.TEXT_DIM, 0.6f)
        if (next) {
            val pulse = 0.5f + 0.5f * sin(ui.clock * 0.09f)
            ui.roundRectLine(c, r.left - 2f * u, r.top - 2f * u, r.right + 2f * u, r.bottom + 2f * u, radius + 2f * u,
                Palette.withAlpha(Palette.ACCENT_LIGHT, 0.3f + 0.6f * pulse), 2.4f * u)
        }
        ui.roundRect(c, r.left, r.top + lip, r.right, r.bottom, radius, edge)
        ui.roundRect(c, r.left, r.top + down, r.right, r.bottom - lip + down, radius, face)
        if (!next) ui.roundRectLine(c, r.left, r.top + down, r.right, r.bottom - lip + down, radius, Palette.withAlpha(Palette.OUTLINE, if (b.enabled) 1f else 0.4f), 1.2f * u)
        val cx = r.centerX()
        val h = r.height() - lip
        val top = r.top + down
        // what the stage is about, then its number, then how it went
        if (!puzzles) {
            val tint = if (next) Palette.TEXT_DARK else if (b.enabled) Palette.TEAL else Palette.withAlpha(Palette.TEXT_DIM, 0.45f)
            ui.icon(c, Stages.get(n).goal.icon(), cx, top + h * 0.20f, minOf(13f * u, h * 0.22f), tint)
        }
        val numberY = top + h * (if (puzzles) 0.40f else 0.51f)
        ui.text(c, b.label, cx, numberY, minOf(20f * u, h * 0.32f), ink)
        val foot = top + h * 0.80f
        when {
            !b.enabled -> ui.icon(c, Icon.LOCK, cx, foot, 11f * u, ink)
            b.stars >= 0 -> for (i in 0 until 3) {
                ui.icon(c, Icon.STAR, cx + (i - 1) * 13f * u, foot, 12f * u, if (i < b.stars) Palette.ACCENT else Palette.withAlpha(Palette.TEXT, 0.2f))
            }
            else -> b.note?.let { ui.text(c, it, cx, foot, 10f * u, Palette.withAlpha(ink, 0.8f), face = ui.semi) }
        }
    }

    private fun drawBoss(c: Canvas, p: Int) {
        val b = bossButtons[p]
        val r = b.rect
        val beaten = app.prefs.bossBeaten(p + 1)
        val ready = b.enabled && !beaten
        val down = if (b.pressed) 3f * u else 0f
        val lip = 4f * u
        ui.roundRect(c, r.left, r.top + lip, r.right, r.bottom, 18f * u, if (ready) 0xFF7E1F33.toInt() else Palette.PANEL_DARK)
        ui.roundRect(c, r.left, r.top + down, r.right, r.bottom - lip + down, 18f * u, if (ready) 0xFFC23A4B.toInt() else Palette.withAlpha(Palette.PANEL, if (b.enabled) 1f else 0.8f))
        ui.roundRectLine(c, r.left, r.top + down, r.right, r.bottom - lip + down, 18f * u, if (ready) 0xFFFF8A8A.toInt() else Palette.OUTLINE, 1.4f * u)
        val size = r.height() * 0.86f
        val bx = r.left + 52f * u
        val by = r.bottom - lip - 7f * u + down
        // beaten, it lies on its side with its feet to the edge
        if (beaten) ui.bosses.draw(c, p + 1, r.left + 30f * u, by - 6f * u, size * 0.72f, ui.clock, BossPose(down = 1f))
        else ui.bosses.draw(c, p + 1, bx, by, size, ui.clock)
        if (!b.enabled) {
            // not met yet: only its shape
            ui.roundRect(c, r.left, r.top, r.right, r.bottom - lip, 18f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.55f))
        }
        val tx = r.left + 104f * u
        val room = r.right - 14f * u - tx
        val cy = r.centerY() - lip / 2f + down
        ui.text(c, "BOSS", tx, cy - 23f * u, 10.5f * u, if (ready) 0xFFFFD9D9.toInt() else Palette.TEXT_DIM, Paint.Align.LEFT, ui.semi)
        ui.text(c, b.label, tx, cy - 4f * u, ui.fitSize(b.label, 21f * u, room), Palette.TEXT, Paint.Align.LEFT)
        val left = Stages.worlds[p].last - done
        val word = when {
            beaten -> "beaten in " + Format.clockTenths(app.prefs.bestBossFrames(p + 1))
            b.enabled -> "Ready when you are!"
            left == 1 -> "one more stage to go"
            else -> "$left more stages to go"
        }
        ui.text(c, word, tx, cy + 17f * u, ui.fitSize(word, 12.5f * u, room, ui.semi), if (ready) 0xFFFFE9A0.toInt() else Palette.TEXT_DIM, Paint.Align.LEFT, ui.semi)
    }

    private companion object {
        const val COLS = 5
        const val PUZZLES_PER_PAGE = 25
    }
}
