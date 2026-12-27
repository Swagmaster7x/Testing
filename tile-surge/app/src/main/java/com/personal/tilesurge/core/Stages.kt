package com.personal.tilesurge.core

import kotlin.math.min

/** What a stage asks for. */
enum class Goal {
    /** Bring the clear line up and clear everything above it. */
    LINE,

    /** Break every blocker on the board. */
    BREAK,

    /** Make a number of chain steps. */
    CHAINS,

    /** Last for a number of seconds while blockers rain down. */
    SURVIVE,

    /** Clear a number of tiles of one kind. */
    COLLECT,

    /** Set every frozen tile free. */
    THAW,

    /** Clear four or more tiles at once, a number of times. */
    COMBOS,

    /** Clear a number of tiles before the clock runs out. */
    RUSH,
}

/** The outline of a stage's opening stack. */
enum class Shape { LEVEL, VALLEY, HILL, STEPS, TOWERS }

/** One Stage Clear stage. */
class StageDef(
    val number: Int,
    val kinds: Int,
    val speedLevel: Int,
    /** LINE: rows the stack rises before the clear line comes into view. */
    val lines: Int,
    val startRows: Int,
    val timing: Difficulty,
    val goal: Goal = Goal.LINE,
    /**
     * BREAK: blockers to start with. CHAINS: chain steps to make. SURVIVE: frames to last. COLLECT and RUSH: tiles
     * to clear. THAW: tiles that start frozen. COMBOS: how many to make.
     */
    val target: Int = 0,
    /** Tiles of the opening stack that start frozen, on top of a THAW stage's own. */
    val frozen: Int = 0,
    /** COLLECT: which tile. */
    val collect: Int = 0,
    /** RUSH: frames allowed. 0 = no clock. */
    val timeLimit: Int = 0,
    val shape: Shape = Shape.LEVEL,
    /** Blockers that drop in from time to time; 0 = none. (Survival stages have their own.) */
    val rain: Int = 0,
) {
    /** Roughly how many tiles have to go in a line stage: the opening stack and every row down to the line. */
    private val work: Int get() = 6 * (startRows + lines)

    /** Clear the stage within this many frames for three stars (for a line stage, a brisk tile and a half a second). */
    val threeStarFrames: Int
        get() = when (goal) {
            Goal.LINE -> work * 40
            Goal.BREAK -> 1500 + target * 150
            Goal.CHAINS -> 900 + target * 600
            Goal.SURVIVE -> target
            Goal.COLLECT -> 600 + target * 130
            Goal.THAW -> 900 + target * 150
            Goal.COMBOS -> 900 + target * 480
            Goal.RUSH -> timeLimit * 7 / 10
        }

    /** Within this many for two. */
    val twoStarFrames: Int
        get() = when (goal) {
            Goal.LINE -> work * 67
            Goal.SURVIVE -> target
            Goal.RUSH -> timeLimit * 17 / 20
            else -> threeStarFrames * 5 / 3
        }

    /** Stars for clearing the stage in [frames]; 0 if it has not been cleared. */
    fun stars(frames: Int): Int = when {
        frames <= 0 -> 0
        frames <= threeStarFrames -> 3
        frames <= twoStarFrames -> 2
        else -> 1
    }
}

/** A run of stages with a look of its own and a boss at the end. */
class World(val number: Int, val name: String, val first: Int, val last: Int, internal val goals: List<Goal>) {
    val size: Int get() = last - first + 1
}

object Stages {
    /** The stages of the first two worlds, which came first and never change: players have times on them. */
    private const val EARLY = 40

    /** The goals quick enough to be played with blockers dropping in. */
    private val RAINY = setOf(Goal.LINE, Goal.BREAK, Goal.COLLECT, Goal.COMBOS, Goal.RUSH)

    val worlds: List<World> = buildList {
        add(World(1, "Clover Hills", 1, 20, emptyList()))
        add(World(2, "Rooftop Row", 21, EARLY, emptyList()))
        // Each later world is 25 stages: its five goals, five times over, harder every time round.
        fun world(name: String, vararg goals: Goal) {
            val first = last().last + 1
            add(World(size + 1, name, first, first + 24, goals.toList()))
        }
        world("Patio del Sol", Goal.LINE, Goal.COLLECT, Goal.BREAK, Goal.COLLECT, Goal.CHAINS)
        world("Frostfall", Goal.LINE, Goal.THAW, Goal.SURVIVE, Goal.THAW, Goal.COLLECT)
        world("Honey Meadow", Goal.COLLECT, Goal.COMBOS, Goal.LINE, Goal.COMBOS, Goal.BREAK)
        world("The Ironworks", Goal.BREAK, Goal.RUSH, Goal.LINE, Goal.RUSH, Goal.BREAK)
        world("Coral Deep", Goal.COLLECT, Goal.LINE, Goal.CHAINS, Goal.THAW, Goal.COMBOS)
        world("Dune Sea", Goal.RUSH, Goal.LINE, Goal.BREAK, Goal.COLLECT, Goal.SURVIVE)
        world("Lantern Woods", Goal.LINE, Goal.CHAINS, Goal.THAW, Goal.RUSH, Goal.COLLECT)
        world("Crystal Cavern", Goal.THAW, Goal.BREAK, Goal.LINE, Goal.COMBOS, Goal.CHAINS)
        world("Stormwatch", Goal.RUSH, Goal.LINE, Goal.SURVIVE, Goal.BREAK, Goal.COMBOS)
        world("Starfall", Goal.COLLECT, Goal.THAW, Goal.RUSH, Goal.CHAINS, Goal.LINE)
    }

