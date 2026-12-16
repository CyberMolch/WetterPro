package de.wetterpro.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.wetterpro.android.data.model.PollenValue
import de.wetterpro.android.ui.theme.Figtree
import de.wetterpro.android.ui.theme.LocalWp
import kotlin.math.ceil
import kotlin.math.floor

/** Weiche Kurve ohne Überschwingen (monotone kubische Interpolation); null-Werte unterbrechen die Linie. */
fun smooth(p: List<Offset>): Path = Path().apply { if (p.isEmpty()) return@apply; moveTo(p[0].x, p[0].y); if (p.size < 2) return@apply
    val n = p.size; val d = FloatArray(n - 1) { (p[it + 1].y - p[it].y) / (p[it + 1].x - p[it].x).coerceAtLeast(.01f) }; val m = FloatArray(n) { i -> when (i) { 0 -> d[0]; n - 1 -> d[n - 2]; else -> if (d[i - 1] * d[i] <= 0) 0f else 2 * d[i - 1] * d[i] / (d[i - 1] + d[i]) } }
    for (i in 0 until n - 1) { val h = (p[i + 1].x - p[i].x) / 3; cubicTo(p[i].x + h, p[i].y + m[i] * h, p[i + 1].x - h, p[i + 1].y - m[i + 1] * h, p[i + 1].x, p[i + 1].y) } }

/** Linien-/Flächendiagramm der Vorlage. [step] = Breite je Punkt (scrollbar) oder null für volle Breite. */
@Composable
fun LineChart(values: List<Double?>, color: Color, height: Dp, modifier: Modifier = Modifier, step: Dp? = null, label: (Double) -> String, xLabels: List<String>? = null, selected: Int? = null, onSelect: ((Int) -> Unit)? = null, second: List<Double?>? = null, secondColor: Color = Color.White, axis: Boolean = true, minSpan: Double = 4.0, floorZero: Boolean = false, dots: Boolean = true, desc: String) {
    val c = LocalWp.current; val tm = rememberTextMeasurer(); val st = TextStyle(fontFamily = Figtree, fontSize = 11.sp, color = c.sub, fontWeight = FontWeight.Medium)
    val all = (values + (second ?: emptyList())).filterNotNull(); if (all.isEmpty()) { Box(modifier.height(height).fillMaxWidth(), Alignment.Center) { Text("Nicht verfügbar", style = T.bodyMedium, color = c.sub) }; return }
    val grid = 4; val span = maxOf(all.max() - if (floorZero) 0.0 else all.min(), minSpan); val unit = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0, 200.0).first { it * grid >= span * .999 }
    var lo = if (floorZero) 0.0 else floor(((all.min() + all.max()) / 2 - unit * grid / 2) / unit) * unit; if (lo + unit * grid < all.max()) lo += unit; if (!floorZero && lo > all.min()) lo = floor(all.min() / unit) * unit; val hi = maxOf(lo + unit * grid, ceil(all.max()))
    val w = if (step != null) Modifier.width(step * values.size) else Modifier.fillMaxWidth(); val (grow, seen) = rememberAppear(1150); val clock = LocalTime.current; val fx = LocalChrome.current.effects
    Canvas(modifier.then(w).then(seen).height(height).semantics { contentDescription = desc }.then(if (onSelect != null) Modifier.pointerInput(values.size) { detectTapGestures { o -> onSelect((o.x / (size.width / values.size.toFloat())).toInt().coerceIn(0, values.lastIndex)) } } else Modifier)) {
        val left = if (axis) (0..grid).maxOf { tm.measure(label(lo + (hi - lo) * it / grid), st).size.width } + 12.dp.toPx() else 0f; val bottom = if (xLabels != null) 22.dp.toPx() else 8.dp.toPx(); val top = 14.dp.toPx(); val h = size.height - top - bottom; val cw = (size.width - left) / values.size
        fun y(v: Double) = (top + h * (1 - (v - lo) / (hi - lo))).toFloat()
        fun x(i: Int) = left + cw * (i + .5f)
        for (g in 0..grid) { val v = lo + (hi - lo) * g / grid; val yy = y(v); drawLine(c.divider, Offset(left, yy), Offset(size.width, yy), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))); if (axis) { val t = tm.measure(label(v), st); drawText(t, topLeft = Offset(left - t.size.width - 8.dp.toPx(), yy - t.size.height / 2f)) } }
        fun line(vs: List<Double?>, col: Color, fill: Boolean) { val segs = ArrayList<MutableList<Offset>>(); vs.forEachIndexed { i, v -> if (v == null) segs += ArrayList<Offset>() else { if (segs.isEmpty()) segs += ArrayList<Offset>(); segs.last() += Offset(x(i), y(v)) } }
            for (s in segs.filter { it.isNotEmpty() }) { val p = smooth(s); if (fill && s.size > 1) { val f = Path().apply { addPath(p); lineTo(s.last().x, top + h); lineTo(s.first().x, top + h); close() }; drawPath(f, Brush.verticalGradient(listOf(col.copy(alpha = .50f), col.copy(alpha = .04f)), top, top + h)) }
                if (fill) drawPath(p, col.copy(alpha = .28f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round)); drawPath(p, col, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round)); if (dots && fill && s.size <= 30) s.forEach { drawCircle(Color.White, 3.4.dp.toPx(), it); if (c.light) drawCircle(col, 3.4.dp.toPx(), it, style = Stroke(1.5.dp.toPx())) } } }
        if (grow.value >= 1f) { if (second != null) line(second, secondColor, false); line(values, color, true) } else clipRect(right = left + (size.width - left) * grow.value) { if (second != null) line(second, secondColor, false); line(values, color, true) }
        if (selected != null && values.getOrNull(selected) != null) { val p = Offset(x(selected), y(values[selected]!!)); drawLine(c.text.copy(alpha = .5f), Offset(p.x, top), Offset(p.x, top + h), 1.5f); if (fx) { val q = clock.value * .6f % 1f; drawCircle(color, (6.5f + 10f * q).dp.toPx(), p, alpha = (1 - q) * .55f) }; drawCircle(color, 6.5.dp.toPx(), p); drawCircle(Color.White, 4.dp.toPx(), p) }
        xLabels?.forEachIndexed { i, s -> if (s.isNotEmpty()) { val t = tm.measure(s, st); drawText(t, topLeft = Offset(x(i) - t.size.width / 2f, size.height - t.size.height)) } }
    }
}

