package io.github.domenicogaudioso.mychat.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Una versione pubblicata su GitHub con il suo APK. */
data class ReleaseInfo(
    val version: String,
    val apkUrl: String,
    val apkSize: Long,
    val notes: String,
    val pageUrl: String,
)

data class UpdateUiState(
    val currentVersion: String = "",
    val checking: Boolean = false,
    val available: ReleaseInfo? = null,
    /** 0..1 durante il download, null altrimenti. */
    val progress: Float? = null,
    val message: String = "",
    val upToDate: Boolean = false,
)

/**
 * Aggiornamento dall'app: legge l'ultima release di GitHub, scarica Scrivimi.apk,
 * controlla che sia firmato con la stessa chiave dell'app installata e apre l'installer di Android.
 */
object AppUpdater {
    const val LATEST_RELEASE_API = "https://api.github.com/repos/DomenicoGaudioso/Scrivimi/releases/latest"
    const val APK_ASSET = "Scrivimi.apk"
    private const val PREFS = "scrivimi_prefs"
    private const val LAST_CHECK = "update_last_check"
    private const val CHECK_INTERVAL_MS = 12 * 3_600_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = mutableState
    private var job: Job? = null

    /** Controllo silenzioso all'apertura dell'app, al massimo ogni 12 ore. */
    fun checkInBackground(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong(LAST_CHECK, 0L) < CHECK_INTERVAL_MS && mutableState.value.available == null) {
            mutableState.value = mutableState.value.copy(currentVersion = installedVersion(app))
            return
        }
        check(app, silent = true)
    }

    fun check(context: Context, silent: Boolean = false) {
        val app = context.applicationContext
        if (job?.isActive == true) return
        val current = installedVersion(app)
        mutableState.value = mutableState.value.copy(currentVersion = current, checking = true, message = "", upToDate = false)
        job = scope.launch {
            val result = runCatching { fetchLatest() }
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply()
            result.fold(
                onSuccess = { release ->
                    val newer = release != null && isNewer(release.version, current)
                    mutableState.value = mutableState.value.copy(
                        checking = false,
                        available = if (newer) release else null,
                        upToDate = !newer,
                        message = if (newer || silent) "" else "Hai già l'ultima versione ($current).",
                    )
                },
                onFailure = {
                    mutableState.value = mutableState.value.copy(
                        checking = false,
                        message = if (silent) "" else "Controllo non riuscito: verifica la connessione e riprova.",
                    )
                },
            )
        }
    }

    /** Scarica l'APK e, se la firma è quella giusta, apre l'installer. */
    fun downloadAndInstall(context: Context) {
        val app = context.applicationContext
        val release = mutableState.value.available ?: return
        if (job?.isActive == true) return
        if (!app.packageManager.canRequestPackageInstalls()) {
            mutableState.value = mutableState.value.copy(
                message = "Consenti a chatBox di installare app, poi torna qui e premi di nuovo Aggiorna.",
            )
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        mutableState.value = mutableState.value.copy(progress = 0f, message = "")
        job = scope.launch {
            val outcome = runCatching {
                val dir = File(app.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val apk = File(dir, "chatBox-${release.version}.apk")
                download(release, apk)
                verify(app, apk)
                apk
            }
            outcome.fold(
                onSuccess = { apk ->
                    mutableState.value = mutableState.value.copy(progress = null, message = "Download completato: conferma l'installazione.")
                    openInstaller(app, apk)
                },
                onFailure = { error ->
                    mutableState.value = mutableState.value.copy(
                        progress = null,
                        message = error.message?.takeIf { error is UpdateException } ?: "Download non riuscito: riprova.",
                    )
                },
            )
        }
    }

    fun clearMessage() {
        mutableState.value = mutableState.value.copy(message = "")
    }

    private fun fetchLatest(): ReleaseInfo? {
        val connection = open(LATEST_RELEASE_API).apply { setRequestProperty("Accept", "application/vnd.github+json") }
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${connection.responseCode}")
            return parseRelease(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun download(release: ReleaseInfo, target: File) {
        val connection = open(release.apkUrl)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${connection.responseCode}")
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
            var done = 0L
            var lastShown = -1
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = (done * 100 / total).toInt()
                            if (percent != lastShown) {
                                lastShown = percent
                                mutableState.value = mutableState.value.copy(progress = percent / 100f)
                            }
                        }
                    }
                }
            }
            if (total > 0 && done != total) error("Download incompleto")
        } finally {
            connection.disconnect()
        }
    }

    private fun verify(context: Context, apk: File) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val downloaded = pm.getPackageArchiveInfo(apk.path, flags)
            ?: throw UpdateException("Il file scaricato non è un'app valida.")
        if (downloaded.packageName != context.packageName) throw UpdateException("Il file scaricato non è chatBox.")
        val installed = pm.getPackageInfo(context.packageName, flags)
        val newCerts = certificates(downloaded)
        val oldCerts = certificates(installed)
        if (newCerts.isNotEmpty() && oldCerts.isNotEmpty() && newCerts != oldCerts) {
            throw UpdateException(
                "Questa versione è firmata con una chiave diversa: Android non la installerebbe sopra quella attuale. " +
                    "Scaricala dalla pagina di GitHub.",
            )
        }
    }

    private fun certificates(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signatures = if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        return signatures.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    private fun openInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "chatBox-android")
        }

    private fun installedVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Estrae versione e APK dalla risposta di GitHub; null se la release non contiene l'APK. */
    internal fun parseRelease(json: String): ReleaseInfo? {
        val release = JSONObject(json)
        if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
        val assets = release.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") == APK_ASSET) {
                return ReleaseInfo(
                    version = release.optString("tag_name").removePrefix("v"),
                    apkUrl = asset.getString("browser_download_url"),
                    apkSize = asset.optLong("size"),
                    notes = release.optString("body"),
                    pageUrl = release.optString("html_url"),
                )
            }
        }
        return null
    }

    /** true se [candidate] (es. "0.4.1") è più recente di [current] (es. "0.4.0"). */
    internal fun isNewer(candidate: String, current: String): Boolean {
        fun parts(version: String) = version.trim().removePrefix("v").split('.', '-', '+')
            .map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private class UpdateException(message: String) : Exception(message)
}
