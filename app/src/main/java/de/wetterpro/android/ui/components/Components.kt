package de.wetterpro.android.ui.components

import de.wetterpro.android.ui.hero.Backdrop
import de.wetterpro.android.ui.hero.BackdropView
import de.wetterpro.android.ui.fx.LiveSky
import de.wetterpro.android.ui.fx.SkyState
import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.wetterpro.android.R
import de.wetterpro.android.ui.theme.Figtree
import de.wetterpro.android.ui.theme.LocalWp
import de.wetterpro.android.ui.theme.OnScene
import de.wetterpro.android.ui.theme.OnSceneSub

val CardShape = RoundedCornerShape(18.dp)
val T: Typography @Composable get() = MaterialTheme.typography

@Composable
fun Ic(@DrawableRes id: Int, tint: Color = LocalWp.current.text, size: Dp = 22.dp, cd: String? = null, modifier: Modifier = Modifier) = Icon(painterResource(id), cd, modifier.size(size), tint)
@Composable
fun Img(@DrawableRes id: Int, size: Dp, cd: String? = null, modifier: Modifier = Modifier) = Image(painterResource(id), cd, modifier.size(size))

/** Glaskarte der Designvorlage: transparenter Verlauf, feine helle Kontur. */
@Composable
fun Glass(modifier: Modifier = Modifier, shape: Shape = CardShape, onClick: (() -> Unit)? = null, accent: Color? = null, padding: PaddingValues = PaddingValues(14.dp), content: @Composable ColumnScope.() -> Unit) {
    val c = LocalWp.current
    Column(modifier.reveal().then(if (onClick != null) Modifier.tap(shape = shape, onClick = onClick) else Modifier).clip(shape).background(c.card).then(if (accent != null) Modifier.background(Brush.linearGradient(listOf(accent.copy(alpha = .30f), Color.Transparent), Offset.Zero, Offset(420f, 420f))) else Modifier).border(1.dp, c.border, shape).padding(padding), content = content)
}

/** Dichte Tabellen: Schriftvergrößerung wird auf ein noch darstellbares Maß begrenzt. */
@Composable
fun Dense(max: Float = 1.15f, content: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(max)), content = content) }

/**
 * Passt dichte Bereiche an schmale Displays und große Schrift an, damit Werte nie ohne Einheit abgeschnitten werden:
 * [base] = Breite, ab der alles normal passt. Der Inhalt erfährt über den Parameter, ob er kompakt zeichnen soll.
 */
@Composable
fun Fit(base: Dp, max: Float = 1.15f, min: Float = .80f, content: @Composable (compact: Boolean) -> Unit) = BoxWithConstraints { val d = LocalDensity.current; val fs = d.fontScale.coerceAtMost(max); val k = (maxWidth / (base * fs)); CompositionLocalProvider(LocalDensity provides Density(d.density * k.coerceIn(min, 1f), fs)) { content(k < .97f) } }

@Composable
fun SectionHead(title: String, @DrawableRes icon: Int? = null, action: String? = null, tint: Color = LocalWp.current.text, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = action ?: "Öffnen", onClick = onClick) else Modifier).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Ic(icon, tint, 22.dp); Spacer(Modifier.width(10.dp)) }
        Text(title, style = T.titleMedium, color = LocalWp.current.text, modifier = Modifier.weight(1f).semantics { heading() })
        if (action != null) Text(action, style = T.labelLarge, color = LocalWp.current.sub)
        if (onClick != null) Ic(R.drawable.ic_chevron_right, LocalWp.current.sub, 20.dp)
    }
}

@Composable
fun VLine(h: Dp) = Box(Modifier.width(1.dp).height(h).background(LocalWp.current.divider))
@Composable
fun HLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(LocalWp.current.divider))

@Composable
fun Logo(accent: Color, italic: Boolean = false) {
    val d0 = LocalDensity.current; val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 380
    CompositionLocalProvider(LocalDensity provides Density(d0.density * if (narrow) .80f else 1f, d0.fontScale)) { Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "WetterPro" }) {
        Image(painterResource(R.drawable.ic_logo), null, Modifier.size(42.dp, 31.dp)); Spacer(Modifier.width(7.dp))
        Dense(1f) { Text(buildAnnotatedString { append("Wetter"); withStyle(SpanStyle(color = accent, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal)) { append("Pro") } }, fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = OnScene, maxLines = 1) }
    } }
}

@Composable
fun TopIcon(@DrawableRes id: Int, cd: String, dot: Color? = null, tint: Color = OnScene, onClick: () -> Unit) = IconButton(onClick, Modifier.size(44.dp)) { Box { Ic(id, tint, 25.dp, cd); if (dot != null) Box(Modifier.align(Alignment.TopEnd).offset(2.dp, (-2).dp).size(9.dp).clip(CircleShape).background(dot)) } }

data class Chrome(val menu: () -> Unit, val alerts: () -> Unit, val settings: () -> Unit, val back: () -> Unit, val places: () -> Unit, val hasAlert: Boolean, val bottomInset: Dp, val place: String, val effects: Boolean, val full: Boolean = effects)
val LocalChrome = staticCompositionLocalOf { Chrome({}, {}, {}, {}, {}, false, 0.dp, "", false) }

