package de.wetterpro.android.ui

import de.wetterpro.android.data.settings.FxLevel
import de.wetterpro.android.ui.fx.*
import androidx.compose.foundation.horizontalScroll
import android.Manifest
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.wetterpro.android.R
import de.wetterpro.android.ui.components.*
import de.wetterpro.android.ui.screens.*
import de.wetterpro.android.ui.theme.*
import kotlinx.coroutines.launch

private class Tab(val route: String, val title: String, val icon: Int, val iconOn: Int = icon)
private val TABS = listOf(Tab("home", "Wetter", R.drawable.ic_house, R.drawable.ic_house_fill), Tab("radar", "Radar", R.drawable.ic_radar), Tab("pollen", "Pollen", R.drawable.ic_leaf), Tab("snow", "Schnee", R.drawable.ic_snowflake), Tab("forecast", "Prognose", R.drawable.ic_chart_no_axes_column), Tab("more", "Mehr", R.drawable.ic_layout_grid))
private val PARENT = mapOf("pollen_types" to "pollen", "stations" to "snow", "day/{d}" to "forecast", "hourly" to "home", "details" to "home", "places" to "more", "maps" to "more", "alerts" to "more", "sources" to "more", "privacy" to "more", "about" to "more")

@Composable
fun AppRoot(vm: MainViewModel, route: String? = null, onRoute: () -> Unit = {}) {
    val st by vm.state.collectAsStateWithLifecycle(); val load by vm.load.collectAsStateWithLifecycle()
    WetterProTheme(st.settings.theme) { if (!st.ready) { Box(Modifier.fillMaxSize().background(LocalWp.current.bg)); return@WetterProTheme }
        val ctx = LocalContext.current; val power = remember { ctx.getSystemService(Context.POWER_SERVICE) as PowerManager }; val scaleOn = remember { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }; val fx = st.settings.animations && scaleOn && !power.isPowerSaveMode
        CompositionLocalProvider(LocalTime provides ticker(fx, 30)) {
        if (st.place == null) { CompositionLocalProvider(LocalChrome provides Chrome({}, {}, {}, {}, {}, false, 24.dp, "", fx)) { WithMessages(vm, 0.dp) { OnboardingScreen(vm) } } } else Main(vm, st, load, fx, route, onRoute)
        }
    }
}

@Composable
private fun WithMessages(vm: MainViewModel, bottom: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) { val host = remember { SnackbarHostState() }; LaunchedEffect(Unit) { vm.messages.collect { host.showSnackbar(it, duration = SnackbarDuration.Long) } }; Box(Modifier.fillMaxSize()) { content(); SnackbarHost(host, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottom)) } }

