package de.wetterpro.android.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.*
import de.wetterpro.android.domain.*
import de.wetterpro.android.ui.AppState
import de.wetterpro.android.ui.MainViewModel
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.theme.*

fun pollenIcon(t: PollenType) = when (t) { PollenType.BIRKE -> R.drawable.ic_tree_deciduous; PollenType.ESCHE -> R.drawable.ic_trees; PollenType.ERLE -> R.drawable.ic_clover; PollenType.HASEL -> R.drawable.ic_shrub; PollenType.GRAESER -> R.drawable.ic_sprout; PollenType.ROGGEN -> R.drawable.ic_wheat; PollenType.BEIFUSS -> R.drawable.ic_flower; PollenType.AMBROSIA -> R.drawable.ic_leaf }
private val LeafGreen = Color(0xFF9BE22D)

@Composable
fun PollenScreen(st: AppState, go: (String) -> Unit) { val p = st.data.pollen; val c = LocalWp.current; val types = st.settings.pollenTypes; val t = Dates.today(st.data.weather?.zone ?: "Europe/Berlin"); var open by rememberSaveable { mutableStateOf<String?>(null) }; var all by rememberSaveable { mutableStateOf(false) }
    Page(R.drawable.bg_partly_day, 260.dp, { BrandBar(LeafGreen, italic = true) }, dim = .42f) {
        PageTitle(R.drawable.ic_leaf, "Pollen", "Pollenvorhersage & Belastung", LeafGreen) { PlacePicker(small = true) }
        if (p == null) { EmptyCard("Keine Pollendaten", "Die Pollendaten wurden noch nicht geladen. Bitte aktualisiere die Startseite."); return@Page }
        val i0 = p.days.indexOfFirst { it.epochDay == t }.coerceAtLeast(0); val now = p.overall(i0, types); val day = p.days.getOrNull(i0); val next = p.days.getOrNull(i0 + 1)
        Box(Modifier.fillMaxWidth().heightIn(min = 132.dp).reveal().clip(CardShape).background(c.card).border(1.dp, c.border, CardShape)) { Row(Modifier.heightIn(min = 146.dp).height(IntrinsicSize.Max)) {
            Box(Modifier.weight(.82f).fillMaxHeight().clipToBounds().paint(painterResource(R.drawable.pollen_dandelion), sizeToIntrinsics = false, contentScale = ContentScale.Crop)) { SeedDrift((now?.segments ?: 0) * 7, Modifier.matchParentSize()) }; Box(Modifier.padding(vertical = 16.dp).width(1.dp).fillMaxHeight().background(LeafGreen.copy(alpha = .7f)))
            Column(Modifier.weight(1.18f).padding(14.dp)) { Text("Aktuelle Pollenbelastung", style = T.labelLarge, color = c.sub); Text(now?.level?.de ?: NA, style = T.headlineMedium, color = c.text); Spacer(Modifier.height(8.dp)); ScaleBar(now?.pos(), PollenScale, "Belastung ${now?.level?.de ?: "nicht verfügbar"}"); Text(if (p.region != null) "Region: ${p.region}" else if (p.sources.isEmpty()) "Für diesen Ort keine Datenquelle" else "Modellgebiet Europa", style = T.labelSmall, color = c.sub, maxLines = 2) } } }
        if (day?.values.isNullOrEmpty()) Note("Für diesen Ort liefern die kostenlosen Pollendienste heute keine Daten. Es wird kein Ersatzwert angezeigt.", R.drawable.ic_triangle_alert, color = c.amber)
        Row(Modifier.padding(horizontal = 4.dp)) { SectionHead("Pollenarten heute", action = if (all) "Meine Auswahl" else "Alle anzeigen") { all = !all } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { val list = PollenType.entries.filter { all || it in types }.sortedByDescending { day?.values?.get(it)?.segments ?: -1 }
            if (list.isEmpty()) Text("Keine Pollenart ausgewählt", Modifier.padding(12.dp), style = T.bodyMedium, color = c.sub)
            list.forEachIndexed { n, ty -> val v = day?.values?.get(ty); val nx = next?.values?.get(ty); val tr = if (v != null && nx != null) nx.segments.compareTo(v.segments) else null; if (n > 0) HLine()
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Einzelheiten") { open = if (open == ty.name) null else ty.name }) {
                    Fit(350.dp, 1.2f) { Row(Modifier.heightIn(min = 50.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) { Ic(pollenIcon(ty), if (c.light) c.green else Color(0xFF7FD62A), 26.dp); Spacer(Modifier.width(12.dp)); Text(ty.de, Modifier.weight(1f), style = T.titleSmall, color = c.text, maxLines = 1); Segments(v, v?.level?.color ?: c.sub); Text(v?.level?.de ?: NA, Modifier.width(74.dp), style = T.bodyMedium, color = if (v == null) c.sub else c.text, textAlign = TextAlign.Center, maxLines = 1)
                        if (tr == null) Spacer(Modifier.size(21.dp)) else Ic(if (tr > 0) R.drawable.ic_arrow_up_right else if (tr < 0) R.drawable.ic_arrow_down_right else R.drawable.ic_arrow_right, if (tr > 0) Color(0xFFFF9A2E) else if (tr < 0) Color(0xFF6BD62A) else c.sub, 21.dp, if (tr > 0) "steigend" else if (tr < 0) "fallend" else "gleichbleibend"); Spacer(Modifier.width(6.dp)); Ic(if (open == ty.name) R.drawable.ic_chevron_down else R.drawable.ic_chevron_right, c.sub, 18.dp) } }
                    if (open == ty.name) Column(Modifier.padding(start = 38.dp, bottom = 10.dp)) { p.days.drop(i0).take(5).forEach { d -> val x = d.values[ty]; Row(Modifier.padding(vertical = 2.dp)) { Text(if (d.epochDay == t) "Heute" else Dates.wday(d.epochDay), Modifier.width(52.dp), style = T.bodySmall, color = c.text); Text(x?.original ?: "noch keine Prognose", style = T.bodySmall, color = c.sub) } } } } } }
        Glass(Modifier.fillMaxWidth()) { SectionHead("5-Tage-Pollenprognose", R.drawable.ic_chart_no_axes_column); Spacer(Modifier.height(10.dp)); Fit(330.dp) { Row(Modifier.fillMaxWidth()) { (0 until 5).forEach { k -> val v = p.overall(i0 + k, types); val ed = t + k; if (k > 0) VLine(66.dp); Column(Modifier.weight(1f).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) { Text(if (k == 0) "Heute" else Dates.wday(ed), style = T.labelLarge, color = c.sub); Ic(R.drawable.ic_leaf, v?.level?.color ?: c.sub.copy(alpha = .5f), 24.dp, modifier = Modifier.padding(vertical = 5.dp)); Text(v?.level?.de ?: NA, style = T.labelMedium, color = if (v == null) c.sub else c.text, maxLines = 1) } } } }
            if ((0 until 5).any { p.overall(i0 + it, types) == null }) { Spacer(Modifier.height(8.dp)); Text("n. v. = Die Dienste prognostizieren je nach Tageszeit nur 3 bis 4 Tage. WetterPro ergänzt keine erfundenen Werte.", style = T.labelSmall, color = c.sub) } }
        Glass(Modifier.fillMaxWidth(), accent = LeafGreen) { SectionHead("Gesundheitshinweis", R.drawable.ic_heart_pulse, tint = if (c.light) c.green else LeafGreen); Spacer(Modifier.height(6.dp)); Text(when (now?.level) { null -> "Für heute liegt keine Einstufung vor."; PollenLevel.NONE -> "Aktuell sind für deine ausgewählten Pollenarten keine Beschwerden zu erwarten."; PollenLevel.LOW -> "Bei geringer Belastung haben die meisten Menschen kaum Beschwerden. Sehr empfindliche Personen können leicht reagieren."; PollenLevel.MODERATE -> "Bei mäßiger Belastung können empfindliche Personen leichte Beschwerden wie Niesen, Augenreizungen oder Atemprobleme spüren."; else -> "Bei hoher Belastung sind Beschwerden häufig. Lüften in Zeiten geringer Belastung und Haarewaschen am Abend können helfen." }, style = T.bodyMedium, color = c.text); Spacer(Modifier.height(4.dp)); Text("Allgemeine Information, kein medizinischer Rat.", style = T.labelSmall, color = c.sub) }
        Glass(Modifier.fillMaxWidth()) { SectionHead("Belastungsstufen", R.drawable.ic_chart_no_axes_column, tint = if (c.light) c.green else LeafGreen); Spacer(Modifier.height(4.dp)); PollenLevel.entries.forEach { l -> Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(13.dp).clip(CircleShape).background(l.color)); Spacer(Modifier.width(10.dp)); Text(l.de, Modifier.width(84.dp), style = T.titleSmall, color = c.text); Text("– ${l.hint}", style = T.bodyMedium, color = c.sub) } } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_sliders_horizontal, "Meine Pollenarten", "${types.size} von ${PollenType.entries.size} ausgewählt") { go("pollen_types") } }
        Note("Quellen: ${p.sources.joinToString(" und ").ifBlank { "keine für diesen Ort" }}.${p.dwdUpdate?.let { " DWD-Stand: $it." } ?: ""} Der DWD nutzt eine Skala von 0 bis 3 (höchste Stufe „hoch“); CAMS-Werte (Pollen/m³) werden von WetterPro eingestuft. Tippe eine Art an, um die Originalwerte zu sehen.")
        Image(painterResource(R.drawable.pollen_meadow), null, Modifier.fillMaxWidth().clip(CardShape), contentScale = ContentScale.FillWidth)
    }
}

