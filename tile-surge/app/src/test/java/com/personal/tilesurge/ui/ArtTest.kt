package com.personal.tilesurge.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** The pictures: that each draws something, and sheets of them to look at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtTest {

    private fun sheet(name: String, w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF2A2458.toInt())
        draw(c)
        Shots.dir.mkdirs()
        FileOutputStream(File(Shots.dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** How many pixels in a box are not the sheet's own colour. */
    private fun painted(b: Bitmap, l: Int, t: Int, r: Int, bottom: Int): Int {
        var n = 0
        for (y in t until bottom step 3) for (x in l until r step 3) if (b.getPixel(x, y) != 0xFF2A2458.toInt()) n++
        return n
    }

    @Test
    fun `the mascot has a look for every mood`() {
        val m = Mascot()
        val b = sheet("art-mascot", 1500, 560) { c ->
            for ((i, mood) in Mood.entries.withIndex()) {
                m.draw(c, 125f + i * 250f, 300f, 240f, mood, 40 + i * 13)
                m.face(c, 125f + i * 250f, 440f, 110f, mood, 40 + i * 13)
            }
        }
        for (i in Mood.entries.indices) assertTrue(painted(b, i * 250, 0, i * 250 + 250, 320) > 1500)
    }

    @Test
    fun `every world has a boss of its own`() {
        val art = BossArt()
        val b = sheet("art-bosses", 1800, 1360) { c ->
            for (w in 1..12) {
                val i = w - 1
                art.draw(c, w, 150f + i % 6 * 300f, 320f + i / 6 * 320f, 250f, 50)
            }
            for (w in 1..12) {
                val i = w - 1
                val pose = when (i % 4) {
                    0 -> BossPose(hurt = 0.8f)
                    1 -> BossPose(wind = 1f, rage = true)
                    2 -> BossPose(strike = 1f, wind = 0.8f)
                    else -> BossPose(down = 1f)
                }
                art.draw(c, w, 75f + i * 150f, 900f, 140f, 77, pose)
                art.draw(c, w, 75f + i * 150f, 1120f, 140f, 77, BossPose(down = 1f))
            }
        }
        for (i in 0 until 12) assertTrue(painted(b, i % 6 * 300, i / 6 * 320 + 40, i % 6 * 300 + 300, i / 6 * 320 + 320) > 1500)
    }

    @Test
    fun `every tile set can be told apart`() {
        val n = TileArt.THEMES.size
        val art = TileArt()
        try {
            val b = sheet("art-tiles", 8 * 130, n * 130) { c ->
                for (t in 0 until n) {
                    TileArt.theme = t
                    for (k in 1..TileArt.BLOCK) art.paintTile(c, k, 5f + (k - 1) * 130f, 5f + t * 130f, 120f)
                }
            }
            // no two tiles of a set may look alike: compare them pixel by pixel
            for (t in 0 until n) for (k in 0 until 7) for (j in 0 until k) {
                var diff = 0L
                for (y in 10 until 120 step 6) for (x in 10 until 120 step 6) {
                    val p = b.getPixel(k * 130 + x, t * 130 + y)
                    val q = b.getPixel(j * 130 + x, t * 130 + y)
                    for (s in intArrayOf(0, 8, 16)) diff += kotlin.math.abs((p shr s and 255) - (q shr s and 255))
                }
                assertTrue("${TileArt.THEMES[t].name}: tiles ${j + 1} and ${k + 1} look alike ($diff)", diff > 20_000)
            }
            sheet("art-tiles-small", 7 * 50 * 6, 100) { c ->
                for ((i, t) in listOf(6, 7, 8, 9, 10, 0).withIndex()) {
                    TileArt.theme = t
                    for (k in 1..7) for (r in 0..1) art.paintTile(c, 1 + (k * 3 + r * 5) % 7, i * 350f + (k - 1) * 48f, r * 48f, 48f)
                }
            }
        } finally {
            TileArt.theme = 0
        }
    }

    @Test
    fun `every world and backdrop has a scene`() {
        val s = Scenery()
        val scenes = (1..12).toList() + (0 until Palette.BACKDROP_NAMES.size).map { Palette.sceneOf(it) }
        sheet("art-scenes", 11 * 250, 2 * 540) { c ->
            for ((i, n) in scenes.withIndex()) {
                c.save()
                c.translate(i % 11 * 250f, i / 11 * 540f)
                c.clipRect(0, 0, 244, 530)
                s.draw(c, n, 720f / 720f * 244f, 530f)
                s.drawDrift(c, n, 244f, 530f, 400, 0.68f)
                c.restore()
            }
        }
    }
}
