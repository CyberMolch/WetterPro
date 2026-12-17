package de.wetterpro.android.ui.fx

import de.wetterpro.android.ui.hero.Backdrop
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.wetterpro.android.R
import de.wetterpro.android.ui.components.Scene
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Aussehen einer Wetterlage. [c]: je 3 Werte Himmel oben, Mitte, Horizont, Sonne, Wolkenlicht, Wolkenschatten. [p]: siehe Konstanten in [SkyThread]. */
internal class Look(val ground: Int, val c: FloatArray, val p: FloatArray)
internal val LOOKS: Map<Scene, Look> = mapOf(
    Scene.SUN to Look(R.drawable.gnd_clear_day, floatArrayOf(0.018f, 0.072f, 0.21f, 0.07f, 0.2f, 0.42f, 0.3f, 0.44f, 0.62f, 1f, 0.8f, 0.48f, 1.25f, 1.22f, 1.2f, 0.15f, 0.24f, 0.42f),
        floatArrayOf(0.2f, 0.4f, 1f, 2f, 0f, 0.0165f, 0.335f, 1.9f, 1.22f, 1.1f, 0.94f, 0f, 0f, 0f, 0f)),
    Scene.PARTLY to Look(R.drawable.gnd_partly_day, floatArrayOf(0.012f, 0.034f, 0.115f, 0.06f, 0.085f, 0.22f, 0.46f, 0.25f, 0.26f, 1f, 0.55f, 0.22f, 1.7f, 0.72f, 0.4f, 0.05f, 0.062f, 0.155f),
        floatArrayOf(0.045f, 0.058f, 1.35f, 2.2f, 0f, 0.022f, 0.47f, 1.7f, 1.42f, 1.22f, 0.86f, 1f, 0.549074f, 0.779798f, 0f)),
    Scene.CLOUDY to Look(R.drawable.gnd_cloudy_day, floatArrayOf(0.045f, 0.07f, 0.125f, 0.11f, 0.15f, 0.23f, 0.27f, 0.31f, 0.4f, 0.75f, 0.8f, 0.95f, 0.82f, 0.92f, 1.12f, 0.085f, 0.115f, 0.185f),
        floatArrayOf(0.2f, 0.5f, 0.1f, 0f, 0f, 0.03025f, 0.7f, 1.7f, 1.2f, 1.12f, 0.84f, 0f, 0f, 0f, 0f)),
    Scene.RAIN to Look(R.drawable.gnd_rain, floatArrayOf(0.026f, 0.045f, 0.085f, 0.06f, 0.09f, 0.145f, 0.15f, 0.19f, 0.26f, 0.6f, 0.7f, 0.9f, 0.52f, 0.6f, 0.76f, 0.058f, 0.08f, 0.125f),
        floatArrayOf(0.2f, 0.5f, 0.06f, 0f, 0f, 0.05775f, 0.81f, 1.9f, 1.2f, 1.15f, 0.95f, 0f, 0f, 0f, 0.6f)),
    Scene.HEAVY to Look(R.drawable.gnd_heavy_rain, floatArrayOf(0.014f, 0.025f, 0.05f, 0.032f, 0.05f, 0.085f, 0.085f, 0.115f, 0.165f, 0.5f, 0.6f, 0.8f, 0.34f, 0.41f, 0.54f, 0.034f, 0.048f, 0.078f),
        floatArrayOf(0.2f, 0.5f, 0.04f, 0f, 0f, 0.09075f, 0.86f, 2.3f, 1.2f, 1.15f, 1.05f, 0f, 0f, 0f, 1f)),
    Scene.THUNDER to Look(R.drawable.gnd_thunder, floatArrayOf(0.016f, 0.018f, 0.052f, 0.042f, 0.04f, 0.105f, 0.135f, 0.105f, 0.2f, 0.7f, 0.62f, 1f, 0.46f, 0.42f, 0.78f, 0.036f, 0.036f, 0.08f),
        floatArrayOf(-0.1f, 0.35f, 0.2f, 0f, 0f, 0.04675f, 0.85f, 2.4f, 1.2f, 1.15f, 1f, 0f, 0f, 0f, 1f)),
    Scene.SNOW to Look(R.drawable.gnd_snow, floatArrayOf(0.04f, 0.062f, 0.112f, 0.095f, 0.135f, 0.21f, 0.24f, 0.3f, 0.39f, 0.85f, 0.9f, 1f, 0.66f, 0.76f, 0.95f, 0.1f, 0.13f, 0.2f),
        floatArrayOf(0.2f, 0.45f, 0.08f, 0f, 0f, 0.04675f, 0.74f, 1.5f, 1.15f, 1.12f, 0.8f, 0f, 0f, 0f, 0f)),
    Scene.FOG to Look(R.drawable.gnd_fog, floatArrayOf(0.075f, 0.1f, 0.145f, 0.15f, 0.185f, 0.245f, 0.27f, 0.31f, 0.38f, 0.9f, 0.86f, 0.8f, 0.36f, 0.4f, 0.48f, 0.085f, 0.11f, 0.16f),
        floatArrayOf(0.14f, 0.16f, 0.3f, 0f, 0f, 0.165f, 0.6f, 1f, 1.15f, 1.08f, 0.88f, 0f, 0f, 0f, 0f)),
    Scene.SUNRISE to Look(R.drawable.gnd_sunrise, floatArrayOf(0.022f, 0.045f, 0.135f, 0.15f, 0.12f, 0.25f, 0.8f, 0.4f, 0.28f, 1f, 0.58f, 0.3f, 1.5f, 0.66f, 0.5f, 0.08f, 0.072f, 0.18f),
        floatArrayOf(-0.03f, 0.052f, 1.5f, 2.2f, 0f, 0.02475f, 0.44f, 1.6f, 1.35f, 1.15f, 0.92f, 1.05f, 0.466667f, 0.785859f, 0f)),
    Scene.SUNSET to Look(R.drawable.gnd_sunset, floatArrayOf(0.012f, 0.022f, 0.088f, 0.11f, 0.055f, 0.18f, 0.62f, 0.2f, 0.1f, 1f, 0.42f, 0.12f, 1.7f, 0.5f, 0.2f, 0.048f, 0.032f, 0.11f),
        floatArrayOf(0.035f, 0.046f, 1.7f, 2.2f, 0f, 0.0231f, 0.46f, 1.6f, 1.35f, 1.2f, 0.9f, 1.1f, 0.538889f, 0.781818f, 0f)),
    Scene.NIGHT to Look(R.drawable.gnd_night_clear, floatArrayOf(0.0035f, 0.008f, 0.028f, 0.01f, 0.02f, 0.06f, 0.034f, 0.056f, 0.125f, 0.55f, 0.68f, 1f, 0.1f, 0.14f, 0.26f, 0.008f, 0.013f, 0.032f),
        floatArrayOf(0.27f, 0.4f, 0.1f, 0f, 1f, 0.0176f, 0.27f, 1.5f, 1.15f, 1.12f, 0.95f, 0f, 0f, 0f, 0f)),
    Scene.NIGHT_CLOUDY to Look(R.drawable.gnd_night_cloudy, floatArrayOf(0.006f, 0.01f, 0.028f, 0.014f, 0.022f, 0.05f, 0.036f, 0.052f, 0.1f, 0.5f, 0.62f, 1f, 0.22f, 0.29f, 0.48f, 0.014f, 0.021f, 0.044f),
        floatArrayOf(0.24f, 0.4f, 0.14f, 0f, 0.5f, 0.0275f, 0.62f, 1.7f, 1.15f, 1.12f, 0.92f, 0f, 0f, 0f, 0f)),
)

