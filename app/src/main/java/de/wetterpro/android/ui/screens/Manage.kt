package de.wetterpro.android.ui.screens

import de.wetterpro.android.ui.fx.Demo
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as Sys
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wetterpro.android.BuildConfig
import de.wetterpro.android.R
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.settings.*
import de.wetterpro.android.domain.Dates
import de.wetterpro.android.graph
import de.wetterpro.android.ui.*
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.theme.*
import de.wetterpro.android.work.Notifier

@Composable
fun rememberLocate(vm: MainViewModel, done: (Boolean) -> Unit = {}): () -> Unit { val g = LocalContext.current.graph; val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.locate(done = done) }; return { if (g.location.granted()) vm.locate(done = done) else l.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)) } }

// ------------------------------------------------------------------ Warnungen
@Composable
fun AlertsScreen(st: AppState, vm: MainViewModel, go: (String) -> Unit) { val c = LocalWp.current; val a = st.data.alerts; val l = a?.active().orEmpty(); val z = st.data.weather?.zone ?: "Europe/Berlin"
    Page(R.drawable.bg_thunder, 260.dp, { BackBar("Wetterwarnungen") { PlacePicker(Modifier.widthIn(max = 170.dp), small = true) } }, onRefresh = { vm.refresh(true) }, refreshing = vm.load.collectAsState().value.loading) {
        if (a == null) EmptyCard("Warnungen nicht geladen", "Die amtlichen Warnungen konnten noch nicht abgerufen werden. Das bedeutet nicht, dass keine Warnungen bestehen.", R.drawable.ic_triangle_alert, "Erneut laden") { vm.refresh(true) }
        else if (a.source == null) EmptyCard("Keine amtliche Warnquelle", "Für ${st.place?.name} ist kein kostenloser amtlicher Warndienst eingebunden (verfügbar: Deutschland und Österreich). Bitte informiere dich beim örtlichen Wetterdienst.", R.drawable.ic_info)
        else if (l.isEmpty()) EmptyCard("Keine aktiven Warnungen", "Für ${st.place?.name} liegen derzeit keine amtlichen Wetterwarnungen vor.", R.drawable.ic_shield_check)
        l.forEach { x -> val col = alertColor(x.level); Glass(Modifier.fillMaxWidth(), accent = col) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_triangle_alert, if (c.light && x.level == 1) Color(0xFFB98B00) else col, 30.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(x.headline, style = T.titleMedium, color = c.text); Text("Warnstufe ${x.level} von 4 · ${listOf("Wetterwarnung", "Markantes Wetter", "Unwetter", "Extremes Unwetter")[x.level - 1]}", style = T.labelLarge, color = c.sub) } }
            Spacer(Modifier.height(10.dp)); Info("Gültig", "${Dates.stamp(x.onset, z)} bis ${x.expires?.let { Dates.until(it, z) } ?: "auf Weiteres"}"); Info("Region", x.area); Spacer(Modifier.height(6.dp)); Text(x.description, style = T.bodyMedium, color = c.text); if (x.instruction.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(x.instruction, style = T.bodyMedium, color = c.sub) }; Spacer(Modifier.height(8.dp)); Text("Quelle: ${x.source}", style = T.labelSmall, color = c.sub) } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_map, "Warnkarte", "Alle Warngebiete in Deutschland") { go("maps") }; HLine(); LinkRow(R.drawable.ic_bell_ring, "Benachrichtigungen einstellen") { go("settings") } }
        if (a != null) Note("${a.source?.let { "Quelle: $it. " } ?: ""}Abgerufen ${Dates.ago(a.fetchedAt).trimEnd('.')}. Im Hintergrund prüft Android höchstens alle 15 Minuten. Verlasse dich bei Gefahr nicht allein auf diese App.")
    }
}
@Composable
private fun Info(a: String, b: String) = Row(Modifier.padding(vertical = 2.dp)) { Text(a, Modifier.width(64.dp), style = T.bodyMedium, color = LocalWp.current.sub); Text(b, style = T.bodyMedium, color = LocalWp.current.text) }