/** Skalenbalken mit Markierung (Pollen). pos 0..1 oder null */
@Composable
fun ScaleBar(pos: Float?, colors: List<Color>, desc: String, modifier: Modifier = Modifier) { val c = LocalWp.current; val (grow, seen) = rememberAppear(1000); val clock = LocalTime.current; val fx = LocalChrome.current.effects
    Canvas(modifier.then(seen).fillMaxWidth().height(24.dp).semantics { contentDescription = desc }) { val h = 9.dp.toPx(); val gap = 1.5.dp.toPx(); val w = size.width / colors.size; val y = 2.dp.toPx(); val r = h / 2; val clip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, y, size.width, y + h, CornerRadius(r))) }
        clipPathCompat(clip) { colors.forEachIndexed { i, k -> drawRect(Brush.horizontalGradient(listOf(k, androidx.compose.ui.graphics.lerp(k, colors.getOrElse(i + 1) { k }, .55f)), i * w, (i + 1) * w), Offset(i * w + if (i > 0) gap else 0f, y), Size(w - if (i > 0) gap else 0f, h)) } }
        if (pos != null) { val x = (pos * grow.value * size.width).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx()); drawCircle(Color(0x55FFFFFF), h * (.95f + if (fx) .18f * kotlin.math.sin(clock.value * 2.4f) else 0f), Offset(x, y + r)); drawCircle(Color(0xFFFFE14A), h * .62f, Offset(x, y + r)); val t = y + h + 3.dp.toPx(); drawPath(Path().apply { moveTo(x, t); lineTo(x - 6.dp.toPx(), t + 8.dp.toPx()); lineTo(x + 6.dp.toPx(), t + 8.dp.toPx()); close() }, c.text) } }
}
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.clipPathCompat(p: Path, b: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) { drawContext.canvas.save(); drawContext.canvas.clipPath(p); b(); drawContext.canvas.restore() }

