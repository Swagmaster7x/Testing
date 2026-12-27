package com.personal.tilesurge.core

import com.personal.tilesurge.core.Checks.run
import com.personal.tilesurge.core.Checks.still
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.stream.IntStream

/** The rules of a boss fight, and that every boss can be beaten. */
class BossTest {

    private fun fight(world: Int, vararg rows: String): Pair<Game, BossFight> {
        val g = still(*rows)
        return g to BossFight(g, Bosses.get(world))
    }

    private fun Pair<Game, BossFight>.step(frames: Int) = repeat(frames) {
        first.tick()
        second.tick()
        Checks.assertConsistent(first)
        first.events.clear()
    }

    private fun BossFight.took(type: BossEventType) = events.count { it.type == type }

    @Test
    fun `bigger clears and longer chains always hurt more`() {
        assertEquals(3, BossFight.damage(3, 1))
        for (step in 1..7) for (tiles in 3..14) {
            assertTrue(BossFight.damage(tiles + 1, step) > BossFight.damage(tiles, step))
            assertTrue(BossFight.damage(tiles, step + 1) > BossFight.damage(tiles, step))
        }
        // one clear of six beats two of three
        assertTrue(BossFight.damage(6, 1) > 2 * BossFight.damage(3, 1))
    }

    @Test
    fun `there is a boss for every world, each tougher than the last`() {
        assertEquals(Stages.worlds.size, Bosses.all.size)
        assertEquals(Bosses.all.size, Bosses.all.map { it.name }.toSet().size)
        for ((i, b) in Bosses.all.withIndex()) {
            assertEquals(i + 1, b.world)
            assertTrue(b.attacks.isNotEmpty())
            if (i > 0) {
                val p = Bosses.all[i - 1]
                assertTrue(b.health > p.health && b.charge < p.charge && b.power >= p.power)
            }
        }
        assertEquals("every attack is used by somebody", Attack.entries.toSet(), Bosses.all.flatMap { it.attacks }.toSet())
    }

    @Test
    fun `a match is a blow and an attack comes when the charge is full`() {
        val f = fight(1, "1121..", "3445..")
        val (g, b) = f
        f.step(10)
        assertEquals(10, b.charge)
        assertTrue(g.trySwap(1, 2))
        f.step(6)
        assertEquals(b.maxHealth - 3, b.health)
        assertEquals(1, b.took(BossEventType.HIT))
        assertEquals("a plain match does not push it back", 0, b.took(BossEventType.STAGGER))
        // while tiles are going off it waits
        val held = b.charge
        f.step(5)
        assertEquals(held, b.charge)
        var n = 0
        while (b.took(BossEventType.ATTACK) == 0 && n++ < 2000) f.step(1)
        assertEquals(0, b.charge)
        assertEquals(Attack.BLOCKS, b.events.last().attack)
        f.step(200)
        assertTrue(g.blockCount() > 0)
    }

    @Test
    fun `a shield turns plain matches away and a combo breaks it`() {
        // 8 is the beetle: its first move is the shield
        val f = fight(8, "112122", "343434")
        val (g, b) = f
        var n = 0
        while (b.shield == 0 && n++ < 2000) f.step(1)
        assertTrue(b.shield > 0)
        g.setBoard("1121..")
        assertTrue(g.trySwap(0, 2))
        f.step(6)
        assertEquals(b.maxHealth, b.health)
        assertEquals(1, b.took(BossEventType.BLOCKED))
        g.setBoard("11.11.", "2212..")
        g.setBoard("1.....", "2.....", "1.....", "1.....")
        f.step(1)
        g.setBoard("112122")
        assertTrue(g.trySwap(0, 2))
        f.step(6)
        assertEquals("six at once", b.maxHealth - BossFight.damage(6, 1), b.health)
        assertEquals("and the shield is gone", 0, b.shield)
        assertEquals(1, b.took(BossEventType.STAGGER))
    }