// ------------------------------------------------------------------ Standorte
@Composable
fun PlacesScreen(st: AppState, vm: MainViewModel, done: () -> Unit) { val c = LocalWp.current; var busy by remember { mutableStateOf(false) }; val locate = rememberLocate(vm) { busy = false; if (it) done() }; var del by remember { mutableStateOf<Place?>(null) }
    Page(R.drawable.bg_partly_day, 240.dp, { BackBar("Standorte") }) { SearchBlock(vm, done)
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { busy = true; locate() }.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_locate_fixed, c.blue, 24.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text("Aktuellen Standort verwenden", style = T.bodyLarge, color = c.text); Text("Optional, nur bei geöffneter App", style = T.bodySmall, color = c.sub) }; if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = c.blue, strokeWidth = 2.5.dp) } }
        if (st.places.isNotEmpty()) Glass(Modifier.fillMaxWidth(), padding = PaddingValues(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) { st.places.forEachIndexed { i, p -> if (i > 0) HLine(); val sel = p.id == st.place?.id
            Row(verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Ort anzeigen") { vm.select(p.id); done() }.heightIn(min = 60.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) { Ic(if (sel) R.drawable.ic_check else if (p.isGps) R.drawable.ic_locate_fixed else R.drawable.ic_map_pin, if (sel) c.blue else c.sub, 22.dp, if (sel) "Ausgewählt" else null); Spacer(Modifier.width(14.dp)); Column { Text(p.name, style = T.titleMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(listOfNotNull(if (p.isGps) "Aktueller Standort" else null, p.region.ifBlank { null }).joinToString(" · "), style = T.bodySmall, color = c.sub, maxLines = 2) } }
                IconButton({ vm.favorite(p.id, !p.favorite) }) { Ic(R.drawable.ic_star, if (p.favorite) Color(0xFFFFB81C) else c.sub, 22.dp, if (p.favorite) "Favorit entfernen" else "Als Favorit markieren") }; IconButton({ del = p }) { Ic(R.drawable.ic_trash_2, c.sub, 21.dp, "${p.name} löschen") } } } }
        Note("Favoriten stehen oben und werden im Hintergrund auf Wetterwarnungen geprüft.")
    }
    del?.let { p -> AlertDialog({ del = null }, { TextButton({ vm.delete(p.id); del = null }) { Text("Löschen", color = c.red) } }, dismissButton = { TextButton({ del = null }) { Text("Abbrechen") } }, title = { Text("${p.name} löschen?") }, text = { Text("Der Ort und seine gespeicherten Wetterdaten werden von diesem Gerät entfernt.") }) }
}

@Composable
fun SearchBlock(vm: MainViewModel, done: () -> Unit) { val c = LocalWp.current; val s by vm.search.collectAsState(); val fm = LocalFocusManager.current
    Glass(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) { OutlinedTextField(s.query, vm::setQuery, Modifier.fillMaxWidth(), placeholder = { Text("Stadt oder Postleitzahl") }, leadingIcon = { Ic(R.drawable.ic_search, c.sub) }, trailingIcon = { if (s.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else if (s.query.isNotEmpty()) IconButton({ vm.setQuery("") }) { Ic(R.drawable.ic_x, c.sub, 20.dp, "Eingabe löschen") } }, singleLine = true, shape = RoundedCornerShape(12.dp), textStyle = T.bodyLarge, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fm.clearFocus() }), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.blue, unfocusedBorderColor = c.divider, focusedContainerColor = c.field, unfocusedContainerColor = c.field, focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.blue, focusedPlaceholderColor = c.sub, unfocusedPlaceholderColor = c.sub))
        val r = s.result; if (s.query.trim().length >= 2 && r != null) { Spacer(Modifier.height(4.dp)); if (r.offline) Text("Keine Verbindung: Es wird in der mitgelieferten Ortsliste gesucht.", Modifier.padding(6.dp), style = T.bodySmall, color = c.amber); if (r.items.isEmpty() && !s.busy) Text("Kein Ort gefunden. Prüfe die Schreibweise oder suche nach der Postleitzahl.", Modifier.padding(8.dp), style = T.bodyMedium, color = c.sub)
            r.items.forEach { p -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { fm.clearFocus(); vm.addPlace(p, done) }.heightIn(min = 52.dp).padding(horizontal = 8.dp).semantics(true) {}, verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_map_pin, c.sub, 20.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(p.name, style = T.bodyLarge, color = c.text); Text(p.region, style = T.bodySmall, color = c.sub) }; Ic(R.drawable.ic_plus, c.blue, 20.dp, "Hinzufügen") } } } }
}

