package de.wetterpro.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import de.wetterpro.android.widget.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Rendert alle fünf Widgets mit Live-Daten (auch Grundlage der Vorschaubilder). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = WetterProApp::class)
class WidgetRenderTest {
    @OptIn(ExperimentalGlanceApi::class)
    @Test fun widgets() { assumeTrue(System.getenv("WP_LIVE") != null)
        val app = ApplicationProvider.getApplicationContext<WetterProApp>(); val g = app.graph
        runBlocking { val id = g.repo.add(LiveScreensTest.PLACES.getValue(System.getenv("WP_LIVE")!!)); g.settings.update { it.copy(placeId = id) }; g.repo.refresh(g.repo.place(id)!!, true) }
        fun render(n: String, w: GlanceAppWidget, dw: Int, dh: Int) { val rv = runBlocking { w.compose(app, size = DpSize(dw.dp, dh.dp)) }; val d = app.resources.displayMetrics.density; val pw = (dw * d).toInt(); val ph = (dh * d).toInt()
            val f = FrameLayout(app); val v = rv.apply(app, f); f.addView(v); f.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); f.layout(0, 0, pw, ph)
            val b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, pw * 1f, ph * 1f, 24 * d, 24 * d, android.graphics.Path.Direction.CW) }); f.draw(c); File("build/shots").mkdirs(); File("build/shots/widget_$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; assertTrue(f.childCount == 1) }
        render("current", CurrentWidget(), 172, 172); render("short", ShortWidget(), 360, 172); render("forecast", ForecastWidget(), 360, 264); render("pollen", PollenWidget(), 172, 172); render("snow", SnowWidget(), 172, 172)
    }
}
