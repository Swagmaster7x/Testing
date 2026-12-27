package com.personal.tilesurge.core

import kotlin.math.max
import kotlin.math.min

/** The things a boss can do to the player's well. */
enum class Attack(val label: String) {
    /** Drops blockers in. */
    BLOCKS("BLOCKERS"),

    /** Freezes some tiles. */
    FREEZE("FREEZE"),

    /** Shoves whole rows up from below. */
    SHOVE("SHOVE"),

    /** Mixes up the top rows. */
    SHUFFLE("SHUFFLE"),

    /** Hides some tiles under ink for a while. */
    INK("INK"),

    /** Makes the stack rise faster for a while. */
    HURRY("HURRY"),

    /** Puts up a shield that only chains and combos get through. */
    SHIELD("SHIELD"),
}

/**
 * One world's boss.
 * @param health how much it takes to beat it (a plain match of three is 3)
 * @param charge frames between its attacks
 * @param power how hard the attacks hit, 1..6
 * @param attacks what it does, over and over in this order
 */
class BossDef(
    val world: Int,
    val name: String,
    val health: Int,
    val charge: Int,
    val power: Int,
    val kinds: Int,
    val speedLevel: Int,
    val timing: Difficulty,
    val attacks: List<Attack>,
)

object Bosses {
    val all: List<BossDef> = listOf(
        BossDef(1, "Old Stumpy", 170, 720, 1, 5, 8, Difficulty.EASY, listOf(Attack.BLOCKS)),
        BossDef(2, "Sootsworth", 210, 690, 2, 5, 12, Difficulty.NORMAL, listOf(Attack.BLOCKS, Attack.INK)),
        BossDef(3, "Don Baldosa", 240, 660, 2, 5, 14, Difficulty.NORMAL, listOf(Attack.SHOVE, Attack.BLOCKS)),
        BossDef(4, "Brumble", 270, 630, 3, 5, 16, Difficulty.NORMAL, listOf(Attack.FREEZE, Attack.BLOCKS, Attack.FREEZE)),
        BossDef(5, "Bumblethud", 300, 600, 3, 5, 18, Difficulty.NORMAL, listOf(Attack.SHUFFLE, Attack.SHOVE)),
        BossDef(6, "Boilerplate", 320, 580, 4, 6, 18, Difficulty.NORMAL, listOf(Attack.BLOCKS, Attack.HURRY)),
        BossDef(7, "Captain Blot", 345, 560, 4, 6, 19, Difficulty.NORMAL, listOf(Attack.INK, Attack.SHOVE, Attack.INK, Attack.BLOCKS)),
        BossDef(8, "Scarabash", 370, 540, 4, 6, 20, Difficulty.NORMAL, listOf(Attack.SHIELD, Attack.SHOVE, Attack.BLOCKS)),
        BossDef(9, "Hootenanny", 400, 520, 5, 6, 21, Difficulty.NORMAL, listOf(Attack.INK, Attack.SHUFFLE, Attack.HURRY)),
        BossDef(10, "Big Facet", 420, 500, 5, 6, 21, Difficulty.HARD, listOf(Attack.SHIELD, Attack.FREEZE, Attack.BLOCKS)),
        BossDef(11, "Thunderhead", 450, 480, 5, 6, 23, Difficulty.HARD, listOf(Attack.HURRY, Attack.SHUFFLE, Attack.BLOCKS, Attack.SHOVE)),
        BossDef(12, "The Eclipse", 540, 460, 6, 6, 24, Difficulty.HARD,
            listOf(Attack.INK, Attack.SHOVE, Attack.SHIELD, Attack.FREEZE, Attack.HURRY, Attack.BLOCKS)),
    )

    fun get(world: Int): BossDef = all[world.coerceIn(1, all.size) - 1]
}

enum class BossEventType {
    /** The player hurt it. a = how much. */
    HIT,

    /** A plain match bounced off its shield. */
    BLOCKED,

    /** A chain or a combo knocked its next attack back. */
    STAGGER,

