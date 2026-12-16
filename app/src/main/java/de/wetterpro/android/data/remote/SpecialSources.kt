package de.wetterpro.android.data.remote

import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.model.*
import de.wetterpro.android.domain.Geo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Ortssuche: Open-Meteo Geocoding (GeoNames), ergänzt um mitgelieferte Orts- und PLZ-Listen. */
class Geocoder(private val http: Http, private val assets: Assets) {
    data class Result(val items: List<Place>, val offline: Boolean)
    suspend fun search(q: String): Result {
        val t = q.trim(); if (t.length < 2) return Result(emptyList(), false)
        val plz = if (t.all { it.isDigit() }) assets.postcode(t) else emptyList()
        var offline = false
        val online = if (plz.isNotEmpty()) emptyList() else runCatching {
            http.api.json("https://geocoding-api.open-meteo.com/v1/search", mapOf("name" to t, "count" to "12", "language" to "de", "format" to "json")).arr("results").orEmpty().map { r ->
                val cc = r.str("country_code") ?: ""
                Place(name = r.str("name")!!, admin = r.str("admin1") ?: "", country = r.str("country") ?: Assets.countryName(cc), countryCode = cc, lat = r.num("latitude")!!, lon = r.num("longitude")!!, elevation = r.num("elevation"))
            }
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; offline = true; assets.search(t) }
        return Result((plz + online.ifEmpty { if (plz.isEmpty()) assets.search(t) else emptyList() }).distinctBy { "${it.name}|${it.admin}|${"%.2f".format(it.lat)}" }, offline)
    }
}

class AirSource(private val http: Http) {
    suspend fun load(p: Place): AirQuality {
        val c = http.api.json("https://air-quality-api.open-meteo.com/v1/air-quality", mapOf("latitude" to fmt(p.lat), "longitude" to fmt(p.lon), "current" to "european_aqi,pm10,pm2_5,ozone,nitrogen_dioxide", "timezone" to "auto")).obj("current")
        return AirQuality(System.currentTimeMillis(), c.num("european_aqi")?.toInt(), c.num("pm2_5"), c.num("pm10"), c.num("ozone"), c.num("nitrogen_dioxide"))
    }
}

