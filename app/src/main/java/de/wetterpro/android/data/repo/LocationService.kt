package de.wetterpro.android.data.repo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import de.wetterpro.android.data.local.Assets
import de.wetterpro.android.data.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Standort über den Android-LocationManager (ohne Google-Dienste); Ortsname wird offline bestimmt. */
class LocationService(private val c: Context, private val assets: Assets) {
    private val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    fun granted() = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any { ContextCompat.checkSelfPermission(c, it) == PackageManager.PERMISSION_GRANTED }
    fun enabled() = LocationManagerCompat.isLocationEnabled(lm)

    @SuppressLint("MissingPermission")
    suspend fun locate(): Place? {
        if (!granted() || !enabled()) return null
        val prov = lm.getProviders(true); val now = System.currentTimeMillis()
        val last = prov.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val loc = last?.takeIf { now - it.time < 10 * 60_000 } ?: prov.filter { it != LocationManager.PASSIVE_PROVIDER }.sortedBy { if (it == LocationManager.NETWORK_PROVIDER) 0 else 1 }.firstNotNullOfOrNull { p -> withTimeoutOrNull(if (p == LocationManager.GPS_PROVIDER) 20_000 else 8_000) { current(p) } } ?: last ?: return null
        // Auf ca. 100 m gerundet: genauer wird für Wetterdaten nicht benötigt und nicht übertragen
        val la = (loc.latitude * 1000).roundToInt() / 1000.0; val lo = (loc.longitude * 1000).roundToInt() / 1000.0
        return withContext(Dispatchers.IO) { assets.reverse(la, lo) } ?: Place(name = "Mein Standort", lat = la, lon = lo, isGps = true)
    }
    @SuppressLint("MissingPermission")
    private suspend fun current(p: String): Location? = suspendCancellableCoroutine { k -> val s = CancellationSignal(); k.invokeOnCancellation { s.cancel() }
        try { LocationManagerCompat.getCurrentLocation(lm, p, s, ContextCompat.getMainExecutor(c)) { if (k.isActive) k.resume(it) } } catch (_: Exception) { if (k.isActive) k.resume(null) } }
}
