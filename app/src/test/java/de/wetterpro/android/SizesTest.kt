package de.wetterpro.android

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.domain.*
import de.wetterpro.android.ui.*
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.screens.*
import de.wetterpro.android.ui.theme.WetterProTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Verschiedene Displaygrößen, große Schrift und vollständig fehlende Werte: nichts darf abstürzen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = WetterProApp::class)
class SizesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val now = System.currentTimeMillis() / 1000; private val day = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toEpochDay()
    private val place = Place(1, "Garmisch-Partenkirchen", "Bayern", "Deutschland", "DE", 47.49, 11.09, 708.0)
    private val full = Hour(now / 3600 * 3600, Condition.PARTLY, true, -12.4, -17.0, -14.0, 62.0, 1018.0, 100.0, 12.4, 3.0, 112.0, 138.0, 225.0, 50.0, 800.0, 3.0)
    private val rich = Bundle(Weather("open-meteo", now * 1000, "Europe/Berlin", full, (0..30).map { full.copy(time = full.time + it * 3600, temp = -12.0 + it) }, (0L..4).map { Day(day + it, Condition.entries[(it * 3 + 2).toInt()], -12.0, 21.0, 100.0, 45.6, 112.0, 138.0, 225.0, 8.5, 3.0, now - 9000, now + 9000, 34.0) }), AirQuality(0, 42, 8.0, 12.0, 60.0, 20.0),
        Pollen(0, (0L..4).map { PollenDay(day + it, mapOf(PollenType.BIRKE to PollenValue(PollenLevel.entries[it.toInt()], it.toInt(), "Test", "DWD"), PollenType.GRAESER to PollenValue(PollenLevel.LOW, 2, "Test", "DWD"))) }), Snow(0, "Europe/Berlin", 708.0, 112.0, 14.0, 22.0, 30.0, 1200.0, 900.0, true, (0L..29).map { SnowDay(day - 29 + it, it * 4.0, 2.0) }, (0L..4).map { SnowDay(day + it, 112.0 + it, 14.0, 80.0, Condition.SNOW) }, emptyList(), true, 1.0, 20.0, 1500.0, -8.0, 60.0, 3000.0), Alerts(0, "DWD", listOf(Alert("1", "Sturm", "Amtliche UNWETTERWARNUNG vor ORKANARTIGEN BÖEN", 3, now, now + 9000, "Test", "Test", "Test", "DWD"))), Terrain(LandType.MOUNTAINS, 47.49, 11.09, 0))
    private val leer = Bundle(Weather("open-meteo", now * 1000, "Europe/Berlin", Hour(now), listOf(Hour(now / 3600 * 3600), Hour(now / 3600 * 3600 + 3600)), listOf(Day(day))), null, Pollen(0, emptyList()), Snow(0, "Europe/Berlin", null, null, null, null, null, null, null, false, emptyList(), emptyList(), emptyList(), false), null)
    private fun run(n: String, b: Bundle, font: Float = 1f, only: String? = null) { val app = ApplicationProvider.getApplicationContext<WetterProApp>(); val vm = MainViewModel(app); val st = AppState(Settings(loaded = true), listOf(place), place, b, true); val cur = androidx.compose.runtime.mutableStateOf("home")
        rule.setContent { val d = LocalDensity.current; WetterProTheme { CompositionLocalProvider(LocalDensity provides Density(d.density, font), LocalChrome provides Chrome({}, {}, {}, {}, {}, true, 84.dp, place.name, false)) { Box { when (cur.value) { "home" -> HomeScreen(st, LoadState(), vm) {}; "hourly" -> HourlyScreen(st); "forecast" -> ForecastScreen(st) {}; "day" -> DayScreen(st, day); "details" -> DetailsScreen(st) {}; "pollen" -> PollenScreen(st) {}; "snow" -> SnowScreen(st) {}; "stations" -> StationsScreen(st); "alerts" -> AlertsScreen(st, vm) {}; "settings" -> SettingsScreen(st, vm) {} } } } } }
        for (p in listOf("home", "hourly", "forecast", "day", "details", "pollen", "snow", "stations", "alerts", "settings")) { if (only != null && p !in only) continue; cur.value = p; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/size_${n}_$p.png") } }
    @Test @Config(qualifiers = "w320dp-h1900dp-xhdpi") fun klein() = run("320", rich)
    @Test @Config(qualifiers = "w360dp-h1900dp-xhdpi") fun mittel() = run("360", rich)
    @Test @Config(qualifiers = "w411dp-h1900dp-xhdpi") fun normal() = run("411", rich)
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun grosseSchrift() = run("font", rich, 1.6f)
    @Test @Config(qualifiers = "w800dp-h1280dp-mdpi") fun tablet() = run("tablet", rich)
    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun quer() = run("quer", rich)
    @Test @Config(qualifiers = "w411dp-h1900dp-xhdpi") fun allesFehlt() = run("leer", leer)
}