/** Pollen: DWD-Gefahrenindex (Deutschland, 8 Arten, bis 3 Tage) und CAMS-Modell (Europa, 5 Arten, ca. 4 Tage). */
class PollenSource(private val http: Http, private val assets: Assets) {
    suspend fun load(p: Place): Pollen = coroutineScope {
        val zone = ZoneId.of("Europe/Berlin"); val today = LocalDate.now(zone).toEpochDay()
        val gf = if (p.countryCode == "DE" || p.countryCode.isBlank()) assets.pollenRegion(p.lat, p.lon) else null
        val dwd = async { if (gf == null) null else runCatching { http.api.json("https://opendata.dwd.de/climate_environment/health/alerts/s31fg.json") } }
        val cams = async { if (p.lat !in 30.0..72.0 || p.lon !in -25.0..45.0) null else runCatching { http.api.json("https://air-quality-api.open-meteo.com/v1/air-quality", mapOf("latitude" to fmt(p.lat), "longitude" to fmt(p.lon), "hourly" to PollenType.entries.mapNotNull { it.cams }.joinToString(","), "forecast_days" to "$FORECAST_DAYS", "timezone" to "auto", "timeformat" to "unixtime")) } }
        val a = dwd.await(); val b = cams.await()
        if (listOfNotNull(a, b).let { l -> l.isNotEmpty() && l.all { it.isFailure } }) throw (a ?: b)!!.exceptionOrNull()!!
        val days = HashMap<Long, HashMap<PollenType, PollenValue>>(); val src = ArrayList<String>(); var region: String? = null; var upd: String? = null
        b?.getOrNull()?.let { j ->
            val h = j.obj("hourly"); val off = (j.num("utc_offset_seconds") ?: 0.0).toLong(); val t = h.arr("time") ?: JsonArray(emptyList()); var any = false
            PollenType.entries.filter { it.cams != null }.forEach { ty ->
                t.indices.groupBy { Math.floorDiv(t.longAt(it)!! + off, 86400L) }.forEach { (d, ix) ->
                    val v = ix.mapNotNull { h.arr(ty.cams!!).numAt(it) }
                    if (v.size >= 18) { any = true; days.getOrPut(d) { HashMap() }[ty] = fromCams(ty, v.average()) }
                }
            }
            if (any) src += "CAMS-Modell über Open-Meteo"
        }
        a?.getOrNull()?.let { j ->
            val e = j.arr("content")?.firstOrNull { it.num("partregion_id")?.toInt() == gf || (it.num("partregion_id")?.toInt() == -1 && it.num("region_id")?.toInt() == gf) }
            if (e != null) {
                region = (e.str("partregion_name")?.takeIf { it.isNotBlank() } ?: e.str("region_name")); upd = j.str("last_update")
                val base = runCatching { LocalDate.parse(upd!!.take(10)).toEpochDay() }.getOrDefault(today)
                listOf("today", "tomorrow", "dayafter_to").forEachIndexed { i, k -> PollenType.entries.forEach { ty ->
                    fromDwd(e.obj("Pollen").obj(ty.dwd ?: "").str(k))?.let { days.getOrPut(base + i) { HashMap() }[ty] = it }
                } }
                src.add(0, "DWD Pollenflug-Gefahrenindex")
            }
        }
        Pollen(System.currentTimeMillis(), (0L until FORECAST_DAYS).map { PollenDay(today + it, days[today + it] ?: emptyMap()) }, region, upd, src)
    }
    companion object {
        fun fromDwd(s: String?): PollenValue? {
            fun v(l: PollenLevel, seg: Int, t: String) = PollenValue(l, seg, "DWD-Index $s: $t", "DWD")
            return when (s) {
                "0" -> v(PollenLevel.NONE, 0, "keine Belastung"); "0-1" -> v(PollenLevel.LOW, 1, "keine bis geringe Belastung"); "1" -> v(PollenLevel.LOW, 2, "geringe Belastung")
                "1-2" -> v(PollenLevel.MODERATE, 3, "geringe bis mittlere Belastung"); "2" -> v(PollenLevel.MODERATE, 3, "mittlere Belastung")
                "2-3" -> v(PollenLevel.HIGH, 4, "mittlere bis hohe Belastung"); "3" -> v(PollenLevel.HIGH, 5, "hohe Belastung"); else -> null
            }
        }
        /** App-eigene Einstufung des modellierten Tagesmittels (Pollen/m³). */
        fun fromCams(t: PollenType, v: Double): PollenValue {
            val g = when (t) { PollenType.GRAESER -> doubleArrayOf(1.0, 5.0, 30.0, 80.0); PollenType.BEIFUSS, PollenType.AMBROSIA, PollenType.ROGGEN -> doubleArrayOf(.5, 3.0, 7.0, 20.0); else -> doubleArrayOf(1.0, 10.0, 50.0, 200.0) }
            val i = g.count { v >= it }; return PollenValue(PollenLevel.entries[i], intArrayOf(0, 1, 3, 4, 5)[i], "Modell: Ø ${if (v < 10) String.format(java.util.Locale.GERMAN, "%.1f", v) else v.toInt()} Pollen/m³", "CAMS")
        }
    }
}

