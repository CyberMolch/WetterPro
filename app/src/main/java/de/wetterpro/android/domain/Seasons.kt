package de.wetterpro.android.domain

import java.time.LocalDate

/**
 * Saisonale Spalten der 5-Tage-Vorhersage, automatisch nach Datum am Ort:
 *  Pollen  Februar bis Oktober (Hasel und Erle bis Beifuß und Ambrosia)
 *  Schnee  November bis März
 * Im Februar und März erscheinen beide. Auf der Südhalbkugel sind die Monate um ein halbes Jahr verschoben.
 */
object Seasons {
    private fun month(epochDay: Long, lat: Double): Int { val m = LocalDate.ofEpochDay(epochDay).monthValue; return if (lat < 0) (m + 5) % 12 + 1 else m }
    fun pollen(epochDay: Long, lat: Double) = month(epochDay, lat) in 2..10
    fun snow(epochDay: Long, lat: Double) = month(epochDay, lat).let { it >= 11 || it <= 3 }
}
