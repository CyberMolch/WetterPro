package de.wetterpro.android.ui.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import de.wetterpro.android.data.remote.Http
import de.wetterpro.android.data.remote.arr
import de.wetterpro.android.data.remote.num
import de.wetterpro.android.data.remote.obj
import de.wetterpro.android.data.remote.str
import de.wetterpro.android.data.settings.RadarSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.floor
import kotlin.math.roundToInt

/** Farbumsetzung: exakte DWD-Klassenfarben → App-Palette. Werte und Klassengrenzen bleiben unverändert. */
object Palettes {
    class Step(val label: String, val from: Int, val to: Int)
    private fun c(h: Long) = (0xFF000000 or h).toInt()
    val radar = listOf(Step("0,1", c(0x33FFFF), c(0x1E6FD9)), Step("0,2", c(0x1ACC9A), c(0x1E9BF0)), Step("0,4", c(0x019934), c(0x22C7E8)), Step("1", c(0x4DB31B), c(0x27C98F)), Step("2", c(0x99CC01), c(0x3FCB3F)), Step("3", c(0xCCE601), c(0xA6DE1F)),
        Step("5", c(0xFFFF01), c(0xFFE900)), Step("7,5", c(0xFFC401), c(0xFFC400)), Step("10", c(0xFF8901), c(0xFF8A00)), Step("15", c(0xFF4501), c(0xFF4A1C)), Step("30", c(0xFE0000), c(0xF01E2C)), Step("45", c(0xE5004C), c(0xF0288C)), Step("75", c(0xCC0098), c(0xD01FC0)), Step("100", c(0x6600CB), c(0x9B2FE0)), Step("150", c(0x0000FE), c(0x6A1FD0)))
    val temp = listOf(Step("<−30", c(0x7A0177), c(0x5B2A86)), Step("−30", c(0x680099), c(0x4B3FA8)), Step("−25", c(0x680099), c(0x4B3FA8)), Step("−20", c(0x0570B0), c(0x2F5FC4)), Step("−15", c(0x74A9CF), c(0x3B82DB)), Step("−10", c(0xBDC9E1), c(0x4FA8E8)), Step("−5", c(0xEDF8FB), c(0x7CCBEE)), Step("0", c(0xC7E9B4), c(0x3DB98A)), Step("5", c(0xFFFFB2), c(0x93C83E)), Step("10", c(0xFED976), c(0xF2CF3B)), Step("15", c(0xFEB24C), c(0xF5A524)), Step("20", c(0xFD8D3C), c(0xF27F22)), Step("25", c(0xFC4E2A), c(0xE9532A)), Step("30", c(0xE31A1C), c(0xD0252B)), Step("35", c(0xB10026), c(0x9A1230)), Step("40", c(0x4D0000), c(0x5C0A1E)))
    val rain1h = listOf(Step("0,1", c(0xC0C0C0), c(0x2F6FB8)), Step("2", c(0xFEFEC0), c(0x1E9BF0)), Step("5", c(0xFEFE5B), c(0x27C98F)), Step("10", c(0xCFF200), c(0xA6DE1F)), Step("15", c(0xA0D625), c(0xFFE900)), Step("20", c(0x36C969), c(0xFF8A00)), Step("25", c(0x00D7D7), c(0xF01E2C)), Step("30", c(0x00A6DD), c(0xD01FC0)), Step("40", c(0x0000FE), c(0x9B2FE0)))
    val snow = listOf(Step("0,1", c(0xC0C0C0), c(0x3C6FA8)), Step("2", c(0xFEFEC0), c(0x4E93CF)), Step("5", c(0xFEFE5B), c(0x6FB9EA)), Step("10", c(0xCFF200), c(0x9AD6F7)), Step("15", c(0xA0D625), c(0xC6E9FC)), Step("20", c(0x36C969), c(0xEAF7FF)), Step("25", c(0x00D7D7), c(0xD9C8FF)), Step("30", c(0x00A6DD), c(0xB99BFF)), Step("40", c(0x0000FE), c(0x9B6BFF)))