/** Vor den Landschaftsfotos: „teilweise bewölkt“ bekommt am Tag weißes statt abendliches Wolkenlicht, die Dichte bleibt gleich. */
internal val DAY_PARTLY: Look = LOOKS.getValue(Scene.SUN).let { s -> val o = LOOKS.getValue(Scene.PARTLY); Look(o.ground, s.c, s.p.copyOf().also { it[6] = o.p[6]; it[7] = o.p[7]; it[11] = 1f }) }
/** Farbstimmung der Landschaft je Wetterlage: Rot, Grün, Blau, Nebel. */
internal val MOODS: Map<Scene, FloatArray> = mapOf(Scene.CLOUDY to floatArrayOf(.93f, .95f, 1f, 0f), Scene.RAIN to floatArrayOf(.72f, .80f, .92f, 0f), Scene.HEAVY to floatArrayOf(.50f, .58f, .72f, 0f), Scene.THUNDER to floatArrayOf(.54f, .50f, .74f, 0f), Scene.SNOW to floatArrayOf(.90f, .95f, 1f, .15f), Scene.FOG to floatArrayOf(.92f, .95f, 1f, 1f), Scene.SUNRISE to floatArrayOf(1f, .95f, .92f, 0f), Scene.SUNSET to floatArrayOf(.95f, .86f, .86f, 0f))
internal val MOOD_NONE = floatArrayOf(1f, 1f, 1f, 0f)
/** Lage des Fotos (768 × 340) in einer Fläche: links, oben, Breite, Höhe als Anteile. Unverzerrt, unten verankert, Himmel wird nach oben fortgesetzt. */
internal fun photoRect(w: Float, h: Float, horizon: Float = .5f): FloatArray { val r = 768f / 340f; val ph = max(.70f, w / r / h); val pw = ph * h * r / w; return floatArrayOf((1 - pw) * .675f, min(.93f, .75f + (1 - horizon) * ph) - ph, pw, ph) }