@Composable
private fun Main(vm: MainViewModel, st: AppState, load: LoadState, fx: Boolean, route: String?, onRoute: () -> Unit) {
    val nav = rememberNavController(); val scope = rememberCoroutineScope(); val drawer = rememberDrawerState(DrawerValue.Closed); val entry by nav.currentBackStackEntryAsState(); val cur = entry?.destination?.route ?: "home"; var full by rememberSaveable { mutableStateOf(false) }; var barH by remember { mutableStateOf(84.dp) }; val den = LocalDensity.current
    fun go(r: String) { if (TABS.any { it.route == r }) {
            // Tipp auf den aktiven Bereich führt immer zu dessen Übersicht zurück; „Mehr“ öffnet nie eine alte Unterseite
            val here = nav.currentDestination?.route; if (here == r) return
            val same = PARENT[here] == r || r == "more" || r == "home"
            if (same && nav.popBackStack(r, false)) return
            nav.navigate(r) { popUpTo(nav.graph.findStartDestination().id) { saveState = !same }; launchSingleTop = true; restoreState = !same }
        } else nav.navigate(r) { launchSingleTop = true } }
    LaunchedEffect(route) { if (route != null) { go(route); onRoute() } }
    LaunchedEffect(cur) { if (cur != "radar" && cur != "maps") full = false }
    BackHandler(full) { full = false }; BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    // Benachrichtigungen einmalig nach der Ortswahl anfragen (Android 13+)
    val ctx = LocalContext.current; val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}; LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33 && !de.wetterpro.android.work.Notifier.allowed(ctx)) { val p = ctx.getSharedPreferences("once", Context.MODE_PRIVATE); if (!p.getBoolean("asked", false)) { p.edit().putBoolean("asked", true).apply(); ask.launch(Manifest.permission.POST_NOTIFICATIONS) } } }
    val demo by vm.demo.collectAsStateWithLifecycle(); BackHandler(demo != null) { vm.demo.value = null }
    // Kräftige Anfangsphase des Regens: beim Öffnen, nach längerer Pause, bei Ortswechsel und in der Vorschau
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; var opened by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) { var left = 0L; val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) left = System.currentTimeMillis() else if (e == androidx.lifecycle.Lifecycle.Event.ON_START && left > 0 && System.currentTimeMillis() - left > 10 * 60_000L) opened++ }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    val glass = if (fx) glassLook(st.settings.fx, st.settings.dynamicBackground, demo, st.data.weather) else null
    val air = if (fx) airLook(st.settings.fx, st.settings.dynamicBackground, demo, st.data.weather) else null; val frost = if (fx) frostAmount(st.settings.fx, st.settings.dynamicBackground, demo, st.data.weather) else null
    val storm = fx && cur == "home" && (demo?.scene ?: if (st.settings.dynamicBackground && st.data.weather?.current?.cond == de.wetterpro.android.data.model.Condition.THUNDER) de.wetterpro.android.ui.components.Scene.THUNDER else null) == de.wetterpro.android.ui.components.Scene.THUNDER
    var navH by remember { mutableStateOf(0.dp) }; val show = cur != "radar" && cur != "maps"; val fxKey = Triple(st.place!!.id, demo, opened)
    val chrome = Chrome({ scope.launch { drawer.open() } }, { go("alerts") }, { go("settings") }, { if (!nav.popBackStack()) go("home") }, { go("places") }, st.data.alerts?.active()?.isNotEmpty() == true, barH, st.place!!.name, fx, fx && st.settings.fx == FxLevel.FULL)
    // Reihenfolge von hinten nach vorn: Inhalt, Eisblumen, Tropfen, dann Schnee, Hagel und Nebel
    AirGlass(air, fxKey, show, navH, storm) { RainGlass(glass, fxKey, show) { FrostGlass(frost, st.settings.fx == FxLevel.FULL, fxKey, show) { ModalNavigationDrawer({ Drawer(cur) { r -> scope.launch { drawer.close() }; go(r) } }, drawerState = drawer, gesturesEnabled = drawer.isOpen) { CompositionLocalProvider(LocalChrome provides chrome) { BoxWithMessages(vm, barH) {
        NavHost(nav, "home", Modifier.fillMaxSize(), enterTransition = { if (fx) fadeIn(tween(240)) + scaleIn(tween(300), .97f) else EnterTransition.None }, exitTransition = { if (fx) fadeOut(tween(150)) + scaleOut(tween(200), 1.02f) else androidx.compose.animation.ExitTransition.None }) {
            composable("home") { HomeScreen(st, load, vm, ::go) }; composable("radar") { RadarScreen(st, full) { full = it } }; composable("pollen") { PollenScreen(st, ::go) }; composable("snow") { SnowScreen(st, ::go) }; composable("forecast") { ForecastScreen(st, ::go) }; composable("more") { MoreScreen(::go) }; composable("settings") { SettingsScreen(st, vm, ::go) }
            composable("hourly") { HourlyScreen(st) }; composable("day/{d}") { DayScreen(st, it.arguments?.getString("d")?.toLongOrNull() ?: 0) }; composable("maps") { MapsScreen(st, full, { full = it }, ::go) }; composable("details") { DetailsScreen(st, ::go) }; composable("alerts") { AlertsScreen(st, vm, ::go) }; composable("places") { PlacesScreen(st, vm) { nav.popBackStack() } }
            composable("stations") { StationsScreen(st) }; composable("pollen_types") { PollenTypesScreen(st, vm) }; composable("sources") { SourcesScreen() }; composable("privacy") { PrivacyScreen() }; composable("about") { AboutScreen(vm) }
        }
        if (!full) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barH = with(den) { it.height.toDp() } }) { demo?.let { d -> if (cur == "home") DemoBar(d) { vm.demo.value = it } }; Box(Modifier.onSizeChanged { navH = with(den) { it.height.toDp() } }) { BottomBar(cur, ::go) } }
    } } } } } }
}
@Composable
private fun BoxWithMessages(vm: MainViewModel, bottom: androidx.compose.ui.unit.Dp, content: @Composable BoxScope.() -> Unit) = WithMessages(vm, bottom) { Box(Modifier.fillMaxSize(), content = content) }