// ------------------------------------------------------------------ Erster Start
@Composable
fun OnboardingScreen(vm: MainViewModel) { val c = LocalWp.current; var busy by remember { mutableStateOf(false) }; val locate = rememberLocate(vm) { busy = false }
    Page(R.drawable.bg_partly_day, 420.dp, { Box(Modifier.fillMaxWidth().padding(top = 26.dp), Alignment.Center) { Logo(Color(0xFF22A6FF)) } }) { Column(Modifier.fillMaxWidth().heightIn(min = 250.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) { HeroArt(de.wetterpro.android.data.model.Condition.PARTLY, true, LocalChrome.current.effects, size = 210.dp); Text("Willkommen bei WetterPro", style = T.headlineMedium, color = OnScene); Spacer(Modifier.height(6.dp)); Text("Für welchen Ort möchtest du das Wetter sehen?", style = T.bodyLarge, color = OnSceneSub, textAlign = TextAlign.Center); Spacer(Modifier.height(10.dp)) }
        SearchBlock(vm) {}
        Glass(Modifier.fillMaxWidth(), onClick = { busy = true; locate() }) { Row(verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_locate_fixed, c.blue, 26.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text("Aktuellen Standort verwenden", style = T.titleMedium, color = c.text); Text("Freiwillig. Du kannst die Freigabe jederzeit in Android widerrufen.", style = T.bodySmall, color = c.sub) }; if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = c.blue, strokeWidth = 2.5.dp) else Ic(R.drawable.ic_chevron_right, c.sub) } }
        Note("Keine Anmeldung, keine Werbung, kein Tracking. Für Wetterdaten werden nur die Koordinaten des gewählten Ortes an die Wetterdienste übertragen.", R.drawable.ic_shield_check) }
}

