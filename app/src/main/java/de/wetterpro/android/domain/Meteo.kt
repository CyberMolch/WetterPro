package de.wetterpro.android.domain

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Geo {
    fun distanceKm(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val r = PI / 180; val a = sin((la2 - la1) * r / 2).pow(2) + cos(la1 * r) * cos(la2 * r) * sin((lo2 - lo1) * r / 2).pow(2)
        return 12742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
    fun contains(ring: FloatArray, lon: Double, lat: Double): Boolean {
        var c = false; val n = ring.size / 2; var j = n - 1
        for (i in 0 until n) {
            val xi = ring[2 * i]; val yi = ring[2 * i + 1]; val xj = ring[2 * j]; val yj = ring[2 * j + 1]
            if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }
}

object Meteo {
    /** Gefühlte Temperatur (Steadman, australische Variante ohne Strahlung); Wind in km/h. */
    fun apparent(t: Double?, rh: Double?, windKmh: Double?): Double? {
        if (t == null || rh == null || windKmh == null) return null
        val e = rh / 100 * 6.105 * exp(17.27 * t / (237.7 + t)); return t + 0.33 * e - 0.70 * (windKmh / 3.6) - 4.0
    }
    private val DIRS = arrayOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")
    fun dir(deg: Double?): String? = deg?.let { DIRS[(floor((it + 22.5) / 45).toInt() % 8 + 8) % 8] }
    fun uvLabel(uv: Double?): String = when { uv == null -> "k. A."; uv < 2.5 -> "Niedrig"; uv < 5.5 -> "Mäßig"; uv < 7.5 -> "Hoch"; uv < 10.5 -> "Sehr hoch"; else -> "Extrem" }
    fun aqiLabel(a: Int?): String = when { a == null -> "k. A."; a <= 20 -> "Gut"; a <= 40 -> "Ordentlich"; a <= 60 -> "Mäßig"; a <= 80 -> "Schlecht"; a <= 100 -> "Sehr schlecht"; else -> "Extrem schlecht" }
}

/** Lokal berechnete Astronomie (Näherung, Genauigkeit im Minutenbereich). */
object Astro {
    data class Sun(val rise: Long?, val set: Long?, val polarDay: Boolean)

    /** Sonnenauf-/untergang als Epoch-Sekunden für den lokalen Tag (NOAA-Verfahren). */
    fun sun(epochDay: Long, lat: Double, lon: Double): Sun {
        fun calc(rise: Boolean): Double? {
            var t = 0.5 - lon / 360
            repeat(3) {
                val jc = (epochDay + t + 2440587.5 - 2451545.0) / 36525
                val l0 = (280.46646 + jc * (36000.76983 + jc * 0.0003032)) % 360; val m = 357.52911 + jc * (35999.05029 - 0.0001537 * jc)
                val ec = 0.016708634 - jc * 0.000042037; val mr = Math.toRadians(m)
                val c = sin(mr) * (1.914602 - jc * 0.004817) + sin(2 * mr) * 0.019993 + sin(3 * mr) * 0.000289
                val lam = Math.toRadians(l0 + c - 0.00569 - 0.00478 * sin(Math.toRadians(125.04 - 1934.136 * jc)))
                val ob = Math.toRadians(23.439 - 0.013 * jc + 0.00256 * cos(Math.toRadians(125.04 - 1934.136 * jc)))
                val dec = asin(sin(ob) * sin(lam)); val y = tan(ob / 2).pow(2); val l0r = Math.toRadians(l0)
                val eq = 4 * Math.toDegrees(y * sin(2 * l0r) - 2 * ec * sin(mr) + 4 * ec * y * sin(mr) * cos(2 * l0r) - .5 * y * y * sin(4 * l0r) - 1.25 * ec * ec * sin(2 * mr))
                val phi = Math.toRadians(lat); val ch = cos(Math.toRadians(90.833)) / (cos(phi) * cos(dec)) - tan(phi) * tan(dec)
                if (ch > 1 || ch < -1) return null
                val ha = Math.toDegrees(acos(ch)); t = (720 - 4 * (lon + if (rise) ha else -ha) - eq) / 1440
            }
            return t
        }
        val r = calc(true); val s = calc(false)
        val doy = (epochDay + 10) % 365.25; val decl = -23.44 * cos(2 * PI * doy / 365.25)
        fun abs(t: Double?) = t?.let { ((epochDay + it) * 86400).toLong() }
        return Sun(abs(r), abs(s), polarDay = r == null && lat * decl > 0)
    }

    fun isDay(time: Long, lat: Double, lon: Double): Boolean {
        val d = Math.floorDiv(time + (lon * 240).toLong(), 86400L); val s = sun(d, lat, lon)
        return if (s.rise == null || s.set == null) s.polarDay else time in s.rise until s.set
    }

    data class Moon(val phase: Double, val illumination: Double, val name: String)
    fun moon(time: Long): Moon {
        val d = time / 86400.0 + 2440587.5 - 2451545.0
        val ms = Math.toRadians(357.5291 + 0.98560028 * d); val ls = Math.toRadians(280.459 + 0.98564736 * d) + Math.toRadians(1.915) * sin(ms)
        val mm = Math.toRadians(134.963 + 13.064993 * d); val dd = Math.toRadians(297.850 + 12.190749 * d)
        val lm = Math.toRadians(218.316 + 13.176396 * d) + Math.toRadians(6.289) * sin(mm) + Math.toRadians(1.274) * sin(2 * dd - mm) + Math.toRadians(.658) * sin(2 * dd) - Math.toRadians(.186) * sin(ms)
        var e = atan2(sin(lm - ls), cos(lm - ls)); if (e < 0) e += 2 * PI
        val p = e / (2 * PI)
        val n = when { p < .03 || p > .97 -> "Neumond"; p < .22 -> "Zunehmende Sichel"; p < .28 -> "Erstes Viertel"; p < .47 -> "Zunehmender Mond"; p < .53 -> "Vollmond"; p < .72 -> "Abnehmender Mond"; p < .78 -> "Letztes Viertel"; else -> "Abnehmende Sichel" }
        return Moon(p, (1 - cos(e)) / 2, n)
    }
}
