package com.personal.tilesurge.ui

import android.graphics.Canvas
import com.personal.tilesurge.core.Game
import com.personal.tilesurge.core.Goal

/** How to play, a page at a time. Each page has a small board that plays the idea out. */
class HowToScene(app: App) : Scene(app) {

    /** What a page shows above its text: a small board playing itself, the kinds of stage, or a boss. */
    private enum class Picture { BOARD, GOALS, BOSS }

    private class Page(val title: String, val text: String, val demo: Demo, val picture: Picture = Picture.BOARD)

    private val pages = listOf(
        Page(
            "SLIDE",
            "Put a finger on a tile and slide it left or right. It trades places with its neighbour, one cell at a time.\n" +
                "Tiles only move sideways. Push one over a drop and it falls.",
            Demos.slide(),
        ),
        Page(
            "MATCH THREE",
            "Line up three or more of the same tile, across or down, and they clear.\n" +
                "Whatever was resting on them drops into the gap.",
            Demos.match(),
        ),
        Page(
            "COMBOS AND CHAINS",
            "Four or more at once is a combo. When tiles drop into a new match, that is a chain, and a chain can keep going.\n" +
                "Both score extra and hold the stack still for a moment.",
            Demos.chain(),
        ),
        Page(
            "THE STACK RISES",
            "New rows keep pushing up from below. Hold RAISE to bring them faster; a quick tap brings exactly one row.\n" +
                "If the stack reaches the top and stays there, the game is over.",
            Demos.rise(),
        ),
        Page(
            "BLOCKERS AND ICE",
            "Grey blockers cannot be slid or matched. Clear tiles right next to them and they turn into tiles.\n" +
                "A frozen tile cannot be slid either, until a match beside it thaws it.",
            Demos.blockers(),
        ),
        Page(
            "SURGE AND FEVER",
            "A glowing surge tile clears its whole row when it is matched.\n" +
                "The gold bar under the well fills as you clear. When it is full: FEVER. The stack holds still and everything scores double.",
            Demos.surge(),
        ),
        Page(
            "CLEAR THE LINE",
            "Most stages bring a line up from below. Clear every tile above it and the stage is won.\n" +
                "The quicker you are, the more stars you get.",
            Demos.line(),
        ),
        Page(
            "WHAT STAGES ASK",
            "The little picture on each stage of the map says what it wants.",
            Demos.line(),
            Picture.GOALS,
        ),
        Page(
            "BOSSES",
            "A boss waits at the end of every world. Everything you clear is a blow, and big clears and chains hit much harder.\n" +
                "Watch the ring: when it is full, the boss strikes. Chains and combos push it back.",
            Demos.chain(),
            Picture.BOSS,
        ),
        Page(
            "OTHER WAYS TO PLAY",
            "INFINITE: no end. SCORE ATTACK: two minutes. DAILY: the same board for everyone.\n" +
                "VERSUS: send blockers to the computer before it buries you.",
            Demos.rise(),
        ),
    )

    private var index = 0
    private var clock = 0
    private val board = BoardRenderer(ui, app.art)

    internal val backButton = Button("") { app.go(TitleScene(app)) }.apply { icon = Icon.BACK }
    internal val prevButton = Button("BACK") { turn(-1) }
    internal val nextButton = Button("NEXT", ButtonStyle.PRIMARY) { turn(1) }

    private var titleY = 0f
    private var textTop = 0f
    private var dotsY = 0f

    init {
        buttons += listOf(backButton, prevButton, nextButton)
        refresh()
    }

    private val page: Page get() = pages[index]

    private fun turn(by: Int) {
        if (index + by >= pages.size) {
            app.go(TitleScene(app))
            return
        }
        index = (index + by).coerceIn(0, pages.size - 1)
        page.demo.restart()
        refresh()
        if (width > 0f) layout()
    }

    private fun refresh() {
        prevButton.enabled = index > 0
        nextButton.label = if (index == pages.size - 1) "GOT IT" else "NEXT"
    }

    override fun layout() {
        val top = safe.top + 12f * u
        backButton.set(colLeft + 12f * u, top, colLeft + 60f * u, top + 48f * u)
        titleY = top + 24f * u

        val bh = 56f * u
        val by = safe.bottom - 26f * u - bh
        val l = colLeft + 24f * u
        val r = colRight - 24f * u
        val mid = (l + r) / 2f
        prevButton.set(l, by, mid - 6f * u, by + bh)
        nextButton.set(mid + 6f * u, by, r, by + bh)
        dotsY = by - 20f * u

        val rows = page.demo.rows
        val areaTop = safe.top + 96f * u
        val areaBottom = dotsY - 22f * u
        val textRoom = 170f * u
        val raiseRoom = if (page.demo.showsRaise) 52f * u else 0f
        val cell = minOf(50f * u, (areaBottom - areaTop - textRoom - raiseRoom) / rows, (colRight - colLeft - 48f * u) / Game.COLS)
            .toInt().toFloat()
        val block = cell * rows + raiseRoom + textRoom
        val boardTop = areaTop + maxOf(0f, (areaBottom - areaTop - block) * 0.4f)
        board.place(safe.centerX() - cell * Game.COLS / 2f, boardTop, cell, rows)
        textTop = board.bottom + raiseRoom + 40f * u
    }

    override fun onBack(): Boolean {
        if (index > 0) turn(-1) else app.go(TitleScene(app))
        return true
    }

    override fun tick() {
        clock++
        page.demo.tick()
    }

