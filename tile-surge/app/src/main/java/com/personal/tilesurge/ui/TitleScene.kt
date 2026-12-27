package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.Paint
import com.personal.tilesurge.core.Bosses
import com.personal.tilesurge.core.Difficulty
import com.personal.tilesurge.core.Game
import com.personal.tilesurge.core.Puzzles
import com.personal.tilesurge.core.Stages
import kotlin.math.sin

/** The first screen: the name of the game, one big button that carries on with the adventure, and the way into everything else. */
class TitleScene(app: App) : Scene(app) {

    private var clock = 0
    private var rowY = 0f
    private var nameY = 0f
    private var tile = 0f
    private var petSize = 0f

    /** The game that was put down part-way, looked up once: working it out means reading the whole board back. */
    private var saved: Pair<Setup, Game>? = null

    /** The world being played; its scenery is behind the title. */
    private val world = Stages.worldOf(minOf(Stages.COUNT, app.prefs.stagesCleared + 1)).let {
        // the next world's first stage may still be behind a boss
        if (app.prefs.isUnlocked(it.first)) it.number else it.number - 1
    }

    internal val playButton = Button("PLAY", ButtonStyle.PRIMARY) { app.go(next()?.let { PlayScene(app, it) } ?: StageSelectScene(app)) }
    internal val continueButton = Button("CONTINUE", ButtonStyle.SELECTED) { resumeSaved() }
    internal val stageButton = Button("MAP") { app.go(StageSelectScene(app)) }.chip(Icon.MAP, 0xFF2F9E62)
    internal val puzzleButton = Button("PUZZLES") { app.go(StageSelectScene(app, puzzles = true)) }.chip(Icon.PUZZLE, 0xFF8A55D6)
    internal val infiniteButton = Button("INFINITE") { app.go(InfiniteSetupScene(app)) }.chip(Icon.INFINITY, 0xFF2F7DDB)
    internal val timedButton = Button("SCORE ATTACK") { app.go(InfiniteSetupScene(app, timed = true)) }.chip(Icon.TIMER, 0xFFDB6A2B)
    internal val dailyButton = Button("DAILY") { app.go(PlayScene(app, Setup.Daily(Days.today()))) }.chip(Icon.CALENDAR, 0xFF1F9CA6)
    internal val versusButton = Button("VERSUS") { app.go(VersusSetupScene(app)) }.chip(Icon.SWORDS, 0xFFD2435A)
    internal val missionsButton = Button("MISSIONS") { app.go(MissionsScene(app)) }.chip(Icon.TARGET, 0xFFC8860B)
    internal val shopButton = Button("SHOP") { app.go(ShopScene(app)) }.chip(Icon.BAG, 0xFFC8508F)
    internal val howButton = Button("HELP") { app.go(PlayScene(app, Setup.Lesson(1))) }.chip(Icon.HELP, 0xFF5B63C4)
    internal val soundButton = Button("") { toggleSound() }
    internal val musicButton = Button("") { toggleMusic() }
    internal val buzzButton = Button("") { toggleBuzz() }

    private fun Button.chip(which: Icon, color: Long) = apply {
        icon = which
        chip = color.toInt()
    }

    init {
        buttons += listOf(playButton, continueButton, stageButton, puzzleButton, infiniteButton, timedButton, versusButton, dailyButton,
            missionsButton, shopButton, howButton,
            soundButton, musicButton, buzzButton)
        saved = findSaved()
        refresh()
    }

    private fun findSaved(): Pair<Setup, Game>? {
        val setup = Setup.decode(app.prefs.savedSetup) ?: return null
        // yesterday's daily challenge is over
        if (setup is Setup.Daily && setup.day != Days.today()) return null
        val game = app.prefs.savedGame?.let { Game.restore(it) } ?: return null
        return setup to game
    }

    private fun resumeSaved() {
        val s = saved ?: return
        app.go(PlayScene(app, s.first, resumed = s.second))
    }