/** Schnee: Modellwerte (Open-Meteo) und Messwerte von DWD, GeoSphere Austria und SLF (Schweiz). */
class SnowSource(private val http: Http, private val assets: Assets) {
    suspend fun load(p: Place): Snow = coroutineScope {
        val st = async { stations(p) }
        val q = buildMap {
            put("latitude", fmt(p.lat)); put("longitude", fmt(p.lon)); put("timeformat", "unixtime"); put("timezone", "auto"); put("past_days", "30"); put("forecast_days", "${FORECAST_DAYS + 1}")
            put("hourly", "snow_depth,snowfall,freezing_level_height,snowfall_height,precipitation_probability,temperature_850hPa,wind_speed_850hPa,geopotential_height_850hPa,temperature_700hPa,wind_speed_700hPa,geopotential_height_700hPa"); put("daily", "weather_code")
            p.elevation?.let { put("elevation", "${it.toInt()}") }
        }
        val j = http.api.json("https://api.open-meteo.com/v1/forecast", q); val h = j.obj("hourly")!!; val t = h.arr("time")!!; val off = (j.num("utc_offset_seconds") ?: 0.0).toLong(); val now = System.currentTimeMillis() / 1000
        val i = t.indices.last { t.longAt(it)!! <= now || it == 0 }; fun n(k: String, x: Int) = h.arr(k).numAt(x)
        fun cm(x: Int) = n("snow_depth", x)?.times(100)
        fun sum(r: IntRange) = r.mapNotNull { n("snowfall", it) }.takeIf { it.isNotEmpty() }?.sum()
        val codes = j.obj("daily").let { d -> d.arr("time").orEmpty().indices.associate { Math.floorDiv(d.arr("time").longAt(it)!! + off, 86400L) to Condition.fromWmo(d.arr("weather_code").numAt(it)?.toInt()) } }
        val byDay = t.indices.groupBy { Math.floorDiv(t.longAt(it)!! + off, 86400L) }.toSortedMap(); val today = Math.floorDiv(now + off, 86400L)
        val hist = byDay.filterKeys { it <= today }.map { (d, ix) -> SnowDay(d, ix.filter { t.longAt(it)!! <= now }.mapNotNull(::cm).lastOrNull(), ix.filter { t.longAt(it)!! <= now }.mapNotNull { n("snowfall", it) }.takeIf { it.isNotEmpty() }?.sum()) }.takeLast(30)
        val fc = byDay.filterKeys { it in today until today + FORECAST_DAYS }.map { (d, ix) ->
            val snowH = ix.filter { (n("snowfall", it) ?: 0.0) > 0 }
            SnowDay(d, ix.mapNotNull(::cm).lastOrNull(), ix.mapNotNull { n("snowfall", it) }.takeIf { it.isNotEmpty() }?.sum(), if (ix.all { n("precipitation_probability", it) == null }) null else snowH.mapNotNull { n("precipitation_probability", it) }.maxOrNull() ?: 0.0, codes[d] ?: Condition.UNKNOWN)
        }
        val line = n("snowfall_height", i)?.takeIf { it > -400 }; val fr = n("freezing_level_height", i)
        Snow(System.currentTimeMillis(), j.str("timezone") ?: "UTC", p.elevation ?: j.num("elevation"), cm(i), cm(i)?.let { c -> cm(i - 24)?.let { c - it } }, sum(i - 23..i), sum(i + 1..i + 24), fr, line ?: fr?.let { (it - 300).coerceAtLeast(0.0) }, line == null && fr != null, hist, fc,
            st.await() ?: emptyList(), st.await() != null, n("temperature_850hPa", i), n("wind_speed_850hPa", i), n("geopotential_height_850hPa", i), n("temperature_700hPa", i), n("wind_speed_700hPa", i), n("geopotential_height_700hPa", i))
    }

    private suspend fun stations(p: Place): List<SnowStation>? = coroutineScope {
        val jobs = listOf(async { runCatching { dwd(p) } }, async { runCatching { austria(p) } }, async { runCatching { swiss(p) } }).awaitAll()
        if (jobs.all { it.isFailure || it.getOrNull() == null }) null else jobs.flatMap { it.getOrNull().orEmpty() }.sortedBy { it.distanceKm }
    }

    private fun <T> pick(l: List<Pair<T, Double>>, near: Int, high: Int, elev: (T) -> Int): List<Pair<T, Double>> { val s = l.sortedBy { it.second }; val a = s.take(near); return a + (s.drop(near).filter { elev(it.first) >= 550 }.sortedByDescending { elev(it.first) }.take(high)) }

