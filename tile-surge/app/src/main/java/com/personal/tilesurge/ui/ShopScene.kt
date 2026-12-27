package com.personal.tilesurge.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.personal.tilesurge.core.Bosses

/** Tile sets and backdrops, each shown as it looks, for the coins that missions, stages and bosses pay. */
class ShopScene(app: App) : Scene(app) {

    internal val backButton = Button("") { app.go(TitleScene(app)) }.apply { icon = Icon.BACK }
    internal val tilesTab = Button("TILES") { turnTo(false) }
    internal val backdropsTab = Button("BACKDROPS") { turnTo(true) }
    internal val themeButtons = TileArt.THEMES.indices.map { i -> Button(TileArt.THEMES[i].name) { pickTheme(i) } }
    internal val backdropButtons = Palette.BACKDROP_NAMES.indices.map { i -> Button(Palette.BACKDROP_NAMES[i]) { pickBackdrop(i) } }
    internal val sceneryButton = Button("") {
        app.prefs.worldScenery = !app.prefs.worldScenery
        refresh()
    }
    private var titleY = 0f
    private var footY = 0f
    private var backdrops = false

    /** The card that has been tapped once and needs another tap to be paid for, or -1. */
    private var asking = -1
    private var sorry = 0
    private var thanks = 0

    /** Pictures of each set and backdrop, painted a few at a time so that opening the shop is not held up. */
    private val strips = arrayOfNulls<Bitmap>(themeButtons.size)
    private val scenes = arrayOfNulls<Bitmap>(backdropButtons.size)
    private val clip = Path()
    private val box = RectF()

    init {
        buttons += listOf(backButton, tilesTab, backdropsTab, sceneryButton)
        buttons += themeButtons
        buttons += backdropButtons
        refresh()
    }

    private fun turnTo(b: Boolean) {
        backdrops = b
        asking = -1
        refresh()
    }

    private fun pickTheme(i: Int) = pick(i, app.prefs.ownsTheme(i), Missions.THEME_PRICES[i]) { app.prefs.chooseTheme(i) }
    private fun pickBackdrop(i: Int) = pick(i, app.prefs.ownsBackdrop(i), Missions.BACKDROP_PRICES[i]) { app.prefs.chooseBackdrop(i) }

    /** Something owned is put to use at once; something for sale is bought with a second tap. */
    private fun pick(i: Int, owned: Boolean, price: Int, choose: () -> Boolean) {
        when {
            !owned && app.prefs.coins < price -> {
                sorry = 120
                asking = -1
            }
            !owned && asking != i -> {
                asking = i
                sorry = 0
            }
            choose() -> {
                app.applyLooks()
                sorry = 0
                asking = -1
                if (!owned) {
                    thanks = 90
                    app.sound.play(Sfx.LEVEL)
                }
            }
        }
        refresh()
    }

    private fun refresh() {
        tilesTab.style = if (backdrops) ButtonStyle.PLAIN else ButtonStyle.PRIMARY
        backdropsTab.style = if (backdrops) ButtonStyle.PRIMARY else ButtonStyle.PLAIN
        for ((i, b) in themeButtons.withIndex()) {
            b.visible = !backdrops
            b.style = if (app.prefs.tileTheme == i) ButtonStyle.SELECTED else ButtonStyle.PLAIN
            b.note = when {
                app.prefs.tileTheme == i -> "in use"
                app.prefs.ownsTheme(i) -> "yours"
                asking == i -> "tap to buy"
                else -> Format.number(Missions.THEME_PRICES[i])
            }
        }
        for ((i, b) in backdropButtons.withIndex()) {
            b.visible = backdrops
            b.style = if (app.prefs.backdrop == i) ButtonStyle.SELECTED else ButtonStyle.PLAIN
            b.note = when {
                app.prefs.backdrop == i -> "in use"
                app.prefs.ownsBackdrop(i) -> "yours"
                asking == i -> "tap to buy"
                else -> Format.number(Missions.BACKDROP_PRICES[i])
            }
        }
        sceneryButton.visible = backdrops
        sceneryButton.label = if (app.prefs.worldScenery) "STAGES SHOW THEIR WORLD" else "STAGES SHOW YOUR BACKDROP"
        sceneryButton.note = "tap to change"
    }