/** Was der Himmel zeigen soll: Wetterlage, Bedeckung in % und Wind am Ort. */
data class SkyState(val scene: Scene, val cloud: Double? = null, val wind: Double? = null, val windDir: Double? = null, val fps: Int = 30, val detail: Float = 1f, val photo: Backdrop? = null) {
    /** > 0: Wind weht im Bild nach rechts (aus West), < 0: nach links. */
    val blow: Float get() = if (wind == null || windDir == null) .15f else (-sin(Math.toRadians(windDir)) * (wind / 60).coerceAtMost(1.0)).toFloat()
    internal fun cover(base: Float): Float { val k = (cloud ?: return base).toFloat() / 100f
        return when (scene) { Scene.SUN, Scene.NIGHT -> .24f + .28f * k; Scene.PARTLY, Scene.SUNRISE, Scene.SUNSET -> .35f + .24f * k; Scene.CLOUDY, Scene.NIGHT_CLOUDY -> .56f + .16f * k; else -> base } }
}

/**
 * Live berechneter Himmel mit räumlichen Wolken (OpenGL ES 3). Meldet über [onReady], sobald das erste Bild steht;
 * bis dahin und auf Geräten ohne passende Grafik bleibt das feste Landschaftsbild sichtbar.
 */
@Composable
fun LiveSky(state: SkyState, running: Boolean, modifier: Modifier = Modifier, onReady: (Boolean) -> Unit = {}) {
    var ready by remember { mutableStateOf(false) }; val owner = LocalLifecycleOwner.current; var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) { val o = LifecycleEventObserver { _, _ -> resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); onReady(false) } }
    val a by animateFloatAsState(if (ready) 1f else 0f, tween(700), label = "sky")
    AndroidView({ ctx -> SkyTextureView(ctx) { ready = true; onReady(true) } }, modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = a }, onRelease = { it.stop() }, update = { it.set(state, running && resumed) })
}

private class SkyTextureView(ctx: Context, private val onFirst: () -> Unit) : TextureView(ctx), TextureView.SurfaceTextureListener {
    private var thread: SkyThread? = null; private var state = SkyState(Scene.PARTLY); private var run = false; private var first = false
    init { isOpaque = true; surfaceTextureListener = this; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; isClickable = false; isFocusable = false }
    fun set(s: SkyState, r: Boolean) { state = s; run = r; thread?.let { it.state = s; it.running(r) } }
    fun stop() { thread?.quit(); thread = null }
    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { stop(); size(t, w, h).let { (a, b) -> thread = SkyThread(context.applicationContext, t, a, b).also { it.state = state; it.running(run); it.start() } } }
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) { size(t, w, h).let { (a, b) -> thread?.resize(a, b) } }
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { stop(); return true }
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) { if (!first) { first = true; onFirst() } }
    /** Höchstens 1080 Bildpunkte breit, auch auf hochauflösenden Bildschirmen. */
    private fun size(t: SurfaceTexture, w: Int, h: Int): Pair<Int, Int> { val k = min(1f, 1080f / max(w, 1)); val a = max(1, (w * k).toInt()); val b = max(1, (h * k).toInt()); t.setDefaultBufferSize(a, b); return a to b }
}

