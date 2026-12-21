package com.improvechess.engine

import android.content.Context
import com.improvechess.BuildConfig
import com.improvechess.R
import com.improvechess.text.Msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

sealed interface NetworkState {
    data object Checking : NetworkState
    data object Ready : NetworkState
    /** [progress] 0..1, or null while the size is unknown. */
    data class Downloading(val progress: Float?) : NetworkState
    data class Failed(val message: Msg) : NetworkState
}

/**
 * Stockfish's neural network (about 99 MB) is not inside the APK, so app updates stay small.
 * It is downloaded once into the app's own storage, checked against its SHA-256 (also the
 * source of its name), and kept across updates. Installs that had an older, bundled version
 * already have it there and download nothing.
 */
class EngineNetwork(context: Context, private val scope: CoroutineScope) {
    private val dir = File(context.filesDir, "nnue")
    val file = File(dir, BuildConfig.NNUE_NAME)

    private val _state = MutableStateFlow(if (isReady()) NetworkState.Ready else NetworkState.Checking)
    val state: StateFlow<NetworkState> = _state.asStateFlow()
    private var job: Job? = null

    /** Cheap check used before every engine start; the full hash is checked after download. */
    fun isReady(): Boolean = file.isFile && file.length() == BuildConfig.NNUE_SIZE

    /** Starts the download unless the network is already here or on its way. */
    fun ensure() {
        if (isReady()) { _state.value = NetworkState.Ready; return }
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            _state.value = NetworkState.Downloading(null)
            var last: Exception? = null
            for (url in SOURCES) {
                try {
                    download(url)
                    _state.value = NetworkState.Ready
                    return@launch
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    last = e
                }
            }
            android.util.Log.w("EngineNetwork", "Download failed", last)
            _state.value = NetworkState.Failed(Msg.of(R.string.net_failed))
        }
    }

    /** Waits until the network is usable; false if the download failed. */
    suspend fun awaitReady(): Boolean {
        ensure()
        return state.first { it is NetworkState.Ready || it is NetworkState.Failed } is NetworkState.Ready
    }

    private suspend fun download(url: String) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val part = File(dir, "${BuildConfig.NNUE_NAME}.part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: BuildConfig.NNUE_SIZE
            val digest = conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    copyHashing(input, out) { done -> _state.value = NetworkState.Downloading((done.toFloat() / total).coerceIn(0f, 1f)) }
                }
            }
            if (!NetworkCheck.matches(digest, part.length(), BuildConfig.NNUE_SHA256, BuildConfig.NNUE_SIZE)) {
                part.delete()
                throw IOException("downloaded file failed its SHA-256 check")
            }
            if (!part.renameTo(file)) { part.copyTo(file, overwrite = true); part.delete() }
            // Networks of older engine versions are no longer used.
            dir.listFiles()?.filter { it.name != file.name }?.forEach { it.delete() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun copyHashing(input: InputStream, out: OutputStream, onProgress: (Long) -> Unit): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 16)
        var done = 0L
        var reported = 0L
        while (true) {
            coroutineContext.ensureActive()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            md.update(buf, 0, n)
            done += n
            if (done - reported >= 512 * 1024) { reported = done; onProgress(done) }
        }
        onProgress(done)
        return NetworkCheck.hex(md.digest())
    }

    companion object {
        /** Our own copy on GitHub first, then the Stockfish project's server. */
        val SOURCES = listOf(
            "https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/${BuildConfig.NNUE_TAG}/${BuildConfig.NNUE_NAME}",
            "https://tests.stockfishchess.org/api/nn/${BuildConfig.NNUE_NAME}",
        )
    }
}

/** Pure checks for the downloaded network, kept apart for unit tests. */
object NetworkCheck {
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun matches(sha256: String, size: Long, expectedSha256: String, expectedSize: Long): Boolean =
        size == expectedSize && sha256.equals(expectedSha256, ignoreCase = true)

    /** Stockfish names a network after the first 12 hex digits of its SHA-256. */
    fun nameFits(name: String, sha256: String): Boolean = name == "nn-${sha256.take(12).lowercase()}.nnue"
}
