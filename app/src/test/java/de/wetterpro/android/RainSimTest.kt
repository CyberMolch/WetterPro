package de.wetterpro.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import de.wetterpro.android.ui.fx.GlassShade
import de.wetterpro.android.ui.fx.RainSim
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Tropfensimulation: Menge, Rückzug an den Rand, Austrocknen und Rechenzeit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = WetterProApp::class)
class RainSimTest {
    private val out = File("build/shots/rain").apply { mkdirs() }
    private fun covered(b: Bitmap, x0: Float, x1: Float): Float { var n = 0; var t = 0; for (y in 0 until b.height step 3) for (x in (b.width * x0).toInt() until (b.width * x1).toInt() step 3) { t++; if (b.getPixel(x, y) ushr 24 > 110) n++ }; return n.toFloat() / t }
    private fun Bitmap.save(n: String) = File(out, n).outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun regenLaeuftUndZiehtSichZurueck() { val s = RainSim(411f, 914f, 5); val m = Bitmap.createBitmap(s.mw, s.mh, Bitmap.Config.ARGB_8888)
        repeat(30 * 6) { s.step(1 / 30f, .8f, 0f) }; val t = System.nanoTime(); s.draw(m); println("Zeichnen ${(System.nanoTime() - t) / 1e6} ms, ${s.count} Tropfen"); m.save("voll.png"); val full = covered(m, .15f, .85f)
        val o = Bitmap.createBitmap(s.mw, s.mh, Bitmap.Config.ARGB_8888); val bg = BitmapFactory.decodeResource(ApplicationProvider.getApplicationContext<WetterProApp>().resources, R.drawable.bg_rain, BitmapFactory.Options().apply { inScaled = false }); val px = IntArray(bg.width * bg.height); bg.getPixels(px, 0, bg.width, 0, 0, bg.width, bg.height)
        val g = GlassShade(s.mw, s.mh); g.shade(m, px, bg.width, bg.height, o); val t2 = System.nanoTime(); g.shade(m, px, bg.width, bg.height, o); println("Brechung ${(System.nanoTime() - t2) / 1e6} ms"); o.save("android10.png")
        repeat(30 * 14) { s.step(1 / 30f, .8f, 1f) }; s.draw(m); m.save("ruhig.png"); val mid = covered(m, .15f, .85f); val rim = covered(m, 0f, .07f)
        println("voll $full, Mitte danach $mid, Rand danach $rim"); assertTrue("genug Tropfen: $full", full in .025f..0.35f); assertTrue("Mitte frei: $mid", mid < full * .25f); assertTrue("Rand bleibt nass: $rim", rim > mid * 2)
        repeat(30 * 30) { s.step(1 / 30f, 0f, 1f) }; assertTrue("trocknet ganz ab", s.empty) }

    @Test fun bildfolge() { if (System.getenv("WP_FRAMES") == null) return; val s = RainSim(411f, 914f, 9); val m = Bitmap.createBitmap(s.mw, s.mh, Bitmap.Config.ARGB_8888); File(out, "f").mkdirs()
        for (i in 0 until 30 * 14) { val t = i / 30f; val calm = ((t - 7f) / 2.5f).coerceIn(0f, 1f); s.step(1 / 30f, .75f, calm, .3f); s.draw(m); m.save("f/%04d.png".format(i)) } }
}