@Composable
fun PollenTypesScreen(st: AppState, vm: MainViewModel) { val c = LocalWp.current
    Page(R.drawable.bg_partly_day, 220.dp, { BackBar("Meine Pollenarten") }, dim = .42f) { Text("Nur ausgewählte Arten zählen für Gesamtbelastung, Widget und Pollenwarnungen.", style = T.bodyMedium, color = OnSceneSub, modifier = Modifier.padding(horizontal = 4.dp))
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { PollenType.entries.forEachIndexed { i, t -> if (i > 0) HLine(); SwitchRow(pollenIcon(t), t.de, t in st.settings.pollenTypes, when { t.cams == null -> "Nur in Deutschland (DWD)"; else -> "DWD und CAMS" }) { on -> vm.set { s -> s.copy(pollenTypes = if (on) s.pollenTypes + t else s.pollenTypes - t) } } } } }
}

@Composable
fun SnowScreen(st: AppState, go: (String) -> Unit) { val s = st.data.snow; val c = LocalWp.current; val f = remember(st.settings) { Fmt(st.settings) }; var range by rememberSaveable { mutableIntStateOf(7) }; val ice = Color(0xFF8FE8FF)
    Page(R.drawable.bg_winter, 330.dp, { BrandBar(Color(0xFF39C2FF)) }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { PlacePicker() }; val d0 = Dates.today(s?.zone ?: "Europe/Berlin"); Text("${Dates.wday(d0)}, ${Dates.short(d0)}", style = T.bodyLarge, color = OnScene, modifier = Modifier.padding(end = 4.dp)) }
        PageTitle(R.drawable.ic_snowflake, "Schneehöhen", "Aktuelle Schneelage & Entwicklung", ice)
        if (s == null) { EmptyCard("Keine Schneedaten", "Die Schneedaten wurden noch nicht geladen. Bitte aktualisiere die Startseite."); return@Page }
        val loc = s.local; val depth = loc?.depth ?: s.modelDepth; val t = Dates.today(s.zone)
        Box(Modifier.fillMaxWidth().reveal().clip(CardShape).background(Brush.verticalGradient(listOf(Color(0xE0224C7C), Color(0xE0143660)))).border(1.dp, Color(0x809FD8FF), CardShape)) { Image(painterResource(R.drawable.snow_drift), null, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp), contentScale = ContentScale.Crop, alpha = .9f); val falls = (s.expected24h ?: 0.0) >= .1; if (falls || (depth ?: 0.0) >= 1) SnowDust(falls, Modifier.matchParentSize(), 34)
            Fit(378.dp, 1.2f, .74f) { tight -> Row(Modifier.padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 46.dp), verticalAlignment = Alignment.CenterVertically) { if (!tight) { Ic(R.drawable.ic_snowflake, ice, 58.dp); Spacer(Modifier.width(14.dp)) }; Column(Modifier.weight(1.15f)) { Text(if (depth == null) "Schneehöhe" else if (loc != null) "Gemessen" else "Modellwert", style = T.labelLarge, color = Color(0xFFDCEBFB)); Text(f.snow(depth), style = T.displayLarge.copy(fontSize = T.headlineMedium.fontSize * 1.6f, lineHeight = T.headlineMedium.lineHeight * 1.6f), color = Color.White, maxLines = 1); Text("${st.place?.name ?: ""} (${f.elev(s.elevation)})", style = T.labelMedium, color = Color(0xFFDCEBFB), maxLines = 2) }
                Box(Modifier.width(1.dp).height(88.dp).background(Color(0x4DD8ECFF))); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { SnowFact(R.drawable.ic_trending_up, "Veränderung 24 h", f.snowDiff(loc?.change24h ?: s.modelChange24h)); SnowFact(R.drawable.ic_snowflake, "Neuschnee 24 h", f.snow(s.modelNew24h)) } } } }
        Glass(Modifier.fillMaxWidth()) { FactGrid(listOf({ Fact(R.drawable.ic_snowflake, "Erwartet, nächste 24 h", f.snow(s.expected24h), it, c.cyan) }, { Fact(R.drawable.ic_umbrella, "Schneefallwahrsch. heute", f.pct(s.forecast.firstOrNull { x -> x.epochDay == t }?.probability), it) }, { Fact(R.drawable.ic_mountain_snow, "Schneefallgrenze", f.alt(s.snowLine), it, sub = if (s.snowLineEstimated) "geschätzt" else "Modell") }, { Fact(R.drawable.ic_thermometer, "Nullgradgrenze", f.alt(s.freezingLevel), it, sub = "Modell") }, { Fact(R.drawable.ic_ruler, "Modellwert", f.snow(s.modelDepth), it, sub = "Gitterpunkt am Ort") }, { Fact(R.drawable.ic_satellite, "Messwert", loc?.let { x -> f.snow(x.depth) } ?: "keine Station", it, sub = loc?.name ?: "im Umkreis von 25 km") })) }
        Glass(Modifier.fillMaxWidth()) { SectionHead("Schneehöhen in der Region", action = if (s.stations.isNotEmpty()) "Alle" else null, onClick = if (s.stations.isNotEmpty()) ({ go("stations") }) else null); Spacer(Modifier.height(8.dp)); val top = s.stations.filter { it.depth != null }.sortedByDescending { it.depth }.take(8)
            if (top.isEmpty()) Text(if (!s.stationsAvailable) "Für diese Region ist keine kostenlose Messquelle eingebunden (verfügbar: Deutschland, Österreich, Schweiz)." else "Derzeit meldet keine Station der Umgebung eine Schneehöhe.", style = T.bodyMedium, color = c.sub)
            else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { top.forEach { x -> Column(Modifier.width(112.dp).clip(RoundedCornerShape(14.dp)).background(c.field).border(1.dp, c.divider, RoundedCornerShape(14.dp)).padding(8.dp).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) { Ic(R.drawable.ic_mountain_snow, c.text, 25.dp); Text(x.name, style = T.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("%,d m".format(java.util.Locale.GERMAN, x.elevation), style = T.labelMedium, color = c.sub); Spacer(Modifier.height(6.dp)); Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1B74BE), Color(0xFF12508A)))).padding(vertical = 5.dp), Alignment.Center) { Text(f.snow(x.depth), style = T.titleSmall, color = Color.White) } } } } }
        Glass(Modifier.fillMaxWidth()) { SectionHead("Schneehöhen-Verlauf", R.drawable.ic_chart_no_axes_column); Spacer(Modifier.height(8.dp)); ChipRow(listOf(7, 14, 30), range, { "$it Tage" }) { range = it }; Spacer(Modifier.height(10.dp)); val h = s.history.takeLast(range); LineChart(h.map { it.depth }, Color(0xFF3DB2FF), 160.dp, label = { "%.0f cm".format(it) }, xLabels = h.mapIndexed { i, d -> if (range == 7) Dates.wday(d.epochDay) else if (i % (range / 5) == 0) Dates.short(d.epochDay).replace(" ", " ") else "" }, minSpan = 8.0, floorZero = true, desc = "Verlauf der Schneehöhe über $range Tage"); Text("Modellierte Schneehöhe (Open-Meteo)", style = T.labelSmall, color = c.sub) }
        Glass(Modifier.fillMaxWidth()) { SectionHead("5-Tage-Schneeprognose", R.drawable.ic_calendar); Spacer(Modifier.height(10.dp)); Fit(350.dp, 1f, .74f) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { s.forecast.filter { it.epochDay >= t }.take(5).forEachIndexed { i, d -> val sh = RoundedCornerShape(13.dp); Column(Modifier.weight(1f).clip(sh).background(if (i == 0) Brush.verticalGradient(listOf(Color(0xFF1567AE), Color(0xFF0E3F74))) else Brush.verticalGradient(listOf(c.field, c.field))).border(1.dp, if (i == 0) Color(0xFF6CC8FF) else c.divider, sh).padding(vertical = 9.dp, horizontal = 2.dp).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) { val tx = if (i == 0) Color.White else c.text; val sb = if (i == 0) Color(0xFFD5E8FB) else c.sub
            Text(if (i == 0) "Heute" else Dates.wday(d.epochDay), style = T.labelLarge, color = tx); WxIcon(if ((d.snowfall ?: 0.0) >= .5) Condition.SNOW else d.cond, true, 40.dp, d.cond.de); Text(f.snow(d.snowfall), style = T.titleSmall, color = tx, maxLines = 1); Text("Neuschnee", style = T.labelSmall, color = sb, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible); Spacer(Modifier.height(4.dp)); Text(f.pct(d.probability), style = T.labelSmall, color = sb); Text("Höhe ${f.snow(d.depth)}".replace(' ', '\u00A0'), style = T.labelSmall, color = sb, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) } } } } }
        val near = loc ?: s.stations.filter { it.depth != null }.minByOrNull { it.distanceKm }
        if (near != null) Glass(Modifier.fillMaxWidth()) { FactGrid(listOf({ Fact(R.drawable.ic_mountain_snow, "Nächste Messung", near.name, it) }, { Fact(R.drawable.ic_ruler, "Höhe", "${near.elevation} m ü. NN", it) }, { Fact(R.drawable.ic_refresh_cw, "Letzte Messung", near.measuredAt?.let { x -> Dates.stamp(x) } ?: NA, it) }, { Fact(R.drawable.ic_map_pin, "Entfernung", "${near.distanceKm.toInt()} km · ${near.source}", it) })) }
        MountainCard(s, f) { go("maps") }
        Note("Gemessen = Wert einer Station im Umkreis von 25 km auf ähnlicher Höhe. Modellwerte können örtlich deutlich abweichen. Die Schneefallwahrscheinlichkeit ist die Niederschlagswahrscheinlichkeit in Stunden mit prognostiziertem Schneefall."); Note("Aktualisiert ${Dates.ago(s.fetchedAt)}", R.drawable.ic_refresh_cw)
    }
}
@Composable
private fun SnowFact(i: Int, a: String, b: String) = Row { Ic(i, Color(0xFFCFEFFF), 20.dp); Spacer(Modifier.width(8.dp)); Column { Text(a, style = T.labelSmall, color = Color(0xFFDCEBFB)); Text(b, style = T.titleMedium, color = Color.White) } }

