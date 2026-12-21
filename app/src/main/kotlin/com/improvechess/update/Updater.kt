package com.improvechess.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.improvechess.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val latestTag: String?) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    /** [progress] 0..1, or null when the size is unknown. */
    data class Downloading(val release: ReleaseInfo, val progress: Float?) : UpdateState
    /** Android shows its own "Update this app?" screen; the app restarts when it is accepted. */
    data class Installing(val release: ReleaseInfo) : UpdateState
    /** The user must allow this app to install apps (Android setting), then try again. */
    data class NeedsInstallPermission(val release: ReleaseInfo) : UpdateState
    data class Failed(val message: String, val release: ReleaseInfo? = null) : UpdateState
}

/**
 * Checks GitHub releases of [BuildConfig.UPDATE_REPO] for a newer version, downloads its APK
 * and hands it to Android's package installer. Android itself verifies that the new APK is
 * signed with the same key as the installed app, so only genuine releases can update it.
 */
class Updater(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    private val updatesDir get() = File(context.cacheDir, "updates")

    fun check() {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = runCatching {
                val json = withContext(Dispatchers.IO) { httpGetText(LATEST_URL) }
                val release = Releases.parseLatest(json)
                when {
                    release == null -> UpdateState.UpToDate(null)
                    Releases.isNewer(release, BuildConfig.VERSION_CODE) -> UpdateState.Available(release)
                    else -> UpdateState.UpToDate(release.tag)
                }
            }.getOrElse { UpdateState.Failed("Could not check for updates: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun downloadAndInstall(release: ReleaseInfo) {
        if (job?.isActive == true) return
        if (!canInstall()) {
            _state.value = UpdateState.NeedsInstallPermission(release)
            return
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, 0f)
            runCatching {
                val apk = withContext(Dispatchers.IO) { download(release) }
                _state.value = UpdateState.Installing(release)
                withContext(Dispatchers.IO) { install(apk) }
            }.onFailure {
                Log.w(TAG, "update failed", it)
                _state.value = UpdateState.Failed("Update failed: ${it.message ?: it.javaClass.simpleName}", release)
            }
        }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Intent to the Android screen where the user allows this app to install updates. */
    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Called by [InstallResultReceiver] with the installer's result. */
    internal fun onInstallResult(status: Int, message: String?) {
        val release = (state.value as? UpdateState.Installing)?.release
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Unit // the process is replaced by the new version
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                _state.value = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                _state.value = UpdateState.Failed(
                    "Android refused the update: it is signed differently from the installed app. " +
                        "Export your games (Settings), uninstall, install the new version and import them.",
                    release,
                )
            else -> _state.value = UpdateState.Failed("Install failed: ${message ?: "status $status"}", release)
        }
    }

    private suspend fun download(release: ReleaseInfo): File {
        updatesDir.mkdirs()
        updatesDir.listFiles()?.forEach { it.delete() } // only ever keep one downloaded APK
        val target = File(updatesDir, "ImproveChess-${release.tag}.apk")
        val part = File(updatesDir, target.name + ".part")
        val conn = open(release.apkUrl)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReported = -1
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = total?.let { (done * 100 / it).toInt() } ?: -1
                        if (pct != lastReported) {
                            lastReported = pct
                            _state.value = UpdateState.Downloading(release, total?.let { done.toFloat() / it })
                        }
                    }
                    if (total != null && done != total) throw IOException("Download incomplete ($done of $total bytes)")
                }
            }
        } finally {
            conn.disconnect()
        }
        if (!part.renameTo(target)) throw IOException("Could not save the download")
        return target
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    private fun httpGetText(url: String): String {
        val conn = open(url)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_OK -> return conn.inputStream.use { it.readBytes().decodeToString() }
                HttpURLConnection.HTTP_NOT_FOUND -> return "{}" // no release published yet
                else -> throw IOException("GitHub answered HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Refusing a non-HTTPS URL" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true // GitHub redirects asset downloads to its CDN (HTTPS → HTTPS)
            setRequestProperty("User-Agent", "ImproveChess-Android/${BuildConfig.VERSION_NAME}")
        }
    }

    companion object {
        private const val TAG = "Updater"
        val LATEST_URL = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
    }
}

/** Receives the package installer's result and asks the user to confirm when Android needs it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        com.improvechess.appContainerOrNull(context)?.updater?.onInstallResult(status, message)
    }
}