/** Eigener Zeichenfaden: hält Bildrate und Auflösung so, dass auch schwächere Grafikchips mitkommen. */
private class SkyThread(private val ctx: Context, private val surface: SurfaceTexture, private var w: Int, private var h: Int) : Thread("WetterPro-Himmel") {
    @Volatile var state = SkyState(Scene.PARTLY)
    private val lock = Object(); private var run = false; private var dead = false; private var dirty = true
    fun running(r: Boolean) = synchronized(lock) { if (run != r) { run = r; lock.notifyAll() } }
    fun resize(a: Int, b: Int) = synchronized(lock) { if (a != w || b != h) { w = a; h = b; dirty = true; lock.notifyAll() } }
    /** Wartet kurz, damit die Zeichenfläche nicht unter dem laufenden Bild verschwindet. */
    fun quit() { synchronized(lock) { dead = true; lock.notifyAll() }; try { join(400) } catch (_: InterruptedException) { } }

    private companion object { const val SAZ = 0; const val SEL = 1; const val SUNI = 2; const val DISC = 3; const val STARS = 4; const val HAZE = 5; const val COV = 6; const val DENS = 7; const val GRADE = 8; const val BX = 12; const val BY = 13; const val RAIN = 14 }
    private var dpy: EGLDisplay = EGL14.EGL_NO_DISPLAY; private var gl: EGLContext = EGL14.EGL_NO_CONTEXT; private var win: EGLSurface = EGL14.EGL_NO_SURFACE

    override fun run() { try { if (egl()) { draw() } } catch (e: Throwable) { Log.w("WetterPro", "Live-Himmel nicht verfügbar: ${e.message}") } finally { SkyFlash.level = 0f; release() } }

