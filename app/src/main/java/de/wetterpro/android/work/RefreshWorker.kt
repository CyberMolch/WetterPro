package de.wetterpro.android.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.model.PollenLevel
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.graph
import de.wetterpro.android.widget.Widgets
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Hintergrundaktualisierung. Android bündelt solche Aufgaben (frühestens alle 15 Minuten, im Energiesparmodus
 * deutlich seltener) – Benachrichtigungen kommen deshalb nicht garantiert sofort.
 */
class RefreshWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val g = applicationContext.graph; val s = g.settings.flow.first(); val places = g.repo.placeList(); if (places.isEmpty()) return Result.success()
        val main = places.firstOrNull { it.id == s.placeId } ?: places.first()
        val err = g.repo.refresh(main)
        // Weitere Orte: nur Warnungen (geringes Datenvolumen)
        if (s.notifyAlerts) places.filter { it.id != main.id && (it.favorite || it.isGps) }.take(6).forEach { g.repo.refresh(it, only = setOf("alerts")) }
        runCatching { notify(s, main, places) }
        if (s.notifyUpdates) runCatching { checkUpdate() }
        Widgets.updateAll(applicationContext)
        return if (err.isNotEmpty() && runAttemptCount < 2) Result.retry() else Result.success()
    }

    private suspend fun notify(s: Settings, main: Place, places: List<Place>) {
        val g = applicationContext.graph; val r = g.repo; r.cleanNotified(); val now = System.currentTimeMillis() / 1000; if (!Notifier.allowed(applicationContext)) return
        suspend fun once(key: String, until: Long, show: () -> Boolean) { if (!r.notified(key) && show()) r.markNotified(key, until) }
        if (s.notifyAlerts) for (p in places) { val b = r.bundle(p.id).first(); b.alerts?.active(now)?.filter { it.level >= s.notifyAlertLevel }?.forEach { a ->
            val z = ZoneId.of(b.weather?.zone ?: "Europe/Berlin"); val f = DateTimeFormatter.ofPattern("EEE, HH:mm", Locale.GERMAN); val t = { x: Long -> f.format(Instant.ofEpochSecond(x).atZone(z)) }
            once("a:${p.id}:${a.event}:${a.level}:${a.onset}", (a.expires ?: (now + 86400)) + 3600) { Notifier.show(applicationContext, Channel.ALERT, (p.id.toString() + a.event + a.onset).hashCode(), "${a.headline} · ${p.name}", "Stufe ${a.level} von 4, ${t(a.onset)}${a.expires?.let { " bis " + t(it) } ?: ""} Uhr\n${a.description}", "alerts", intArrayOf(0xFFFFD21E.toInt(), 0xFFFF9500.toInt(), 0xFFF0342C.toInt(), 0xFFB02AD8.toInt())[a.level - 1]) }
        } }
        val b: Bundle = r.bundle(main.id).first(); val h = java.time.LocalTime.now().hour; if (h < 6 || h > 21) return // keine nächtlichen Hinweise außer Warnungen
        if (s.notifyPollen) b.pollen?.days?.firstOrNull { it.epochDay == LocalDate.now().toEpochDay() }?.let { d ->
            val hi = d.values.filter { it.key in s.pollenTypes && it.value.level >= PollenLevel.HIGH }; if (hi.isNotEmpty()) once("p:${main.id}:${d.epochDay}", now + 2 * 86400) { Notifier.show(applicationContext, Channel.POLLEN, 2001, "Erhöhte Pollenbelastung in ${main.name}", hi.entries.joinToString { "${it.key.de}: ${it.value.level.de}" }, "pollen", 0xFF8BD41F.toInt()) }
        }
        if (s.notifySnow) {
            b.snow?.expected24h?.takeIf { it >= 1 }?.let { cm -> once("s:${main.id}:${LocalDate.now()}", now + 2 * 86400) { Notifier.show(applicationContext, Channel.SNOW, 2002, "Neuschnee in ${main.name} erwartet", "In den nächsten 24 Stunden etwa ${"%.0f".format(cm)} cm (Modellprognose).", "snow") } }
            b.weather?.hours?.filter { it.time in now..now + 43200 && (it.precip ?: 0.0) >= 5 }?.maxByOrNull { it.precip!! }?.let { x -> once("r:${main.id}:${LocalDate.now()}", now + 86400) { Notifier.show(applicationContext, Channel.SNOW, 2003, "Kräftiger Regen in ${main.name} erwartet", "Gegen ${DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochSecond(x.time).atZone(ZoneId.of(b.weather.zone)))} Uhr bis zu ${"%.1f".format(Locale.GERMAN, x.precip)} mm pro Stunde.", "hourly") } }
        }
    }

    private suspend fun checkUpdate() {
        val g = applicationContext.graph; val day = "u:${LocalDate.now()}"; val now = System.currentTimeMillis() / 1000; if (g.repo.notified(day)) return; val i = g.updater.check(); g.repo.markNotified(day, now + 2 * 86400)
        if (i != null && !g.repo.notified("uv:${i.versionCode}") && Notifier.show(applicationContext, Channel.UPDATE, 3001, "WetterPro ${i.versionName} ist verfügbar", "Tippe hier, um das Update zu laden. Deine Daten bleiben erhalten.", "about")) g.repo.markNotified("uv:${i.versionCode}", now + 14 * 86400)
    }

    companion object {
        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(c: Context, on: Boolean, minutes: Int) { val wm = WorkManager.getInstance(c); if (!on) { wm.cancelUniqueWork("refresh"); return }
            wm.enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<RefreshWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES).build()) }
        fun now(c: Context) = WorkManager.getInstance(c).enqueueUniqueWork("refresh-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(net).build())
    }
}
