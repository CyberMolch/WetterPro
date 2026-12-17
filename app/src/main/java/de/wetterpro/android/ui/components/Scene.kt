package de.wetterpro.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.Condition
import de.wetterpro.android.data.model.Weather
import de.wetterpro.android.domain.Astro
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class Scene(val res: Int) { SUN(R.drawable.bg_clear_day), PARTLY(R.drawable.bg_partly_day), CLOUDY(R.drawable.bg_cloudy_day), RAIN(R.drawable.bg_rain), HEAVY(R.drawable.bg_heavy_rain), THUNDER(R.drawable.bg_thunder), SNOW(R.drawable.bg_snow), FOG(R.drawable.bg_fog), SUNRISE(R.drawable.bg_sunrise), SUNSET(R.drawable.bg_sunset), NIGHT(R.drawable.bg_night_clear), NIGHT_CLOUDY(R.drawable.bg_night_cloudy) }
data class SceneSpec(val scene: Scene, val night: Boolean)

fun sceneOf(w: Weather?, dynamic: Boolean, now: Long = System.currentTimeMillis() / 1000): SceneSpec {
    if (w == null || !dynamic) return SceneSpec(Scene.PARTLY, false)
    val c = w.current.cond; val night = !w.current.isDay; val today = w.days.firstOrNull { d -> d.sunrise != null && kotlin.math.abs(d.sunrise - now) < 13 * 3600 } ?: w.days.firstOrNull()
    val rise = today?.sunrise?.let { now in it - 1500..it + 2700 } == true; val set = w.days.any { d -> d.sunset?.let { now in it - 2700..it + 1500 } == true }
    val s = when { c == Condition.THUNDER -> Scene.THUNDER; c == Condition.HEAVY_RAIN -> Scene.HEAVY; c.isSnow || c == Condition.SLEET -> Scene.SNOW; c.isRain -> Scene.RAIN; c == Condition.FOG -> Scene.FOG
        c == Condition.OVERCAST || c == Condition.CLOUDY -> if (night) Scene.NIGHT_CLOUDY else Scene.CLOUDY
        rise -> Scene.SUNRISE; set -> Scene.SUNSET; night -> if (c == Condition.PARTLY) Scene.NIGHT_CLOUDY else Scene.NIGHT
        c == Condition.PARTLY || c == Condition.UNKNOWN -> Scene.PARTLY; else -> Scene.SUN }
    return SceneSpec(s, night)
}

fun wxIcon(c: Condition, day: Boolean = true): Int = when (c) {
    Condition.CLEAR -> if (day) R.drawable.wx_clear_day else R.drawable.wx_clear_night
    Condition.MOSTLY_CLEAR, Condition.PARTLY -> if (day) R.drawable.wx_partly_day else R.drawable.wx_partly_night
    Condition.CLOUDY -> R.drawable.wx_cloudy; Condition.OVERCAST -> R.drawable.wx_overcast; Condition.FOG -> R.drawable.wx_fog; Condition.DRIZZLE -> R.drawable.wx_drizzle; Condition.RAIN -> R.drawable.wx_rain; Condition.HEAVY_RAIN -> R.drawable.wx_heavy_rain
    Condition.SHOWERS -> if (day) R.drawable.wx_showers_day else R.drawable.wx_showers_night; Condition.FREEZING_RAIN, Condition.SLEET -> R.drawable.wx_sleet; Condition.SNOW, Condition.SNOW_SHOWERS -> R.drawable.wx_snow; Condition.HEAVY_SNOW -> R.drawable.wx_heavy_snow; Condition.THUNDER -> R.drawable.wx_thunder; Condition.UNKNOWN -> R.drawable.wx_cloudy
}

/** Zeitgeber mit begrenzter Bildrate; ruht automatisch, wenn die App im Hintergrund ist. */
@Composable
fun ticker(on: Boolean, fps: Int = 30): State<Float> { val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(on, fps) { if (!on) return@LaunchedEffect; var last = 0L; while (true) { withFrameNanos { n -> if (last != 0L) t.floatValue += ((n - last) / 1e9f).coerceAtMost(.1f); last = n }; delay(1000L / fps - 9) } }; return t }

