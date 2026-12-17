package de.wetterpro.android.ui.screens

import de.wetterpro.android.ui.fx.SkyState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.*
import de.wetterpro.android.data.remote.FORECAST_DAYS
import de.wetterpro.android.domain.*
import de.wetterpro.android.ui.AppState
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.theme.*
import java.time.Instant
import java.time.ZoneId

@Composable
fun Fact(icon: Int, label: String, value: String, m: Modifier = Modifier, tint: Color? = null, sub: String? = null) { val c = LocalWp.current; Row(m, verticalAlignment = Alignment.CenterVertically) { Ic(icon, tint ?: if (c.light) c.blue else Color(0xFFBFD8F5), 22.dp); Spacer(Modifier.width(9.dp)); Column { Text(label, style = T.labelMedium, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(value, style = T.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, style = T.labelSmall, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
@Composable
fun FactGrid(items: List<@Composable (Modifier) -> Unit>, cols: Int = 2) = BoxWithConstraints { val n = if (cols == 3 && maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale < 322.dp) 2 else cols; Column(verticalArrangement = Arrangement.spacedBy(13.dp)) { items.chunked(n).forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { it(Modifier.weight(1f)) }; repeat(n - r.size) { Spacer(Modifier.weight(1f)) } } } } }

// ------------------------------------------------------------------ Prognose (5 Tage)
@Composable
fun ForecastScreen(st: AppState, go: (String) -> Unit) { val w = st.data.weather; val f = remember(st.settings) { Fmt(st.settings) }; val c = LocalWp.current
    Page(R.drawable.bg_partly_day, 300.dp, { BrandBar(Color(0xFF22A6FF)) }) {
        PageTitle(R.drawable.ic_chart_no_axes_column, "Prognose", "Die nächsten 5 Tage", Color(0xFF7CC8FF)) { PlacePicker(small = true) }
        if (w == null) { EmptyCard("Keine Prognose", "Sobald Wetterdaten geladen sind, erscheint hier die 5-Tage-Vorhersage."); return@Page }
        val t = Dates.today(w.zone); val days = w.days.filter { it.epochDay >= t }.take(FORECAST_DAYS); val lo = days.mapNotNull { it.tMin }.minOrNull() ?: 0.0; val hi = days.mapNotNull { it.tMax }.maxOrNull() ?: 1.0
        Glass(Modifier.fillMaxWidth()) { SectionHead("Temperaturverlauf", R.drawable.ic_thermometer); Spacer(Modifier.height(12.dp)); val (grow, seen) = rememberAppear(900); Row(Modifier.fillMaxWidth().height(172.dp).then(seen)) { days.forEach { d -> Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { go("day/${d.epochDay}") }.semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val span = (hi - lo).coerceAtLeast(1.0); val a = ((hi - (d.tMax ?: hi)) / span).toFloat(); val b = (((d.tMin ?: lo) - lo) / span).toFloat(); val free = maxHeight - 44.dp; val top = free * a * .8f; val bot = free * b * .8f
                Column(Modifier.fillMaxSize().padding(top = top, bottom = bot), horizontalAlignment = Alignment.CenterHorizontally) { Text(f.t(d.tMax), style = T.titleSmall, color = c.text); Spacer(Modifier.height(3.dp)); Box(Modifier.width(15.dp).weight(1f).graphicsLayer { scaleY = grow.value.coerceAtLeast(.02f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) }.clip(RoundedCornerShape(8.dp)).background(if (d.tMax == null || d.tMin == null) Brush.verticalGradient(listOf(c.divider, c.divider)) else Brush.verticalGradient(listOf(tempColor(d.tMax), tempColor(d.tMin))))); Spacer(Modifier.height(3.dp)); Text(f.t(d.tMin), style = T.labelMedium, color = c.sub) } }
            Spacer(Modifier.height(6.dp)); Text(if (d.epochDay == t) "Heute" else Dates.wday(d.epochDay), style = T.labelLarge, color = c.text) } } } }
        days.forEach { d -> DayCard(st, w, d, lo, hi, f) { go("day/${d.epochDay}") } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_clock, "Stundenprognose", "Die nächsten 24 Stunden im Detail") { go("hourly") } }
        Footer(st, w)
    }
}

