package de.wetterpro.android.ui.fx

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.wetterpro.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Was vor der Scheibe durch die Luft fliegt, jeweils 0..1. */
data class AirLook(val snow: Float = 0f, val hail: Float = 0f, val fog: Float = 0f, val burst: Boolean = true, val lean: Float = 0f, val storm: Float = 0f) { val any get() = snow > 0 || hail > 0 || fog > 0 }

/** Aktuelle Helligkeit des Blitzes aus dem Live-Himmel; erhellt kurz die ganze Seite. */
object SkyFlash { @Volatile var level = 0f }

/**
 * Schneeflocken, Schneeauflage und Hagelkörner in dp. [ground] ist die Oberkante der unteren Leiste:
 * Dort bleibt Schnee liegen, und Hagelkörner springen darauf.
 */
class AirSim(val w: Float, val h: Float, seed: Int = 1) {
    private class Flake(var x: Float, var y: Float, var z: Float, var ph: Float, var kind: Int, var rot: Float, var vr: Float, var on: Boolean)
    private class Stone(var x: Float, var y: Float, var vx: Float, var vy: Float, var r: Float, var rot: Float, var vr: Float, val kind: Int) { var rest = false; var life = 5f + Random.nextFloat() * 5f }
    private class Chip(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val r: Float)
    private val rnd = Random(seed); private val flakes = List(250) { i -> Flake(rnd.nextFloat() * w, -20f - rnd.nextFloat() * h, depth(i), rnd.nextFloat() * 6.28f, kind(i), rnd.nextFloat() * 360f, (rnd.nextFloat() - .5f) * 70f, false) }
    private val stones = ArrayList<Stone>(); private val chips = ArrayList<Chip>(); private val cols = (w / 5f).toInt() + 2; private val heap = FloatArray(cols); private val shape = FloatArray(cols) { k -> .58f + .30f * sin(k * .155f + .8f) + .16f * sin(k * .37f + 2.1f) + .05f * sin(k * .9f) }
    private var t = 0f; private var acc = 0f; private var hit = 0f; var ground = h; private var snowNow = 0f; private var calmNow = 0f
    private fun depth(i: Int) = if (i % 17 == 0) 1.9f + rnd.nextFloat() * .7f else .28f + rnd.nextFloat().pow(1.6f) * 1.05f
    private fun kind(i: Int) = if (i % 17 == 0) 5 else if (i % 3 == 0) i / 3 % 4 else 4
    val flakesOn get() = flakes.count { it.on }; val stonesOn get() = stones.size; val heapMax get() = heap.max()
    val empty get() = flakes.none { it.on } && stones.isEmpty() && chips.isEmpty() && heap.all { it < .1f }
    /** Linie der Leistenoberkante mit ihren runden Ecken. */
    private fun base(x: Float): Float { val r = 26f; val d = min(x, w - x); return ground + if (d < r) r - sqrt(max(0f, r * r - (r - d) * (r - d))) else 0f }

