package de.wetterpro.android.domain

import de.wetterpro.android.data.settings.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

const val NA = "n. v."

/** Einheiten und deutsche Zahlenformate. Fehlende Werte werden als „n. v.“ (nicht verfügbar) gezeigt. */
class Fmt(val s: Settings) {
    private fun n(v: Double, d: Int = 0) = String.format(Locale.GERMAN, "%,.${d}f", if (abs(v) < .5 / Math.pow(10.0, d.toDouble())) 0.0 else v)
    fun tVal(c: Double) = if (s.temp == TempUnit.F) c * 9 / 5 + 32 else c
    fun t(c: Double?) = c?.let { "${tVal(it).roundToInt()}°" } ?: "–"
    fun tUnit(c: Double?) = c?.let { "${tVal(it).roundToInt()} ${s.temp.sym}" } ?: NA
    fun wVal(k: Double) = when (s.wind) { WindUnit.KMH -> k; WindUnit.MPH -> k / 1.609344; WindUnit.MS -> k / 3.6; WindUnit.KN -> k / 1.852 }
    fun wind(k: Double?) = k?.let { "${n(wVal(it))} ${s.wind.de}" } ?: NA
    fun press(h: Double?) = h?.let { when (s.pressure) { PressureUnit.HPA -> n(it) + " hPa"; PressureUnit.INHG -> n(it * 0.02953, 2) + " inHg"; PressureUnit.MMHG -> n(it * 0.750062) + " mmHg" } } ?: NA
    fun rain(mm: Double?) = mm?.let { if (s.precip == PrecipUnit.MM) n(it, 1) + " mm" else n(it / 25.4, 2) + " in" } ?: NA
    fun snow(cm: Double?) = cm?.let { if (s.precip == PrecipUnit.MM) (if (it in 0.05..0.95) "<1" else n(it)) + " cm" else n(it / 2.54, 1) + " in" } ?: NA
    fun snowDiff(cm: Double?) = cm?.let { val r = it.roundToInt(); (if (r == 0) "± 0" else if (r > 0) "+$r" else "−${-r}") + " cm" } ?: NA
    fun pct(p: Double?) = p?.let { "${it.roundToInt()} %" } ?: NA
    fun vis(m: Double?) = m?.let { if (it >= 10000) "> 10 km" else if (it < 1000) "${(it / 50).roundToInt() * 50} m" else n(it / 1000, 1) + " km" } ?: NA
    fun uv(u: Double?) = u?.let { "${it.roundToInt()}" } ?: NA
    fun alt(m: Double?) = m?.let { "${n((it / 10).roundToInt() * 10.0)} m" } ?: NA
    fun elev(m: Double?) = m?.let { "${n(it)} m ü. NN" } ?: NA
    fun hours(h: Double?) = h?.let { n(it, 1) + " h" } ?: NA
}

object Dates {
    private fun f(p: String) = DateTimeFormatter.ofPattern(p, Locale.GERMAN)
    private val hm = f("HH:mm"); private val HM = f("dd.MM., HH:mm")
    private val wd = arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"); private val wdl = arrayOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    private val mon = arrayOf("Jan.", "Feb.", "März", "Apr.", "Mai", "Juni", "Juli", "Aug.", "Sep.", "Okt.", "Nov.", "Dez.")
    fun time(t: Long?, zone: String) = t?.let { hm.format(Instant.ofEpochSecond(it).atZone(ZoneId.of(zone))) } ?: NA
    fun wday(d: Long) = wd[LocalDate.ofEpochDay(d).dayOfWeek.value - 1]
    fun wdayLong(d: Long) = wdl[LocalDate.ofEpochDay(d).dayOfWeek.value - 1]
    fun short(d: Long) = LocalDate.ofEpochDay(d).let { "${it.dayOfMonth}. ${mon[it.monthValue - 1]}" }
    fun today(zone: String): Long = LocalDate.now(ZoneId.of(zone)).toEpochDay()
    fun stamp(t: Long, zone: String = ZoneId.systemDefault().id): String { val z = ZoneId.of(zone); val d = Instant.ofEpochSecond(t).atZone(z); return when (LocalDate.now(z).toEpochDay() - d.toLocalDate().toEpochDay()) { 0L -> "Heute, ${hm.format(d)} Uhr"; 1L -> "Gestern, ${hm.format(d)} Uhr"; -1L -> "Morgen, ${hm.format(d)} Uhr"; else -> HM.format(d) + " Uhr" } }
    /** Für Satzmitte: „bis heute, 10:00 Uhr“ */
    fun until(t: Long, zone: String) = stamp(t, zone).replaceFirstChar { it.lowercase() }
    /** Zeitpunkt der letzten Aktualisierung in der Uhrzeit des Geräts: „12:38 Uhr“, „gestern, 22:10 Uhr“ oder „14.12., 22:10 Uhr“. */
    fun stamp(ms: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String { val t = Instant.ofEpochMilli(ms).atZone(zone); val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay() - t.toLocalDate().toEpochDay(); return (if (d == 1L) "gestern, ${hm.format(t)}" else if (d > 1) HM.format(t) else hm.format(t)) + " Uhr" }
    fun ago(ms: Long, now: Long = System.currentTimeMillis()): String { val m = (now - ms) / 60000; return when { m < 1 -> "gerade eben"; m < 60 -> "vor $m Min."; m < 1440 -> "vor ${m / 60} Std."; else -> if (m < 2880) "vor 1 Tag" else "vor ${m / 1440} Tagen" } }
}