@Composable
private fun DayCard(st: AppState, w: Weather, d: Day, lo: Double, hi: Double, f: Fmt, onClick: () -> Unit) { val c = LocalWp.current; val p = st.data.pollen; val po = p?.days?.indexOfFirst { it.epochDay == d.epochDay }?.takeIf { it >= 0 }?.let { p.overall(it, st.settings.pollenTypes) }; val sn = st.data.snow?.forecast?.firstOrNull { it.epochDay == d.epochDay }; val t0 = Dates.today(w.zone); val lat = st.place?.lat ?: 50.0
    Glass(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) { WxIcon(d.cond, true, 52.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("${if (d.epochDay == Dates.today(w.zone)) "Heute" else Dates.wdayLong(d.epochDay)}, ${Dates.short(d.epochDay)}", style = T.titleMedium, color = c.text); Text(d.cond.label(true), style = T.bodyMedium, color = c.sub) }; Text("${f.t(d.tMin)} / ${f.t(d.tMax)}", style = T.titleMedium, color = c.text); Ic(R.drawable.ic_chevron_right, c.sub, 20.dp) }
        Spacer(Modifier.height(10.dp)); RangeBar(d.tMin, d.tMax, lo, hi, Modifier.fillMaxWidth()); Spacer(Modifier.height(13.dp))
        FactGrid(buildList<@Composable (Modifier) -> Unit> { add { Fact(R.drawable.ic_umbrella, "Regen", f.pct(d.precipProb), it, sub = f.rain(d.precip)) }; add { Fact(R.drawable.ic_wind, "Wind", f.wind(d.wind), it, sub = Meteo.dir(d.windDir) ?: NA) }; add { Fact(R.drawable.ic_sun, "Sonne", f.hours(d.sunHours), it, sub = if (d.uv == null) "UV $NA" else "UV ${f.uv(d.uv)} ${Meteo.uvLabel(d.uv)}") }
            if (Seasons.pollen(t0, lat)) add { Fact(R.drawable.ic_leaf, "Pollen", po?.level?.de ?: NA, it, po?.level?.color ?: c.sub) }
            if (Seasons.snow(t0, lat)) { add { Fact(R.drawable.ic_mountain_snow, "Schneehöhe", f.snow(sn?.depth), it, c.cyan) }; add { Fact(R.drawable.ic_snowflake, "Neuschnee", f.snow(sn?.snowfall ?: d.snowfall), it, c.cyan) } } }, 3)
    }
}

