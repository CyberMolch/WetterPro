package de.wetterpro.android

import androidx.test.core.app.ApplicationProvider
import de.wetterpro.android.data.local.CacheEntity
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.remote.LandscapeSource
import de.wetterpro.android.data.repo.Repository
import de.wetterpro.android.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Die Landschaft wird je Ort gespeichert; fällt der Geodienst aus, bleibt die letzte bekannte Zuordnung. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = WetterProApp::class)
class TerrainCacheTest {
    private val g = ApplicationProvider.getApplicationContext<WetterProApp>().graph
    private class Fake(g: Graph, app: WetterProApp) : LandscapeSource(app, g.http, g.assets) { var calls = 0; var fail = false; var type = LandType.HILLS; override suspend fun load(p: Place): Terrain? { calls++; if (fail) throw java.io.IOException("kein Netz"); return Terrain(type, p.lat, p.lon, System.currentTimeMillis()) } }

    @Test fun zwischenspeicherUndAusfall() = runBlocking { val fake = Fake(g, ApplicationProvider.getApplicationContext()); val repo = Repository(g.db, g.http, g.settings, g.providers, g.assets, fake)
        val id = repo.add(Place(name = "Testort", countryCode = "DE", lat = 51.0, lon = 13.0)); val p = repo.place(id)!!; suspend fun land() = repo.bundle(id).first().terrain
        fake.fail = true; repo.refresh(p); assertNull("ohne Geodaten keine erfundene Landschaft", land()); assertEquals(1, fake.calls)
        fake.fail = false; repo.refresh(p); assertEquals(LandType.HILLS, land()?.type); assertEquals(2, fake.calls)
        repo.refresh(p, true); repo.refresh(p); assertEquals("gespeichert, keine neue Abfrage", 2, fake.calls)
        // Anderer Ort (GPS): neu bestimmen; scheitert das, bleibt der alte Eintrag stehen, gilt aber dort nicht mehr
        val far = p.copy(lat = 54.18, lon = 12.08); fake.fail = true; repo.refresh(far); assertEquals(3, fake.calls); assertEquals(LandType.HILLS, land()?.type); assertFalse(land()!!.fits(far.lat, far.lon)); assertTrue(land()!!.fits(p.lat, p.lon))
        fake.fail = false; fake.type = LandType.COAST; repo.refresh(far); assertEquals(LandType.COAST, land()?.type)
        // Nach über einem halben Jahr wird erneuert; ohne Netz gilt weiter die letzte Zuordnung
        g.db.cache().put(CacheEntity(id, "terrain", g.http.json.encodeToString(Terrain.serializer(), Terrain(LandType.LAKE, p.lat, p.lon, System.currentTimeMillis() - 200 * 86_400_000L)), 0)); val n = fake.calls; fake.fail = true; repo.refresh(p); assertEquals(n + 1, fake.calls); assertEquals(LandType.LAKE, land()?.type)
        // Unlesbarer Eintrag aus einer fremden Version darf nichts stören
        g.db.cache().put(CacheEntity(id, "terrain", "{\"type\":\"MOND\"}", 0)); assertNull(land()); fake.fail = false; repo.refresh(p); assertEquals(LandType.COAST, land()?.type) }

    @Test fun hoechstensDreiAbfragenJeMinute() { val s = LandscapeSource(ApplicationProvider.getApplicationContext(), g.http, g.assets); val q = ArrayDeque(listOf(0L, 1000L)); assertEquals(0, s.waitFor(q, 2000)); q.addLast(2000); assertEquals(62_000, s.waitFor(q, 3000)); assertEquals(0, s.waitFor(q, 65_000)); assertEquals(2, q.size) }
    /** Muss die Landschaft warten, bleibt die Aktualisierung trotzdem zügig, und der nächste Aufruf fragt nicht doppelt. */
    @Test fun wartenHaeltNichtsAuf() = runBlocking { val slow = object : LandscapeSource(ApplicationProvider.getApplicationContext(), g.http, g.assets) { var calls = 0; override suspend fun load(p: Place): Terrain? { calls++; kotlinx.coroutines.delay(6000); return Terrain(LandType.LAKE, p.lat, p.lon, System.currentTimeMillis()) } }; val repo = Repository(g.db, g.http, g.settings, g.providers, g.assets, slow)
        val p = repo.place(repo.add(Place(name = "Langsam", countryCode = "DE", lat = 50.5, lon = 10.5)))!!; repo.refresh(p); val t = System.currentTimeMillis(); repo.refresh(p); assertTrue(System.currentTimeMillis() - t < 4500); kotlinx.coroutines.delay(7000); assertEquals(LandType.LAKE, repo.bundle(p.id).first().terrain?.type); assertEquals(1, slow.calls) }

    /** Echte Abfrage des Höhendienstes. Aufruf: WP_LIVE=Berlin ./gradlew testDebugUnitTest --tests '*TerrainCache*' */
    @Test fun liveErkennung() = runBlocking { assumeTrue(System.getenv("WP_LIVE") != null); val src = LandscapeSource(ApplicationProvider.getApplicationContext(), g.http, g.assets)
        for ((p, want) in listOf(Place(name = "Annaburg", countryCode = "DE", lat = 51.7333, lon = 13.0450) to LandType.FLATLAND, Place(name = "Karpacz", countryCode = "PL", lat = 50.7763, lon = 15.7561) to LandType.MOUNTAINS, Place(name = "Warnemünde", countryCode = "DE", lat = 54.1767, lon = 12.0833) to LandType.COAST, Place(name = "Berlin", countryCode = "DE", lat = 52.5244, lon = 13.4105) to LandType.CITY, Place(name = "Torgau", countryCode = "DE", lat = 51.5602, lon = 12.9962) to LandType.FLATLAND)) { val t0 = System.currentTimeMillis(); val t = src.load(p); println("LIVE ${p.name}: ${t?.type} in ${System.currentTimeMillis() - t0} ms"); assertEquals(p.name, want, t?.type) } }
}