    override fun layout() {
        val top = safe.top + 12f * u
        backButton.set(colLeft + 12f * u, top, colLeft + 60f * u, top + 48f * u)
        titleY = top + 24f * u
        val l = colLeft + 18f * u
        val r = colRight - 18f * u
        val gap = 9f * u
        val tabTop = top + 58f * u
        val mid = (l + r) / 2f
        tilesTab.set(l, tabTop, mid - gap / 2f, tabTop + 42f * u)
        backdropsTab.set(mid + gap / 2f, tabTop, r, tabTop + 42f * u)
        tilesTab.textUnits = 15f
        backdropsTab.textUnits = 15f
        footY = safe.bottom - 20f * u
        val gridTop = tabTop + 54f * u
        val gridBottom = footY - 16f * u

        val rows = (themeButtons.size + 1) / 2
        val h = minOf(88f * u, (gridBottom - gridTop - gap * (rows - 1)) / rows)
        for ((k, i) in ORDER.withIndex()) {
            val x = if (k % 2 == 0) l else mid + gap / 2f
            val y = gridTop + (k / 2) * (h + gap)
            themeButtons[i].set(x, y, x + (r - l - gap) / 2f, y + h)
        }
        val sh = 48f * u
        sceneryButton.set(l, gridBottom - sh, r, gridBottom)
        sceneryButton.textUnits = 14f
        val bh = minOf(196f * u, (gridBottom - sh - gap - gridTop - gap * 2) / 3f)
        val bw = (r - l - gap * 2) / 3f
        for ((i, b) in backdropButtons.withIndex()) {
            val x = l + (i % 3) * (bw + gap)
            val y = gridTop + (i / 3) * (bh + gap)
            b.set(x, y, x + bw, y + bh)
        }
        strips.fill(null)
        scenes.fill(null)
    }

    override fun tick() {
        if (sorry > 0) sorry--
        if (thanks > 0) thanks--
        // one picture a tick
        val i = (if (backdrops) scenes else strips).indexOfFirst { it == null }
        if (i < 0 || width <= 0f) return
        if (backdrops) {
            val b = backdropButtons[i].rect
            scenes[i] = ui.scenery.paint(Palette.sceneOf(i), b.width().toInt(), b.height().toInt())
        } else {
            strips[i] = app.art.preview(i, stripTile().toInt(), (2f * u).toInt())
        }
    }

    private fun stripTile(): Float = minOf((themeButtons[0].rect.width() - 16f * u - 10f * u) / 6f, themeButtons[0].rect.height() * 0.36f)

    override fun onBack(): Boolean {
        app.go(TitleScene(app))
        return true
    }

    override fun draw(c: Canvas) {
        ui.background(c, width, height)
        val cx = safe.centerX()
        ui.outlinedText(c, "SHOP", cx, titleY, 26f * u, Palette.TEXT, Palette.PANEL_DARK, 6f * u)
        val coins = Format.number(app.prefs.coins)
        ui.text(c, coins, colRight - 18f * u, titleY, 16f * u, Palette.ACCENT, Paint.Align.RIGHT)
        ui.icon(c, Icon.COIN, colRight - 30f * u - ui.textWidth(coins, 16f * u), titleY, 17f * u, Palette.ACCENT)
        for (b in listOf(backButton, tilesTab, backdropsTab, sceneryButton)) b.draw(c, ui)
        if (backdrops) for (i in backdropButtons.indices) drawBackdrop(c, i) else for (i in themeButtons.indices) drawTheme(c, i)
        val (text, color) = when {
            sorry > 0 -> "Not enough coins yet. Missions and bosses pay them." to Palette.DANGER
            asking >= 0 -> "Tap it again to buy it." to Palette.ACCENT
            thanks > 0 -> "All yours!" to Palette.GOOD
            else -> "" to 0
        }
        if (text.isNotEmpty()) ui.outlinedText(c, text, cx, footY, 13f * u, color, Palette.PANEL_DARK, 4f * u)
    }

