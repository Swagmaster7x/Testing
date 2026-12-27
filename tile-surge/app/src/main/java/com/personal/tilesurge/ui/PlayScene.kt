package com.personal.tilesurge.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.personal.tilesurge.core.Bosses
import com.personal.tilesurge.core.BossFight
import com.personal.tilesurge.core.Bot
import com.personal.tilesurge.core.Difficulty
import com.personal.tilesurge.core.EventType
import com.personal.tilesurge.core.Game
import com.personal.tilesurge.core.GameMode
import com.personal.tilesurge.core.Goal
import com.personal.tilesurge.core.Hint
import com.personal.tilesurge.core.Attack
import com.personal.tilesurge.core.Phase
import com.personal.tilesurge.core.Puzzles
import com.personal.tilesurge.core.Speed
import com.personal.tilesurge.core.Stages
import com.personal.tilesurge.core.Tile
import com.personal.tilesurge.core.TileState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Remembers the text made for a number, so a readout that has not changed is not formatted again every frame. */
private class Memo(private val make: (Int) -> String) {
    private var key = Int.MIN_VALUE
    private var text = ""
    fun of(n: Int): String {
        if (n != key) {
            key = n
            text = make(n)
        }
        return text
    }
}

object Format {
    /** Frames as minutes and seconds: 1:07. */
    fun clock(frames: Int): String = String.format(Locale.US, "%d:%02d", frames / 3600, frames / 60 % 60)

    /** Frames as minutes, seconds and tenths: 1:07.4. */
    fun clockTenths(frames: Int): String =
        String.format(Locale.US, "%d:%02d.%d", frames / 3600, frames / 60 % 60, frames % 60 / 6)

    fun number(n: Int): String = String.format(Locale.US, "%,d", n)
}

/** One player's fingers: which of them is holding a tile in [board], and which is on the raise button at [raiseRect]. */
private class Hand(val board: BoardRenderer, val raiseRect: RectF, private val source: () -> Game) {
    val game: Game get() = source()
    var boardFinger = -1
    var raiseFinger = -1
    var fingerX = 0f
    var fingerY = 0f

    /** Where and when the finger came down, to tell a flick from a slow slide. */
    var downX = 0f
    var downY = 0f
    var downTime = 0L

    /** The tile has changed columns since it was picked up. */
    var moved = false

    /** Which way the tile last stepped, until it has settled: turning back takes a clearer move than going on. */
    var heading = 0
    var lastCol = 0

    /** A tile that was touched while it was still falling. It is picked up the moment it can be. */
    var wantId = 0

    /** The column the carried tile was in when it was last drawn, or -1. */
    var carriedCol = -1

    /** A finger was put down on the well during READY; it picks up whatever is under it at GO. */
    var waitingForGo = false

    /** Where on the tile the finger took hold, sideways from its middle. The tile keeps that grip as it is dragged. */
    var gripOffset = 0f

    /** The finger has lifted but the tile is still on its way to where it was dropped. */
    var lettingGo = false
    var lettingGoFrames = 0

    fun startAt(id: Int, x: Float, y: Float, time: Long) {
        boardFinger = id
        fingerX = x
        fingerY = y
        downX = x
        downY = y
        downTime = time
        lettingGo = false
        waitingForGo = false
        wantId = 0
    }
}

/** The game itself: the well, the readouts above it, the raise button below it, and the pause and result panels. */
class PlayScene(app: App, val setup: Setup, private val fixedSeed: Long? = null, resumed: Game? = null) : Scene(app) {

    var game: Game = resumed ?: newGame()
        private set

    /** The lesson being taught, if this is one. */
    private val lesson: Lesson? = (setup as? Setup.Lesson)?.let { Lessons.all[it.number - 1] }

    /** Frames since the lesson's goal was met (0 = not yet), swaps made so far, and frames the board has sat still since. */
    private var lessonDone = 0
    private var lessonSwaps = 0
    private var lessonIdle = 0

    /** Frames of screen shake left after a big clear. */
    private var shake = 0
    val board = BoardRenderer(ui, app.art)

    /** Versus: the computer's game, the stand-in player working it, and the small picture of its well. */
    var rival: Game? = null
        private set
    private var bot: Bot? = null
    val rivalBoard = BoardRenderer(ui, app.art)

    /** Wide screens: the computer's well is shown full size beside the player's. */
    var rivalBeside = false
        private set

    /** Versus: blockers sent across so far. */
    var sent = 0
        private set

    /** Two players: blockers the second player has sent. */
    var sent2 = 0
        private set

    /** Coins this round paid, shown on the result panel. */
    var coinsEarned = 0
        private set

    /** Missions this round finished, for the result panel. */
    var missionsDone: List<String> = emptyList()
        private set

    /** Infinite: the one continue has been bought, and what the game had come to by then (already counted). */
    private var continued = false
    private var countedTiles = 0
    private var countedBlocks = 0
    private var countedSteps = 0
    private var countedCoins = 0

    /** The stage's goal, if this is a stage. */
    private val stageDef = (setup as? Setup.Stage)?.let { Stages.get(it.number) }

    /** The boss fight, and the ring it is shown in, if this is one. */
    private var arena: BossArena? = null
    val fight: BossFight? get() = arena?.fight

    /** The world whose scenery is behind the well; 0 = the player's own backdrop. */
    private val world: Int = when (val s = setup) {
        is Setup.Boss -> s.world
        is Setup.Stage -> if (app.prefs.worldScenery) Stages.worldOf(s.number).number else 0
        else -> 0
    }

    /** Where the last clear was: a blow at the boss sets out from there. */
    private var clearX = 0f
    private var clearY = 0f

    /** The tile set a boss has just handed over, for the result panel. */
    var prize: String? = null
        private set

    /** Frames the mascot goes on cheering, and whether it is amazed. */
    private var cheer = 0
    private var amazed = false

    /** New players are shown where a chain is waiting, once they have looked at the board for a while. */
    private val hintsWanted = (setup is Setup.Stage || setup is Setup.Infinite) && app.prefs.stat("chain_steps") < HINTS_UNTIL
    private var idle = 0
    var hintCell = -1
        private set

    private enum class Panel { NONE, PAUSED, RESULT }

    private var panel = Panel.NONE
    private var panelAge = 0
    private var clock = 0
    private var endFrames = 0
    private var newBest = false

    /** The record to beat, as it stood when this round began: a score in Infinite, frames in Stage Clear (0 = none). */
    private var bestAtStart = recordToBeat()

    // ---- layout
    private var wide = false
    val raiseRect = RectF()
    private val cards = Array(3) { RectF() }
    private val panelRect = RectF()

    // ---- touch
    /** The second player's raise button (two players only). */
    val raiseRect2 = RectF()
    private val duel = setup is Setup.Duel
    private val hand = Hand(board, raiseRect) { game }
    private val hand2 = Hand(rivalBoard, raiseRect2) { rival ?: game }
    private val hands: List<Hand> = if (duel) listOf(hand, hand2) else listOf(hand)