// ------------------------------------------------------------------ Einstellungen
@Composable
fun SettingsScreen(st: AppState, vm: MainViewModel, go: (String) -> Unit) { val c = LocalWp.current; val s = st.settings; val ctx = LocalContext.current; var tick by remember { mutableIntStateOf(0) }; val allowed = remember(tick) { Notifier.allowed(ctx) }; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }; var prov by remember { mutableStateOf(false) }
    fun notifyOn(f: (Settings) -> Settings, on: Boolean) { vm.set(f); if (on && !Notifier.allowed(ctx)) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else ctx.startActivity(Intent(Sys.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Sys.EXTRA_APP_PACKAGE, ctx.packageName)) } }
    Page(R.drawable.bg_partly_day, 270.dp, { BackBar("") ; Box(Modifier.fillMaxWidth().height(56.dp), Alignment.Center) { Logo(Color(0xFF22A6FF)) } }) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(56.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x8C2A3B63)).border(1.dp, Color(0x40C6DAFF), RoundedCornerShape(15.dp)), Alignment.Center) { Ic(R.drawable.ic_settings, OnScene, 32.dp) }; Spacer(Modifier.width(14.dp)); Column { Text("Einstellungen", style = T.headlineMedium, color = OnScene); Text("Passe die App an deine Bedürfnisse an.", style = T.bodyMedium, color = OnSceneSub) } }
        Section(R.drawable.ic_map_pin, "Standorte", "Verwalte deine gespeicherten Orte.", { go("places") }) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { st.places.take(6).forEach { p -> Chip(p.name, p.id == st.place?.id, icon = if (p.isGps) R.drawable.ic_locate_fixed else R.drawable.ic_map_pin) { vm.select(p.id) } }; Chip("Standort hinzufügen", false, icon = R.drawable.ic_plus) { go("places") } } }
        Section(R.drawable.ic_thermometer, "Einheiten", "Lege Maßeinheiten für die Wetterdaten fest.") { Lab("Temperatur"); ChipRow(TempUnit.entries, s.temp, { "${it.sym} ${it.de}" }) { x -> vm.set { it.copy(temp = x) } }; Lab("Wind"); ChipRow(WindUnit.entries, s.wind, { it.de }) { x -> vm.set { it.copy(wind = x) } }; Lab("Luftdruck"); ChipRow(PressureUnit.entries, s.pressure, { it.de }) { x -> vm.set { it.copy(pressure = x) } }; Lab("Niederschlag"); ChipRow(PrecipUnit.entries, s.precip, { if (it == PrecipUnit.MM) "mm / cm" else "Zoll" }) { x -> vm.set { it.copy(precip = x) } } }
        Section(R.drawable.ic_bell, "Benachrichtigungen", "Wichtige Wetterinformationen direkt erhalten.") { if (!allowed) { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.amber.copy(alpha = .16f)).clickable(role = Role.Button) { notifyOn({ it }, true) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_triangle_alert, c.amber, 20.dp); Spacer(Modifier.width(10.dp)); Text("Benachrichtigungen sind in Android noch nicht erlaubt. Hier antippen.", style = T.bodyMedium, color = c.text) } }
            SwitchRow(R.drawable.ic_triangle_alert, "Wetterwarnungen", s.notifyAlerts, "Amtliche Warnungen (DWD, GeoSphere Austria)") { on -> notifyOn({ it.copy(notifyAlerts = on) }, on) }; if (s.notifyAlerts) { ChipRow(listOf(1, 2, 3), s.notifyAlertLevel, { listOf("Alle", "Ab markant", "Nur Unwetter")[it - 1] }) { x -> vm.set { it.copy(notifyAlertLevel = x) } } }
            HLine(Modifier.padding(top = 8.dp)); SwitchRow(R.drawable.ic_umbrella, "Regen- und Schneefallwarnung", s.notifySnow) { on -> notifyOn({ it.copy(notifySnow = on) }, on) }; HLine(); SwitchRow(R.drawable.ic_leaf, "Pollenbelastung", s.notifyPollen, "Ab Stufe „Hoch“ für deine Auswahl") { on -> notifyOn({ it.copy(notifyPollen = on) }, on) }; HLine(); SwitchRow(R.drawable.ic_download, "Neue App-Versionen", s.notifyUpdates) { on -> notifyOn({ it.copy(notifyUpdates = on) }, on) } }
        Section(R.drawable.ic_layers, "Wetterdaten & Inhalte", "Wähle die Inhalte der Startseite.") { HomeCard.entries.chunked(2).forEach { r -> Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { h -> Check(h.de, h in s.home, Modifier.weight(1f)) { on -> vm.set { it.copy(home = if (on) it.home + h else it.home - h) } } } } }; HLine(Modifier.padding(vertical = 4.dp)); LinkRow(R.drawable.ic_leaf, "Meine Pollenarten", value = "${s.pollenTypes.size}") { go("pollen_types") } }
        Section(R.drawable.ic_palette, "Design & Darstellung", "Passe das Aussehen der App an.") { ChipRow(ThemeMode.entries, s.theme, { it.de }, { when (it) { ThemeMode.DARK -> R.drawable.ic_moon; ThemeMode.LIGHT -> R.drawable.ic_sun; else -> R.drawable.ic_sun_moon } }) { x -> vm.set { it.copy(theme = x) } }; Spacer(Modifier.height(6.dp)); SwitchRow(R.drawable.ic_image, "Dynamische Wetterhintergründe", s.dynamicBackground, "Passend zu Wetter und Tageszeit") { on -> vm.set { it.copy(dynamicBackground = on) } }; HLine(); Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Ic(R.drawable.ic_activity, c.text, 22.dp); Spacer(Modifier.width(14.dp)); Column { Text("Animationen", style = T.bodyLarge, color = c.text); Text("Ruhen automatisch im Energiesparmodus", style = T.bodySmall, color = c.sub) } }; Spacer(Modifier.height(8.dp)); ChipRow(FxLevel.entries, s.fx, { it.de }) { x -> vm.set { it.copy(fx = x) } }; if (s.fx != FxLevel.OFF) LinkRow(R.drawable.ic_eye, "Effekte ansehen", "Wolken, Regen und Gewitter ausprobieren") { vm.demo.value = Demo.REGEN; go("home") } }
        Section(R.drawable.ic_cloud, "Wetteranbieter", "Wähle deine bevorzugte Datenquelle (kostenlos).") { val ps = vm.g.providers.all; val cur = vm.g.providers.byId(s.provider)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(c.field).border(1.dp, c.border, RoundedCornerShape(13.dp)).clickable(role = Role.Button) { prov = !prov }.heightIn(min = 50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text("${cur.title} (${cur.subtitle})", Modifier.weight(1f), style = T.bodyLarge, color = c.text, maxLines = 2); Ic(R.drawable.ic_chevron_down, c.sub) }
            if (prov) ps.forEach { p -> val ok = st.place?.let { p.covers(it) } ?: true; Row(Modifier.fillMaxWidth().clickable(enabled = ok, role = Role.RadioButton) { vm.set { it.copy(provider = p.id) }; prov = false }.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) { RadioButton(p.id == s.provider, null, enabled = ok); Spacer(Modifier.width(10.dp)); Column { Text(p.title, style = T.bodyLarge, color = if (ok) c.text else c.sub); Text(if (ok) p.subtitle else "Für den aktuellen Ort nicht verfügbar", style = T.bodySmall, color = c.sub) } } }
            Spacer(Modifier.height(6.dp)); Lab("Radarquelle"); ChipRow(RadarSource.entries, s.radar, { it.de }) { x -> vm.set { it.copy(radar = x) } }; Spacer(Modifier.height(6.dp)); HLine(); SwitchRow(R.drawable.ic_refresh_cw, "Automatische Aktualisierung", s.autoUpdate, "Für Widgets und Benachrichtigungen nötig") { on -> vm.set { it.copy(autoUpdate = on) } }; if (s.autoUpdate) { Lab("Aktualisierungsintervall"); ChipRow(listOf(15, 30, 60, 180, 360), s.intervalMin, { if (it < 60) "$it min" else "${it / 60} h" }) { x -> vm.set { it.copy(intervalMin = x) } } } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_shield_check, "Datenschutz") { go("privacy") }; HLine(); LinkRow(R.drawable.ic_file_text, "Datenquellen und Lizenzen") { go("sources") }; HLine(); LinkRow(R.drawable.ic_info, "Über WetterPro und Updates", value = BuildConfig.VERSION_NAME) { go("about") } }
    }
}
@Composable
private fun Lab(t: String) = Text(t, Modifier.padding(top = 8.dp, bottom = 5.dp), style = T.labelMedium, color = LocalWp.current.sub)
@Composable
private fun Section(icon: Int, title: String, sub: String, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Glass(Modifier.fillMaxWidth()) { val c = LocalWp.current; Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically) { Ic(icon, c.text, 27.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(title, style = T.titleMedium, color = c.text); Text(sub, style = T.bodySmall, color = c.sub) }; if (onClick != null) Ic(R.drawable.ic_chevron_right, c.sub, 20.dp) }; Spacer(Modifier.height(10.dp)); content() }
@Composable
private fun Check(t: String, on: Boolean, m: Modifier, f: (Boolean) -> Unit) { val c = LocalWp.current; val sh = RoundedCornerShape(11.dp); Row(m.clip(sh).background(c.field).border(1.dp, c.divider, sh).clickable(role = Role.Checkbox) { f(!on) }.heightIn(min = 46.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (on) Color(0xFF0E9BFF) else Color.Transparent).border(1.5.dp, if (on) Color(0xFF0E9BFF) else c.sub, RoundedCornerShape(6.dp)), Alignment.Center) { if (on) Ic(R.drawable.ic_check, Color.White, 15.dp, "Aktiv") }; Spacer(Modifier.width(9.dp)); Text(t, style = T.bodyMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis) } }

