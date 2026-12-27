package com.personal.tilesurge.core

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.stream.IntStream

/**
 * Not a test but a measuring tool: how often, and how fast, the bot clears each stage and beats each boss.
 * Runs only with MEASURE=stages or MEASURE=bosses set. The numbers in Stages.kt and Boss.kt come from it.
 */
/** The bot as it plays a stage: it goes for blockers and ice, and brings up new rows only when the goal wants them. */
fun stagePlayer(g: Game, think: Int): Bot {
    val calm = g.stage?.goal in setOf(Goal.THAW, Goal.BREAK, Goal.SURVIVE)
    return Bot(g, think, raiseBelow = if (calm) 4 else 6, aim = calm)
}

class BalanceTool {

    private fun <T> spread(n: Int, work: (Int) -> T): List<T> {
        val out = arrayOfNulls<Any>(n)
        IntStream.range(0, n).parallel().forEach { out[it] = work(it) }
        @Suppress("UNCHECKED_CAST")
        return out.map { it as T }
    }

    @Test
    fun `measure stages`() {
        assumeTrue(System.getenv("MEASURE") == "stages")
        val tries = 6
        for (think in intArrayOf(28, 18)) {
            val runs = spread(Stages.COUNT * tries) { i ->
                val def = Stages.get(i / tries + 1)
                val g = Game.stage(def, i * 31L + 5)
                val bot = stagePlayer(g, think)
                var n = 0
                while (g.phase == Phase.COUNTDOWN || g.phase == Phase.PLAYING && n++ < 15 * 3600) {
                    bot.act(); g.tick(); g.events.clear()
                }
                if (g.phase == Phase.STAGE_CLEAR) g.frames else if (g.outOfTime) -1 else 0
            }
            println("RESULT think $think")
            for (n in 1..Stages.COUNT) {
                val def = Stages.get(n)
                val r = runs.subList((n - 1) * tries, n * tries)
                val won = r.filter { it > 0 }.sorted()
                println("RESULT %3d %-8s t%-4d sp%-2d k%d %-6s %-7s won %d/%d late %d  median %3ds  3* %3ds 2* %3ds".format(n, def.goal, if (def.goal == Goal.SURVIVE) def.target / 60 else def.target,
                    def.speedLevel, def.kinds, def.timing, def.shape, won.size, tries, r.count { it < 0 },
                    if (won.isEmpty()) 0 else won[won.size / 2] / 60, def.threeStarFrames / 60, def.twoStarFrames / 60))
            }
        }
    }

    @Test
    fun `measure bosses`() {
        assumeTrue(System.getenv("MEASURE") == "bosses")
        val tries = 24
        for (think in intArrayOf(70, 45, 25)) {
            val runs = spread(Bosses.all.size * tries) { i ->
                val g = Game.boss(Bosses.all[i / tries], i * 31L + 5)
                val fight = BossFight(g, Bosses.all[i / tries])
                val bot = Bot(g, think)
                var n = 0
                while (g.phase == Phase.COUNTDOWN || g.phase == Phase.PLAYING && n++ < 15 * 3600) {
                    bot.act(); g.tick(); fight.tick(); g.events.clear(); fight.events.clear()
                }
                if (g.phase == Phase.STAGE_CLEAR) g.frames else -g.frames
            }
            for (b in Bosses.all.indices) {
                val r = runs.subList(b * tries, (b + 1) * tries)
                val won = r.filter { it > 0 }.sorted()
                val lost = r.filter { it <= 0 }.map { -it }.sorted()
                println("RESULT think %d boss %2d %-13s won %2d/%d median %3ds  lost at %3ds".format(think, b + 1, Bosses.all[b].name, won.size, tries,
                    if (won.isEmpty()) 0 else won[won.size / 2] / 60, if (lost.isEmpty()) 0 else lost[lost.size / 2] / 60))
            }
        }
    }
}