// ------------------------------------------------------------------ Tagesprognose
@Composable
fun DayScreen(st: AppState, day: Long) { val w = st.data.weather; val f = remember(st.settings) { Fmt(st.settings) }; val c = LocalWp.current; val d = w?.days?.firstOrNull { it.epochDay == day }
    Page(if (d == null) R.drawable.bg_partly_day else sceneOf(w.copy(current = Hour(0, d.cond, true)), true, 0).scene.res, 320.dp, { BackBar(if (d == null) "Tagesprognose" else if (day == Dates.today(w.zone)) "Heute" else Dates.wdayLong(day)) }, sky = if (d == null) null else SkyState(sceneOf(w.copy(current = Hour(0, d.cond, true)), true, 0).scene, null, d.wind, d.windDir), effects = if (d == null) null else ({ live -> SceneEffects(sceneOf(w.copy(current = Hour(0, d.cond, true)), true, 0), LocalChrome.current.effects, wind = d.wind, windDir = d.windDir, live = live) })) {
        if (d == null) { EmptyCard("Nicht verfügbar", "Für diesen Tag liegen keine Daten vor."); return@Page }
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("${Dates.short(day)} · ${st.place?.name ?: ""}", style = T.bodyLarge, color = OnSceneSub); Text("${f.t(d.tMax)} / ${f.t(d.tMin)}", style = T.displayLarge.copy(fontSize = T.headlineMedium.fontSize * 1.9f, lineHeight = T.headlineMedium.lineHeight * 1.9f), color = OnScene); Text(d.cond.label(true), style = T.titleLarge, color = OnScene) }; HeroArt(d.cond, true, LocalChrome.current.effects, size = 150.dp) }
        val po = st.data.pollen?.days?.firstOrNull { it.epochDay == day }; val sn = st.data.snow?.forecast?.firstOrNull { it.epochDay == day }
        Glass(Modifier.fillMaxWidth()) { FactGrid(listOf({ Fact(R.drawable.ic_umbrella, "Regenwahrscheinlichkeit", f.pct(d.precipProb), it) }, { Fact(R.drawable.ic_droplets, "Niederschlagsmenge", f.rain(d.precip), it) }, { Fact(R.drawable.ic_wind, "Wind", "${f.wind(d.wind)} ${Meteo.dir(d.windDir) ?: ""}", it) }, { Fact(R.drawable.ic_wind, "Windböen", f.wind(d.gust), it) }, { Fact(R.drawable.ic_sun, "Sonnenstunden", f.hours(d.sunHours), it) }, { Fact(R.drawable.ic_sun, "UV-Index", if (d.uv == null) NA else "${f.uv(d.uv)} · ${Meteo.uvLabel(d.uv)}", it) },
            { Fact(R.drawable.ic_sunrise, "Sonnenaufgang", Dates.time(d.sunrise, w.zone), it, Color(0xFFFFB81C)) }, { Fact(R.drawable.ic_sunset, "Sonnenuntergang", Dates.time(d.sunset, w.zone), it, Color(0xFFFFB81C)) }, { Fact(R.drawable.ic_mountain_snow, "Schneehöhe (Modell)", f.snow(sn?.depth), it, c.cyan) }, { Fact(R.drawable.ic_snowflake, "Erwarteter Neuschnee", f.snow(sn?.snowfall ?: d.snowfall), it, c.cyan) })) }
        val hs = w.hours.filter { Instant.ofEpochSecond(it.time).atZone(ZoneId.of(w.zone)).toLocalDate().toEpochDay() == day }
        if (hs.isNotEmpty()) HourTable("Tagesverlauf", hs, w, f, c.blue)
        Glass(Modifier.fillMaxWidth()) { SectionHead("Pollen", R.drawable.ic_leaf, tint = c.green); Spacer(Modifier.height(6.dp)); val v = po?.values?.filterKeys { it in st.settings.pollenTypes }.orEmpty(); if (v.isEmpty()) Text("Für diesen Tag liefern die Pollendienste noch keine Prognose.", style = T.bodyMedium, color = c.sub) else v.entries.sortedByDescending { it.value.segments }.forEach { (k, x) -> Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) { Text(k.de, Modifier.weight(1f), style = T.bodyLarge, color = c.text); Segments(x, x.level.color); Text(x.level.de, Modifier.width(84.dp), style = T.bodyMedium, color = c.sub, textAlign = TextAlign.End) } } }
    }
}

