package com.personal.tilesurge.core

import kotlin.math.max
import kotlin.math.min

enum class Phase { COUNTDOWN, PLAYING, GAME_OVER, STAGE_CLEAR, TIME_UP }

/**
 * The whole puzzle: a 6 x 12 well of tiles that rises from below.
 *
 * It knows nothing about the screen. Call [tick] 60 times a second, feed it the player's touches
 * with [grab], [dragTo], [release] and [raiseHeld], and read [grid] and [events] to draw and play sounds.
 *
 * The rules in brief:
 *  - Two side-by-side cells can be swapped (a tile with a tile, or a tile with a gap). Tiles never move up or down by hand.
 *  - A tile with nothing under it hangs for a moment, then drops a cell a frame. While it hangs it cannot be
 *    swapped, and nothing can be swapped into the cell right under it.
 *  - Three or more of the same tile in a line match. Everything matched in one frame is one combo: it flashes,
 *    pops tile by tile, and then the whole group disappears together.
 *  - Tiles that fall because a group under them disappeared are marked. If a marked tile is part of a match when
 *    it lands, the chain counter goes up.
 *  - The stack rises all the time, but waits while anything is hanging, falling or popping, and pauses after
 *    combos and chains. A tile that is only sliding sideways does not hold it: with a finger on the glass a
 *    tile can be kept sliding for as long as the player likes.
 *  - When a tile sits in the top row and the stack would rise, a short grace period runs out, and then the game is over.
 */