    fun recolor(b: Bitmap, steps: List<Step>, radar: Boolean = false): Bitmap = edit(b) { p ->
        val a = p ushr 24; if (a == 0) return@edit 0
        val r = p shr 16 and 255; val g = p shr 8 and 255; val bl = p and 255
        if (radar && kotlin.math.abs(r - g) < 4 && kotlin.math.abs(g - bl) < 4) return@edit (0x40 shl 24) or 0x0A1020
        if (radar && r > 150 && bl > 150 && g < 90 && a < 255 || radar && r > 244 && bl > 250 && g < 4) return@edit 0x2EFFFFFF
        var best = 0; var bd = Int.MAX_VALUE
        for (s in steps) { val dr = (s.from shr 16 and 255) - r; val dg = (s.from shr 8 and 255) - g; val db = (s.from and 255) - bl; val d = dr * dr + dg * dg + db * db; if (d < bd) { bd = d; best = s.to; if (d == 0) break } }
        if (bd > 12000) 0 else (a shl 24) or (best and 0xFFFFFF)
    }
    /** Schwarze Windfiedern/Linien hell einfärben. */
    fun tint(b: Bitmap, rgb: Int): Bitmap = edit(b) { p -> val a = p ushr 24; val l = ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3; if (a == 0) 0 else (minOf(255, a * 3 / 2) shl 24) or (if (l < 128) rgb and 0xFFFFFF else p and 0xFFFFFF) }
    /** Satellitenbild: dunkle (warme) Flächen durchsichtig, helle Wolken weiß. */
    fun clouds(b: Bitmap): Bitmap = edit(b) { p -> val l = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 5 + (p and 255) * 2) / 10; val a = ((l - 82) * 255 / 110).coerceIn(0, 235); if (p ushr 24 == 0) 0 else (a shl 24) or 0xE6EEF8 }
    private inline fun edit(b: Bitmap, f: (Int) -> Int): Bitmap { val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); var last = 0; var lv = 0; var init = false
        for (i in px.indices) { val p = px[i]; if (!init || p != last) { last = p; lv = f(p); init = true }; px[i] = lv }; return Bitmap.createBitmap(px, b.width, b.height, Bitmap.Config.ARGB_8888) }
}

data class Frame(val time: Long, val forecast: Boolean, val path: String? = null)
data class Timeline(val source: RadarSource, val frames: List<Frame>, val updated: Long)

enum class WeatherLayer(val de: String, val hint: String, val layer: String?, val source: String, val res: Int) {
    PRECIP("Niederschlag", "Stundensumme, ICON-EU", "Icon-eu_reg00625_fd_sl_TOTPREC01H", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_precip),
    TEMP("Temperatur", "2 m Höhe, ICON", "Icon_reg025_fd_sl_T2M", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_temp),
    WIND("Wind", "10 m Höhe, Windfiedern, ICON", "Icon_reg025_fd_sl_UV10M", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_wind),
    CLOUDS("Bewölkung", "Satellitenbild, alle 3 Stunden", "Satellite_meteosat_1km_euat_rgb_day_hrv_and_night_ir108_3h", "Deutscher Wetterdienst / EUMETSAT", de.wetterpro.android.R.drawable.map_clouds),
    PRESSURE("Luftdruck", "Meereshöhe, Isobaren in hPa, ICON", "Icon_reg025_fd_sl_PMSL", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_pressure),
    SNOWDEPTH("Schneehöhe", "Messwerte der Stationen", null, "DWD, GeoSphere Austria, SLF", de.wetterpro.android.R.drawable.map_snowdepth),
    SNOWFALL("Schneefall", "Summe seit Modellstart in mm Wasser, ICON-EU", "Icon-eu_reg00625_fd_sl_TOTSNOW", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_snowfall),
    WARNINGS("Unwetterwarnungen", "Amtliche Warnungen, nur Deutschland", "Warnungen_Gemeinden_vereinigt", "Deutscher Wetterdienst", de.wetterpro.android.R.drawable.map_warn);
    val timed get() = this in listOf(PRECIP, TEMP, WIND, PRESSURE, SNOWFALL)
}

class MapRepo(private val http: Http) {
    private val cache = object : LruCache<String, GeoImage>(48 * 1024) { override fun sizeOf(k: String, v: GeoImage) = v.bitmap.byteCount / 1024 }
    private val wms = "https://maps.dwd.de/geoserver/dwd"

    suspend fun timeline(want: RadarSource, lat: Double, lon: Double): Timeline = withContext(Dispatchers.IO) {
        val dwdArea = lat in 46.5..55.9 && lon in 3.5..17.0
        val src = if (want == RadarSource.AUTO) if (dwdArea) RadarSource.DWD else RadarSource.RAINVIEWER else want
        if (src == RadarSource.DWD) runCatching { dwdTimeline() }.getOrElse { if (it is CancellationException || want != RadarSource.AUTO) throw it; rvTimeline() } else rvTimeline()
    }
    private suspend fun dwdTimeline(): Timeline {
        val cap = http.api.raw("$wms/Radar_rv_product_1x1km_ger/wms", mapOf("service" to "WMS", "version" to "1.3.0", "request" to "GetCapabilities")).use { it.string() }
        val ref = Instant.parse(Regex("name=\"REFERENCE_TIME\" default=\"([^\"]+)\"").find(cap)!!.groupValues[1]).epochSecond
        // 10-Minuten-Schritte: 2 Stunden Messung, 2 Stunden Vorhersage (RV-Verfahren)
        return Timeline(RadarSource.DWD, (-12..12).map { Frame(ref + it * 600L, it > 0) }, ref)
    }
    private suspend fun rvTimeline(): Timeline {
        val j = http.api.json("https://api.rainviewer.com/public/weather-maps.json"); val host = j.str("host")
        val f = j.obj("radar").arr("past").orEmpty().map { Frame(it.num("time")!!.toLong(), false, host + it.str("path")) }
        return Timeline(RadarSource.RAINVIEWER, f, f.last().time)
    }

