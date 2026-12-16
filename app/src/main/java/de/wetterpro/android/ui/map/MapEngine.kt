package de.wetterpro.android.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

object Merc {
    fun x(lon: Double) = (lon + 180) / 360
    fun y(lat: Double): Double { val l = Math.toRadians(lat.coerceIn(-85.0, 85.0)); return .5 - ln(tan(PI / 4 + l / 2)) / (2 * PI) }
    fun lon(x: Double) = x * 360 - 180
    fun lat(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))
    const val HALF = 20037508.342789244
    fun mx(x: Double) = x * 2 * HALF - HALF
    fun my(y: Double) = HALF - y * 2 * HALF
}

data class Box(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
    fun contains(o: Box) = o.x0 >= x0 && o.y0 >= y0 && o.x1 <= x1 && o.y1 <= y1
    val w get() = x1 - x0; val h get() = y1 - y0
    fun expand(f: Double) = Box(x0 - w * f, (y0 - h * f).coerceAtLeast(0.0), x1 + w * f, (y1 + h * f).coerceAtMost(1.0))
}

/** Kartenausschnitt: Mittelpunkt in Web-Mercator (0..1) und stufenloser Zoom. */
@Stable
class MapState(lat: Double, lon: Double, zoom: Double, val minZoom: Double = 2.2, val maxZoom: Double = 10.5) {
    var cx by mutableDoubleStateOf(Merc.x(lon)); private set
    var cy by mutableDoubleStateOf(Merc.y(lat)); private set
    var zoom by mutableDoubleStateOf(zoom); private set
    var w by mutableIntStateOf(0); var h by mutableIntStateOf(0); var density = 2.0
    val world: Double get() = 256 * density * 2.0.pow(zoom)
    val view: Box get() { val s = world; return Box(cx - w / 2 / s, cy - h / 2 / s, cx + w / 2 / s, cy + h / 2 / s) }
    fun sx(x: Double) = ((x - cx) * world + w / 2.0).toFloat()
    fun sy(y: Double) = ((y - cy) * world + h / 2.0).toFloat()
    fun center(lat: Double, lon: Double, z: Double = zoom) { cx = Merc.x(lon); cy = Merc.y(lat); zoom = z.coerceIn(minZoom, maxZoom) }
    fun transform(centroid: Offset, pan: Offset, scale: Float) {
        val s0 = world; val fx = cx + (centroid.x - w / 2) / s0; val fy = cy + (centroid.y - h / 2) / s0
        zoom = (zoom + ln(scale.toDouble()) / ln(2.0)).coerceIn(minZoom, maxZoom); val s = world
        cx = (fx - (centroid.x + pan.x - w / 2) / s).coerceIn(0.0, 1.0); cy = (fy - (centroid.y + pan.y - h / 2) / s).coerceIn(0.02, 0.98)
    }
    fun zoomBy(d: Double) = transform(Offset(w / 2f, h / 2f), Offset.Zero, 2.0.pow(d).toFloat())
}

/** Offline-Vektorgrundkarte (Natural Earth, Kreisgrenzen BKG), wird im Hintergrund in Kacheln gezeichnet. */
class Basemap private constructor(ctx: Context) {
    private class F(val kind: Int, val minZ: Int, val closed: Boolean, val pts: IntArray) {
        val x0: Int; val y0: Int; val x1: Int; val y1: Int
        init { var a = Int.MAX_VALUE; var b = Int.MAX_VALUE; var c = Int.MIN_VALUE; var d = Int.MIN_VALUE; for (i in pts.indices step 2) { a = minOf(a, pts[i]); c = maxOf(c, pts[i]); b = minOf(b, pts[i + 1]); d = maxOf(d, pts[i + 1]) }; x0 = a; y0 = b; x1 = c; y1 = d }
    }
    private val features: List<F> by lazy {
        DataInputStream(GZIPInputStream(ctx.assets.open("basemap.bin"), 65536).buffered(65536)).use { d -> List(d.readInt()) { val k = d.readUnsignedByte(); val z = d.readUnsignedByte(); val c = d.readUnsignedByte() == 1; val n = d.readInt(); F(k, z, c, IntArray(n * 2) { d.readInt() }) }.sortedBy { if (it.kind == 5) 2 else it.kind } }
    }
    private val cache = object : LruCache<Long, Bitmap>(28 * 1024) { override fun sizeOf(k: Long, v: Bitmap) = v.byteCount / 1024 }
    private fun key(z: Int, x: Int, y: Int, light: Boolean) = (z.toLong() shl 50) or (x.toLong() shl 26) or (y.toLong() shl 2) or (if (light) 1L else 0L)
    fun cached(z: Int, x: Int, y: Int, light: Boolean): Bitmap? = cache.get(key(z, x, y, light))

    suspend fun tile(z: Int, x: Int, y: Int, light: Boolean): Bitmap = cached(z, x, y, light) ?: withContext(Dispatchers.Default) {
        val n = 1 shl z; val sz = SIZE; val b = Bitmap.createBitmap(sz, sz, Bitmap.Config.RGB_565); val c = Canvas(b)
        val sea = if (light) Color.rgb(190, 212, 232) else Color.rgb(5, 13, 27); val land = if (light) Color.rgb(238, 243, 248) else Color.rgb(15, 30, 50); c.drawColor(sea)
        val one = (1 shl 30).toDouble(); val tx = x.toDouble() / n; val ty = y.toDouble() / n; val sc = n * sz / one
        val m = one / n * .02; val bx0 = tx * one - m; val by0 = ty * one - m; val bx1 = (tx * one + one / n) + m; val by1 = (ty * one + one / n) + m
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }; val path = Path()
        for (f in features) {
            if (f.minZ > z || f.x1 < bx0 || f.x0 > bx1 || f.y1 < by0 || f.y0 > by1) continue
            path.rewind(); var lx = 0f; var ly = 0f
            for (i in f.pts.indices step 2) { val px = ((f.pts[i] - tx * one) * sc).toFloat(); val py = ((f.pts[i + 1] - ty * one) * sc).toFloat()
                if (i == 0) { path.moveTo(px, py); lx = px; ly = py } else if (kotlin.math.abs(px - lx) + kotlin.math.abs(py - ly) > .7f || i >= f.pts.size - 2) { path.lineTo(px, py); lx = px; ly = py } }
            when (f.kind) {
                0 -> { path.close(); p.style = Paint.Style.FILL; p.color = land }
                1 -> { path.close(); p.style = Paint.Style.FILL; p.color = sea }
                2 -> { p.style = Paint.Style.STROKE; p.strokeWidth = if (z >= 8) 2.2f else 1.3f; p.color = if (light) Color.rgb(170, 200, 226) else Color.rgb(24, 52, 84) }
                5 -> { p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = if (light) Color.rgb(206, 216, 226) else Color.rgb(32, 52, 76) }
                3 -> { p.style = Paint.Style.STROKE; p.strokeWidth = if (z >= 7) 2f else 1.4f; p.color = if (light) Color.rgb(150, 168, 188) else Color.rgb(74, 98, 126) }
                4 -> { p.style = Paint.Style.STROKE; p.strokeWidth = if (z >= 6) 3f else 2f; p.color = if (light) Color.rgb(104, 124, 148) else Color.rgb(140, 164, 192) }
            }
            c.drawPath(path, p)
        }
        cache.put(key(z, x, y, light), b); b
    }
    companion object { const val SIZE = 512; @Volatile private var i: Basemap? = null; fun get(c: Context) = i ?: synchronized(this) { i ?: Basemap(c.applicationContext).also { i = it } } }
}

class GeoImage(val bitmap: Bitmap, val box: Box)
