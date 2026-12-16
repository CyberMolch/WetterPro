package de.wetterpro.android

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.domain.Fmt
import de.wetterpro.android.ui.AppState
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.screens.FiveDays
import de.wetterpro.android.ui.theme.WetterProTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Effekte zu festen Zeitpunkten und Saisonspalten je Monat. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = WetterProApp::class, qualifiers = "w411dp-h1500dp-xhdpi")
class MotionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val chrome = Chrome({}, {}, {}, {}, {}, true, 24.dp, "Berlin", true)
    private val clock = mutableFloatStateOf(0f)

    @Test fun symbole() { rule.setContent { WetterProTheme { CompositionLocalProvider(LocalChrome provides chrome, LocalTime provides clock) { Column(Modifier.background(Color(0xFF12263F))) { Condition.entries.filter { it != Condition.UNKNOWN }.chunked(5).forEach { r -> Row { r.forEach { WxIcon(it, true, 80.dp) } } }; Row { listOf(Condition.CLEAR, Condition.PARTLY, Condition.SHOWERS).forEach { WxIcon(it, false, 80.dp) } } } } } }
        for (t in listOf(1.3f, 2.1f)) { clock.floatValue = t; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/motion_icons_$t.png") } }

    @Test fun himmel() { rule.setContent { WetterProTheme { CompositionLocalProvider(LocalChrome provides chrome, LocalTime provides clock) { Column { Scene.entries.chunked(3).forEach { r -> Row(Modifier.height(190.dp)) { r.forEach { s -> Box(Modifier.weight(1f).fillMaxHeight()) { Image(painterResource(s.res), null, Modifier.fillMaxSize(), alignment = androidx.compose.ui.Alignment.BottomCenter, contentScale = ContentScale.Crop); SceneEffects(SceneSpec(s, false), true, wind = 45.0, windDir = 250.0) } } } } } } } }
        for (t in listOf(4f, 12.35f)) { clock.floatValue = t; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/motion_sky_$t.png") } }

    private fun row(month: Int): String { val day = LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toEpochDay(); val w = Weather("open-meteo", 0, "Europe/Berlin", Hour(0), emptyList(), (0L..4).map { Day(day + it, Condition.PARTLY, 3.0, 9.0, 40.0, 1.2, 12.0, 20.0, 225.0) })
        val b = Bundle(w, null, Pollen(0, (0L..4).map { PollenDay(day + it, mapOf(PollenType.BIRKE to PollenValue(PollenLevel.MODERATE, 3, "Test", "DWD"))) }), Snow(0, "Europe/Berlin", 38.0, 4.0, 0.0, 0.0, 0.0, null, null, false, emptyList(), (0L..4).map { SnowDay(day + it, 4.0, 0.0) }, emptyList(), true), null); val p = Place(1, "Berlin", lat = 52.5, lon = 13.4); val st = AppState(Settings(loaded = true), listOf(p), p, b, true)
        rule.setContent { WetterProTheme { CompositionLocalProvider(LocalChrome provides chrome, LocalTime provides clock) { Box(Modifier.background(Color(0xFF050F20)).padding(12.dp)) { FiveDays(st, w, Fmt(st.settings), {}, season = LocalDate.of(2027, month, 15).toEpochDay()) } } } }; rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/season_$month.png")
        val all = StringBuilder(); fun walk(n: androidx.compose.ui.semantics.SemanticsNode) { n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { all.append(it).append('|') }; n.children.forEach(::walk) }; walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()); return all.toString() }
    private fun check(m: Int, pollen: Boolean, snow: Boolean) { val s = row(m); assertEquals("Pollen im Monat $m", pollen, "Pollen" in s); assertEquals("Schnee im Monat $m", snow, "Schneehöhe" in s) }
    @Test fun dezember() = check(12, pollen = false, snow = true)
    @Test fun maerz() = check(3, pollen = true, snow = true)
    @Test fun juli() = check(7, pollen = true, snow = false)
}
