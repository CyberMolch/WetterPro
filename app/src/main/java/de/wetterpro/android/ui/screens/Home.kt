package de.wetterpro.android.ui.screens

import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import de.wetterpro.android.ui.hero.*
import de.wetterpro.android.ui.fx.Demo
import de.wetterpro.android.ui.fx.SkyState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.remote.FORECAST_DAYS
import de.wetterpro.android.data.settings.HomeCard
import de.wetterpro.android.domain.*
import de.wetterpro.android.graph
import de.wetterpro.android.ui.AppState
import de.wetterpro.android.ui.LoadState
import de.wetterpro.android.ui.MainViewModel
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.map.*
import de.wetterpro.android.ui.theme.*

fun Pollen.overall(i: Int, types: Set<PollenType>): PollenValue? = days.getOrNull(i)?.values?.filterKeys { it in types }?.values?.maxByOrNull { it.level.ordinal * 10 + it.segments }
fun Pollen.today(zone: String, types: Set<PollenType>): PollenValue? { val t = Dates.today(zone); return days.indexOfFirst { it.epochDay == t }.takeIf { it >= 0 }?.let { overall(it, types) } }
val PollenScale = PollenLevel.entries.map { it.color }
fun PollenValue.pos(): Float = (level.ordinal + .5f) / 5f
/** Schneehöhe für die Kurzanzeige: Messwert vor Modellwert. */
fun Snow.shown(): Pair<Double?, Boolean> = local?.depth?.let { it to true } ?: (modelDepth to false)
fun Snow.dayDepth(d: Long) = forecast.firstOrNull { it.epochDay == d }?.depth

