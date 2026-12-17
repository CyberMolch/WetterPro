package de.wetterpro.android

import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.remote.LandscapeSource
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.domain.*
import de.wetterpro.android.ui.*
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.hero.*
import de.wetterpro.android.ui.screens.HomeScreen
import de.wetterpro.android.ui.theme.WetterProTheme
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Dynamischer Kopfbereich: Landschaft aus Geodaten, Bildauswahl nach Manifest, Tageszeit, Ersatz bei fehlenden Daten. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = WetterProApp::class, qualifiers = "w411dp-h520dp-xhdpi")
class HeroTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<WetterProApp>()
    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream(n)!!.bufferedReader().readText()
    private fun id(path: String) = app.resources.getIdentifier(path.substringAfterLast('/').substringBefore('.'), "drawable", app.packageName)

    /** 52 echte Orte mit echten Höhenwerten (Copernicus DEM). Der Name dient nur der Beschriftung. */
    @Test fun landschaftAnEchtenOrten() { val assets = Assets(app); val src = LandscapeSource(app, app.graph.http, assets); val bad = ArrayList<String>()
        for (l in res("landschaft_orte.tsv").lines().filter { it.isNotBlank() }) { val (n, la, lo, want, e) = l.split('\t'); val lat = la.toDouble(); val lon = lo.toDouble(); val (c, s) = src.water(lat, lon); val pop = assets.bigCityAt(lat, lon); val got = Landscape.fromMap(c, s, pop) ?: Landscape.fromRelief(e.split(',').map { it.toDouble() }, pop)
            println("LAND %-16s %-10s Küste %.1f See %.1f Stadt %d".format(n, got, c, s, pop)); if (got?.name != want) bad += "$n: $got statt $want (Küste ${"%.1f".format(c)}, See ${"%.1f".format(s)}, $pop)" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
    @Test fun hoeheAlleinEntscheidetNicht() { val hoch = List(99) { 1600.0 + it % 5 }; assertEquals("Hochebene ist kein Gebirge", LandType.FLATLAND, Landscape.fromRelief(hoch, 0)); val tal = List(99) { if (it < 15) 700.0 else 700.0 + (it % 14) * 90 }; assertEquals(LandType.MOUNTAINS, Landscape.fromRelief(tal, 0)); assertNull("zu wenige Höhenwerte", Landscape.fromRelief(List(99) { if (it < 40) 100.0 else null }, 0)); assertEquals(99, Landscape.points(51.0, 13.0).size)
        val t = Terrain(LandType.HILLS, 51.0, 13.0, 0); assertTrue(t.fits(51.01, 13.0)); assertFalse("anderer Ort", t.fits(51.1, 13.0)) }

    /** Jede Datei des Manifests ist eingebaut, in Originalgröße und der richtigen Variante bzw. Wetterlage zugeordnet. */
    @Test fun manifestVollstaendig() { val m = Json.parseToJsonElement(res("asset_manifest.json")).jsonObject; var n = 0
        fun size(r: Int) = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }.also { BitmapFactory.decodeResource(app.resources, r, it) }.let { it.outWidth to it.outHeight }
        for ((k, v) in m["backgrounds"]!!.jsonObject) for (x in Variant.entries) { val r = id(v.jsonObject[x.name.lowercase()]!!.jsonPrimitive.content); val p = PHOTOS.getValue(LandType.valueOf(k.uppercase())).getValue(x); assertTrue(r != 0); assertEquals("$k $x", r, p.res); assertEquals(768 to 340, size(r)); assertEquals(768 to 340, size(p.mask)); n++ }
        for ((k, v) in m["hero_illustrations"]!!.jsonObject) { val a = HeroArtwork.entries.single { it.key == k }; assertEquals(k, id(v.jsonPrimitive.content), a.res); assertEquals(400 to 320, size(a.res)); n++ }; assertEquals(44, n)
        val map = m["condition_mapping"]!!.jsonObject; val names = mapOf(Condition.CLEAR to "clear", Condition.MOSTLY_CLEAR to "partly_cloudy", Condition.PARTLY to "partly_cloudy", Condition.CLOUDY to "mostly_cloudy", Condition.OVERCAST to "overcast", Condition.FOG to "fog", Condition.DRIZZLE to "drizzle", Condition.RAIN to "rain", Condition.HEAVY_RAIN to "heavy_rain", Condition.SHOWERS to "rain_showers", Condition.FREEZING_RAIN to "freezing_rain", Condition.SLEET to "sleet", Condition.SNOW to "snow", Condition.SNOW_SHOWERS to "light_snow", Condition.HEAVY_SNOW to "heavy_snow", Condition.THUNDER to "thunderstorm", Condition.UNKNOWN to "unknown")
        for (c in Condition.entries) for (day in listOf(true, false)) { val e = map[names.getValue(c)]!!; val want = if (e is JsonObject) e[if (day) "day" else "night"]!!.jsonPrimitive.content else e.jsonPrimitive.contentOrNull; assertEquals("$c $day", want, heroFor(Hour(0, c, wind = 10.0, temp = 5.0), day)?.key) } }
    @Test fun windFrostHagel() { fun h(c: Condition, wind: Double? = null, gust: Double? = null, t: Double? = 5.0, hail: Boolean? = null) = heroFor(Hour(0, c, wind = wind, gust = gust, temp = t, hail = hail), true)
        assertEquals(HeroArtwork.WIND, h(Condition.PARTLY, 42.0)); assertEquals(HeroArtwork.WIND, h(Condition.OVERCAST, 25.0, 70.0)); assertEquals("Regen geht vor", HeroArtwork.RAIN, h(Condition.RAIN, 60.0)); assertEquals(HeroArtwork.PARTLY_DAY, h(Condition.PARTLY, 30.0, 50.0)); assertEquals(HeroArtwork.FROST, h(Condition.CLEAR, t = -11.0)); assertEquals(HeroArtwork.CLEAR_DAY, h(Condition.CLEAR, t = -5.0)); assertEquals(HeroArtwork.HAIL, h(Condition.THUNDER, hail = true)); assertEquals(HeroArtwork.THUNDERSTORM, h(Condition.THUNDER, hail = false)); assertNull(h(Condition.UNKNOWN, 80.0, 90.0, -20.0)) }

    @Test fun tageszeitFolgtDenSonnenzeiten() { val z = ZoneId.of("Europe/Berlin"); fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 17, h, m, 0, 0, z).toEpochSecond()
        val d = LocalDate.of(2026, 12, 17).toEpochDay()
        val w = Weather("open-meteo", 0, "Europe/Berlin", Hour(0), emptyList(), listOf(Day(d, sunrise = at(8, 8), sunset = at(15, 57)))); fun l(h: Int, m: Int, x: Weather? = w) = lightAt(x, 51.73, 13.04, at(h, m))
        assertEquals(Phase.NIGHT, l(3, 0).phase); assertEquals(Phase.DAWN, l(7, 45).phase); assertFalse(l(7, 45).day); assertEquals(Phase.SUNRISE, l(8, 20).phase); assertTrue(l(8, 20).day); assertEquals(Phase.DAY, l(12, 0).phase); assertEquals(Phase.SUNSET, l(15, 40).phase); assertEquals(Phase.DUSK, l(16, 10).phase); assertFalse(l(16, 10).day); assertEquals(Phase.NIGHT, l(17, 30).phase)
        assertEquals(0f, l(12, 0).warm, .01f); assertEquals(0f, l(12, 0).dark, .01f); assertEquals(1f, l(0, 30).dark, .01f); assertTrue(l(15, 55).warm > .8f); var last = -1f; for (m in 0..120 step 5) { val x = l(15, 0).let { lightAt(w, 51.73, 13.04, at(15, 0) + m * 60).dark }; assertTrue("dunkelt stetig", x >= last - .001f); last = x }
        // Ohne oder mit unbrauchbaren Sonnenzeiten wird gerechnet
        val none = w.copy(days = listOf(Day(d))); assertEquals(Phase.DAY, l(12, 0, none).phase); assertEquals(Phase.NIGHT, l(22, 0, none).phase); assertEquals(Phase.SUNSET, l(15, 40, none).phase); assertEquals(Phase.DAY, l(12, 0, null).phase); val odd = w.copy(days = listOf(Day(d, sunrise = at(16, 0), sunset = at(8, 0)))); assertEquals(Phase.DAY, l(12, 0, odd).phase)
        // Polarnacht und Polartag, Zeitzone des Ortes
        val dec = at(12, 0); assertFalse(lightAt(null, 78.2, 15.6, dec).day); assertTrue(lightAt(null, 78.2, 15.6, ZonedDateTime.of(2026, 6, 21, 1, 0, 0, 0, z).toEpochSecond()).day); assertFalse("Sydney um 1 Uhr nachts", lightAt(null, -33.87, 151.2, ZonedDateTime.of(2026, 12, 17, 1, 0, 0, 0, ZoneId.of("Australia/Sydney")).toEpochSecond()).day) }

    @Test fun bildvariante() { val day = Light(Phase.DAY, true, 0f, 0f); val night = Light(Phase.NIGHT, false, 0f, 1f); fun v(c: Condition, l: Light, snow: Boolean = false, land: LandType? = LandType.COAST) = backdrop(land, c, l, snow, Scene.RAIN)
        assertEquals(Variant.DAY, v(Condition.PARTLY, day).variant); assertEquals(Variant.NIGHT, v(Condition.CLEAR, night).variant); for (c in listOf(Condition.OVERCAST, Condition.DRIZZLE, Condition.RAIN, Condition.HEAVY_RAIN, Condition.THUNDER, Condition.FOG, Condition.SNOW)) { assertEquals("$c", Variant.OVERCAST, v(c, day).variant); val n = v(c, night); assertEquals(Variant.OVERCAST, n.variant); assertEquals("Nachtfarbe", 1f, n.night, .01f) }
        assertEquals("Schneefall allein ist keine Schneedecke", Variant.OVERCAST, v(Condition.HEAVY_SNOW, day, false).variant); assertEquals(Variant.WINTER, v(Condition.CLEAR, day, true).variant); assertEquals(1f, v(Condition.CLEAR, night, true).night, .01f); assertNull("unbekannte Landschaft", v(Condition.CLEAR, day, land = null).photo)
        val now = System.currentTimeMillis(); fun s(d: Double?, at: Long = now) = Snow(at, "Europe/Berlin", 100.0, d, null, null, null, null, null, false, emptyList(), emptyList(), emptyList(), true)
        assertTrue(snowCover(s(5.0))); assertFalse(snowCover(s(0.0))); assertFalse("fehlend ist nicht null und nicht Schnee", snowCover(s(null))); assertFalse(snowCover(null)); assertFalse("veraltet", snowCover(s(20.0, now - 48 * 3600_000L))) }

    // ------------------------------------------------------------ Bilder der echten Startseite (feste Ebene, ohne Grafikchip)
    private val now = System.currentTimeMillis() / 1000; private val today = LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay()
    private fun state(name: String, land: LandType?, h: Hour?, rise: Long, set: Long, snow: Double?): AppState { val p = Place(1, name, lat = 51.0, lon = 13.0)
        val w = h?.let { Weather("open-meteo", now * 1000, "Europe/Berlin", it, listOf(it), (0L..4).map { i -> Day(today + i, it.cond, (it.temp ?: 0.0) - 3, (it.temp ?: 0.0) + 4, 20.0, 0.4, 14.0, 25.0, 225.0, sunrise = rise + i * 86400, sunset = set + i * 86400) }) }
        return AppState(Settings(loaded = true), listOf(p), p, Bundle(w, null, null, Snow(now * 1000, "Europe/Berlin", 100.0, snow, 0.0, 0.0, 0.0, null, null, false, emptyList(), emptyList(), emptyList(), true), null, land?.let { Terrain(it, 51.0, 13.0, 0) }), true) }
    @Test fun startseiten() { val day = now - 10800 to now + 10800; val night = now - 43200 to now - 18000; val sunset = now - 28800 to now + 600; fun hr(c: Condition, t: Double, wind: Double = 14.0) = Hour(now, c, true, t, t - 2, 2.0, 70.0, 1018.0, 20.0, 0.0, null, wind, wind + 8, 225.0, 50.0, 9000.0, 2.0)
        val all = listOf("annaburg_sonne" to state("Annaburg", LandType.FLATLAND, hr(Condition.CLEAR, 21.0), day.first, day.second, 0.0), "annaburg_regen" to state("Annaburg", LandType.FLATLAND, hr(Condition.RAIN, 12.0), day.first, day.second, 0.0), "karpacz_schnee" to state("Karpacz", LandType.MOUNTAINS, hr(Condition.SNOW, -3.0), day.first, day.second, 35.0), "karpacz_wolkig" to state("Karpacz", LandType.MOUNTAINS, hr(Condition.PARTLY, 8.0), day.first, day.second, 0.0),
            "warnemuende_wind" to state("Warnemünde", LandType.COAST, hr(Condition.CLOUDY, 15.0, 45.0), day.first, day.second, 0.0), "berlin_nacht" to state("Berlin", LandType.CITY, hr(Condition.CLEAR, 9.0), night.first, night.second, 0.0), "mueritz_abend" to state("Waren (Müritz)", LandType.LAKE, hr(Condition.PARTLY, 17.0), sunset.first, sunset.second, 0.0), "muenchen_schneenacht" to state("München", LandType.CITY, hr(Condition.OVERCAST, -4.0), night.first, night.second, 12.0),
            "harz_nebel" to state("Schierke", LandType.HILLS, hr(Condition.FOG, 4.0), day.first, day.second, 0.0), "kueste_regennacht" to state("Norderney", LandType.COAST, hr(Condition.HEAVY_RAIN, 11.0), night.first, night.second, 0.0), "ohne_landschaft" to state("Irgendwo", null, hr(Condition.CLEAR, 18.0), day.first, day.second, null), "ohne_wetter" to state("Irgendwo", LandType.LAKE, null, 0, 0, null))
        val cur = mutableStateOf(all[0].second); val vm = MainViewModel(app)
        rule.setContent { WetterProTheme { CompositionLocalProvider(LocalChrome provides Chrome({}, {}, {}, {}, {}, false, 24.dp, cur.value.place!!.name, false)) { Box { HomeScreen(cur.value, LoadState(), vm) {} } } } }
        for ((n, s) in all) { cur.value = s; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/hero_$n.png") }
        rule.onNodeWithText("Noch keine Wetterdaten").assertExists() }

    /** Alle 20 Illustrationen × Breiten × Temperaturen × längste Wettertexte: kein Text und kein Kasten wird berührt, nichts ragt hinaus. */
    @Test fun illustrationUeberlapptNichts() { val bad = ArrayList<String>(); var n = 0; var small = 999f
        rule.setContent { WetterProTheme { val m = androidx.compose.ui.text.rememberTextMeasurer(); val T = androidx.compose.material3.MaterialTheme.typography; val d = androidx.compose.ui.platform.LocalDensity.current.density
            for (font in listOf(1f, 1.3f)) CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d, font)) { for (max in listOf(288, 328, 352, 379, 400, 568)) for (t in listOf("7°", "21°", "-3°", "-12°", "104°")) for (c in listOf(Condition.CLEAR, Condition.PARTLY, Condition.FREEZING_RAIN, Condition.SNOW_SHOWERS)) for (a in HeroArtwork.entries) {
                val label = c.label(true); val (w, x, y) = de.wetterpro.android.ui.screens.heroSpot(a, max.dp, t, label, "Gefühlt wie -12°", "09:29 Uhr"); val L = x.value + w.value * a.box[0]; val O = y.value + w.value * .8f * a.box[1]; val R = x.value + w.value * a.box[2]; val U = y.value + w.value * .8f * a.box[3]; n++; small = minOf(small, w.value)
                val big = m.measure(t, T.displayLarge, density = androidx.compose.ui.unit.Density(d, font.coerceAtMost(1.1f))).size; val lab = m.measure(label, T.titleLarge).size; val sun = m.measure("09:29 Uhr", T.labelLarge).size; fun hit(l: Float, o: Float, r: Float, u: Float) = L < r - .5f && R > l + .5f && O < u - .5f && U > o + .5f
                val id = "$a $max $t $label font=$font: $L,$O,$R,$U"; if (hit(4f, 0f, 4f + big.width / d, big.height / d)) bad += "Temperatur $id"; if (hit(4f, big.height / d + 4, 4f + lab.width / d, big.height / d + lab.height / d)) bad += "Text $id"; if (hit(max + 12 - 56 - sun.width / d, 34f, max + 12f, 62f + 2 * maxOf(20f, sun.height / d))) bad += "Sonnenzeiten $id"
                if (L < 0 || R > max + 12.5f || O < -34 || U > 196) bad += "Rand $id" } } } }
        rule.waitForIdle(); println("PLATZ $n Kombinationen, kleinste Breite $small dp"); assertTrue(bad.size.toString() + "\n" + bad.take(12).joinToString("\n"), bad.isEmpty()) }
}