@Composable
fun BrandBar(accent: Color, italic: Boolean = false) { val ch = LocalChrome.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(52.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { TopIcon(R.drawable.ic_menu, "Menü öffnen", onClick = ch.menu) }
        Box(Modifier.align(Alignment.Center)) { Logo(accent, italic) }
        Row(Modifier.align(Alignment.CenterEnd)) { Box(Modifier.sway(Sway.RING, ch.hasAlert)) { TopIcon(R.drawable.ic_bell, if (ch.hasAlert) "Wetterwarnungen, aktive Warnung vorhanden" else "Wetterwarnungen", if (ch.hasAlert) accent else null, onClick = ch.alerts) }; TopIcon(R.drawable.ic_settings, "Einstellungen", onClick = ch.settings) }
    }
}
@Composable
fun BackBar(title: String, trailing: @Composable RowScope.() -> Unit = {}) { val ch = LocalChrome.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) { TopIcon(R.drawable.ic_arrow_left, "Zurück", onClick = ch.back); Spacer(Modifier.width(6.dp)); Text(title, style = T.headlineSmall, color = OnScene, modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis); trailing() }
}

@Composable
fun PlacePicker(modifier: Modifier = Modifier, small: Boolean = false) { val ch = LocalChrome.current
    Row(modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Ort wechseln", onClick = ch.places).heightIn(min = 44.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_map_pin, OnScene, if (small) 19.dp else 21.dp); Spacer(Modifier.width(7.dp)); Text(ch.place, style = if (small) T.titleMedium else T.titleLarge, color = OnScene, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); Spacer(Modifier.width(5.dp)); Ic(R.drawable.ic_chevron_down, OnScene, 19.dp)
    }
}

/** Seitenrahmen: Landschaftskopf mit Verlauf in den Seitenhintergrund, scrollender Inhalt, Maximalbreite für Tablets. */
@Composable
fun Page(@DrawableRes scene: Int, sceneHeight: Dp, top: @Composable () -> Unit, dim: Float = 0f, effects: (@Composable BoxScope.(Boolean) -> Unit)? = null, sky: SkyState? = null, backdrop: Backdrop? = null, focusY: Float = 1f, onRefresh: (() -> Unit)? = null, refreshing: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalWp.current; val scroll = rememberScrollState(); val ch = LocalChrome.current
    val scenePx = with(LocalDensity.current) { sceneHeight.toPx() }; val sceneVisible by remember(scenePx) { derivedStateOf { scroll.value < scenePx * 1.1f } }; val clock = LocalTime.current
    var live by remember { mutableStateOf(false) }
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(c.bg).drawBehind { drawRect(Brush.radialGradient(listOf(c.bgGlow.copy(alpha = if (c.light) .5f else .30f), Color.Transparent), Offset(size.width / 2, size.height * .80f), size.width * .9f)) }) {
            Box(Modifier.fillMaxWidth().height(sceneHeight).graphicsLayer { translationY = -scroll.value * .55f; alpha = (1f - scroll.value / (size.height * 1.15f)).coerceIn(0f, 1f); clip = true }) {
                // Langsame Kamerafahrt; Bild und Effekte bewegen sich gemeinsam
                Box(Modifier.fillMaxSize().then(if (ch.effects && sceneVisible) Modifier.graphicsLayer { val z = 1.025f + .025f * kotlin.math.sin(clock.value * .12f); scaleX = z; scaleY = z; transformOrigin = TransformOrigin(.5f, .8f) } else Modifier)) {
                if (backdrop != null) BackdropView(backdrop, ch.effects) else Image(painterResource(scene), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, focusY), colorFilter = if (dim > 0) ColorFilter.tint(Color(0xFF0A1430).copy(alpha = dim), BlendMode.SrcAtop) else null)
                // Live berechneter Himmel über dem festen Bild; das Bild bleibt als Reserve darunter
                if (sky != null && ch.effects) { LiveSky(if (ch.full) sky else sky.copy(fps = 20, detail = .75f), sceneVisible, onReady = { live = it }); if (dim > 0 && live) Box(Modifier.fillMaxSize().background(Color(0xFF0A1430).copy(alpha = dim))) }
                if (effects != null && sceneVisible) effects(live && sky != null && ch.effects) }
                Box(Modifier.fillMaxSize().drawWithContent {
                    drawRect(Brush.verticalGradient(listOf(Color(0xA6040C1E), Color(0x33040C1E), Color.Transparent), 0f, size.height * .45f)); drawRect(Brush.horizontalGradient(listOf(Color(0x8C040C1E), Color.Transparent), 0f, size.width * .62f))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, c.bg.copy(alpha = .45f), c.bg), size.height * if (backdrop != null) .82f else .76f, size.height * if (backdrop != null) .965f else 1f)) })
            }
            Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = 680.dp).fillMaxWidth()) { top() }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = ch.bottomInset + 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
                }
            }
        }
    }
    if (onRefresh != null) { val st = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState(); androidx.compose.material3.pulltorefresh.PullToRefreshBox(refreshing, onRefresh, state = st, indicator = { androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(st, refreshing, Modifier.align(Alignment.TopCenter).statusBarsPadding(), containerColor = c.cardSolid, color = c.blue) }) { body() } } else body()
}