// ------------------------------------------------------------------ Mehr
@Composable
fun MoreScreen(go: (String) -> Unit) { val c = LocalWp.current
    Page(R.drawable.bg_partly_day, 280.dp, { BrandBar(Color(0xFF22A6FF)) }) { PageTitle(R.drawable.ic_layout_grid, "Mehr", "Weitere Funktionen", Color(0xFF7CC8FF)) { PlacePicker(small = true) }
        listOf(listOf(Triple("Wetterkarten", "8 Ebenen", R.drawable.map_temp) to ("maps" to R.drawable.ic_layers), Triple("Wetterradar", "Messung und Vorhersage", R.drawable.map_precip) to ("radar" to R.drawable.ic_radar)), listOf(Triple("Warnungen", "Amtlich, mit Warnkarte", R.drawable.map_warn) to ("alerts" to R.drawable.ic_triangle_alert), Triple("Stundenprognose", "24 Stunden", R.drawable.bg_sunset) to ("hourly" to R.drawable.ic_clock))).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { (a, b) -> ImageCard(a.first, a.second, a.third, b.second, Modifier.weight(1f)) { go(b.first) } } } }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { listOf(Triple(R.drawable.ic_activity, "Wetterdetails", "details") to "Wind, UV, Luftqualität, Sonne und Mond", Triple(R.drawable.ic_map_pin, "Standorte", "places") to "Suchen, Favoriten, wechseln", Triple(R.drawable.ic_satellite, "Schneemessstationen", "stations") to "Messwerte in der Umgebung", Triple(R.drawable.ic_settings, "Einstellungen", "settings") to "Anbieter, Einheiten, Design", Triple(R.drawable.ic_file_text, "Datenquellen und Lizenzen", "sources") to null, Triple(R.drawable.ic_shield_check, "Datenschutz", "privacy") to null, Triple(R.drawable.ic_info, "Über WetterPro und Updates", "about") to "Version ${BuildConfig.VERSION_NAME}").forEachIndexed { i, (x, s) -> if (i > 0) HLine(); LinkRow(x.first, x.second, s) { go(x.third) } } }
        Note("Tipp: Lege ein WetterPro-Widget auf deinen Startbildschirm. Halte dazu eine freie Stelle gedrückt und wähle „Widgets“.", R.drawable.ic_smartphone, color = c.sub) }
}

