package de.wetterpro.android.data.repo

import de.wetterpro.android.data.local.*
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.remote.*
import de.wetterpro.android.data.settings.SettingsStore
import de.wetterpro.android.domain.Landscape
import de.wetterpro.android.domain.Terrain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.KSerializer
import java.io.IOException

data class Bundle(val weather: Weather? = null, val air: AirQuality? = null, val pollen: Pollen? = null, val snow: Snow? = null, val alerts: Alerts? = null, val terrain: Terrain? = null)

/** Verständliche Fehlermeldungen statt technischer Texte. */
fun Throwable.german(what: String = "Der Datenanbieter"): String = when (this) {
    is java.net.UnknownHostException, is java.net.ConnectException -> "Keine Internetverbindung."
    is java.net.SocketTimeoutException, is java.io.InterruptedIOException -> "$what antwortet gerade nicht. Bitte später erneut versuchen."
    is retrofit2.HttpException -> if (code() == 429) "$what meldet zu viele Abrufe. Bitte später erneut versuchen." else "$what ist derzeit nicht erreichbar (Fehler ${code()})."
    is IOException -> "$what ist gerade nicht erreichbar."
    else -> "$what hat unerwartete Daten geliefert."
}

class Repository(private val db: AppDatabase, private val http: Http, private val settings: SettingsStore, val providers: WeatherProviders, assets: Assets, private val landscape: LandscapeSource) {
    private val air = AirSource(http); private val pollen = PollenSource(http, assets); private val snow = SnowSource(http, assets); private val alerts = AlertSource(http)
    private val locks = Mutex()

    private fun <T> dec(s: KSerializer<T>, e: CacheEntity?): T? = e?.let { runCatching { http.json.decodeFromString(s, it.json) }.getOrNull() }
    fun bundle(placeId: Long): Flow<Bundle> = db.cache().flow(placeId).map { l ->
        val m = l.associateBy { it.kind }
        Bundle(dec(Weather.serializer(), m["weather"]), dec(AirQuality.serializer(), m["air"]), dec(Pollen.serializer(), m["pollen"]), dec(Snow.serializer(), m["snow"]), dec(Alerts.serializer(), m["alerts"]), dec(Terrain.serializer(), m["terrain"]))
    }.flowOn(Dispatchers.Default)

    /** Maximales Alter je Datenart in Minuten: schont Akku, Datenvolumen und die kostenlosen Dienste. */
    private val ttl = mapOf("weather" to 10, "air" to 60, "pollen" to 120, "snow" to 60, "alerts" to 5)

    /** Von Hand angestoßen lädt das Wetter schon nach 20 Sekunden neu, die selten geänderten übrigen Daten nach 2 Minuten. */
    internal fun minAge(kind: String, force: Boolean): Long = if (!force) ttl.getValue(kind) * 60_000L else if (kind == "weather") 20_000L else 120_000L

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO); private val landActive = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    /** Landschaft: einmal je Ort, danach ein halbes Jahr gültig. Scheitert die Abfrage, bleibt die letzte bekannte Zuordnung stehen. */
    private suspend fun terrain(place: Place) { if (!landActive.add(place.id)) return; try { val old = dec(Terrain.serializer(), db.cache().get(place.id, "terrain")); val now = System.currentTimeMillis()
        if (old != null && old.rules == Landscape.RULES && old.fits(place.lat, place.lon, 1.5) && now - old.at in 0 until 180 * 86_400_000L) return
        try { landscape.load(place)?.let { db.cache().put(CacheEntity(place.id, "terrain", http.json.encodeToString(Terrain.serializer(), it), now)) } } catch (e: CancellationException) { throw e } catch (_: Exception) { } } finally { landActive.remove(place.id) } }

    /** @return Fehlertexte; leer bei Erfolg */
    suspend fun refresh(place: Place, force: Boolean = false, only: Set<String>? = null): List<String> = withContext(Dispatchers.IO) { locks.withLock {
        val s = settings.flow.first(); val now = System.currentTimeMillis()
        coroutineScope {
            suspend fun <T> job(kind: String, what: String, ser: KSerializer<T>, load: suspend () -> T): String? {
                if (only != null && kind !in only) return null
                val old = db.cache().get(place.id, kind); val age = if (old == null) Long.MAX_VALUE else now - old.fetchedAt
                val sameProvider = kind != "weather" || dec(Weather.serializer(), old)?.let { (it.fallbackFor ?: it.provider) == s.provider } == true
                if (old != null && sameProvider && age in 0 until minAge(kind, force)) return null
                return try { val v = load(); db.cache().put(CacheEntity(place.id, kind, http.json.encodeToString(ser, v), now)); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.german(what) }
            }
            // Die Landschaft läuft unabhängig; muss sie warten, hält sie Wetterdaten und Aktualisierung nicht auf
            val land = if (only == null) background.launch { terrain(place) } else null
            listOf(
                async { job("weather", providers.byId(s.provider).title, Weather.serializer()) { loadWeather(place, s.provider) } },
                async { job("alerts", "Der Warndienst", Alerts.serializer()) { alerts.load(place) } },
                async { job("pollen", "Der Pollendienst", Pollen.serializer()) { pollen.load(place) } },
                async { job("snow", "Der Schneedienst", Snow.serializer()) { snow.load(place) } },
                async { job("air", "Der Luftqualitätsdienst", AirQuality.serializer()) { air.load(place) } },
            ).awaitAll().filterNotNull().distinct().also { if (land != null) withTimeoutOrNull(2500) { land.join() } }
        }
    } }

    private suspend fun loadWeather(p: Place, id: String): Weather {
        val main = providers.byId(id)
        val err = if (!main.covers(p)) null else try { return main.load(p) } catch (e: CancellationException) { throw e } catch (e: java.net.UnknownHostException) { throw e } catch (e: Exception) { e }
        // Ersatzanbieter: wird in der App sichtbar gekennzeichnet
        for (alt in providers.all.filter { it.id != id && it.covers(p) }) try { return alt.load(p).copy(fallbackFor = id) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        throw err ?: IOException("Kein Anbieter erreichbar")
    }

    // ------------------------------------------------------------ Orte
    val places: Flow<List<Place>> = db.places().all().map { l -> l.map { it.model() } }
    suspend fun placeList() = db.places().list().map { it.model() }
    suspend fun place(id: Long) = db.places().byId(id)?.model()
    suspend fun add(p: Place): Long {
        db.places().list().firstOrNull { !it.isGps && !p.isGps && kotlin.math.abs(it.lat - p.lat) < .01 && kotlin.math.abs(it.lon - p.lon) < .01 }?.let { return it.id }
        return db.places().insert(p.copy(id = 0).entity(db.places().list().size))
    }
    suspend fun setGps(p: Place): Long { val g = db.places().gps() ?: return db.places().insert(p.copy(id = 0, isGps = true).entity(-1))
        db.places().update(p.copy(id = g.id, isGps = true, favorite = g.favorite).entity(g.sort)); return g.id }
    suspend fun delete(id: Long) = db.places().delete(id)
    suspend fun favorite(id: Long, f: Boolean) = db.places().favorite(id, f)
    suspend fun notified(key: String) = db.cache().wasNotified(key) > 0
    suspend fun markNotified(key: String, until: Long) = db.cache().markNotified(NotifiedEntity(key, until))
    suspend fun cleanNotified() = db.cache().cleanNotified(System.currentTimeMillis() / 1000)
}
