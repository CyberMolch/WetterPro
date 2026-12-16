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

/** Zeitgeber mit ca. 30 Bildern/s; ruht automatisch, wenn die App im Hintergrund ist. */
@Composable
fun ticker(on: Boolean, fps: Int = 30): State<Float> { val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(on, fps) { if (!on) return@LaunchedEffect; val gap = 1_000_000_000L / fps; var last = 0L; var acc = t.floatValue; while (true) withFrameNanos { n -> if (last == 0L) last = n; if (n - last >= gap) { acc += ((n - last) / 1e9f).coerceAtMost(.1f); last = n; t.floatValue = acc } } }; return t }

@Composable
fun SceneEffects(spec: SceneSpec, on: Boolean, modifier: Modifier = Modifier) {
    if (!on) return; val s = spec.scene
    val count = when (s) { Scene.RAIN -> 90; Scene.HEAVY, Scene.THUNDER -> 170; Scene.SNOW -> 90; Scene.NIGHT -> 46; else -> 0 }
    if (count == 0 && s != Scene.SUNRISE && s != Scene.SUNSET && s != Scene.PARTLY && s != Scene.SUN && s != Scene.FOG) return
    val t by ticker(true, if (count > 60) 30 else 15); val p = remember(s) { val r = Random(7); FloatArray(count * 4) { r.nextFloat() } }; var flash by remember { mutableFloatStateOf(0f) }; var bolt by remember { mutableStateOf<List<Offset>>(emptyList()) }
    if (s == Scene.THUNDER) LaunchedEffect(Unit) { while (true) { delay(Random.nextLong(4500, 11000)); var x = Random.nextFloat() * .6f + .2f; var y = .12f; bolt = buildList { add(Offset(x, y)); while (y < .72f) { x += (Random.nextFloat() - .5f) * .09f; y += .04f + Random.nextFloat() * .05f; add(Offset(x, y)) } }
        for (f in listOf(.55f, .12f, .42f, .22f, .1f, 0f)) { flash = f; delay(65) }; bolt = emptyList() } }
    Canvas(modifier.fillMaxSize()) { val w = size.width; val h = size.height
        when (s) {
            Scene.RAIN, Scene.HEAVY, Scene.THUNDER -> { val hv = s != Scene.RAIN; for (i in 0 until count) { val z = .45f + p[i * 4 + 2] * .75f; val sp = (if (hv) 1.7f else 1.2f) * z; val y = ((p[i * 4 + 1] + t * sp) % 1.1f) * h; val x = ((p[i * 4] - y / h * .10f + 1f) % 1f) * w; val l = (if (hv) 22f else 15f).dp.toPx() * z; drawLine(Color(0xFFCBE3FF).copy(alpha = .14f + .26f * p[i * 4 + 3] * z), Offset(x, y), Offset(x - l * .10f, y + l), 1.3.dp.toPx() * z, StrokeCap.Round) }
                if (flash > 0) { drawRect(Color(0xFFC9BEFF).copy(alpha = flash * .55f)); if (bolt.size > 1) { val b = Path().apply { bolt.forEachIndexed { i, o -> if (i == 0) moveTo(o.x * w, o.y * h) else lineTo(o.x * w, o.y * h) } }; drawPath(b, Color(0xFFB7A6FF).copy(alpha = flash), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round)); drawPath(b, Color.White.copy(alpha = (flash * 1.8f).coerceAtMost(1f)), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) } } }
            Scene.SNOW -> for (i in 0 until count) { val z = .4f + p[i * 4 + 2] * .8f; val y = ((p[i * 4 + 1] + t * .075f * z) % 1.05f) * h; val x = (p[i * 4] * w + sin(t * .7f + p[i * 4 + 3] * 6.28f) * 14.dp.toPx() * z); drawCircle(Color.White.copy(alpha = .25f + .6f * z * p[i * 4 + 3].coerceAtLeast(.35f)), 2.3.dp.toPx() * z, Offset(x, y)) }
            Scene.NIGHT -> for (i in 0 until count) { val a = .25f + .75f * (.5f + .5f * sin(t * (.6f + p[i * 4 + 2] * 1.5f) + p[i * 4 + 3] * 6.28f)); drawCircle(Color(0xFFE6F0FF).copy(alpha = a * .85f), (.6f + p[i * 4 + 2] * 1.1f).dp.toPx(), Offset(p[i * 4] * w, p[i * 4 + 1] * h * .62f)) }
            Scene.FOG -> for (k in 0..2) { val x = ((t * .012f * (k + 1) + k * .37f) % 1.6f - .3f) * w; drawOval(Brush.radialGradient(listOf(Color(0x30DCE6F2), Color.Transparent), Offset(x, h * (.55f + .13f * k)), w * .55f), Offset(x - w * .55f, h * (.47f + .13f * k)), Size(w * 1.1f, h * .22f)) }
            Scene.SUN -> { val k = .5f + .5f * sin(t * .5f); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE6A8).copy(alpha = .10f + .09f * k), Color.Transparent), Offset(w * .72f, h * .36f), w * .42f), w * .42f, Offset(w * .72f, h * .36f)) }
            else -> { val k = .5f + .5f * sin(t * .6f); val o = Offset(w * if (s == Scene.SUNRISE) .467f else .545f, h * .782f); drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB45C).copy(alpha = .13f + .13f * k), Color.Transparent), o, w * .32f), w * .32f, o) }
        }
    }
}

/** Große, schwebende Wetterillustration im Kopfbereich. */
@Composable
fun HeroArt(c: Condition, day: Boolean, animate: Boolean, modifier: Modifier = Modifier, size: Dp = 190.dp) {
    val t by ticker(animate, 30); fun f(k: Float, sp: Float) = sin(t * sp) * k
    val clear = c == Condition.CLEAR; val lightCloud = c == Condition.MOSTLY_CLEAR || c == Condition.PARTLY || c == Condition.SHOWERS || c == Condition.UNKNOWN; val dark = c == Condition.THUNDER || c == Condition.HEAVY_RAIN || c == Condition.OVERCAST || c == Condition.HEAVY_SNOW || c == Condition.RAIN
    Box(modifier.size(size, size * .74f)) {
        if (clear || lightCloud) Image(painterResource(if (day) R.drawable.hero_sun else R.drawable.hero_moon), null, Modifier.align(Alignment.Center).offset(if (clear) 0.dp else size * .16f, if (clear) 0.dp else -size * .10f).size(size * if (clear) .86f else if (day) .82f else .66f).graphicsLayer { rotationZ = if (day) t * 1.6f else f(2f, .4f); val s = 1f + f(.018f, .9f); scaleX = s; scaleY = s })
        if (!clear) { if (c == Condition.CLOUDY || c == Condition.OVERCAST) Image(painterResource(R.drawable.hero_dark), null, Modifier.align(Alignment.Center).offset(size * .19f, -size * .11f).size(size * .66f).graphicsLayer { translationX = f(5f, .35f) * density; alpha = .92f })
            Image(painterResource(if (dark) R.drawable.hero_dark else R.drawable.hero_cloud), null, Modifier.align(Alignment.Center).offset(-size * .07f, size * .06f).size(size * .90f).graphicsLayer { translationX = f(4f, .45f) * density; translationY = f(2.5f, .7f) * density }) }
    }
}
