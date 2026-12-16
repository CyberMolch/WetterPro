package de.wetterpro.android.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.wetterpro.android.R
import de.wetterpro.android.data.repo.german
import de.wetterpro.android.data.settings.RadarSource
import de.wetterpro.android.domain.Dates
import de.wetterpro.android.domain.Fmt
import de.wetterpro.android.graph
import de.wetterpro.android.ui.AppState
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.map.*
import de.wetterpro.android.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

@Composable
private fun MapBtn(icon: Int, cd: String, onClick: () -> Unit) = Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xD912263F)).border(1.dp, Color(0x55A9CBF2), CircleShape).clickable(onClickLabel = cd, onClick = onClick), Alignment.Center) { Ic(icon, Color.White, 22.dp, cd) }

@Composable
private fun MapControls(ms: MapState, lat: Double, lon: Double, zoom: Double, full: Boolean, onFull: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { MapBtn(if (full) R.drawable.ic_minimize else R.drawable.ic_maximize, if (full) "Vollbild beenden" else "Vollbild", onFull); MapBtn(R.drawable.ic_locate_fixed, "Auf Standort zentrieren") { ms.center(lat, lon, zoom) }; MapBtn(R.drawable.ic_plus, "Vergrößern") { ms.zoomBy(.8) }; MapBtn(R.drawable.ic_minus, "Verkleinern") { ms.zoomBy(-.8) } }

/** Bedienfläche (Ausschnitt), für die Bilder geladen werden; folgt der Karte nach kurzer Ruhepause. */
@OptIn(FlowPreview::class)
@Composable
private fun settledBox(ms: MapState): Box? { var b by remember(ms) { mutableStateOf<Box?>(null) }; LaunchedEffect(ms) { snapshotFlow { if (ms.w == 0 || ms.h == 0) null else ms.view }.debounce(380).collectLatest { v -> if (v == null) return@collectLatest; val o = b; if (o == null || !o.contains(v) || o.w > v.w * 2.6) b = v.expand(.22) } }; return b }

@Composable
fun RadarScreen(st: AppState, full: Boolean, setFull: (Boolean) -> Unit) { val p = st.place ?: return; val g = LocalContext.current.graph; val c = LocalWp.current; val ch = LocalChrome.current; val ms = remember(p.id, p.lat, p.lon) { MapState(p.lat, p.lon, 6.2) }; val zone = java.time.ZoneId.systemDefault().id
    var tl by remember { mutableStateOf<Timeline?>(null) }; var err by remember { mutableStateOf<String?>(null) }; var idx by rememberSaveable { mutableIntStateOf(-1) }; var play by rememberSaveable { mutableStateOf(false) }; val ready = remember { mutableStateMapOf<Long, GeoImage>() }; var retry by remember { mutableIntStateOf(0) }; val box = settledBox(ms)
    LaunchedEffect(p.id, st.settings.radar, retry) { while (true) { try { val old = tl; val n = g.maps.timeline(st.settings.radar, p.lat, p.lon); err = null; if (old?.source != n.source) ready.clear(); val atNow = idx < 0 || old == null || idx == old.frames.indexOfLast { !it.forecast }; tl = n; if (atNow) idx = n.frames.indexOfLast { !it.forecast } } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.german("Der Radardienst") }; delay(300_000) } }
    LaunchedEffect(tl, box, retry) { val t = tl ?: return@LaunchedEffect; val b = box ?: return@LaunchedEffect; val cur = idx.coerceIn(0, t.frames.lastIndex); val sem = Semaphore(3); val px = (ms.w * 1.15).toInt().coerceAtMost(820)
        coroutineScope { t.frames.indices.sortedBy { kotlin.math.abs(it - cur) }.map { i -> async { sem.withPermit { val f = t.frames[i]; try { ready[f.time] = g.maps.radar(t.source, f, b, px); if (i == cur) err = null } catch (e: CancellationException) { throw e } catch (e: Exception) { if (i == cur) err = e.german("Der Radardienst") } } } }.awaitAll() } }
    LaunchedEffect(play, tl) { val t = tl ?: return@LaunchedEffect; while (play) { delay(if (idx >= t.frames.lastIndex) 1300 else 420); var n = (idx + 1) % t.frames.size; var k = 0; while (ready[t.frames[n].time] == null && k++ < t.frames.size) n = (n + 1) % t.frames.size; idx = n } }
    val fr = tl?.frames?.getOrNull(idx); val nowI = tl?.frames?.indexOfLast { !it.forecast } ?: 0
    Column(Modifier.fillMaxSize().background(c.bg)) {
        if (!full) Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF12305A), Color(0xFF0A1B36)))).statusBarsPadding()) { Column { BrandBar(Color(0xFF22A6FF)); Row(Modifier.padding(horizontal = 12.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("Wetterradar", Modifier.weight(1f), style = T.headlineSmall, color = OnScene); PlacePicker(Modifier.widthIn(max = 180.dp), small = true) } } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            WeatherMap(ms, Modifier.fillMaxSize(), c.light, g.assets, fr?.let { ready[it.time] }, markers = listOf(Marker(p.lat, p.lon, home = true)), description = "Niederschlagsradar, ${fr?.let { Dates.time(it.time, zone) + " Uhr, " + if (it.forecast) "Vorhersage" else "Messung" } ?: "wird geladen"}")
            Box(Modifier.align(Alignment.TopEnd).then(if (full) Modifier.statusBarsPadding() else Modifier).padding(12.dp)) { MapControls(ms, p.lat, p.lon, 6.2, full) { setFull(!full) } }
            if (fr != null) Column(Modifier.align(Alignment.TopStart).then(if (full) Modifier.statusBarsPadding() else Modifier).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD912263F)).border(1.dp, if (fr.forecast) Color(0xFFFFB81C) else Color(0xFF4FC3FF), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) { Text("${Dates.time(fr.time, zone)} Uhr", style = T.titleMedium, color = Color.White); Text(if (fr.forecast) "Vorhersage" else "Radarmessung", style = T.labelMedium, color = if (fr.forecast) Color(0xFFFFC94A) else Color(0xFF8FDBFF)) }
            if (err != null) Row(Modifier.align(Alignment.Center).padding(24.dp).clip(CardShape).background(Color(0xF012263F)).clickable { retry++ }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_cloud_off, Color(0xFFFFB81C), 24.dp); Spacer(Modifier.width(12.dp)); Text("$err\nAntippen für neuen Versuch.", style = T.bodyMedium, color = Color.White) }
            else if (fr != null && ready[fr.time] == null || tl == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(34.dp), color = Color(0xFF4FC3FF), strokeWidth = 3.dp)
        }
        Column(Modifier.fillMaxWidth().background(c.card).background(if (c.light) Color.White.copy(alpha = .4f) else Color(0xFF0A1830).copy(alpha = .6f)).padding(horizontal = 14.dp).padding(top = 10.dp, bottom = (if (full) 10.dp else ch.bottomInset + 6.dp)).then(if (full) Modifier.navigationBarsPadding() else Modifier)) {
            val n = tl?.frames?.size ?: 1
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(50.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF2A7CC7), Color(0xFF134477)))).border(1.dp, Color(0x88BFE2FF), CircleShape).clickable(tl != null) { play = !play }, Alignment.Center) { Ic(if (play) R.drawable.ic_pause else R.drawable.ic_play, Color.White, 24.dp, if (play) "Pause" else "Abspielen") }; Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) { Slider(idx.coerceAtLeast(0).toFloat(), { play = false; idx = it.toInt() }, enabled = tl != null, valueRange = 0f..(n - 1).coerceAtLeast(1).toFloat(), steps = (n - 2).coerceAtLeast(0), colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = if (fr?.forecast == true) Color(0xFFFFB81C) else Color(0xFF38A8F5), inactiveTrackColor = c.divider, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent), modifier = Modifier.height(34.dp).semantics { contentDescription = "Zeitleiste"; stateDescription = fr?.let { "${Dates.time(it.time, zone)} Uhr, ${if (it.forecast) "Vorhersage" else "Messung"}" } ?: "" })
                    tl?.let { t -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf(0, (n - 1) / 4, (n - 1) / 2, 3 * (n - 1) / 4, n - 1).distinct().forEach { i -> Text(if (i == nowI) "Jetzt" else Dates.time(t.frames[i].time, zone), style = T.labelSmall, color = if (i > nowI) c.amber else c.sub) } } } } }
            Spacer(Modifier.height(8.dp)); RampLegend("Niederschlag in mm/h", Palettes.radar, listOf(0, 2, 4, 6, 8, 10, 12, 14))
            Spacer(Modifier.height(6.dp)); Text(tl?.let { "${if (it.source == RadarSource.DWD) "Deutscher Wetterdienst (CC BY 4.0), Farben angepasst" else "RainViewer.com"} · Stand ${Dates.time(it.updated, zone)} Uhr" + if (it.source == RadarSource.RAINVIEWER) " · nur Messungen, keine Vorhersage" else "" } ?: "Radardaten werden geladen …", style = T.labelSmall, color = c.sub)
        }
    }
}