/** Leiste der Effekt-Vorschau. Sagt deutlich, dass es nicht das echte Wetter ist. */
@Composable
internal fun DemoBar(sel: Demo, pick: (Demo?) -> Unit) { val c = LocalWp.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(if (c.light) Color(0xF2FFFFFF) else Color(0xF20D2140)).border(1.dp, c.border, RoundedCornerShape(18.dp)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Effekt-Vorschau", style = T.titleSmall, color = c.text); Text("Nur die Darstellung, nicht dein echtes Wetter", style = T.bodySmall, color = c.sub) }; TextButton({ pick(null) }) { Text("Beenden", style = T.labelLarge, color = c.blue) } }
        Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { Demo.entries.chunked(Demo.entries.size / 2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { d -> Chip(d.de, d == sel) { pick(d) } } } } } }
}

@Composable
private fun BottomBar(cur: String, go: (String) -> Unit) { val c = LocalWp.current; val sh = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp); val sel = if (cur == "settings") "settings" else PARENT[cur] ?: cur; val tabs = if (cur == "settings") TABS.dropLast(1) + Tab("settings", "Einstellungen", R.drawable.ic_settings) else TABS
    Box(Modifier.fillMaxWidth().clip(sh).background(c.navBar).border(1.dp, Brush.verticalGradient(listOf(if (c.light) Color(0xFFC6D6E8) else Color(0x668FB8E8), Color.Transparent)), sh).navigationBarsPadding(), Alignment.Center) { Dense(1.1f) { Row(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp)) { tabs.forEach { t -> val on = t.route == sel; val green = on && t.route == "pollen"; val ts = RoundedCornerShape(17.dp)
        val fill = if (green) listOf(Color(0xFF4E9C1F), Color(0xFF0E4A3A)) else listOf(Color(0xFF1D86E6), Color(0xFF0B4388)); val edge = if (green) Color(0xFFA7EE5A) else Color(0xFF6CC4FF); val fx = LocalChrome.current.effects; val a by animateFloatAsState(if (on) 1f else 0f, if (fx) tween(260) else snap(), label = "tab"); val pop by animateFloatAsState(if (on) 1.10f else 1f, if (fx) spring(.38f, 420f) else snap(), label = "pop")
        Column(Modifier.weight(1f).clip(ts).then(if (on) Modifier.background(Brush.verticalGradient(fill), alpha = a).border(1.dp, Brush.verticalGradient(listOf(edge.copy(alpha = a), edge.copy(alpha = .25f * a))), ts) else Modifier).selectable(on, role = Role.Tab) { go(t.route) }.heightIn(min = 56.dp).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { val col = if (on) Color.White else if (c.light) Color(0xFF3C536F) else Color(0xFFE2ECF9); Ic(if (on) t.iconOn else t.icon, col, 25.dp, modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }); Spacer(Modifier.height(3.dp)); Text(t.title, style = if (t.title.length > 10) T.labelSmall.copy(fontSize = T.labelSmall.fontSize * .92f) else T.labelMedium, color = col, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) } } } } }
}

@Composable
private fun Drawer(cur: String, go: (String) -> Unit) { val c = LocalWp.current; ModalDrawerSheet(drawerContainerColor = if (c.light) c.bg else Color(0xFF0B1B34), modifier = Modifier.widthIn(max = 310.dp)) { Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) { Box(Modifier.fillMaxWidth().clip(CardShape).background(Brush.verticalGradient(listOf(Color(0xFF17406F), Color(0xFF0B2344)))).padding(18.dp)) { Logo(Color(0xFF22A6FF)) }; Spacer(Modifier.height(10.dp))
    listOf(Triple("home", "Wetter", R.drawable.ic_house), Triple("hourly", "Stundenprognose", R.drawable.ic_clock), Triple("forecast", "5-Tage-Prognose", R.drawable.ic_chart_no_axes_column), Triple("radar", "Wetterradar", R.drawable.ic_radar), Triple("maps", "Wetterkarten", R.drawable.ic_layers), Triple("pollen", "Pollen", R.drawable.ic_leaf), Triple("snow", "Schneehöhen", R.drawable.ic_snowflake), Triple("details", "Wetterdetails", R.drawable.ic_activity), Triple("alerts", "Wetterwarnungen", R.drawable.ic_triangle_alert), Triple("places", "Standorte", R.drawable.ic_map_pin), Triple("settings", "Einstellungen", R.drawable.ic_settings)).forEach { (r, t, i) -> NavigationDrawerItem({ Text(t, style = T.bodyLarge) }, r == cur, { go(r) }, icon = { Ic(i, if (r == cur) c.blue else c.text) }, colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = c.blue.copy(alpha = .16f), unselectedContainerColor = Color.Transparent, selectedTextColor = c.text, unselectedTextColor = c.text)) } } } }