@Composable
fun StationsScreen(st: AppState) { val c = LocalWp.current; val f = remember(st.settings) { Fmt(st.settings) }; val l = st.data.snow?.stations.orEmpty()
    Page(R.drawable.bg_winter, 260.dp, { BackBar("Messstationen") }) { if (l.isEmpty()) EmptyCard("Keine Stationen", "In der Umgebung gibt es keine eingebundene Messstation.", R.drawable.ic_satellite)
        else Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { l.forEachIndexed { i, x -> if (i > 0) HLine(); Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_mountain_snow, c.cyan, 24.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(x.name, style = T.titleSmall, color = c.text); Text("%,d m · %d km · %s".format(java.util.Locale.GERMAN, x.elevation, x.distanceKm.toInt(), x.source), style = T.bodySmall, color = c.sub); Text(x.measuredAt?.let { "Messung: ${Dates.stamp(it)}" } ?: "Station meldet aktuell keine Schneehöhe", style = T.bodySmall, color = c.sub) }; Column(horizontalAlignment = Alignment.End) { Text(if (x.depth == null) NA else f.snow(x.depth), style = T.titleMedium, color = if (x.depth == null) c.sub else c.text); if (x.change24h != null) Text("${f.snowDiff(x.change24h)} / 24 h", style = T.labelSmall, color = c.sub) } } } }
        Note("Quellen: Deutscher Wetterdienst, GeoSphere Austria, WSL-Institut SLF (jeweils CC BY 4.0). „n. v.“ bedeutet: kein Wert gemeldet, nicht 0 cm.") }
}