@Composable
fun Segments(v: PollenValue?, color: Color, modifier: Modifier = Modifier) { val c = LocalWp.current; val (grow, seen) = rememberAppear(650); Row(modifier.then(seen), horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { i -> Box(Modifier.size(15.dp, 9.dp).clip(RoundedCornerShape(3.dp)).background(if (v != null && i < v.segments * grow.value) color else if (c.light) Color(0xFFD3DEEA) else Color(0xFF3A4F6C))) } } }

/** Temperaturspanne eines Tages relativ zur gesamten Vorhersage. */
@Composable
fun RangeBar(lo: Double?, hi: Double?, min: Double, max: Double, modifier: Modifier = Modifier) { val c = LocalWp.current; val (grow, seen) = rememberAppear(850); Canvas(modifier.then(seen).height(7.dp)) { val r = CornerRadius(size.height / 2); drawRoundRect(c.divider, cornerRadius = r); if (lo != null && hi != null) { val s = (max - min).coerceAtLeast(1.0); val a = ((lo - min) / s * size.width).toFloat(); val b = ((hi - min) / s * size.width).toFloat().coerceAtLeast(a + size.height); drawRoundRect(Brush.horizontalGradient(listOf(de.wetterpro.android.ui.theme.tempColor(lo), de.wetterpro.android.ui.theme.tempColor(hi)), a, b), Offset(a, 0f), Size((b - a) * grow.value, size.height), r) } } }

/** Niederschlagsbalken (mm) bzw. Wahrscheinlichkeit. */
@Composable
fun Bars(values: List<Double?>, max: Double, color: Color, step: Dp?, height: Dp, desc: String, modifier: Modifier = Modifier) { val c = LocalWp.current; val (grow, seen) = rememberAppear(900)
    Canvas(modifier.then(seen).then(if (step != null) Modifier.width(step * values.size) else Modifier.fillMaxWidth()).height(height).semantics { contentDescription = desc }) { val cw = size.width / values.size; values.forEachIndexed { i, v -> val bw = (cw * .62f).coerceAtMost(40.dp.toPx()); val x = cw * (i + .5f) - bw / 2; if (v == null) drawLine(c.sub, Offset(x + bw * .3f, size.height - 2), Offset(x + bw * .7f, size.height - 2), 3f) else { val h = (size.height * (v / max).coerceIn(0.0, 1.0)).toFloat().times(grow.value).coerceAtLeast(3.dp.toPx()); drawRoundRect(Brush.verticalGradient(listOf(color, color.copy(alpha = .55f)), size.height - h, size.height), Offset(x, size.height - h), Size(bw, h), CornerRadius(3.dp.toPx()), alpha = if (v <= 0.0) .35f else 1f) } } }
}

@Composable
fun MoonDisc(phase: Double, size: Dp) = Canvas(Modifier.size(size)) { val r = this.size.minDimension / 2; val o = center; drawCircle(Color(0xFF22344F), r, o); val lit = Path(); val k = kotlin.math.cos(2 * Math.PI * phase).toFloat(); val wax = phase < .5; val N = 40
    for (i in 0..N) { val a = (Math.PI * i / N).toFloat(); val x = r * kotlin.math.sin(a); val y = -r * kotlin.math.cos(a); if (i == 0) lit.moveTo(o.x, o.y + y) else lit.lineTo(o.x + (if (wax) x else -x), o.y + y) }
    for (i in N downTo 0) { val a = (Math.PI * i / N).toFloat(); val x = r * kotlin.math.sin(a) * k; val y = -r * kotlin.math.cos(a); lit.lineTo(o.x + (if (wax) x else -x), o.y + y) }
    lit.close(); drawPath(lit, Brush.linearGradient(listOf(Color(0xFFFDF8E8), Color(0xFFC9D6F2)))); drawCircle(Color(0x33FFFFFF), r, o, style = Stroke(1.dp.toPx())) }
