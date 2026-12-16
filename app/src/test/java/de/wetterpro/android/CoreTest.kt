package de.wetterpro.android

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wetterpro.android.data.local.AppDatabase
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.local.CacheEntity
import de.wetterpro.android.data.local.entity
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.remote.PollenSource
import de.wetterpro.android.data.remote.WeatherProviders
import de.wetterpro.android.data.settings.*
import de.wetterpro.android.domain.*
import de.wetterpro.android.ui.map.Merc
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = WetterProApp::class)
class CoreTest {
    private val app get() = ApplicationProvider.getApplicationContext<WetterProApp>()

    @Test fun sonnenzeitenBerlin() { val s = Astro.sun(LocalDate.of(2026, 12, 16).toEpochDay(), 52.52, 13.41); assertEquals(Instant.parse("2026-12-16T07:11:00Z").epochSecond.toDouble(), s.rise!!.toDouble(), 180.0); assertEquals(Instant.parse("2026-12-16T14:52:00Z").epochSecond.toDouble(), s.set!!.toDouble(), 180.0) }
    @Test fun polarnacht() { val s = Astro.sun(LocalDate.of(2026, 12, 21).toEpochDay(), 78.2, 15.6); assertNull(s.rise); assertFalse(s.polarDay) }
    @Test fun vollmondHeiligabend2026() { val m = Astro.moon(Instant.parse("2026-12-24T01:28:00Z").epochSecond); assertEquals("Vollmond", m.name); assertTrue(m.illumination > .99) }

    @Test fun einheitenUndFehlendeWerte() { val f = Fmt(Settings()); assertEquals("17°", f.t(16.6)); assertEquals("0°", f.t(-0.3)); assertEquals("1.018 hPa", f.press(1018.0)); assertEquals("0,0 mm", f.rain(0.0)); assertEquals(NA, f.snow(null)); assertEquals("0 cm", f.snow(0.0)); assertEquals("<1 cm", f.snow(.4)); assertEquals(NA, f.rain(null)); assertEquals("–", f.t(null))
        val u = Fmt(Settings(temp = TempUnit.F, wind = WindUnit.MS)); assertEquals("68°", u.t(20.0)); assertEquals("10 m/s", u.wind(36.0)) }
    @Test fun dwdPollenSkala() { assertEquals(PollenLevel.NONE, PollenSource.fromDwd("0")!!.level); assertEquals(PollenLevel.MODERATE, PollenSource.fromDwd("1-2")!!.level); assertEquals(PollenLevel.HIGH, PollenSource.fromDwd("3")!!.level); assertNull(PollenSource.fromDwd("-1")); assertNull(PollenSource.fromDwd(null)) }
    /** Saisonspalten der 5-Tage-Vorhersage: Pollen Feb–Okt, Schnee Nov–März; nie beide ausgeblendet. */
    @Test fun saisonSpalten() { fun d(m: Int, t: Int = 15) = LocalDate.of(2027, m, t).toEpochDay()
        for (m in 1..12) { assertEquals("Pollen $m", m in 2..10, Seasons.pollen(d(m), 52.5)); assertEquals("Schnee $m", m >= 11 || m <= 3, Seasons.snow(d(m), 52.5)); assertTrue(Seasons.pollen(d(m), 52.5) || Seasons.snow(d(m), 52.5)) }
        assertFalse(Seasons.pollen(d(1, 31), 52.5)); assertTrue(Seasons.pollen(d(2, 1), 52.5)); assertTrue(Seasons.pollen(d(10, 31), 52.5)); assertFalse(Seasons.pollen(d(11, 1), 52.5)); assertFalse(Seasons.snow(d(4, 1), 52.5))
        assertTrue(Seasons.snow(d(7), -33.9)); assertFalse(Seasons.snow(d(1), -33.9)); assertTrue(Seasons.pollen(d(1), -33.9)) }
    @Test fun aktualisiertAnzeige() { val z = java.time.ZoneId.of("Europe/Berlin"); fun ms(d: Int, h: Int, m: Int) = java.time.ZonedDateTime.of(2026, 12, d, h, m, 0, 0, z).toInstant().toEpochMilli()
        val now = ms(16, 13, 3)
        assertEquals("12:38 Uhr", Dates.stamp(ms(16, 12, 38), now, z)); assertEquals("gestern, 22:10 Uhr", Dates.stamp(ms(15, 22, 10), now, z)); assertEquals("14.12., 22:10 Uhr", Dates.stamp(ms(14, 22, 10), now, z))
        assertEquals("gerade eben", Dates.ago(now - 30_000, now)); assertEquals("vor 25 Min.", Dates.ago(ms(16, 12, 38), now)); assertEquals("vor 14 Std.", Dates.ago(ms(15, 22, 10), now)); assertEquals("vor 1 Tag", Dates.ago(ms(15, 10, 0), now)); assertEquals("vor 2 Tagen", Dates.ago(ms(14, 10, 0), now)) }
    @Test fun mercator() { assertEquals(52.5, Merc.lat(Merc.y(52.5)), 1e-9); assertEquals(13.4, Merc.lon(Merc.x(13.4)), 1e-9) }
    @Test fun windrichtung() { assertEquals("SW", Meteo.dir(225.0)); assertEquals("N", Meteo.dir(359.0)) }