@Composable
fun HomeScreen(st: AppState, load: LoadState, vm: MainViewModel, go: (String) -> Unit) {
    val w = st.data.weather; val f = remember(st.settings) { Fmt(st.settings) }; val c = LocalWp.current; val demo by vm.demo.collectAsStateWithLifecycle(); val ch = LocalChrome.current; val cur = w?.current; val dyn = st.settings.dynamicBackground
    // Tageszeit, Landschaft und Wetter bestimmen das Bild; die Uhr läuft mit, der Wechsel kommt also auch bei geöffneter App
    val now = rememberNow() / 1000; val lat = st.place?.lat ?: 51.0; val lon = st.place?.lon ?: 10.0; val real = remember(w, now / 30, lat, lon) { lightAt(w, lat, lon, now) }; val light = demo?.light() ?: real
    val spec = demo?.let { SceneSpec(it.scene, it == Demo.NACHT) } ?: sceneOf(w?.let { it.copy(current = it.current.copy(isDay = real.day)) }, dyn, now)
    val land = st.data.terrain?.takeIf { t -> st.place != null && t.fits(lat, lon) }?.type
    val art = demo?.let { heroFor(it.hour(), it.light().day) } ?: cur?.let { heroFor(it, real.day) }; var lamp by remember(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp) { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    val known = demo != null || cur != null && (cur.cond != Condition.UNKNOWN || !dyn)
    val back = (if (demo == null && !dyn) backdrop(land, Condition.PARTLY, Light(Phase.DAY, true, 0f, 0f), false, spec.scene) else backdrop(if (known) land else null, demo?.hour()?.cond ?: cur?.cond ?: Condition.UNKNOWN, light, demo?.snowy ?: snowCover(st.data.snow), spec.scene)).let { b -> lamp?.let { b.copy(lampX = it.x, lampY = it.y) } ?: b }
    // Ohne Wetterdaten bleibt es beim neutralen Verlauf: keine erfundenen Wolken
    val sky = if (!known) null else demo?.let { SkyState(it.scene, it.cloud, it.wind, 250.0, photo = back) } ?: SkyState(spec.scene, if (dyn) cur?.cloud else null, cur?.wind, cur?.windDir, photo = back)
    Page(spec.scene.res, 416.dp, { BrandBar(Color(0xFF22A6FF)) }, sky = sky, backdrop = back, effects = if (!known) null else ({ live -> SceneEffects(spec, ch.effects, wind = cur?.wind, windDir = cur?.windDir, live = live) }), focusY = 1f, onRefresh = { vm.refresh(true) }, refreshing = load.loading) {
        val zone = w?.zone ?: java.time.ZoneId.systemDefault().id
        Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { PlacePicker() }; Spacer(Modifier.width(8.dp)); Ic(R.drawable.ic_calendar, OnScene, 21.dp); Spacer(Modifier.width(8.dp)); val t = Dates.today(zone); Text("${Dates.wday(t)}, ${Dates.short(t)}", style = T.bodyLarge, color = OnScene, maxLines = 1) }
        if (w != null || load.loading) UpdatedLine(w, load.loading) { vm.refresh(true) }
        }
        Hero(st, f, ch.effects, art, real.day) { lamp = it }
        Banners(st, load, go)
        if (w == null) { if (!load.loading) EmptyCard("Noch keine Wetterdaten", load.errors.firstOrNull() ?: "Die Wetterdaten für ${st.place?.name ?: "diesen Ort"} wurden noch nicht geladen.", action = "Erneut laden") { vm.refresh(true) } else { Glass(Modifier.fillMaxWidth().height(96.dp).shimmer()) { Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Wetterdaten werden geladen …", style = T.bodyLarge, color = c.sub) } }; repeat(2) { Glass(Modifier.fillMaxWidth().height(150.dp).shimmer()) {} } }; return@Page }
        MetricStrip(w, f, HomeCard.UV in st.settings.home) { go("details") }
        val showP = HomeCard.POLLEN in st.settings.home; val showS = HomeCard.SNOW in st.settings.home
        if (showP || showS) Fit(370.dp, min = .78f) { tight -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (showP) PollenCard(st, tight, Modifier.weight(1f).fillMaxHeight()) { go("pollen") }; if (showS) SnowCard(st, f, tight, Modifier.weight(1f).fillMaxHeight()) { go("snow") } } }
        if (HomeCard.HOURLY in st.settings.home) HourlyCard(w, f) { go("hourly") }
        FiveDays(st, w, f, go)
        if (HomeCard.DETAILS in st.settings.home) DetailGrid(st, w, f) { go("details") }
        if (HomeCard.RADAR in st.settings.home || HomeCard.MAPS in st.settings.home) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (HomeCard.RADAR in st.settings.home) MiniRadar(st, Modifier.weight(1f)) { go("radar") }
            if (HomeCard.MAPS in st.settings.home) ImageCard("Wetterkarten", "8 Ebenen", R.drawable.map_temp, R.drawable.ic_layers, Modifier.weight(1f)) { go("maps") }
        }
        if (HomeCard.MOUNTAIN in st.settings.home) st.data.snow?.let { MountainCard(it, f) { go("snow") } }
        Footer(st, w)
    }
}

/** Aktuelle Zeit, die sich alle 15 Sekunden und sofort bei Rückkehr in die App erneuert; ruht im Hintergrund. */
@Composable
fun rememberNow(): Long { val o = LocalLifecycleOwner.current; var now by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(o) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { now = System.currentTimeMillis(); delay(15_000) } } }; return now }

