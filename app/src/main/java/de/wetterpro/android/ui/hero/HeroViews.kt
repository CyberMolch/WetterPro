package de.wetterpro.android.ui.hero

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.wetterpro.android.ui.components.LocalTime
import de.wetterpro.android.ui.fx.MOODS
import de.wetterpro.android.ui.fx.MOOD_NONE
import de.wetterpro.android.ui.fx.photoRect
import kotlin.math.roundToInt
import kotlin.math.sin

/** Sättigung und Farbe wie nacht() im Shader, dazu Wetterstimmung und Dämmerung. */
internal fun tint(b: Backdrop): ColorMatrix { val m = MOODS[b.scene] ?: MOOD_NONE; val n = b.night; val d = 1 - .5f * b.dusk; val s = 1 - n * .58f; val k = floatArrayOf(1 - n * .66f, 1 - n * .58f, 1 - n * .36f); val o = FloatArray(20); val lum = floatArrayOf(.30f, .59f, .11f)
    for (r in 0..2) { val g = k[r] * (m[r] + (1 - m[r]) * .6f * n) * d; for (c in 0..2) o[r * 5 + c] = g * (lum[c] * (1 - s) + if (r == c) s else 0f) }; o[18] = 1f; return ColorMatrix(o) }

/** Ebene 1: Landschaft des Ortes, unverzerrt und unten verankert. Ohne Zuordnung ein neutraler dunkelblauer Verlauf. */
@Composable
fun BackdropView(b: Backdrop, animate: Boolean, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize().clipToBounds()) {
    Crossfade(b.photo, Modifier.fillMaxSize(), if (animate) tween(900) else snap(), label = "land") { p -> val img = p?.let { ImageBitmap.imageResource(it.res) }
        Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(listOf(Color(0xFF030B1D), Color(0xFF0B1D3C)))); if (img == null) return@Canvas
            val r = photoRect(size.width, size.height, p.horizon); val x = (r[0] * size.width).roundToInt(); val y = (r[1] * size.height).roundToInt(); val w = (r[2] * size.width).roundToInt(); val h = (r[3] * size.height).roundToInt(); val f = ColorFilter.colorMatrix(tint(b))
            // Himmel nach oben und Boden nach unten weich gespiegelt fortsetzen
            val cut = 3; val skip = (h * cut / 340f).roundToInt()   // die äußersten Bildzeilen der Vorlagen weichen leicht ab und ergäben eine Linie
            if (y > 0) withTransform({ clipRect(bottom = y + skip + 1f); scale(1f, -.85f, Offset(0f, (y + skip).toFloat())) }) { drawImage(img, IntOffset(0, cut), IntSize(img.width, (img.height * .46f).roundToInt()), IntOffset(x, y + skip), IntSize(w, (h * .46f).roundToInt()), colorFilter = f, filterQuality = FilterQuality.Medium) }
            val end = y + h - skip
            withTransform({ clipRect(top = (end - 1).toFloat()); scale(1f, -1f, Offset(0f, end.toFloat())) }) { drawImage(img, IntOffset(0, cut), IntSize(img.width, img.height - 2 * cut), IntOffset(x, y + skip), IntSize(w, h - 2 * skip), colorFilter = f, filterQuality = FilterQuality.Medium) }
            drawImage(img, IntOffset(0, cut), IntSize(img.width, img.height - 2 * cut), IntOffset(x, y + skip), IntSize(w, h - 2 * skip), colorFilter = f, filterQuality = FilterQuality.High)
            val hz = (r[1] + r[3] * p.horizon) * size.height; val fog = (MOODS[b.scene] ?: MOOD_NONE)[3]
            if (fog > 0) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF76808E).copy(alpha = .55f * fog)), 0f, hz))
            if (b.warm > 0) drawRect(Brush.verticalGradient(listOf(Color.Transparent, if (b.evening) Color(0xFFFF7333) else Color(0xFFFF8F57)), hz - size.height * .42f, hz), Offset.Zero, Size(size.width, hz), alpha = .55f * b.warm, blendMode = BlendMode.Screen) } }
}

/** Ebene 3: freigestellte Wetterillustration mit denselben sanften Bewegungen wie bisher. [onLamp] meldet, wo in der 416 dp hohen Kopffläche Sonne oder Mond stehen. */
@Composable
fun HeroPicture(art: HeroArtwork?, animate: Boolean, modifier: Modifier, width: Dp, onLamp: (Offset) -> Unit) { val clock = LocalTime.current; val head = with(LocalDensity.current) { 416.dp.toPx() }; var at by remember { mutableStateOf<Rect?>(null) }
    fun f(k: Float, sp: Float) = if (animate) sin(clock.value * sp) * k else 0f
    LaunchedEffect(art, at) { at?.let { onLamp(Offset(it.left + it.width * (art?.lx ?: .5f), it.top + it.height * (art?.ly ?: .5f))) } }
    // Beim Scrollen wandert das Bild nach oben; maßgeblich ist die Ruhelage (größter Abstand von oben)
    Box(modifier.size(width, width * .8f).onGloballyPositioned { c -> val o = c.positionInRoot(); val w = c.findRootCoordinates().size.width.toFloat(); if (w > 0) { val n = Rect(Offset(o.x / w, o.y / head), Size(c.size.width / w, c.size.height / head)); val old = at; if (old == null || n.top > old.top + .004f || kotlin.math.abs(n.left - old.left) > .004f) at = n } }) {
        Crossfade(art, Modifier.fillMaxSize(), if (animate) tween(600) else snap(), label = "hero") { a -> if (a != null) Image(painterResource(a.res), null, Modifier.fillMaxSize().graphicsLayer {
            if (a == HeroArtwork.CLEAR_DAY || a == HeroArtwork.CLEAR_NIGHT) { transformOrigin = TransformOrigin(a.lx, a.ly); rotationZ = if (a == HeroArtwork.CLEAR_DAY) (if (animate) clock.value * 1.2f else 0f) else f(2.5f, .4f); val s = 1f + f(.018f, .9f); scaleX = s; scaleY = s } else translationY = f(2.4f, .55f) * density }, contentScale = ContentScale.Fit) } } }