    val COUNT: Int = worlds.last().last

    /** The world stage [number] is in. */
    fun worldOf(number: Int): World = worlds.first { number.coerceIn(1, COUNT) <= it.last }

    /** Stage [number] (1..[COUNT]). */
    fun get(number: Int): StageDef {
        val n = number.coerceIn(1, COUNT)
        return if (n <= EARLY) early(n) else late(n)
    }

    /**
     * The first two worlds. Later stages are faster and longer, and from 21 on there is a sixth tile.
     * Most are line stages; every fifth-and-third is a blocker stage, every fifth a chain stage, and
     * 7, 17, 27 and 37 are survival stages. Line stages from 14 on start with some tiles frozen.
     */
    private fun early(n: Int): StageDef {
        val goal = when {
            n % 10 == 7 -> Goal.SURVIVE
            n % 5 == 3 -> Goal.BREAK
            n % 5 == 0 -> Goal.CHAINS
            else -> Goal.LINE
        }
        return StageDef(
            number = n,
            kinds = if (n <= 20) 5 else 6,
            speedLevel = min(26, 1 + ((n - 1) * 4) / 5),
            lines = min(27, 6 + ((n - 1) * 3) / 4),
            startRows = when {
                n <= 10 -> 5
                n <= 20 -> 6
                else -> 7
            },
            timing = when {
                n <= 12 -> Difficulty.EASY
                n <= 26 -> Difficulty.NORMAL
                else -> Difficulty.HARD
            },
            goal = goal,
            target = when (goal) {
                Goal.LINE -> 0
                Goal.BREAK -> min(18, 6 + n / 3)
                Goal.CHAINS -> min(6, 2 + n / 10)
                else -> (60 + n) * 60
            },
            frozen = if (goal == Goal.LINE && n >= 14) min(8, (n - 8) / 3) else 0,
        )
    }

    /**
     * The other ten worlds. Difficulty goes up in a saw-tooth: each world opens gentler than the last one
     * ended, climbs through its 25 stages, and starts and ends a little harder than the world before it.
     */
    private fun late(n: Int): StageDef {
        val world = worldOf(n)
        val w = world.number - 3 // 0..9
        val at = n - world.first // 0..24
        val lap = at / 5 // 0..4: how often this world's five goals have come round
        val goal = world.goals[at % 5]
        // the goals that are about lasting, not about speed, stop a little short of the top speed
        val speed = min(if (goal == Goal.SURVIVE || goal == Goal.THAW) 24 else 28, 8 + w + at / 2)
        val hard = at >= 15 || (w >= 3 && at >= 8) || w >= 7
        val kinds = if (at < 10 && w < 5) 5 else 6
        val quota = 40 + 4 * w + 8 * lap // RUSH: tiles
        return StageDef(
            number = n,
            kinds = kinds,
            speedLevel = speed,
            lines = min(27, 9 + w + 2 * lap),
            startRows = if (lap >= 3 || goal == Goal.THAW) 7 else 6,
            timing = if (hard) Difficulty.HARD else Difficulty.NORMAL,
            goal = goal,
            target = when (goal) {
                Goal.LINE -> 0
                Goal.BREAK -> min(20, 9 + w / 2 + 2 * lap)
                Goal.CHAINS -> min(8, 3 + w / 3 + lap)
                Goal.SURVIVE -> (70 + 2 * w + 6 * lap) * 60
                Goal.COLLECT -> 14 + w + 3 * lap
                Goal.THAW -> 8 + w / 3 + 3 * lap / 2
                Goal.COMBOS -> min(8, 3 + w / 3 + lap)
                Goal.RUSH -> quota
            },
            frozen = if (goal == Goal.LINE || goal == Goal.COLLECT) min(8, lap + w / 3) else 0,
            collect = if (goal == Goal.COLLECT) 1 + (n * 7 + w) % kinds else 0,
            timeLimit = if (goal == Goal.RUSH) quota * (57 - 3 * lap) else 0,
            // the first time round a goal is met on a plain board; after that the stack takes shapes
            shape = if (lap == 0) Shape.LEVEL else Shape.entries[(n + lap) % Shape.entries.size],
            rain = if (w >= 2 && lap >= 1 && (at * 3 + w) % 7 == 0 && goal in RAINY) 3 + lap / 3 else 0,
        )
    }
}