/** Zeigt, wann die Wetterdaten zuletzt geladen wurden. Antippen lädt neu. */
@Composable
fun UpdatedLine(w: Weather?, loading: Boolean, onRefresh: () -> Unit) { val tick = rememberNow(); val ms = w?.fetchedAt; val now = maxOf(tick, ms ?: 0L); val clock = LocalTime.current; val fx = LocalChrome.current.effects
    val old = ms != null && now - ms > 3 * 3600_000L; val col = if (old && !loading) Color(0xFFFFC56B) else OnSceneSub
    val text = if (loading) "Wird aktualisiert …" else "Aktualisiert: ${Dates.stamp(ms ?: 0L, now)} · ${Dates.ago(ms ?: 0L, now)}"
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = !loading, role = Role.Button, onClickLabel = "Jetzt aktualisieren", onClick = onRefresh).padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(R.drawable.ic_refresh_cw, col, 15.dp, modifier = if (loading && fx) Modifier.graphicsLayer { rotationZ = clock.value * 300f % 360f } else Modifier); Spacer(Modifier.width(7.dp)); Text(text, style = T.bodySmall, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/**
 * Platz für die Wetterillustration aus den gemessenen Texten: möglichst an der gewohnten Stelle neben der Temperatur, aber nie über Text oder Sonnenzeiten.
 * Reicht die Lücke auf schmalen Geräten nicht, steht sie unter den Sonnenzeiten. Ergebnis: Breite, x, y.
 */
@Composable
internal fun heroSpot(a: HeroArtwork, max: Dp, temp: String, label: String, feels: String, sun: String): Triple<Dp, Dp, Dp> { val m = rememberTextMeasurer(); val d = LocalDensity.current; val big = Density(d.density, d.fontScale.coerceAtMost(1.1f)); val (big1, lab, fe, su) = listOf(m.measure(temp, T.displayLarge, density = big, maxLines = 1), m.measure(label, T.titleLarge), m.measure(feels, T.bodyLarge), m.measure(sun, T.labelLarge)).map { with(d) { DpSize(it.size.width.toDp(), it.size.height.toDp()) } }
    val tr = 4.dp + big1.width + 4.dp; val top = big1.height + 2.dp; val lr = 4.dp + lab.width + 6.dp; val bl = max + 12.dp - (12 + 20 + 8 + 16).dp - su.width - 3.dp; val bb = 34.dp + 28.dp + maxOf(20.dp, su.height) * 2
    val b = a.box; val vw = b[2] - b[0]; val want = (max * .45f).coerceIn(110.dp, 240.dp) * 1.1f; val beside = minOf(want, (bl - tr) / vw); val h = (190.dp - bb - 8.dp) / (b[3] - b[1]) / .8f; val below = minOf(want, h, (max - maxOf(lr, 4.dp + fe.width + 8.dp)) / vw)
    if (beside < want * .62f && below > beside) return Triple(below, max - below * b[2], bb + 6.dp - below * .8f * b[1])
    fun at(w: Dp, left: Dp) = ((max - w) / 2 + 4.dp).coerceIn(left - w * b[0], maxOf(left - w * b[0], bl - w * b[2]))
    val x = at(beside, tr); if (lr <= x + beside * b[0]) return Triple(beside, x, 2.dp)
    if (lr + beside * vw <= bl) return Triple(beside, at(beside, lr), 2.dp)   // breites Display: neben den langen Wettertext
    val w = minOf(beside, (top + 24.dp) / (b[3] - b[1]) / .8f); return Triple(w, at(w, tr), minOf(2.dp, top - w * .8f * b[3])) }

@Composable
private fun Hero(st: AppState, f: Fmt, animate: Boolean, picture: HeroArtwork?, isDay: Boolean, onLamp: (androidx.compose.ui.geometry.Offset) -> Unit) { val w = st.data.weather; val cur = w?.current; val day = w?.days?.firstOrNull { it.epochDay == Dates.today(w.zone) }
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 190.dp)) {
        if (picture != null) { val (w0, x, y) = heroSpot(picture, maxWidth, f.t(cur?.temp), cur?.cond?.label(isDay) ?: "–", "Gefühlt wie ${f.t(cur?.feels)}", Dates.time(day?.sunrise, w?.zone ?: "Europe/Berlin") + " Uhr"); HeroPicture(picture, animate, Modifier.align(Alignment.TopStart).offset(x, y), w0, onLamp) } else HeroPicture(null, animate, Modifier.align(Alignment.TopCenter).offset(y = 2.dp), 160.dp, onLamp)
        Column(Modifier.align(Alignment.TopStart).padding(start = 4.dp).clearAndSetSemantics { if (cur != null) contentDescription = "Aktuell ${f.tUnit(cur.temp)}, ${cur.cond.label(isDay)}, gefühlt ${f.tUnit(cur.feels)}, Höchstwert ${f.t(day?.tMax)}, Tiefstwert ${f.t(day?.tMin)}" }) {
            Dense(1.1f) { Text(f.t(animatedValue(cur?.temp)), style = T.displayLarge, color = OnScene, maxLines = 1) }
            Text(cur?.cond?.label(isDay) ?: "–", style = T.titleLarge, color = OnScene); Spacer(Modifier.height(2.dp))
            Text("Gefühlt wie ${f.t(cur?.feels)}", style = T.bodyLarge, color = OnSceneSub); Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_arrow_up_right, Color(0xFFFFB04A), 15.dp); Text(" ${f.t(day?.tMax)}", style = T.titleSmall, color = OnScene); Spacer(Modifier.width(12.dp)); Ic(R.drawable.ic_arrow_down_right, Color(0xFF7CC8FF), 15.dp); Text(" ${f.t(day?.tMin)}", style = T.titleSmall, color = OnScene) }
        }
        if (w != null) Column(Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = 34.dp).clip(RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)).background(Brush.verticalGradient(listOf(Color(0x8A2A3B63), Color(0x8A1B2A4C)))).border(1.dp, Color(0x40C6DAFF), RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)).padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(R.drawable.ic_sunrise, day?.sunrise, "Sonnenaufgang"), Triple(R.drawable.ic_sunset, day?.sunset, "Sonnenuntergang")).forEach { (i, t, d) -> Row(Modifier.semantics(true) { contentDescription = "$d ${Dates.time(t, w.zone)}" }, verticalAlignment = Alignment.CenterVertically) { Ic(i, Color(0xFFFFC62E), 20.dp); Spacer(Modifier.width(8.dp)); Text(Dates.time(t, w.zone) + if (t != null) " Uhr" else "", style = T.labelLarge, color = OnScene) } }
        }
    }
}

