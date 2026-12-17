package de.wetterpro.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.test.core.app.ApplicationProvider
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.settings.FxLevel
import de.wetterpro.android.ui.fx.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Regen auf der Scheibe: Shader übersetzt unter Android, Bedienung geht durch, Ebene räumt sich auf. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = WetterProApp::class, qualifiers = "w411dp-h800dp-xhdpi")
class GlassTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun shaderLaeuftUnterAndroid() { val ctx = ApplicationProvider.getApplicationContext<WetterProApp>(); val src = ctx.assets.open("fx/drops.agsl").bufferedReader().use { it.readText() }.lineSequence().joinToString("\n") { it.substringBefore("//") }
        val s = RuntimeShader(src); val sim = RainSim(411f, 800f, 3); repeat(150) { sim.step(1 / 30f, 1f, 0f) }; val map = Bitmap.createBitmap(sim.mw, sim.mh, Bitmap.Config.ARGB_8888); sim.draw(map)
        val bg = BitmapFactory.decodeResource(ctx.resources, R.drawable.bg_sunset, BitmapFactory.Options().apply { inScaled = false }); val w = 1080; val h = 990
        s.setInputShader("content", BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)); s.setInputBuffer("map", BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }); s.setFloatUniform("k", map.width / w.toFloat()); s.setFloatUniform("px", 2.6f); s.setFloatUniform("vis", 1f); s.setFloatUniform("size", w.toFloat(), h.toFloat())
        assertNotNull(android.graphics.RenderEffect.createRuntimeShaderEffect(s, "content")) }

    @Test fun bedienungGehtDurch() { var taps = 0; val rain = mutableStateOf<RainLook?>(RainLook(1f, true)); rule.mainClock.autoAdvance = false
        rule.setContent { RainGlass(rain.value, 1, true) { Box(Modifier.fillMaxSize().clickable { taps++ }) { Image(painterResource(R.drawable.bg_rain), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Text("Antippen") } } }
        repeat(220) { rule.mainClock.advanceTimeBy(32); Thread.sleep(6); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }; runCatching { rule.onRoot().captureRoboImage("build/shots/glas_robolectric.png") }.onFailure { println("Aufnahme: $it") }; rule.onNodeWithText("Antippen").performTouchInput { click() }; rule.mainClock.advanceTimeBy(100); assertEquals(1, taps); rain.value = null; repeat(20) { rule.mainClock.advanceTimeByFrame(); Thread.sleep(4) }; rule.onNodeWithText("Antippen").performTouchInput { click() }; rule.mainClock.advanceTimeBy(100); assertEquals(2, taps) }

    @Test fun regenNurBeiEchtemRegen() { val now = 1_800_000_000_000L; fun w(c: Condition, mm: Double? = null, age: Long = 0) = Weather("open-meteo", now - age, "Europe/Berlin", Hour(0, c, precip = mm, wind = 20.0, windDir = 270.0), emptyList(), emptyList())
        assertNull(rainAmount(w(Condition.CLEAR), now)); assertNull(rainAmount(w(Condition.SNOW), now)); assertNull("veraltete Daten", rainAmount(w(Condition.RAIN, 2.0, 4 * 3600_000L), now)); assertNull(rainAmount(null))
        assertTrue(rainAmount(w(Condition.HEAVY_RAIN, 8.0), now)!! > rainAmount(w(Condition.RAIN, 1.0), now)!!); assertTrue(rainAmount(w(Condition.RAIN, 1.0), now)!! > rainAmount(w(Condition.DRIZZLE, .2), now)!!)
        val fresh = w(Condition.RAIN, 1.0).copy(fetchedAt = System.currentTimeMillis()); assertNull(glassLook(FxLevel.OFF, true, Demo.REGEN, fresh)); assertFalse(glassLook(FxLevel.SOFT, true, null, fresh)!!.burst); assertTrue(glassLook(FxLevel.FULL, true, null, fresh)!!.burst); assertNull(glassLook(FxLevel.FULL, false, null, fresh)); assertNull(glassLook(FxLevel.FULL, true, Demo.HEITER, fresh)); assertTrue("Westwind treibt nach rechts", glassLook(FxLevel.FULL, true, null, fresh)!!.lean > 0) }

    /** Bilder der Ebenen zu Beginn und in der ruhigen Phase über einer echten Seite. */
    private fun shot(name: String, d: Demo, frames: Int) { rule.mainClock.autoAdvance = false; val b = android.graphics.BitmapFactory.decodeFile(System.getenv("WP_PAGE") ?: return)
        rule.setContent { AirGlass(airLook(FxLevel.FULL, true, d, null), 1, true, androidx.compose.ui.unit.Dp(78f), false) { RainGlass(glassLook(FxLevel.FULL, true, d, null), 1, true) { FrostGlass(frostAmount(FxLevel.FULL, true, d, null), true, 1, true) { Image(androidx.compose.ui.graphics.painter.BitmapPainter(b.asImageBitmap()), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } } } }
        repeat(frames) { rule.mainClock.advanceTimeBy(32); Thread.sleep(3); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (it == 190) rule.onRoot().captureRoboImage("build/shots/fx_${name}_voll.png") }; rule.onRoot().captureRoboImage("build/shots/fx_${name}_ruhig.png") }
    @Test @Config(qualifiers = "w411dp-h913dp-xhdpi") fun bildSchnee() = shot("schnee", Demo.SCHNEE, 520)
    @Test @Config(qualifiers = "w411dp-h913dp-xhdpi") fun bildFrost() = shot("frost", Demo.FROST, 520)
    @Test @Config(qualifiers = "w411dp-h913dp-xhdpi") fun bildHagel() = shot("hagel", Demo.HAGEL, 520)
    @Test @Config(qualifiers = "w411dp-h913dp-xhdpi") fun bildNebel() = shot("nebel", Demo.NEBEL, 520)
    @Test @Config(sdk = [31], qualifiers = "w411dp-h913dp-xhdpi") fun bildFrostAndroid12() = shot("frost31", Demo.FROST, 200)

    @Test fun schneeHagelFrostNurBeiPassendenDaten() { fun w(c: Condition, t: Double? = 5.0, hail: Boolean? = null, age: Long = 0) = Weather("open-meteo", System.currentTimeMillis() - age, "Europe/Berlin", Hour(0, c, temp = t, wind = 20.0, windDir = 270.0, hail = hail), emptyList(), emptyList())
        val f = FxLevel.FULL
        assertNull(airLook(f, true, null, w(Condition.RAIN))); assertNull(airLook(f, true, null, w(Condition.THUNDER))); assertTrue(airLook(f, true, null, w(Condition.THUNDER, hail = true))!!.hail > 0); assertTrue(airLook(f, true, null, w(Condition.HEAVY_SNOW))!!.snow > airLook(f, true, null, w(Condition.SNOW))!!.snow); assertTrue(airLook(f, true, null, w(Condition.FOG))!!.fog > 0)
        assertNull(airLook(f, true, null, w(Condition.SNOW, age = 4 * 3600_000L))); assertNull(airLook(FxLevel.OFF, true, Demo.SCHNEE, null)); assertNull(airLook(f, false, null, w(Condition.SNOW)))
        assertNull(frostAmount(f, true, null, w(Condition.CLEAR, 0.0))); assertNull(frostAmount(f, true, null, w(Condition.CLEAR, null))); assertTrue(frostAmount(f, true, null, w(Condition.CLEAR, -12.0))!! > frostAmount(f, true, null, w(Condition.CLEAR, -3.0))!!); assertNotNull(frostAmount(f, true, null, w(Condition.FREEZING_RAIN, 0.0)))
        assertEquals(true, Condition.hail(96)); assertEquals(true, Condition.hail(99)); assertEquals(false, Condition.hail(95)); assertNull(Condition.hail(null)) }

    @Test fun luftRaeumtSichAuf() { val s = AirSim(411f, 900f, 4); s.ground = 820f; repeat(300) { s.step(1 / 30f, 1f, 1f, 0f, .2f, 0f) }; assertTrue("Flocken ${s.flakesOn}", s.flakesOn > 100); assertTrue("Hagel ${s.stonesOn}", s.stonesOn > 15); assertTrue("Auflage ${s.heapMax}", s.heapMax > 6f); repeat(750) { s.step(1 / 30f, 1f, 0f, 1f, .2f, 0f) }; assertTrue("ruhige Phase: ${s.flakesOn}", s.flakesOn < 45); repeat(1500) { s.step(1 / 30f, 0f, 0f, 1f, 0f, 0f) }; assertTrue("Rest: ${s.flakesOn} Flocken, ${s.stonesOn} Hagel, ${s.heapMax}", s.empty) }

    @Test fun vorschauLeiste() { var got: Demo? = Demo.REGEN; rule.setContent { de.wetterpro.android.ui.theme.WetterProTheme { de.wetterpro.android.ui.DemoBar(Demo.SCHNEE) { got = it } } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/fx_leiste.png"); rule.onNodeWithText("Frost").performTouchInput { click() }; rule.waitForIdle(); assertEquals(Demo.FROST, got); rule.onNodeWithText("Beenden").performTouchInput { click() }; rule.waitForIdle(); assertNull(got) }
}
