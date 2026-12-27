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
}