class Game private constructor(
    val mode: GameMode,
    /** Timings: hover, flash, pop, grace. */
    val difficulty: Difficulty,
    /** How many different tiles appear. */
    val kinds: Int,
    startLevel: Int,
    val stage: StageDef?,
    startRows: Int,
    val seed: Long,
    /** Score Attack and rush stages: frames of play allowed. 0 = no clock. */
    val timeLimit: Int = 0,
    /** Puzzles: swaps allowed. 0 = as many as you like. */
    val moveLimit: Int = 0,
    /** Puzzles and lessons: the board to start from, top row first. */
    private val fixedRows: List<String>? = null,
    /** Whether the raise button does anything. */
    val raiseAllowed: Boolean = true,
) {
    companion object {
        const val COLS = 6
        const val ROWS = 12

        /** [riseOffset] counts in these; one row is this many. */
        const val ROW_UNITS = 1 shl 16
        const val SWAP_FRAMES = 4
        const val LAND_FRAMES = 12

        /** Holding the raise button brings up a row in this many frames. */
        const val MANUAL_FRAMES_PER_ROW = 15
        const val COUNTDOWN_FRAMES = 70

        /** A column this tall (or taller) is close to the top. */
        const val DANGER_HEIGHT = ROWS - 2
        const val NO_LINE = Int.MIN_VALUE
        const val FEVER_MAX = 100
        const val FEVER_FRAMES = 480
        private const val BLOCK_FIRST = 1200

        /** Frames between the showers of blockers in a stage that has them. */
        private const val RAIN_EVERY = 1080
        const val MAX_FROZEN = 12
        const val HURRY_LEVELS = 9
        private const val SHOVE_FRAMES_PER_ROW = 18

        fun infinite(difficulty: Difficulty, startLevel: Int, seed: Long): Game =
            Game(GameMode.INFINITE, difficulty, difficulty.kinds, startLevel, null, 6, seed)

        /** Version 2 is the same without the two counters at the end; games saved by it can still be picked up. */
        private const val SAVE_VERSION = 3
        private const val OLDEST_SAVE = 2

        /** The game [saved] by [save], or null if the text is not one this version can read. */
        fun restore(saved: String): Game? = try {
            val v = saved.split(',').iterator()
            val version = v.next().toInt()
            if (version !in OLDEST_SAVE..SAVE_VERSION) {
                null
            } else {
                val mode = GameMode.entries[v.next().toInt()]
                val difficulty = Difficulty.entries[v.next().toInt()]
                val kinds = v.next().toInt()
                val stageNumber = v.next().toInt()
                val seed = v.next().toLong()
                val timeLimit = v.next().toInt()
                val g = when (mode) {
                    GameMode.STAGE -> stage(Stages.get(stageNumber), seed)
                    GameMode.TIMED -> Game(mode, difficulty, kinds, 1, null, 6, seed, timeLimit = timeLimit)
                    GameMode.INFINITE -> Game(mode, difficulty, kinds, 1, null, 6, seed)
                    GameMode.PUZZLE, GameMode.BOSS -> null
                }
                g?.load(v, version)
                g
            }
        } catch (e: Exception) {
            null
        }

        fun stage(def: StageDef, seed: Long): Game =
            Game(GameMode.STAGE, def.timing, def.kinds, def.speedLevel, def, def.startRows, seed, timeLimit = def.timeLimit)

        /** A boss fight's well: like Infinite, but it keeps to one speed and only the boss makes trouble in it. */
        fun boss(def: BossDef, seed: Long): Game =
            Game(GameMode.BOSS, def.timing, def.kinds, def.speedLevel, null, 5, seed).also { it.selfBlocks = false }

        /** Score Attack: like Infinite, but it ends when the clock does. */
        fun timed(difficulty: Difficulty, startLevel: Int, seed: Long, frames: Int = TIMED_FRAMES): Game =
            Game(GameMode.TIMED, difficulty, difficulty.kinds, startLevel, null, 6, seed, timeLimit = frames)

        /** A puzzle: the board does not rise, and every tile has to go within the moves allowed. */
        fun puzzle(def: PuzzleDef): Game = fixed(def.rows, def.moves, raise = false, seed = def.number.toLong())

        /**
         * A board that stays as it is given: for puzzles ([moves] > 0) and for lessons (0 = no limit).
         * It rises only if [raise] is allowed and the player raises it.
         */
        fun fixed(rows: List<String>, moves: Int, raise: Boolean, seed: Long): Game {
            val kinds = maxOf(Difficulty.NORMAL.kinds, rows.maxOf { line -> line.maxOf { ch -> Tile.kindOf(ch).let { if (it == Tile.BLOCK) 0 else it } } })
            return Game(GameMode.PUZZLE, Difficulty.NORMAL, kinds, 1, null, 1, seed,
                moveLimit = moves, fixedRows = rows, raiseAllowed = raise)
        }

        /** Two minutes. */
        const val TIMED_FRAMES = 120 * 60
    }

    private val rng = Rng(seed)
    private var nextId = 1

    /** The well, `grid[row][col]`, row 0 at the bottom. */
    val grid: Array<Array<Tile>> = Array(ROWS) { Array(COLS) { Tile() } }

    /** The kinds in the row that is coming up from below. It cannot be touched until it is fully in. */
    val incoming = IntArray(COLS)

    var phase = Phase.COUNTDOWN
        private set
    var countdown = COUNTDOWN_FRAMES
        private set

    /** Frames of play so far (the countdown is not counted). */
    var frames = 0
        private set

    /** How far the incoming row has risen, 0 until [ROW_UNITS]. */
    var riseOffset = 0
        private set

    /** Speed level, 1..[Speed.MAX_LEVEL]. */
    var level = startLevel.coerceIn(1, Speed.MAX_LEVEL)
        private set

    /** Tiles cleared at this level (Infinite mode). */
    var levelProgress = 0
        private set
    var score = 0
        private set

    /** The current chain step; 1 when no chain is running. */
    var chain = 1
        private set
    var maxChain = 1
        private set
    var maxCombo = 0
        private set
    var tilesCleared = 0
        private set
    var rowsRisen = 0
        private set

    /** Frames the stack will stay still, earned by combos and chains. */
    var stopFrames = 0
        private set
    val graceMax: Int = difficulty.graceFrames

    /** Frames left before the game ends, once the stack is against the top. */
    var grace = graceMax
        private set

    /**
     * Stage Clear: the clear line runs along the bottom edge of this row. It starts below the well
     * (negative) and comes up with the stack. [NO_LINE] in Infinite mode.
     */
    var lineRow = if (stage != null && stage.goal == Goal.LINE) -stage.lines else NO_LINE
        private set

    /** Which of the incoming tiles are surge tiles. */
    val incomingPower = BooleanArray(COLS)

    /** Blockers waiting to drop, and frames until the next lot may. */
    var pendingBlocks = 0
        private set
    private var blockWait = 0

    /** Frames until this game sends itself more blockers (Infinite and survival stages). */
    private var blockClock = BLOCK_FIRST

    /** The fever meter, 0..[FEVER_MAX], and the frames of fever left once it has filled. */
    var fever = 0
        private set
    var feverFrames = 0
        private set

    /** Chain steps made so far (a x3 chain is two of them). */
    var chainSteps = 0
        private set

    /** Blockers broken so far. */
    var blocksBroken = 0
        private set

    /** Tiles cleared of the kind a collecting stage asks for. */
    var collected = 0
        private set

    /** Times four or more tiles have gone at once. */
    var combosMade = 0
        private set

    /** A stage lost to its clock and not to the stack. */
    val outOfTime: Boolean get() = mode == GameMode.STAGE && timeLimit > 0 && phase == Phase.GAME_OVER && grace > 0

    /** Boss fights: rows still to be shoved up from below, and frames of hurry (a faster rise) left. */
    var shoveRows = 0
        private set
    var hurryFrames = 0
        private set

    fun frozenCount(): Int = grid.sumOf { row -> row.count { it.frozen } }

    fun blockCount(): Int {
        var n = 0
        for (r in 0 until ROWS) for (c in 0 until COLS) if (grid[r][c].kind == Tile.BLOCK) n++
        return n
    }

    /** More blockers on their way into this well (from an opponent, say). */
    fun receiveBlocks(n: Int) {
        if (n > 0 && phase != Phase.GAME_OVER) pendingBlocks = min(pendingBlocks + n, 36)
    }

    /** Versus: an attack first uses up blockers on their way here. Returns what is left of [n] to send on. */
    fun cancelBlocks(n: Int): Int {
        val used = min(n, pendingBlocks)
        pendingBlocks -= used
        return n - used
    }

    /** Whether this game sends itself blockers (see [dropBlocks]). Versus switches it off: the rival sends them. */
    var selfBlocks = true

    /** Versus: the rival's stack reached the top, so this game is won where it stands. */
    fun win() {
        if (phase != Phase.PLAYING) return
        phase = Phase.STAGE_CLEAR
        grabbedId = 0
        emit(EventType.STAGE_CLEAR)
    }

    /**
     * A second go after the stack has reached the top: the top half of the well is swept away and play carries on.
     * False if the game is not over.
     */
    fun revive(): Boolean {
        if (phase != Phase.GAME_OVER) return false
        for (r in ROWS / 2 until ROWS) for (c in 0 until COLS) grid[r][c].clear()
        for (r in 0 until ROWS / 2) for (c in 0 until COLS) {
            val t = grid[r][c]
            if (t.kind != 0 && !t.isResting) t.clear()
        }
        pendingBlocks = 0
        chain = 1
        stopFrames = 180
        grace = graceMax
        phase = Phase.PLAYING
        refreshFlags()
        return true
    }

    // ---------------------------------------------------------------- what a boss can do to this well

    /** The resting tiles a boss can get at: not blockers, and not the one in the player's hand. */
    private fun reachable(test: (Tile) -> Boolean = { true }): ArrayList<Tile> {
        val out = ArrayList<Tile>()
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val t = grid[r][c]
            if (t.isResting && !t.isBlock && t.id != grabbedId && test(t)) out += t
        }
        return out
    }

    private fun pick(from: ArrayList<Tile>, n: Int, act: (Tile) -> Unit): Int {
        var done = 0
        while (done < n && from.isNotEmpty()) {
            act(from.removeAt(rng.nextInt(from.size)))
            done++
        }
        return done
    }

    /** Freezes up to [n] tiles, never more than [MAX_FROZEN] at a time in all. Returns how many. */
    fun freezeTiles(n: Int): Int = pick(reachable { !it.frozen && !it.power }, min(n, MAX_FROZEN - frozenCount())) { it.frozen = true }

    /** Splashes ink over up to [n] tiles, which hides what they are for [frames]. Returns how many. */
    fun inkTiles(n: Int, frames: Int): Int = pick(reachable { it.ink == 0 }, n) { it.ink = frames }

    /** Pushes [rows] whole rows up from below, as soon as the board lets them. */
    fun shove(rows: Int) {
        shoveRows = min(shoveRows + rows, 4)
    }

    /** Makes the stack rise as if it were [HURRY_LEVELS] speed levels on, for [frames]. */
    fun hurry(frames: Int) {
        hurryFrames = max(hurryFrames, frames)
    }

    /**
     * Mixes up the tiles in the top [rows] rows of the stack: they trade kinds with each other, never so that
     * three come to lie in a line. Returns how many changed.
     */
    fun shuffleTop(rows: Int): Int {
        val height = stackHeight()
        val cells = ArrayList<Tile>()
        for (r in max(0, height - rows) until height) for (c in 0 until COLS) {
            val t = grid[r][c]
            if (t.isResting && !t.isBlock && !t.frozen && !t.power && t.id != grabbedId) cells += t
        }
        val before = IntArray(cells.size) { cells[it].kind }
        repeat(30) {
            for (i in cells.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                val k = cells[i].kind
                cells[i].kind = cells[j].kind
                cells[j].kind = k
            }
            if (!anyLine()) return cells.indices.count { cells[it].kind != before[it] }
        }
        for (i in cells.indices) cells[i].kind = before[i]
        return 0
    }

    /** Whether three resting tiles of a kind lie in a line anywhere. */
    private fun anyLine(): Boolean {
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val t = grid[r][c]
            if (!t.isMatchable) continue
            for (d in intArrayOf(0, 2)) { // up, and to the right
                val r2 = r + 2 * DR[d]
                val c2 = c + 2 * DC[d]
                if (r2 >= ROWS || c2 >= COLS) continue
                val a = grid[r + DR[d]][c + DC[d]]
                val b = grid[r2][c2]
                if (a.isMatchable && b.isMatchable && a.kind == t.kind && b.kind == t.kind) return true
            }
        }
        return false
    }

    private fun gain(points: Int) {
        score += if (feverFrames > 0) points * 2 else points
    }

    /** Set while the player holds the raise button. */
    var raiseHeld = false

    /** Whether the stack comes up by itself. Off for puzzles and lessons; tests switch it off too. */
    var autoRise = mode != GameMode.PUZZLE

    /** Puzzles: swaps still allowed. */
    var movesLeft = moveLimit
        private set

    /** Score Attack: frames left on the clock. */
    val timeLeft: Int get() = max(0, timeLimit - frames)

    /** How many tiles are on the board. */
    fun tileCount(): Int {
        var n = 0
        for (r in 0 until ROWS) for (c in 0 until COLS) if (grid[r][c].kind != 0) n++
        return n
    }

    /** Something is sliding, hanging, falling or popping: the board is not at rest. */
    var active = false
        private set

    /**
     * Something is hanging, falling or popping. While this is true the stack does not rise and the
     * countdown at the top does not run. Sliding alone does not count (see the class comment).
     */
    var settling = false
        private set

    /** A match is flashing or popping. */
    var clearing = false
        private set

    /** A tile is in the top row. */
    var topOccupied = false
        private set

    /** The tile under the player's finger, or 0. */
    var grabbedId = 0
        private set
    private var dragCol = 0
    private var manualRaise = false

    /** What happened, oldest first. The caller reads these and clears the list. */
    val events = ArrayList<GameEvent>()

    private val marks = Array(ROWS) { BooleanArray(COLS) }
    private val DR = intArrayOf(1, -1, 0, 0)
    private val DC = intArrayOf(0, 0, 1, -1)

    init {
        if (fixedRows != null) {
            setBoard(*fixedRows.toTypedArray())
            // nothing to get ready for: a puzzle waits for the player
            countdown = 0
            phase = Phase.PLAYING
        } else {
            fillStart(startRows)
        }
        refreshFlags()
    }

    // ---------------------------------------------------------------- reading the state

    /** How far the incoming row has risen, 0f until 1f. */
    val riseFraction: Float get() = riseOffset.toFloat() / ROW_UNITS

    /** How much of the grace period is left, 1f = all of it. */
    val graceFraction: Float get() = grace.toFloat() / graceMax

    val seconds: Int get() = frames / 60

    /** Number of rows up to and including the highest tile in column [col]. */
    fun columnHeight(col: Int): Int {
        for (r in ROWS - 1 downTo 0) if (grid[r][col].kind != 0) return r + 1
        return 0
    }

    fun stackHeight(): Int {
        var h = 0
        for (c in 0 until COLS) h = max(h, columnHeight(c))
        return h
    }

    /** Rows still to rise before the clear line comes into view (Stage Clear). */
    val linesToGo: Int get() = if (lineRow == NO_LINE) 0 else max(0, -lineRow)

    /** Where the tile with this id is, as `row * COLS + col`, or -1 if it is gone. */
    fun locate(id: Int): Int {
        if (id == 0) return -1
        for (r in 0 until ROWS) for (c in 0 until COLS) if (grid[r][c].id == id) return r * COLS + c
        return -1
    }

    // ---------------------------------------------------------------- the player's hand

    /** Take hold of the tile at [row], [col]. False if there is nothing there to hold. */
    fun grab(row: Int, col: Int): Boolean {
        if (phase != Phase.PLAYING || row !in 0 until ROWS || col !in 0 until COLS) return false
        val t = grid[row][col]
        if (t.kind == 0) return false
        if (t.state != TileState.NORMAL && t.state != TileState.LANDING && t.state != TileState.SWAPPING) return false
        if (t.isBlock || t.frozen) return false
        grabbedId = t.id
        dragCol = col
        return true
    }

    /** The finger is now over column [col]: the held tile follows it, a cell at a time. */
    fun dragTo(col: Int) {
        dragCol = col.coerceIn(0, COLS - 1)
    }

    fun release() {
        grabbedId = 0
    }

    /** Swap the cell at [row], [col] with the one to its right. False if the rules do not allow it right now. */
    fun trySwap(row: Int, col: Int): Boolean {
        if (phase != Phase.PLAYING || row !in 0 until ROWS || col !in 0 until COLS - 1) return false
        val a = grid[row][col]
        val b = grid[row][col + 1]
        if (a.kind == 0 && b.kind == 0) return false
        if (!canSwap(a) || !canSwap(b)) return false
        if (moveLimit > 0 && movesLeft == 0) return false
        // Nothing may be slid in right under a tile that is hanging: it has to fall first.
        // (Otherwise one tile shuffled between two columns could hold them both up for ever.)
        if (row + 1 < ROWS &&
            (grid[row + 1][col].state == TileState.HOVERING || grid[row + 1][col + 1].state == TileState.HOVERING)
        ) return false
        // Two tiles standing one on the other cannot both be slid into the same gap at once: the one
        // above has lost its footing and must be left to fall.
        if ((a.kind == 0 || b.kind == 0) && (gapSwapUnderWay(row + 1, col) || gapSwapUnderWay(row - 1, col))) return false
        grid[row][col] = b
        grid[row][col + 1] = a
        a.state = TileState.SWAPPING
        a.timer = SWAP_FRAMES
        a.swapDir = 1
        b.state = TileState.SWAPPING
        b.timer = SWAP_FRAMES
        b.swapDir = -1
        if (moveLimit > 0) movesLeft--
        active = true
        emit(EventType.SWAP, row, col)
        return true
    }

    /** True if the cells at [row], [col] and [col]+1 are a tile and a gap that are trading places right now. */
    private fun gapSwapUnderWay(row: Int, col: Int): Boolean {
        if (row !in 0 until ROWS) return false
        val p = grid[row][col]
        val q = grid[row][col + 1]
        return p.state == TileState.SWAPPING && q.state == TileState.SWAPPING && (p.kind == 0) != (q.kind == 0)
    }

    /** Tiles at rest and plain gaps can be swapped. Anything sliding, hanging, falling or popping cannot. */
    private fun canSwap(t: Tile): Boolean =
        (t.state == TileState.NORMAL || t.state == TileState.LANDING) && !t.isBlock && !t.frozen

    // ---------------------------------------------------------------- one frame

    /** One frame of play. */
    fun tick() {
        when (phase) {
            Phase.COUNTDOWN -> {
                countdown--
                if (countdown <= 0) {
                    phase = Phase.PLAYING
                    emit(EventType.GO)
                }
            }
            Phase.PLAYING -> step()
            Phase.GAME_OVER, Phase.STAGE_CLEAR, Phase.TIME_UP -> Unit
        }
    }

    private fun step() {
        frames++
        if (feverFrames > 0) feverFrames--
        if (hurryFrames > 0) hurryFrames--
        rise()
        if (phase != Phase.PLAYING) return
        dropBlocks()
        updateTiles()
        // Gravity before the player's hand: a tile that has just been slid over a gap is already
        // hanging by the time the drag is looked at, so it cannot be carried across.
        applyGravity()
        applyDrag()
        checkMatches()
        settleChains()
        refreshFlags()
        if (stopFrames > 0 && !clearing) stopFrames--
        checkStageClear()
        checkPuzzle()
        if (timeLimit > 0 && frames >= timeLimit && phase == Phase.PLAYING && mode == GameMode.STAGE) {
            // a rush stage lets what is already going off finish: it may be just enough
            if (!settling) endGame()
        } else if (timeLimit > 0 && frames >= timeLimit && phase == Phase.PLAYING) {
            phase = Phase.TIME_UP
            grabbedId = 0
            emit(EventType.TIME_UP)
        }
    }

    /** A puzzle is solved when the board is empty and still, and lost when the moves are gone and it is not. */
    private fun checkPuzzle() {
        if (mode != GameMode.PUZZLE || moveLimit == 0 || phase != Phase.PLAYING || active) return
        if (tileCount() == 0) {
            phase = Phase.STAGE_CLEAR
            grabbedId = 0
            emit(EventType.STAGE_CLEAR)
        } else if (movesLeft == 0) {
            endGame()
        }
    }

    // ---------------------------------------------------------------- rising

    private fun rise() {
        val canRise = !settling && !topOccupied
        if (shoveRows > 0) {
            // a boss is pushing: the stack goes up whatever pause the player has earned, but never right to the top
            if (stackHeight() >= DANGER_HEIGHT) {
                shoveRows = 0
            } else if (canRise) {
                val rows = rowsRisen
                advance(perFrame(SHOVE_FRAMES_PER_ROW), manual = false)
                if (rowsRisen != rows) shoveRows--
                return
            }
        }
        if (raiseHeld && canRise && raiseAllowed) manualRaise = true
        if (manualRaise && canRise) {
            // Raising by hand gives up whatever pause the player had earned.
            stopFrames = 0
            advance(perFrame(MANUAL_FRAMES_PER_ROW), manual = true)
        } else {
            // Let go while blocked: forget the rest of the row.
            if (manualRaise && !raiseHeld) manualRaise = false
            if (autoRise && !settling && stopFrames == 0 && feverFrames == 0) {
                if (topOccupied) {
                    grace--
                    if (grace <= 0) {
                        endGame()
                        return
                    }
                } else {
                    val pace = if (hurryFrames > 0) min(Speed.MAX_LEVEL, level + HURRY_LEVELS) else level
                    advance(perFrame(Speed.framesPerRow[pace]), manual = false)
                }
            }
        }
        if (!topOccupied) grace = graceMax
    }

    private fun perFrame(framesPerRow: Int): Int = (ROW_UNITS + framesPerRow - 1) / framesPerRow

    private fun advance(units: Int, manual: Boolean) {
        riseOffset += units
        if (riseOffset < ROW_UNITS) return
        riseOffset = if (manual) 0 else riseOffset - ROW_UNITS
        pushRow(manual)
        if (manual) {
            gain(Scoring.PER_RAISED_ROW)
            // A tap brings up exactly one row; holding carries on with the next.
            manualRaise = raiseHeld
        }
        topOccupied = isTopOccupied()
        if (topOccupied) riseOffset = 0
    }

    /** The incoming row becomes the bottom row and everything else moves up one. Only called when the top row is empty. */
    private fun pushRow(manual: Boolean) {
        val recycled = grid[ROWS - 1]
        for (r in ROWS - 1 downTo 1) grid[r] = grid[r - 1]
        grid[0] = recycled
        for (c in 0 until COLS) {
            val t = recycled[c]
            t.clear()
            t.kind = incoming[c]
            t.power = incomingPower[c]
            t.id = nextId++
        }
        generateIncoming()
        rowsRisen++
        emit(EventType.ROW, a = if (manual) 1 else 0)
        if (lineRow != NO_LINE) {
            lineRow++
            if (lineRow == 0) emit(EventType.LINE_SHOWN)
        }
    }

    // ---------------------------------------------------------------- tiles in motion

    /** Runs every tile's timer. Bottom row first, so a falling column moves down together. */
    private fun updateTiles() {
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                val t = grid[r][c]
                if (t.ink > 0) t.ink--
                when (t.state) {
                    TileState.NORMAL -> Unit
                    TileState.SWAPPING -> if (--t.timer <= 0) {
                        t.state = TileState.NORMAL
                        t.swapDir = 0
                    }
                    TileState.LANDING -> if (--t.timer <= 0) t.state = TileState.NORMAL
                    TileState.HOVERING -> if (--t.timer <= 0) drop(r, c, t, fromHover = true)
                    TileState.FALLING -> drop(r, c, t, fromHover = false)
                    TileState.MATCHED -> if (--t.timer <= 0) {
                        t.state = TileState.POPPING
                        t.timer = t.comboIndex * difficulty.popFrames
                    }
                    TileState.POPPING -> if (--t.timer <= 0) pop(r, c, t)
                    TileState.POPPED -> if (--t.timer <= 0) remove(r, c)
                }
            }
        }
    }

    /** A tile whose hover has run out, or one already falling: move down a cell, wait, or land. */
    private fun drop(r: Int, c: Int, t: Tile, fromHover: Boolean) {
        if (r == 0) {
            land(r, c, t)
            return
        }
        val below = grid[r - 1][c]
        when {
            below.kind == 0 -> {
                if (below.state == TileState.SWAPPING) {
                    // A tile is still sliding through the cell below: wait for it.
                    if (fromHover) t.timer = 1
                } else {
                    t.state = TileState.FALLING
                    t.timer = 0
                    grid[r][c] = below
                    grid[r - 1][c] = t
                }
            }
            // Came down onto something that is itself about to fall: fall with it.
            below.state == TileState.HOVERING -> {
                t.state = TileState.HOVERING
                t.timer = max(1, below.timer)
            }
            // The tile below is falling but held up this frame: stay right behind it.
            below.state == TileState.FALLING -> {
                t.state = TileState.FALLING
                t.timer = 0
            }
            else -> land(r, c, t)
        }
    }

    private fun land(r: Int, c: Int, t: Tile) {
        t.state = TileState.LANDING
        t.timer = LAND_FRAMES
        emit(EventType.LAND, r, c, kind = t.kind)
    }

    /**
     * Blockers come down in a row near the top once the board is quiet. This game also sends itself
     * some from time to time: in Infinite above Easy once the speed is up, and in survival stages.
     */
    private fun dropBlocks() {
        val rain = stage?.rain ?: 0
        val selfSends = selfBlocks && ((mode == GameMode.INFINITE && difficulty != Difficulty.EASY && level >= 6) || stage?.goal == Goal.SURVIVE || rain > 0)
        if (selfSends && --blockClock <= 0) {
            blockClock = if (rain > 0) RAIN_EVERY else max(420, 960 - level * 12)
            pendingBlocks = min(pendingBlocks + (if (rain > 0) rain else 3 + level / 12), 36)
        }
        if (blockWait > 0) blockWait--
        if (pendingBlocks == 0 || blockWait > 0 || settling) return
        val row = ROWS - 2
        val width = min(pendingBlocks, COLS)
        val start = rng.nextInt(COLS - width + 1)
        var placed = 0
        for (c in start until start + width) {
            if (grid[row][c].kind != 0 || grid[row + 1][c].kind != 0 || grid[row][c].state != TileState.NORMAL) continue
            val t = grid[row][c]
            t.clear()
            t.kind = Tile.BLOCK
            t.id = nextId++
            t.state = TileState.FALLING
            placed++
        }
        // no room at the top: whatever could not come down is let off
        pendingBlocks -= if (placed == 0) width else placed
        blockWait = 90
        if (placed > 0) emit(EventType.BLOCKS, a = placed)
    }

    private fun pop(r: Int, c: Int, t: Tile) {
        gain(Scoring.PER_TILE)
        if (t.isBlock) {
            // A blocker does not vanish: it turns into an ordinary tile, which hangs until the rest of
            // the group has gone and then settles with the chain mark on it.
            // Whatever comes out is pure chance, so it quite often lines up with its neighbours:
            // breaking blockers is how the long chains start.
            t.kind = 1 + rng.nextInt(kinds)
            t.state = TileState.HOVERING
            t.timer = (t.comboSize - t.comboIndex) * difficulty.popFrames + difficulty.hoverFrames
            t.chaining = true
            blocksBroken++
            emit(EventType.BREAK, r, c, t.comboIndex, t.chainIndex, t.kind)
            return
        }
        emit(EventType.POP, r, c, t.comboIndex, t.chainIndex, t.kind)
        if (t.comboIndex >= t.comboSize) {
            // The last of its group: it and all the others (whose waits end this same frame) now disappear.
            remove(r, c)
        } else {
            t.state = TileState.POPPED
            t.timer = (t.comboSize - t.comboIndex) * difficulty.popFrames
        }
    }

    private fun remove(r: Int, c: Int) {
        if (stage != null && grid[r][c].kind == stage.collect) collected++
        grid[r][c].clear()
        tilesCleared++
        if ((mode == GameMode.INFINITE || mode == GameMode.TIMED) && level < Speed.MAX_LEVEL) {
            levelProgress++
            if (levelProgress >= Speed.tilesToNextLevel(level)) {
                levelProgress = 0
                level++
                emit(EventType.LEVEL_UP, a = level)
            }
        }
        // Whatever was resting on this tile now hangs for a moment and then falls.
        // Those tiles are marked: if one completes a match when it lands, that is a chain.
        var rr = r + 1
        // One extra frame, because each tile's own timer still runs later in this same pass.
        var hover = difficulty.hoverFrames + 1
        while (rr < ROWS) {
            val u = grid[rr][c]
            if (u.kind == 0) break
            when (u.state) {
                TileState.NORMAL, TileState.LANDING -> {
                    u.state = TileState.HOVERING
                    u.timer = hover
                    u.chaining = true
                }
                // A tile the player is still sliding into place finishes its slide and gets no mark:
                // it was not resting here. What rests on it hangs that much longer, so it all drops together.
                TileState.SWAPPING -> hover += u.timer - 1
                TileState.HOVERING -> u.chaining = true
                else -> break
            }
            rr++
        }
    }

    // ---------------------------------------------------------------- the player's swaps

    private fun applyDrag() {
        if (grabbedId == 0) return
        val at = locate(grabbedId)
        if (at < 0) {
            grabbedId = 0
            return
        }
        val r = at / COLS
        val c = at % COLS
        when (grid[r][c].state) {
            TileState.SWAPPING -> Unit // one cell at a time: wait for the slide to finish
            TileState.NORMAL, TileState.LANDING -> {
                if (dragCol > c) trySwap(r, c) else if (dragCol < c) trySwap(r, c - 1)
            }
            // It dropped out of the player's hand, or got matched.
            else -> grabbedId = 0
        }
    }

    // ---------------------------------------------------------------- gravity

    /** Any resting tile with nothing solid under it starts to hang. */
    private fun applyGravity() {
        for (c in 0 until COLS) {
            for (r in 1 until ROWS) {
                val t = grid[r][c]
                if (!t.isResting) continue
                val below = grid[r - 1][c]
                when {
                    below.kind == 0 -> {
                        // If a tile is mid-slide through the cell below, wait until the slide is over.
                        if (below.state != TileState.SWAPPING) {
                            t.state = TileState.HOVERING
                            t.timer = difficulty.hoverFrames
                        }
                    }
                    below.state == TileState.HOVERING -> {
                        t.state = TileState.HOVERING
                        t.timer = max(1, below.timer)
                    }
                    below.state == TileState.FALLING -> {
                        t.state = TileState.HOVERING
                        t.timer = difficulty.hoverFrames
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- matches, combos, chains

    private fun checkMatches() {
        for (r in 0 until ROWS) marks[r].fill(false)
        for (r in 0 until ROWS) {
            var c = 0
            while (c < COLS) {
                val t = grid[r][c]
                if (!t.isMatchable) {
                    c++
                    continue
                }
                var end = c + 1
                while (end < COLS && grid[r][end].isMatchable && grid[r][end].kind == t.kind) end++
                if (end - c >= 3) for (i in c until end) marks[r][i] = true
                c = end
            }
        }
        for (c in 0 until COLS) {
            var r = 0
            while (r < ROWS) {
                val t = grid[r][c]
                if (!t.isMatchable) {
                    r++
                    continue
                }
                var end = r + 1
                while (end < ROWS && grid[end][c].isMatchable && grid[end][c].kind == t.kind) end++
                if (end - r >= 3) for (i in r until end) marks[i][c] = true
                r = end
            }
        }

        var count = 0
        var isChain = false
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            if (marks[r][c]) {
                count++
                if (grid[r][c].chaining) isChain = true
            }
        }
        if (count == 0) return

        // A surge tile takes its whole row with it (and so does any surge tile caught up in that).
        var spread = true
        while (spread) {
            spread = false
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                val t = grid[r][c]
                if (!marks[r][c] || !t.power) continue
                t.power = false
                emit(EventType.POWER, r, c, kind = t.kind)
                for (cc in 0 until COLS) {
                    if (!marks[r][cc] && grid[r][cc].isResting) {
                        marks[r][cc] = true
                        if (!grid[r][cc].isBlock) count++
                        spread = true
                    }
                }
            }
        }
        // Blockers touching the match, and blockers touching those, break with it.
        // Frozen tiles touching it are set free.
        var blocks = 0
        var grew = true
        while (grew) {
            grew = false
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                if (!marks[r][c]) continue
                for (d in 0 until 4) {
                    val rr = r + DR[d]
                    val cc = c + DC[d]
                    if (rr !in 0 until ROWS || cc !in 0 until COLS) continue
                    val n = grid[rr][cc]
                    if (!grid[r][c].isBlock) n.frozen = false
                    if (!marks[rr][cc] && n.isBlock && n.isResting) {
                        marks[rr][cc] = true
                        grew = true
                    }
                }
            }
        }
        for (r in 0 until ROWS) for (c in 0 until COLS) if (marks[r][c] && grid[r][c].isBlock) blocks++
        val group = count + blocks

        if (isChain) {
            chain++
            chainSteps++
        }
        val step = if (isChain) chain else 1
        var index = 0
        var firstRow = 0
        var firstCol = 0
        // Pop order: the tiles first, top row first and left to right; then the blockers the same way.
        for (pass in 0..1) for (r in ROWS - 1 downTo 0) for (c in 0 until COLS) {
            if (!marks[r][c]) continue
            val t = grid[r][c]
            if (t.isBlock != (pass == 1)) continue
            index++
            if (index == 1) {
                firstRow = r
                firstCol = c
            }
            t.state = TileState.MATCHED
            t.timer = difficulty.flashFrames + difficulty.faceFrames
            t.comboIndex = index
            t.comboSize = group
            t.chainIndex = step
            t.frozen = false
            t.ink = 0
            // A chain stays alive for as long as any tile carries this mark.
            t.chaining = isChain
        }
        gain(Scoring.comboBonus(count))
        if (isChain) gain(Scoring.chainBonus(chain))
        if (count >= 4) combosMade++
        maxCombo = max(maxCombo, count)
        maxChain = max(maxChain, chain)
        if (count >= 4 || isChain) stopFrames = max(stopFrames, stopFor(count, step))
        // Chains and combos fill the fever meter; when it is full the stack holds still and scores double.
        if (mode != GameMode.PUZZLE && feverFrames == 0) {
            fever += (if (isChain) 12 + 10 * min(step, 6) else 0) + (if (count >= 4) 6 * min(count - 3, 6) else 0)
            if (fever >= FEVER_MAX) {
                fever = 0
                feverFrames = FEVER_FRAMES
                emit(EventType.FEVER)
            }
        }
        emit(EventType.MATCH, firstRow, firstCol, count, step)
    }

    /** How long the stack holds still after a combo of [combo] tiles at chain step [step]. */
    private fun stopFor(combo: Int, step: Int): Int {
        var f = 0
        if (combo >= 4) f = 60 + 15 * min(combo - 3, 12)
        if (step >= 2) f = max(f, 90 + 45 * min(step - 1, 8))
        f = f * difficulty.stopPercent / 100
        // A longer breather when the stack is close to the top.
        if (stackHeight() >= DANGER_HEIGHT) f *= 2
        return f
    }

    /**
     * A marked tile that has come to rest without matching loses its mark, unless the cell right under it
     * is still mid-slide (it may be about to drop again, or a match may be about to complete beneath it).
     * When no marked tile is left anywhere, the chain is over.
     */
    private fun settleChains() {
        var any = false
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val t = grid[r][c]
            if (!t.chaining) continue
            if (t.isResting && (r == 0 || grid[r - 1][c].state != TileState.SWAPPING)) {
                t.chaining = false
            } else {
                any = true
            }
        }
        if (!any && chain > 1) {
            emit(EventType.CHAIN_END, a = chain)
            chain = 1
        }
    }

    // ---------------------------------------------------------------- end of frame

    private fun refreshFlags() {
        var act = false
        var set = false
        var clr = false
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            when (grid[r][c].state) {
                TileState.SWAPPING -> act = true
                TileState.HOVERING, TileState.FALLING -> {
                    act = true
                    set = true
                }
                TileState.MATCHED, TileState.POPPING, TileState.POPPED -> {
                    act = true
                    set = true
                    clr = true
                }
                TileState.NORMAL, TileState.LANDING -> Unit
            }
        }
        active = act
        settling = set
        clearing = clr
        topOccupied = isTopOccupied()
    }

    private fun isTopOccupied(): Boolean {
        for (c in 0 until COLS) if (grid[ROWS - 1][c].kind != 0) return true
        return false
    }

    private fun checkStageClear() {
        val def = stage ?: return
        if (mode != GameMode.STAGE || phase != Phase.PLAYING) return
        // Let anything still hanging, falling or popping finish first, so the board is not
        // frozen mid-pop. Nothing can come back above the line meanwhile: the stack does not rise.
        if (settling) return
        when (def.goal) {
            Goal.LINE -> {
                if (lineRow < 0) return
                for (r in lineRow until ROWS) for (c in 0 until COLS) if (grid[r][c].kind != 0) return
            }
            Goal.BREAK -> if (blockCount() > 0 || pendingBlocks > 0) return
            Goal.CHAINS -> if (chainSteps < def.target || chain > 1) return
            Goal.SURVIVE -> if (frames < def.target) return
            Goal.COLLECT -> if (collected < def.target) return
            Goal.THAW -> if (frozenCount() > 0) return
            Goal.COMBOS -> if (combosMade < def.target) return
            Goal.RUSH -> if (tilesCleared < def.target) return
        }
        phase = Phase.STAGE_CLEAR
        grabbedId = 0
        emit(EventType.STAGE_CLEAR)
    }

    private fun endGame() {
        phase = Phase.GAME_OVER
        grabbedId = 0
        emit(EventType.GAME_OVER)
    }

    private fun emit(type: EventType, row: Int = 0, col: Int = 0, a: Int = 0, b: Int = 0, kind: Int = 0) {
        events.add(GameEvent(type, row, col, a, b, kind))
    }

    // ---------------------------------------------------------------- setting up

    /** The opening stack: uneven columns with no two equal tiles touching, so nothing matches by itself. */
    private fun fillStart(startRows: Int) {
        val lean = outline(stage?.shape ?: Shape.LEVEL)
        val heights = IntArray(COLS) { (startRows - 1 + rng.nextInt(3) + lean[it]).coerceIn(1, ROWS - 4) }
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            if (r >= heights[c]) continue
            val left = if (c > 0) grid[r][c - 1].kind else 0
            val below = if (r > 0) grid[r - 1][c].kind else 0
            val t = grid[r][c]
            t.kind = pickKind(left, below)
            t.id = nextId++
        }
        // what the stage adds to its opening stack: blockers to break, or tiles frozen in place
        val def = stage
        if (def != null) {
            var blocks = if (def.goal == Goal.BREAK) def.target else 0
            var ice = def.frozen + (if (def.goal == Goal.THAW) def.target else 0)
            var tries = 0
            while ((blocks > 0 || ice > 0) && tries++ < 2000) {
                val c = rng.nextInt(COLS)
                val r = rng.nextInt(max(1, heights[c]))
                val t = grid[r][c]
                if (t.kind == 0 || t.isBlock || t.frozen) continue
                if (blocks > 0) {
                    // never the top of a column: a blocker needs a tile that can be matched beside it
                    if (r == heights[c] - 1) continue
                    t.kind = Tile.BLOCK
                    blocks--
                } else {
                    t.frozen = true
                    ice--
                }
            }
        }
        generateIncoming()
    }

    /** How much taller or shorter than usual each column of the opening stack is. */
    private fun outline(shape: Shape): IntArray = when (shape) {
        Shape.LEVEL -> intArrayOf(0, 0, 0, 0, 0, 0)
        Shape.VALLEY -> intArrayOf(2, 0, -3, -3, 0, 2)
        Shape.HILL -> intArrayOf(-3, 0, 2, 2, 0, -3)
        Shape.STEPS -> if (seed and 1L == 0L) intArrayOf(-3, -2, -1, 0, 1, 2) else intArrayOf(2, 1, 0, -1, -2, -3)
        Shape.TOWERS -> intArrayOf(-3, 2, -3, 2, -3, 2)
    }

    /** The next row: no tile equal to its left neighbour or to the tile that will sit right above it. */
    private fun generateIncoming() {
        for (c in 0 until COLS) {
            val left = if (c > 0) incoming[c - 1] else 0
            incoming[c] = pickKind(left, grid[0][c].kind)
            // now and then a surge tile, once things have got going
            incomingPower[c] = mode != GameMode.PUZZLE && rowsRisen >= 3 && rng.nextInt(45) == 0
        }
    }

    private fun pickKind(notA: Int, notB: Int): Int {
        while (true) {
            val k = 1 + rng.nextInt(kinds)
            if (k != notA && k != notB) return k
        }
    }

    // ---------------------------------------------------------------- saving a game in progress

    /**
     * Everything needed to carry this game on later, as one line of text.
     * (Not for puzzles and lessons, which are quicker to start again.)
     */
    fun save(): String {
        val out = ArrayList<Any>()
        out += SAVE_VERSION
        out += mode.ordinal; out += difficulty.ordinal; out += kinds; out += (stage?.number ?: 0); out += seed; out += timeLimit
        out += rng.state; out += nextId
        out += phase.ordinal; out += countdown; out += frames; out += riseOffset; out += level; out += levelProgress
        out += score; out += chain; out += maxChain; out += maxCombo; out += tilesCleared; out += rowsRisen
        out += stopFrames; out += grace; out += lineRow; out += (if (manualRaise) 1 else 0)
        out += pendingBlocks; out += blockWait; out += blockClock; out += fever; out += feverFrames; out += chainSteps; out += blocksBroken
        for (c in 0 until COLS) out += (if (incomingPower[c]) 1 else 0)
        for (c in 0 until COLS) out += incoming[c]
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val t = grid[r][c]
            out += t.id; out += t.kind; out += t.state.ordinal; out += t.timer; out += (if (t.chaining) 1 else 0)
            out += t.comboIndex; out += t.comboSize; out += t.chainIndex; out += t.swapDir
            out += (if (t.power) 1 else 0); out += (if (t.frozen) 1 else 0)
        }
        out += collected; out += combosMade
        return out.joinToString(",")
    }

    private fun load(v: Iterator<String>, version: Int) {
        fun int() = v.next().toInt()
        rng.state = v.next().toLong()
        nextId = int()
        phase = Phase.entries[int()]; countdown = int(); frames = int(); riseOffset = int(); level = int(); levelProgress = int()
        score = int(); chain = int(); maxChain = int(); maxCombo = int(); tilesCleared = int(); rowsRisen = int()
        stopFrames = int(); grace = int(); lineRow = int(); manualRaise = int() == 1
        pendingBlocks = int(); blockWait = int(); blockClock = int(); fever = int(); feverFrames = int(); chainSteps = int(); blocksBroken = int()
        for (c in 0 until COLS) incomingPower[c] = int() == 1
        for (c in 0 until COLS) incoming[c] = int()
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val t = grid[r][c]
            t.id = int(); t.kind = int(); t.state = TileState.entries[int()]; t.timer = int(); t.chaining = int() == 1
            t.comboIndex = int(); t.comboSize = int(); t.chainIndex = int(); t.swapDir = int()
            t.power = int() == 1; t.frozen = int() == 1
        }
        if (version >= 3) {
            collected = int(); combosMade = int()
        }
        grabbedId = 0
        raiseHeld = false
        events.clear()
        refreshFlags()
    }

    // ---------------------------------------------------------------- for tests and the how-to-play pictures

    /** Ends the countdown at once. */
    fun skipCountdown() {
        if (phase == Phase.COUNTDOWN) {
            countdown = 0
            phase = Phase.PLAYING
        }
    }

    /**
     * Replaces the board. Rows are given top first; each character is a tile kind `1`..`6`, `.` for a gap,
     * `B` for a blocker, `a`..`f` for a frozen tile of kind 1..6, or `p`..`u` for a surge tile of kind 1..6.
     * Rows not given are left empty.
     */
    fun setBoard(vararg rows: String) {
        for (r in 0 until ROWS) for (c in 0 until COLS) grid[r][c].clear()
        for ((i, line) in rows.withIndex()) {
            val r = rows.size - 1 - i
            require(r < ROWS && line.length == COLS) { "bad row \"$line\"" }
            for (c in 0 until COLS) {
                val ch = line[c]
                if (ch == '.') continue
                val t = grid[r][c]
                t.kind = Tile.kindOf(ch)
                require(t.kind in 1..Tile.BLOCK) { "bad tile '$ch'" }
                t.frozen = ch in 'a'..'f'
                t.power = ch in 'p'..'u'
                t.id = nextId++
            }
        }
        chain = 1
        stopFrames = 0
        grabbedId = 0
        riseOffset = 0
        manualRaise = false
        grace = graceMax
        generateIncoming()
        refreshFlags()
    }

    /** The board as text, top row first, in the same form [setBoard] takes. */
    fun boardString(): String {
        val sb = StringBuilder()
        for (r in ROWS - 1 downTo 0) {
            for (c in 0 until COLS) {
                val k = grid[r][c].kind
                sb.append(if (k == 0) '.' else if (k == Tile.BLOCK) 'B' else '0' + k)
            }
            if (r > 0) sb.append('\n')
        }
        return sb.toString()
    }
}
