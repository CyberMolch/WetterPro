package de.wetterpro.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.remote.Geocoder
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.graph
import de.wetterpro.android.update.UpdateInfo
import de.wetterpro.android.widget.Widgets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class AppState(val settings: Settings = Settings(), val places: List<Place> = emptyList(), val place: Place? = null, val data: Bundle = Bundle(), val ready: Boolean = false)
data class LoadState(val loading: Boolean = false, val errors: List<String> = emptyList())
data class SearchState(val query: String = "", val busy: Boolean = false, val result: Geocoder.Result? = null)
sealed interface UpdateState { data object Idle : UpdateState; data object Checking : UpdateState; data object Latest : UpdateState; data class Available(val i: UpdateInfo) : UpdateState; data class Loading(val i: UpdateInfo, val p: Float) : UpdateState; data class Ready(val i: UpdateInfo, val f: File) : UpdateState; data class Failed(val msg: String) : UpdateState }

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    val g = app.graph
    val state: StateFlow<AppState> = combine(g.settings.flow, g.repo.places) { s, p -> s to p }.flatMapLatest { (s, p) ->
        val cur = p.firstOrNull { it.id == s.placeId } ?: p.firstOrNull()
        (if (cur == null) flowOf(Bundle()) else g.repo.bundle(cur.id)).map { AppState(s, p, cur, it, true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppState())

    /** Laufende Effekt-Vorschau; rein optisch, wird nicht gespeichert. */
    val demo = MutableStateFlow<de.wetterpro.android.ui.fx.Demo?>(null)
    private val _load = MutableStateFlow(LoadState()); val load = _load.asStateFlow()
    private val query = MutableStateFlow(""); private val _search = MutableStateFlow(SearchState()); val search = _search.asStateFlow()
    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle); val update = _update.asStateFlow()
    private val _msg = MutableSharedFlow<String>(extraBufferCapacity = 4); val messages = _msg.asSharedFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { state.filter { it.ready && it.place != null }.map { Triple(it.place!!.id, it.place.lat to it.place.lon, it.settings.provider) }.distinctUntilChanged().collect { refresh() } }
        viewModelScope.launch { query.debounce(350).collectLatest { q -> if (q.trim().length < 2) _search.value = SearchState(q) else { _search.value = SearchState(q, true, _search.value.result); _search.value = SearchState(q, false, g.geocoder.search(q)) } } }
    }

    fun refresh(force: Boolean = false) { job?.cancel(); job = viewModelScope.launch { val p = state.value.place ?: return@launch; _load.value = LoadState(true); val e = try { g.repo.refresh(p, force) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (x: Exception) { listOf("Aktualisierung fehlgeschlagen.") }; _load.value = LoadState(false, e); Widgets.updateAll(getApplication()) } }
    /** Beim Öffnen: GPS-Ort nachführen und veraltete Daten erneuern. */
    fun onResume() = viewModelScope.launch { val st = state.first { it.ready }; if (st.place?.isGps == true) locate(silent = true); refresh() }
    fun set(f: (Settings) -> Settings) = viewModelScope.launch { g.settings.update(f); Widgets.updateAll(getApplication()) }
    fun select(id: Long) = set { it.copy(placeId = id, onboarded = true) }
    fun setQuery(q: String) { query.value = q; _search.value = _search.value.copy(query = q) }
    fun addPlace(p: Place, done: () -> Unit = {}) = viewModelScope.launch { val id = g.repo.add(p.copy(country = p.country.substringBefore(" · "))); g.settings.update { it.copy(placeId = id, onboarded = true) }; setQuery(""); done() }
    fun delete(id: Long) = viewModelScope.launch { g.repo.delete(id) }
    fun favorite(id: Long, f: Boolean) = viewModelScope.launch { g.repo.favorite(id, f) }
    fun locate(silent: Boolean = false, done: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val p = g.location.locate()
        if (p == null) { if (!silent) _msg.emit(if (!g.location.granted()) "Ohne Standortfreigabe kannst du jeden Ort über die Suche hinzufügen." else if (!g.location.enabled()) "Der Standort ist auf diesem Gerät ausgeschaltet." else "Der Standort konnte nicht bestimmt werden. Bitte versuche es im Freien erneut oder nutze die Ortssuche."); done(false); return@launch }
        val old = g.repo.placeList().firstOrNull { it.isGps }
        val id = if (old != null && de.wetterpro.android.domain.Geo.distanceKm(old.lat, old.lon, p.lat, p.lon) < 1) old.id else g.repo.setGps(p)
        if (!silent) g.settings.update { it.copy(placeId = id, onboarded = true) }; done(true)
    }
    fun resumeUpdate() = viewModelScope.launch { if (_update.value == UpdateState.Idle) g.updater.pending()?.let { (i, f) -> if (_update.value == UpdateState.Idle) _update.value = UpdateState.Ready(i, f) } }
    fun checkUpdate() = viewModelScope.launch { _update.value = UpdateState.Checking; _update.value = try { g.updater.check()?.let { UpdateState.Available(it) } ?: UpdateState.Latest } catch (e: Exception) { UpdateState.Failed(if ((e as? retrofit2.HttpException)?.code() == 404) "Es wurde noch kein Update veröffentlicht." else "Die Update-Prüfung ist gerade nicht erreichbar.") } }
    fun download(i: UpdateInfo) = viewModelScope.launch { _update.value = UpdateState.Loading(i, 0f); _update.value = try { UpdateState.Ready(i, g.updater.download(i) { _update.value = UpdateState.Loading(i, it) }) } catch (e: Exception) { UpdateState.Failed(e.message ?: "Download fehlgeschlagen.") } }
    fun say(s: String) { _msg.tryEmit(s) }
}