    @Test
    fun `a chain knocks the charge back but never below nothing`() {
        val f = fight(1, ".33...", "1131..")
        val (g, b) = f
        f.step(300)
        val before = b.charge
        assertTrue(g.trySwap(0, 2))
        var n = 0
        while (b.took(BossEventType.STAGGER) == 0 && n++ < 400) f.step(1)
        assertTrue(b.took(BossEventType.STAGGER) == 1)
        assertTrue("${b.charge} after $before", b.charge < before)
        assertEquals(b.maxHealth - 3 - BossFight.damage(3, 2), b.health)
        val early = fight(1, "112122")
        assertTrue(early.first.trySwap(0, 2))
        early.step(20)
        assertTrue(early.second.charge >= 0)
    }

    @Test
    fun `it rages once when it is nearly done, and the fight is won when the last clear has gone off`() {
        val f = fight(2, "123123")
        val (g, b) = f
        var rows = 0
        while (g.phase == Phase.PLAYING) {
            g.setBoard("112122")
            assertTrue(g.trySwap(0, 2))
            var n = 0
            while (g.phase == Phase.PLAYING && n++ < 90) {
                f.step(1)
                if (b.isDown && g.phase == Phase.PLAYING) assertTrue("still going off", g.settling || g.active)
            }
            assertEquals(b.raging, b.health * 100 <= b.maxHealth * BossFight.RAGE_BELOW)
            assertTrue(++rows < 60)
        }
        assertEquals(1, b.took(BossEventType.RAGE))
        assertEquals(1, b.took(BossEventType.DOWN))
        assertEquals(0, b.health)
        assertEquals(Phase.STAGE_CLEAR, g.phase)
        // nothing more comes of it
        val events = b.events.size
        f.step(1000)
        assertEquals(events, b.events.size)
    }

    @Test
    fun `a boss that has beaten the player before starts a little worn down`() {
        val g = still("123123")
        val full = Bosses.get(5).health
        assertEquals(full, BossFight(g, Bosses.get(5), 0).health)
        assertEquals(full * 84 / 100, BossFight(g, Bosses.get(5), 16).health)
        assertEquals(full * 60 / 100, BossFight(g, Bosses.get(5), 400).health)
        assertEquals(full, BossFight(g, Bosses.get(5), -5).health)
    }

    @Test
    fun `each attack does to the well what it says`() {
        val rows = arrayOf("123451", "234512", "345123", "451234")
        val g = still(*rows)
        assertEquals(6, g.freezeTiles(6))
        assertEquals(6, g.frozenCount())
        repeat(20) { g.freezeTiles(9) }
        assertEquals("never the whole well", Game.MAX_FROZEN, g.frozenCount())

        val ink = still(*rows)
        assertEquals(8, ink.inkTiles(8, 100))
        fun inked() = ink.grid.sumOf { r -> r.count { it.ink > 0 } }
        assertEquals(8, inked())
        // the ink goes with the tile when it is swapped, and dries up by itself
        ink.run(50)
        for (c in 0 until 5) ink.trySwap(0, c).also { ink.run(6) }
        assertEquals(8, inked())
        ink.run(60)
        assertEquals(0, inked())

        val shove = still(*rows)
        val before = shove.boardString()
        shove.shove(2)
        shove.run(200)
        assertEquals("the whole board is two rows higher", before.lines().drop(2), shove.boardString().lines().dropLast(2))

        val shuffled = still(*rows)
        fun count(s: Game) = s.boardString().filter { it != '\n' }.toList().sorted()
        val tiles = count(shuffled)
        assertTrue(shuffled.shuffleTop(2) > 0)
        assertEquals("the same tiles in other places", tiles, count(shuffled))
        assertEquals("only the top rows", rows.drop(2), shuffled.boardString().lines().takeLast(2))
        shuffled.run(30)
        assertEquals("and it never makes a match", 24, shuffled.tileCount())

        val calm = still(*rows)
        val fast = still(*rows)
        for (s in listOf(calm, fast)) s.autoRise = true
        fast.hurry(300)
        calm.run(300)
        fast.run(300)
        val up = { s: Game -> s.rowsRisen + s.riseFraction }
        assertTrue("${up(calm)} against ${up(fast)}", up(fast) > up(calm) * 1.3f)
        assertEquals(0, fast.hurryFrames)
    }

