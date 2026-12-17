package de.wetterpro.android.data.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import de.wetterpro.android.data.model.PollenType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

enum class ThemeMode(val de: String) { DARK("Dunkel"), LIGHT("Hell"), AUTO("Automatisch") }
enum class TempUnit(val de: String, val sym: String) { C("Celsius", "°C"), F("Fahrenheit", "°F") }
enum class WindUnit(val de: String) { KMH("km/h"), MPH("mph"), MS("m/s"), KN("kn") }
enum class PressureUnit(val de: String) { HPA("hPa"), INHG("inHg"), MMHG("mmHg") }
enum class PrecipUnit(val de: String) { MM("mm"), INCH("in") }
enum class RadarSource(val de: String) { AUTO("Automatisch"), DWD("DWD"), RAINVIEWER("RainViewer") }
/** Umfang der Animationen. */
enum class FxLevel(val de: String) { OFF("Aus"), SOFT("Dezent"), FULL("Voll") }
enum class HomeCard(val de: String, val default: Boolean = true) {
    POLLEN("Pollenvorhersage"), RADAR("Wetterradar"), SNOW("Schneehöhen"), MAPS("Wetterkarten"), MOUNTAIN("Bergwetter"), UV("UV-Index"), HOURLY("Stundenprognose"), DETAILS("Wetterdetails")
}

data class Settings(
    val placeId: Long = 0, val provider: String = "open-meteo", val autoUpdate: Boolean = true, val intervalMin: Int = 60,
    val temp: TempUnit = TempUnit.C, val wind: WindUnit = WindUnit.KMH, val pressure: PressureUnit = PressureUnit.HPA, val precip: PrecipUnit = PrecipUnit.MM,
    val notifyAlerts: Boolean = true, val notifyAlertLevel: Int = 1, val notifyPollen: Boolean = true, val notifySnow: Boolean = true, val notifyUpdates: Boolean = true,
    val dynamicBackground: Boolean = true, val fx: FxLevel = FxLevel.FULL, val theme: ThemeMode = ThemeMode.DARK,
    val home: Set<HomeCard> = HomeCard.entries.filter { it.default }.toSet(), val pollenTypes: Set<PollenType> = PollenType.entries.toSet(),
    val radar: RadarSource = RadarSource.AUTO, val onboarded: Boolean = false, val loaded: Boolean = false,
) { val animations get() = fx != FxLevel.OFF }

private val Context.store by preferencesDataStore("settings")

/** Schlüsselnamen dauerhaft beibehalten – sonst gehen Einstellungen bei Updates verloren. */
class SettingsStore(private val c: Context) {
    private object K {
        val place = longPreferencesKey("place_id"); val provider = stringPreferencesKey("provider"); val auto = booleanPreferencesKey("auto_update"); val interval = intPreferencesKey("interval_min")
        val temp = stringPreferencesKey("unit_temp"); val wind = stringPreferencesKey("unit_wind"); val pressure = stringPreferencesKey("unit_pressure"); val precip = stringPreferencesKey("unit_precip")
        val nAlert = booleanPreferencesKey("notify_alerts"); val nLevel = intPreferencesKey("notify_alert_level"); val nPollen = booleanPreferencesKey("notify_pollen"); val nSnow = booleanPreferencesKey("notify_snow"); val nUpd = booleanPreferencesKey("notify_updates")
        val bg = booleanPreferencesKey("dynamic_background"); val anim = booleanPreferencesKey("animations"); val fx = stringPreferencesKey("fx_level"); val theme = stringPreferencesKey("theme")
        val homeOff = stringSetPreferencesKey("home_hidden"); val pollenOff = stringSetPreferencesKey("pollen_hidden"); val radar = stringPreferencesKey("radar_source"); val onb = booleanPreferencesKey("onboarded")
    }
    private inline fun <reified T : Enum<T>> e(s: String?, d: T): T = enumValues<T>().firstOrNull { it.name == s } ?: d

    /** Vor 1.2 gab es nur An/Aus; „Aus“ bleibt beim Update erhalten. */
    private fun level(p: Preferences): FxLevel = e(p[K.fx], if (p[K.anim] == false) FxLevel.OFF else FxLevel.FULL)

    val flow: Flow<Settings> = c.store.data.catch { emit(emptyPreferences()) }.map { p ->
        val d = Settings()
        Settings(p[K.place] ?: 0, p[K.provider] ?: d.provider, p[K.auto] ?: true, p[K.interval] ?: 60, e(p[K.temp], d.temp), e(p[K.wind], d.wind), e(p[K.pressure], d.pressure), e(p[K.precip], d.precip),
            p[K.nAlert] ?: true, p[K.nLevel] ?: 1, p[K.nPollen] ?: true, p[K.nSnow] ?: true, p[K.nUpd] ?: true, p[K.bg] ?: true, level(p), e(p[K.theme], d.theme),
            (p[K.homeOff] ?: emptySet()).let { off -> HomeCard.entries.filter { it.name !in off }.toSet() }, (p[K.pollenOff] ?: emptySet()).let { off -> PollenType.entries.filter { it.name !in off }.toSet() },
            e(p[K.radar], d.radar), p[K.onb] ?: false, loaded = true)
    }

    suspend fun update(f: (Settings) -> Settings) { c.store.edit { p ->
        val cur = Settings(p[K.place] ?: 0, p[K.provider] ?: "open-meteo", p[K.auto] ?: true, p[K.interval] ?: 60, e(p[K.temp], TempUnit.C), e(p[K.wind], WindUnit.KMH), e(p[K.pressure], PressureUnit.HPA), e(p[K.precip], PrecipUnit.MM),
            p[K.nAlert] ?: true, p[K.nLevel] ?: 1, p[K.nPollen] ?: true, p[K.nSnow] ?: true, p[K.nUpd] ?: true, p[K.bg] ?: true, level(p), e(p[K.theme], ThemeMode.DARK),
            (p[K.homeOff] ?: emptySet()).let { off -> HomeCard.entries.filter { it.name !in off }.toSet() }, (p[K.pollenOff] ?: emptySet()).let { off -> PollenType.entries.filter { it.name !in off }.toSet() }, e(p[K.radar], RadarSource.AUTO), p[K.onb] ?: false, true)
        val n = f(cur)
        p[K.place] = n.placeId; p[K.provider] = n.provider; p[K.auto] = n.autoUpdate; p[K.interval] = n.intervalMin; p[K.temp] = n.temp.name; p[K.wind] = n.wind.name; p[K.pressure] = n.pressure.name; p[K.precip] = n.precip.name
        p[K.nAlert] = n.notifyAlerts; p[K.nLevel] = n.notifyAlertLevel; p[K.nPollen] = n.notifyPollen; p[K.nSnow] = n.notifySnow; p[K.nUpd] = n.notifyUpdates; p[K.bg] = n.dynamicBackground; p[K.anim] = n.animations; p[K.fx] = n.fx.name; p[K.theme] = n.theme.name
        p[K.homeOff] = HomeCard.entries.filter { it !in n.home }.map { it.name }.toSet(); p[K.pollenOff] = PollenType.entries.filter { it !in n.pollenTypes }.map { it.name }.toSet(); p[K.radar] = n.radar.name; p[K.onb] = n.onboarded
    } }
}