    fun step(dt: Float, snow: Float, hail: Float, calm: Float, lean: Float, storm: Float) { t += dt; snowNow = snow; calmNow = calm
        val want = (flakes.size * (if (snow > 0) (.30f + .70f * snow) * (1f - .87f * calm) else 0f)).toInt(); val gust = 1f + .35f * sin(t * .7f) * storm
        for ((i, f) in flakes.withIndex()) { if (!f.on) { if (i < want && rnd.nextFloat() < dt * .42f) { f.on = true; f.x = rnd.nextFloat() * (w + 60f) - 30f - lean * h * .3f; f.y = -16f }; continue }
            val v = (34f + 46f * f.z) * (1f + .9f * storm); f.y += v * dt; f.x += (lean * (40f + 190f * storm) * gust * (.5f + .5f * f.z) + sin(t * 1.1f + f.ph) * 15f * (.4f + f.z * .5f)) * dt; f.rot += f.vr * dt
            if (f.x < -40f) f.x += w + 70f else if (f.x > w + 40f) f.x -= w + 70f
            val land = f.z < 1.5f && f.y > base(f.x.coerceIn(0f, w)) - heapAt(f.x) + 2f; if (land || f.y > h + 30f) { f.on = false } }
        // Schneeauflage wächst mit dem Schneefall und taut danach ab
        for (k in 0 until cols) { val d = min(k * 5f, w - k * 5f); val goal = if (snow > 0) (6f + 13f * snow) * shape[k] * (d / 30f).coerceIn(.0f, 1f) * (1f - .35f * calm) else 0f; heap[k] += (goal - heap[k]) * min(1f, dt * if (goal > heap[k]) .20f else .45f) }
        if (hail > 0) { acc += dt * (5f + 30f * hail) * (1f - .88f * calm); while (acc >= 1f) { acc -= 1f; if (stones.size < 110) stones += Stone(rnd.nextFloat() * (w + 40f) - 20f - lean * 60f, -14f, lean * 160f + (rnd.nextFloat() - .5f) * 40f, 480f + rnd.nextFloat() * 260f, 2.6f + 3.6f * rnd.nextFloat().pow(2f) * (.6f + .6f * hail), rnd.nextFloat() * 360f, (rnd.nextFloat() - .5f) * 900f, 6 + rnd.nextInt(2)) }
            // Einschläge direkt auf der Scheibe
            hit -= dt; if (hit <= 0f) { hit = (.10f + rnd.nextFloat() * .28f) / hail * (1f + 12f * calm); splash(rnd.nextFloat() * w, rnd.nextFloat() * ground, 7, 1f) } }
        for (s in stones) { if (s.rest) { s.life -= dt; if (s.life < 1.2f) s.r *= 1f - dt * .9f; continue }
            s.vy += 1500f * dt; s.x += s.vx * dt; s.y += s.vy * dt; s.rot += s.vr * dt; val g = base(s.x.coerceIn(0f, w)) - s.r * .8f
            if (s.y > g && s.x in -5f..w + 5f) { val v = s.vy; s.y = g; if (v > 330f && rnd.nextFloat() < .35f) splash(s.x, g, 3, .6f); s.vy = -v * (.26f + .24f * rnd.nextFloat()); s.vx = s.vx * .6f + (rnd.nextFloat() - .5f) * min(v, 500f) * .34f; s.vr = s.vx * 5f; if (abs(s.vy) < 46f) { s.rest = true; s.vx = 0f } } }
        stones.removeAll { it.y > h + 30f || it.rest && (it.life <= 0f || it.r < .5f) }
        for (c in chips) { c.life -= dt; c.vy += 700f * dt; c.x += c.vx * dt; c.y += c.vy * dt }; chips.removeAll { it.life <= 0f } }
    private fun splash(x: Float, y: Float, n: Int, k: Float) { if (chips.size > 120) return; repeat(n) { val a = rnd.nextFloat() * 6.28f; val v = (50f + 170f * rnd.nextFloat()) * k; chips += Chip(x, y, sin(a) * v, sin(a + 1.57f) * v - 60f * k, .22f + .26f * rnd.nextFloat(), .7f + 1.3f * rnd.nextFloat()) } }
    private fun heapAt(x: Float): Float { val q = (x / 5f).coerceIn(0f, cols - 1.01f); val i = q.toInt(); return heap[i] + (heap[i + 1] - heap[i]) * (q - i) }

    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val src = Rect(); private val dst = RectF(); private val path = Path()
    private fun sprite(c: Canvas, a: Bitmap, k: Int, x: Float, y: Float, r: Float, rot: Float, al: Float) { if (al <= .01f) return; val n = a.width / 4; src.set(k % 4 * n, k / 4 * n, k % 4 * n + n, k / 4 * n + n); dst.set(-r, -r, r, r); p.alpha = (al * 255).toInt().coerceIn(0, 255); c.save(); c.translate(x, y); if (k < 4 || k > 5) c.rotate(rot); c.drawBitmap(a, src, dst, p); c.restore() }
    /** Zeichnet in dp-Koordinaten; [c] muss bereits skaliert sein. */
    fun draw(c: Canvas, a: Bitmap, vis: Float) {
        if (heap.any { it > .3f }) { path.rewind(); path.moveTo(0f, base(0f)); var x = 0f; while (x <= w) { path.lineTo(x, base(x) - heapAt(x)); x += 2.5f }; path.lineTo(w, base(w)); while (x >= 0f) { path.lineTo(min(x, w), base(min(x, w)) + min(2.4f, heapAt(min(x, w)) * .45f)); x -= 5f }; path.close()
            fill.shader = LinearGradient(0f, ground - 15f, 0f, ground + 5f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFEAF3FD.toInt(), 0xFFA9C4E4.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); fill.alpha = (vis * 250).toInt(); c.drawPath(path, fill); fill.shader = null }
        for (f in flakes) if (f.on) { val mid = 1f - ((min(f.x, w - f.x) / (w * .16f)) - .4f).coerceIn(0f, 1f) * .55f * calmNow; val near = f.kind == 5; val r = when { near -> 5.5f * f.z; f.kind == 4 -> 1.5f + 3.6f * f.z; else -> 3.2f + 8f * f.z }
            val tilt = if (f.kind < 4) .72f + .28f * sin(t * 1.4f + f.ph * 3f) else 1f; sprite(c, a, f.kind, f.x, f.y, r * tilt, f.rot, (if (near) .42f else (.70f + .40f * f.z).coerceAtMost(1f)) * mid * vis) }
        for (s in stones) { val v = abs(s.vy); if (!s.rest && v > 260f) { for (g in 4 downTo 1) sprite(c, a, 4, s.x - s.vx * .0065f * g, s.y - s.vy * .0065f * g, s.r * (1.35f - .16f * g), 0f, .34f * vis * (1f - g * .2f)) }
            if (s.rest) { fill.color = Color.BLACK; fill.alpha = (60 * vis).toInt(); c.drawOval(s.x - s.r * .95f, s.y + s.r * .45f, s.x + s.r * .95f, s.y + s.r * .95f, fill) }; sprite(c, a, s.kind, s.x, s.y, s.r * 1.14f, s.rot, vis) }
        fill.color = 0xFFE8F4FF.toInt(); for (k in chips) { fill.alpha = (min(1f, k.life * 5f) * 225 * vis).toInt(); c.drawCircle(k.x, k.y, k.r, fill) }
    }
}