    @Test
    fun `a boss leaves the tile in the player's hand alone`() {
        for (seed in 1..40) {
            val g = still("123451", "234512")
            repeat(seed) { g.inkTiles(0, 1) }
            assertTrue(g.grab(1, 3))
            val id = g.grabbedId
            g.freezeTiles(20); g.inkTiles(20, 60); g.shuffleTop(2)
            val at = g.locate(id)
            val t = g.grid[at / Game.COLS][at % Game.COLS]
            assertFalse(t.frozen)
            assertEquals(0, t.ink)
            assertEquals(id, g.grabbedId)
        }
    }

    /** Random fingers in every fight, with the board checked after every frame. */
    @Test
    fun `no boss can break the board, whatever the player does`() {
        val attacks = java.util.concurrent.atomic.AtomicIntegerArray(Bosses.all.size)
        IntStream.range(0, 48).parallel().forEach { i ->
            val def = Bosses.all[i % Bosses.all.size]
            val rng = Rng(i * 7919L + 13)
            var g = Game.boss(def, i.toLong())
            var b = BossFight(g, def)
            g.skipCountdown()
            var seen = 0
            repeat(6000) {
                if (g.phase != Phase.PLAYING) {
                    g = Game.boss(def, i * 100L + it)
                    b = BossFight(g, def)
                    g.skipCountdown()
                }
                val x = rng.nextInt(100)
                when {
                    x < 14 -> g.trySwap(rng.nextInt(maxOf(1, g.stackHeight())), rng.nextInt(Game.COLS - 1))
                    x < 22 -> if (g.grab(rng.nextInt(maxOf(1, g.stackHeight())), rng.nextInt(Game.COLS))) g.dragTo(rng.nextInt(Game.COLS))
                    x < 25 -> g.release()
                    x < 27 -> g.raiseHeld = g.stackHeight() < 8 && rng.nextInt(3) == 0
                    // and now and then an attack out of turn, on top of whatever is going on
                    x == 27 -> when (rng.nextInt(6)) {
                        0 -> g.freezeTiles(5)
                        1 -> g.inkTiles(9, 120)
                        2 -> g.shove(1)
                        3 -> g.hurry(200)
                        4 -> g.shuffleTop(4)
                        else -> g.receiveBlocks(5)
                    }
                }
                val health = b.health
                g.tick()
                b.tick()
                Checks.assertConsistent(g, "fighting ${def.name}")
                assertTrue(b.health in 0..health)
                assertTrue(b.charge in 0 until def.charge)
                seen += b.took(BossEventType.ATTACK)
                g.events.clear()
                b.events.clear()
            }
            attacks.addAndGet(i % Bosses.all.size, seen)
        }
        for (i in Bosses.all.indices) assertTrue("${Bosses.all[i].name} attacked ${attacks[i]} times", attacks[i] >= 4)
    }

    /** The bot thinks three times a second or so here, which is no more than a practised player does. */
    @Test
    fun `every boss can be beaten, and none is a walkover for someone slow`() {
        val tries = 6
        val won = IntArray(Bosses.all.size)
        val slow = IntArray(Bosses.all.size)
        for ((think, into) in listOf(18 to won, 150 to slow)) {
            val results = BooleanArray(won.size * tries)
            IntStream.range(0, results.size).parallel().forEach { i ->
                val def = Bosses.all[i / tries]
                val g = Game.boss(def, i * 31L + 5)
                val b = BossFight(g, def)
                val bot = Bot(g, think)
                var n = 0
                while (g.phase == Phase.COUNTDOWN || g.phase == Phase.PLAYING && n++ < 10 * 3600) {
                    bot.act(); g.tick(); b.tick(); g.events.clear(); b.events.clear()
                }
                results[i] = g.phase == Phase.STAGE_CLEAR
            }
            for (i in results.indices) if (results[i]) into[i / tries]++
        }
        println("bosses beaten out of $tries: quick ${won.toList()}, slow ${slow.toList()}")
        assertTrue("${won.toList()}", won.all { it >= 1 })
        assertTrue("the later ones need more than that: ${slow.toList()}", slow.drop(6).all { it <= tries / 2 })
    }

    @Test
    fun `a boss's well plays at the boss's own settings and cannot be put away`() {
        for (d in Bosses.all) {
            val g = Game.boss(d, 4L)
            assertEquals(d.kinds, g.kinds)
            assertEquals(d.speedLevel, g.level)
            assertEquals(GameMode.BOSS, g.mode)
            assertNull(g.stage)
        }
    }
}