    private suspend fun dwd(p: Place): List<SnowStation>? = coroutineScope {
        val c = assets.stations.map { it to Geo.distanceKm(p.lat, p.lon, it.lat, it.lon) }.filter { it.second < 260 }; if (c.isEmpty()) return@coroutineScope null
        pick(c, 4, 6) { it.elev }.map { (s, d) -> async {
            runCatching {
                val rows = http.api.raw("https://opendata.dwd.de/weather/weather_reports/poi/${s.id}-BEOB.csv").use { it.bytes().toString(Charsets.ISO_8859_1) }.lines().map { it.split(';') }
                val k = rows[2].indexOf("Schneehoehe"); val f = DateTimeFormatter.ofPattern("dd.MM.yy HH:mm")
                val v = rows.drop(3).filter { it.size > k }.mapNotNull { r -> r[k].replace(',', '.').toDoubleOrNull()?.let { LocalDateTime.parse("${r[0]} ${r[1]}", f).toEpochSecond(ZoneOffset.UTC) to it } }
                val fresh = v.firstOrNull()?.takeIf { System.currentTimeMillis() / 1000 - it.first < 30 * 3600 }
                SnowStation(s.id, s.name, s.region, s.lat, s.lon, s.elev, d, fresh?.second, fresh?.first, fresh?.let { x -> v.minByOrNull { kotlin.math.abs(it.first - (x.first - 86400)) }?.takeIf { kotlin.math.abs(it.first - (x.first - 86400)) < 7200 }?.let { x.second - it.second } }, "DWD")
            }.getOrNull()
        } }.awaitAll().filterNotNull()
    }

    private suspend fun austria(p: Place): List<SnowStation>? {
        if (p.lat !in 45.8..49.6 || p.lon !in 9.0..17.8) return null
        val base = "https://dataset.api.hub.geosphere.at/v1/station/current/tawes-v1-10min"
        val c = http.api.json("$base/metadata").arr("stations").orEmpty().filter { it.str("is_active") != "false" }.map { it to Geo.distanceKm(p.lat, p.lon, it.num("lat")!!, it.num("lon")!!) }.filter { it.second < 150 }; if (c.isEmpty()) return null
        val sel = pick(c, 10, 10) { it.num("altitude")?.toInt() ?: 0 }; val r = http.api.json(base, mapOf("parameters" to "SCHNEE", "station_ids" to sel.joinToString(",") { it.first.str("id")!! }))
        val ts = r.arr("timestamps").orEmpty().map { runCatching { java.time.OffsetDateTime.parse(it.toString().trim('"')).toEpochSecond() }.getOrNull() }
        return r.arr("features").orEmpty().mapNotNull { f ->
            val id = f.obj("properties").str("station"); val (m, d) = sel.firstOrNull { it.first.str("id") == id } ?: return@mapNotNull null; val data = f.obj("properties").obj("parameters").obj("SCHNEE").arr("data")
            val ix = data.orEmpty().indices.lastOrNull { data.numAt(it) != null } ?: return@mapNotNull null
            SnowStation("AT$id", m.str("name")!!.substringBefore(" - ").replace("AUTOM.", "").trim().lowercase().replace(Regex("(^|[ ./-])(\\p{L})")) { it.value.uppercase() }, m.str("state") ?: "Österreich", m.num("lat")!!, m.num("lon")!!, m.num("altitude")?.toInt() ?: 0, d, data.numAt(ix), ts.getOrNull(ix), null, "GeoSphere Austria")
        }.sortedBy { it.distanceKm }.take(10)
    }

    private suspend fun swiss(p: Place): List<SnowStation>? = coroutineScope {
        if (p.lat !in 45.6..48.0 || p.lon !in 5.7..10.7) return@coroutineScope null
        val base = "https://measurement-api.slf.ch/public/api/imis"
        val c = (http.api.element("$base/stations") as JsonArray).filter { it.str("type") == "SNOW_FLAT" }.map { it to Geo.distanceKm(p.lat, p.lon, it.num("lat")!!, it.num("lon")!!) }.filter { it.second < 120 }; if (c.isEmpty()) return@coroutineScope null
        c.sortedBy { it.second }.take(6).map { (s, d) -> async {
            runCatching {
                val v = (http.api.element("$base/station/${s.str("code")}/measurements") as JsonArray).mapNotNull { m -> m.num("HS")?.let { Instant.parse(m.str("measure_date")!!).epochSecond to it } }.sortedBy { it.first }; val l = v.last()
                SnowStation("CH${s.str("code")}", s.str("label")!!.removeSuffix(" (SLF)"), "Kanton ${s.str("canton_code")}", s.num("lat")!!, s.num("lon")!!, s.num("elevation")!!.toInt(), d, l.second.coerceAtLeast(0.0), l.first, v.firstOrNull { it.first >= l.first - 86400 }?.takeIf { l.first - it.first > 22 * 3600 }?.let { l.second - it.second }, "SLF")
            }.getOrNull()
        } }.awaitAll().filterNotNull()
    }
}