@Composable
private fun RampLegend(title: String, steps: List<Palettes.Step>, marks: List<Int>) { val c = LocalWp.current; Column { Text(title, style = T.labelMedium, color = c.text); Spacer(Modifier.height(4.dp)); Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) { steps.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(Color(it.to))) } }; Row(Modifier.fillMaxWidth().padding(top = 2.dp)) { steps.forEachIndexed { i, s -> Text(if (i in marks) s.label else "", Modifier.weight(1f), style = T.labelSmall, color = c.sub, maxLines = 1, softWrap = false, textAlign = TextAlign.Start) } } } }

@Composable
fun MapsScreen(st: AppState, full: Boolean, setFull: (Boolean) -> Unit, go: (String) -> Unit) { val p = st.place ?: return; val g = LocalContext.current.graph; val c = LocalWp.current; val ms = remember(p.id, p.lat, p.lon) { MapState(p.lat, p.lon, 5.2) }; var sel by rememberSaveable { mutableStateOf(WeatherLayer.TEMP) }; var off by rememberSaveable { mutableIntStateOf(0) }; var img by remember { mutableStateOf<GeoImage?>(null) }; var err by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; val box = settledBox(ms); val f = remember(st.settings) { Fmt(st.settings) }
    val base = System.currentTimeMillis() / 3600_000L * 3600; val time = if (sel.timed) base + off * 3600L else null; val zone = java.time.ZoneId.systemDefault().id
    LaunchedEffect(sel, time, box, c.light) { if (sel == WeatherLayer.SNOWDEPTH) { img = null; err = null; busy = false; return@LaunchedEffect }; val b = box ?: return@LaunchedEffect; busy = true; err = null; delay(150); try { img = g.maps.layer(sel, time, b, (ms.w * 1.2).toInt().coerceAtMost(900), c.light) } catch (e: CancellationException) { throw e } catch (e: Exception) { img = null; err = e.german("Der Kartendienst") } finally { busy = false } }
    val stations = st.data.snow?.stations.orEmpty().filter { it.depth != null }; val mk = remember(stations, sel, p.id) { (if (sel == WeatherLayer.SNOWDEPTH) stations.map { Marker(it.lat, it.lon, f.snow(it.depth)) } else emptyList()) + Marker(p.lat, p.lon, home = true) }
    val map: @Composable (Modifier) -> Unit = { m -> Box(m) { WeatherMap(ms, Modifier.fillMaxSize(), c.light, g.assets, img, if (sel == WeatherLayer.TEMP) .68f else .85f, mk, description = "Wetterkarte ${sel.de}")
        Box(Modifier.align(Alignment.TopEnd).then(if (full) Modifier.statusBarsPadding() else Modifier).padding(10.dp)) { MapControls(ms, p.lat, p.lon, 5.2, full) { setFull(!full) } }
        Column(Modifier.align(Alignment.TopStart).then(if (full) Modifier.statusBarsPadding() else Modifier).padding(10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD912263F)).padding(horizontal = 12.dp, vertical = 7.dp)) { Text(sel.de, style = T.titleSmall, color = Color.White); if (time != null) Text("${Dates.stamp(time, zone)}", style = T.labelMedium, color = Color(0xFFFFC94A)) }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color(0xFF4FC3FF), strokeWidth = 3.dp); if (err != null) Text(err!!, Modifier.align(Alignment.Center).padding(24.dp).clip(CardShape).background(Color(0xF012263F)).padding(14.dp), style = T.bodyMedium, color = Color.White)
        if (sel == WeatherLayer.SNOWDEPTH && stations.isEmpty()) Text("Derzeit keine Messwerte in der Umgebung", Modifier.align(Alignment.BottomCenter).padding(14.dp).clip(CardShape).background(Color(0xF012263F)).padding(12.dp), style = T.bodyMedium, color = Color.White) } }
    if (full) { map(Modifier.fillMaxSize()); return }
    Page(R.drawable.bg_partly_day, 200.dp, { BackBar("Wetterkarten") { PlacePicker(Modifier.widthIn(max = 170.dp), small = true) } }) {
        map(Modifier.fillMaxWidth().height(360.dp).clip(CardShape).border(1.dp, c.border, CardShape))
        if (sel.timed) Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_clock, c.sub, 20.dp); Spacer(Modifier.width(10.dp)); Slider(off.toFloat(), { off = it.toInt() / 3 * 3 }, valueRange = 0f..72f, steps = 23, modifier = Modifier.weight(1f).height(36.dp).semantics { contentDescription = "Vorhersagezeit" }, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF38A8F5), inactiveTrackColor = c.divider, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)); Spacer(Modifier.width(8.dp)); Text(if (off == 0) "Jetzt" else "+$off h", Modifier.width(48.dp), style = T.labelLarge, color = c.text, textAlign = TextAlign.End) } }
        when (sel) { WeatherLayer.TEMP -> Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) { RampLegend("Temperatur in °C (ab)", Palettes.temp, (1..15 step 2).toList()) }; WeatherLayer.PRECIP -> Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) { RampLegend("Niederschlag in mm je Stunde (ab)", Palettes.rain1h, (0..8).toList()) }; WeatherLayer.SNOWFALL -> Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) { RampLegend("Schneefall in mm Wassergehalt (ab)", Palettes.snow, (0..8).toList()) }
            WeatherLayer.WARNINGS -> Glass(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf("Stufe 1", "Stufe 2", "Stufe 3", "Stufe 4").forEachIndexed { i, s -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).clip(CircleShape).background(alertColor(i + 1))); Spacer(Modifier.width(5.dp)); Text(s, style = T.labelMedium, color = c.sub) } } } }; else -> {} }
        WeatherLayer.entries.chunked(2).forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { l -> ImageCard(l.de, l.hint, l.res, layerIcon(l), Modifier.weight(1f), l == sel) { if (sel != l) img = null; sel = l } } } }
        Note("${sel.hint}. Quelle: ${sel.source}, Darstellung angepasst. Für Schneehöhe gibt es keine kostenlose Flächenkarte, daher werden Messwerte der Stationen gezeigt."); Note("Grundkarte: Natural Earth, Kreisgrenzen © GeoBasis-DE / BKG, Orte: GeoNames", R.drawable.ic_map)
    }
}
private fun layerIcon(l: WeatherLayer) = when (l) { WeatherLayer.PRECIP -> R.drawable.ic_cloud_rain; WeatherLayer.TEMP -> R.drawable.ic_thermometer; WeatherLayer.WIND -> R.drawable.ic_wind; WeatherLayer.CLOUDS -> R.drawable.ic_cloud; WeatherLayer.PRESSURE -> R.drawable.ic_gauge; WeatherLayer.SNOWDEPTH -> R.drawable.ic_mountain_snow; WeatherLayer.SNOWFALL -> R.drawable.ic_cloud_snow; WeatherLayer.WARNINGS -> R.drawable.ic_triangle_alert }
