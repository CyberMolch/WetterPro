package de.wetterpro.android

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.data.settings.ThemeMode
import de.wetterpro.android.domain.Dates
import de.wetterpro.android.ui.*
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.screens.*
import de.wetterpro.android.ui.theme.WetterProTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Rendert alle Seiten mit ECHTEN Live-Daten. Aufruf: WP_LIVE=Berlin ./gradlew testDebugUnitTest --tests '*LiveScreens*' */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2700dp-xhdpi", application = WetterProApp::class)
class LiveScreensTest(private val name: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun p() = listOf("home", "hourly", "forecast", "day", "details", "pollen", "snow", "stations", "alerts", "places", "settings", "more", "sources", "privacy", "about", "onboarding", "home_light", "settings_light", "snow_light").map { arrayOf<Any>(it) }
        val PLACES = mapOf("Berlin" to Place(name = "Berlin", admin = "Berlin", country = "Deutschland", countryCode = "DE", lat = 52.5244, lon = 13.4105, elevation = 38.0), "Garmisch" to Place(name = "Garmisch-Partenkirchen", admin = "Bayern", country = "Deutschland", countryCode = "DE", lat = 47.4921, lon = 11.0958, elevation = 708.0),
            "Innsbruck" to Place(name = "Innsbruck", admin = "Tirol", country = "Österreich", countryCode = "AT", lat = 47.2627, lon = 11.3945, elevation = 574.0), "Davos" to Place(name = "Davos", admin = "Graubünden", country = "Schweiz", countryCode = "CH", lat = 46.8043, lon = 9.8372, elevation = 1560.0), "Tokio" to Place(name = "Tokio", admin = "Tokio", country = "Japan", countryCode = "JP", lat = 35.6895, lon = 139.6917, elevation = 44.0))
        var cached: Pair<Place, Bundle>? = null
    }
    @Before fun live() = assumeTrue(System.getenv("WP_LIVE") != null)

    @OptIn(ExperimentalRoborazziApi::class)
    @Test fun screen() {
        val app = ApplicationProvider.getApplicationContext<Application>() as WetterProApp; val g = app.graph
        val (place, b) = cached ?: runBlocking { val id = g.repo.add(PLACES.getValue(System.getenv("WP_LIVE")!!)); val p = g.repo.place(id)!!; println("ERRORS " + g.repo.refresh(p, true)); (p to g.repo.bundle(id).first()).also { cached = it } }
        println("$name weather=${b.weather != null} pollen=${b.pollen?.sources} snow=${b.snow?.stations?.size} alerts=${b.alerts?.items?.size} air=${b.air?.aqi}")
        val light = name.endsWith("_light"); val s = Settings(theme = if (light) ThemeMode.LIGHT else ThemeMode.DARK, loaded = true); val st = AppState(s, listOf(place, place.copy(id = 99, name = "Annaburg", admin = "Sachsen-Anhalt", favorite = true)), place, b, true); val vm = MainViewModel(app); val day = Dates.today(b.weather!!.zone) + 1
        val content: @Composable () -> Unit = { when (name.removeSuffix("_light")) { "home" -> HomeScreen(st, LoadState(), vm) {}; "hourly" -> HourlyScreen(st); "forecast" -> ForecastScreen(st) {}; "day" -> DayScreen(st, day); "details" -> DetailsScreen(st) {}; "pollen" -> PollenScreen(st) {}; "snow" -> SnowScreen(st) {}; "stations" -> StationsScreen(st); "alerts" -> AlertsScreen(st, vm) {}; "places" -> PlacesScreen(st, vm) {}; "settings" -> SettingsScreen(st, vm) {}; "more" -> MoreScreen {}; "sources" -> SourcesScreen(); "privacy" -> PrivacyScreen(); "about" -> AboutScreen(vm); else -> OnboardingScreen(vm) } }
        rule.setContent { WetterProTheme(s.theme) { CompositionLocalProvider(LocalChrome provides Chrome({}, {}, {}, {}, {}, b.alerts?.active()?.isNotEmpty() == true, 24.dp, place.name, false)) { Box { content() } } } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/${System.getenv("WP_LIVE")}_$name.png")
    }
}
