package de.wetterpro.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.wetterpro.android.ui.AppRoot
import de.wetterpro.android.ui.fx.Demo
import de.wetterpro.android.ui.MainViewModel
import de.wetterpro.android.ui.theme.isLight
import de.wetterpro.android.work.Notifier

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private var route by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen(); super.onCreate(savedInstanceState); splash.setKeepOnScreenCondition { !vm.state.value.ready }
        if (savedInstanceState == null) open(intent)
        setContent { val st by vm.state.collectAsStateWithLifecycle(); val light = isLight(st.settings.theme)
            // Kopfbereich ist immer ein dunkles Landschaftsbild: helle Statusleistensymbole
            LaunchedEffect(light) { enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)) }
            AppRoot(vm, route) { route = null } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); open(intent) }
    /** Ziel aus Benachrichtigung oder Widget; „effekte/NAME“ öffnet die Effekt-Vorschau (auch für Gerätetests). */
    private fun open(i: Intent) { val r = i.getStringExtra(Notifier.EXTRA_ROUTE) ?: return; val d = r.substringAfter("effekte/", "").let { n -> Demo.entries.firstOrNull { it.name == n } }; if (d != null) { vm.demo.value = d; route = "home" } else route = r.takeIf(ROUTES::contains) }
    override fun onStart() { super.onStart(); vm.onResume() }
    private companion object { val ROUTES = setOf("home", "alerts", "pollen", "snow", "hourly", "forecast", "about", "radar") }
}