private fun mod1(x: Float) = x - kotlin.math.floor(x)

/** Wetterabhängige Effekte über dem Landschaftsbild. Regen und Schnee folgen Windrichtung und -stärke am Ort. */
@Composable
fun SceneEffects(spec: SceneSpec, on: Boolean, modifier: Modifier = Modifier, wind: Double? = null, windDir: Double? = null, live: Boolean = false) {
    // Über dem live berechneten Himmel bleiben nur Schneeflocken und Sternschnuppen
    if (!on || live && spec.scene != Scene.SNOW && spec.scene != Scene.NIGHT) return; val s = spec.scene; val time = LocalTime.current
    // > 0: Wind weht im Bild nach rechts (aus West), < 0: nach links
    val blow = if (wind == null || windDir == null) -.12f else (-sin(Math.toRadians(windDir)) * (wind / 70).coerceAtMost(1.0)).toFloat()
    val count = when (s) { Scene.RAIN -> 110; Scene.HEAVY, Scene.THUNDER -> 190; Scene.SNOW -> 120; Scene.NIGHT -> 54; Scene.NIGHT_CLOUDY, Scene.FOG, Scene.CLOUDY -> 0; else -> 22 }
    val p = remember(s) { val r = Random(7); FloatArray(count.coerceAtLeast(1) * 4) { r.nextFloat() } }; var flash by remember { mutableFloatStateOf(0f) }; var bolt by remember { mutableStateOf<List<Offset>>(emptyList()) }
    if (s == Scene.THUNDER) LaunchedEffect(Unit) { while (true) { delay(Random.nextLong(4000, 9500)); var x = Random.nextFloat() * .6f + .2f; var y = .10f; bolt = buildList { add(Offset(x, y)); while (y < .74f) { x += (Random.nextFloat() - .5f) * .10f; y += .035f + Random.nextFloat() * .05f; add(Offset(x, y)) } }
        for (f in listOf(.55f, .12f, .42f, .22f, .1f, 0f)) { flash = f; delay(65) }; bolt = emptyList() } }
    Canvas(modifier.fillMaxSize()) { val t = time.value; val w = size.width; val h = size.height
        // Bildpunkt der Landschaft (1080 × 990, unten ausgerichtet, zugeschnitten) auf die Fläche abbilden
        fun at(x: Float, y: Float): Offset { val k = maxOf(w / 1080f, h / 990f); return Offset((w - 1080f * k) / 2 + x * 1080f * k, h - 990f * k + y * 990f * k) }
        fun haze(n: Int, col: Color, y0: Float, dy: Float, sp: Float, big: Float) { for (k in 0 until n) { val x = (mod1(t * sp * (1f + k * .35f) + k * .37f) * 1.9f - .45f) * w; val cy = h * (y0 + dy * k); val rx = w * big * (1f - k * .08f); val ry = h * .13f; withTransform({ scale(1f, ry / rx, Offset(x, cy)) }) { drawCircle(Brush.radialGradient(listOf(col, Color.Transparent), Offset(x, cy), rx), rx, Offset(x, cy)) } } }
        fun rays(o: Offset, r: Float, col: Color, a: Float) { for (k in 0 until 9) { val g = t * .035f + k * 2f * PI.toFloat() / 9; val d = .085f + .03f * sin(t * .4f + k * 1.9f); val path = Path().apply { moveTo(o.x, o.y); lineTo(o.x + kotlin.math.cos(g - d) * r, o.y + sin(g - d) * r); lineTo(o.x + kotlin.math.cos(g + d) * r, o.y + sin(g + d) * r); close() }; drawPath(path, Brush.radialGradient(listOf(col.copy(alpha = a * (.6f + .4f * sin(t * .5f + k))), Color.Transparent), o, r)) } }
        fun motes(col: Color) { for (i in 0 until count) { val q = mod1(t * (.018f + .02f * p[i * 4 + 2]) + p[i * 4 + 1]); val x = p[i * 4] * w + sin(t * .5f + i) * 16.dp.toPx() + blow * q * w * .2f; drawCircle(col, (.9f + 1.5f * p[i * 4 + 3]).dp.toPx(), Offset(x, h * (.95f - .6f * q)), alpha = sin(q * PI.toFloat()) * .55f) } }
        when (s) {
            Scene.RAIN, Scene.HEAVY, Scene.THUNDER -> { val hv = s != Scene.RAIN; val k = blow * .75f; haze(3, Color(0x2A0A1424), .10f, .10f, .010f, .55f)
                for (i in 0 until count) { val z = .45f + p[i * 4 + 2] * .75f; val y = mod1(p[i * 4 + 1] + t * (if (hv) 1.7f else 1.2f) * z) * 1.1f * h; val x = mod1(p[i * 4] + k * y / w) * w; val l = (if (hv) 23f else 16f).dp.toPx() * z; drawLine(Color(0xFFCBE3FF).copy(alpha = .14f + .28f * p[i * 4 + 3] * z), Offset(x, y), Offset(x + k * l, y + l), 1.3.dp.toPx() * z, StrokeCap.Round) }
                for (i in 0 until if (hv) 22 else 12) { val q = mod1(t * 1.5f + p[i * 4 + 3]); val cyc = kotlin.math.floor(t * 1.5f + p[i * 4 + 3]); val x = mod1(p[i * 4] + cyc * .618f) * w; val y = h * (.84f + .10f * p[i * 4 + 1]); val r = 8.dp.toPx() * q; drawOval(Color(0xFFD6E9FF), Offset(x - r, y - r * .28f), Size(r * 2, r * .56f), alpha = (1 - q) * .26f, style = Stroke(1.dp.toPx())) }
                if (flash > 0) { drawRect(Color(0xFFC9BEFF).copy(alpha = flash * .55f)); if (bolt.size > 1) { val b = Path().apply { bolt.forEachIndexed { i, o -> if (i == 0) moveTo(o.x * w, o.y * h) else lineTo(o.x * w, o.y * h) }; val m = bolt[bolt.size / 2]; moveTo(m.x * w, m.y * h); lineTo((m.x + .06f) * w, (m.y + .08f) * h); lineTo((m.x + .05f) * w, (m.y + .17f) * h) }; drawPath(b, Color(0xFFB7A6FF).copy(alpha = flash), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round)); drawPath(b, Color.White.copy(alpha = (flash * 1.8f).coerceAtMost(1f)), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) } } }
            Scene.SNOW -> { if (!live) haze(2, Color(0x22E6EEF8), .60f, .12f, .008f, .6f); for (i in 0 until count) { val near = i % 11 == 0; val z = if (near) 1.7f else .4f + p[i * 4 + 2] * .8f; val y = mod1(p[i * 4 + 1] + t * .085f * z) * 1.06f * h; val x = mod1(p[i * 4] + blow * t * .10f * z + sin(t * .7f + p[i * 4 + 3] * 6.28f) * .035f * z) * w
                if (near) drawCircle(Brush.radialGradient(listOf(Color(0x88FFFFFF), Color.Transparent), Offset(x, y), 7.dp.toPx()), 7.dp.toPx(), Offset(x, y)) else drawCircle(Color.White.copy(alpha = (.25f + .6f * z * p[i * 4 + 3].coerceAtLeast(.35f)).coerceAtMost(1f)), 2.3.dp.toPx() * z, Offset(x, y)) } }
            Scene.NIGHT -> { if (!live) for (i in 0 until count) { val a = .25f + .75f * (.5f + .5f * sin(t * (.6f + p[i * 4 + 2] * 1.5f) + p[i * 4 + 3] * 6.28f)); drawCircle(Color(0xFFE6F0FF).copy(alpha = a * .85f), (.6f + p[i * 4 + 2] * 1.1f).dp.toPx(), Offset(p[i * 4] * w, p[i * 4 + 1] * h * .62f)) }
                val cyc = (t + 5f) / 8.5f; val n = cyc.toInt(); val q = (cyc - n) * 8.5f; if (q < .85f) { val r = Random(n * 31 + 5); val o = Offset(w * (.25f + .65f * r.nextFloat()), h * (.06f + .25f * r.nextFloat())); val d = Offset(-w * .34f, h * .17f); val e = q / .85f; val head = o + d * e; val tail = o + d * (e - .38f).coerceAtLeast(0f); drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), tail, head), tail, head, 2.dp.toPx(), StrokeCap.Round, alpha = sin(e * PI.toFloat())); drawCircle(Color.White, 1.7.dp.toPx(), head, alpha = sin(e * PI.toFloat())) } }
            Scene.NIGHT_CLOUDY -> haze(4, Color(0x2E8FA6D0), .14f, .13f, .009f, .58f)
            Scene.CLOUDY -> haze(4, Color(0x30D5E0F0), .12f, .14f, .010f, .60f)
            Scene.FOG -> haze(5, Color(0x36DCE6F2), .40f, .11f, .013f, .62f)
            Scene.SUN -> { val o = at(.7225f, .3565f); rays(o, w * .75f, Color(0xFFFFE9B0), .17f); val k = .5f + .5f * sin(t * .5f); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE6A8).copy(alpha = .10f + .09f * k), Color.Transparent), o, w * .42f), w * .42f, o); motes(Color(0xFFFFE9B8)) }
            else -> { val o = at(when (s) { Scene.SUNRISE -> .467f; Scene.PARTLY -> .549f; else -> .539f }, .7815f); rays(o, w * .62f, Color(0xFFFFC178), .20f); val k = .5f + .5f * sin(t * .6f); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB45C).copy(alpha = .13f + .13f * k), Color.Transparent), o, w * .32f), w * .32f, o); haze(3, Color(0x1EFFC9A0), .20f, .15f, .008f, .50f); motes(Color(0xFFFFD39A)) }
        }
    }
}