    @Test fun offlineDaten() { val a = Assets(app); assertEquals(50, a.pollenRegion(52.52, 13.41)); assertEquals(61, a.pollenRegion(51.733, 13.047)); assertNull(a.pollenRegion(48.2, 16.37)); assertEquals("Annaburg", a.reverse(51.733, 13.047)!!.name); assertEquals("Sachsen-Anhalt", a.reverse(51.733, 13.047)!!.admin); assertTrue(a.postcode("06925").any { it.name == "Annaburg" }); assertTrue(a.stations.any { it.name == "Brocken" }); assertEquals("München", a.search("Münch").first().name) }

    /** Für jede frühere Datenbankversion muss eine lückenlose Migrationskette existieren. */
    @Test fun migrationenLueckenlos() { for (v in 1 until AppDatabase.VERSION) assertTrue("Migration $v → ${v + 1} fehlt", AppDatabase.MIGRATIONS.any { it.startVersion == v && it.endVersion == v + 1 }) }

    @Test fun datenBleibenNachNeustartErhalten() = runBlocking {
        fun open() = AppDatabase.create(app)
        val d = open(); val id = d.places().insert(Place(name = "Annaburg", lat = 51.73, lon = 13.05, favorite = true).entity(0)); d.cache().put(CacheEntity(id, "weather", "{}", 5)); d.close()
        val e = open(); val p = e.places().list().single(); assertEquals("Annaburg", p.name); assertTrue(p.favorite); assertEquals(5L, e.cache().get(id, "weather")!!.fetchedAt); e.places().delete(id); assertNull(e.cache().get(id, "weather")); e.close()
    }
    @Test fun einstellungenRoundtrip() = runBlocking { val s = app.graph.settings; s.update { it.copy(theme = ThemeMode.LIGHT, wind = WindUnit.KN, home = it.home - HomeCard.RADAR, pollenTypes = setOf(PollenType.BIRKE)) }; val n = s.flow.first(); assertEquals(ThemeMode.LIGHT, n.theme); assertEquals(WindUnit.KN, n.wind); assertFalse(HomeCard.RADAR in n.home); assertEquals(setOf(PollenType.BIRKE), n.pollenTypes); s.update { Settings(loaded = true) } }

    /** Live: alle Anbieter liefern genau 5 Tage und mindestens 24 Stunden. */
    @Test fun alleAnbieterLive() = runBlocking { assumeTrue(System.getenv("WP_LIVE") != null); val b = LiveScreensTest.PLACES.getValue("Berlin")
        for (p in WeatherProviders(app.graph.http).all) { val w = p.load(b); println("LIVE ${p.id}: jetzt ${w.current.temp}° ${w.current.cond}, Tage ${w.days.size}, Stunden ${w.hours.size}, ${w.days.joinToString { "${it.tMin?.toInt()}/${it.tMax?.toInt()} ${it.cond} ${it.precip?.let { x -> "%.1f".format(x) }}mm" }}"); assertEquals(5, w.days.size); assertTrue(w.hours.count { it.time > System.currentTimeMillis() / 1000 } >= 24); assertNotNull(w.current.temp) } }
    @Test fun quellenLive() = runBlocking { assumeTrue(System.getenv("WP_LIVE") != null); val g = app.graph
        for (n in listOf("Innsbruck", "Davos", "Tokio")) { val id = g.repo.add(LiveScreensTest.PLACES.getValue(n)); val e = g.repo.refresh(g.repo.place(id)!!, true); val b = g.repo.bundle(id).first(); println("LIVE $n fehler=$e snow=${b.snow?.modelDepth} stations=${b.snow?.stations?.joinToString { "${it.name} ${it.elevation}m ${it.depth} (${it.source})" }} alerts=${b.alerts?.source} pollen=${b.pollen?.sources}"); assertNotNull(b.weather); assertNotNull(b.snow) }
        println("LIVE suche " + g.geocoder.search("Annaburg").items.map { it.name + "/" + it.region } + g.geocoder.search("06925").items.map { it.name }); for (s in listOf(RadarSource.DWD, RadarSource.RAINVIEWER)) { val t = g.maps.timeline(s, 52.5, 13.4); println("LIVE radar $s frames=${t.frames.size} vorhersage=${t.frames.count { it.forecast }}"); val im = g.maps.radar(t.source, t.frames.first(), de.wetterpro.android.ui.map.Box(.52, .30, .56, .35), 400); assertTrue(im.bitmap.width > 100) }
        for (l in de.wetterpro.android.ui.map.WeatherLayer.entries.filter { it.layer != null }) { val im = g.maps.layer(l, if (l.timed) System.currentTimeMillis() / 3600000 * 3600 + 6 * 3600 else null, de.wetterpro.android.ui.map.Box(.52, .30, .56, .35), 400, false); println("LIVE karte ${l.de} ${im.bitmap.width}x${im.bitmap.height}") } }
}
