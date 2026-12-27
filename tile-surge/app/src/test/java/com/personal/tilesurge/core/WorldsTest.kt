package com.personal.tilesurge.core

import com.personal.tilesurge.core.Checks.run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.stream.IntStream

/** The 290 stages: how they are laid out in worlds, the goals that came with them, and that each can be cleared. */
class WorldsTest {

    private fun open(goal: Goal): Game {
        val g = Game.stage(Stages.get((41..Stages.COUNT).first { Stages.get(it).goal == goal }), 2L)
        g.skipCountdown()
        g.autoRise = false
        return g
    }

    private fun Game.settle() {
        do tick() while (active && phase == Phase.PLAYING)
        tick()
    }

    @Test
    fun `the worlds follow on from each other and cover every stage`() {
        assertEquals(290, Stages.COUNT)
        assertEquals(12, Stages.worlds.size)
        assertEquals(1, Stages.worlds.first().first)
        for ((i, w) in Stages.worlds.withIndex()) {
            assertEquals(i + 1, w.number)
            if (i > 0) assertEquals(Stages.worlds[i - 1].last + 1, w.first)
            for (n in w.first..w.last) assertEquals(w, Stages.worldOf(n))
        }
        assertEquals(Stages.COUNT, Stages.worlds.sumOf { it.size })
        assertEquals("twelve different names", 12, Stages.worlds.map { it.name }.toSet().size)
    }

    @Test
    fun `every stage makes sense`() {
        for (n in 1..Stages.COUNT) {
            val s = Stages.get(n)
            assertEquals(n, s.number)
            assertTrue(s.speedLevel in 1..Speed.MAX_LEVEL)
            assertTrue(s.kinds in 5..6)
            assertTrue("stage $n", s.goal == Goal.LINE || s.target > 0)
            assertEquals("stage $n", s.goal == Goal.RUSH, s.timeLimit > 0)
            assertEquals("stage $n", s.goal == Goal.COLLECT, s.collect > 0)
            if (s.goal == Goal.COLLECT) assertTrue(s.collect in 1..s.kinds)
            // three stars, two and one can all be had
            if (s.goal != Goal.SURVIVE) assertTrue("stage $n", s.threeStarFrames in 1 until s.twoStarFrames)
            if (s.timeLimit > 0) assertTrue(s.twoStarFrames < s.timeLimit)
            // it starts fairly: the opening stack is not already half-way to the top, holds what the goal needs, and has no line in it
            for (seed in 1L..3L) {
                val g = Game.stage(s, seed)
                Checks.assertConsistent(g, "at the start of stage $n")
                assertTrue("stage $n starts ${g.stackHeight()} high", g.stackHeight() <= 9)
                if (s.goal == Goal.THAW) assertEquals("stage $n", s.target, g.frozenCount()) else assertEquals("stage $n", s.frozen, g.frozenCount())
                if (s.goal == Goal.BREAK) assertEquals("stage $n", s.target, g.blockCount())
            }
        }
    }

    @Test
    fun `each world is harder at its end than at its start, and harder than the one before`() {
        for (w in Stages.worlds.drop(2)) {
            assertTrue(Stages.get(w.last).speedLevel > Stages.get(w.first).speedLevel)
            // the same five goals come round five times
            for (n in w.first..w.last - 5) assertEquals(Stages.get(n).goal, Stages.get(n + 5).goal)
            // and each time round the goal asks for as much or more
            for (n in w.first..w.last - 5) assertTrue("stage $n", Stages.get(n + 5).target >= Stages.get(n).target)
        }
        val mean = Stages.worlds.map { w -> (w.first..w.last).sumOf { Stages.get(it).speedLevel }.toFloat() / w.size }
        for (i in 3 until mean.size) assertTrue("world ${i + 1}: $mean", mean[i] >= mean[i - 1])
        assertEquals("the new goals are all in it", Goal.entries.toSet(), (41..Stages.COUNT).map { Stages.get(it).goal }.toSet())
    }

    @Test
    fun `the first forty stages are the ones players already have times on`() {
        // a fingerprint of what they were when players set those times
        var h = 17L
        for (n in 1..40) Stages.get(n).run {
            for (x in listOf(kinds, speedLevel, lines, startRows, timing.ordinal, goal.ordinal, target, frozen, threeStarFrames, twoStarFrames)) h = h * 31 + x
            assertEquals(Shape.LEVEL, shape)
            assertEquals(0, rain)
        }
        assertEquals(EARLY_PRINT, h)
    }

    @Test
    fun `collecting counts only the tile that is asked for`() {
        val g = open(Goal.COLLECT)
        val want = g.stage!!.collect
        val other = if (want == 1) 2 else 1
        val spare = if (want == 3 || other == 3) 4 else 3
        g.setBoard("$other$other$spare$other..")
        assertTrue(g.trySwap(0, 2))
        g.settle()
        assertEquals(0, g.collected)
        var had = 0
        while (g.phase == Phase.PLAYING) {
            g.setBoard("$want$want$spare$want..")
            assertTrue(g.trySwap(0, 2))
            g.settle()
            had += 3
            assertEquals(had, g.collected)
        }
        assertEquals(Phase.STAGE_CLEAR, g.phase)
        assertTrue(had >= g.stage!!.target && had < g.stage!!.target + 3)
    }