    // ---- effects
    private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Int, val span: Int, val color: Int, val size: Float)
    private class Popup(val x: Float, val y: Float, val text: String, val face: Int, val ink: Int) {
        var age = 0
    }

    private val sparks = ArrayList<Spark>()
    private val popups = ArrayList<Popup>()
    private var banner = ""

    /** A tile shown after the banner's words; 0 = none. */
    private var bannerTile = 0
    private var bannerAge = BANNER_FRAMES
    private var goAge = GO_FRAMES
    private val random = Random(7)

    /** The big words in the middle of the well for a long chain or a fever. */
    private var bigText = ""
    private var bigColor = 0
    private var bigAge = BIG_FRAMES

    /** A surge tile has just gone off along this row. */
    private var flashRow = -1
    private var flashAge = 0

    // ---- readout text
    private val scoreText = Memo { Format.number(it) }
    private val bestText = Memo { "BEST " + Format.number(it) }
    private val timeText = Memo { Format.clock(it * 60) }
    private val bestTimeText = Memo { "BEST " + Format.clock(it) }
    private val levelText = Memo { it.toString() }
    private val countText = Memo { it.toString() }
    private val stageText = Memo { it.toString() }
    private val chainsText = Memo { "$it/${stageDef?.target ?: 0}" }

    // ---- buttons
    internal val pauseButton = Button("", ButtonStyle.PLAIN) { pause() }.apply { icon = Icon.PAUSE }
    internal val resumeButton = Button("RESUME", ButtonStyle.PRIMARY) { resume() }
    internal val restartButton = Button("RESTART") { restart() }
    internal val quitButton = Button("QUIT") { quit() }
    internal val nextButton = Button("NEXT STAGE", ButtonStyle.PRIMARY) { nextStage() }
    internal val againButton = Button("PLAY AGAIN") { if (setup is Setup.Lesson) app.go(HowToScene(app)) else restart() }
    internal val menuButton = Button("MENU") { quit() }
    internal val continueButton = Button("CONTINUE", ButtonStyle.SELECTED) { carryOn() }
        .apply { note = "${Missions.CONTINUE_PRICE} coins" }

    init {
        buttons += listOf(pauseButton, resumeButton, restartButton, quitButton, nextButton, continueButton, againButton, menuButton)
        startRival()
        startFight()
        // a game picked up again waits on its pause panel until the player is ready
        showPanel(if (resumed != null) Panel.PAUSED else Panel.NONE)
    }

    private fun newGame(): Game {
        val seed = fixedSeed ?: (System.nanoTime() xor (System.currentTimeMillis() shl 20))
        return when (val s = setup) {
            is Setup.Infinite -> Game.infinite(s.difficulty, s.startLevel, seed)
            is Setup.Stage -> Game.stage(Stages.get(s.number), seed)
            is Setup.Boss -> Game.boss(Bosses.get(s.world), seed)
            is Setup.Timed -> Game.timed(s.difficulty, s.startLevel, seed)
            is Setup.Daily -> Game.timed(Setup.DAILY_DIFFICULTY, Setup.DAILY_LEVEL, Setup.dailySeed(s.day))
            is Setup.Puzzle -> Game.puzzle(Puzzles.get(s.number))
            is Setup.Lesson -> Lessons.all[s.number - 1].let { Game.fixed(it.rows, 0, it.raise, s.number.toLong()) }
            is Setup.Versus, is Setup.Duel -> Game.infinite(Difficulty.NORMAL, VERSUS_LEVEL, seed).also { it.selfBlocks = false }
        }
    }

    /** A boss is a little more tired for every fight it has won, so nobody is stuck on one for good. */
    private fun startFight() {
        val s = setup as? Setup.Boss ?: return
        val old = arena?.rect
        arena = BossArena(app, BossFight(game, Bosses.get(s.world), tiredness(s.world))).also {
            if (old != null) it.place(old.left, old.top, old.right, old.bottom)
        }
    }

    private fun tiredness(world: Int): Int = minOf(40, app.prefs.bossLosses(world) * 8)

    /** Versus: sets the computer up with a well of its own. Its skill is how often it gets to think. */
    private fun startRival() {
        if (setup !is Setup.Versus && !duel) return
        val g = Game.infinite(Difficulty.NORMAL, VERSUS_LEVEL, game.seed + 1).also { it.selfBlocks = false }
        rival = g
        sent = 0
        sent2 = 0
        val s = setup as? Setup.Versus ?: return
        // Easy dawdles and lets turns go by; Hard is quick and goes looking for chains
        bot = when (s.difficulty) {
            Difficulty.EASY -> Bot(g, 60, slip = 25)
            Difficulty.NORMAL -> Bot(g, 34)
            Difficulty.HARD -> Bot(g, 20, chains = true)
        }
        sent = 0
    }

    /** The computer's turn: it plays a frame, and what it clears comes over here as blockers. */
    private fun tickRival() {
        val g = rival ?: return
        if (panel != Panel.NONE || (game.phase != Phase.PLAYING && game.phase != Phase.COUNTDOWN)) return
        bot?.act()
        g.tick()
        for (e in g.events) {
            when (e.type) {
                EventType.MATCH -> {
                    val n = g.cancelBlocks(attack(e.a, e.b))
                    game.receiveBlocks(n)
                    sent2 += n
                    if (duel) app.sound.play(if (e.b >= 2) Sfx.CHAIN else Sfx.MATCH, volume = 0.7f)
                }
                EventType.GAME_OVER -> game.win()
                EventType.GO -> hand2.waitingForGo = false
                // the second player's well gets the sparks and the noises that matter most
                EventType.POP -> if (duel) {
                    burst(rivalBoard.cellLeft(e.col) + rivalBoard.cell / 2f, rivalBoard.cellTop(g, e.row) + rivalBoard.cell / 2f, TileArt.LIGHT[e.kind], 7)
                    app.sound.play(Sfx.POP, rate = 2f.pow(((e.a - 1) * 2 + (e.b - 1) * 3).coerceAtMost(12) / 12f), volume = 0.9f)
                }
                EventType.SWAP -> if (duel) app.sound.play(Sfx.SWAP, volume = 0.8f)
                EventType.BLOCKS -> if (duel) app.sound.play(Sfx.THUD)
                else -> Unit
            }
        }
        g.events.clear()
    }

    private fun recordToBeat(): Int = when (val s = setup) {
        is Setup.Infinite -> app.prefs.bestScore(s.difficulty)
        is Setup.Stage -> app.prefs.bestStageFrames(s.number)
        is Setup.Boss -> app.prefs.bestBossFrames(s.world)
        is Setup.Timed -> app.prefs.bestTimed(s.difficulty)
        is Setup.Daily -> app.prefs.dailyBest(s.day)
        is Setup.Puzzle, is Setup.Lesson, is Setup.Versus, is Setup.Duel -> 0
    }

    /** Keeps the score if it is a record for whatever is being played. */
    private fun recordScore() {
        when (val s = setup) {
            is Setup.Infinite -> newBest = app.prefs.recordScore(s.difficulty, game.score)
            is Setup.Timed -> newBest = app.prefs.recordTimed(s.difficulty, game.score)
            is Setup.Daily -> newBest = app.prefs.recordDaily(s.day, Days.yesterday(), game.score)
            else -> Unit
        }
    }

    /** The screen stays awake while a game is running, and may sleep on the pause and result panels. */
    override val keepScreenOn: Boolean
        get() = panel == Panel.NONE && (game.phase == Phase.PLAYING || game.phase == Phase.COUNTDOWN)

    override val smooth: Boolean get() = panel == Panel.NONE

    val isPaused: Boolean get() = panel == Panel.PAUSED
    val showsResult: Boolean get() = panel == Panel.RESULT

    // ------------------------------------------------------------ layout

    override fun layout() {
        wide = safe.width() > safe.height() * 0.95f
        if (wide) layoutWide() else layoutTall()
        layoutPanel()
    }

    /** A phone held upright: readouts on top, the well in the middle, the raise button underneath. */
    private fun layoutTall() {
        val l = colLeft + 12f * u
        val r = colRight - 12f * u
        val hudTop = safe.top + 10f * u
        val ring = arena
        val hudH = if (ring != null) 84f * u else 56f * u
        val gap = 8f * u
        val pauseW = 46f * u
        pauseButton.set(r - pauseW, hudTop, r, hudTop + 56f * u)
        ring?.place(l, hudTop, r - pauseW - gap, hudTop + hudH)
        val cardsW = r - l - pauseW - gap * 3
        val w0 = cardsW * 0.42f
        val w1 = cardsW * 0.27f
        cards[0].set(l, hudTop, l + w0, hudTop + hudH)
        cards[1].set(cards[0].right + gap, hudTop, cards[0].right + gap + w1, hudTop + hudH)
        cards[2].set(cards[1].right + gap, hudTop, r - pauseW - gap, hudTop + hudH)

        val raiseH = 60f * u
        val raiseBottom = safe.bottom - 22f * u
        val areaTop = hudTop + hudH + 24f * u
        val areaBottom = raiseBottom - raiseH - 16f * u
        var cell = floor(minOf((r - l - 8f * u) / Game.COLS, (areaBottom - areaTop) / Game.ROWS))
        // versus: the computer's well stands beside this one, a quarter of the size, and this one gives up a little width for it
        val versus = rival != null
        val between = 18f * u
        if (versus) cell = floor(minOf(cell, (r - l - 8f * u - between) / (Game.COLS * 1.25f)))
        val small = floor(cell / 4f)
        val bw = cell * Game.COLS
        val bh = cell * Game.ROWS
        val pairW = if (versus) bw + between + small * Game.COLS else bw
        val left = floor(safe.centerX() - pairW / 2f)
        // sit the well on the raise button, and take up any slack above it
        val top = floor(areaBottom - bh - (areaBottom - areaTop - bh) * 0.35f)
        board.place(left, top, cell)
        if (versus) rivalBoard.place(board.right + between, top, small, prepare = false)
        rivalBeside = false
        raiseRect2.setEmpty()
        val raiseTop = board.bottom + 16f * u
        raiseRect.set(left - 4f * u, raiseTop, left + pairW + 4f * u, raiseTop + raiseH)
    }

    /**
     * A tablet or a wide window: readouts to the left of the well, the raise button to the right.
     * Versus: the computer's well goes at the far left, as big as the player's if there is room for two.
     */
    private fun layoutWide() {
        if (duel) {
            layoutDuel()
            return
        }
        val cell = floor(minOf((safe.height() - 28f * u) / Game.ROWS, safe.width() * 0.46f / Game.COLS))
        val bw = cell * Game.COLS
        val top = floor(safe.centerY() - cell * Game.ROWS / 2f)
        val gap = 16f * u
        var left = floor(safe.centerX() - bw / 2f)
        var sideW = minOf(150f * u, left - safe.left - 28f * u)
        // versus: is there room for a second well of a decent size, left of the readouts?
        var twin = 0f
        if (rival != null) {
            val side = minOf(sideW, 130f * u)
            val room = safe.width() - 24f * u - bw - 2 * side - 3 * gap - 8f * u
            val c = floor(minOf(cell, room / Game.COLS))
            if (c >= cell * 0.5f) {
                twin = c
                sideW = side
                val total = c * Game.COLS + gap + sideW + gap + bw + gap + sideW
                left = floor(safe.centerX() - total / 2f + c * Game.COLS + gap + sideW + gap)
            }
        }
        board.place(left, top, cell)
        val sl = left - gap - sideW
        val cardH = 56f * u
        val cardGap = 8f * u
        pauseButton.set(sl, top, sl + 46f * u, top + cardH)
        for (i in 0 until 3) {
            val t = top + (cardH + cardGap) * (i + 1)
            cards[i].set(sl, t, sl + sideW, t + cardH)
        }
        arena?.place(sl, top + cardH + cardGap, sl + sideW, board.bottom)
        val rl = board.right + gap
        raiseRect.set(rl, board.bottom - 110f * u, rl + sideW, board.bottom + 4f * u)
        rivalBeside = twin > 0f
        if (twin > 0f) {
            // bottoms level, so the two stacks can be compared at a glance
            rivalBoard.place(sl - gap - twin * Game.COLS, board.bottom - twin * Game.ROWS, twin, prepare = false)
        } else if (rival != null) {
            rivalBoard.place(rl + 4f * u, top + 22f * u, floor(minOf(9f * u, (sideW - 8f * u) / Game.COLS)), prepare = false)
        }
    }

    /** Two players: a well and a raise button each, the readouts between them. The first player has the right. */
    private fun layoutDuel() {
        val gap = 14f * u
        val side = 110f * u
        val mid = 120f * u
        val cell = floor(minOf((safe.height() - 28f * u) / Game.ROWS, (safe.width() - 24f * u - 2 * side - mid - 4 * gap) / (2 * Game.COLS)))
        val bw = cell * Game.COLS
        val top = floor(safe.centerY() - cell * Game.ROWS / 2f)
        val bottom = top + cell * Game.ROWS
        var x = floor(safe.centerX() - (2 * side + 2 * bw + mid + 4 * gap) / 2f)
        raiseRect2.set(x, bottom - 110f * u, x + side, bottom + 4f * u)
        x += side + gap
        rivalBoard.place(x, top, cell, prepare = false)
        x += bw + gap
        val cardH = 56f * u
        pauseButton.set(x + mid / 2f - 23f * u, top, x + mid / 2f + 23f * u, top + cardH)
        for (i in 0 until 3) {
            val t = top + (cardH + 8f * u) * (i + 1)
            cards[i].set(x, t, x + mid, t + cardH)
        }
        x += mid + gap
        board.place(x, top, cell)
        x += bw + gap
        raiseRect.set(x, bottom - 110f * u, x + side, bottom + 4f * u)
        rivalBeside = true
    }

    private fun layoutPanel() {
        val pw = minOf(300f * u, colRight - colLeft - 32f * u)
        val bh = 52f * u
        val gap = 10f * u
        val shown = when (panel) {
            Panel.PAUSED -> listOf(resumeButton, restartButton, quitButton)
            Panel.RESULT -> listOf(nextButton, continueButton, againButton, menuButton).filter { it.visible }
            Panel.NONE -> emptyList()
        }
        val head = if (panel == Panel.RESULT) 196f * u + (if (coinsEarned > 0) 20f * u else 0f) + (if (missionsDone.isNotEmpty()) 20f * u else 0f) + (if (prize != null) 20f * u else 0f) else 64f * u
        val ph = head + shown.size * (bh + gap) + 14f * u
        val cx = safe.centerX()
        val cy = safe.centerY()
        panelRect.set(cx - pw / 2f, cy - ph / 2f, cx + pw / 2f, cy + ph / 2f)
        var y = panelRect.top + head
        for (b in shown) {
            b.set(panelRect.left + 20f * u, y, panelRect.right - 20f * u, y + bh)
            y += bh + gap
        }
    }

    private fun showPanel(p: Panel) {
        panel = p
        panelAge = 0
        val stage = setup as? Setup.Stage
        val boss = setup as? Setup.Boss
        val puzzle = setup as? Setup.Puzzle
        val lessons = setup is Setup.Lesson
        resumeButton.visible = p == Panel.PAUSED
        restartButton.visible = p == Panel.PAUSED
        quitButton.visible = p == Panel.PAUSED
        val cleared = game.phase == Phase.STAGE_CLEAR
        val more = (stage != null && stage.number < Stages.COUNT) || (puzzle != null && puzzle.number < Puzzles.COUNT) ||
            bossNext > 0 || (boss != null && boss.world < Bosses.all.size)
        nextButton.visible = p == Panel.RESULT && ((cleared && more) || lessons)
        nextButton.label = when {
            lessons -> "PLAY STAGE 1"
            puzzle != null -> "NEXT PUZZLE"
            boss != null -> "ON TO WORLD ${boss.world + 1}"
            bossNext > 0 -> "FACE THE BOSS"
            else -> "NEXT STAGE"
        }
        againButton.visible = p == Panel.RESULT
        // Infinite: once a game, the top half of the well can be swept away for coins
        continueButton.visible = p == Panel.RESULT && setup is Setup.Infinite && game.phase == Phase.GAME_OVER &&
            !continued && app.prefs.coins >= Missions.CONTINUE_PRICE
        menuButton.visible = p == Panel.RESULT
        // The main action is whatever moves the player on.
        againButton.style = if (nextButton.visible) ButtonStyle.PLAIN else ButtonStyle.PRIMARY
        againButton.label = when {
            lessons -> "READ THE RULES"
            (stage != null || puzzle != null || boss != null) && !cleared -> "TRY AGAIN"
            else -> "PLAY AGAIN"
        }
        menuButton.label = when {
            stage != null || boss != null -> "MAP"
            puzzle != null -> "PUZZLES"
            else -> "MENU"
        }
        quitButton.label = when {
            stage != null || boss != null -> "QUIT TO MAP"
            puzzle != null -> "QUIT TO PUZZLES"
            lessons -> "SKIP THE LESSONS"
            else -> "QUIT TO MENU"
        }
        pauseButton.enabled = p == Panel.NONE
        if (width > 0f) layoutPanel()
    }

    /** The world whose boss comes next, if this is the last stage of a world with its boss still standing; or 0. */
    private val bossNext: Int
        get() {
            val s = setup as? Setup.Stage ?: return 0
            val w = Stages.worldOf(s.number)
            return if (s.number == w.last && !app.prefs.bossBeaten(w.number)) w.number else 0
        }

    // ------------------------------------------------------------ pausing, leaving, starting over

    fun pause() {
        if (panel != Panel.NONE || (game.phase != Phase.PLAYING && game.phase != Phase.COUNTDOWN)) return
        dropFingers()
        showPanel(Panel.PAUSED)
        // Put the game away as it stands, in case the app is closed before the player comes back to it.
        val what = setup.encode()
        if (what != null) app.prefs.saveGame(what, game.save())
    }

    private fun resume() = showPanel(Panel.NONE)

    private fun carryOn() {
        if (continued || app.prefs.coins < Missions.CONTINUE_PRICE || !game.revive()) return
        app.prefs.addCoins(-Missions.CONTINUE_PRICE)
        continued = true
        endFrames = 0
        coinsEarned = 0
        missionsDone = emptyList()
        showPanel(Panel.NONE)
        showBanner("CARRY ON!")
    }

    private fun restart() {
        app.prefs.clearSavedGame()
        game = newGame()
        startRival()
        startFight()
        resetRound()
    }

    private fun nextStage() {
        when (val s = setup) {
            is Setup.Stage -> app.go(PlayScene(app, if (bossNext > 0) Setup.Boss(bossNext) else Setup.Stage(s.number + 1)))
            // the map shows the new world opening up
            is Setup.Boss -> app.go(StageSelectScene(app, page = s.world))
            is Setup.Puzzle -> app.go(PlayScene(app, Setup.Puzzle(s.number + 1)))
            is Setup.Lesson -> app.go(PlayScene(app, Setup.Stage(1)))
            else -> Unit
        }
    }

    private fun quit() {
        app.prefs.clearSavedGame()
        if (setup is Setup.Lesson) app.prefs.lessonsDone = true
        app.go(when (val s = setup) {
            is Setup.Stage -> StageSelectScene(app, page = Stages.worldOf(s.number).number - 1)
            is Setup.Boss -> StageSelectScene(app, page = s.world - 1)
            is Setup.Puzzle -> StageSelectScene(app, puzzles = true)
            is Setup.Infinite -> InfiniteSetupScene(app)
            is Setup.Timed -> InfiniteSetupScene(app, timed = true)
            is Setup.Daily, is Setup.Lesson -> TitleScene(app)
            is Setup.Versus, is Setup.Duel -> VersusSetupScene(app)
        })
    }

    private fun resetRound() {
        dropFingers()
        sparks.clear()
        popups.clear()
        bannerAge = BANNER_FRAMES
        goAge = GO_FRAMES
        endFrames = 0
        newBest = false
        lessonDone = 0
        lessonSwaps = 0
        lessonIdle = 0
        shake = 0
        bigAge = BIG_FRAMES
        flashAge = 0
        idle = 0
        hintCell = -1
        coinsEarned = 0
        missionsDone = emptyList()
        prize = null
        cheer = 0
        continued = false
        countedTiles = 0
        countedBlocks = 0
        countedSteps = 0
        countedCoins = 0
        bestAtStart = recordToBeat()
        showPanel(Panel.NONE)
    }

    override fun onBack(): Boolean {
        when (panel) {
            Panel.NONE -> if (game.phase == Phase.PLAYING || game.phase == Phase.COUNTDOWN) pause() else quit()
            Panel.PAUSED -> resume()
            Panel.RESULT -> quit()
        }
        return true
    }

    override fun onInterrupted() = pause()

    // ------------------------------------------------------------ touch

    private fun dropFingers() {
        for (h in hands) {
            h.boardFinger = -1
            h.raiseFinger = -1
            h.lettingGo = false
            h.waitingForGo = false
            h.wantId = 0
            h.game.release()
            h.game.raiseHeld = false
        }
        releaseButtons()
    }

    private fun onBoard(h: Hand, x: Float, y: Float): Boolean {
        val b = h.board
        return x >= b.left - 14f * u && x <= b.right + 14f * u && y >= b.top - 8f * u && y <= b.bottom + 6f * u
    }

    private fun onRaise(h: Hand, x: Float, y: Float, slack: Float): Boolean {
        val r = h.raiseRect
        return x >= r.left - slack && x <= r.right + slack && y >= r.top - slack && y <= r.bottom + slack
    }

    override fun onTouch(e: MotionEvent): Boolean {
        if (panel != Panel.NONE) return touchButtons(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                if (pauseButton.hit(x, y, 8f * u)) {
                    app.sound.play(Sfx.TAP)
                    pause()
                } else {
                    // each player's fingers are their own: a touch belongs to whoever's well or button it lands on
                    for (h in hands) if (fingerDown(h, id, x, y, e.eventTime)) break
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    for (h in hands) {
                        if (id == h.boardFinger) {
                            h.fingerX = e.getX(i)
                            h.fingerY = e.getY(i)
                        }
                        // sliding well off the raise button lets go of it
                        if (id == h.raiseFinger && !onRaise(h, e.getX(i), e.getY(i), 44f * u)) h.raiseFinger = -1
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                for (h in hands) {
                    if (id == h.boardFinger) {
                        h.fingerX = e.getX(i)
                        h.boardFinger = -1
                        h.waitingForGo = false
                        h.wantId = 0
                        if (h.game.grabbedId != 0) {
                            flick(h, e.getY(i), e.eventTime)
                            // Let the tile finish its trip to where the finger left it, then let go.
                            h.lettingGo = true
                            h.lettingGoFrames = 30
                        }
                    }
                    if (id == h.raiseFinger) h.raiseFinger = -1
                }
            }
            MotionEvent.ACTION_CANCEL -> dropFingers()
        }
        return true
    }

    /** A finger has come down at [x], [y]. True if it landed on [h]'s raise button or well. */
    private fun fingerDown(h: Hand, id: Int, x: Float, y: Float, time: Long): Boolean {
        val g = h.game
        if (g.raiseAllowed && onRaise(h, x, y, 8f * u)) {
            if (h.raiseFinger == -1) {
                h.raiseFinger = id
                app.buzz()
            }
            return true
        }
        if (!onBoard(h, x, y)) return false
        val b = h.board
        // One finger at a time holds a tile. While one is holding, another touch takes over only
        // if it lands squarely on a tile, so two thumbs can hand over to each other, but a palm
        // on an empty part of the well, or a thumb that just misses RAISE, knocks nothing loose.
        val free = h.boardFinger == -1
        if (grabAt(h, x, y, forgiving = free)) {
            // a new hold; it takes over from any tile that was held or still travelling
            h.startAt(id, x, y, time)
        } else if (free && g.phase == Phase.COUNTDOWN) {
            h.startAt(id, x, y, time)
            h.waitingForGo = true
        } else if (free) {
            // a tile that is still on its way down is picked up as soon as it lands
            val col = b.colAt(x)
            val row = floor(b.rowAt(g, y)).toInt()
            if (row in 0 until Game.ROWS && col in 0 until Game.COLS) {
                val t = g.grid[row][col]
                if (t.kind != 0 && !t.isBlock && !t.frozen && (t.state == TileState.FALLING || t.state == TileState.HOVERING)) {
                    h.startAt(id, x, y, time)
                    h.wantId = t.id
                }
            }
        }
        return true
    }

    /**
     * Picks up the tile under the finger. With [forgiving], a touch that lands just beside or just above
     * a tile picks that tile up too.
     * False if there was nothing there to pick up (and whatever was held before is still held).
     */
    private fun grabAt(h: Hand, x: Float, y: Float, forgiving: Boolean = true): Boolean {
        val g = h.game
        val b = h.board
        val colF = (x - b.left) / b.cell
        val rowF = b.rowAt(g, y)
        val col = floor(colF).toInt()
        val row = floor(rowF).toInt()
        if (!g.grab(row, col)) {
            if (!forgiving) return false
            // A tile that cannot be held just now (it is popping, or falling) is not a near miss of its neighbour.
            if (row in 0 until Game.ROWS && col in 0 until Game.COLS && g.grid[row][col].kind != 0) return false
            val fy = rowF - row
            val fx = colF - col
            // just above a tile (the stack keeps moving up under the finger), just below the bottom row, or just beside one
            val found = (fy < 0.40f && g.grab(row - 1, col)) ||
                (row == -1 && fy > 0.55f && g.grab(0, col)) ||
                (fx < 0.30f && g.grab(row, col - 1)) ||
                (fx > 0.70f && g.grab(row, col + 1))
            if (!found) return false
        }
        val at = g.locate(g.grabbedId)
        if (at < 0) return false
        val centre = b.cellLeft(at % Game.COLS) + b.cell / 2f
        h.gripOffset = (x - centre).coerceIn(-b.cell * 0.75f, b.cell * 0.75f)
        h.moved = false
        h.heading = 0
        h.lastCol = at % Game.COLS
        return true
    }

    /** Takes hold of a tile that was touched in mid-air, now that it has landed. It keeps the grip it was touched with. */
    private fun catchLanding(h: Hand) {
        if (h.wantId == 0) return
        val g = h.game
        val at = g.locate(h.wantId)
        if (at < 0 || h.boardFinger == -1) {
            h.wantId = 0
            return
        }
        if (!g.grab(at / Game.COLS, at % Game.COLS)) return
        val b = h.board
        h.wantId = 0
        h.gripOffset = (h.downX - b.cellLeft(at % Game.COLS) - b.cell / 2f).coerceIn(-b.cell * 0.75f, b.cell * 0.75f)
        h.moved = false
        h.heading = 0
        h.lastCol = at % Game.COLS
    }

    /** A finger that lifts after a short, quick, sideways move meant to swap, even if it did not go far enough to. */
    private fun flick(h: Hand, y: Float, time: Long) {
        val b = h.board
        val dx = h.fingerX - h.downX
        if (h.moved || time - h.downTime > FLICK_MILLIS || abs(dx) < b.cell * FLICK_REACH || abs(dx) < abs(y - h.downY)) return
        val at = h.game.locate(h.game.grabbedId)
        if (at < 0) return
        val centre = b.cellLeft(at % Game.COLS) + b.cell / 2f
        val wanted = h.fingerX - h.gripOffset
        if (abs(wanted - centre) < b.cell * REACH) h.fingerX = centre + h.gripOffset + b.cell * (REACH + 0.05f) * (if (dx > 0) 1 else -1)
    }

    /** Works out which column the finger is asking for and tells the game. */
    private fun steerHeldTile(h: Hand) {
        val g = h.game
        val b = h.board
        val id = g.grabbedId
        if (id == 0) {
            h.lettingGo = false
            return
        }
        val at = g.locate(id)
        if (at < 0) return
        val col = at % Game.COLS
        val centre = b.cellLeft(col) + b.cell / 2f
        // Where the middle of the tile would be if it followed the finger exactly.
        val wanted = h.fingerX - h.gripOffset
        val off = wanted - centre
        if (col != h.lastCol) {
            h.heading = if (col > h.lastCol) 1 else -1
            h.lastCol = col
            h.moved = true
        }
        if (abs(off) < b.cell * 0.25f) h.heading = 0
        // It steps across a little before the finger is half-way, so it never feels late. Going back the way it came
        // takes more, so a tile does not flutter on a boundary, and a wobbly press does not move anything.
        val right = b.cell * (if (h.heading < 0) TURN_BACK else REACH)
        val left = b.cell * (if (h.heading > 0) TURN_BACK else REACH)
        val target = when {
            off > right -> maxOf(col + 1, b.colAt(wanted))
            off < -left -> minOf(col - 1, b.colAt(wanted))
            else -> col
        }.coerceIn(0, Game.COLS - 1)
        g.dragTo(target)
        if (h.lettingGo && (target == col || --h.lettingGoFrames <= 0)) {
            g.release()
            h.lettingGo = false
        }
    }

    /**
     * Where a held tile is drawn. The game moves tiles a whole cell at a time, but the one in the hand stays under the
     * finger, as far as the cell beside it if it could go there, and only gives a little if it could not.
     * [settle]: also let a tile that has been put down slide the rest of the way into its cell (once a tick).
     */
    private fun carry(h: Hand, settle: Boolean) {
        val g = h.game
        val b = h.board
        val id = g.grabbedId
        if (id != 0 && id != b.carriedId) {
            b.carriedId = id
            b.carriedX = 0f
            h.carriedCol = -1
        }
        if (b.carriedId == 0) return
        val at = g.locate(b.carriedId)
        if (at < 0) {
            b.carriedId = 0
            return
        }
        val row = at / Game.COLS
        val col = at % Game.COLS
        // when it changes cells it stays where it was on the screen
        if (h.carriedCol >= 0) b.carriedX += (h.carriedCol - col) * b.cell
        h.carriedCol = col
        if (id != 0) {
            val want = h.fingerX - h.gripOffset - (b.cellLeft(col) + b.cell / 2f)
            val side = if (want > 0) 1 else -1
            val target = if (canGo(g, row, col + side)) want.coerceIn(-b.cell * 0.78f, b.cell * 0.78f) else side * minOf(abs(want) * 0.25f, b.cell * 0.12f)
            // it keeps up with any finger, short of jumping
            b.carriedX += (target - b.carriedX).coerceIn(-b.cell * 0.6f, b.cell * 0.6f)
        } else if (settle) {
            b.carriedX *= 0.55f
            if (abs(b.carriedX) < 0.6f) b.carriedId = 0
        }
    }

    private fun canGo(g: Game, row: Int, col: Int): Boolean {
        if (col !in 0 until Game.COLS || (g.moveLimit > 0 && g.movesLeft == 0)) return false
        val t = g.grid[row][col]
        return !t.isBlock && !t.frozen && !t.isClearing
    }

    // ------------------------------------------------------------ the clock

    override fun tick() {
        clock++
        if (panel != Panel.NONE) panelAge++
        if (panel == Panel.PAUSED) return
        if (panel == Panel.NONE) {
            // two players need the screen on its side; until it is, the game waits
            if (duel && !wide && (game.phase == Phase.PLAYING || game.phase == Phase.COUNTDOWN)) {
                pause()
                return
            }
            for (h in hands) {
                catchLanding(h)
                steerHeldTile(h)
                h.game.raiseHeld = h.raiseFinger != -1
            }
        } else {
            for (h in hands) h.game.raiseHeld = false
        }
        if (game.phase == Phase.COUNTDOWN && game.countdown == Game.COUNTDOWN_FRAMES) app.sound.play(Sfx.READY)
        game.tick()
        fight?.tick()
        tickRival()
        for (h in hands) {
            h.board.tick(h.game)
            carry(h, settle = true)
        }
        tickLesson()
        handleEvents()
        tickArena()
        tickHint()
        tickEffects()
        when (game.phase) {
            Phase.PLAYING -> {
                // an alarm while the stack is pressed against the top and the clock is running out
                if (game.topOccupied && !game.settling && game.stopFrames == 0 && clock % 26 == 0) app.sound.play(Sfx.WARN)
                // Score Attack: a tick for each of the last ten seconds
                if (game.timeLimit > 0 && game.timeLeft in 1..600 && game.timeLeft % 60 == 0) app.sound.play(Sfx.TAP)
            }
            Phase.GAME_OVER, Phase.STAGE_CLEAR, Phase.TIME_UP -> {
                endFrames++
                if (game.phase == Phase.STAGE_CLEAR && endFrames < 50 && endFrames % 5 == 0) celebrate()
                // a boss takes a moment longer to fall over
                val delay = if (arena != null && game.phase == Phase.STAGE_CLEAR) RESULT_DELAY + 40 else RESULT_DELAY
                if (endFrames == delay && panel == Panel.NONE) showPanel(Panel.RESULT)
                // the stars go in one at a time
                if (panel == Panel.RESULT) for (i in 0 until resultStars()) {
                    if (panelAge == STAR_FIRST + i * STAR_EVERY) app.sound.play(Sfx.STAR, rate = 1f + 0.12f * i)
                }
            }
            Phase.COUNTDOWN -> Unit
        }
    }

    private fun resultStars(): Int =
        if (setup is Setup.Stage && game.phase == Phase.STAGE_CLEAR) Stages.get(setup.number).stars(game.frames) else 0

    private fun tickArena() {
        arena?.tick(clearX, clearY, board.left + board.width / 2f, board.top + board.height / 2f, onAttack = { a ->
            showBig(a.label + "!", Palette.DANGER)
            shake = maxOf(shake, 14)
            if (a == Attack.SHIELD) showBanner("ONLY CHAINS AND COMBOS GET THROUGH")
        }, onRage = {
            showBanner(Bosses.get((setup as Setup.Boss).world).name.uppercase() + " IS FURIOUS!")
            shake = maxOf(shake, 20)
        })
        if (game.shoveRows > 0) shake = maxOf(shake, 5)
        if (cheer > 0) cheer--
    }

    /** How the mascot is taking it. */
    private fun mood(): Mood = when {
        game.phase == Phase.GAME_OVER -> Mood.SAD
        game.phase == Phase.STAGE_CLEAR || game.phase == Phase.TIME_UP -> Mood.CHEER
        panel == Panel.PAUSED -> Mood.SLEEP
        cheer > 0 -> if (amazed) Mood.WOW else Mood.CHEER
        game.topOccupied || game.stackHeight() >= Game.DANGER_HEIGHT -> Mood.WORRY
        else -> Mood.HAPPY
    }

    /** It watches the tile being moved. */
    private fun gaze(): Float {
        val at = game.locate(game.grabbedId)
        return if (at < 0) 0f else (at % Game.COLS - 2.5f) / 2.5f
    }

    /** Looks for a chain the player could start, once the board has sat untouched for a few seconds. */
    private fun tickHint() {
        if (!hintsWanted) return
        if (game.phase != Phase.PLAYING || panel != Panel.NONE || hand.boardFinger != -1 || game.active) {
            idle = 0
            hintCell = -1
            return
        }
        idle++
        if (idle >= HINT_AFTER && idle % 20 == 0) hintCell = Hint.chainSwap(game)
    }

    /** Versus: how many blockers a clear of [tiles] at chain step [step] sends across. */
    private fun attack(tiles: Int, step: Int): Int = maxOf(0, tiles - 3) + (if (step >= 2) step else 0)

    /** The round is over: pay its coins, and add it to the missions and the lifetime figures. */
    private fun countRun(firstSolve: Boolean = false) {
        val s = setup
        // lessons are not games, and a game between two people is nobody's record
        if (s is Setup.Lesson || s is Setup.Duel) return
        val cleared = game.phase == Phase.STAGE_CLEAR
        coinsEarned = when (s) {
            is Setup.Stage -> {
                val def = Stages.get(s.number)
                if (cleared) Missions.COINS_PER_STAR * maxOf(0, def.stars(game.frames) - def.stars(bestAtStart)) else 0
            }
            is Setup.Puzzle -> if (cleared && firstSolve) Missions.COINS_PER_PUZZLE else 0
            is Setup.Versus -> if (cleared) 15 + 10 * s.difficulty.ordinal else 0
            is Setup.Boss -> if (cleared) Missions.bossCoins(s.world, firstSolve) else 0
            else -> minOf(50, game.score / 400) - countedCoins
        }
        countedCoins += coinsEarned
        app.prefs.addCoins(coinsEarned)
        if (s is Setup.Versus && cleared) app.prefs.recordVersusWin(s.difficulty)
        val day = Days.today()
        val list = Missions.forDay(day)
        val was = list.indices.map { app.prefs.missionProgress(day, it) }
        app.prefs.finishRun(day, Run(
            tiles = game.tilesCleared - countedTiles, bestChain = game.maxChain, bestCombo = game.maxCombo,
            blocks = game.blocksBroken - countedBlocks, chainSteps = game.chainSteps - countedSteps, score = game.score,
            timed = s is Setup.Timed || s is Setup.Daily,
            stageCleared = s is Setup.Stage && cleared, puzzleSolved = s is Setup.Puzzle && cleared,
            versusWon = s is Setup.Versus && cleared, carriedOn = continued,
        ))
        countedTiles = game.tilesCleared
        countedBlocks = game.blocksBroken
        countedSteps = game.chainSteps
        missionsDone = list.indices
            .filter { was[it] < list[it].target && app.prefs.missionProgress(day, it) >= list[it].target }
            .map { list[it].text }
    }

    /** A lesson moves on when its goal is met, and starts over if the player has used up the board without meeting it. */
    private fun tickLesson() {
        val l = lesson ?: return
        if (panel != Panel.NONE) return
        lessonSwaps += game.events.count { it.type == EventType.SWAP }
        if (lessonDone == 0) {
            if (l.done(game, game.events)) {
                lessonDone = 1
                showBanner("NICE!")
                app.sound.play(Sfx.LEVEL)
            } else {
                lessonIdle = if (!l.raise && lessonSwaps > 0 && !game.active) lessonIdle + 1 else 0
                if (lessonIdle > 110) {
                    game = newGame()
                    resetRound()
                    showBanner("TRY THAT AGAIN")
                }
            }
            return
        }
        lessonDone++
        if (lessonDone >= 85 && !game.active) {
            val number = (setup as Setup.Lesson).number
            if (number < Lessons.COUNT) {
                app.go(PlayScene(app, Setup.Lesson(number + 1)))
            } else {
                app.prefs.lessonsDone = true
                dropFingers()
                showPanel(Panel.RESULT)
            }
        }
    }

    private fun handleEvents() {
        if (game.events.isEmpty()) return
        var landed = false
        var broke = false
        val cell = board.cell
        for (e in game.events) {
            when (e.type) {
                EventType.GO -> {
                    goAge = 0
                    app.sound.play(Sfx.GO)
                    // a finger that was already resting on a tile takes hold of it now
                    if (hand.waitingForGo) {
                        hand.waitingForGo = false
                        if (hand.boardFinger != -1 && !grabAt(hand, hand.fingerX, hand.fingerY)) hand.boardFinger = -1
                    }
                    // say what this round is asking for
                    val def = stageDef
                    when {
                        duel -> Unit
                        rival != null -> showBanner("FIRST TO THE TOP LOSES")
                        arena != null -> showBanner("EVERY CLEAR IS A BLOW")
                        def == null -> Unit
                        def.goal == Goal.BREAK -> showBanner("BREAK EVERY BLOCKER")
                        def.goal == Goal.CHAINS -> showBanner("MAKE ${def.target} CHAINS")
                        def.goal == Goal.SURVIVE -> showBanner("HOLD OUT FOR " + Format.clock(def.target))
                        def.goal == Goal.COLLECT -> showBanner("COLLECT ${def.target}", def.collect)
                        def.goal == Goal.THAW -> showBanner("THAW EVERY FROZEN TILE")
                        def.goal == Goal.COMBOS -> showBanner(if (def.target == 1) "CLEAR FOUR OR MORE AT ONCE" else "CLEAR FOUR OR MORE AT ONCE, ${def.target} TIMES")
                        def.goal == Goal.RUSH -> showBanner("CLEAR ${def.target} TILES IN " + Format.clock(def.timeLimit))
                        else -> Unit
                    }
                }
                EventType.SWAP -> {
                    app.sound.play(Sfx.SWAP, volume = 0.8f)
                    app.buzz()
                    if (!app.prefs.hintSeen) app.prefs.hintSeen = true
                }
                EventType.LAND -> landed = true
                EventType.MATCH -> {
                    val x = (board.cellLeft(e.col) + cell / 2f).coerceIn(board.left + 52f * u, board.right - 52f * u)
                    var y = board.cellTop(game, e.row) + cell * 0.2f
                    clearX = x
                    clearY = y
                    if (e.b >= 2 || e.a >= 5) {
                        cheer = 90
                        amazed = e.b >= 4 || e.a >= 8
                    }
                    if (e.b >= 2) {
                        popups += Popup(x, y, "×${e.b} CHAIN", Palette.TEAL, 0xFF06272A.toInt())
                        y -= 30f * u
                        app.sound.play(Sfx.CHAIN, rate = 2f.pow((e.b - 2).coerceAtMost(6) * 2f / 12f))
                        app.buzz(strong = true)
                    } else if (e.a >= 4) {
                        app.sound.play(Sfx.COMBO)
                    } else {
                        app.sound.play(Sfx.MATCH, volume = 0.7f)
                    }
                    if (e.a >= 4) popups += Popup(x, y, "${e.a} COMBO", Palette.ACCENT, Palette.TEXT_DARK)
                    // a big clear is felt as well as seen
                    if (e.b >= 2 || e.a >= 5) shake = 10 + 2 * minOf(e.b, 5)
                    // a long chain gets the middle of the well to itself
                    if (e.b >= 3) {
                        showBig("×${e.b} CHAIN!", Palette.TEAL)
                        burst(board.left + board.width / 2f, board.top + board.height * 0.33f, Palette.TEAL, 10 + 4 * minOf(e.b, 6))
                    }
                    val g = rival
                    if (g != null) {
                        val n = game.cancelBlocks(attack(e.a, e.b))
                        g.receiveBlocks(n)
                        sent += n
                    }
                }
                EventType.POP -> {
                    burst(board.cellLeft(e.col) + cell / 2f, board.cellTop(game, e.row) + cell / 2f, TileArt.LIGHT[e.kind], 7)
                    // each pop a note higher than the last, and higher again with every chain step
                    val steps = ((e.a - 1) * 2 + (e.b - 1) * 3).coerceAtMost(12)
                    app.sound.play(Sfx.POP, rate = 2f.pow(steps / 12f), volume = 0.9f)
                }
                EventType.ROW -> {
                    if (e.a == 1) app.sound.play(Sfx.ROW, volume = 0.6f)
                    hintCell = -1
                }
                EventType.LEVEL_UP -> {
                    showBanner("SPEED UP!")
                    app.sound.play(Sfx.LEVEL)
                }
                EventType.CHAIN_END -> Unit
                EventType.BREAK -> {
                    burst(board.cellLeft(e.col) + cell / 2f, board.cellTop(game, e.row) + cell / 2f, 0xFFC9CEDD.toInt(), 6)
                    broke = true
                }
                EventType.POWER -> {
                    flashRow = e.row
                    flashAge = FLASH_FRAMES
                    shake = maxOf(shake, 12)
                    app.sound.play(Sfx.POWER)
                    app.buzz(strong = true)
                }
                EventType.BLOCKS -> {
                    shake = maxOf(shake, 6)
                    app.sound.play(Sfx.THUD)
                    app.buzz()
                }
                EventType.FEVER -> {
                    showBig("FEVER!", Palette.ACCENT)
                    app.sound.play(Sfx.FEVER)
                    app.buzz(strong = true)
                }
                EventType.LINE_SHOWN -> {
                    showBanner("CLEAR EVERYTHING ABOVE THE LINE")
                    app.sound.play(Sfx.LINE)
                }
                EventType.GAME_OVER -> {
                    app.sound.play(Sfx.OVER)
                    app.buzz(strong = true)
                    dropFingers()
                    app.prefs.clearSavedGame()
                    recordScore()
                    (setup as? Setup.Boss)?.let { app.prefs.recordBossLoss(it.world) }
                    countRun()
                }
                EventType.TIME_UP -> {
                    app.sound.play(Sfx.CLEAR)
                    app.buzz(strong = true)
                    dropFingers()
                    app.prefs.clearSavedGame()
                    recordScore()
                    countRun()
                }
                EventType.STAGE_CLEAR -> {
                    app.sound.play(Sfx.CLEAR)
                    app.buzz(strong = true)
                    dropFingers()
                    app.prefs.clearSavedGame()
                    val s = setup
                    if (s is Setup.Stage) newBest = app.prefs.recordStage(s.number, game.frames)
                    val firstSolve = s is Setup.Puzzle && s.number > app.prefs.puzzlesSolved
                    if (s is Setup.Puzzle) app.prefs.recordPuzzle(s.number)
                    if (s is Setup.Boss) {
                        val first = !app.prefs.bossBeaten(s.world)
                        val set = Missions.THEME_BOSS.indexOf(s.world)
                        if (first && set >= 0 && !app.prefs.ownsTheme(set)) prize = TileArt.THEMES[set].name
                        newBest = app.prefs.recordBossWin(s.world, game.frames)
                        countRun(first)
                        continue
                    }
                    countRun(firstSolve)
                }
            }
        }
        if (landed) app.sound.play(Sfx.LAND, volume = 0.7f)
        if (broke) app.sound.play(Sfx.BREAK, volume = 0.85f)
        game.events.clear()
    }

    private fun showBanner(text: String, tile: Int = 0) {
        banner = text
        bannerTile = tile
        bannerAge = 0
    }

    private fun showBig(text: String, color: Int) {
        bigText = text
        bigColor = color
        bigAge = 0
    }

    private fun burst(x: Float, y: Float, color: Int, count: Int) {
        if (sparks.size > 220) return
        for (i in 0 until count) {
            val a = random.nextFloat() * 2f * PI.toFloat()
            val speed = (1.4f + random.nextFloat() * 2.6f) * u
            val span = 16 + random.nextInt(14)
            sparks += Spark(x, y, cos(a) * speed, sin(a) * speed - 1.2f * u, span, span, color, (3f + random.nextFloat() * 3.5f) * u)
        }
    }

    private fun celebrate() {
        val x = board.left + random.nextFloat() * board.width
        val y = board.top + board.height * (0.15f + random.nextFloat() * 0.5f)
        burst(x, y, TileArt.LIGHT[1 + random.nextInt(TileArt.KINDS)], 12)
    }

    private fun tickEffects() {
        var i = sparks.size - 1
        while (i >= 0) {
            val s = sparks[i]
            s.x += s.vx
            s.y += s.vy
            s.vy += 0.16f * u
            if (--s.life <= 0) sparks.removeAt(i)
            i--
        }
        i = popups.size - 1
        while (i >= 0) {
            if (++popups[i].age >= POPUP_FRAMES) popups.removeAt(i)
            i--
        }
        if (bannerAge < BANNER_FRAMES) bannerAge++
        if (goAge < GO_FRAMES) goAge++
        if (bigAge < BIG_FRAMES) bigAge++
        if (flashAge > 0) flashAge--
        if (shake > 0) shake--
    }

    // ------------------------------------------------------------ drawing

    override fun draw(c: Canvas) {
        // the finger may have moved since the last tick
        if (panel == Panel.NONE && ui.ahead > 0f) for (h in hands) if (h.boardFinger != -1) carry(h, settle = false)
        ui.background(c, width, height, world)
        drawReadouts(c)
        drawMascot(c)

        val alarm = alarmOf(game)
        val grey = if (game.phase == Phase.GAME_OVER) minOf(Game.ROWS, endFrames / 3) else 0
        c.save()
        if (shake > 0) c.translate(sin(clock * 1.9f) * shake * 0.45f * u, cos(clock * 2.3f) * shake * 0.35f * u)
        board.draw(c, game, clock, grey, alarm)
        drawWellExtras(c, game, board, true)
        drawMeter(c)
        drawEffects(c)
        c.restore()
        drawRaise(c, hand)
        pauseButton.draw(c, ui)
        drawRival(c)
        drawCallouts(c)
        arena?.drawOrbs(c)
        if (panel != Panel.NONE) drawPanel(c)
    }

    /** The mascot looks over the top edge of the well; on a wide screen, where there is room, it stands beside it. */
    private fun drawMascot(c: Canvas) {
        if (arena != null || duel) return
        if (!wide) {
            ui.mascot.face(c, board.right - 26f * u, board.top - 12f * u, 40f * u, mood(), clock, gaze())
        } else if (rival == null) {
            val room = board.bottom - cards[2].bottom
            val size = minOf(room - 20f * u, cards[2].width() * 0.9f)
            if (size > 40f * u) ui.mascot.draw(c, cards[2].centerX(), board.bottom - 4f * u, size, mood(), clock, gaze())
        }
    }

    /** 0..1: how red a well's frame should be. */
    private fun alarmOf(g: Game): Float = when {
        g.phase != Phase.PLAYING -> 0f
        g.topOccupied -> 0.55f + 0.45f * sin(clock * 0.38f)
        g.stackHeight() >= Game.DANGER_HEIGHT -> 0.22f + 0.22f * sin(clock * 0.2f)
        else -> 0f
    }

    private fun drawReadouts(c: Canvas) {
        when (val s = setup) {
            is Setup.Infinite -> {
                readout(c, cards[0], "SCORE", scoreText.of(game.score), bestText.of(maxOf(bestAtStart, game.score)))
                readout(c, cards[1], "TIME", timeText.of(game.seconds), null)
                speedReadout(c)
            }
            is Setup.Timed, is Setup.Daily -> {
                readout(c, cards[0], "SCORE", scoreText.of(game.score), bestText.of(maxOf(bestAtStart, game.score)))
                // whole seconds still to go, so it reads 0:01 until the very end
                readout(c, cards[1], "TIME LEFT", timeText.of((game.timeLeft + 59) / 60), null)
                speedReadout(c)
            }
            is Setup.Boss -> arena?.draw(c, clock, mood())
            is Setup.Stage -> {
                readout(c, cards[0], "STAGE", stageText.of(s.number), if (bestAtStart > 0) bestTimeText.of(bestAtStart) else null)
                val def = stageDef
                if (def != null && def.goal == Goal.RUSH) {
                    readout(c, cards[1], "TIME LEFT", timeText.of((game.timeLeft + 59) / 60), null, if (game.timeLeft < 600) Palette.DANGER else Palette.TEXT)
                } else {
                    readout(c, cards[1], "TIME", timeText.of(game.seconds), null)
                }
                when {
                    def != null && def.goal == Goal.BREAK ->
                        readout(c, cards[2], "BLOCKERS", countText.of(game.blockCount() + game.pendingBlocks), null)
                    def != null && def.goal == Goal.CHAINS ->
                        readout(c, cards[2], "CHAINS", chainsText.of(minOf(game.chainSteps, def.target)), null)
                    def != null && def.goal == Goal.SURVIVE ->
                        readout(c, cards[2], "HOLD OUT", levelText.of((maxOf(0, def.target - game.frames) + 59) / 60), null)
                    def != null && def.goal == Goal.COLLECT ->
                        readout(c, cards[2], "COLLECT", chainsText.of(minOf(game.collected, def.target)), null, tile = def.collect)
                    def != null && def.goal == Goal.THAW ->
                        readout(c, cards[2], "FROZEN", countText.of(game.frozenCount()), null)
                    def != null && def.goal == Goal.COMBOS ->
                        readout(c, cards[2], "COMBOS", chainsText.of(minOf(game.combosMade, def.target)), null)
                    def != null && def.goal == Goal.RUSH ->
                        readout(c, cards[2], "TO GO", countText.of(maxOf(0, def.target - game.tilesCleared)), null)
                    game.lineRow < 0 -> readout(c, cards[2], "LINE IN", countText.of(game.linesToGo), null)
                    else -> readout(c, cards[2], "TO CLEAR", countText.of(tilesAboveLine()), null)
                }
            }
            is Setup.Duel -> {
                readout(c, cards[0], "TIME", timeText.of(game.seconds), null)
                readout(c, cards[1], "P2 SENT", levelText.of(sent2), null)
                readout(c, cards[2], "P1 SENT", countText.of(sent), null)
            }
            is Setup.Versus -> {
                readout(c, cards[0], "TIME", timeText.of(game.seconds), null)
                readout(c, cards[1], "SENT", countText.of(sent), null)
                speedReadout(c)
            }
            is Setup.Puzzle -> {
                readout(c, cards[0], "PUZZLE", stageText.of(s.number), null)
                readout(c, cards[1], "MOVES", levelText.of(game.movesLeft), null)
                readout(c, cards[2], "TILES", countText.of(game.tileCount()), null)
            }
            is Setup.Lesson -> {
                // one wide card with what to do
                val l = cards[0].left
                val r = cards[2].right
                val t = cards[0].top
                val b = cards[0].bottom
                ui.card(c, l, t, r, b, 12f * u)
                val text = lesson?.text ?: ""
                ui.text(c, "LESSON ${s.number} OF ${Lessons.COUNT}", (l + r) / 2f, t + 12f * u, 9.5f * u, Palette.ACCENT, face = ui.semi)
                ui.paragraph(c, text, (l + r) / 2f, t + 28f * u, r - l - 16f * u, 11.5f * u, Palette.TEXT)
            }
        }
    }

    private fun speedReadout(c: Canvas) {
        readout(c, cards[2], "SPEED", levelText.of(game.level), null)
        // how close the next speed-up is
        if (game.level < Speed.MAX_LEVEL) {
            val r = cards[2]
            val p = game.levelProgress.toFloat() / Speed.tilesToNextLevel(game.level)
            val l = r.left + 10f * u
            val w = r.width() - 20f * u
            ui.roundRect(c, l, r.bottom - 9f * u, l + w, r.bottom - 5f * u, 2f * u, Palette.PANEL_DARK)
            if (p > 0f) ui.roundRect(c, l, r.bottom - 9f * u, l + w * p, r.bottom - 5f * u, 2f * u, Palette.TEAL)
        }
    }

    private fun tilesAboveLine(): Int {
        var n = 0
        for (r in maxOf(0, game.lineRow) until Game.ROWS) for (col in 0 until Game.COLS) if (game.grid[r][col].kind != 0) n++
        return n
    }

    private fun readout(c: Canvas, r: RectF, label: String, value: String, note: String?, color: Int = Palette.TEXT, tile: Int = 0) {
        ui.card(c, r.left, r.top, r.right, r.bottom, 12f * u)
        val pad = 10f * u
        if (note == null) {
            ui.text(c, label, r.centerX(), r.top + 15f * u, 10.5f * u, Palette.TEXT_DIM, face = ui.semi)
        } else {
            ui.text(c, label, r.left + pad, r.top + 15f * u, 10.5f * u, Palette.TEXT_DIM, Paint.Align.LEFT, ui.semi)
            val size = ui.fitSize(note, 9.5f * u, r.width() - pad * 2.6f - ui.textWidth(label, 10.5f * u, ui.semi), ui.semi)
            ui.text(c, note, r.right - pad, r.top + 15f * u, size, Palette.ACCENT, Paint.Align.RIGHT, ui.semi)
        }
        if (tile != 0) {
            // the tile that is wanted, and how many so far
            val k = 22f * u
            app.art.stamp(c, tile, r.left + 7f * u, r.top + 36f * u - k / 2f, k, k, null)
            val room = r.width() - k - 16f * u
            ui.text(c, value, r.left + k + 11f * u + room / 2f, r.top + 36f * u, ui.fitSize(value, 22f * u, room), color)
            return
        }
        val size = ui.fitSize(value, 24f * u, r.width() - pad * 1.6f)
        ui.text(c, value, r.centerX(), r.top + 36f * u, size, color)
    }

    /** The strip above the well, as far as the mascot: red while time is running out at the top, teal while the stack is held still. */
    private fun drawMeter(c: Canvas) {
        if (game.phase != Phase.PLAYING) return
        val y = board.top - 15f * u
        val h = 5f * u
        val end = if (wide || arena != null) board.right else board.right - 54f * u
        when {
            game.topOccupied -> {
                ui.roundRect(c, board.left, y, end, y + h, h / 2f, Palette.PANEL_DARK)
                val w = (end - board.left) * game.graceFraction
                if (w > h) ui.roundRect(c, board.left, y, board.left + w, y + h, h / 2f, Palette.DANGER)
            }
            game.stopFrames > 0 -> {
                ui.roundRect(c, board.left, y, end, y + h, h / 2f, Palette.PANEL_DARK)
                val w = (end - board.left) * minOf(1f, game.stopFrames / 240f)
                if (w > h) ui.roundRect(c, board.left, y, board.left + w, y + h, h / 2f, Palette.TEAL)
            }
            game.hurryFrames > 0 -> {
                // the boss is hurrying the stack along: chevrons run along the strip
                ui.roundRect(c, board.left, y, end, y + h, h / 2f, Palette.PANEL_DARK)
                val w = (end - board.left) * minOf(1f, game.hurryFrames / 600f)
                if (w > h) ui.roundRect(c, board.left, y, board.left + w, y + h, h / 2f, if (clock / 6 % 2 == 0) 0xFFFF9A3D.toInt() else 0xFFFFC07A.toInt())
            }
        }
    }

    /** What sits on the well besides tiles: blockers on their way, the hint, a surge going off, and the fever bar. */
    private fun drawWellExtras(c: Canvas, game: Game, board: BoardRenderer, hint: Boolean) {
        // blockers waiting to drop, lined up along the top
        val waiting = game.pendingBlocks
        if (waiting > 0 && game.phase == Phase.PLAYING) {
            val size = 13f * u
            val pulse = (150 + 105 * (0.5f + 0.5f * sin(clock * 0.25f))).toInt()
            val shown = minOf(waiting, 6)
            for (i in 0 until shown) {
                app.art.stamp(c, Tile.BLOCK, board.left + 4f * u + i * (size + 2f * u), board.top + 4f * u, size, size, null, pulse)
            }
            if (waiting > shown) {
                ui.text(c, "+" + (waiting - shown), board.left + 8f * u + shown * (size + 2f * u), board.top + 4f * u + size / 2f,
                    11f * u, Palette.TEXT, Paint.Align.LEFT)
            }
        }
        if (flashAge > 0 && flashRow >= 0) {
            val k = flashAge.toFloat() / FLASH_FRAMES
            val y = board.cellTop(game, flashRow)
            val grow = board.cell * 0.25f * (1f - k)
            ui.fill.shader = null
            ui.fill.color = Palette.withAlpha(0xFFFFFFFF.toInt(), 0.85f * k)
            c.drawRect(board.left, maxOf(board.top, y - grow), board.right, minOf(board.bottom, y + board.cell + grow), ui.fill)
        }
        if (hint && hintCell >= 0 && panel == Panel.NONE) {
            val row = hintCell / Game.COLS
            val col = hintCell % Game.COLS
            val x = board.cellLeft(col)
            val y = board.cellTop(game, row)
            val pulse = 0.55f + 0.45f * sin(clock * 0.16f)
            ui.roundRectLine(c, x, y, x + board.cell * 2f, y + board.cell, board.cell * 0.22f,
                Palette.withAlpha(Palette.ACCENT_LIGHT, pulse), 3f * u)
            val ty = maxOf(board.top + 12f * u, y - 13f * u)
            val tx = (x + board.cell).coerceIn(board.left + 50f * u, board.right - 50f * u)
            ui.roundRect(c, tx - 46f * u, ty - 10f * u, tx + 46f * u, ty + 10f * u, 10f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.9f))
            ui.text(c, "swap for a chain", tx, ty, 10.5f * u, Palette.ACCENT_LIGHT, face = ui.semi)
        }
        // the fever bar under the well: it fills as tiles go, then runs down while the fever lasts
        if (game.mode != GameMode.PUZZLE && (game.phase == Phase.PLAYING || game.phase == Phase.COUNTDOWN)) {
            val y = board.bottom + 7f * u
            val h = 5f * u
            ui.roundRect(c, board.left, y, board.right, y + h, h / 2f, Palette.PANEL_DARK)
            if (game.feverFrames > 0) {
                val w = board.width * game.feverFrames / Game.FEVER_FRAMES
                val color = if ((clock / 4) % 2 == 0) Palette.ACCENT_LIGHT else Palette.ACCENT
                if (w > h) ui.roundRect(c, board.left, y, board.left + w, y + h, h / 2f, color)
                val size = 14f * u * (1f + 0.06f * sin(clock * 0.3f))
                ui.outlinedText(c, "FEVER  SCORE ×2", board.left + board.width / 2f, board.top + 64f * u, size,
                    Palette.ACCENT_LIGHT, Palette.PANEL_DARK, 5f * u)
            } else {
                val w = board.width * game.fever / Game.FEVER_MAX
                if (w > h) ui.roundRect(c, board.left, y, board.left + w, y + h, h / 2f, Palette.ACCENT_DARK)
            }
        }
    }

    /** Versus: the computer's well, and whose it is. */
    private fun drawRival(c: Canvas) {
        val g = rival ?: return
        val grey = if (g.phase == Phase.GAME_OVER) Game.ROWS else 0
        if (duel) {
            // the second player's well is a full one, with everything the first has
            rivalBoard.draw(c, g, clock, grey, alarmOf(g))
            drawWellExtras(c, g, rivalBoard, false)
            drawRaise(c, hand2)
            for ((b, name) in listOf(rivalBoard to "PLAYER 2", board to "PLAYER 1")) {
                ui.outlinedText(c, name, b.left + b.width / 2f, b.top + 16f * u, 12f * u, Palette.TEXT_DIM, Palette.PANEL_DARK, 4f * u)
            }
            return
        }
        val s = setup as Setup.Versus
        rivalBoard.draw(c, g, clock, grey)
        val name = "CPU · " + s.difficulty.label.uppercase()
        val wins = app.prefs.versusWins(s.difficulty)
        val x = rivalBoard.left + rivalBoard.width / 2f
        when {
            rivalBeside -> ui.outlinedText(c, name, x, rivalBoard.top + 16f * u, 12f * u, Palette.TEXT_DIM, Palette.PANEL_DARK, 4f * u)
            wide -> ui.text(c, name, x, rivalBoard.top - 14f * u, 10.5f * u, Palette.TEXT_DIM, face = ui.semi)
            else -> {
                val w = rivalBoard.width + 14f * u
                val y = rivalBoard.bottom + 20f * u
                ui.text(c, "CPU", x, y, 11f * u, Palette.TEXT_DIM, face = ui.semi)
                val level = s.difficulty.label.uppercase()
                ui.text(c, level, x, y + 15f * u, ui.fitSize(level, 11f * u, w, ui.semi), Palette.TEXT_DIM, face = ui.semi)
                if (wins > 0) ui.text(c, "WINS $wins", x, y + 34f * u, ui.fitSize("WINS $wins", 11f * u, w, ui.semi), Palette.ACCENT, face = ui.semi)
            }
        }
    }

    private fun drawEffects(c: Canvas) {
        ui.fill.shader = null
        for (s in sparks) {
            val k = s.life.toFloat() / s.span
            ui.fill.color = Palette.withAlpha(s.color, k)
            val half = s.size * (0.4f + 0.6f * k) / 2f
            ui.rect.set(s.x - half, s.y - half, s.x + half, s.y + half)
            c.drawRoundRect(ui.rect, half * 0.5f, half * 0.5f, ui.fill)
        }
        for (p in popups) {
            val t = p.age.toFloat() / POPUP_FRAMES
            // pop in, drift up, fade out at the end
            val scale = if (p.age < 6) 0.6f + 0.5f * (p.age / 6f) else if (p.age < 10) 1.1f - 0.1f * ((p.age - 6) / 4f) else 1f
            val alpha = if (t > 0.75f) (1f - t) / 0.25f else 1f
            val y = p.y - 34f * u * (1f - (1f - t) * (1f - t))
            val size = 15f * u * scale
            val w = ui.textWidth(p.text, size) + 20f * u * scale
            val h = 26f * u * scale
            ui.roundRect(c, p.x - w / 2f, y - h / 2f + 2f * u, p.x + w / 2f, y + h / 2f + 2f * u, h / 2f, Palette.withAlpha(0xFF000000.toInt(), 0.35f * alpha))
            ui.roundRect(c, p.x - w / 2f, y - h / 2f, p.x + w / 2f, y + h / 2f, h / 2f, Palette.withAlpha(p.face, alpha))
            ui.text(c, p.text, p.x, y, size, Palette.withAlpha(p.ink, alpha))
        }
    }

    private fun drawRaise(c: Canvas, h: Hand) {
        val g = h.game
        if (!g.raiseAllowed) {
            // no raise button here; a puzzle says what is wanted instead
            val s = setup
            if (s is Setup.Puzzle) {
                val moves = Puzzles.get(s.number).moves
                ui.text(c, "Clear every tile in " + (if (moves == 1) "one move" else "$moves moves"),
                    h.raiseRect.centerX(), h.raiseRect.centerY() - 8f * u, 15f * u, Palette.TEXT, face = ui.semi)
                ui.text(c, "each cell a tile slides is a move", h.raiseRect.centerX(), h.raiseRect.centerY() + 14f * u,
                    11.5f * u, Palette.TEXT_DIM, face = ui.semi)
            }
            return
        }
        val r = h.raiseRect
        val held = h.raiseFinger != -1 && panel == Panel.NONE
        val blocked = g.phase != Phase.PLAYING || g.topOccupied
        val alpha = if (blocked) 0.45f else 1f
        val lip = 5f * u
        val down = if (held) lip else 0f
        val radius = minOf(18f * u, r.height() * 0.3f)
        ui.roundRect(c, r.left, r.top + lip, r.right, r.bottom, radius, Palette.withAlpha(Palette.ACCENT_DARK, alpha))
        val face = if (held) Palette.ACCENT_LIGHT else Palette.ACCENT
        ui.roundRect(c, r.left, r.top + down, r.right, r.bottom - lip + down, radius, Palette.withAlpha(face, alpha))
        val cy = r.top + down + (r.height() - lip) / 2f
        val ink = Palette.withAlpha(Palette.TEXT_DARK, alpha)
        val small = r.width() < 236f * u
        val labelSize = if (small) 17f * u else 21f * u
        ui.text(c, "RAISE", r.centerX(), cy - 7f * u, labelSize, ink)
        ui.text(c, "hold to bring rows up faster", r.centerX(), cy + 13f * u,
            ui.fitSize("hold to bring rows up faster", 10.5f * u, r.width() - 24f * u, ui.semi),
            Palette.withAlpha(Palette.TEXT_DARK, alpha * 0.7f), face = ui.semi)
        // chevrons either side; they run upwards while the button is held
        if (!small) {
            val shift = if (held && !blocked) -((clock % 12) / 12f) * 7f * u else 0f
            for (side in intArrayOf(-1, 1)) {
                val x = r.centerX() + side * (r.width() * 0.5f - 34f * u)
                ui.icon(c, Icon.UP, x, cy - 5f * u + shift, 20f * u, ink)
                ui.icon(c, Icon.UP, x, cy + 6f * u + shift, 20f * u, Palette.withAlpha(Palette.TEXT_DARK, alpha * 0.45f))
            }
        }
    }

    /** READY and GO, the banners, and the first-game hint. */
    private fun drawCallouts(c: Canvas) {
        val cx = board.left + board.width / 2f
        val cy = board.top + board.height * 0.42f
        if (duel && game.phase == Phase.COUNTDOWN) {
            ui.outlinedText(c, "READY", rivalBoard.left + rivalBoard.width / 2f, cy, 40f * u, Palette.TEXT, Palette.PANEL_DARK, 8f * u)
        }
        if (game.phase == Phase.COUNTDOWN) {
            ui.outlinedText(c, "READY", cx, cy, 40f * u, Palette.TEXT, Palette.PANEL_DARK, 8f * u)
        } else if (goAge < GO_FRAMES) {
            val t = goAge.toFloat() / GO_FRAMES
            val a = if (t > 0.6f) (1f - t) / 0.4f else 1f
            ui.outlinedText(c, "GO!", cx, cy, (46f + 14f * t) * u, Palette.withAlpha(Palette.ACCENT, a), Palette.withAlpha(Palette.PANEL_DARK, a), 8f * u)
        }
        if (bigAge < BIG_FRAMES) {
            val t = bigAge.toFloat() / BIG_FRAMES
            val scale = if (bigAge < 8) 0.5f + 0.7f * (bigAge / 8f) else if (bigAge < 14) 1.2f - 0.2f * ((bigAge - 8) / 6f) else 1f
            val a = if (t > 0.7f) (1f - t) / 0.3f else 1f
            val size = ui.fitSize(bigText, 38f * u, board.width - 24f * u) * scale
            ui.outlinedText(c, bigText, cx, board.top + board.height * 0.33f, size,
                Palette.withAlpha(bigColor, a), Palette.withAlpha(Palette.PANEL_DARK, a), 8f * u)
        }
        if (bannerAge < BANNER_FRAMES) {
            val t = bannerAge.toFloat() / BANNER_FRAMES
            val a = if (t < 0.08f) t / 0.08f else if (t > 0.8f) (1f - t) / 0.2f else 1f
            val y = board.top + 34f * u
            val extra = if (bannerTile != 0) 28f * u else 0f
            val size = ui.fitSize(banner, 16f * u, board.width - 36f * u - extra)
            val tw = ui.textWidth(banner, size)
            val w = tw + 28f * u + extra
            ui.roundRect(c, cx - w / 2f, y - 17f * u, cx + w / 2f, y + 17f * u, 17f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.92f * a))
            ui.roundRectLine(c, cx - w / 2f, y - 17f * u, cx + w / 2f, y + 17f * u, 17f * u, Palette.withAlpha(Palette.ACCENT, a), 1.5f * u)
            ui.text(c, banner, cx - extra / 2f, y, size, Palette.withAlpha(Palette.ACCENT_LIGHT, a))
            if (bannerTile != 0) app.art.stamp(c, bannerTile, cx + tw / 2f - extra / 2f + 6f * u, y - 11f * u, 22f * u, 22f * u, null, (255 * a).toInt())
        }
        val l = lesson
        if (l != null && lessonDone == 0 && panel == Panel.NONE && hand.boardFinger == -1 && hand.raiseFinger == -1 && !game.active) {
            // a ghost of a finger shows the move, over and over
            val t = (clock % 100) / 100f
            if (l.raise) {
                val pulse = 0.5f + 0.5f * sin(clock * 0.12f)
                fingertip(c, raiseRect.right - 34f * u, raiseRect.centerY() - 2f * u, 0.5f + 0.5f * pulse)
            } else if (game.grid[l.fromRow][l.fromCol].kind != 0) {
                val from = board.cellLeft(l.fromCol) + board.cell * 0.6f
                val to = board.cellLeft(l.toCol) + board.cell * 0.6f
                val k = ((t - 0.25f) / 0.4f).coerceIn(0f, 1f)
                val fade = if (t < 0.12f) t / 0.12f else if (t > 0.85f) (1f - t) / 0.15f else 1f
                fingertip(c, from + (to - from) * k, board.cellTop(game, l.fromRow) + board.cell * 0.66f, fade)
            }
        }
        if (game.phase == Phase.PLAYING && !app.prefs.hintSeen && panel == Panel.NONE && l == null && !duel && bannerAge >= BANNER_FRAMES) {
            val text = "Slide a tile sideways to swap it"
            val y = board.top + board.height * 0.24f
            val size = ui.fitSize(text, 14f * u, board.width - 36f * u, ui.semi)
            val w = ui.textWidth(text, size, ui.semi) + 28f * u
            val bob = 3f * u * sin(clock * 0.1f)
            ui.roundRect(c, cx - w / 2f, y - 16f * u + bob, cx + w / 2f, y + 16f * u + bob, 16f * u, Palette.withAlpha(Palette.PANEL_DARK, 0.92f))
            ui.roundRectLine(c, cx - w / 2f, y - 16f * u + bob, cx + w / 2f, y + 16f * u + bob, 16f * u, Palette.TEAL, 1.5f * u)
            ui.text(c, text, cx, y + bob, size, Palette.TEXT, face = ui.semi)
        }
    }

    private fun fingertip(c: Canvas, x: Float, y: Float, alpha: Float) {
        ui.fill.shader = null
        ui.fill.color = Palette.withAlpha(0x66FFFFFF, alpha)
        c.drawCircle(x, y, 14f * u, ui.fill)
        ui.line.pathEffect = null
        ui.line.color = Palette.withAlpha(0xE6FFFFFF.toInt(), alpha)
        ui.line.strokeWidth = 2.4f * u
        c.drawCircle(x, y, 14f * u, ui.line)
    }

    private fun drawPanel(c: Canvas) {
        ui.fill.shader = null
        ui.fill.color = Palette.SHADE
        c.drawRect(0f, 0f, width, height, ui.fill)
        val r = panelRect
        val cx = r.centerX()
        // it springs open
        val t = minOf(1f, panelAge / 9f)
        val k = if (t >= 1f) 1f else 0.86f + 0.14f * t + 0.05f * sin(t * PI.toFloat())
        c.save()
        c.scale(k, k, cx, r.centerY())
        drawPanelGuests(c, r)
        ui.card(c, r.left, r.top, r.right, r.bottom, 20f * u)
        if (panel == Panel.PAUSED) {
            ui.text(c, "PAUSED", cx, r.top + 34f * u, 26f * u, Palette.TEXT)
            if (duel && !wide) {
                ui.text(c, "Turn the screen sideways for two players", cx, r.top + 54f * u,
                    ui.fitSize("Turn the screen sideways for two players", 11f * u, r.width() - 24f * u, ui.semi), Palette.ACCENT, face = ui.semi)
            }
        } else {
            drawResult(c, r, cx)
        }
        for (b in buttons) if (b !== pauseButton) b.draw(c, ui)
        c.restore()
    }

    /** The mascot stands on top of the panel, and so does the boss after a fight, if there is room up there. */
    private fun drawPanelGuests(c: Canvas, r: RectF) {
        val room = r.top - safe.top - 4f * u
        val size = minOf(78f * u, room)
        if (size < 34f * u) return
        ui.mascot.draw(c, r.left + 52f * u, r.top + 4f * u, size, mood(), clock, if (arena != null) 1f else 0f)
        val f = fight ?: return
        val k = minOf(size * 1.25f, room)
        ui.bosses.draw(c, f.def.world, r.right - 62f * u, r.top + 5f * u, k, clock, if (f.isDown) BossPose(down = 1f) else BossPose())
    }

    private fun drawResult(c: Canvas, r: RectF, cx: Float) {
        val s = setup
        val cleared = game.phase == Phase.STAGE_CLEAR
        var title: String
        var bigLabel: String
        var big: String
        var bestLine: String
        var highlight = false
        var stars = -1
        var labels = arrayOf("SCORE", "BEST COMBO", "BEST CHAIN")
        var values = arrayOf(Format.number(game.score), game.maxCombo.toString(), "×" + game.maxChain)
        when (s) {
            is Setup.Infinite -> {
                title = "GAME OVER"
                bigLabel = "SCORE"
                big = Format.number(game.score)
                bestLine = if (newBest) "NEW BEST!" else "BEST " + Format.number(app.prefs.bestScore(s.difficulty))
                highlight = newBest
                labels = arrayOf("TIME", "SPEED", "BEST CHAIN")
                values = arrayOf(Format.clock(game.frames), game.level.toString(), "×" + game.maxChain)
            }
            is Setup.Timed -> {
                title = if (game.phase == Phase.TIME_UP) "TIME UP!" else "GAME OVER"
                bigLabel = "SCORE"
                big = Format.number(game.score)
                bestLine = if (newBest) "NEW BEST!" else "BEST " + Format.number(app.prefs.bestTimed(s.difficulty))
                highlight = newBest
                labels = arrayOf("TILES", "SPEED", "BEST CHAIN")
                values = arrayOf(game.tilesCleared.toString(), game.level.toString(), "×" + game.maxChain)
            }
            is Setup.Daily -> {
                title = if (game.phase == Phase.TIME_UP) "TIME UP!" else "GAME OVER"
                bigLabel = "TODAY'S CHALLENGE"
                big = Format.number(game.score)
                bestLine = if (newBest) "YOUR BEST TODAY!" else "YOUR BEST TODAY " + Format.number(app.prefs.dailyBest(s.day))
                highlight = newBest
                val streak = app.prefs.dailyStreak(Days.today(), Days.yesterday())
                labels = arrayOf("TILES", "DAYS RUNNING", "BEST CHAIN")
                values = arrayOf(game.tilesCleared.toString(), streak.toString(), "×" + game.maxChain)
            }
            is Setup.Stage -> {
                val best = app.prefs.bestStageFrames(s.number)
                if (cleared) {
                    title = "STAGE ${s.number} CLEAR!"
                    bigLabel = ""
                    stars = Stages.get(s.number).stars(game.frames)
                    big = Format.clockTenths(game.frames)
                    bestLine = if (newBest) "NEW BEST TIME!" else "BEST " + Format.clockTenths(best)
                    highlight = newBest
                } else {
                    title = "STAGE ${s.number}"
                    bigLabel = if (game.outOfTime) "OUT OF TIME" else "THE STACK REACHED THE TOP"
                    big = Format.clock(game.frames)
                    bestLine = if (best > 0) "BEST " + Format.clockTenths(best) else "NOT CLEARED YET"
                }
            }
            is Setup.Boss -> {
                val f = fight
                val name = Bosses.get(s.world).name
                if (cleared) {
                    title = "$name is beaten!"
                    bigLabel = "WORLD ${s.world} IS YOURS"
                    big = Format.clockTenths(game.frames)
                    bestLine = if (newBest) "NEW BEST TIME!" else "BEST " + Format.clockTenths(app.prefs.bestBossFrames(s.world))
                    highlight = newBest
                } else {
                    title = "$name wins"
                    bigLabel = "HEALTH IT HAD LEFT"
                    big = if (f == null) "" else "${maxOf(1, f.health * 100 / f.maxHealth)}%"
                    bestLine = if (tiredness(s.world) > 0) "It is tiring: next time it starts ${tiredness(s.world)}% weaker" else ""
                }
                labels = arrayOf("TIME", "BEST COMBO", "BEST CHAIN")
                values = arrayOf(Format.clock(game.frames), game.maxCombo.toString(), "×" + game.maxChain)
            }
            is Setup.Puzzle -> {
                val def = Puzzles.get(s.number)
                if (cleared) {
                    title = "PUZZLE ${s.number} SOLVED!"
                    bigLabel = "MOVES USED"
                    big = (def.moves - game.movesLeft).toString()
                    bestLine = if (s.number < Puzzles.COUNT) "ON TO THE NEXT" else "THAT WAS THE LAST ONE"
                } else {
                    title = "PUZZLE ${s.number}"
                    bigLabel = "OUT OF MOVES"
                    big = game.tileCount().toString()
                    bestLine = "TILES LEFT"
                }
                labels = arrayOf("MOVES", "TILES", "BEST CHAIN")
                values = arrayOf(def.moves.toString(), def.rows.sumOf { row -> row.count { it != '.' } }.toString(), "×" + game.maxChain)
            }
            is Setup.Versus -> {
                title = if (cleared) "YOU WIN!" else "YOU LOSE"
                bigLabel = "AGAINST THE COMPUTER ON " + s.difficulty.label.uppercase()
                big = Format.clock(game.frames)
                val wins = app.prefs.versusWins(s.difficulty)
                bestLine = if (wins == 1) "1 WIN SO FAR" else "$wins WINS SO FAR"
                highlight = cleared
                labels = arrayOf("SENT", "BEST COMBO", "BEST CHAIN")
                values = arrayOf(sent.toString(), game.maxCombo.toString(), "×" + game.maxChain)
            }
            is Setup.Duel -> {
                title = if (cleared) "PLAYER 1 WINS!" else "PLAYER 2 WINS!"
                bigLabel = "TWO PLAYERS"
                big = Format.clock(game.frames)
                bestLine = if (cleared) "the well on the right" else "the well on the left"
                labels = arrayOf("P2 SENT", "SPEED", "P1 SENT")
                values = arrayOf(sent2.toString(), game.level.toString(), sent.toString())
            }
            is Setup.Lesson -> {
                ui.text(c, "YOU'RE READY!", cx, r.top + 34f * u, 26f * u, Palette.GOOD)
                ui.paragraph(c, "Slide, match, chain, raise: that is the whole game.\nStage Clear is a good place to start. In each stage a line comes up from below; clear every tile above it.",
                    cx, r.top + 70f * u, r.width() - 36f * u, 13f * u, Palette.TEXT)
                return
            }
        }
        val titleColor = if (cleared || duel) Palette.GOOD else Palette.TEXT
        ui.text(c, title, cx, r.top + 34f * u, ui.fitSize(title, 26f * u, r.width() - 32f * u), titleColor)
        if (stars >= 0) {
            for (i in 0 until 3) {
                val x = cx + (i - 1) * 30f * u
                ui.icon(c, Icon.STAR, x, r.top + 65f * u, 24f * u, Palette.PANEL_LIGHT)
                // each one drops in from large
                val t = (panelAge - STAR_FIRST - i * STAR_EVERY) / 8f
                if (i < stars && t >= 0f) ui.icon(c, Icon.STAR, x, r.top + 65f * u, 24f * u * (1f + 0.9f * maxOf(0f, 1f - t)), Palette.ACCENT)
            }
        } else {
            ui.text(c, bigLabel, cx, r.top + 66f * u, ui.fitSize(bigLabel, 11f * u, r.width() - 32f * u, ui.semi), Palette.TEXT_DIM, face = ui.semi)
        }
        ui.text(c, big, cx, r.top + 96f * u, ui.fitSize(big, 40f * u, r.width() - 40f * u), Palette.TEXT)
        ui.text(c, bestLine, cx, r.top + 128f * u, ui.fitSize(bestLine, 13f * u, r.width() - 32f * u, ui.semi),
            if (highlight) Palette.ACCENT else Palette.TEXT_DIM, face = ui.semi)

        // three small figures along the bottom of the summary
        val colW = (r.width() - 32f * u) / 3f
        for (i in 0 until 3) {
            val x = r.left + 16f * u + colW * (i + 0.5f)
            ui.text(c, labels[i], x, r.top + 154f * u, ui.fitSize(labels[i], 9.5f * u, colW - 6f * u, ui.semi), Palette.TEXT_DIM, face = ui.semi)
            ui.text(c, values[i], x, r.top + 172f * u, ui.fitSize(values[i], 16f * u, colW - 6f * u), Palette.TEXT)
        }
        var y = r.top + 198f * u
        if (coinsEarned > 0) {
            val text = "+$coinsEarned"
            val w = ui.textWidth(text, 15f * u)
            ui.icon(c, Icon.COIN, cx - w / 2f - 3f * u, y, 15f * u, Palette.ACCENT)
            ui.text(c, text, cx + 9f * u, y, 15f * u, Palette.ACCENT)
            y += 20f * u
        }
        prize?.let {
            val text = "NEW TILES: ${it.uppercase()} (IN THE SHOP)"
            ui.text(c, text, cx, y, ui.fitSize(text, 13f * u, r.width() - 28f * u), Palette.TEAL)
            y += 20f * u
        }
        if (missionsDone.isNotEmpty()) {
            val text = if (missionsDone.size == 1) "MISSION DONE: " + missionsDone[0] else "${missionsDone.size} MISSIONS DONE"
            ui.text(c, text, cx, y, ui.fitSize(text, 12f * u, r.width() - 28f * u, ui.semi), Palette.GOOD, face = ui.semi)
        }
    }

    private companion object {
        const val RESULT_DELAY = 75

        /** When the first star of a result goes in, in frames, and how long after each the next. */
        const val STAR_FIRST = 14
        const val STAR_EVERY = 13

        /** How far a finger has to go before the tile steps across, in cells, and how far to step back the way it came. */
        const val REACH = 0.40f
        const val TURN_BACK = 0.72f

        /** A touch this short, that went at least this far (in cells), swaps even if it did not reach [REACH]. */
        const val FLICK_MILLIS = 180L
        const val FLICK_REACH = 0.18f
        const val POPUP_FRAMES = 64
        const val BANNER_FRAMES = 150
        const val GO_FRAMES = 40
        const val BIG_FRAMES = 70
        const val FLASH_FRAMES = 18

        /** Frames the board sits untouched before a chain is pointed out, and the lifetime chain steps after which it no longer is. */
        const val HINT_AFTER = 150
        const val HINTS_UNTIL = 40

        /** The speed a game against the computer starts at. */
        const val VERSUS_LEVEL = 5
    }
}
