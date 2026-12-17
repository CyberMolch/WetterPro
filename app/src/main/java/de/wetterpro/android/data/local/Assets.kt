package de.wetterpro.android.data.local

import android.content.Context
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.domain.Geo
import java.io.DataInputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

/** Mitgelieferte Offline-Daten: Orte (GeoNames), Postleitzahlen, DWD-Pollenregionen, DWD-Stationen. */
class Assets(private val ctx: Context) {
    class City(val name: String, val admin: String, val cc: String, val lat: Double, val lon: Double, val pop: Int, val elev: Int, val capital: Boolean)
    class Region(val gf: Int, val ring: FloatArray)
    class Station(val id: String, val name: String, val region: String, val lat: Double, val lon: Double, val elev: Int)

    private fun lines(n: String, gz: Boolean = true) = ctx.assets.open(n).let { if (gz) GZIPInputStream(it) else it }.bufferedReader().readLines()

    /** Nach Einwohnerzahl absteigend sortiert. */
    val cities: List<City> by lazy { lines("places.bin").map { l -> val r = l.split('\t'); City(r[0], r[1], r[2], r[3].toDouble(), r[4].toDouble(), r[5].toInt(), r[6].toInt(), r[7] == "1") } }
    /** Einwohnerzahl der Großstadt (ab 100.000), in deren Siedlungsgebiet der Punkt liegt, sonst 0. Liest nur den Anfang der nach Größe sortierten Liste. */
    fun bigCityAt(lat: Double, lon: Double): Int { GZIPInputStream(ctx.assets.open("places.bin")).bufferedReader().useLines { l -> for (x in l) { val r = x.split('\t'); val pop = r[5].toInt(); if (pop < 100_000) return 0; val la = r[3].toDouble(); if (kotlin.math.abs(la - lat) > .2) continue
        if (Geo.distanceKm(lat, lon, la, r[4].toDouble()) <= kotlin.math.sqrt(pop / 9425.0).coerceIn(2.5, 18.0)) return pop } }; return 0 }
    val stations: List<Station> by lazy { lines("dwd_stations.tsv", false).filter { it.isNotBlank() }.map { l -> val r = l.split('\t'); Station(r[0], r[1], r[2], r[3].toDouble(), r[4].toDouble(), r[5].toInt()) } }
    private val regions: List<Region> by lazy {
        DataInputStream(GZIPInputStream(ctx.assets.open("pollen_regions.bin")).buffered()).use { d -> List(d.readInt()) { val g = d.readShort().toInt(); val n = d.readInt(); Region(g, FloatArray(n * 2) { d.readFloat() }) } }
    }
    fun pollenRegion(lat: Double, lon: Double): Int? = regions.firstOrNull { Geo.contains(it.ring, lon, lat) }?.gf

    /** Ortsname zu Koordinaten – vollständig offline, es werden keine Daten übertragen. */
    fun reverse(lat: Double, lon: Double): Place? {
        val dLat = 0.6; val best = cities.filter { kotlin.math.abs(it.lat - lat) < dLat && kotlin.math.abs(it.lon - lon) < 1.0 }.minByOrNull { Geo.distanceKm(lat, lon, it.lat, it.lon) } ?: return null
        return Place(name = best.name, admin = best.admin, country = countryName(best.cc), countryCode = best.cc, lat = lat, lon = lon, elevation = null, isGps = true)
    }

    private val plz: List<String> by lazy { lines("plz.bin") }
    fun postcode(q: String, limit: Int = 12): List<Place> = plz.asSequence().filter { val a = it.indexOf('\t') + 1; it.startsWith(q, a) && (q.length >= 4) }.map { l -> val r = l.split('\t'); Place(name = r[2], admin = r[3], country = "${countryName(r[0])} · ${r[1]}", countryCode = r[0], lat = r[4].toDouble(), lon = r[5].toDouble()) }.take(limit).toList()
    fun search(q: String, limit: Int = 8): List<Place> = cities.asSequence().filter { it.name.startsWith(q, true) }.take(limit).map { Place(name = it.name, admin = it.admin, country = countryName(it.cc), countryCode = it.cc, lat = it.lat, lon = it.lon, elevation = it.elev.takeIf { e -> e > -9000 }?.toDouble()) }.toList()

    companion object { fun countryName(cc: String): String = if (cc.isBlank()) "" else Locale.Builder().setRegion(cc).build().getDisplayCountry(Locale.GERMAN) }
}