    /** What comes next in the adventure: a stage, the boss that bars the way, or null once everything has been done. */
    private fun next(): Setup? {
        val done = app.prefs.stagesCleared
        if (done < Stages.COUNT && app.prefs.isUnlocked(done + 1)) return Setup.Stage(done + 1)
        val w = Stages.worldOf(maxOf(1, done)).number
        return if (app.prefs.bossBeaten(w)) null else Setup.Boss(w)
    }

    private fun refresh() {
        continueButton.visible = saved != null
        continueButton.note = when (val s = saved?.first) {
            is Setup.Stage -> "stage ${s.number}"
            is Setup.Infinite -> "Infinite, ${s.difficulty.label}"
            is Setup.Timed -> "Score Attack, ${s.difficulty.label}"
            is Setup.Daily -> "today's challenge"
            else -> null
        }
        val cleared = app.prefs.stagesCleared
        val w = Stages.worlds[world - 1]
        playButton.note = when (val n = next()) {
            is Setup.Stage -> "Stage ${n.number} · ${w.name}"
            is Setup.Boss -> "Boss: ${Bosses.get(n.world).name}"
            else -> "Everything is cleared!"
        }
        playButton.progress = (cleared - w.first + 1).coerceIn(0, w.size).toFloat() / w.size
        stageButton.note = if (cleared >= Stages.COUNT) "all ${Stages.COUNT} cleared" else "$cleared of ${Stages.COUNT}"
        val solved = app.prefs.puzzlesSolved
        puzzleButton.note = if (solved >= Puzzles.COUNT) "all ${Puzzles.COUNT} solved" else "$solved of ${Puzzles.COUNT}"
        val best = Difficulty.entries.maxOf { app.prefs.bestScore(it) }
        infiniteButton.note = if (best > 0) "best ${Format.number(best)}" else "no end"
        val timed = Difficulty.entries.maxOf { app.prefs.bestTimed(it) }
        timedButton.note = if (timed > 0) "best ${Format.number(timed)}" else "two minutes"
        val today = app.prefs.dailyBest(Days.today())
        val streak = app.prefs.dailyStreak(Days.today(), Days.yesterday())
        dailyButton.note = when {
            today > 0 && streak > 1 -> "${Format.number(today)} · $streak days"
            today > 0 -> "today ${Format.number(today)}"
            streak > 0 -> "$streak days running"
            else -> "new every day"
        }
        // today's has not been played yet
        dailyButton.dot = today == 0 && cleared > 0
        val wins = Difficulty.entries.sumOf { app.prefs.versusWins(it) }
        versusButton.note = if (wins > 0) (if (wins == 1) "1 win" else "$wins wins") else "beat the computer"
        val waiting = app.prefs.missionsWaiting(Days.today())
        missionsButton.note = if (waiting > 0) "$waiting to claim" else "three a day"
        missionsButton.dot = waiting > 0
        shopButton.note = "looks"
        howButton.note = "to play"
        soundButton.icon = if (app.prefs.sound) Icon.SOUND_ON else Icon.SOUND_OFF
        musicButton.icon = if (app.prefs.music) Icon.MUSIC_ON else Icon.MUSIC_OFF
        buzzButton.icon = if (app.prefs.buzz) Icon.BUZZ_ON else Icon.BUZZ_OFF
    }

    private fun toggleSound() {
        app.prefs.sound = !app.prefs.sound
        refresh()
        app.sound.play(Sfx.TAP)
    }

    private fun toggleMusic() {
        app.prefs.music = !app.prefs.music
        refresh()
        app.sound.syncMusic()
    }

    private fun toggleBuzz() {
        app.prefs.buzz = !app.prefs.buzz
        refresh()
        app.buzz()
    }