    private fun drawCard(c: Canvas, b: Button): Float {
        val r = b.rect
        val on = b.style == ButtonStyle.SELECTED
        val down = if (b.pressed) 2f * u else 0f
        ui.roundRect(c, r.left, r.top + 3f * u, r.right, r.bottom, 14f * u, Palette.PANEL_DARK)
        ui.roundRect(c, r.left, r.top + down, r.right, r.bottom - 3f * u + down, 14f * u, Palette.PANEL)
        val edge = if (on) Palette.TEAL else if (b.note == "tap to buy") Palette.ACCENT else Palette.OUTLINE
        ui.roundRectLine(c, r.left, r.top + down, r.right, r.bottom - 3f * u + down, 14f * u, edge, (if (edge == Palette.OUTLINE) 1.2f else 2.6f) * u)
        return down
    }

    /** What it costs, or that it is owned, written so that it ends at [x]. */
    private fun drawState(c: Canvas, b: Button, x: Float, y: Float, size: Float) {
        val note = b.note ?: return
        val forSale = note[0].isDigit()
        val color = when {
            b.style == ButtonStyle.SELECTED -> Palette.TEAL
            forSale || note == "tap to buy" -> Palette.ACCENT
            else -> Palette.TEXT_DIM
        }
        ui.text(c, note, x, y, size, color, Paint.Align.RIGHT, ui.semi)
        if (forSale) ui.icon(c, Icon.COIN, x - ui.textWidth(note, size, ui.semi) - size * 0.75f, y, size * 1.05f, color)
    }

    private fun drawTheme(c: Canvas, i: Int) {
        val b = themeButtons[i]
        val r = b.rect
        val down = drawCard(c, b)
        val state = ui.textWidth(b.note ?: "", 11f * u, ui.semi) + 18f * u
        val nameY = r.top + down + r.height() * 0.21f
        ui.text(c, b.label, r.left + 10f * u, nameY, ui.fitSize(b.label, 14f * u, r.width() - state - 14f * u), Palette.TEXT, Paint.Align.LEFT)
        drawState(c, b, r.right - 9f * u, nameY, 11f * u)
        val boss = Missions.THEME_BOSS[i]
        val hint = boss > 0 && !app.prefs.ownsTheme(i)
        strips[i]?.let {
            val y = r.top + down + r.height() * (if (hint) 0.36f else 0.42f)
            c.drawBitmap(it, r.centerX() - it.width / 2f, y, ui.bitmapPaint)
        }
        if (hint) {
            val text = "or beat ${Bosses.get(boss).name}"
            ui.text(c, text, r.centerX(), r.top + down + r.height() * 0.84f, ui.fitSize(text, 10f * u, r.width() - 16f * u, ui.semi), Palette.TEXT_DIM, face = ui.semi)
        }
    }

    private fun drawBackdrop(c: Canvas, i: Int) {
        val b = backdropButtons[i]
        val r = b.rect
        val down = drawCard(c, b)
        box.set(r.left + 3f * u, r.top + 3f * u + down, r.right - 3f * u, r.bottom - 6f * u + down)
        scenes[i]?.let {
            c.save()
            clip.rewind()
            clip.addRoundRect(box, 12f * u, 12f * u, Path.Direction.CW)
            c.clipPath(clip)
            c.drawBitmap(it, null, box, ui.bitmapPaint)
            c.restore()
        }
        // its name and price on a plate along the bottom
        ui.roundRect(c, box.left + 4f * u, box.bottom - 38f * u, box.right - 4f * u, box.bottom - 4f * u, 9f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.85f))
        ui.text(c, b.label, box.left + 10f * u, box.bottom - 28f * u, ui.fitSize(b.label, 12.5f * u, box.width() - 20f * u), Palette.TEXT, Paint.Align.LEFT)
        drawState(c, b, box.right - 10f * u, box.bottom - 13f * u, 11f * u)
    }

    private companion object {
        /** The painted sets come first, after the one everybody starts with. */
        val ORDER = intArrayOf(0, 6, 7, 8, 9, 10, 1, 2, 3, 4, 5)
    }
}