@Composable
fun Banners(st: AppState, load: LoadState, go: (String) -> Unit) { val c = LocalWp.current
    st.data.alerts?.active()?.firstOrNull()?.let { a -> val n = st.data.alerts.active().size; val col = alertColor(a.level)
        Row(Modifier.fillMaxWidth().reveal().clip(CardShape).background(Color(0xE0101E36)).background(Brush.horizontalGradient(listOf(col.copy(alpha = .34f), col.copy(alpha = .06f)))).border(1.dp, col.copy(alpha = .6f), CardShape).clickable(role = Role.Button) { go("alerts") }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(R.drawable.ic_triangle_alert, col, 24.dp, modifier = Modifier.sway(Sway.PULSE)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(a.headline, style = T.titleSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("Stufe ${a.level} von 4" + (a.expires?.let { " · bis ${Dates.until(it, st.data.weather?.zone ?: "Europe/Berlin")}" } ?: "") + if (n > 1) " · $n Warnungen" else "", style = T.bodySmall, color = Color(0xFFD5E0EF)) }; Ic(R.drawable.ic_chevron_right, Color.White, 20.dp) } }
    val w = st.data.weather
    val msg = if (load.errors.isNotEmpty() && w != null) load.errors.first() else if (w?.fallbackFor != null) "Der gewählte Anbieter war nicht erreichbar oder deckt diesen Ort nicht ab. Ersatz: ${providerName(w.provider)}." else if (w != null && !load.loading && System.currentTimeMillis() - w.fetchedAt > 3 * 3600_000L) "Diese Wetterdaten sind älter als 3 Stunden." else null
    if (msg != null) Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_cloud_off, c.amber, 20.dp); Spacer(Modifier.width(12.dp)); Column { Text(msg, style = T.bodyMedium, color = c.text); if (w != null) Text(if (load.errors.isNotEmpty()) "Gespeicherte Daten, Stand: ${Dates.ago(w.fetchedAt)}" else "Stand: ${Dates.ago(w.fetchedAt)}", style = T.bodySmall, color = c.sub) } } }
}
fun providerName(id: String) = when (id) { "dwd-icon" -> "DWD ICON"; "brightsky" -> "DWD (Bright Sky)"; "met-norway" -> "MET Norway"; else -> "Open-Meteo" }