    override fun layout() {
        val l = colLeft + 20f * u
        val r = colRight - 20f * u
        val mid = (l + r) / 2f
        val gap = 8f * u

        // PLAY is the likeliest thing to be pressed, so what it leads to is painted before it is
        if (app.prefs.worldScenery) ui.scenery.warm(world, width, height)

        // the switches, small, in the top corner
        val s = 40f * u
        val top = safe.top + 10f * u
        for ((i, b) in listOf(buzzButton, musicButton, soundButton).withIndex()) {
            val x = r - s - i * (s + 6f * u)
            b.set(x, top, x + s, top + s)
        }

        // everything else is stacked up from the bottom, a little roomier on a tall phone
        val roomy = ((safe.height() / u - 640f) / 140f).coerceIn(0f, 1f)
        val barH = 52f * u
        var y = safe.bottom - (14f + 10f * roomy) * u - barH
        val w3 = (r - l - 2 * gap) / 3f
        for ((i, b) in listOf(missionsButton, shopButton, howButton).withIndex()) {
            b.set(l + i * (w3 + gap), y, l + i * (w3 + gap) + w3, y + barH)
            b.textUnits = 12.5f
        }
        val h = (52f + 10f * roomy) * u
        for (pair in listOf(versusButton to dailyButton, infiniteButton to timedButton, stageButton to puzzleButton)) {
            y -= gap + h
            pair.first.set(l, y, mid - gap / 2f, y + h)
            pair.second.set(mid + gap / 2f, y, r, y + h)
            pair.first.textUnits = 15f
            pair.second.textUnits = 15f
        }
        y -= 10f * u + 74f * u
        playButton.set(l, y, r, y + 74f * u)
        playButton.textUnits = 25f
        if (continueButton.visible) {
            y -= gap + 48f * u
            continueButton.set(l, y, r, y + 48f * u)
            continueButton.textUnits = 16f
        }

        // the mascot, the tiles it stands on and the name share what is left above
        val areaTop = top + s
        val area = y - areaTop - 10f * u
        tile = (minOf(40f * u, area * 0.20f)).toInt().toFloat()
        app.art.prepare(tile.toInt())
        val name = 58f * u
        petSize = minOf(136f * u, area - tile - name - 6f * u)
        val used = petSize + tile + name
        rowY = areaTop + (area - used) / 2f + petSize
        nameY = rowY + tile + 12f * u + 23f * u
    }

    override fun tick() {
        clock++
    }

    override fun draw(c: Canvas) {
        // a backdrop from the shop is there to be seen; otherwise the world being played is
        ui.background(c, width, height, if (app.prefs.backdrop == 0 && app.prefs.worldScenery) world else 0)
        val cx = safe.centerX()

        // coins
        val coins = Format.number(app.prefs.coins)
        val pw = ui.textWidth(coins, 16f * u) + 42f * u
        val pl = colLeft + 20f * u
        val py = safe.top + 30f * u
        ui.roundRect(c, pl, py - 15f * u, pl + pw, py + 15f * u, 15f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.8f))
        ui.icon(c, Icon.COIN, pl + 17f * u, py, 19f * u, Palette.ACCENT)
        ui.text(c, coins, pl + 31f * u, py, 16f * u, Palette.TEXT, Paint.Align.LEFT)

        // the six tiles, bobbing in a row like a wave moving through the stack, with the mascot riding them
        val gap = 4f * u
        val total = TileArt.KINDS * tile + (TileArt.KINDS - 1) * gap
        fun bob(k: Float) = sin(clock * 0.05f + k * 0.8f) * 5f * u
        ui.mascot.draw(c, cx, rowY + bob(3.5f) + 3f * u, petSize, if (clock % 520 < 90) Mood.CHEER else Mood.HAPPY, clock, sin(clock * 0.013f))
        var x = cx - total / 2f
        for (kind in 1..TileArt.KINDS) {
            app.art.stamp(c, kind, x, rowY + bob(kind.toFloat()), tile, tile, null)
            x += tile + gap
        }
        ui.outlinedText(c, "TILE SURGE", cx, nameY, ui.fitSize("TILE SURGE", 48f * u, colRight - colLeft - 48f * u), Palette.TEXT, Palette.PANEL_DARK, 10f * u)
        drawButtons(c)
    }
}
