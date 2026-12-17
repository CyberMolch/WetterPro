package de.wetterpro.android.ui.fx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import de.wetterpro.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private fun iceMap(c: Context): Bitmap = BitmapFactory.decodeResource(c.resources, R.drawable.fx_frost, BitmapFactory.Options().apply { inScaled = false })

/**
 * Eisblumen wachsen vom Rand über den Bildschirm und ziehen sich danach auf einen schmalen Saum zurück.
 * [amount] null = kein Frost. Danach steht das Eis still und kostet keine laufende Rechenzeit.
 */
@Composable
fun FrostGlass(amount: Float?, burst: Boolean, key: Any?, visible: Boolean, content: @Composable BoxScope.() -> Unit) {
    val ctx = LocalContext.current; val grow = remember { Animatable(0f) }; val calm = remember { Animatable(0f) }; val vis by animateFloatAsState(if (visible) 1f else 0f, tween(500), label = "frost"); var map by remember { mutableStateOf<Bitmap?>(null) }
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { FrostLens(ctx.assets.open("fx/frost.agsl").bufferedReader().use { it.readText() }) }.onFailure { Log.w("WetterPro", "Eis-Shader: ${it.message}") }.getOrNull() else null }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(amount, burst, key) {
        if (amount == null) { if (grow.value > 0f) grow.animateTo(0f, tween(2600, easing = FastOutSlowInEasing)); map = null; still = null; return@LaunchedEffect }
        if (map == null) map = withContext(Dispatchers.IO) { iceMap(ctx) }
        if (burst) { calm.snapTo(0f); grow.snapTo(0f); grow.animateTo(.16f + .25f * amount, tween(6500, easing = LinearOutSlowInEasing)); delay(1500); calm.animateTo(1f, tween(3500, easing = FastOutSlowInEasing)) } else { calm.snapTo(1f); grow.animateTo(.18f + .30f * amount, tween(2500)) } }
    // Ohne Shader (Android 10 bis 12): Eisbild im Hintergrund berechnen, nur solange es sich verändert
    val m = map
    if (lens == null && m != null) LaunchedEffect(m) { val w = m.width; val h = m.height; val src = IntArray(w * h); m.getPixels(src, 0, w, 0, 0, w, h); val ring = Array(2) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }; var i = 0; val out = IntArray(w * h)
        snapshotFlow { (grow.value * 60).toInt() to (calm.value * 24).toInt() }.collectLatest { (g, c) -> i = 1 - i; val b = ring[i]; withContext(Dispatchers.Default) { paintIce(src, w, h, g / 60f, c / 24f, out); if (isActive) b.setPixels(out, 0, w, 0, 0, w, h) }; still = b } }
    Box(Modifier.fillMaxSize().then(if (m == null) Modifier else if (lens != null && Build.VERSION.SDK_INT >= 33) Modifier.graphicsLayer { renderEffect = if (grow.value <= .005f || vis <= .01f) null else lens.effect(m, size.width, size.height, density, grow.value * vis, calm.value) }
        else Modifier.drawWithContent { drawContent(); val b = still; if (b != null && vis > .01f) drawImage(b.asImageBitmap(), IntOffset.Zero, IntSize(b.width, b.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), alpha = vis, filterQuality = FilterQuality.Low) }), content = content)
}

/** Gleiche Beleuchtung wie der Shader, aber als halbdurchsichtiges Bild. */
internal fun paintIce(src: IntArray, w: Int, h: Int, grow: Float, calm: Float, out: IntArray) { val dp = w / 411f; val g = grow * 1.1f; val lim = (g * 255).toInt()
    fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    val edge = FloatArray(w) { x -> 1f + (step(30f * dp, 5f * dp, min(x, w - x).toFloat()) - 1f) * calm }
    fun ht(i: Int, e: Float): Float { val v = src[i]; return ((v shr 8) and 255) / 255f * step(0f, .07f, g - ((v shr 16) and 255) / 255f) * e }
    for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; val v = src[i]; val e = edge[x]; if (e < .02f || ((v shr 16) and 255) >= lim) { out[i] = 0; continue }
        val a = step(0f, .07f, g - ((v shr 16) and 255) / 255f) * e; val c = ((v shr 8) and 255) / 255f * a; val f = (v and 255) / 255f * a; if (c + f < .012f) { out[i] = 0; continue }
        val dx = if (x in 1..w - 2) ht(i + 1, e) - ht(i - 1, e) else 0f; val dy = if (y in 1..h - 2) ht(i + w, e) - ht(i - w, e) else 0f; val l = -.62f * dx - .78f * dy
        val lum = (.80f + max(l, 0f) * .9f + min(l, 0f) * 1.1f).coerceIn(.18f, 1.08f); val al = (f * .36f + c * .50f + max(l, 0f) * .55f + max(-l, 0f) * .30f).coerceIn(0f, .92f)
        out[i] = ((al * 255).toInt() shl 24) or ((lum * 226).toInt().coerceAtMost(255) shl 16) or ((lum * 240).toInt().coerceAtMost(255) shl 8) or (lum * 255).toInt().coerceAtMost(255) } }

@RequiresApi(33)
private class FrostLens(src: String) { private val sh = RuntimeShader(src.lineSequence().joinToString("\n") { it.substringBefore("//") }); private var bound: Bitmap? = null
    fun effect(map: Bitmap, w: Float, h: Float, density: Float, grow: Float, calm: Float): androidx.compose.ui.graphics.RenderEffect {
        if (bound !== map) { bound = map; sh.setInputBuffer("map", BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }); sh.setFloatUniform("ms", map.width.toFloat(), map.height.toFloat()) }
        sh.setFloatUniform("size", w, h); sh.setFloatUniform("px", density); sh.setFloatUniform("grow", grow); sh.setFloatUniform("calm", calm); sh.setFloatUniform("time", 2f)
        return RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect() } }
