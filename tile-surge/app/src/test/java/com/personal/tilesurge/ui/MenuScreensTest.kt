package com.personal.tilesurge.ui

import com.personal.tilesurge.core.Difficulty
import com.personal.tilesurge.core.Stages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The title, the shop and the other menus: what they say, where they lead, and that they fit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class MenuScreensTest {

    private val w = 720
    private val h = 1560

    private fun App.clearUpTo(stage: Int) {
        for (n in 1..stage) prefs.recordStage(n, Stages.get(n).threeStarFrames + n % 3 * 2000)
    }

    @Test
    fun `play carries on with the adventure`() {
        val v = Shots.view(w, h) { TitleScene(it) }
        var t = v.scene as TitleScene
        assertEquals("Stage 1 · Clover Hills", t.playButton.note)
        v.step(30)
        Shots.save(v, "title-new")
        v.app.clearUpTo(20)
        v.show(TitleScene(v.app))
        t = v.scene as TitleScene
        assertEquals("Boss: Old Stumpy", t.playButton.note)
        Shots.tap(v, t.playButton)
        assertEquals(1, ((v.scene as PlayScene).setup as Setup.Boss).world)
        v.app.prefs.recordBossWin(1, 4000)
        v.app.clearUpTo(44)
        v.app.prefs.recordBossWin(2, 4000)
        v.app.prefs.recordScore(Difficulty.NORMAL, 48210)
        v.app.prefs.addCoins(1234)
        v.show(PlayScene(v.app, Setup.Infinite(Difficulty.NORMAL, 3), 3L))
        v.step(260)
        (v.scene as PlayScene).pause()
        v.show(TitleScene(v.app))
        t = v.scene as TitleScene
        assertEquals("Stage 45 · Patio del Sol", t.playButton.note)
        assertTrue(t.continueButton.visible)
        v.step(30)
        Shots.save(v, "title-saved")
        Shots.tap(v, t.playButton)
        assertEquals(45, ((v.scene as PlayScene).setup as Setup.Stage).number)
    }

    @Test
    fun `play leads to the map once everything is beaten`() {
        val v = Shots.view(w, h) {
            it.clearUpTo(Stages.COUNT)
            for (b in 1..11) it.prefs.recordBossWin(b, 4000)
            TitleScene(it)
        }
        assertEquals("Boss: The Eclipse", (v.scene as TitleScene).playButton.note)
        v.app.prefs.recordBossWin(12, 4000)
        v.show(TitleScene(v.app))
        val t = v.scene as TitleScene
        assertEquals("all 290 cleared", t.stageButton.note)
        Shots.tap(v, t.playButton)
        assertTrue(v.scene is StageSelectScene)
    }

    @Test
    fun `the title fits every shape of screen`() {
        for ((name, size) in listOf("tall" to (720 to 1600), "small" to (720 to 1280), "square" to (1400 to 1400), "wide" to (1600 to 1000), "tiny" to (480 to 800))) {
            val v = Shots.view(size.first, size.second) { it.clearUpTo(8); TitleScene(it) }
            v.show(PlayScene(v.app, Setup.Infinite(Difficulty.EASY, 1), 3L))
            v.step(260)
            (v.scene as PlayScene).pause()
            v.show(TitleScene(v.app))
            v.step(30)
            Shots.save(v, "title-$name")
            val shown = v.scene.buttons.filter { it.visible }
            for (a in shown) {
                assertTrue("$name: ${a.label}", a.rect.left >= 0 && a.rect.top >= 0 && a.rect.right <= size.first && a.rect.bottom <= size.second)
                for (b in shown) if (a !== b) assertFalse("$name: ${a.label} covers ${b.label}", android.graphics.RectF.intersects(a.rect, b.rect))
            }
        }
    }

    @Test
    fun `the shop shows every set and backdrop, and asks before it takes coins`() {
        val v = Shots.view(w, h) { it.prefs.addCoins(700); ShopScene(it) }
        val s = v.scene as ShopScene
        v.step(30)
        Shots.save(v, "shop-tiles")
        assertEquals("in use", s.themeButtons[0].note)
        val before = v.app.prefs.coins
        // too dear
        Shots.tap(v, s.themeButtons[TileArt.AZULEJO])
        assertEquals(before, v.app.prefs.coins)
        assertFalse(v.app.prefs.ownsTheme(TileArt.AZULEJO))
        Shots.save(v, "shop-sorry")
        // one tap asks, the second buys
        Shots.tap(v, s.themeButtons[8])
        assertEquals("tap to buy", s.themeButtons[8].note)
        assertEquals(before, v.app.prefs.coins)
        Shots.save(v, "shop-asking")
        Shots.tap(v, s.themeButtons[8])
        assertEquals(before - Missions.THEME_PRICES[8], v.app.prefs.coins)
        assertEquals("in use", s.themeButtons[8].note)
        assertEquals("yours", s.themeButtons[0].note)
        // asking about one and then tapping another does not buy the other
        val left = v.app.prefs.coins
        Shots.tap(v, s.backdropsTab)
        v.step(30)
        Shots.save(v, "shop-backdrops")
        Shots.tap(v, s.backdropButtons[1])
        Shots.tap(v, s.backdropButtons[2])
        assertEquals(left, v.app.prefs.coins)
        Shots.tap(v, s.backdropButtons[2])
        assertEquals(left - Missions.BACKDROP_PRICES[2], v.app.prefs.coins)
        assertEquals(2, v.app.prefs.backdrop)
        val was = v.app.prefs.worldScenery
        Shots.tap(v, s.sceneryButton)
        assertEquals(!was, v.app.prefs.worldScenery)
        // leaving the page forgets what was being asked
        Shots.tap(v, s.backdropButtons[1])
        Shots.tap(v, s.tilesTab)
        Shots.tap(v, s.backdropsTab)
        assertNotNull(s.backdropButtons[1].note)
        assertFalse(s.backdropButtons[1].note == "tap to buy")
    }

    @Test
    fun `the shop, missions and help fit small and wide screens`() {
        for ((name, size) in listOf("small" to (720 to 1280), "wide" to (1600 to 1000))) {
            val v = Shots.view(size.first, size.second) { it.clearUpTo(3); ShopScene(it) }
            v.step(30)
            Shots.save(v, "shop-$name")
            v.show(MissionsScene(v.app))
            v.step(20)
            Shots.save(v, "missions-$name")
            v.show(HowToScene(v.app))
            for (i in 0 until 8) Shots.tap(v, (v.scene as HowToScene).nextButton)
            v.step(40)
            Shots.save(v, "help-$name")
        }
    }

    @Test
    fun `missions with something to claim`() {
        val v = Shots.view(w, h) { it.clearUpTo(3); MissionsScene(it) }
        v.step(20)
        Shots.save(v, "missions-tall")
        v.show(HowToScene(v.app))
        for (i in 1..10) {
            v.step(60)
            Shots.save(v, "help-$i")
            if (i < 10) Shots.tap(v, (v.scene as HowToScene).nextButton)
        }
        assertTrue(v.scene is HowToScene)
    }
}
