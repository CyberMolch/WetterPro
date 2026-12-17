package de.wetterpro.android.ui.hero

import androidx.annotation.DrawableRes
import de.wetterpro.android.R
import de.wetterpro.android.data.model.Condition
import de.wetterpro.android.data.model.Hour
import de.wetterpro.android.data.model.Snow
import de.wetterpro.android.data.model.Weather
import de.wetterpro.android.domain.Astro
import de.wetterpro.android.domain.LandType
import de.wetterpro.android.ui.components.Scene
import de.wetterpro.android.ui.fx.Demo

/** Bildvarianten je Landschaft laut asset_manifest.json. */
enum class Variant { DAY, NIGHT, OVERCAST, WINTER }
/** [horizon] = Lage des Horizonts im Bild (0 oben, 1 unten). [mask] trennt Himmel und Boden, damit Wolken dahinter ziehen. */
class Photo(@DrawableRes val res: Int, @DrawableRes val mask: Int, val horizon: Float)

val PHOTOS: Map<LandType, Map<Variant, Photo>> = mapOf(
    LandType.FLATLAND to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_flatland_day, R.drawable.wpm_flatland_day, 0.844f), Variant.NIGHT to Photo(R.drawable.wp_bg_flatland_night, R.drawable.wpm_flatland_night, 0.844f), Variant.OVERCAST to Photo(R.drawable.wp_bg_flatland_overcast, R.drawable.wpm_flatland_overcast, 0.844f), Variant.WINTER to Photo(R.drawable.wp_bg_flatland_winter, R.drawable.wpm_flatland_winter, 0.853f)),
    LandType.HILLS to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_hills_day, R.drawable.wpm_hills_day, 0.632f), Variant.NIGHT to Photo(R.drawable.wp_bg_hills_night, R.drawable.wpm_hills_night, 0.635f), Variant.OVERCAST to Photo(R.drawable.wp_bg_hills_overcast, R.drawable.wpm_hills_overcast, 0.635f), Variant.WINTER to Photo(R.drawable.wp_bg_hills_winter, R.drawable.wpm_hills_winter, 0.703f)),
    LandType.MOUNTAINS to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_mountains_day, R.drawable.wpm_mountains_day, 0.541f), Variant.NIGHT to Photo(R.drawable.wp_bg_mountains_night, R.drawable.wpm_mountains_night, 0.541f), Variant.OVERCAST to Photo(R.drawable.wp_bg_mountains_overcast, R.drawable.wpm_mountains_overcast, 0.541f), Variant.WINTER to Photo(R.drawable.wp_bg_mountains_winter, R.drawable.wpm_mountains_winter, 0.515f)),
    LandType.COAST to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_coast_day, R.drawable.wpm_coast_day, 0.647f), Variant.NIGHT to Photo(R.drawable.wp_bg_coast_night, R.drawable.wpm_coast_night, 0.647f), Variant.OVERCAST to Photo(R.drawable.wp_bg_coast_overcast, R.drawable.wpm_coast_overcast, 0.65f), Variant.WINTER to Photo(R.drawable.wp_bg_coast_winter, R.drawable.wpm_coast_winter, 0.653f)),
    LandType.CITY to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_city_day, R.drawable.wpm_city_day, 0.7f), Variant.NIGHT to Photo(R.drawable.wp_bg_city_night, R.drawable.wpm_city_night, 0.7f), Variant.OVERCAST to Photo(R.drawable.wp_bg_city_overcast, R.drawable.wpm_city_overcast, 0.7f), Variant.WINTER to Photo(R.drawable.wp_bg_city_winter, R.drawable.wpm_city_winter, 0.615f)),
    LandType.LAKE to mapOf(Variant.DAY to Photo(R.drawable.wp_bg_lake_day, R.drawable.wpm_lake_day, 0.662f), Variant.NIGHT to Photo(R.drawable.wp_bg_lake_night, R.drawable.wpm_lake_night, 0.662f), Variant.OVERCAST to Photo(R.drawable.wp_bg_lake_overcast, R.drawable.wpm_lake_overcast, 0.659f), Variant.WINTER to Photo(R.drawable.wp_bg_lake_winter, R.drawable.wpm_lake_winter, 0.55f)),
)

