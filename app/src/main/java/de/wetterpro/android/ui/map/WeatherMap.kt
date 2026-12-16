package de.wetterpro.android.ui.map

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box as LBox
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.ui.components.LocalChrome
import de.wetterpro.android.ui.components.LocalTime
import de.wetterpro.android.ui.theme.Figtree
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.roundToInt

class Marker(val lat: Double, val lon: Double, val text: String? = null, val sub: String? = null, val home: Boolean = false)
private class Label(val x: Double, val y: Double, val t: TextLayoutResult)

/** Native, interaktive Karte: verschieben, zoomen, Doppeltipp. Keine WebView, keine Kartenserver. */
@OptIn(FlowPreview::class)
@Composable
fun WeatherMap(state: MapState, modifier: Modifier, light: Boolean, assets: Assets, overlay: GeoImage?, overlayAlpha: Float = .86f, markers: List<Marker> = emptyList(), interactive: Boolean = true, description: String) {
    val ctx = LocalContext.current; val base = remember { Basemap.get(ctx) }; var version by remember { mutableIntStateOf(0) }
    val tm = rememberTextMeasurer(); var labels by remember { mutableStateOf<List<Label>>(emptyList()) }; state.density = LocalDensity.current.density.toDouble()
    fun tz() = (state.zoom + kotlin.math.log2(state.density * 256 / Basemap.SIZE) ).roundToInt().coerceIn(2, 11)
    val markerStyle = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color.White)
    val mk = remember(markers) { markers.map { it to it.text?.let { t -> tm.measure(t, markerStyle) } } }

    LaunchedEffect(light) {
        snapshotFlow { if (state.w == 0) null else { val z = tz(); val n = 1 shl z; val v = state.view; intArrayOf(z, floor(v.x0 * n).toInt(), floor(v.y0 * n).toInt(), floor(v.x1 * n).toInt(), floor(v.y1 * n).toInt()).toList() } }.distinctUntilChanged().collectLatest { k ->
            if (k == null) return@collectLatest; val (z, x0, y0, x1, y1) = k; val n = 1 shl z
            for (y in y0.coerceAtLeast(0)..y1.coerceAtMost(n - 1)) for (x in x0.coerceAtLeast(0)..x1.coerceAtMost(n - 1)) if (base.cached(z, x, y, light) == null) { base.tile(z, x, y, light); version++ }
        }
    }
    LaunchedEffect(light) {
        snapshotFlow { Triple(state.view, state.zoom, state.w) }.debounce(120).collectLatest { (v, z, w) ->
            if (w == 0) return@collectLatest
            labels = withContext(Dispatchers.Default) {
                val st = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = if (light) Color(0xFF1B2C44) else Color.White, shadow = Shadow(if (light) Color.White else Color(0xFF050D1B), Offset.Zero, 6f)); val b = v.expand(.15); val s = state.world; val d = state.density
                val lo0 = Merc.lon(b.x0); val lo1 = Merc.lon(b.x1); val la0 = Merc.lat(b.y1); val la1 = Merc.lat(b.y0); val out = ArrayList<Label>(); val boxes = ArrayList<FloatArray>()
                val minPop = when { z < 4 -> 2_000_000; z < 5 -> 700_000; z < 6 -> 300_000; z < 7 -> 120_000; z < 8 -> 30_000; z < 9 -> 8_000; else -> 800 }
                for (c in assets.cities) { if (out.size >= 26) break; if (c.lat !in la0..la1 || c.lon !in lo0..lo1 || c.pop < minPop) continue
                    val x = Merc.x(c.lon); val y = Merc.y(c.lat); val px = (x * s).toFloat(); val py = (y * s).toFloat(); val t = tm.measure(c.name, st); val r = floatArrayOf(px - 8 * d.toFloat(), py - t.size.height / 2f - 4 * d.toFloat(), px + t.size.width + 16 * d.toFloat(), py + t.size.height / 2f + 4 * d.toFloat())
                    if (boxes.any { it[0] < r[2] && it[2] > r[0] && it[1] < r[3] && it[3] > r[1] }) continue; boxes += r; out += Label(x, y, t) }
                out
            }
        }
    }
    var m = modifier.clipToBounds().onSizeChanged { state.w = it.width; state.h = it.height }.semantics { contentDescription = description }
    if (interactive) m = m.pointerInput(Unit) { detectTransformGestures { c, pan, zoom, _ -> state.transform(c, pan, zoom) } }.pointerInput(Unit) { detectTapGestures(onDoubleTap = { state.transform(it, Offset.Zero, 2f) }) }
    LBox(m) { Canvas(Modifier.fillMaxSize()) {
        version.hashCode(); drawRect(if (light) Color(0xFFBED4E8) else Color(0xFF050D1B)); if (state.w == 0) return@Canvas
        val z = tz(); val n = 1 shl z; val v = state.view
        for (y in floor(v.y0 * n).toInt().coerceAtLeast(0)..floor(v.y1 * n).toInt().coerceAtMost(n - 1)) for (x in floor(v.x0 * n).toInt().coerceAtLeast(0)..floor(v.x1 * n).toInt().coerceAtMost(n - 1)) {
            val b = base.cached(z, x, y, light)
            if (b != null) tile(b, null, state, x.toDouble() / n, y.toDouble() / n, (x + 1.0) / n, (y + 1.0) / n)
            else for (up in 1..4) { val zz = z - up; if (zz < 2) break; val pb = base.cached(zz, x shr up, y shr up, light) ?: continue; val f = 1 shl up; val ps = Basemap.SIZE / f
                tile(pb, intArrayOf((x and (f - 1)) * ps, (y and (f - 1)) * ps, ps), state, x.toDouble() / n, y.toDouble() / n, (x + 1.0) / n, (y + 1.0) / n); break }
        }
        overlay?.let { o -> drawImage(o.bitmap.asImageBitmap(), IntOffset.Zero, IntSize(o.bitmap.width, o.bitmap.height), IntOffset(state.sx(o.box.x0).roundToInt(), state.sy(o.box.y0).roundToInt()), IntSize((o.box.w * state.world).roundToInt(), (o.box.h * state.world).roundToInt()), overlayAlpha, filterQuality = FilterQuality.Low) }
        val fg = if (light) Color(0xFF1B2C44) else Color.White
        for (l in labels) { val x = state.sx(l.x); val y = state.sy(l.y); drawCircle(fg, 3.dp.toPx(), Offset(x, y)); drawText(l.t, topLeft = Offset(x + 7.dp.toPx(), y - l.t.size.height / 2f)) }
        for ((k, t) in mk) { val x = state.sx(Merc.x(k.lon)); val y = state.sy(Merc.y(k.lat))
            if (k.home) { drawCircle(Color(0x4022B8FF), 17.dp.toPx(), Offset(x, y)); drawCircle(Color.White, 8.dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1597FF), 5.5.dp.toPx(), Offset(x, y)) }
            else if (t != null) { val pw = t.size.width + 14.dp.toPx(); val ph = t.size.height + 6.dp.toPx(); val o = Offset(x - pw / 2, y - ph / 2); drawRoundRect(Color(0xF01B5FAE), o, Size(pw, ph), CornerRadius(ph / 2)); drawRoundRect(Color(0xFF8FD4FF), o, Size(pw, ph), CornerRadius(ph / 2), Stroke(1.dp.toPx())); drawText(t, topLeft = o + Offset(7.dp.toPx(), 3.dp.toPx())) } }
    }
        // Pulsierender Standort als eigene Ebene, damit die Karte selbst nicht ständig neu gezeichnet wird
        val home = markers.firstOrNull { it.home }; if (home != null && LocalChrome.current.effects) { val clock = LocalTime.current; Canvas(Modifier.fillMaxSize()) { val o = Offset(state.sx(Merc.x(home.lon)), state.sy(Merc.y(home.lat))); for (k in 0..1) { val q = (clock.value * .45f + k * .5f) % 1f; drawCircle(Color(0xFF4FC3FF), (8 + 22 * q).dp.toPx(), o, alpha = (1 - q) * .7f, style = Stroke(1.8.dp.toPx())) } } }
    }
}

private fun DrawScope.tile(b: Bitmap, src: IntArray?, s: MapState, x0: Double, y0: Double, x1: Double, y1: Double) {
    val l = floor(s.sx(x0)).toInt(); val t = floor(s.sy(y0)).toInt(); val r = floor(s.sx(x1)).toInt(); val bt = floor(s.sy(y1)).toInt()
    drawImage(b.asImageBitmap(), if (src == null) IntOffset.Zero else IntOffset(src[0], src[1]), if (src == null) IntSize(b.width, b.height) else IntSize(src[2], src[2]), IntOffset(l, t), IntSize(r - l, bt - t), filterQuality = FilterQuality.Low)
}