@Composable
private fun MetricStrip(w: Weather, f: Fmt, uv: Boolean, onClick: () -> Unit) { val c = LocalWp.current; val h = w.current; val d = w.days.firstOrNull { it.epochDay == Dates.today(w.zone) }
    val items = buildList { add(Triple(R.drawable.ic_wind, f.wind(h.wind), Meteo.dir(h.windDir) ?: NA)); add(Triple(R.drawable.ic_umbrella, f.pct(h.precipProb ?: d?.precipProb), "Regen")); if (uv) add(Triple(R.drawable.ic_sun, if (h.uv == null) NA else "UV ${f.uv(h.uv)}", if (h.uv == null) "UV-Index" else Meteo.uvLabel(h.uv))) else add(Triple(R.drawable.ic_droplet, f.pct(h.humidity), "Feuchte")); add(Triple(R.drawable.ic_gauge, f.press(h.pressure), "Luftdruck")) }
    Glass(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(horizontal = 8.dp, vertical = 13.dp)) { Fit(362.dp, min = .74f) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { items.forEachIndexed { i, (ic, a, b) -> if (i > 0) VLine(32.dp); Row(Modifier.weight(if (i == 3) 1.22f else if (i == 0) 1.1f else 1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Ic(ic, if (c.light) c.blue else Color(0xFFD7E6FA), 25.dp, modifier = when (ic) { R.drawable.ic_wind -> Modifier.sway(Sway.WIND, (h.wind ?: 0.0) >= 3); R.drawable.ic_sun -> Modifier.sway(Sway.SPIN, (h.uv ?: 0.0) >= .5); R.drawable.ic_umbrella -> Modifier.sway(Sway.ROCK, (h.precipProb ?: 0.0) >= 40); else -> Modifier }); Spacer(Modifier.width(6.dp)); Column { Text(a, fontSize = 12.5.sp, style = T.titleSmall, color = c.text, maxLines = 1); Text(b, style = T.labelSmall, color = c.sub, maxLines = 1) } } } } } }
}

@Composable
private fun PollenCard(st: AppState, tight: Boolean, m: Modifier, onClick: () -> Unit) { val c = LocalWp.current; val p = st.data.pollen; val v = p?.today(st.data.weather?.zone ?: "Europe/Berlin", st.settings.pollenTypes)
    Glass(m, onClick = onClick, padding = PaddingValues(12.dp)) { Row { Ic(R.drawable.ic_leaf, v?.level?.color ?: c.sub, 32.dp, modifier = Modifier.padding(top = 4.dp).sway(Sway.ROCK, (v?.segments ?: 0) > 0)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("Pollenbelastung", style = T.labelMedium, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(v?.level?.de ?: if (p == null) "…" else NA, style = T.headlineSmall, color = c.text, maxLines = 1) }; if (!tight) Ic(R.drawable.ic_info, c.sub, 18.dp) }
        Spacer(Modifier.weight(1f).heightIn(min = 8.dp)); ScaleBar(v?.pos(), PollenScale, "Pollenskala: ${v?.level?.de ?: "nicht verfügbar"}") }
}

@Composable
private fun SnowCard(st: AppState, f: Fmt, tight: Boolean, m: Modifier, onClick: () -> Unit) { val s = st.data.snow; val (d, measured) = s?.shown() ?: (null to false); val c = LocalWp.current
    Box(m.reveal().tap(onClick = onClick).clip(CardShape).background(c.card).border(1.dp, c.border, CardShape)) {
        Image(painterResource(R.drawable.bg_winter), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alignment = BiasAlign(.6f, .78f)); Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xF01B4676), Color(0xA01C4A80), Color(0x331C4A80)))))
        // Schneefall nur, wenn in den nächsten 24 Stunden wirklich Neuschnee erwartet wird
        if ((s?.expected24h ?: 0.0) >= .1) SnowDust(true, Modifier.matchParentSize())
        Column(Modifier.padding(12.dp).heightIn(min = 84.dp)) { Row { Ic(R.drawable.ic_snowflake, Color(0xFF8FE8FF), 34.dp, modifier = Modifier.padding(top = 4.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("Schneehöhe", style = T.labelMedium, color = Color(0xFFDCEBFB), maxLines = 1); Text(if (s == null) "…" else f.snow(d), style = T.headlineSmall, color = Color.White, maxLines = 1) }; if (!tight) Ic(R.drawable.ic_info, Color(0xFFDCEBFB), 18.dp) }
            Spacer(Modifier.weight(1f)); if (s != null) Text(if (d == null) "keine Daten" else if (measured) "gemessen" else "Modellwert", style = T.labelSmall, color = Color(0xFFDCEBFB)) }
    }
}
private fun BiasAlign(h: Float, v: Float) = androidx.compose.ui.BiasAlignment(h, v)

