package de.wetterpro.android.data.remote

import de.wetterpro.android.data.model.Condition
import de.wetterpro.android.data.model.Day
import de.wetterpro.android.data.model.Hour
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.model.Weather
import de.wetterpro.android.domain.Astro
import de.wetterpro.android.domain.Meteo
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

const val FORECAST_DAYS = 5

/** Anbieterschnittstelle. Neue Anbieter: hier implementieren und in [WeatherProviders] eintragen. */
interface WeatherProvider {
    val id: String
    val title: String
    val subtitle: String
    val attribution: String
    fun covers(p: Place): Boolean = true
    suspend fun load(p: Place): Weather
}

fun fmt(d: Double) = String.format(Locale.US, "%.4f", d)

class WeatherProviders(http: Http) {
    val all: List<WeatherProvider> = listOf(
        OpenMeteo(http, "open-meteo", "Open-Meteo", "Empfohlen, kostenlos", null),
        OpenMeteo(http, "dwd-icon", "DWD ICON", "Modell des DWD über Open-Meteo", "icon_seamless"),
        BrightSky(http),
        MetNorway(http),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

class OpenMeteo(private val http: Http, override val id: String, override val title: String, override val subtitle: String, private val model: String?) : WeatherProvider {
    override val attribution = "Wetterdaten von Open-Meteo.com (CC BY 4.0)"
    override suspend fun load(p: Place): Weather {
        val vars = "temperature_2m,apparent_temperature,dew_point_2m,relative_humidity_2m,pressure_msl,precipitation,snowfall,weather_code,cloud_cover,visibility,wind_speed_10m,wind_gusts_10m,wind_direction_10m,uv_index,is_day"
        val q = buildMap {
            put("latitude", fmt(p.lat)); put("longitude", fmt(p.lon)); put("timeformat", "unixtime"); put("timezone", "auto")
            put("forecast_days", "${FORECAST_DAYS + 1}"); put("current", vars); put("hourly", "$vars,precipitation_probability")
            put("daily", "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,sunrise,sunset,sunshine_duration,uv_index_max")
            p.elevation?.let { put("elevation", "${it.toInt()}") }
            model?.let { put("models", it) }
        }
        val j = http.api.json("https://api.open-meteo.com/v1/forecast", q)
        val zone = j.str("timezone") ?: "UTC"; val h = j.obj("hourly") ?: error("Keine Daten"); val times = h.arr("time")!!
        val hours = times.indices.map { i ->
            fun n(k: String) = h.arr(k).numAt(i)
            Hour(times.longAt(i)!!, Condition.fromWmo(n("weather_code")?.toInt()), n("is_day")?.let { it > 0 } ?: Astro.isDay(times.longAt(i)!!, p.lat, p.lon), n("temperature_2m"), n("apparent_temperature"), n("dew_point_2m"),
                n("relative_humidity_2m"), n("pressure_msl"), n("precipitation_probability"), n("precipitation"), n("snowfall"), n("wind_speed_10m"), n("wind_gusts_10m"),
                n("wind_direction_10m"), n("cloud_cover"), n("visibility"), n("uv_index"), Condition.hail(n("weather_code")?.toInt())).plausible()
        }.filter { it.temp != null }
        val c = j.obj("current"); val near = nearest(hours)
        val cur = if (c?.num("temperature_2m") == null) near else Hour(c.num("time")!!.toLong(), Condition.fromWmo(c.num("weather_code")?.toInt()), (c.num("is_day") ?: 1.0) > 0, c.num("temperature_2m"), c.num("apparent_temperature"),
            c.num("dew_point_2m"), c.num("relative_humidity_2m"), c.num("pressure_msl"), near.precipProb, near.precip, near.snowfall, c.num("wind_speed_10m"), c.num("wind_gusts_10m"), c.num("wind_direction_10m"), c.num("cloud_cover"), c.num("visibility") ?: near.visibility, c.num("uv_index") ?: near.uv, Condition.hail(c.num("weather_code")?.toInt()))
        val d = j.obj("daily")!!; val dt = d.arr("time")!!; val off = (j.num("utc_offset_seconds") ?: 0.0).toLong()
        val days = dt.indices.take(FORECAST_DAYS).map { i ->
            fun n(k: String) = d.arr(k).numAt(i)
            val ed = Math.floorDiv(dt.longAt(i)!! + off, 86400L); val s = Astro.sun(ed, p.lat, p.lon)
            Day(ed, Condition.fromWmo(n("weather_code")?.toInt()), n("temperature_2m_min"), n("temperature_2m_max"), n("precipitation_probability_max"), n("precipitation_sum"), n("wind_speed_10m_max"), n("wind_gusts_10m_max"),
                n("wind_direction_10m_dominant"), n("sunshine_duration")?.div(3600), n("uv_index_max"), n("sunrise")?.toLong()?.takeIf { it > 0 } ?: s.rise, n("sunset")?.toLong()?.takeIf { it > 0 } ?: s.set, n("snowfall_sum")).let { x -> if (x.cond.isRain && (x.precip ?: 1.0) < .3 && (x.precipProb ?: 100.0) < 25) x.copy(cond = hours.filter { it.isDay && Math.floorDiv(it.time + off, 86400L) == ed }.mapNotNull { it.cloud }.takeIf { it.isNotEmpty() }?.average()?.let(::cloudCond) ?: x.cond) else x }
        }
        return Weather(id, System.currentTimeMillis(), zone, cur, hours, days)
    }
}

/** Bright Sky: JSON-Schnittstelle zu DWD Open Data (Stationsmessungen + MOSMIX). Nur Deutschland und Grenznähe. */
class BrightSky(private val http: Http) : WeatherProvider {
    override val id = "brightsky"; override val title = "DWD (Bright Sky)"; override val subtitle = "Stationen und MOSMIX, Deutschland"
    override val attribution = "Datenbasis: Deutscher Wetterdienst (CC BY 4.0), bereitgestellt über Bright Sky"
    override fun covers(p: Place) = p.countryCode == "DE" || (p.countryCode.isBlank() && p.lat in 47.2..55.1 && p.lon in 5.8..15.1)
    override suspend fun load(p: Place): Weather {
        val zone = "Europe/Berlin"; val today = LocalDate.now(ZoneId.of(zone)); val base = mapOf("lat" to fmt(p.lat), "lon" to fmt(p.lon), "tz" to zone)
        val j = http.api.json("https://api.brightsky.dev/weather", base + mapOf("date" to "$today", "last_date" to "${today.plusDays(FORECAST_DAYS + 1L)}"))
        fun hour(o: kotlinx.serialization.json.JsonElement, ten: Boolean): Hour {
            val s = if (ten) "_10" else ""; val t = OffsetDateTime.parse(o.str("timestamp")!!).toEpochSecond(); val day = Astro.isDay(t, p.lat, p.lon)
            val temp = o.num("temperature"); val rh = o.num("relative_humidity") ?: humidity(temp, o.num("dew_point")); val w = o.num("wind_speed$s") ?: o.num("wind_speed_30"); val pr = if (ten) o.num("precipitation_60") else o.num("precipitation")
            return Hour(t, icon(o.str("icon"), o.num("cloud_cover"), pr, o.str("condition")), day, temp, Meteo.apparent(temp, rh, w), o.num("dew_point"), rh, o.num("pressure_msl"), o.num("precipitation_probability"), pr, null, w,
                o.num("wind_gust_speed$s") ?: o.num("wind_gust_speed_30"), o.num("wind_direction$s") ?: o.num("wind_direction_30"), o.num("cloud_cover"), o.num("visibility"), null, o.str("icon")?.let { it == "hail" || o.str("condition") == "hail" })
        }
        val arr = j.arr("weather") ?: error("Keine Daten"); val hours = arr.map { hour(it, false) }.filter { it.temp != null }
        val sunMin = arr.groupBy { it.str("timestamp")!!.take(10) }.mapValues { (_, v) -> v.mapNotNull { it.num("sunshine") }.takeIf { l -> l.size > 18 }?.sum()?.div(60) }
        val near = nearest(hours)
        val cur = runCatching { hour(http.api.json("https://api.brightsky.dev/current_weather", base).obj("weather")!!, true) }.getOrNull()?.takeIf { it.temp != null }?.copy(precipProb = near.precipProb) ?: near
        val days = aggregate(hours, ZoneId.of(zone), p).map { it.copy(sunHours = sunMin["${LocalDate.ofEpochDay(it.epochDay)}"]) }
        return Weather(id, System.currentTimeMillis(), zone, cur, hours, days, feelsComputed = true)
    }
    private fun humidity(t: Double?, d: Double?) = if (t == null || d == null) null else (100 * Math.exp(17.625 * d / (243.04 + d)) / Math.exp(17.625 * t / (243.04 + t))).coerceIn(0.0, 100.0)
    private fun icon(i: String?, cloud: Double?, pr: Double?, cond: String?): Condition = when {
        i == "thunderstorm" || cond == "thunderstorm" -> Condition.THUNDER
        i == "sleet" || cond == "sleet" -> Condition.SLEET
        i == "snow" || cond == "snow" -> if ((pr ?: 0.0) > 2.5) Condition.HEAVY_SNOW else Condition.SNOW
        i == "hail" -> Condition.SHOWERS
        i == "rain" || (pr ?: 0.0) >= 0.1 -> if ((pr ?: 0.0) >= 7.5) Condition.HEAVY_RAIN else if ((pr ?: 0.0) < 0.3) Condition.DRIZZLE else Condition.RAIN
        i == "fog" || cond == "fog" -> Condition.FOG
        cloud == null -> when (i) { "clear-day", "clear-night" -> Condition.CLEAR; "partly-cloudy-day", "partly-cloudy-night" -> Condition.PARTLY; "cloudy" -> Condition.CLOUDY; else -> Condition.UNKNOWN }
        else -> cloudCond(cloud)
    }
}

class MetNorway(private val http: Http) : WeatherProvider {
    override val id = "met-norway"; override val title = "MET Norway"; override val subtitle = "Norwegisches Wetterinstitut, weltweit"
    override val attribution = "Daten von MET Norway (CC BY 4.0)"
    override suspend fun load(p: Place): Weather {
        val q = buildMap { put("lat", fmt(p.lat)); put("lon", fmt(p.lon)); p.elevation?.let { put("altitude", "${it.toInt()}") } }
        val j = http.api.json("https://api.met.no/weatherapi/locationforecast/2.0/complete", q)
        val ts = j.obj("properties").arr("timeseries") ?: error("Keine Daten")
        // Zeitzone liefert MET nicht: kurze, gecachte Abfrage; sonst Gerätezeitzone
        val zone = runCatching { http.api.json("https://api.open-meteo.com/v1/forecast", mapOf("latitude" to fmt(p.lat), "longitude" to fmt(p.lon), "timezone" to "auto", "daily" to "sunrise", "forecast_days" to "1")).str("timezone") }.getOrNull() ?: ZoneId.systemDefault().id
        val raw = ts.map { e ->
            val t = Instant.parse(e.str("time")!!).epochSecond; val data = e.obj("data"); val i = data.obj("instant").obj("details")
            val n1 = data.obj("next_1_hours"); val n6 = data.obj("next_6_hours"); val n = n1 ?: n6; val sixH = n1 == null
            val pr = n?.obj("details").num("precipitation_amount"); val code = n?.obj("summary").str("symbol_code")
            val w = i.num("wind_speed")?.times(3.6); val temp = i.num("air_temperature")
            Triple(Hour(t, symbol(code, i.num("cloud_area_fraction")), Astro.isDay(t, p.lat, p.lon), temp, i.num("apparent_air_temperature") ?: Meteo.apparent(temp, i.num("relative_humidity"), w), i.num("dew_point_temperature"), i.num("relative_humidity"), i.num("air_pressure_at_sea_level"),
                n?.obj("details").num("probability_of_precipitation"), pr, null, w, i.num("wind_speed_of_gust")?.times(3.6), i.num("wind_from_direction"), i.num("cloud_area_fraction"), null, i.num("ultraviolet_index_clear_sky")), sixH, n6?.obj("details"))
        }
        val z = ZoneId.of(zone); val hours = raw.map { it.first }
        val days = aggregate(hours, z, p).map { d ->
            val ext = raw.filter { Instant.ofEpochSecond(it.first.time).atZone(z).toLocalDate().toEpochDay() == d.epochDay }.mapNotNull { it.third }
            d.copy(tMin = listOfNotNull(d.tMin, ext.mapNotNull { it.num("air_temperature_min") }.minOrNull()).minOrNull(), tMax = listOfNotNull(d.tMax, ext.mapNotNull { it.num("air_temperature_max") }.maxOrNull()).maxOrNull())
        }
        return Weather(id, System.currentTimeMillis(), zone, nearest(hours), hours, days)
    }
    private fun symbol(s: String?, cloud: Double?): Condition = when {
        s == null -> cloud?.let(::cloudCond) ?: Condition.UNKNOWN
        "thunder" in s -> Condition.THUNDER; "sleet" in s -> Condition.SLEET
        "heavysnow" in s -> Condition.HEAVY_SNOW; "snowshowers" in s -> Condition.SNOW_SHOWERS; "snow" in s -> Condition.SNOW
        "heavyrain" in s -> Condition.HEAVY_RAIN; "rainshowers" in s -> Condition.SHOWERS; "lightrain" in s -> Condition.DRIZZLE; "rain" in s -> Condition.RAIN
        "fog" in s -> Condition.FOG; "clearsky" in s -> Condition.CLEAR; "fair" in s -> Condition.MOSTLY_CLEAR; "partlycloudy" in s -> Condition.PARTLY; else -> Condition.CLOUDY
    }
}

/** Spurenniederschlag mit sehr geringer Wahrscheinlichkeit nicht als Regen darstellen. */
private fun Hour.plausible() = if (cond.isRain && (precip ?: 1.0) < .1 && (precipProb ?: 100.0) < 15 && cloud != null) copy(cond = cloudCond(cloud)) else this
internal fun cloudCond(c: Double) = when { c < 12 -> Condition.CLEAR; c < 30 -> Condition.MOSTLY_CLEAR; c < 65 -> Condition.PARTLY; c < 88 -> Condition.CLOUDY; else -> Condition.OVERCAST }
internal fun nearest(h: List<Hour>): Hour { val now = System.currentTimeMillis() / 1000; return h.lastOrNull { it.time <= now } ?: h.first() }

/** Tageswerte aus Stundenwerten für Anbieter ohne eigene Tagesdaten. */
internal fun aggregate(hours: List<Hour>, zone: ZoneId, p: Place): List<Day> {
    val today = LocalDate.now(zone).toEpochDay()
    return hours.groupBy { Instant.ofEpochSecond(it.time).atZone(zone).toLocalDate().toEpochDay() }.filterKeys { it in today until today + FORECAST_DAYS }.toSortedMap().map { (d, l) ->
        val s = Astro.sun(d, p.lat, p.lon); val dayH = l.filter { it.isDay }.ifEmpty { l }
        val severe = l.filter { (it.precip ?: 0.0) >= .2 || it.cond == Condition.THUNDER }.map { it.cond }
        val cond = if (severe.size >= 2) severe.maxBy { it.ordinal.let { o -> if (o > Condition.THUNDER.ordinal) -1 else o } } else dayH.mapNotNull { it.cloud }.takeIf { it.isNotEmpty() }?.average()?.let(::cloudCond) ?: dayH.groupingBy { it.cond }.eachCount().maxBy { it.value }.key
        val windy = l.filter { it.wind != null && it.windDir != null }; val x = windy.sumOf { it.wind!! * sin(Math.toRadians(it.windDir!!)) }; val y = windy.sumOf { it.wind!! * cos(Math.toRadians(it.windDir!!)) }
        Day(d, cond, l.mapNotNull { it.temp }.minOrNull(), l.mapNotNull { it.temp }.maxOrNull(), l.mapNotNull { it.precipProb }.maxOrNull(), l.mapNotNull { it.precip }.takeIf { it.isNotEmpty() }?.sum(), l.mapNotNull { it.wind }.maxOrNull(), l.mapNotNull { it.gust }.maxOrNull(),
            if (windy.isEmpty()) null else (Math.toDegrees(atan2(x, y)) + 360) % 360, null, l.mapNotNull { it.uv }.maxOrNull(), s.rise, s.set, null)
    }
}