/** Große, schwebende Wetterillustration im Kopfbereich. */
@Composable
fun HeroArt(c: Condition, day: Boolean, animate: Boolean, modifier: Modifier = Modifier, size: Dp = 190.dp) {
    val clock = LocalTime.current
    // Uhr nur in graphicsLayer lesen: bewegt die Ebene, ohne die Oberfläche neu aufzubauen
    fun f(k: Float, sp: Float) = if (animate) sin(clock.value * sp) * k else 0f
    val clear = c == Condition.CLEAR; val lightCloud = c == Condition.MOSTLY_CLEAR || c == Condition.PARTLY || c == Condition.SHOWERS || c == Condition.UNKNOWN; val dark = c == Condition.THUNDER || c == Condition.HEAVY_RAIN || c == Condition.OVERCAST || c == Condition.HEAVY_SNOW || c == Condition.RAIN
    Box(modifier.size(size, size * .74f)) {
        if (clear || lightCloud) Image(painterResource(if (day) R.drawable.hero_sun else R.drawable.hero_moon), null, Modifier.align(Alignment.Center).offset(if (clear) 0.dp else size * .16f, if (clear) 0.dp else -size * .10f).size(size * if (clear) .86f else if (day) .82f else .66f).graphicsLayer { rotationZ = if (day) (if (animate) clock.value * 1.2f else 0f) else f(2.5f, .4f); val s = 1f + f(.018f, .9f); scaleX = s; scaleY = s })
        if (!clear) { if (c == Condition.CLOUDY || c == Condition.OVERCAST) Image(painterResource(R.drawable.hero_dark), null, Modifier.align(Alignment.Center).offset(size * .19f, -size * .11f).size(size * .66f).graphicsLayer { translationY = f(1.6f, .42f) * density; alpha = .92f })
            Image(painterResource(if (dark) R.drawable.hero_dark else R.drawable.hero_cloud), null, Modifier.align(Alignment.Center).offset(-size * .07f, size * .06f).size(size * .90f).graphicsLayer { translationY = f(2.4f, .55f) * density }) }
    }
}
