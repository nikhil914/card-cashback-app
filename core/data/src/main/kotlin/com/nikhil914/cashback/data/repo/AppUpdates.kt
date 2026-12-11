package com.nikhil914.cashback.data.repo

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nikhil914.cashback.engine.AppVersion
import com.nikhil914.cashback.engine.ReleaseInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AppUpdate(val version: String, val tag: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

sealed interface UpdateCheck {
    data class Available(val update: AppUpdate) : UpdateCheck
    data object UpToDate : UpdateCheck
    data object Skipped : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

/**
 * Checks GitHub Releases for a newer signed APK, downloads it and hands it to the system installer.
 * One small request, at most every few hours: on app open and from the daily job.
 */
@Singleton
class AppUpdates @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: DataStore<Preferences>,
) {
    private object K {
        val lastCheck = longPreferencesKey("update_last_check")
        val skipped = stringPreferencesKey("update_skipped")
    }

    @Serializable
    private data class GhAsset(
        val name: String,
        @SerialName("browser_download_url") val url: String,
        val size: Long = 0,
    )

    @Serializable
    private data class GhRelease(
        @SerialName("tag_name") val tag: String,
        val body: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<GhAsset> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val _available = MutableStateFlow<AppUpdate?>(null)
    val available: StateFlow<AppUpdate?> = _available.asStateFlow()

    val currentVersion: String by lazy {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"
    }

    /** Checks unless one ran in the last [minGapMs]. A skipped version counts as no update unless [force]. */
    suspend fun check(force: Boolean = false, minGapMs: Long = 6L * 3_600_000): UpdateCheck = withContext(Dispatchers.IO) {
        val prefs = store.data.first()
        val now = System.currentTimeMillis()
        if (!force && now - (prefs[K.lastCheck] ?: 0L) < minGapMs) {
            return@withContext _available.value?.let { UpdateCheck.Available(it) } ?: UpdateCheck.UpToDate
        }
        val result = runCatching {
            val req = Request.Builder().url(RELEASES_URL).header("Accept", "application/vnd.github+json").build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                json.decodeFromString<List<GhRelease>>(r.body!!.string())
            }
        }
        val releases = result.getOrElse { return@withContext UpdateCheck.Failed(it.message ?: "network") }
        store.edit { it[K.lastCheck] = now }
        val apkOf = { r: GhRelease -> r.assets.firstOrNull { it.name.endsWith(".apk") && !it.name.contains("debug") } }
        val infos = releases.map { ReleaseInfo(it.tag, it.draft, it.prerelease, apkOf(it)?.url) }
        val newest = AppVersion.newer(currentVersion, infos)
        val release = newest?.let { n -> releases.first { it.tag == n.tag } }
        val update = release?.let { r ->
            val apk = apkOf(r)!!
            AppUpdate(r.tag.trimStart('v', 'V'), r.tag, r.body.orEmpty().trim(), apk.url, apk.size)
        }
        _available.value = update
        when {
            update == null -> UpdateCheck.UpToDate
            !force && prefs[K.skipped] == update.tag -> UpdateCheck.Skipped
            else -> UpdateCheck.Available(update)
        }
    }

    suspend fun skip(update: AppUpdate) {
        store.edit { it[K.skipped] = update.tag }
    }

    /** Downloads the APK into the cache. Returns null when the file is not an update of this app. */
    suspend fun download(update: AppUpdate, onProgress: (Int) -> Unit): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "cashback-${update.tag}.apk")
        val ok = runCatching {
            http.newCall(Request.Builder().url(update.apkUrl).build()).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                val body = r.body!!
                val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val pct = if (total > 0) (read * 100 / total).toInt() else 0
                            if (pct != last) { last = pct; onProgress(pct) }
                        }
                    }
                }
            }
        }.isSuccess
        val info = if (ok) context.packageManager.getPackageArchiveInfo(file.path, 0) else null
        if (info?.packageName != context.packageName) {
            file.delete()
            null
        } else file
    }

    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Settings page where the user lets this app install updates. */
    fun allowInstallsIntent(): Intent =
        Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        const val RELEASES_URL = "https://api.github.com/repos/nikhil914/card-cashback-app/releases?per_page=20"
    }
}