@Composable
fun FiveDays(st: AppState, w: Weather, f: Fmt, go: (String) -> Unit, title: String = "5-Tage-Vorhersage", season: Long = Dates.today(w.zone)) { val c = LocalWp.current; val t = Dates.today(w.zone); val days = w.days.filter { it.epochDay >= t }.take(FORECAST_DAYS); val lat = st.place?.lat ?: 50.0; val showP = Seasons.pollen(season, lat); val showS = Seasons.snow(season, lat)
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { SectionHead(title, action = "Details") { go("forecast") } }
        Fit(384.dp) { tight -> Column { days.forEach { d -> val po = st.data.pollen?.let { p -> p.days.indexOfFirst { it.epochDay == d.epochDay }.takeIf { it >= 0 }?.let { p.overall(it, st.settings.pollenTypes) } }; val sn = st.data.snow?.dayDepth(d.epochDay); HLine()
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Tagesprognose öffnen") { go("day/${d.epochDay}") }.semantics(true) { contentDescription = "${Dates.wdayLong(d.epochDay)}, ${d.cond.label(true)}, ${f.t(d.tMin)} bis ${f.t(d.tMax)}, Regen ${f.pct(d.precipProb)}, ${f.rain(d.precip)}, Wind ${f.wind(d.wind)} ${Meteo.dir(d.windDir) ?: ""}" + (if (showP) ", Pollen ${po?.level?.de ?: "nicht verfügbar"}" else "") + if (showS) ", Schneehöhe ${f.snow(sn)}" else "" }.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp).clearSem(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.12f)) { Text(if (d.epochDay == t) "Heute" else Dates.wday(d.epochDay), style = T.titleSmall, color = c.text, maxLines = 1); Text(Dates.short(d.epochDay), style = T.labelSmall, color = c.sub, maxLines = 1) }
                WxIcon(d.cond, true, if (tight) 31.dp else 37.dp); Text(if (tight) "${f.t(d.tMin)}/${f.t(d.tMax)}" else "${f.t(d.tMin)} / ${f.t(d.tMax)}", Modifier.weight(1.62f), style = T.labelLarge, color = c.text, textAlign = TextAlign.Center, maxLines = 1)
                Row(Modifier.weight(1.66f), verticalAlignment = Alignment.CenterVertically) { if (!tight) { Ic(R.drawable.ic_umbrella, if (c.light) c.blue else Color(0xFF86CFFF), 17.dp); Spacer(Modifier.width(3.dp)) }; ; Column { Text(f.pct(d.precipProb), style = T.labelSmall, color = if (tight && !c.light) Color(0xFF9FD8FF) else c.text, maxLines = 1); Text(f.rain(d.precip), style = T.labelSmall, color = c.sub, maxLines = 1) } }; VLine(30.dp); Spacer(Modifier.width(if (tight) 3.dp else 5.dp))
                Row(Modifier.weight(1.62f), verticalAlignment = Alignment.CenterVertically) { if (!tight) { Ic(R.drawable.ic_wind, c.sub, 17.dp); Spacer(Modifier.width(4.dp)) }; Column { Text(f.wind(d.wind), style = T.labelSmall, color = c.text, maxLines = 1); Text(Meteo.dir(d.windDir) ?: NA, style = T.labelSmall, color = c.sub) } }
                if (showP) { VLine(30.dp); Column(Modifier.weight(1.15f), horizontalAlignment = Alignment.CenterHorizontally) { Ic(R.drawable.ic_leaf, po?.level?.color ?: c.sub, 17.dp); Text(po?.level?.de ?: NA, style = T.labelSmall.copy(lineHeight = 12.sp), color = if (po == null) c.sub else c.text, maxLines = 2, textAlign = TextAlign.Center) } }
                if (showS) { VLine(30.dp); Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Ic(R.drawable.ic_snowflake, c.cyan, 17.dp); Text(f.snow(sn), style = T.labelSmall, color = if (sn == null) c.sub else c.text, maxLines = 1) } }
            } } } }
    }
}
private fun Modifier.clearSem() = this

