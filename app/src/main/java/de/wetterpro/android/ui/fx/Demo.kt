package de.wetterpro.android.ui.fx

import de.wetterpro.android.data.model.Condition
import de.wetterpro.android.data.model.Weather
import de.wetterpro.android.data.settings.FxLevel
import de.wetterpro.android.ui.components.Scene

/** Vorschau der Effekte. Ändert nur die Darstellung, niemals angezeigte Wetterwerte. */
enum class Demo(val de: String, val scene: Scene, val cloud: Double, val wind: Double, val rain: Float = 0f, val snow: Float = 0f, val hail: Float = 0f, val frost: Float = 0f, val fog: Float = 0f) {
    HEITER("Heiter", Scene.SUN, 35.0, 14.0), WOLKIG("Wolkig", Scene.PARTLY, 60.0, 18.0), BEDECKT("Bedeckt", Scene.CLOUDY, 90.0, 22.0), REGEN("Regen", Scene.RAIN, 95.0, 20.0, .6f), STARK("Starkregen", Scene.HEAVY, 100.0, 38.0, 1f), GEWITTER("Gewitter", Scene.THUNDER, 100.0, 34.0, .85f), ABEND("Abendrot", Scene.SUNSET, 50.0, 10.0),
    SCHNEE("Schnee", Scene.SNOW, 95.0, 9.0, snow = .65f), STURM("Schneesturm", Scene.SNOW, 100.0, 62.0, snow = 1f), FROST("Frost", Scene.NIGHT, 10.0, 5.0, frost = 1f), EISREGEN("Eisregen", Scene.RAIN, 100.0, 16.0, .4f, frost = .65f), HAGEL("Hagel", Scene.THUNDER, 100.0, 30.0, .25f, hail = 1f), NEBEL("Nebel", Scene.FOG, 100.0, 5.0, fog = 1f), NACHT("Nacht", Scene.NIGHT_CLOUDY, 60.0, 12.0)
}

/** Regenstärke für die Scheibe aus Wetterlage und gemeldeter Menge; null = es regnet am Ort gerade nicht oder die Daten sind veraltet. */
fun rainAmount(w: Weather?, now: Long = System.currentTimeMillis()): Float? { if (w == null || now - w.fetchedAt > 3 * 3600_000L) return null
    val base = when (w.current.cond) { Condition.DRIZZLE -> .30f; Condition.RAIN -> .60f; Condition.SHOWERS -> .60f; Condition.FREEZING_RAIN, Condition.SLEET -> .40f; Condition.HEAVY_RAIN -> 1f; Condition.THUNDER -> .85f; else -> return null }
    val mm = w.current.precip ?: return base; return (base + ((mm - 1.0) * .12).toFloat().coerceIn(-.15f, .25f)).coerceIn(.2f, 1f) }

fun glassLook(level: FxLevel, dynamic: Boolean, demo: Demo?, w: Weather?): RainLook? { if (level == FxLevel.OFF) return null
    val full = level == FxLevel.FULL; val a = if (demo != null) demo.rain.takeIf { it > 0f } else if (dynamic) rainAmount(w) else null
    val s = if (demo != null) SkyState(demo.scene, demo.cloud, demo.wind, 250.0) else SkyState(Scene.RAIN, null, w?.current?.wind, w?.current?.windDir)
    return a?.let { RainLook(if (full) it else it * .55f, full, s.blow) } }

private fun fresh(w: Weather?) = w?.takeIf { System.currentTimeMillis() - it.fetchedAt <= 3 * 3600_000L }?.current

/** Schnee, Hagel und Nebel in der Luft – nur, wenn der Wetterdienst sie für jetzt meldet. */
fun airLook(level: FxLevel, dynamic: Boolean, demo: Demo?, w: Weather?): AirLook? { if (level == FxLevel.OFF) return null; val full = level == FxLevel.FULL; val k = if (full) 1f else .55f
    if (demo != null) { val s = SkyState(demo.scene, demo.cloud, demo.wind, 250.0); return AirLook(demo.snow * k, demo.hail * k, demo.fog * k, full, s.blow, storm(demo.wind)).takeIf { it.any } }
    val c = (if (dynamic) fresh(w) else null) ?: return null; val s = SkyState(Scene.SNOW, null, c.wind, c.windDir)
    val snow = when (c.cond) { Condition.SNOW -> .60f; Condition.SNOW_SHOWERS -> .55f; Condition.HEAVY_SNOW -> 1f; Condition.SLEET -> .35f; else -> 0f }
    return AirLook(snow * k, (if (c.hail == true) .9f else 0f) * k, (if (c.cond == Condition.FOG) .9f else 0f) * k, full, s.blow, storm(c.wind)).takeIf { it.any } }
private fun storm(wind: Double?) = (((wind ?: 0.0) - 28) / 35).toFloat().coerceIn(0f, 1f)

/** Eisblumen bei gefrierendem Regen oder ab −3 °C; je kälter, desto weiter wachsen sie. */
fun frostAmount(level: FxLevel, dynamic: Boolean, demo: Demo?, w: Weather?): Float? { if (level == FxLevel.OFF) return null; val k = if (level == FxLevel.FULL) 1f else .6f
    if (demo != null) return demo.frost.takeIf { it > 0f }?.times(k); val c = (if (dynamic) fresh(w) else null) ?: return null; val t = c.temp
    return (if (c.cond == Condition.FREEZING_RAIN) .75f else if (t != null && t <= -3.0) (.35f + ((-3.0 - t) / 12).toFloat()).coerceAtMost(1f) else null)?.times(k) }