/** Amtliche Warnungen: DWD (Deutschland, Gemeindeebene) und GeoSphere Austria. */
class AlertSource(private val http: Http) {
    suspend fun load(p: Place): Alerts {
        val now = System.currentTimeMillis(); val de = p.countryCode == "DE" || (p.countryCode.isBlank() && p.lat in 47.2..55.1 && p.lon in 5.8..15.1)
        return when {
            de -> {
                val j = http.api.json("https://maps.dwd.de/geoserver/dwd/ows", mapOf("service" to "WFS", "version" to "2.0.0", "request" to "GetFeature", "typeName" to "dwd:Warnungen_Gemeinden", "outputFormat" to "application/json",
                    "propertyName" to "EVENT,SEVERITY,HEADLINE,ONSET,EXPIRES,AREADESC,NAME,DESCRIPTION,INSTRUCTION,STATUS,MSGTYPE", "CQL_FILTER" to "INTERSECTS(THE_GEOM,POINT(${fmt(p.lat)} ${fmt(p.lon)}))"))
                Alerts(now, "Deutscher Wetterdienst", j.arr("features").orEmpty().map { it.obj("properties") }.filter { it.str("STATUS") != "Test" && it.str("MSGTYPE") != "Cancel" }.map { a ->
                    Alert(a.str("IDENTIFIER") ?: (a.str("EVENT") + a.str("ONSET")), a.str("EVENT").orEmpty().lowercase().replaceFirstChar { it.uppercase() }, a.str("HEADLINE") ?: a.str("EVENT").orEmpty(), when (a.str("SEVERITY")) { "Extreme" -> 4; "Severe" -> 3; "Moderate" -> 2; else -> 1 },
                        Instant.parse(a.str("ONSET")!!).epochSecond, a.str("EXPIRES")?.let { Instant.parse(it).epochSecond }, a.str("NAME") ?: a.str("AREADESC").orEmpty(), a.str("DESCRIPTION").orEmpty(), a.str("INSTRUCTION").orEmpty().trim(), "Deutscher Wetterdienst")
                }.distinctBy { it.id })
            }
            p.countryCode == "AT" -> {
                val j = http.api.json("https://warnungen.zamg.at/wsapp/api/getWarningsForCoords", mapOf("lon" to fmt(p.lon), "lat" to fmt(p.lat), "lang" to "de")).obj("properties"); val area = j.obj("location").obj("properties").str("name").orEmpty()
                Alerts(now, "GeoSphere Austria", j.arr("warnings").orEmpty().mapNotNull { w ->
                    val a = w.obj("properties") ?: return@mapNotNull null; val raw = a.obj("rawinfo"); val type = when ((a.num("warntypid") ?: raw.num("wtype"))?.toInt()) { 1 -> "Sturm"; 2 -> "Regen"; 3 -> "Schneefall"; 4 -> "Glatteis"; 5 -> "Gewitter"; 6 -> "Hitze"; 7 -> "Kälte"; else -> "Wetterwarnung" }
                    Alert("AT${a.str("warnid") ?: (type + raw.str("start"))}", type, "Warnung vor $type", (a.num("warnstufeid") ?: raw.num("wlevel") ?: 1.0).toInt().coerceIn(1, 4), raw.num("start")?.toLong() ?: (now / 1000), raw.num("end")?.toLong(), area, listOfNotNull(a.str("text"), a.str("meteotext"), a.str("auswirkungen")).filter { it.isNotBlank() }.joinToString("\n\n"), a.str("empfehlungen").orEmpty(), "GeoSphere Austria")
                })
            }
            else -> Alerts(now, null, emptyList())
        }
    }
}
