package de.wetterpro.android.ui.fx

import de.wetterpro.android.data.model.Condition
import de.wetterpro.android.data.model.Weather
import de.wetterpro.android.data.settings.FxLevel
import de.wetterpro.android.ui.components.Scene

/** Vorschau der Effekte. Ändert nur die Darstellung, niemals angezeigte Wetterwerte. */
enum class Demo(val de: String, val scene: Scene, val cloud: Double, val wind: Double, val rain: Float = 0f) {
    HEITER("Heiter", Scene.SUN, 35.0, 14.0), WOLKIG("Wolkig", Scene.PARTLY, 60.0, 18.0), BEDECKT("Bedeckt", Scene.CLOUDY, 90.0, 22.0), REGEN("Regen", Scene.RAIN, 95.0, 20.0, .6f), STARK("Starkregen", Scene.HEAVY, 100.0, 38.0, 1f), GEWITTER("Gewitter", Scene.THUNDER, 100.0, 34.0, .85f), ABEND("Abendrot", Scene.SUNSET, 50.0, 10.0), NACHT("Nacht", Scene.NIGHT_CLOUDY, 60.0, 12.0)
}

/** Regenstärke für die Scheibe aus Wetterlage und gemeldeter Menge; null = es regnet am Ort gerade nicht oder die Daten sind veraltet. */
fun rainAmount(w: Weather?, now: Long = System.currentTimeMillis()): Float? { if (w == null || now - w.fetchedAt > 3 * 3600_000L) return null
    val base = when (w.current.cond) { Condition.DRIZZLE -> .30f; Condition.RAIN -> .60f; Condition.SHOWERS -> .60f; Condition.FREEZING_RAIN, Condition.SLEET -> .40f; Condition.HEAVY_RAIN -> 1f; Condition.THUNDER -> .85f; else -> return null }
    val mm = w.current.precip ?: return base; return (base + ((mm - 1.0) * .12).toFloat().coerceIn(-.15f, .25f)).coerceIn(.2f, 1f) }

fun glassLook(level: FxLevel, dynamic: Boolean, demo: Demo?, w: Weather?): RainLook? { if (level == FxLevel.OFF) return null
    val full = level == FxLevel.FULL; val a = if (demo != null) demo.rain.takeIf { it > 0f } else if (dynamic) rainAmount(w) else null
    val s = if (demo != null) SkyState(demo.scene, demo.cloud, demo.wind, 250.0) else SkyState(Scene.RAIN, null, w?.current?.wind, w?.current?.windDir)
    return a?.let { RainLook(if (full) it else it * .55f, full, s.blow) } }