/** Tageszeit am Ort aus den tatsächlichen Sonnenzeiten. */
enum class Phase(val de: String) { DAWN("Morgendämmerung"), SUNRISE("Sonnenaufgang"), DAY("Tag"), SUNSET("Sonnenuntergang"), DUSK("Abenddämmerung"), NIGHT("Nacht") }
/** [warm] = Stärke des Abend- bzw. Morgenrots, [dark] = Übergang vom Tag (0) zur Nacht (1). */
data class Light(val phase: Phase, val day: Boolean, val warm: Float, val dark: Float)

private fun ramp(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** Sonnenzeiten des Anbieters; fehlen sie oder sind sie unbrauchbar, werden sie für die Koordinaten berechnet. */
fun lightAt(w: Weather?, lat: Double, lon: Double, now: Long): Light {
    val off = java.time.ZoneId.of(runCatching { java.time.ZoneId.of(w?.zone ?: "UTC").id }.getOrDefault("UTC")).rules.getOffset(java.time.Instant.ofEpochSecond(now)).totalSeconds; val today = Math.floorDiv(now + off, 86400L)
    val ev = ArrayList<Pair<Long, Boolean>>(); var polarDay = false; var none = 0   // (Zeitpunkt, Aufgang?)
    for (d in today - 1..today + 1) { val x = w?.days?.firstOrNull { it.epochDay == d }; val ok = x?.sunrise != null && x.sunset != null && x.sunset > x.sunrise && kotlin.math.abs(x.sunrise - (d * 86400 - off)) < 2 * 86400
        val (r, s) = if (ok) x!!.sunrise!! to x.sunset!! else Astro.sun(d, lat, lon).let { if (it.rise == null || it.set == null) { if (d == today) { none++; polarDay = it.polarDay }; null } else it.rise to it.set } ?: continue
        ev += r to true; ev += s to false }
    if (none > 0 || ev.isEmpty()) return if (polarDay) Light(Phase.DAY, true, 0f, 0f) else Light(Phase.NIGHT, false, 0f, 1f)
    ev.sortBy { it.first }; val last = ev.lastOrNull { it.first <= now }; val next = ev.firstOrNull { it.first > now }; val day = last?.second ?: !(next?.second ?: true)
    val near = listOfNotNull(last, next).minBy { kotlin.math.abs(it.first - now) }; val m = kotlin.math.abs(near.first - now) / 60f * (if (day) 1 else -1); val rise = near.second
    val phase = when { m >= 45 -> Phase.DAY; m >= 0 -> if (rise) Phase.SUNRISE else Phase.SUNSET; m > -40 -> if (rise) Phase.DAWN else Phase.DUSK; else -> Phase.NIGHT }
    return Light(phase, day, ramp(-40f, -4f, m) * (1 - ramp(8f, 60f, m)), 1 - ramp(-35f, 15f, m))
}

/** Himmel bedeckt, Niederschlag oder Nebel: laut Manifest die Variante „overcast“. */
val Condition.covered: Boolean get() = this !in setOf(Condition.CLEAR, Condition.MOSTLY_CLEAR, Condition.PARTLY, Condition.UNKNOWN)

/** Nur eine bekannte Schneedecke ab 1 cm zählt. Fehlende Werte und Schneefall allein bedeuten keine Winterlandschaft. */
fun snowCover(s: Snow?, now: Long = System.currentTimeMillis()): Boolean = s != null && now - s.fetchedAt < 36 * 3600_000L && ((s.local?.depth ?: s.modelDepth) ?: 0.0) >= 1.0

/** Beschreibt den Landschaftshintergrund. [photo] null = neutraler dunkelblauer Verlauf (Landschaft oder Wetter unbekannt). */
data class Backdrop(val photo: Photo?, val variant: Variant, val scene: Scene, val night: Float, val cloudNight: Float, val warm: Float, val dusk: Float, val evening: Boolean, val lampX: Float = .53f, val lampY: Float = .50f)

fun backdrop(land: LandType?, cond: Condition, light: Light, snow: Boolean, scene: Scene): Backdrop {
    val v = if (snow) Variant.WINTER else if (cond.covered) Variant.OVERCAST else if (light.dark > .80f) Variant.NIGHT else Variant.DAY; val own = scene == Scene.NIGHT || scene == Scene.NIGHT_CLOUDY
    val fixed = v == Variant.OVERCAST || v == Variant.WINTER; val grey = if (cond.covered) .30f else 1f
    return Backdrop(land?.let { PHOTOS.getValue(it).getValue(v) }, v, scene, if (fixed) light.dark else 0f, if (own) 0f else if (fixed) light.dark else 0f, light.warm * grey, if (v == Variant.DAY) light.dark else 0f, light.phase == Phase.SUNSET || light.phase == Phase.DUSK)
}

/** Große Wetterillustrationen. [lx], [ly] = Mitte von Sonne bzw. Mond im Bild, von dort geht das Licht aus. [box] = sichtbarer Teil (links, oben, rechts, unten). */
enum class HeroArtwork(val key: String, @DrawableRes val res: Int, val lx: Float = .5f, val ly: Float = .5f, val box: FloatArray) {
    CLEAR_DAY("clear_day", R.drawable.wp_hero_clear_day, .495f, .525f, box = floatArrayOf(.225f, .175f, .770f, .875f)), CLEAR_NIGHT("clear_night", R.drawable.wp_hero_clear_night, .55f, .50f, box = floatArrayOf(.255f, .228f, .647f, .769f)),
    PARTLY_DAY("partly_cloudy_day", R.drawable.wp_hero_partly_cloudy_day, .66f, .43f, box = floatArrayOf(.072f, .244f, .860f, .822f)), PARTLY_NIGHT("partly_cloudy_night", R.drawable.wp_hero_partly_cloudy_night, .60f, .42f, box = floatArrayOf(.080f, .225f, .875f, .781f)),
    MOSTLY_DAY("mostly_cloudy_day", R.drawable.wp_hero_mostly_cloudy_day, .675f, .32f, box = floatArrayOf(.122f, .212f, .922f, .784f)), OVERCAST("overcast", R.drawable.wp_hero_overcast, box = floatArrayOf(.107f, .203f, .915f, .769f)), DRIZZLE("drizzle", R.drawable.wp_hero_drizzle, box = floatArrayOf(.083f, .206f, .890f, .759f)), RAIN("rain", R.drawable.wp_hero_rain, box = floatArrayOf(.077f, .209f, .890f, .803f)), HEAVY_RAIN("heavy_rain", R.drawable.wp_hero_heavy_rain, box = floatArrayOf(.107f, .134f, .922f, .869f)),
    SHOWERS_DAY("showers_day", R.drawable.wp_hero_showers_day, .68f, .275f, box = floatArrayOf(.107f, .119f, .895f, .859f)), SHOWERS_NIGHT("showers_night", R.drawable.wp_hero_showers_night, .64f, .30f, box = floatArrayOf(.100f, .156f, .877f, .844f)), THUNDERSTORM("thunderstorm", R.drawable.wp_hero_thunderstorm, box = floatArrayOf(.070f, .131f, .897f, .872f)),
    LIGHT_SNOW("light_snow", R.drawable.wp_hero_light_snow, box = floatArrayOf(.128f, .153f, .902f, .822f)), HEAVY_SNOW("heavy_snow", R.drawable.wp_hero_heavy_snow, box = floatArrayOf(.102f, .138f, .895f, .831f)), SLEET("sleet", R.drawable.wp_hero_sleet, box = floatArrayOf(.105f, .147f, .885f, .822f)), FOG("fog", R.drawable.wp_hero_fog, box = floatArrayOf(.080f, .212f, .880f, .787f)), HAIL("hail", R.drawable.wp_hero_hail, box = floatArrayOf(.120f, .094f, .875f, .884f)),
    FREEZING_RAIN("freezing_rain", R.drawable.wp_hero_freezing_rain, box = floatArrayOf(.107f, .094f, .890f, .887f)), WIND("wind", R.drawable.wp_hero_wind, box = floatArrayOf(.087f, .153f, .910f, .831f)), FROST("frost", R.drawable.wp_hero_frost, box = floatArrayOf(.085f, .097f, .915f, .900f))
}

/**
 * Illustration zum gemeldeten Wetter, Zuordnung wie im Manifest. Hagel nur, wenn der Dienst ihn meldet.
 * Wind und Frost ersetzen das Bild nur bei trockenem Wetter und wenn sie wirklich bestimmend sind:
 * mittlerer Wind ab 39 km/h (Windstärke 6) oder Böen ab 62 km/h (Stärke 8), bzw. strenger Frost ab −10 °C (Stufe des DWD).
 */
fun heroFor(h: Hour, day: Boolean): HeroArtwork? { val c = h.cond; if (c == Condition.UNKNOWN) return null; if (h.hail == true) return HeroArtwork.HAIL
    if (c in setOf(Condition.CLEAR, Condition.MOSTLY_CLEAR, Condition.PARTLY, Condition.CLOUDY, Condition.OVERCAST)) { if ((h.wind ?: 0.0) >= 39 || (h.gust ?: 0.0) >= 62) return HeroArtwork.WIND; if (h.temp != null && h.temp <= -10) return HeroArtwork.FROST }
    return when (c) { Condition.CLEAR -> if (day) HeroArtwork.CLEAR_DAY else HeroArtwork.CLEAR_NIGHT; Condition.MOSTLY_CLEAR, Condition.PARTLY -> if (day) HeroArtwork.PARTLY_DAY else HeroArtwork.PARTLY_NIGHT
        Condition.CLOUDY -> if (day) HeroArtwork.MOSTLY_DAY else HeroArtwork.OVERCAST; Condition.OVERCAST -> HeroArtwork.OVERCAST; Condition.FOG -> HeroArtwork.FOG; Condition.DRIZZLE -> HeroArtwork.DRIZZLE; Condition.RAIN -> HeroArtwork.RAIN; Condition.HEAVY_RAIN -> HeroArtwork.HEAVY_RAIN
        Condition.SHOWERS -> if (day) HeroArtwork.SHOWERS_DAY else HeroArtwork.SHOWERS_NIGHT; Condition.FREEZING_RAIN -> HeroArtwork.FREEZING_RAIN; Condition.SLEET -> HeroArtwork.SLEET; Condition.SNOW, Condition.SNOW_SHOWERS -> HeroArtwork.LIGHT_SNOW; Condition.HEAVY_SNOW -> HeroArtwork.HEAVY_SNOW; Condition.THUNDER -> HeroArtwork.THUNDERSTORM; Condition.UNKNOWN -> null } }

/** Bilder der Effekt-Vorschau; Landschaft und Messwerte bleiben die des echten Ortes. */
fun Demo.hour(): Hour { val c = when (this) { Demo.HEITER -> Condition.MOSTLY_CLEAR; Demo.WOLKIG, Demo.ABEND, Demo.NACHT -> Condition.PARTLY; Demo.BEDECKT -> Condition.OVERCAST; Demo.REGEN -> Condition.RAIN; Demo.STARK -> Condition.HEAVY_RAIN; Demo.GEWITTER, Demo.HAGEL -> Condition.THUNDER; Demo.SCHNEE -> Condition.SNOW; Demo.STURM -> Condition.HEAVY_SNOW; Demo.FROST -> Condition.CLEAR; Demo.EISREGEN -> Condition.FREEZING_RAIN; Demo.NEBEL -> Condition.FOG }
    return Hour(0, c, isDay = this != Demo.NACHT && this != Demo.FROST, temp = if (this == Demo.FROST) -12.0 else null, hail = hail > 0) }
fun Demo.light(): Light = when (this) { Demo.NACHT, Demo.FROST -> Light(Phase.NIGHT, false, 0f, 1f); Demo.ABEND -> Light(Phase.SUNSET, true, 1f, .35f); else -> Light(Phase.DAY, true, 0f, 0f) }
val Demo.snowy: Boolean get() = this == Demo.SCHNEE || this == Demo.STURM