    /** It did [BossEvent.attack]. */
    ATTACK,

    /** It has lost most of its health, and attacks faster from here on. */
    RAGE,

    /** Its health is gone. */
    DOWN,
}

class BossEvent(val type: BossEventType, val a: Int = 0, val attack: Attack? = null)

/**
 * A boss fight. Everything the player clears in [game] is a blow, and bigger clears and chains hit a good deal
 * harder. Meanwhile the boss charges up, and each time its charge is full it does something to the well. Chains
 * and combos also knock the charge back, so playing well holds it off.
 *
 * Call [tick] straight after `game.tick()`, before `game.events` is cleared.
 * @param tired knocks off a share of its health (0..40 per cent): it wears down a little with every try
 */
class BossFight(val game: Game, val def: BossDef, tired: Int = 0) {
    val maxHealth = def.health
    var health = def.health * (100 - tired.coerceIn(0, 40)) / 100
        private set

    /** Frames of charge so far towards the next attack, out of [chargeNeeded]. */
    var charge = 0
        private set
    val chargeNeeded: Int get() = if (raging) def.charge * 7 / 10 else def.charge
    var raging = false
        private set

    /** Frames of shield left. */
    var shield = 0
        private set
    private var turn = 0

    /** What it is winding up to do. */
    val next: Attack get() = def.attacks[turn % def.attacks.size]
    val isDown: Boolean get() = health <= 0

    /** What happened, oldest first. The caller reads these and clears the list. */
    val events = ArrayList<BossEvent>()

    fun tick() {
        if (game.phase != Phase.PLAYING) return
        for (e in game.events) if (e.type == EventType.MATCH) struck(e.a, e.b)
        if (isDown) {
            // let the last clear finish going off, then the fight is won
            if (!game.settling) game.win()
            return
        }
        if (shield > 0) shield--
        // it holds its breath while the player's clears are going off, like the stack does
        if (game.settling) return
        if (++charge >= chargeNeeded) {
            charge = 0
            attack(next)
            turn++
        }
    }

    /** What a clear of [tiles] at chain step [step] does to a boss. */
    private fun struck(tiles: Int, step: Int) {
        if (isDown) return
        val special = tiles >= 4 || step >= 2
        if (shield > 0 && !special) {
            events += BossEvent(BossEventType.BLOCKED)
            return
        }
        val blow = damage(tiles, step)
        health = max(0, health - blow)
        events += BossEvent(BossEventType.HIT, blow)
        if (special && !isDown) {
            shield = 0
            charge = max(0, charge - (if (step >= 2) 90 * min(step, 5) else 0) - (if (tiles >= 4) 45 else 0))
            events += BossEvent(BossEventType.STAGGER)
        }
        if (isDown) {
            events += BossEvent(BossEventType.DOWN)
        } else if (!raging && health * 100 <= maxHealth * RAGE_BELOW) {
            raging = true
            // in a temper it stamps its feet, and the stack comes up faster for a while
            if (def.power >= 2) game.hurry(420)
            events += BossEvent(BossEventType.RAGE)
        }
    }

    private fun attack(a: Attack) {
        val p = def.power
        when (a) {
            Attack.BLOCKS -> game.receiveBlocks(3 + p)
            Attack.FREEZE -> game.freezeTiles(4 + p)
            Attack.SHOVE -> game.shove(1 + p / 2)
            Attack.SHUFFLE -> game.shuffleTop(2 + p / 2)
            Attack.INK -> game.inkTiles(6 + 2 * p, 300 + 60 * p)
            Attack.HURRY -> game.hurry(300 + 60 * p)
            Attack.SHIELD -> shield = 480 + 60 * p
        }
        events += BossEvent(BossEventType.ATTACK, attack = a)
    }

    companion object {
        /** Per cent of health at which a boss loses its temper. */
        const val RAGE_BELOW = 40

        fun damage(tiles: Int, step: Int): Int =
            tiles + 2 * max(0, tiles - 3) + (if (step >= 2) 6 * (min(step, 8) - 1) else 0)
    }
}