@Composable
fun HourlyCard(w: Weather, f: Fmt, onClick: () -> Unit) { val c = LocalWp.current; val now = System.currentTimeMillis() / 1000; val hs = w.hours.filter { it.time > now - 3600 }.take(24)
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 10.dp)) { Box(Modifier.padding(horizontal = 14.dp)) { SectionHead("Stündliche Vorhersage", R.drawable.ic_clock, "24 Std.", onClick = onClick) }; Spacer(Modifier.height(6.dp))
        if (hs.isEmpty()) Text("Nicht verfügbar", Modifier.padding(14.dp), color = c.sub, style = T.bodyMedium)
        Dense(1.25f) { androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) { items(hs.size, key = { hs[it].time }) { i -> val h = hs[i]; val cur = i == 0; Column(Modifier.width(62.dp).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) { Text(if (cur) "Jetzt" else Dates.time(h.time, w.zone), style = T.labelMedium, color = if (cur) c.text else c.sub); WxIcon(h.cond, h.isDay, 40.dp, h.cond.label(h.isDay), Modifier.padding(vertical = 2.dp)); Text(f.t(if (cur) w.current.temp else h.temp), style = T.titleMedium, color = c.text); Spacer(Modifier.height(3.dp)); Text(f.pct(h.precipProb), style = T.labelSmall, color = if (c.light) c.blue else Color(0xFF86CFFF)) } } } } }
}

@Composable
private fun DetailGrid(st: AppState, w: Weather, f: Fmt, onClick: () -> Unit) { val h = w.current; val d = w.days.firstOrNull { it.epochDay == Dates.today(w.zone) }; val c = LocalWp.current
    val l = listOf(Triple(R.drawable.ic_droplet, "Luftfeuchtigkeit", f.pct(h.humidity)), Triple(R.drawable.ic_wind, "Windböen", f.wind(h.gust ?: d?.gust)), Triple(R.drawable.ic_cloud_rain, "Niederschlag heute", f.rain(d?.precip)), Triple(R.drawable.ic_eye, "Sichtweite", f.vis(h.visibility)), Triple(R.drawable.ic_thermometer, "Taupunkt", f.tUnit(h.dew)), Triple(R.drawable.ic_activity, "Luftqualität", st.data.air?.aqi?.let { "${Meteo.aqiLabel(it)} ($it)" } ?: NA))
    Glass(Modifier.fillMaxWidth(), onClick = onClick) { SectionHead("Wetterdetails", R.drawable.ic_layout_grid, "Alle"); l.chunked(2).forEach { r -> Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (i, a, b) -> Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { Ic(i, if (c.light) c.blue else Color(0xFFBFD8F5), 24.dp); Spacer(Modifier.width(10.dp)); Column { Text(a, style = T.labelMedium, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(b, style = T.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis) } } } } } }
}

