package de.wetterpro.android.data.model

import kotlinx.serialization.Serializable

/** Alle Werte metrisch; null bedeutet ausdrücklich „vom Anbieter nicht geliefert“. */
@Serializable
data class Place(
    val id: Long = 0,
    val name: String,
    val admin: String = "",
    val country: String = "",
    val countryCode: String = "",
    val lat: Double,
    val lon: Double,
    val elevation: Double? = null,
    val favorite: Boolean = false,
    val isGps: Boolean = false,
) {
    val region: String get() = listOf(admin, country).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
}

enum class Condition(val de: String) {
    CLEAR("Klar"), MOSTLY_CLEAR("Überwiegend klar"), PARTLY("Teilweise bewölkt"), CLOUDY("Bewölkt"), OVERCAST("Bedeckt"),
    FOG("Nebel"), DRIZZLE("Nieselregen"), RAIN("Regen"), HEAVY_RAIN("Starkregen"), SHOWERS("Regenschauer"),
    FREEZING_RAIN("Gefrierender Regen"), SLEET("Schneeregen"), SNOW("Schneefall"), HEAVY_SNOW("Starker Schneefall"),
    SNOW_SHOWERS("Schneeschauer"), THUNDER("Gewitter"), UNKNOWN("Keine Angabe");

    fun label(day: Boolean) = when {
        this == CLEAR && day -> "Sonnig"
        this == MOSTLY_CLEAR && day -> "Überwiegend sonnig"
        else -> de
    }
    val isSnow get() = this == SNOW || this == HEAVY_SNOW || this == SNOW_SHOWERS
    val isRain get() = this == DRIZZLE || this == RAIN || this == HEAVY_RAIN || this == SHOWERS || this == FREEZING_RAIN || this == SLEET

    companion object {
        /** Wettercodes für Gewitter mit Hagel bzw. Graupel. */
        fun hail(code: Int?): Boolean? = if (code == null) null else code == 96 || code == 99
        fun fromWmo(code: Int?): Condition = when (code) {
            0 -> CLEAR; 1 -> MOSTLY_CLEAR; 2 -> PARTLY; 3 -> OVERCAST
            45, 48 -> FOG; 51, 53, 55 -> DRIZZLE; 56, 57, 66, 67 -> FREEZING_RAIN
            61, 63 -> RAIN; 65 -> HEAVY_RAIN; 80, 81 -> SHOWERS; 82 -> HEAVY_RAIN
            71, 73, 77 -> SNOW; 75 -> HEAVY_SNOW; 85 -> SNOW_SHOWERS; 86 -> HEAVY_SNOW
            95, 96, 99 -> THUNDER; else -> UNKNOWN
        }
    }
}

@Serializable
data class Hour(
    val time: Long,
    val cond: Condition = Condition.UNKNOWN,
    val isDay: Boolean = true,
    val temp: Double? = null,
    val feels: Double? = null,
    val dew: Double? = null,
    val humidity: Double? = null,
    val pressure: Double? = null,
    val precipProb: Double? = null,
    val precip: Double? = null,
    val snowfall: Double? = null,
    val wind: Double? = null,
    val gust: Double? = null,
    val windDir: Double? = null,
    val cloud: Double? = null,
    val visibility: Double? = null,
    val uv: Double? = null,
    /** Vom Dienst ausdrücklich gemeldeter Hagel; null = keine Angabe. */
    val hail: Boolean? = null,
)

@Serializable
data class Day(
    /** Epoch-Tag (lokal am Ort) */
    val epochDay: Long,
    val cond: Condition = Condition.UNKNOWN,
    val tMin: Double? = null,
    val tMax: Double? = null,
    val precipProb: Double? = null,
    val precip: Double? = null,
    val wind: Double? = null,
    val gust: Double? = null,
    val windDir: Double? = null,
    val sunHours: Double? = null,
    val uv: Double? = null,
    val sunrise: Long? = null,
    val sunset: Long? = null,
    val snowfall: Double? = null,
)