// ------------------------------------------------------------------ Stundenprognose
@Composable
fun HourlyScreen(st: AppState) { val w = st.data.weather; val f = remember(st.settings) { Fmt(st.settings) }; val c = LocalWp.current
    Page(R.drawable.bg_partly_day, 300.dp, { BrandBar(Color(0xFF8BE03A)) }) {
        PageTitle(R.drawable.ic_clock, "Stundenprognose", "Die nächsten 24 Stunden", Color(0xFFA6EC4B)) { PlacePicker(small = true) }
        val now = System.currentTimeMillis() / 1000; val hs = w?.hours?.filter { it.time > now - 3600 }?.take(24).orEmpty()
        if (w == null || hs.isEmpty()) { EmptyCard("Keine Stundenwerte", "Für diesen Ort sind gerade keine Stundenwerte gespeichert. Bitte aktualisiere die Startseite."); return@Page }
        HourTable("Stündliche Vorhersage", hs, w, f, if (c.light) c.green else Color(0xFF9BE22D), firstNow = true); Footer(st, w)
    }
}

/** Gemeinsam horizontal scrollende Stundenleiste mit Temperatur- und Niederschlagsdiagramm; Antippen zeigt alle Werte. */
@Composable
fun HourTable(title: String, hs: List<Hour>, w: Weather, f: Fmt, accent: Color, firstNow: Boolean = false) { val c = LocalWp.current; val px = with(androidx.compose.ui.platform.LocalDensity.current) { 62.dp.roundToPx() }; val scroll = rememberScrollState(if (firstNow) 0 else px * 9); var sel by rememberSaveable(hs.first().time) { mutableIntStateOf(if (firstNow) 0 else hs.lastIndex.coerceAtMost(12)) }; val step = 62.dp; val temps = hs.map { h -> h.temp?.let { f.tVal(it) } }; val feels = hs.map { h -> h.feels?.let { f.tVal(it) } }
    val h = hs[sel.coerceAtMost(hs.lastIndex)]
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 12.dp)) { Box(Modifier.padding(horizontal = 14.dp)) { SectionHead(title, R.drawable.ic_clock) }; Spacer(Modifier.height(8.dp))
        Dense(1.2f) { Column(Modifier.horizontalScroll(scroll).padding(horizontal = 6.dp)) {
            Row { hs.forEachIndexed { i, x -> Column(Modifier.width(step).clip(RoundedCornerShape(12.dp)).background(if (i == sel) accent.copy(alpha = .16f) else Color.Transparent).clickable(role = Role.Button, onClickLabel = "Werte anzeigen") { sel = i }.padding(vertical = 5.dp).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) { Text(if (firstNow && i == 0) "Jetzt" else Dates.time(x.time, w.zone), style = T.labelMedium, color = if (i == sel) c.text else c.sub); WxIcon(x.cond, x.isDay, 38.dp, x.cond.label(x.isDay), Modifier.padding(vertical = 1.dp)); Text(f.t(x.temp), style = T.titleMedium, color = c.text) } } }
            Spacer(Modifier.height(8.dp)); LineChart(temps, accent, 138.dp, step = step, label = { "" }, selected = sel, onSelect = { sel = it }, second = feels, secondColor = if (c.light) Color(0xFF5B7BA6) else Color(0x99BFD8F5), axis = false, desc = "Temperaturdiagramm, ${f.t(hs.mapNotNull { it.temp }.minOrNull())} bis ${f.t(hs.mapNotNull { it.temp }.maxOrNull())}")
            Spacer(Modifier.height(8.dp)); Row { hs.forEach { Text(f.pct(it.precipProb), Modifier.width(step), style = T.labelSmall, color = if (c.light) c.blue else Color(0xFF86CFFF), textAlign = TextAlign.Center) } }; Spacer(Modifier.height(4.dp)); Bars(hs.map { it.precip }, (hs.mapNotNull { it.precip }.maxOrNull() ?: 0.0).coerceAtLeast(2.0), Color(0xFF2E9BFF), step, 46.dp, "Niederschlagsdiagramm"); Spacer(Modifier.height(3.dp)); Row { hs.forEach { Text(f.rain(it.precip), Modifier.width(step), style = T.labelSmall, color = c.sub, textAlign = TextAlign.Center, maxLines = 1) } }
        } }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) { Legend(accent, "Temperatur"); Legend(if (c.light) Color(0xFF5B7BA6) else Color(0x99BFD8F5), "Gefühlt"); Legend(Color(0xFF2E9BFF), "Niederschlag") }
    }
    Glass(Modifier.fillMaxWidth()) { Row(verticalAlignment = Alignment.CenterVertically) { WxIcon(h.cond, h.isDay, 46.dp); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text("${if (firstNow && sel == 0) "Jetzt" else Dates.time(h.time, w.zone) + " Uhr"}", style = T.titleMedium, color = c.text); Text(h.cond.label(h.isDay), style = T.bodyMedium, color = c.sub) }; Text(f.t(h.temp), style = T.headlineMedium, color = c.text) }; Spacer(Modifier.height(13.dp))
        FactGrid(listOf({ Fact(R.drawable.ic_thermometer, "Gefühlt", f.tUnit(h.feels), it) }, { Fact(R.drawable.ic_umbrella, "Regenwahrsch.", f.pct(h.precipProb), it) }, { Fact(R.drawable.ic_droplets, "Niederschlag", f.rain(h.precip), it) }, { Fact(R.drawable.ic_wind, "Wind", "${f.wind(h.wind)} ${Meteo.dir(h.windDir) ?: ""}", it) }, { Fact(R.drawable.ic_wind, "Böen", f.wind(h.gust), it) }, { Fact(R.drawable.ic_droplet, "Feuchte", f.pct(h.humidity), it) }, { Fact(R.drawable.ic_gauge, "Luftdruck", f.press(h.pressure), it) }, { Fact(R.drawable.ic_snowflake, "Schneefall", f.snow(h.snowfall), it, c.cyan) }, { Fact(R.drawable.ic_cloud, "Bewölkung", f.pct(h.cloud), it) }), 3) }
}
@Composable
private fun Legend(col: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(14.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(col)); Spacer(Modifier.width(6.dp)); Text(t, style = T.labelSmall, color = LocalWp.current.sub) }

