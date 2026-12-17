package de.wetterpro.android.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.Condition
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Eine gemeinsame Uhr (Sekunden) für alle Dauereffekte. Steht still, wenn Animationen aus sind oder die App im Hintergrund ist. */
val LocalTime = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/** Meldet einmalig, sobald das Element in den sichtbaren Bereich kommt, und liefert dann 0 → 1. */
@Composable
fun rememberAppear(ms: Int, on: Boolean = LocalChrome.current.effects): Pair<State<Float>, Modifier> {
    val a = remember { Animatable(if (on) 0f else 1f) }; var seen by remember { mutableStateOf(!on) }; var wait by remember { mutableIntStateOf(0) }
    LaunchedEffect(seen, on) { if (!on) a.snapTo(1f) else if (seen && a.value < 1f) { delay(wait.toLong()); a.animateTo(1f, tween(ms, easing = FastOutSlowInEasing)) } }
    val m = if (seen) Modifier else Modifier.onGloballyPositioned { if (!seen) { val h = it.findRootCoordinates().size.height.coerceAtLeast(1); val y = it.positionInRoot().y; if (y < h) { wait = (y.coerceAtLeast(0f) / h * 240).toInt(); seen = true } } }
    return a.asState() to m
}

/** Karten gleiten beim ersten Erscheinen gestaffelt herein. */
fun Modifier.reveal(): Modifier = composed { if (!LocalChrome.current.effects) return@composed Modifier; val (p, m) = rememberAppear(460); m.graphicsLayer { val v = p.value; alpha = v; translationY = (1 - v) * 30.dp.toPx(); val s = .965f + .035f * v; scaleX = s; scaleY = s } }

/** Antippen mit kurzem, federndem Nachgeben. */
fun Modifier.tap(label: String? = null, shape: Shape = CardShape, onClick: () -> Unit): Modifier = composed { val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val fx = LocalChrome.current.effects
    val s by animateFloatAsState(if (down && fx) .965f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tap")
    graphicsLayer { scaleX = s; scaleY = s }.clip(shape).clickable(src, LocalIndication.current, role = Role.Button, onClickLabel = label, onClick = onClick) }

/** Zählt weich zum neuen Wert; ohne Animationen sofort. */
@Composable
fun animatedValue(v: Double?, from: Double = 8.0): Double? { val fx = LocalChrome.current.effects; if (v == null || !fx) return v; val a = remember { Animatable((v - from).toFloat()) }; LaunchedEffect(v) { a.animateTo(v.toFloat(), tween(850, easing = FastOutSlowInEasing)) }; return if (a.isRunning || kotlin.math.abs(a.value - v) > .01) a.value.toDouble() else v }

enum class Sway { WIND, ROCK, SPIN, PULSE, RING }
/** Kleine Dauerbewegung für Symbole. */
fun Modifier.sway(k: Sway, on: Boolean = true): Modifier = composed { val t = LocalTime.current; if (!on || !LocalChrome.current.effects) return@composed Modifier
    graphicsLayer { val x = t.value; when (k) { Sway.WIND -> translationX = sin(x * 2.1f) * 2.2.dp.toPx(); Sway.ROCK -> { transformOrigin = TransformOrigin(.5f, .95f); rotationZ = sin(x * 1.9f) * 7f }; Sway.SPIN -> rotationZ = x * 14f % 360f; Sway.PULSE -> { val s = 1f + .09f * sin(x * 3.6f); scaleX = s; scaleY = s }
        Sway.RING -> { transformOrigin = TransformOrigin(.5f, .05f); val c = x % 4.5f; rotationZ = if (c < 1.1f) sin(c * 24f) * 15f * (1f - c / 1.1f) else 0f } } } }

/** Lichtlauf für Ladeflächen. */
fun Modifier.shimmer(): Modifier = composed { val t = LocalTime.current; if (!LocalChrome.current.effects) return@composed Modifier; drawWithContent { drawContent(); val x = (t.value * .75f % 1.6f - .3f) * size.width; drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x33CFE6FF), Color.Transparent), Offset(x, 0f), Offset(x + size.width * .35f, size.height))) } }

/** Wettersymbol. Bewusst unbewegt: Die Bewegung gehört Himmel und Scheibe, Listen bleiben ruhig lesbar. */
@Composable
fun WxIcon(c: Condition, day: Boolean, size: Dp, cd: String? = null, modifier: Modifier = Modifier) = Img(wxIcon(c, day), size, cd, modifier)

// ---------------------------------------------------------------- Schwebeteilchen
/** Fliegende Schirmchen über der Pusteblume; [n] richtet sich nach der Belastung. */
@Composable
fun SeedDrift(n: Int, modifier: Modifier = Modifier) { if (!LocalChrome.current.effects) return; val time = LocalTime.current; val p = remember { val r = Random(3); FloatArray(160) { r.nextFloat() } }
    Canvas(modifier) { val t = time.value; for (i in 0 until n.coerceAtMost(36)) { val a = p[i * 4]; val sp = .035f + .04f * p[i * 4 + 1]; val q = (t * sp + a) % 1f; val x = size.width * (.22f + q * .95f); val y = size.height * (.62f - .5f * q * (.4f + p[i * 4 + 2]) ) + sin(t * .8f + i) * 6.dp.toPx() + size.height * .2f * (p[i * 4 + 3] - .5f); val r = (3.2f + 3.4f * p[i * 4 + 2]).dp.toPx(); val al = (minOf(q * 5f, (1 - q) * 4f)).coerceIn(0f, 1f) * .85f
        rotate(sin(t * .7f + i * 2f) * 22f, Offset(x, y)) { drawLine(Color(0xFFEFE7CF), Offset(x, y), Offset(x, y + r * 1.7f), 1.1.dp.toPx(), alpha = al); drawCircle(Color(0xFFB89A5E), 1.1.dp.toPx(), Offset(x, y + r * 1.8f), alpha = al); for (k in -3..3) { val g = k * .38f; drawLine(Color.White, Offset(x, y), Offset(x + sin(g) * r, y - cos(g) * r), .7.dp.toPx(), StrokeCap.Round, alpha = al * .8f) } } } } }

/** Leichter Schneefall auf Karten bzw. Glitzern auf liegendem Schnee. */
@Composable
fun SnowDust(falling: Boolean, modifier: Modifier = Modifier, n: Int = 26) { if (!LocalChrome.current.effects) return; val time = LocalTime.current; val p = remember { val r = Random(11); FloatArray(n * 4) { r.nextFloat() } }
    Canvas(modifier) { val t = time.value; for (i in 0 until n) { val z = .5f + p[i * 4 + 2] * .7f; if (falling) { val y = ((p[i * 4 + 1] + t * .09f * z) % 1.06f) * size.height; val x = p[i * 4] * size.width + sin(t * .8f + i) * 7.dp.toPx(); drawCircle(Color.White, 1.7.dp.toPx() * z, Offset(x, y), alpha = .35f + .4f * p[i * 4 + 3]) }
        else { val a = sin(t * (1f + p[i * 4 + 2]) + p[i * 4 + 3] * 6.28f); if (a > .55f) { val o = Offset(p[i * 4] * size.width, size.height * (.72f + .26f * p[i * 4 + 1])); val r = 3.4.dp.toPx() * (a - .55f) / .45f; drawLine(Color.White, o - Offset(r, 0f), o + Offset(r, 0f), 1.dp.toPx(), StrokeCap.Round, alpha = .9f); drawLine(Color.White, o - Offset(0f, r), o + Offset(0f, r), 1.dp.toPx(), StrokeCap.Round, alpha = .9f) } } } } }