@Composable
fun ImageCard(title: String, sub: String, img: Int, icon: Int, m: Modifier, selected: Boolean = false, onClick: () -> Unit) = Box(m.height(118.dp).reveal().tap(onClick = onClick).clip(CardShape).border(if (selected) 2.dp else 1.dp, if (selected) androidx.compose.ui.graphics.SolidColor(Color(0xFF38B0FF)) else LocalWp.current.border, CardShape)) {
    Image(painterResource(img), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22050F20), Color(0xD9050F20)))))
    Row(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(icon, Color.White, 22.dp); Spacer(Modifier.width(9.dp)); Column { Text(title, style = T.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(sub, style = T.labelSmall, color = Color(0xFFDCE6F4), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    if (selected) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Color(0xFF1597FF)).padding(4.dp)) { Ic(R.drawable.ic_check, Color.White, 15.dp, "Ausgewählt") }
}

@Composable
private fun MiniRadar(st: AppState, m: Modifier, onClick: () -> Unit) { val p = st.place ?: return; val g = androidx.compose.ui.platform.LocalContext.current.graph; val ms = remember(p.id, p.lat) { MapState(p.lat, p.lon, 5.9) }; var img by remember(p.id) { mutableStateOf<GeoImage?>(null) }; var t by remember(p.id) { mutableStateOf<Long?>(null) }; var fail by remember(p.id) { mutableStateOf(false) }
    LaunchedEffect(p.id, ms.w, st.data.weather?.fetchedAt) { if (ms.w == 0) return@LaunchedEffect; try { val tl = g.maps.timeline(st.settings.radar, p.lat, p.lon); val fr = tl.frames.last { !it.forecast }; img = g.maps.radar(tl.source, fr, ms.view.expand(.02), (ms.w * .9).toInt()); t = fr.time; fail = false } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { fail = true } }
    Box(m.height(118.dp).reveal().clip(CardShape).border(1.dp, LocalWp.current.border, CardShape)) { WeatherMap(ms, Modifier.fillMaxSize(), false, g.assets, img, markers = listOf(Marker(p.lat, p.lon, home = true)), interactive = false, description = "Radarvorschau"); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x00050F20), Color(0xE0050F20)), 60f)).clickable(role = Role.Button, onClickLabel = "Radar öffnen", onClick = onClick))
        Row(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_radar, Color.White, 22.dp); Spacer(Modifier.width(9.dp)); Column { Text("Wetterradar", style = T.titleSmall, color = Color.White); Text(if (t != null) "Messung ${Dates.time(t, st.data.weather?.zone ?: java.time.ZoneId.systemDefault().id)}" else if (fail) "Nicht erreichbar" else "Wird geladen …", style = T.labelSmall, color = Color(0xFFDCE6F4)) } } }
}

@Composable
fun MountainCard(s: Snow, f: Fmt, onClick: () -> Unit) { val c = LocalWp.current
    Glass(Modifier.fillMaxWidth(), onClick = onClick) { SectionHead("Bergwetter", R.drawable.ic_mountain_snow); Spacer(Modifier.height(8.dp)); Fit(350.dp, min = .76f) { Row(Modifier.fillMaxWidth()) {
        listOf(Triple("Nullgrad ab", f.alt(s.freezingLevel), null), Triple("Schnee ab", f.alt(s.snowLine), if (s.snowLineEstimated) "geschätzt" else null), Triple("Höhe ${f.alt(s.h850)}", f.tUnit(s.t850), s.w850?.let { "Wind ${f.wind(it)}" }), Triple("Höhe ${f.alt(s.h700)}", f.tUnit(s.t700), s.w700?.let { "Wind ${f.wind(it)}" })).forEach { (a, b, d) -> Column(Modifier.weight(1f).padding(end = 4.dp)) { Dense { Text(a, style = T.labelSmall, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(b, style = T.titleSmall, color = c.text, maxLines = 1); if (d != null) Text(d, style = T.labelSmall, color = c.sub, maxLines = 1) } } } } }
        Spacer(Modifier.height(6.dp)); Text("Modellwerte für die freie Atmosphäre über deinem Ort", style = T.labelSmall, color = c.sub) }
}

@Composable
fun Footer(st: AppState, w: Weather) { val c = LocalWp.current; val now = maxOf(rememberNow(), w.fetchedAt); Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("Aktualisiert ${Dates.ago(w.fetchedAt, now)} · ${providerName(w.provider)}", style = T.bodySmall, color = c.sub); Text("Daten: Open-Meteo, DWD, CAMS (CC BY 4.0)", style = T.labelSmall, color = c.sub.copy(alpha = .8f)) } }
