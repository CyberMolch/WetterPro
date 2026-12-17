package de.wetterpro.android.ui.fx

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.wetterpro.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Regen auf der Scheibe. [amount] 0..1, [burst] = anfangs kräftig über den ganzen Bildschirm, [lean] seitlicher Wind. */
data class RainLook(val amount: Float, val burst: Boolean, val lean: Float = 0f)

private const val BURST_S = 8f; private const val FADE_S = 3.5f

private class GlassState { var frame by mutableIntStateOf(0); var map: Bitmap? = null; var sim: RainSim? = null; var shade: GlassShade? = null; var ring: Array<Bitmap> = emptyArray(); var tmp: Bitmap? = null; var age = 0f; var key: Any? = null; var busy by mutableStateOf(false) }

/**
 * Legt Regentropfen über den gesamten Inhalt. Ab Android 13 brechen sie alles, was dahinter liegt (AGSL);
 * auf Android 10 bis 12 zeigen sie das Landschaftsbild. Ohne Regen kostet die Ebene nichts. Bedienung bleibt unberührt.
 * Ein neuer [key] löst die kräftige Anfangsphase erneut aus.
 */
@Composable
fun RainGlass(rain: RainLook?, key: Any?, visible: Boolean, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val g = remember { GlassState() }; var size by remember { mutableStateOf(IntSize.Zero) }; val den = LocalDensity.current.density; val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current
    val look by rememberUpdatedState(rain); val k by rememberUpdatedState(key); val vis by animateFloatAsState(if (visible) 1f else 0f, tween(500), label = "glass")
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { Lens(ctx.assets.open("fx/drops.agsl").bufferedReader().use { it.readText() }) }.onFailure { Log.w("WetterPro", "Tropfen-Shader: ${it.message}") }.getOrNull() else null }
    LaunchedEffect(rain != null, size, owner) { if (size.width == 0 || rain == null && g.sim == null) return@LaunchedEffect
        val sim = g.sim?.takeIf { it.w == size.width / den && it.h == size.height / den } ?: withContext(Dispatchers.Default) { RainSim(size.width / den, size.height / den, (System.nanoTime() and 0xffff).toInt()) }.also { s -> g.map = null; g.sim = s; g.ring = Array(3) { Bitmap.createBitmap(s.mw, s.mh, Bitmap.Config.ARGB_8888) }; g.age = 0f }
        var scene = IntArray(0); var sw = 0; var sh = 0
        if (lens == null) withContext(Dispatchers.Default) { val b = BitmapFactory.decodeResource(ctx.resources, R.drawable.bg_rain, BitmapFactory.Options().apply { inScaled = false; inSampleSize = 2 }); sw = b.width; sh = b.height; scene = IntArray(sw * sh); b.getPixels(scene, 0, sw, 0, 0, sw, sh); b.recycle(); g.shade = GlassShade(sim.mw, sim.mh); g.tmp = Bitmap.createBitmap(sim.mw, sim.mh, Bitmap.Config.ARGB_8888) }
        g.busy = true
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { var last = withFrameNanos { it }; var i = 0
            while (true) { val now = withFrameNanos { it }; val l = look; val calm = if (l == null || !l.burst) 1f else ((g.age - BURST_S) / FADE_S).coerceIn(0f, 1f)
                // Anfangs flüssig mit voller Bildrate, danach sparsam mit etwa 30 Bildern je Sekunde
                if (now - last < (if (calm < 1f) 12_000_000L else 30_000_000L)) continue
                val dt = ((now - last) / 1e9f).coerceAtMost(.07f); last = now; if (g.key != k) { g.key = k; g.age = 0f }; g.age += dt; i = (i + 1) % 3; val out = g.ring[i]
                withContext(Dispatchers.Default) { sim.step(dt, l?.amount ?: 0f, calm, l?.lean ?: 0f); if (lens != null) sim.draw(out) else { val t = g.tmp!!; sim.draw(t); g.shade!!.shade(t, scene, sw, sh, out) } }
                g.map = out; g.frame++
                if (l == null && sim.empty) { g.map = null; g.sim = null; g.ring = emptyArray(); g.busy = false; g.frame++; return@repeatOnLifecycle } } } }
    Box(modifier.fillMaxSize().onSizeChanged { size = it }.then(if (!g.busy) Modifier else if (lens != null && Build.VERSION.SDK_INT >= 33) Modifier.graphicsLayer { g.frame; val m = g.map; renderEffect = if (m == null || vis <= .01f) null else lens.effect(m, this.size.width, this.size.height, density, vis) }
        else Modifier.drawWithContent { drawContent(); g.frame; val m = g.map; if (m != null && vis > .01f) drawImage(m.asImageBitmap(), IntOffset.Zero, IntSize(m.width, m.height), IntOffset.Zero, IntSize(this.size.width.toInt(), this.size.height.toInt()), alpha = vis, filterQuality = FilterQuality.Low) }), content = content)
}

@RequiresApi(33)
private class Lens(src: String) {
    private val sh = RuntimeShader(src.lineSequence().joinToString("\n") { it.substringBefore("//") })
    fun effect(map: Bitmap, w: Float, h: Float, density: Float, vis: Float): androidx.compose.ui.graphics.RenderEffect {
        sh.setInputBuffer("map", BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        sh.setFloatUniform("k", map.width / w); sh.setFloatUniform("px", density); sh.setFloatUniform("vis", vis); sh.setFloatUniform("size", w, h)
        return RenderEffect.createRuntimeShaderEffect(sh, "content").asComposeRenderEffect()
    }
}
