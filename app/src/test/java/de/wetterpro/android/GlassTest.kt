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
}
