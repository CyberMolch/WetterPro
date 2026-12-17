package de.wetterpro.android

import android.app.Application
import android.content.Context
import de.wetterpro.android.data.local.AppDatabase
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.remote.Geocoder
import de.wetterpro.android.data.remote.Http
import de.wetterpro.android.data.remote.WeatherProviders
import de.wetterpro.android.data.repo.LocationService
import de.wetterpro.android.data.repo.Repository
import de.wetterpro.android.data.settings.SettingsStore
import de.wetterpro.android.ui.map.MapRepo
import de.wetterpro.android.update.Updater
import de.wetterpro.android.work.Notifier
import de.wetterpro.android.work.RefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Einfache, explizite Abhängigkeiten ohne Framework. */
class Graph(c: Context) {
    val http by lazy { Http(c) }
    val assets by lazy { Assets(c) }
    val settings by lazy { SettingsStore(c) }
    val db by lazy { AppDatabase.create(c) }
    val providers by lazy { WeatherProviders(http) }
    val repo by lazy { Repository(db, http, settings, providers, assets, de.wetterpro.android.data.remote.LandscapeSource(c, http, assets)) }
    val geocoder by lazy { Geocoder(http, assets) }
    val location by lazy { LocationService(c, assets) }
    val maps by lazy { MapRepo(http) }
    val updater by lazy { Updater(c, http) }
}

class WetterProApp : Application() {
    val graph by lazy { Graph(this) }
    override fun onCreate() {
        super.onCreate()
        Notifier.channels(this)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            graph.settings.flow.map { Triple(it.autoUpdate, it.intervalMin, Unit) }.distinctUntilChanged().collect { (on, min, _) -> runCatching { RefreshWorker.schedule(this@WetterProApp, on, min) } }
        }
    }
}
val Context.graph: Graph get() = (applicationContext as WetterProApp).graph
