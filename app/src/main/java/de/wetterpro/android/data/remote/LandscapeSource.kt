package de.wetterpro.android.data.remote

import android.content.Context
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.domain.Landscape
import de.wetterpro.android.domain.Terrain
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sqrt

/** Bestimmt die Landschaft eines Ortes: Küste, Seen und Großstädte offline, Relief mit einer einzigen Abfrage je Ort. */
open class LandscapeSource(private val ctx: Context, private val http: Http, private val assets: Assets) {
    /** @return null, wenn sich die Landschaft ohne Höhendaten nicht sicher bestimmen lässt und diese leer sind */
    open suspend fun load(p: Place): Terrain? { val (coast, lake) = water(p.lat, p.lon); val pop = assets.bigCityAt(p.lat, p.lon)
        val t = Landscape.fromMap(coast, lake, pop) ?: run { val pts = Landscape.points(p.lat, p.lon); val f = { x: Double -> String.format(java.util.Locale.US, "%.4f", x) }
            pace(); val a = http.api.json("https://api.open-meteo.com/v1/elevation", mapOf("latitude" to pts.joinToString(",") { f(it.first) }, "longitude" to pts.joinToString(",") { f(it.second) })).arr("elevation") ?: return null
            Landscape.fromRelief(pts.indices.map { a.numAt(it)?.takeIf { v -> v > -500 && v < 9000 } }, pop) } ?: return null
        return Terrain(t, p.lat, p.lon, System.currentTimeMillis()) }

    /** Open-Meteo zählt jeden der 99 Punkte als Abruf (600 je Minute frei). Höchstens 3 Abfragen je Minute, damit die Wetterabfrage nie gesperrt wird. */
    private suspend fun pace() = gate.withLock { while (true) { val w = waitFor(sent, android.os.SystemClock.elapsedRealtime()); if (w <= 0) break; delay(w) }; sent.addLast(android.os.SystemClock.elapsedRealtime()) }
    private val gate = Mutex(); private val sent = ArrayDeque<Long>()
    internal fun waitFor(sent: ArrayDeque<Long>, now: Long): Long { while (sent.isNotEmpty() && now - sent.first() >= 65_000) sent.removeFirst(); return if (sent.size < 3) 0 else sent.first() + 65_000 - now }

    /** Entfernung in km zur nächsten Küste und zum nächsten See ab 4 km²; liest die Datei im Durchlauf, ohne sie im Speicher zu halten. */
    fun water(lat: Double, lon: Double): Pair<Double, Double> { val q = 2000.0; val k = cos(Math.toRadians(lat)).coerceAtLeast(.05); val px = lon * q; val py = lat * q; var coast = 999.0; var lake = 999.0; val reach = .35 * q; val reachX = reach / k
        DataInputStream(GZIPInputStream(ctx.assets.open("landscape.bin"), 65536).buffered(65536)).use { d -> val buf = ByteArray(255 * 4)
            repeat(d.readInt()) { var x = d.readInt(); var y = d.readInt(); val lo = d.readInt(); val hi = d.readInt(); val isLake = d.readInt() == 1; val n = d.readUnsignedByte(); d.readFully(buf, 0, n * 4)
                if (hi < px - reachX || lo > px + reachX || abs(y - py) > 12 * q) return@repeat
                var best = Double.MAX_VALUE; var ax = (x - px) * k; var ay = y - py
                for (i in 0 until n) { val o = i * 4; x += (buf[o].toInt() shl 8) or (buf[o + 1].toInt() and 255); y += (buf[o + 2].toInt() shl 8) or (buf[o + 3].toInt() and 255); val bx = (x - px) * k; val by = y - py
                    val dx = bx - ax; val dy = by - ay; val l = dx * dx + dy * dy; val t = if (l == 0.0) 0.0 else (-(ax * dx + ay * dy) / l).coerceIn(0.0, 1.0); val ex = ax + dx * t; val ey = ay + dy * t; best = min(best, ex * ex + ey * ey); ax = bx; ay = by }
                val km = sqrt(best) / q * 111.2; if (isLake) lake = min(lake, km) else coast = min(coast, km) } }
        return coast to lake }
}