@Composable
fun PageTitle(@DrawableRes icon: Int, title: String, sub: String, tint: Color, trailing: (@Composable () -> Unit)? = null) = BoxWithConstraints(Modifier.fillMaxWidth()) { val limit = if (title.length > 11) 440.dp else 350.dp; val usable = maxWidth / LocalDensity.current.fontScale; val stack = trailing != null && usable < limit; Column { if (stack) trailing?.invoke(); Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Ic(icon, tint, 42.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(title, style = T.headlineMedium, color = OnScene, modifier = Modifier.semantics { heading() }); Text(sub, style = T.bodyMedium, color = OnSceneSub) }; if (trailing != null && !stack) { Spacer(Modifier.width(8.dp)); Box(Modifier.widthIn(max = 150.dp)) { trailing() } }
} } }

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, accent: Color = LocalWp.current.blue, onClick: () -> Unit) { val c = LocalWp.current; val sh = RoundedCornerShape(11.dp)
    Row(modifier.clip(sh).background(if (selected) Brush.verticalGradient(listOf(accent, accent.copy(red = accent.red * .5f, green = accent.green * .62f, blue = accent.blue * .82f))) else SolidColor(c.field)).border(1.dp, if (selected) Color(0x99CFE8FF) else c.divider, sh).selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 7.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val col = if (selected) Color.White else c.text; if (icon != null) { Ic(icon, col, 17.dp); Spacer(Modifier.width(5.dp)) }; Text(text, style = T.labelLarge, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
@Composable
fun <X> ChipRow(items: List<X>, sel: X, label: (X) -> String, icon: (X) -> Int? = { null }, onPick: (X) -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items.forEach { Chip(label(it), it == sel, Modifier.weight(1f, true), icon(it)) { onPick(it) } } }

/** Schieberegler der Vorlage: runder weißer Knopf, schmale Leiste. */
@Composable
fun WpSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, steps: Int, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true) { val c = LocalWp.current
    val col = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = color, inactiveTrackColor = c.divider, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)
    Slider(value, onChange, modifier, enabled = enabled, valueRange = range, steps = steps, colors = col, thumb = { Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White).border(if (c.light) 1.5.dp else 0.dp, if (c.light) color else Color.Transparent, CircleShape)) },
        track = { SliderDefaults.Track(it, Modifier.height(5.dp), colors = col, enabled = enabled, drawStopIndicator = null, drawTick = { _, _ -> }, thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp) })
}
@Composable
fun SwitchRow(@DrawableRes icon: Int, title: String, on: Boolean, sub: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) { val c = LocalWp.current
    Row(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).heightIn(min = 50.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Ic(icon, c.text, 22.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, style = T.bodyLarge, color = c.text); if (sub != null) Text(sub, style = T.bodySmall, color = c.sub) }; Spacer(Modifier.width(10.dp))
        Switch(on, null, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF0E9BFF), checkedThumbColor = Color.White, uncheckedTrackColor = c.field, uncheckedThumbColor = c.sub, uncheckedBorderColor = c.sub)) }
}
@Composable
fun LinkRow(@DrawableRes icon: Int, title: String, sub: String? = null, value: String? = null, tint: Color = LocalWp.current.text, onClick: () -> Unit) { val c = LocalWp.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Ic(icon, tint, 22.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, style = T.bodyLarge, color = c.text); if (sub != null) Text(sub, style = T.bodySmall, color = c.sub) }; if (value != null) Text(value, style = T.bodyMedium, color = c.sub, modifier = Modifier.padding(horizontal = 6.dp)); Ic(R.drawable.ic_chevron_right, c.sub, 19.dp) }
}
@Composable
fun Note(text: String, @DrawableRes icon: Int = R.drawable.ic_info, modifier: Modifier = Modifier, color: Color = LocalWp.current.sub) = Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) { Ic(icon, color, 15.dp, modifier = Modifier.padding(top = 1.dp)); Spacer(Modifier.width(8.dp)); Text(text, style = T.bodySmall, color = color) }

@Composable
fun EmptyCard(title: String, text: String, @DrawableRes icon: Int = R.drawable.ic_cloud_off, action: String? = null, onAction: () -> Unit = {}) = Glass(Modifier.fillMaxWidth(), padding = PaddingValues(22.dp)) { val c = LocalWp.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Ic(icon, c.sub, 36.dp); Spacer(Modifier.height(10.dp)); Text(title, style = T.titleMedium, color = c.text); Spacer(Modifier.height(4.dp)); Text(text, style = T.bodyMedium, color = c.sub, textAlign = androidx.compose.ui.text.style.TextAlign.Center); if (action != null) { Spacer(Modifier.height(14.dp)); Chip(action, true, onClick = onAction) } }
}
