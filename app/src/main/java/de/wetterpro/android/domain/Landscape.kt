package de.wetterpro.android.domain

import kotlinx.serialization.Serializable

/** Landschaftstypen des Grafikpakets. */
enum class LandType(val de: String) { FLATLAND("Flachland"), HILLS("Hügelland / Mittelgebirge"), MOUNTAINS("Hochgebirge"), COAST("Küste"), CITY("Stadtgebiet"), LAKE("Seenlandschaft") }

/** Je Ort gespeichertes Ergebnis. Die Koordinaten gehören dazu, damit ein weitergezogener GPS-Ort neu bestimmt wird. */
@Serializable
data class Terrain(val type: LandType, val lat: Double, val lon: Double, val at: Long, val rules: Int = Landscape.RULES) {
    fun fits(la: Double, lo: Double, km: Double = 3.0) = Geo.distanceKm(lat, lon, la, lo) <= km
}

/**
 * Bestimmt die Landschaft eines Ortes aus Geodaten, nie aus dem Ortsnamen.
 *
 * Merkmale: Entfernung zur Küste und zum nächsten größeren See (Natural Earth), Großstadt am Ort (GeoNames) sowie
 * 99 Höhenpunkte im Umkreis von 14 km (Copernicus DEM GLO-90 über Open-Meteo). Entscheidend ist das Relief, also der Höhenunterschied
 * in der Umgebung; die absolute Höhe zählt nur zusammen mit dem Relief.
 *
 * Feste Reihenfolge bei Überschneidungen:
 *  1. Großstadt ab 500.000 Einwohnern   2. Küste bis 3 km (in Großstädten bis 1,1 km)   3. See ab 4 km² bis 2 km (nicht in Großstädten)
 *  4. Hochgebirge   5. Großstadt ab 100.000 Einwohnern   6. Hügelland/Mittelgebirge   7. Flachland
 */
object Landscape {
    const val RULES = 1
    val RADII = doubleArrayOf(1.0, 2.0, 3.5, 5.0, 7.0, 10.0, 14.0); const val RAYS = 14

    /** Punkte für die Höhenabfrage: Ort selbst und sieben Ringe. */
    fun points(lat: Double, lon: Double): List<Pair<Double, Double>> = listOf(lat to lon) + RADII.flatMap { r -> List(RAYS) { i -> val a = i * 2 * Math.PI / RAYS + r; (lat + r / 111.2 * Math.cos(a)).coerceIn(-89.9, 89.9) to wrap(lon + r / 111.2 / Math.cos(Math.toRadians(lat)).coerceAtLeast(.05) * Math.sin(a)) } }
    private fun wrap(x: Double) = if (x > 180) x - 360 else if (x < -180) x + 360 else x

    /** Was sich ohne Höhendaten sicher sagen lässt; null = erst mit Höhendaten entscheidbar. */
    fun fromMap(coastKm: Double, lakeKm: Double, cityPop: Int): LandType? = when {
        cityPop >= 500_000 -> LandType.CITY
        coastKm <= if (cityPop >= 100_000) 1.1 else 3.0 -> LandType.COAST
        cityPop < 100_000 && lakeKm <= 2.0 -> LandType.LAKE
        else -> null
    }

    /** @param elev Höhen in der Reihenfolge von [points]; null, wenn zu wenige gültige Werte vorliegen */
    fun fromRelief(elev: List<Double?>, cityPop: Int): LandType? { if (elev.count { it != null } < 60) return null
        fun range(n: Int) = elev.take(1 + RAYS * n).filterNotNull().let { l -> if (l.isEmpty()) 0.0 else l.max() - l.min() }
        val near = range(4); val wide = range(6); val h = elev.firstOrNull() ?: 0.0
        return when { near >= 750 || wide >= 1000 || h >= 1800 && wide >= 500 -> LandType.MOUNTAINS; cityPop >= 100_000 -> LandType.CITY; near >= 140 || wide >= 180 -> LandType.HILLS; else -> LandType.FLATLAND } }
}