    override fun draw(c: Canvas) {
        ui.background(c, width, height)
        val cx = safe.centerX()
        ui.text(c, "HOW TO PLAY", cx, titleY, 22f * u, Palette.TEXT)
        ui.text(c, page.title, cx, safe.top + 68f * u, 15f * u, Palette.ACCENT)

        val demo = page.demo
        val g = demo.game
        if (page.picture == Picture.GOALS) drawGoals(c)
        if (page.picture == Picture.BOSS) drawBoss(c)
        if (page.picture != Picture.BOARD) {
            finish(c)
            return
        }
        board.draw(c, g, clock)

        // the pretend raise button under the board
        if (demo.showsRaise) {
            val t = board.bottom + 14f * u
            val held = g.raiseHeld
            val lip = 4f * u
            val down = if (held) lip else 0f
            ui.roundRect(c, board.left, t + lip, board.right, t + 38f * u, 12f * u, Palette.ACCENT_DARK)
            ui.roundRect(c, board.left, t + down, board.right, t + 38f * u - lip + down, 12f * u, if (held) Palette.ACCENT_LIGHT else Palette.ACCENT)
            ui.text(c, "RAISE", cx, t + down + 17f * u, 15f * u, Palette.TEXT_DARK)
            if (held) fingertip(c, cx + 46f * u, t + 22f * u)
        }

        // a fingertip on the tile being moved
        val at = g.locate(g.grabbedId)
        if (at >= 0) {
            val row = at / Game.COLS
            val col = at % Game.COLS
            val t = g.grid[row][col]
            val slide = -t.swapDir * board.cell * (t.timer.toFloat() / Game.SWAP_FRAMES)
            fingertip(c, board.cellLeft(col) + board.cell * 0.62f + slide, board.cellTop(g, row) + board.cell * 0.66f)
        }

        if (demo.captionAge < Demo.CAPTION_FRAMES) {
            val t = demo.captionAge.toFloat() / Demo.CAPTION_FRAMES
            val a = if (t > 0.75f) (1f - t) / 0.25f else 1f
            val y = board.top + board.height * 0.3f - 16f * u * t
            val size = 17f * u
            val w = ui.textWidth(demo.caption, size) + 26f * u
            ui.roundRect(c, cx - w / 2f, y - 16f * u, cx + w / 2f, y + 16f * u, 16f * u, Palette.withAlpha(Palette.TEAL, a))
            ui.text(c, demo.caption, cx, y, size, Palette.withAlpha(0xFF06272A.toInt(), a))
        }

        finish(c)
    }

    /** Every kind of stage, with the picture the map uses for it. */
    private fun drawGoals(c: Canvas) {
        val l = colLeft + 30f * u
        val h = minOf(40f * u, (textTop - 24f * u - board.top) / GOALS.size)
        for ((i, g) in GOALS.withIndex()) {
            val y = board.top + h * (i + 0.5f)
            ui.roundRect(c, l, y - h * 0.42f, colRight - 30f * u, y + h * 0.42f, h * 0.3f, Palette.withAlpha(Palette.PANEL, 0.9f))
            ui.icon(c, g.first.icon(), l + 24f * u, y, 19f * u, Palette.TEAL)
            ui.text(c, g.second, l + 48f * u, y, ui.fitSize(g.second, 13.5f * u, colRight - 40f * u - l - 48f * u, ui.semi), Palette.TEXT, android.graphics.Paint.Align.LEFT, ui.semi)
        }
    }

    private fun drawBoss(c: Canvas) {
        val y = textTop - 34f * u
        val room = y - board.top
        val turn = clock / 200 % 12 + 1
        val t = clock % 200 / 200f
        ui.bosses.draw(c, turn, safe.centerX() + 62f * u, y, minOf(room, 170f * u), clock, BossPose(wind = t, strike = maxOf(0f, 1f - t * 8f)))
        ui.mascot.draw(c, safe.centerX() - 88f * u, y, minOf(room * 0.62f, 104f * u), if (t > 0.8f) Mood.WORRY else Mood.HAPPY, clock, 1f)
        val name = com.personal.tilesurge.core.Bosses.get(turn).name
        ui.outlinedText(c, name, safe.centerX() + 62f * u, y + 18f * u, 14f * u, Palette.TEXT, Palette.PANEL_DARK, 4f * u)
    }

    /** The words, the dots and the buttons. */
    private fun finish(c: Canvas) {
        val cx = safe.centerX()
        ui.paragraph(c, page.text, cx, textTop, colRight - colLeft - 48f * u, 15f * u, Palette.TEXT)

        // which page this is
        val gap = 14f * u
        var x = cx - gap * (pages.size - 1) / 2f
        for (i in pages.indices) {
            ui.fill.shader = null
            ui.fill.color = if (i == index) Palette.ACCENT else Palette.PANEL_LIGHT
            c.drawCircle(x, dotsY, if (i == index) 4.5f * u else 3.5f * u, ui.fill)
            x += gap
        }
        drawButtons(c)
    }

    private fun fingertip(c: Canvas, x: Float, y: Float) {
        ui.fill.shader = null
        ui.fill.color = 0x66FFFFFF
        c.drawCircle(x, y, 13f * u, ui.fill)
        ui.line.pathEffect = null
        ui.line.color = 0xE6FFFFFF.toInt()
        ui.line.strokeWidth = 2.2f * u
        c.drawCircle(x, y, 13f * u, ui.line)
    }

    internal companion object {
        const val PAGES = 10

        private val GOALS = listOf(
            Goal.LINE to "Clear everything above the line",
            Goal.BREAK to "Break every blocker",
            Goal.CHAINS to "Make a number of chains",
            Goal.SURVIVE to "Hold out while blockers fall",
            Goal.COLLECT to "Collect one kind of tile",
            Goal.THAW to "Thaw every frozen tile",
            Goal.COMBOS to "Clear four or more at once",
            Goal.RUSH to "Clear enough before time runs out",
        )
    }
}
