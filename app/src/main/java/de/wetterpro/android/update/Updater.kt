package de.wetterpro.android.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import de.wetterpro.android.BuildConfig
import de.wetterpro.android.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@Serializable
data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val sha256: String, val minSdk: Int = 29, val publishedAt: String = "", val changelog: List<String> = emptyList())

/**
 * Updates über das öffentliche GitHub-Projekt. Vor der Installation werden SHA-256-Prüfsumme,
 * Application-ID, Versionsnummer und Signatur geprüft. Installiert wird immer über den
 * Android-Paketinstaller nach Bestätigung – alle Nutzerdaten bleiben dabei erhalten.
 */
class Updater(private val c: Context, private val http: Http) {
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val t = http.api.raw(BuildConfig.UPDATE_URL).use { it.string() }; val i = http.json.decodeFromString(UpdateInfo.serializer(), t)
        i.takeIf { it.versionCode > BuildConfig.VERSION_CODE && android.os.Build.VERSION.SDK_INT >= it.minSdk }
    }

    suspend fun download(i: UpdateInfo, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        require(i.apkUrl.startsWith("https://")) { "Unsichere Download-Adresse" }
        val dir = File(c.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }; val f = File(dir, "WetterPro-${i.versionName}-release.apk"); val md = MessageDigest.getInstance("SHA-256")
        val req = okhttp3.Request.Builder().url(i.apkUrl).build()
        http.client.newBuilder().callTimeout(0, java.util.concurrent.TimeUnit.SECONDS).cache(null).build().newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Download fehlgeschlagen (Fehler ${r.code})"); val total = r.body.contentLength(); var done = 0L; val buf = ByteArray(65536)
            r.body.byteStream().use { s -> f.outputStream().use { o -> while (true) { val n = s.read(buf); if (n < 0) break; o.write(buf, 0, n); md.update(buf, 0, n); done += n; if (total > 0) progress(done.toFloat() / total) } } }
        }
        verify(f, i, md.digest().joinToString("") { "%02x".format(it) })?.let { f.delete(); throw IOException(it) }
        File(dir, "info.json").writeText(http.json.encodeToString(UpdateInfo.serializer(), i)); f
    }

    /**
     * Bereits geladenes, weiterhin gültiges Update. Nötig, weil Android die App beendet, sobald
     * „Aus dieser Quelle zulassen“ aktiviert wird. Veraltete Downloads werden dabei gelöscht.
     */
    suspend fun pending(): Pair<UpdateInfo, File>? = withContext(Dispatchers.IO) {
        val dir = File(c.cacheDir, "updates"); runCatching {
            val i = http.json.decodeFromString(UpdateInfo.serializer(), File(dir, "info.json").readText()); val f = File(dir, "WetterPro-${i.versionName}-release.apk"); val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s -> val b = ByteArray(65536); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
            check(verify(f, i, md.digest().joinToString("") { "%02x".format(it) }) == null); i to f
        }.getOrElse { dir.deleteRecursively(); null }
    }

    private fun signers(p: PackageInfo?): Set<String> = p?.signingInfo?.apkContentsSigners?.map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }?.toSet() ?: emptySet()
    private fun verify(f: File, i: UpdateInfo, hash: String): String? {
        if (!hash.equals(i.sha256, true)) return "Prüfsumme stimmt nicht. Der Download wurde verworfen."
        val pm = c.packageManager; val n = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return "Die geladene Datei ist keine gültige App."
        if (n.packageName != c.packageName) return "Die geladene Datei gehört zu einer anderen App."
        if (PackageInfoCompat.getLongVersionCode(n) <= BuildConfig.VERSION_CODE) return "Die geladene Version ist nicht neuer."
        val a = signers(n); val b = signers(pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES))
        return if (a.isNotEmpty() && a == b) null else "Die Signatur stimmt nicht mit der installierten App überein. Das Update wurde aus Sicherheitsgründen abgelehnt."
    }

    fun canInstall() = c.packageManager.canRequestPackageInstalls()
    fun permissionIntent() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
    fun installIntent(f: File) = Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(c, "${c.packageName}.files", f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