// ------------------------------------------------------------------ Wetterdetails
@Composable
fun DetailsScreen(st: AppState, go: (String) -> Unit) { val w = st.data.weather; val f = remember(st.settings) { Fmt(st.settings) }; val c = LocalWp.current; val spec = sceneOf(w, st.settings.dynamicBackground)
    Page(spec.scene.res, 300.dp, { BackBar("Wetterdetails") { PlacePicker(Modifier.widthIn(max = 170.dp), small = true) } }, dim = if (spec.night) .25f else 0f) {
        if (w == null) { EmptyCard("Keine Wetterdetails", "Sobald Wetterdaten geladen sind, erscheinen hier alle Messgrößen."); return@Page }
        val h = w.current; val d = w.days.firstOrNull { it.epochDay == Dates.today(w.zone) }; val now = System.currentTimeMillis() / 1000; val hs = w.hours.filter { it.time > now - 3600 }.take(24); val lbl = hs.mapIndexed { i, x -> if (i % 6 == 0) Dates.time(x.time, w.zone) else "" }
        Glass(Modifier.fillMaxWidth()) { FactGrid(listOf({ Fact(R.drawable.ic_thermometer, "Temperatur", f.tUnit(h.temp), it) }, { Fact(R.drawable.ic_thermometer, "Gefühlt", f.tUnit(h.feels), it, sub = if (w.feelsComputed) "berechnet" else null) }, { Fact(R.drawable.ic_droplets, "Taupunkt", f.tUnit(h.dew), it) }, { Fact(R.drawable.ic_droplet, "Luftfeuchtigkeit", f.pct(h.humidity), it) }, { Fact(R.drawable.ic_gauge, "Luftdruck", f.press(h.pressure), it, sub = trend(w)) }, { Fact(R.drawable.ic_eye, "Sichtweite", f.vis(h.visibility), it) }, { Fact(R.drawable.ic_cloud, "Bewölkung", f.pct(h.cloud), it) }, { Fact(R.drawable.ic_cloud_rain, "Niederschlag heute", f.rain(d?.precip), it) })) }
        Glass(Modifier.fillMaxWidth()) { SectionHead("Wind", R.drawable.ic_wind); Spacer(Modifier.height(10.dp)); Row(verticalAlignment = Alignment.CenterVertically) { Compass(h.windDir); Spacer(Modifier.width(20.dp)); Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Fact(R.drawable.ic_wind, "Geschwindigkeit", f.wind(h.wind)); Fact(R.drawable.ic_trending_up, "Böen", f.wind(h.gust)); Fact(R.drawable.ic_navigation, "Richtung", h.windDir?.let { "${Meteo.dir(it)} (${it.toInt()}°)" } ?: NA) } } }
        Glass(Modifier.fillMaxWidth()) { SectionHead("UV-Index", R.drawable.ic_sun, tint = Color(0xFFFFB81C)); Spacer(Modifier.height(6.dp)); val uv = h.uv; Text(if (uv == null) "Dieser Anbieter liefert keinen UV-Index" else "Aktuell ${f.uv(uv)} (${Meteo.uvLabel(uv)}) · Tageshöchstwert ${f.uv(d?.uv)}", style = T.bodyLarge, color = c.text); Spacer(Modifier.height(10.dp)); ScaleBar(uv?.let { (it / 11).toFloat().coerceIn(0f, 1f) }, listOf(Color(0xFF3FC23A), Color(0xFFFFD60A), Color(0xFFFF8A1E), Color(0xFFFF3B30), Color(0xFFB02AD8)), "UV-Skala") }
        val a = st.data.air; Glass(Modifier.fillMaxWidth()) { SectionHead("Luftqualität", R.drawable.ic_activity); Spacer(Modifier.height(6.dp)); if (a?.aqi == null) Text("Nicht verfügbar", style = T.bodyLarge, color = c.sub) else { Text("${Meteo.aqiLabel(a.aqi)} · Europäischer Index ${a.aqi}", style = T.bodyLarge, color = c.text); Spacer(Modifier.height(10.dp)); ScaleBar((a.aqi / 100f).coerceIn(0f, 1f), listOf(Color(0xFF38C5D8), Color(0xFF3FC23A), Color(0xFFFFD60A), Color(0xFFFF5B4A), Color(0xFF9B1F3C)), "Luftqualitätsskala"); Spacer(Modifier.height(8.dp)); fun u(v: Double?) = v?.let { "%.0f µg/m³".format(it) } ?: NA
            FactGrid(listOf({ Fact(R.drawable.ic_activity, "Feinstaub PM2,5", u(a.pm25), it) }, { Fact(R.drawable.ic_activity, "Feinstaub PM10", u(a.pm10), it) }, { Fact(R.drawable.ic_activity, "Ozon", u(a.ozone), it) }, { Fact(R.drawable.ic_activity, "Stickstoffdioxid", u(a.no2), it) })) } }
        if (hs.any { it.pressure != null }) Glass(Modifier.fillMaxWidth()) { SectionHead("Luftdruck, 24 Stunden", R.drawable.ic_gauge); LineChart(hs.map { it.pressure }, c.blue, 150.dp, label = { "%.0f".format(it) }, xLabels = lbl, dots = false, desc = "Luftdruckverlauf") }
        if (hs.any { it.humidity != null }) Glass(Modifier.fillMaxWidth()) { SectionHead("Luftfeuchtigkeit, 24 Stunden", R.drawable.ic_droplet); LineChart(hs.map { it.humidity }, Color(0xFF35B6E8), 150.dp, label = { "%.0f %%".format(it) }, xLabels = lbl, minSpan = 20.0, dots = false, desc = "Feuchteverlauf") }
        val m = Astro.moon(now); Glass(Modifier.fillMaxWidth()) { SectionHead("Sonne und Mond", R.drawable.ic_sun_moon, tint = Color(0xFFFFB81C)); Spacer(Modifier.height(12.dp)); FactGrid(listOf({ Fact(R.drawable.ic_sunrise, "Sonnenaufgang", Dates.time(d?.sunrise, w.zone), it, Color(0xFFFFB81C)) }, { Fact(R.drawable.ic_sunset, "Sonnenuntergang", Dates.time(d?.sunset, w.zone), it, Color(0xFFFFB81C)) }, { Fact(R.drawable.ic_clock, "Tageslichtdauer", if (d?.sunrise != null && d.sunset != null) (d.sunset - d.sunrise).let { "${it / 3600} h ${it % 3600 / 60} min" } else NA, it) }, { Row(it, verticalAlignment = Alignment.CenterVertically) { MoonDisc(m.phase, 30.dp); Spacer(Modifier.width(9.dp)); Column { Text(m.name, style = T.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${(m.illumination * 100).toInt()} % beleuchtet", style = T.labelSmall, color = c.sub) } } })) }
        Note("Mondphase und Tageslänge werden in der App berechnet. Luftqualität: CAMS-Modell über Open-Meteo."); Footer(st, w)
    }
}
private fun trend(w: Weather): String? { val now = System.currentTimeMillis() / 1000; val a = w.hours.minByOrNull { kotlin.math.abs(it.time - now) }?.pressure ?: return null; val b = w.hours.minByOrNull { kotlin.math.abs(it.time - now - 10800) }?.pressure ?: return null; return if (b - a > 1) "steigend" else if (a - b > 1) "fallend" else "gleichbleibend" }

@Composable
private fun Compass(deg: Double?) { val c = LocalWp.current; val tm = androidx.compose.ui.text.rememberTextMeasurer(); val st = T.labelMedium.copy(color = c.sub)
    androidx.compose.foundation.Canvas(Modifier.size(118.dp)) { val r = size.minDimension / 2; drawCircle(c.divider, r - 2, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())); for (i in 0 until 36) { val a = Math.toRadians(i * 10.0); val l = if (i % 9 == 0) 9.dp.toPx() else 4.dp.toPx(); val s = kotlin.math.sin(a).toFloat(); val k = kotlin.math.cos(a).toFloat(); drawLine(c.sub.copy(alpha = .6f), center + androidx.compose.ui.geometry.Offset(s * (r - 5), -k * (r - 5)), center + androidx.compose.ui.geometry.Offset(s * (r - 5 - l), -k * (r - 5 - l)), 1.5f) }
        listOf("N", "O", "S", "W").forEachIndexed { i, s -> val a = Math.toRadians(i * 90.0); val t = tm.measure(s, st); val q = r - 24.dp.toPx(); with(this) { androidx.compose.ui.text.TextPainter.paint(drawContext.canvas.also { it.save(); it.translate(center.x + kotlin.math.sin(a).toFloat() * q - t.size.width / 2f, center.y - kotlin.math.cos(a).toFloat() * q - t.size.height / 2f) }, t); drawContext.canvas.restore() } }
        if (deg != null) { val a = Math.toRadians(deg + 180); val s = kotlin.math.sin(a).toFloat(); val k = -kotlin.math.cos(a).toFloat(); val L = r * .46f; val tip = center + androidx.compose.ui.geometry.Offset(s * L, k * L); val tail = center - androidx.compose.ui.geometry.Offset(s * L, k * L); drawLine(c.blue, tail, tip, 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round); val p = androidx.compose.ui.graphics.Path().apply { moveTo(tip.x + s * 10, tip.y + k * 10); lineTo(tip.x - k * 18 - s * 14, tip.y + s * 18 - k * 14); lineTo(tip.x + k * 18 - s * 14, tip.y - s * 18 - k * 14); close() }; drawPath(p, c.blue) } }
}