    fun peek(src: RadarSource, f: Frame, b: Box): GeoImage? = cache.get("r$src${f.time}${k(b)}")
    private fun k(b: Box) = "%.5f,%.5f,%.5f".format(b.x0, b.y0, b.x1)

    suspend fun radar(src: RadarSource, f: Frame, b: Box, pxW: Int): GeoImage = cache.get("r$src${f.time}${k(b)}") ?: withContext(Dispatchers.IO) {
        (if (src == RadarSource.DWD) wmsImage("Radar_rv_product_1x1km_ger", b, pxW, Instant.ofEpochSecond(f.time).toString()) { Palettes.recolor(it, Palettes.radar, true) } else rain(f, b)).also { cache.put("r$src${f.time}${k(b)}", it) }
    }

    suspend fun layer(l: WeatherLayer, time: Long?, b: Box, pxW: Int, light: Boolean): GeoImage {
        val key = "l$l$time$light${k(b)}"
        return cache.get(key) ?: withContext(Dispatchers.IO) { wmsImage(l.layer!!, b, pxW, time?.let { Instant.ofEpochSecond(it).toString() }) { bm -> when (l) {
            WeatherLayer.TEMP -> Palettes.recolor(bm, Palettes.temp); WeatherLayer.PRECIP -> Palettes.recolor(bm, Palettes.rain1h); WeatherLayer.SNOWFALL -> Palettes.recolor(bm, Palettes.snow)
            WeatherLayer.WIND -> Palettes.tint(bm, if (light) 0x0B4A6E else 0xBFF3E6); WeatherLayer.CLOUDS -> Palettes.clouds(bm); else -> bm } }.also { cache.put(key, it) } }
    }

    private suspend fun wmsImage(layer: String, b: Box, pxW: Int, time: String?, post: (Bitmap) -> Bitmap): GeoImage {
        val w = pxW.coerceIn(64, 1000); val h = (w * b.h / b.w).roundToInt().coerceIn(64, 1600)
        val q = buildMap { put("service", "WMS"); put("version", "1.3.0"); put("request", "GetMap"); put("crs", "EPSG:3857"); put("layers", "dwd:$layer"); put("styles", ""); put("format", "image/png"); put("transparent", "true")
            put("bbox", "${Merc.mx(b.x0)},${Merc.my(b.y1)},${Merc.mx(b.x1)},${Merc.my(b.y0)}"); put("width", "$w"); put("height", "$h"); time?.let { put("time", it) } }
        val bytes = http.api.raw("$wms/wms", q).use { it.bytes() }
        val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw java.io.IOException("Kein Kartenbild für diesen Zeitpunkt")
        return GeoImage(post(bm), b)
    }

    /** RainViewer liefert Kacheln bis Zoomstufe 7. */
    private suspend fun rain(f: Frame, b: Box): GeoImage {
        var z = 7; while (z > 1 && (floor(b.x1 * (1 shl z)) - floor(b.x0 * (1 shl z)) + 1) * (floor(b.y1 * (1 shl z)) - floor(b.y0 * (1 shl z)) + 1) > 8) z--
        val n = 1 shl z; val x0 = floor(b.x0 * n).toInt(); val x1 = floor(b.x1 * n).toInt(); val y0 = floor(b.y0 * n).toInt().coerceAtLeast(0); val y1 = floor(b.y1 * n).toInt().coerceAtMost(n - 1); val s = 256
        val out = Bitmap.createBitmap((x1 - x0 + 1) * s, (y1 - y0 + 1) * s, Bitmap.Config.ARGB_8888); val c = Canvas(out); val p = Paint(Paint.FILTER_BITMAP_FLAG); var ok = 0; var err: Exception? = null
        for (x in x0..x1) for (y in y0..y1) try { val by = http.api.raw("${f.path}/256/$z/${Math.floorMod(x, n)}/$y/2/1_1.png").use { it.bytes() }
            BitmapFactory.decodeByteArray(by, 0, by.size)?.let { c.drawBitmap(it, null, RectF((x - x0) * s * 1f, (y - y0) * s * 1f, (x - x0 + 1) * s * 1f, (y - y0 + 1) * s * 1f), p); ok++ } } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e }
        if (ok == 0) throw err ?: java.io.IOException("Keine Radardaten")
        return GeoImage(out, Box(x0.toDouble() / n, y0.toDouble() / n, (x1 + 1.0) / n, (y1 + 1.0) / n))
    }
}