@Serializable
data class Weather(
    val provider: String,
    val fetchedAt: Long,
    val zone: String,
    val current: Hour,
    val hours: List<Hour>,
    val days: List<Day>,
    /** Hinweis, falls der gewählte Anbieter nicht erreichbar war */
    val fallbackFor: String? = null,
    val feelsComputed: Boolean = false,
)

@Serializable
data class AirQuality(val fetchedAt: Long, val aqi: Int?, val pm25: Double?, val pm10: Double?, val ozone: Double?, val no2: Double?)

// ---------------------------------------------------------------- Pollen
enum class PollenType(val de: String, val dwd: String?, val cams: String?) {
    HASEL("Hasel", "Hasel", null), ERLE("Erle", "Erle", "alder_pollen"), BIRKE("Birke", "Birke", "birch_pollen"),
    ESCHE("Esche", "Esche", null), GRAESER("Gräser", "Graeser", "grass_pollen"), ROGGEN("Roggen", "Roggen", null),
    BEIFUSS("Beifuß", "Beifuss", "mugwort_pollen"), AMBROSIA("Ambrosia", "Ambrosia", "ragweed_pollen"),
}

enum class PollenLevel(val de: String, val hint: String) {
    NONE("Keine", "keine Belastung"), LOW("Gering", "kaum Beschwerden"), MODERATE("Mäßig", "bei Empfindlichen möglich"),
    HIGH("Hoch", "häufig Beschwerden"), VERY_HIGH("Sehr hoch", "starke Beschwerden"),
}

@Serializable
data class PollenValue(val level: PollenLevel, /** 0..5 gefüllte Segmente */ val segments: Int, /** Originalangabe des Anbieters */ val original: String, val source: String)

@Serializable
data class PollenDay(val epochDay: Long, val values: Map<PollenType, PollenValue>)

@Serializable
data class Pollen(val fetchedAt: Long, val days: List<PollenDay>, val region: String? = null, val dwdUpdate: String? = null, val sources: List<String> = emptyList())

// ---------------------------------------------------------------- Schnee
@Serializable
data class SnowHour(val time: Long, val depth: Double?, val snowfall: Double?, val freezing: Double?, val snowLine: Double?, val t850: Double? = null, val w850: Double? = null, val h850: Double? = null, val t700: Double? = null, val w700: Double? = null, val h700: Double? = null)

@Serializable
data class SnowDay(val epochDay: Long, val depth: Double?, val snowfall: Double?, val probability: Double? = null, val cond: Condition = Condition.UNKNOWN)

@Serializable
data class SnowStation(val id: String, val name: String, val region: String, val lat: Double, val lon: Double, val elevation: Int, val distanceKm: Double, /** null = Station meldet aktuell keinen Wert */ val depth: Double?, val measuredAt: Long?, val change24h: Double? = null, val source: String)

@Serializable
data class Snow(
    val fetchedAt: Long, val zone: String, val elevation: Double?,
    val modelDepth: Double?, val modelChange24h: Double?, val modelNew24h: Double?, val expected24h: Double?,
    val freezingLevel: Double?, val snowLine: Double?, val snowLineEstimated: Boolean,
    val history: List<SnowDay>, val forecast: List<SnowDay>,
    val stations: List<SnowStation>, val stationsAvailable: Boolean,
    val t850: Double? = null, val w850: Double? = null, val h850: Double? = null, val t700: Double? = null, val w700: Double? = null, val h700: Double? = null,
) {
    /** Nur eine nahe Station auf ähnlicher Höhe zählt als Messwert für den Ort. */
    val local: SnowStation? get() = stations.filter { it.depth != null && it.distanceKm <= 25 && (elevation == null || kotlin.math.abs(it.elevation - elevation) <= 150) }.minByOrNull { it.distanceKm }
}

// ---------------------------------------------------------------- Warnungen
@Serializable
data class Alert(val id: String, val event: String, val headline: String, val level: Int, val onset: Long, val expires: Long?, val area: String, val description: String, val instruction: String, val source: String)

@Serializable
data class Alerts(val fetchedAt: Long, val source: String?, val items: List<Alert>) {
    fun active(now: Long = System.currentTimeMillis() / 1000) = items.filter { (it.expires ?: Long.MAX_VALUE) > now }.sortedByDescending { it.level }
}
