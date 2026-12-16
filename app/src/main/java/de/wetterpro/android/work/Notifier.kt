package de.wetterpro.android.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.wetterpro.android.MainActivity
import de.wetterpro.android.R

enum class Channel(val id: String, val title: String, val desc: String, val icon: Int, val importance: Int) {
    ALERT("alerts", "Wetterwarnungen", "Amtliche Warnungen für deine Orte", R.drawable.ic_notif_alert, NotificationManager.IMPORTANCE_HIGH),
    POLLEN("pollen", "Pollenwarnungen", "Erhöhte Belastung durch ausgewählte Pollenarten", R.drawable.ic_notif_pollen, NotificationManager.IMPORTANCE_DEFAULT),
    SNOW("snow", "Regen- und Schneefallwarnungen", "Erwarteter Neuschnee und Starkregen", R.drawable.ic_notif_snow, NotificationManager.IMPORTANCE_DEFAULT),
    UPDATE("updates", "App-Updates", "Hinweis auf neue WetterPro-Versionen", R.drawable.ic_notif, NotificationManager.IMPORTANCE_LOW),
}

object Notifier {
    const val EXTRA_ROUTE = "route"
    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(Channel.entries.map { NotificationChannel(it.id, it.title, it.importance).apply { description = it.desc } })
    fun allowed(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun show(c: Context, ch: Channel, id: Int, title: String, text: String, route: String, color: Int = 0xFF1597FF.toInt()): Boolean {
        if (!allowed(c)) return false
        val pi = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra(EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, ch.id).setSmallIcon(ch.icon).setColor(color).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).setGroup(ch.id)
            .setCategory(if (ch == Channel.ALERT) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_RECOMMENDATION).setPriority(if (ch == Channel.ALERT) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT).build()
        return try { NotificationManagerCompat.from(c).notify(ch.id, id, n); true } catch (_: SecurityException) { false }
    }
}