@Composable
private fun TextPage(title: String, blocks: List<Pair<String, String>>, extra: @Composable ColumnScope.() -> Unit = {}) = Page(R.drawable.bg_partly_day, 220.dp, { BackBar(title) }) { val c = LocalWp.current; blocks.forEach { (h, t) -> Glass(Modifier.fillMaxWidth()) { Text(h, style = T.titleMedium, color = c.text); Spacer(Modifier.height(5.dp)); Text(t, style = T.bodyMedium, color = c.sub) } }; extra() }

@Composable
fun SourcesScreen() { val ctx = LocalContext.current; var lic by remember { mutableStateOf(false) }
    TextPage("Datenquellen und Lizenzen", listOf(
        "Open-Meteo" to "Wettervorhersage, DWD-ICON-Modell, Schneemodell, Luftqualität, Ortssuche. Weather data by Open-Meteo.com, Lizenz CC BY 4.0. Die freie Schnittstelle ist nur für nichtkommerzielle Nutzung bestimmt.",
        "Deutscher Wetterdienst (DWD)" to "Radar und Niederschlagsvorhersage (RV), Wetterkarten, amtliche Warnungen, Pollenflug-Gefahrenindex, Schneehöhen der Stationen. Quelle: Deutscher Wetterdienst, CC BY 4.0. Farben und Darstellung wurden angepasst.",
        "Bright Sky" to "Aufbereitung von DWD-Stationsdaten und MOSMIX-Vorhersagen. Datenbasis: Deutscher Wetterdienst.", "MET Norway" to "Wettervorhersage Locationforecast 2.0. Data from MET Norway, CC BY 4.0.",
        "Copernicus CAMS" to "Pollen- und Luftqualitätsmodell für Europa über Open-Meteo. Enthält veränderte Informationen des Copernicus Atmosphere Monitoring Service. Weder die Europäische Kommission noch das ECMWF sind für die Nutzung verantwortlich.",
        "RainViewer" to "Radar außerhalb Deutschlands. Weather data by RainViewer (rainviewer.com), freie Schnittstelle für persönliche Nutzung.", "GeoSphere Austria" to "Schneehöhen und Wetterwarnungen in Österreich, CC BY 4.0.", "WSL-Institut für Schnee- und Lawinenforschung SLF" to "Schneehöhen in der Schweiz (IMIS), CC BY 4.0.",
        "Karten und Orte" to "Grundkarte: Natural Earth (gemeinfrei). Kreisgrenzen: © GeoBasis-DE / BKG (Daten verändert). Orte und Postleitzahlen: GeoNames, CC BY 4.0. Landschaftstyp des Ortes: Küsten und Seen aus Natural Earth, Höhen aus dem Copernicus DEM GLO-90 (© DLR e.V. 2010–2014 und © Airbus Defence and Space GmbH 2014–2018, bereitgestellt unter COPERNICUS durch die Europäische Union und die ESA) über Open-Meteo. Die Landschaftsbilder sind typische Darstellungen, keine Aufnahmen des Ortes.", "Satellitenbild" to "© EUMETSAT / DWD",
        "Software und Gestaltung" to "Kotlin, Jetpack Compose, Material 3, Room, DataStore, WorkManager, Glance, Retrofit, OkHttp (Apache-Lizenz 2.0). Symbole: Lucide (ISC). Schrift: Figtree (SIL Open Font License 1.1).")) { Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_external_link, "Vollständige Lizenzübersicht", "LICENSES.md auf GitHub") { open(ctx, BuildConfig.PROJECT_URL + "/blob/main/LICENSES.md") } } }
}
private fun open(c: android.content.Context, u: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

@Composable
fun PrivacyScreen() = TextPage("Datenschutz", listOf(
    "Kurz gesagt" to "WetterPro hat keine Werbung, kein Tracking, kein Nutzerkonto und keinen eigenen Server. Alles Persönliche bleibt auf deinem Gerät.",
    "Standort" to "Die Standortfreigabe ist freiwillig und wird nur bei geöffneter App genutzt. Die Position wird auf etwa 100 Meter gerundet. Den Ortsnamen bestimmt die App ohne Internet aus einer mitgelieferten Ortsliste. Ohne Freigabe funktioniert alles über die Ortssuche.",
    "Was übertragen wird" to "Für Wetter, Pollen, Schnee und Warnungen sendet die App die Koordinaten des gewählten Ortes direkt und verschlüsselt an die genutzten Dienste: Open-Meteo, DWD, Bright Sky, MET Norway und GeoSphere Austria. Bei der Ortssuche wird der Suchbegriff an Open-Meteo gesendet. Für Karten wird der Ausschnitt an den DWD oder RainViewer übertragen. Für die Update-Prüfung ruft die App eine Datei bei GitHub ab. Wie bei jedem Internetabruf sehen diese Dienste deine IP-Adresse.",
    "Was gespeichert wird" to "Orte, Favoriten, Einstellungen und die zuletzt geladenen Wetterdaten liegen nur auf deinem Gerät. Falls du die Android-Sicherung nutzt, können sie Teil deiner verschlüsselten Sicherung sein.",
    "Berechtigungen" to "Internet und Netzwerkstatus: Daten laden. Standort (freiwillig): Wetter vor Ort. Benachrichtigungen (freiwillig): Warnungen. Apps installieren: nur, wenn du ein WetterPro-Update selbst startest.",
    "Löschen" to "Einzelne Orte löschst du unter Standorte. Beim Deinstallieren der App werden alle Daten vom Gerät entfernt."))

@Composable
fun AboutScreen(vm: MainViewModel) { val c = LocalWp.current; val ctx = LocalContext.current; val u by vm.update.collectAsState(); LaunchedEffect(Unit) { vm.resumeUpdate() }; val perm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { (vm.update.value as? UpdateState.Ready)?.let { r -> if (vm.g.updater.canInstall()) ctx.startActivity(vm.g.updater.installIntent(r.f)) } }
    Page(R.drawable.bg_partly_day, 300.dp, { BackBar("Über WetterPro") }) { Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Image(androidx.compose.ui.res.painterResource(R.drawable.ic_logo), null, Modifier.size(110.dp, 82.dp)); Text("WetterPro", style = T.headlineMedium, color = OnScene); Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = T.bodyMedium, color = OnSceneSub) }
        Glass(Modifier.fillMaxWidth()) { SectionHead("App-Aktualisierung", R.drawable.ic_download); Spacer(Modifier.height(6.dp)); when (val x = u) {
            UpdateState.Idle -> Text("Neue Versionen werden über das Projekt auf GitHub bereitgestellt und über die vorhandene App installiert. Deine Orte und Einstellungen bleiben erhalten.", style = T.bodyMedium, color = c.sub); UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Suche nach Updates …", style = T.bodyMedium, color = c.sub) }
            UpdateState.Latest -> Text("WetterPro ist auf dem neuesten Stand.", style = T.bodyLarge, color = c.text); is UpdateState.Failed -> Text(x.msg, style = T.bodyMedium, color = c.amber)
            is UpdateState.Available -> { Text("Version ${x.i.versionName} ist verfügbar", style = T.titleMedium, color = c.text); x.i.changelog.forEach { Text("• $it", style = T.bodyMedium, color = c.sub) } }
            is UpdateState.Loading -> { Text("Version ${x.i.versionName} wird geladen … ${(x.p * 100).toInt()} %", style = T.bodyMedium, color = c.text); Spacer(Modifier.height(8.dp)); LinearProgressIndicator({ x.p }, Modifier.fillMaxWidth()) }
            is UpdateState.Ready -> Text("Version ${x.i.versionName} ist geladen. Prüfsumme und Signatur stimmen.", style = T.bodyMedium, color = c.text) }
            Spacer(Modifier.height(12.dp)); when (val x = u) { is UpdateState.Available -> Chip("Update laden", true, Modifier.fillMaxWidth(), R.drawable.ic_download) { vm.download(x.i) }; is UpdateState.Ready -> Chip("Jetzt installieren", true, Modifier.fillMaxWidth(), R.drawable.ic_check) { if (vm.g.updater.canInstall()) ctx.startActivity(vm.g.updater.installIntent(x.f)) else perm.launch(vm.g.updater.permissionIntent()) }; is UpdateState.Loading, UpdateState.Checking -> {}; else -> Chip("Nach Updates suchen", true, Modifier.fillMaxWidth(), R.drawable.ic_refresh_cw) { vm.checkUpdate() } } }
        Glass(Modifier.fillMaxWidth()) { Text("Neu in 1.2.0", style = T.titleMedium, color = c.text); Spacer(Modifier.height(4.dp)); Text("Die Startseite zeigt eine Landschaft, die zu deinem Ort passt, und neue Wetterillustrationen, abgestimmt auf Wetter, Schneedecke und Tageszeit. Wolken werden live berechnet. Regen, Schnee, Frost, Hagel und Nebel laufen über den ganzen Bildschirm; unter Einstellungen wählst du Aus, Dezent oder Voll.", style = T.bodyMedium, color = c.sub) }
        Glass(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) { LinkRow(R.drawable.ic_external_link, "Projekt auf GitHub", "Quellcode, Versionen, Hinweise") { open(ctx, BuildConfig.PROJECT_URL) } }
        Note("WetterPro ist eine private, nichtkommerzielle App und kein Angebot des Deutschen Wetterdienstes. Alle Angaben ohne Gewähr.") }
}