    private fun egl(): Boolean {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); if (!EGL14.eglInitialize(dpy, v, 0, v, 1)) return false
        val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0); val c = cfg[0] ?: return false
        gl = EGL14.eglCreateContext(dpy, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); if (gl == EGL14.EGL_NO_CONTEXT) return false
        win = EGL14.eglCreateWindowSurface(dpy, c, surface, intArrayOf(EGL14.EGL_NONE), 0); return win != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(dpy, win, win, gl)
    }
    private fun release() { if (dpy == EGL14.EGL_NO_DISPLAY) return; EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); if (win != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, win); if (gl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, gl); EGL14.eglReleaseThread(); dpy = EGL14.EGL_NO_DISPLAY }

    /** Kommentare entfernen: manche Grafiktreiber vertragen darin keine Umlaute. */
    private fun text(n: String) = ctx.assets.open("fx/$n").bufferedReader().use { r -> r.lineSequence().joinToString("\n") { it.substringBefore("//").replace(Regex("/\\*.*?\\*/"), "") } + "\n" }
    private inner class Prog(frag: String, lib: String = "") { val id = glCreateProgram(); private val loc = HashMap<String, Int>()
        init { for ((type, src) in listOf(GL_VERTEX_SHADER to text("vs.glsl"), GL_FRAGMENT_SHADER to text("common.glsl") + lib + text(frag))) { val s = glCreateShader(type); glShaderSource(s, src); glCompileShader(s); val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "$frag: ${glGetShaderInfoLog(s)}" }; glAttachShader(id, s); glDeleteShader(s) }
            glLinkProgram(id); val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "$frag: ${glGetProgramInfoLog(id)}" } }
        fun at(n: String) = loc.getOrPut(n) { glGetUniformLocation(id, n) } }
    private fun tex(target: Int, repeat: Boolean): Int { val t = IntArray(1); glGenTextures(1, t, 0); glBindTexture(target, t[0]); glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR); val r = if (repeat) GL_REPEAT else GL_CLAMP_TO_EDGE; glTexParameteri(target, GL_TEXTURE_WRAP_S, r); glTexParameteri(target, GL_TEXTURE_WRAP_T, r); if (target == GL_TEXTURE_3D) glTexParameteri(target, GL_TEXTURE_WRAP_R, r); return t[0] }
    /** Foto samt Maske auf dem Grafikchip. */
    private inner class Pic(val b: Backdrop) { val has = b.photo != null; val tex = if (has) ground(b.photo!!.res) else 0; val mask = if (has) ground(b.photo!!.mask) else 0; fun free() { if (has) glDeleteTextures(2, intArrayOf(tex, mask), 0) } }
    private fun ground(id: Int): Int { val t = tex(GL_TEXTURE_2D, false); val b = BitmapFactory.decodeResource(ctx.resources, id, BitmapFactory.Options().apply { inScaled = false }); GLUtils.texImage2D(GL_TEXTURE_2D, 0, b, 0); b.recycle(); return t }

    private fun draw() {
        val cp = Prog("cloud.glsl"); val onPhoto = state.photo != null; val co = if (onPhoto) Prog("photo.glsl", text("comp.glsl").substringBefore("void main()")) else Prog("comp.glsl")
        fun lookOf(s: Scene) = if (onPhoto && s == Scene.PARTLY) DAY_PARTLY else LOOKS.getValue(s)
        val noise = tex(GL_TEXTURE_3D, true); ctx.assets.open("fx/noise3d.bin").use { it.readBytes() }.let { val b = ByteBuffer.allocateDirect(it.size).order(ByteOrder.nativeOrder()); b.put(it).position(0); glPixelStorei(GL_UNPACK_ALIGNMENT, 1); glTexImage3D(GL_TEXTURE_3D, 0, GL_RG8, 64, 64, 64, 0, GL_RG, GL_UNSIGNED_BYTE, b) }
        val ext = glGetString(GL_EXTENSIONS) ?: ""; val half = "EXT_color_buffer_half_float" in ext || "EXT_color_buffer_float" in ext
        val hist = IntArray(2); val fbo = IntArray(2); glGenFramebuffers(2, fbo, 0); var cw = 0; var ch = 0; var scale = 1f; var keepN = 0
        fun buffers() { if (hist[0] != 0) glDeleteTextures(2, hist, 0); cw = (300 * scale * state.detail).toInt().coerceIn(120, 320); ch = max(60, cw * h / max(1, w)); for (i in 0..1) { hist[i] = tex(GL_TEXTURE_2D, false); if (half) glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, cw, ch, 0, GL_RGBA, GL_HALF_FLOAT, null) else glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, cw, ch, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
            glBindFramebuffer(GL_FRAMEBUFFER, fbo[i]); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hist[i], 0); check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Zwischenpuffer" } }; keepN = 0 }
        val vao = IntArray(1); glGenVertexArrays(1, vao, 0); glBindVertexArray(vao[0])
        var scene = state.scene; var look = lookOf(scene); val c = look.c.copyOf(); val p = look.p.copyOf(); var cov = state.cover(p[COV]); var g0 = if (onPhoto) 0 else ground(look.ground); var g1 = g0; var mixT = 1f; var p0 = state.photo?.let { Pic(it) }; var p1 = p0; val now = floatArrayOf(1f, 1f, 1f, 0f, 0f, 0f, 0f, 1f, .45f, .2f, .53f, .5f, .8f); var fresh = true; var shown = false; var blow = state.blow; var off = Random.nextFloat() * 40f; var time = Random.nextFloat() * 300f
        var last = SystemClock.elapsedRealtimeNanos(); var frame = 0; var cost = 0f; var flash = 0f; var nextBolt = time + 2.5f; var boltAt = -100f; var boltX = .3f; var boltSeed = 1f
        while (true) {
            val rw: Int; val rh: Int; var wasDirty: Boolean
            synchronized(lock) { while (!run && !dead) { lock.wait(); last = SystemClock.elapsedRealtimeNanos() }; if (dead) return; rw = w; rh = h; wasDirty = dirty; dirty = false }
            if (wasDirty) buffers()
            val t0 = SystemClock.elapsedRealtimeNanos(); val dt = ((t0 - last) / 1e9f).coerceIn(0f, .1f); last = t0; time += dt; val st = state
            // Wetterwechsel: Farben, Bewölkung und Landschaft gleiten ineinander
            if (st.scene != scene) { scene = st.scene; look = lookOf(scene); if (!onPhoto) { if (g0 != g1) glDeleteTextures(1, intArrayOf(g0), 0); g0 = g1; g1 = ground(look.ground); mixT = 0f } }
            // Ortswechsel, Tageszeit oder Schneedecke: neues Foto einblenden
            val bd = st.photo; if (onPhoto && bd != null && bd.photo?.res != p1?.b?.photo?.res) { if (p0 !== p1) p0?.free(); p0 = p1; p1 = Pic(bd); mixT = if (shown) 0f else 1f }
            mixT = min(1f, mixT + dt / 1.6f); val k = 1f - Math.pow(.035, dt.toDouble()).toFloat(); for (i in c.indices) c[i] += (look.c[i] - c[i]) * k; for (i in p.indices) p[i] += (look.p[i] - p[i]) * k; cov += (st.cover(look.p[COV]) - cov) * k; blow += (st.blow - blow) * k
            off += dt * (if (blow < 0) -1 else 1) * (.07f + .26f * kotlin.math.abs(blow))
            // Blitze in unregelmäßigen Abständen, mit kurzem Nachflackern
            if (scene == Scene.THUNDER && time > nextBolt) { boltAt = time; nextBolt = time + 4.5f + Random.nextFloat() * 5f; boltX = .18f + Random.nextFloat() * .55f; boltSeed = Random.nextInt(1, 90).toFloat() }
            val since = time - boltAt; flash = if (since !in 0f..0.6f) 0f else if (since < .07f) .9f else if (since < .13f) .25f else if (since < .24f) .75f else .5f * (1f - (since - .24f) / .36f)
            SkyFlash.level = flash
            val ia = 1080f / 990f; val va = rw.toFloat() / rh; val crop = if (va > ia) floatArrayOf(0f, 1 - ia / va, 1f, ia / va) else floatArrayOf((1 - va / ia) / 2, 0f, va / ia, 1f)
            var horizon = .875f; val rect = photoRect(rw.toFloat(), rh.toFloat(), bd?.photo?.horizon ?: .5f)
            if (onPhoto && bd != null) { val m = MOODS[scene] ?: MOOD_NONE; val ev = bd.evening; val goal = floatArrayOf(m[0], m[1], m[2], m[3], bd.cloudNight, bd.warm * .85f, bd.dusk, 1f, if (ev) .45f else .56f, if (ev) .20f else .34f, bd.lampX, bd.lampY, rect[1] + rect[3] * (bd.photo?.horizon ?: .80f)); val f = if (fresh) 1f else k; fresh = false; for (i in now.indices) now[i] += (goal[i] - now[i]) * f
                val deck = ((cov - .5f) / .12f).coerceIn(0f, 1f); horizon = crop[1] + min(1.02f, now[12] + .02f + .10f * deck + if (bd.photo != null && bd.photo.horizon < .56f) .10f else 0f) * crop[3] }
            val sx = sin(p[SAZ]); val sy = tan(p[SEL]); val sz = cos(p[SAZ]); val sl = sqrt(sx * sx + sy * sy + sz * sz)
            fun common(q: Prog) { glUseProgram(q.id); glUniform4fv(q.at("crop"), 1, crop, 0); glUniform1f(q.at("time"), time); for ((i, n) in COLORS.withIndex()) glUniform3fv(q.at(n), 1, c, i * 3); glUniform3f(q.at("sunD"), sx / sl, sy / sl, sz / sl); glUniform1f(q.at("horizon"), horizon); glUniform1f(q.at("sunI"), if (onPhoto && q === cp) 0f else p[SUNI]) }
            common(cp); glBindFramebuffer(GL_FRAMEBUFFER, fbo[frame and 1]); glViewport(0, 0, cw, ch); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_3D, noise); glUniform1i(cp.at("noise"), 0); glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, hist[(frame + 1) and 1]); glUniform1i(cp.at("hist"), 1)
            glUniform1f(cp.at("cov"), cov); glUniform1f(cp.at("dens"), p[DENS]); glUniform1f(cp.at("frame"), (frame % 64).toFloat()); glUniform1f(cp.at("keep"), min(if (half) .88f else .75f, keepN / (keepN + 1f))); glUniform1f(cp.at("haze"), p[HAZE]); glUniform2f(cp.at("drift"), off, off * .12f); glDrawArrays(GL_TRIANGLES, 0, 3); keepN++
            // Erst wenn das Rauschen gemittelt ist, zeigen
            if (keepN >= 6) { common(co); glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, rw, rh); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, hist[frame and 1]); glUniform1i(co.at("clouds"), 0); if (onPhoto) { val a = p0!!; val b = p1!!; val full = if (a.has) a else b; val full2 = if (b.has) b else a; if (full.has) listOf("photo" to full.tex, "photo2" to full2.tex, "mask" to full.mask, "mask2" to full2.mask).forEachIndexed { i, (n, t) -> glActiveTexture(GL_TEXTURE1 + i); glBindTexture(GL_TEXTURE_2D, t); glUniform1i(co.at(n), 1 + i) }
                    glUniform4fv(co.at("pr"), 1, photoRect(rw.toFloat(), rh.toFloat(), a.b.photo?.horizon ?: .5f), 0); glUniform4fv(co.at("pr2"), 1, rect, 0); glUniform2f(co.at("has"), if (a.has) 1f else 0f, if (b.has) 1f else 0f); val nb = bd?.night ?: 0f; glUniform2f(co.at("nt"), if (a === b) nb else a.b.night, nb); glUniform1f(co.at("nc"), now[4]); glUniform4f(co.at("mood"), now[0], now[1], now[2], now[3]); glUniform4f(co.at("twi"), now[7], now[8], now[9], now[5]); glUniform1f(co.at("dusk"), now[6]); glUniform2f(co.at("lamp"), now[10], now[11]); glUniform1f(co.at("hz"), now[12]); glUniform2f(co.at("res"), rw.toFloat(), rh.toFloat()) }
                else { glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, g0); glUniform1i(co.at("ground"), 1); glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, g1); glUniform1i(co.at("ground2"), 2) }; glUniform1f(co.at("gmix"), mixT)
                glUniform2f(co.at("cpx"), 1f / cw, 1f / ch); glUniform4fv(co.at("grade"), 1, p, GRADE); glUniform2f(co.at("burst"), p[BX], p[BY]); glUniform1f(co.at("stars"), p[STARS]); glUniform1f(co.at("disc"), p[DISC]); glUniform1f(co.at("rain"), if (p[RAIN] < .02f) 0f else p[RAIN]); glUniform1f(co.at("slant"), -blow * .45f); glUniform1f(co.at("flash"), flash); glUniform2f(co.at("boltX"), boltX, boltSeed)
                glDrawArrays(GL_TRIANGLES, 0, 3); if (!EGL14.eglSwapBuffers(dpy, win)) return; shown = true }
            frame++
            // Auflösung der Wolken an das Tempo des Geräts anpassen
            val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1e6f; cost = if (cost == 0f) ms else cost * .92f + ms * .08f
            if (frame % 45 == 0 && cost > 26f && scale > .45f) { scale *= .8f; buffers(); cost = 0f }
            val rest = (1000f / st.fps - ms).toLong(); synchronized(lock) { if (!dead && keepN > 6) lock.wait(max(2L, rest)) }
        }
    }
}
private val COLORS = arrayOf("top", "mid", "hor", "sunC", "lit", "shade")