    @Test
    fun `thawing is won when the last frozen tile is free`() {
        val g = open(Goal.THAW)
        assertTrue(g.frozenCount() > 0)
        g.run(5)
        assertEquals(Phase.PLAYING, g.phase)
        g.setBoard("3.....", "1121..")
        g.grid[1][0].frozen = true
        g.tick()
        assertEquals(Phase.PLAYING, g.phase)
        assertTrue(g.trySwap(0, 2))
        g.settle()
        assertEquals(0, g.frozenCount())
        assertEquals(Phase.STAGE_CLEAR, g.phase)
    }

    @Test
    fun `combos count clears of four or more and nothing less`() {
        val g = open(Goal.COMBOS)
        g.setBoard("1121..")
        assertTrue(g.trySwap(0, 2))
        g.settle()
        assertEquals(0, g.combosMade)
        var n = 0
        while (g.phase == Phase.PLAYING) {
            g.setBoard("112122")
            assertTrue(g.trySwap(0, 2))
            g.settle()
            assertEquals(++n, g.combosMade)
        }
        assertEquals(g.stage!!.target, n)
        assertEquals(Phase.STAGE_CLEAR, g.phase)
    }

    @Test
    fun `a rush is won by clearing enough and lost when the clock runs out`() {
        val g = open(Goal.RUSH)
        val limit = g.stage!!.timeLimit
        assertEquals(limit, g.timeLeft)
        while (g.phase == Phase.PLAYING) {
            g.setBoard("112122")
            assertTrue(g.trySwap(0, 2))
            g.settle()
        }
        assertEquals(Phase.STAGE_CLEAR, g.phase)
        assertTrue(g.tilesCleared >= g.stage!!.target)
        val lost = open(Goal.RUSH)
        lost.setBoard("12....")
        lost.run(limit - 1)
        assertEquals(Phase.PLAYING, lost.phase)
        lost.run(3)
        assertEquals(Phase.GAME_OVER, lost.phase)
        assertTrue(lost.outOfTime)
        // running out of room is not running out of time
        val full = Game.stage(Stages.get(1), 1L)
        assertFalse(full.outOfTime)
    }

    @Test
    fun `the new stages can be put away and picked up again`() {
        for (goal in Goal.entries) for (seed in 1L..3L) {
            val def = Stages.get((41..Stages.COUNT).last { Stages.get(it).goal == goal })
            val a = Game.stage(def, seed)
            val bot = stagePlayer(a, 14)
            repeat(900) { if (a.phase == Phase.COUNTDOWN || a.phase == Phase.PLAYING) { bot.act(); a.tick(); a.events.clear() } }
            a.release()
            a.raiseHeld = false
            val b = Game.restore(a.save())!!
            assertEquals(a.collected, b.collected)
            assertEquals(a.combosMade, b.combosMade)
            assertEquals(a.timeLeft, b.timeLeft)
            repeat(600) { a.tick(); b.tick() }
            assertEquals("$goal", a.boardString(), b.boardString())
            assertEquals(a.score, b.score)
            assertEquals(a.phase, b.phase)
        }
    }

    /** The strings in save-v2.txt were written by the version before this one, with how those games went on from there. */
    @Test
    fun `a game put away before this update carries on as it would have`() {
        val lines = javaClass.getResource("/save-v2.txt")!!.readText().trim().lines()
        assertEquals(6, lines.size)
        for (k in 0 until 2) {
            val old = lines[k * 3 + 1]
            assertTrue(old.startsWith("2,"))
            val g = Game.restore(old)
            assertNotNull(lines[k * 3], g)
            Checks.assertConsistent(g!!)
            repeat(500) { g.tick() }
            assertEquals(lines[k * 3], lines[k * 3 + 2], "${g.score} ${g.boardString().replace('\n', '/')}")
            // nonsense is turned away, not half loaded
            assertEquals(null, Game.restore("9," + old.drop(2)))
            assertEquals(null, Game.restore(old.dropLast(40)))
        }
    }

    /** Every one of the stages after the first forty, cleared by the bot in at most twelve tries. */
    @Test
    fun `every new stage can be cleared`() {
        val tries = IntArray(Stages.COUNT + 1)
        IntStream.rangeClosed(41, Stages.COUNT).parallel().forEach { n ->
            for (t in 1..12) {
                val g = Game.stage(Stages.get(n), n * 131L + t)
                val bot = stagePlayer(g, if (t <= 6) 18 else 12)
                var f = 0
                while (g.phase == Phase.COUNTDOWN || g.phase == Phase.PLAYING && f++ < 12 * 3600) {
                    bot.act(); g.tick(); g.events.clear()
                }
                if (g.phase == Phase.STAGE_CLEAR) {
                    tries[n] = t
                    break
                }
            }
        }
        val never = (41..Stages.COUNT).filter { tries[it] == 0 }
        val hard = (41..Stages.COUNT).filter { tries[it] > 4 }
        println("cleared first time: ${(41..Stages.COUNT).count { tries[it] == 1 }} of 250; more than four tries: ${hard.map { "$it (${Stages.get(it).goal}, ${tries[it]})" }}")
        assertTrue("never cleared: ${never.map { "$it ${Stages.get(it).goal}" }}", never.isEmpty())
    }

    private companion object {
        const val EARLY_PRINT = -7393649948318723410L
    }
}
