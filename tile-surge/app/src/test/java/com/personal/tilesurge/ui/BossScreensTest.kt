package com.personal.tilesurge.ui

import com.personal.tilesurge.core.BossFight
import com.personal.tilesurge.core.Bosses
import com.personal.tilesurge.core.Game
import com.personal.tilesurge.core.Goal
import com.personal.tilesurge.core.Phase
import com.personal.tilesurge.core.Stages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map of worlds, the boss fights as the player meets them, and the new kinds of stage. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class BossScreensTest {

    private val w = 720
    private val h = 1560

    private fun clearUpTo(app: App, stage: Int) {
        for (n in maxOf(1, app.prefs.stagesCleared + 1)..stage) app.prefs.recordStage(n, Stages.get(n).threeStarFrames + n % 3 * 2000)
    }

    private fun play(setup: Setup, seed: Long = 5L, prepare: (App) -> Unit = {}): Pair<GameView, PlayScene> {
        val v = Shots.view(w, h) {
            prepare(it)
            PlayScene(it, setup, seed)
        }
        return v to (v.scene as PlayScene)
    }

    private fun PlayScene.board(vararg rows: String) {
        game.autoRise = false
        game.setBoard(*rows)
        game.events.clear()
    }

    /** Lines up three on the bottom row over and over until the boss is beaten. */
    private fun beat(v: GameView, s: PlayScene) {
        var guard = 0
        while (s.game.phase == Phase.PLAYING && guard++ < 400) {
            s.board("112133", "221144", "111222")
            v.step(200)
        }
    }

    @Test
    fun `a boss is fought from the map and beating it opens the next world`() {
        val v = Shots.view(w, h) {
            clearUpTo(it, 20)
            StageSelectScene(it)
        }
        var map = v.scene as StageSelectScene
        assertEquals("the boss bars the way, so the map opens on its page", 0, map.page)
        assertTrue(map.bossButtons[0].enabled)
        assertFalse("the next world waits for the boss", v.app.prefs.isUnlocked(21))
        Shots.save(v, "map-1")
        Shots.tap(v, map.bossButtons[0])
        val s = v.scene as PlayScene
        assertEquals(1, (s.setup as Setup.Boss).world)
        val fight = s.fight!!
        assertEquals(Bosses.get(1).health, fight.health)
        v.step(Game.COUNTDOWN_FRAMES + 1)
        assertEquals(Phase.PLAYING, s.game.phase)
        val coins = v.app.prefs.coins
        beat(v, s)
        assertEquals(Phase.STAGE_CLEAR, s.game.phase)
        assertTrue(fight.isDown)
        v.step(200)
        assertTrue(s.showsResult)
        Shots.save(v, "boss-won")
        assertTrue(v.app.prefs.bossBeaten(1))
        assertTrue(v.app.prefs.isUnlocked(21))
        assertEquals(coins + Missions.bossCoins(1, true), v.app.prefs.coins)
        assertTrue(v.app.prefs.bestBossFrames(1) > 0)
        assertTrue(s.nextButton.visible)
        Shots.tap(v, s.nextButton)
        map = v.scene as StageSelectScene
        assertEquals("the map turns to the new world", 1, map.page)
        assertTrue(map.stageButtons[20].enabled)
        // a second win pays a little, not the lot
        Shots.tap(v, map.previousButton)
        v.step(30)
        Shots.tap(v, map.bossButtons[0])
        val again = v.scene as PlayScene
        v.step(Game.COUNTDOWN_FRAMES + 1)
        val before = v.app.prefs.coins
        beat(v, again)
        assertEquals(before + Missions.bossCoins(1, false), v.app.prefs.coins)
    }

    @Test
    fun `losing to a boss wears it down, and winning sets it right again`() {
        val (v, s) = play(Setup.Boss(4))
        v.step(Game.COUNTDOWN_FRAMES + 1)
        val full = s.fight!!.health
        // hold raise until the stack is over the top
        val f = Fingers(v)
        f.down(0, s.raiseRect.centerX(), s.raiseRect.centerY())
        var guard = 0
        while (s.game.phase == Phase.PLAYING && guard++ < 20_000) v.step(1)
        f.up(0)
        assertEquals(Phase.GAME_OVER, s.game.phase)
        assertEquals(1, v.app.prefs.bossLosses(4))
        v.step(120)
        assertTrue(s.showsResult)
        assertEquals("TRY AGAIN", s.againButton.label)
        assertFalse(s.nextButton.visible)
        Shots.save(v, "boss-lost")
        Shots.tap(v, s.againButton)
        assertEquals(full * 92 / 100, s.fight!!.health)
        assertEquals("the new fight is on the new board", s.game, s.fight!!.game)
        repeat(20) { v.app.prefs.recordBossLoss(4) }
        assertEquals("never by more than two fifths", full * 60 / 100, (Shots.view(w, h) { PlayScene(it, Setup.Boss(4), 1L) }.scene as PlayScene).fight!!.health)
        v.app.prefs.recordBossWin(4, 5000)
        assertEquals(0, v.app.prefs.bossLosses(4))
    }

    @Test
    fun `Don Baldosa hands over the Spanish tiles`() {
        val (v, s) = play(Setup.Boss(3)) { clearUpTo(it, 65) }
        assertFalse(v.app.prefs.ownsTheme(TileArt.AZULEJO))
        v.step(Game.COUNTDOWN_FRAMES + 1)
        beat(v, s)
        v.step(200)
        assertEquals("Azulejo", s.prize)
        assertTrue(v.app.prefs.ownsTheme(TileArt.AZULEJO))
        assertTrue(v.app.prefs.chooseTheme(TileArt.AZULEJO))
        Shots.save(v, "boss-prize")
        Shots.tap(v, s.againButton)
        assertNull(s.prize)
        v.app.applyLooks()
        v.show(PlayScene(v.app, Setup.Stage(52), 12L))
        v.step(Game.COUNTDOWN_FRAMES + 60)
        Shots.save(v, "azulejo-stage")
        TileArt.theme = 0
    }

    @Test
    fun `the last stage of a world leads to its boss, and to the next stage once that is beaten`() {
        val (v, s) = play(Setup.Stage(20)) { clearUpTo(it, 19) }
        v.step(Game.COUNTDOWN_FRAMES + 1)
        s.game.win()
        v.step(120)
        assertEquals("FACE THE BOSS", s.nextButton.label)
        Shots.tap(v, s.nextButton)
        assertEquals(1, ((v.scene as PlayScene).setup as Setup.Boss).world)
        v.app.prefs.recordBossWin(1, 4000)
        val (v2, s2) = play(Setup.Stage(20))
        v2.step(Game.COUNTDOWN_FRAMES + 1)
        s2.game.win()
        v2.step(120)
        assertEquals("NEXT STAGE", s2.nextButton.label)
        Shots.tap(v2, s2.nextButton)
        assertEquals(21, ((v2.scene as PlayScene).setup as Setup.Stage).number)
    }

    @Test
    fun `a player who was past a world when the bosses came is not sent back`() {
        val v = Shots.view(w, h) {
            clearUpTo(it, 40)
            StageSelectScene(it)
        }
        val p = v.app.prefs
        assertTrue("stages already cleared stay open", (1..40).all { p.isUnlocked(it) })
        assertTrue("both bosses can be fought", p.isBossOpen(1) && p.isBossOpen(2))
        assertFalse(p.isUnlocked(41))
        // the boss of world 2 opens world 3, whatever became of the first
        p.recordBossWin(2, 4000)
        assertTrue(p.isUnlocked(41))
        // someone half-way through world 2 carries on where they were
        p.recordBossWin(3, 4000)
        assertFalse(p.isUnlocked(66))
    }

    @Test
    fun `every world has a page of its own, and a swipe turns it`() {
        val v = Shots.view(w, h) {
            clearUpTo(it, 70)
            for (b in 1..3) it.prefs.recordBossWin(b, 4000 + b)
            StageSelectScene(it)
        }
        val map = v.scene as StageSelectScene
        assertEquals("opens on the world being played", 3, map.page)
        assertEquals(Stages.COUNT, map.stageButtons.size)
        assertEquals(25, map.stageButtons.count { it.visible })
        v.step(30)
        Shots.save(v, "map-4")
        val f = Fingers(v)
        // a swipe to the right goes back a page and does not press the stage under it
        val b = map.stageButtons[66].rect
        f.down(0, b.centerX(), b.centerY())
        f.move(0, b.centerX() + 160f, b.centerY())
        f.up(0)
        assertEquals(2, map.page)
        assertTrue(v.scene === map)
        Shots.save(v, "map-turning")
        v.step(40)
        Shots.save(v, "map-3")
        for (i in 0 until 12) {
            Shots.tap(v, map.nextButton)
            v.step(30)
        }
        assertEquals(11, map.page)
        assertFalse(map.nextButton.visible)
        Shots.save(v, "map-12")
        // everything on every page is on the screen and nothing overlaps
        for (p in 11 downTo 0) {
            val shown = map.stageButtons.filter { it.visible } + map.bossButtons.filter { it.visible }
            for (x in shown) {
                assertTrue("page $p: ${x.label} is off the screen", x.rect.left >= 0 && x.rect.right <= w && x.rect.top > map.previousButton.rect.bottom && x.rect.bottom <= h)
                for (y in shown) if (x !== y) assertFalse(android.graphics.RectF.intersects(x.rect, y.rect))
            }
            Shots.tap(v, map.previousButton)
            v.step(30)
        }
    }

    @Test
    fun `every attack shows in the well and every boss can be drawn fighting`() {
        for (world in 1..12) {
            val (v, s) = play(Setup.Boss(world), seed = 9L + world) { it.prefs.hintSeen = true }
            v.step(Game.COUNTDOWN_FRAMES + 1)
            val fight = s.fight!!
            val seen = HashSet<String>()
            var guard = 0
            val want = fight.def.attacks.size
            while (seen.size < fight.def.attacks.toSet().size && guard++ < want * 3) {
                // sit still until its next move
                val name = fight.next.name
                var wait = 0
                while (fight.next.name == name && wait++ < fight.chargeNeeded + 5 && s.game.phase == Phase.PLAYING) {
                    if (s.game.stackHeight() > 7) s.board("123451", "234512", "345123", "451234")
                    v.step(1)
                    if (fight.def.attacks.toSet().size == 1) if (fight.charge == 0) break
                }
                seen += name
            }
            assertEquals("boss $world", fight.def.attacks.map { it.name }.toSet(), seen)
            v.step(20)
            Shots.save(v, "fight-$world")
        }
    }

    @Test
    fun `each kind of stage says what it wants and shows how far along it is`() {
        for (g in Goal.entries) {
            val n = (41..Stages.COUNT).first { Stages.get(it).goal == g }
            val (v, _) = play(Setup.Stage(n), seed = n.toLong())
            v.step(Game.COUNTDOWN_FRAMES + 40)
            Shots.save(v, "goal-${g.name.lowercase()}")
        }
    }

    @Test
    fun `a rush stage that runs out of time says so`() {
        val n = (41..Stages.COUNT).first { Stages.get(it).goal == Goal.RUSH }
        val (v, s) = play(Setup.Stage(n))
        v.step(Game.COUNTDOWN_FRAMES + 1)
        s.board("12....")
        v.step(Stages.get(n).timeLimit + 100)
        assertEquals(Phase.GAME_OVER, s.game.phase)
        assertTrue(s.game.outOfTime)
        assertTrue(s.showsResult)
        Shots.save(v, "rush-lost")
    }

    @Test
    fun `a boss fight fits a small phone and a tablet`() {
        for ((name, size) in listOf("small" to (720 to 1280), "tablet" to (1600 to 1100))) {
            val v = Shots.view(size.first, size.second) { PlayScene(it, Setup.Boss(8), 3L) }
            val s = v.scene as PlayScene
            v.step(Game.COUNTDOWN_FRAMES + 60)
            val b = s.board
            assertTrue("$name: the well is on the screen", b.left >= 0 && b.right <= size.first && b.top >= 0 && s.raiseRect.bottom <= size.second)
            Shots.save(v, "fight-$name")
        }
    }

    @Test
    fun `a fight is not kept for later`() {
        val (v, s) = play(Setup.Boss(2))
        v.step(Game.COUNTDOWN_FRAMES + 30)
        s.pause()
        assertNull(v.app.prefs.savedGame)
        assertNotNull(s.fight)
        v.step(5)
        Shots.save(v, "boss-paused")
        val charge = s.fight!!.charge
        v.step(100)
        assertEquals("the boss waits too", charge, s.fight!!.charge)
        Shots.tap(v, s.resumeButton)
        v.step(10)
        assertTrue(s.fight!!.charge > charge)
    }
}