/** Ebene für Schnee, Hagel, Nebel und Blitzlicht über der ganzen App. [bar] = Höhe der unteren Leiste. Berührungen gehen hindurch. */
@Composable
fun AirGlass(look: AirLook?, key: Any?, visible: Boolean, bar: Dp, flash: Boolean, content: @Composable BoxScope.() -> Unit) {
    var frame by remember { mutableIntStateOf(0) }; var size by remember { mutableStateOf(IntSize.Zero) }; var sim by remember { mutableStateOf<AirSim?>(null) }; var age by remember { mutableFloatStateOf(0f) }; var atlas by remember { mutableStateOf<Bitmap?>(null) }; var mist by remember { mutableStateOf<Bitmap?>(null) }
    val den = LocalDensity.current.density; val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; val l by rememberUpdatedState(look); val k by rememberUpdatedState(key); val b by rememberUpdatedState(bar); val vis by animateFloatAsState(if (visible) 1f else 0f, tween(500), label = "air")
    val fog by animateFloatAsState(look?.fog ?: 0f, tween(1800), label = "fog"); val fogOn = fog > .01f; val active = look?.any == true || flash
    LaunchedEffect(active, fogOn, size, owner) { if (size.width == 0 || !active && sim == null && !fogOn) return@LaunchedEffect; val s = sim?.takeIf { it.w == size.width / den && it.h == size.height / den } ?: AirSim(size.width / den, size.height / den, (System.nanoTime() and 0xffff).toInt()).also { sim = it; age = 0f }
        if (atlas == null) withContext(Dispatchers.IO) { val o = BitmapFactory.Options().apply { inScaled = false }; BitmapFactory.decodeResource(ctx.resources, R.drawable.fx_flakes, o) to BitmapFactory.decodeResource(ctx.resources, R.drawable.fx_mist, o) }.let { atlas = it.first; mist = it.second }
        var seen: Any? = k; owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { var last = withFrameNanos { it }; while (true) { val now = withFrameNanos { it }; val c = calm(l?.burst == true, age); val idle = l?.any != true && s.empty && !fogOn
            if (now - last < (if (c < 1f && !idle) 12_000_000L else 30_000_000L)) continue
            val dt = ((now - last) / 1e9f).coerceAtMost(.06f); last = now; if (seen != k) { seen = k; age = 0f }; age += dt; s.ground = s.h - b.value; s.step(dt, l?.snow ?: 0f, l?.hail ?: 0f, c, l?.lean ?: 0f, l?.storm ?: 0f); frame++
            if (idle && !flash) { sim = null; return@repeatOnLifecycle } } } }
    val fogPaint = remember { List(3) { Paint(Paint.FILTER_BITMAP_FLAG) } }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.then(if (sim == null && !fogOn) Modifier else Modifier.drawWithContent { drawContent(); frame; val s = sim; val a = atlas; val c = calm(l?.burst == true, age)
        if (vis > .01f) drawIntoCanvas { cv -> val n = cv.nativeCanvas; mist?.let { m -> if (fogOn) drawFog(n, m, fogPaint, this.size.width, this.size.height, age, fog * vis, c, l?.lean ?: 0f) }
            if (s != null && a != null) { n.save(); n.scale(den, den); s.draw(n, a, vis); n.restore() }
            if (flash && SkyFlash.level > .02f) n.drawColor(Color.argb((SkyFlash.level * 62 * vis).toInt().coerceIn(0, 90), 214, 208, 255)) } }), content = content)
}
internal fun calm(burst: Boolean, age: Float) = if (!burst) 1f else ((age - 9f) / 4f).coerceIn(0f, 1f)

/** Drei gegeneinander ziehende Schwaden. Später liegt der Nebel nur noch im unteren Drittel und als Hauch darüber. */
internal fun drawFog(c: Canvas, m: Bitmap, paints: List<Paint>, w: Float, h: Float, t: Float, fog: Float, calm: Float, lean: Float) { val dir = if (lean < 0) -1 else 1
    for ((i, p) in paints.withIndex()) { val sx = w / m.width * (1.9f + .7f * i); val sy = h / m.height * (.42f + .16f * i); val tex = BitmapShader(m, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); tex.setLocalMatrix(Matrix().apply { setScale(sx, sy); postTranslate(dir * t * w * (.020f + .014f * i) + i * w * .37f, sin(t * .11f + i * 2f) * h * .02f + i * h * .21f) })
        val top = .62f - .42f * calm; val mask = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.argb((255 * top).toInt(), 0, 0, 0), Color.argb((255 * (top * .8f)).toInt(), 0, 0, 0), Color.argb((255 * (1f - .30f * calm)).toInt(), 0, 0, 0)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        p.shader = ComposeShader(tex, mask, PorterDuff.Mode.DST_IN); p.alpha = (fog * (if (i == 0) 150 else 120) * (1f - .35f * calm)).toInt().coerceIn(0, 255); c.drawRect(0f, 0f, w, h, p) } }
