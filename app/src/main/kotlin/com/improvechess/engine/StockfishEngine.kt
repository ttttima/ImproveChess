package com.improvechess.engine

import android.content.Context
import android.util.Log
import com.improvechess.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.currentCoroutineContext

/** Locates the bundled Stockfish binary and installs the NNUE network from assets. */
object EngineFiles {
    private val lock = Any()

    fun executable(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")

    /** Copies the network asset to internal storage once; returns its path. */
    fun network(context: Context): File = synchronized(lock) {
        val name = BuildConfig.NNUE_NAME
        val dir = File(context.filesDir, "nnue").apply { mkdirs() }
        val target = File(dir, name)
        val expected = runCatching { context.assets.openFd(name).use { it.length } }.getOrDefault(-1L)
        if (!target.isFile || (expected > 0 && target.length() != expected)) {
            val tmp = File(dir, "$name.tmp")
            context.assets.open(name).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            dir.listFiles()?.filter { it.name != name }?.forEach { it.delete() }
        }
        target
    }
}

/**
 * Stockfish running as a child process, spoken to over UCI. Every call runs on one
 * dedicated thread; a mutex serialises searches so callers never interleave commands.
 */
class StockfishEngine(
    private val context: Context,
    private val threads: Int = 1,
    private val hashMb: Int = 32,
) : Evaluator, Closeable {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "stockfish-io").apply { isDaemon = true } }
    private val io: CoroutineDispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()
    private var process: Process? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null
    private val options = HashMap<String, String>()

    private fun send(cmd: String) {
        val w = writer ?: error("engine not started")
        w.write(cmd)
        w.newLine()
        w.flush()
    }

    private fun readUntil(predicate: (String) -> Boolean): String {
        val r = reader ?: error("engine not started")
        while (true) {
            val line = r.readLine() ?: throw EngineException("Stockfish exited unexpectedly")
            if (predicate(line)) return line
        }
    }

    private fun startIfNeeded() {
        if (process?.isAlive == true) return
        val exe = EngineFiles.executable(context)
        if (!exe.exists()) throw EngineException("Stockfish binary missing for this device ABI")
        val net = EngineFiles.network(context)
        val p = ProcessBuilder(exe.absolutePath).redirectErrorStream(true).start()
        process = p
        reader = p.inputStream.bufferedReader()
        writer = p.outputStream.bufferedWriter()
        options.clear()
        send("uci")
        readUntil { it == "uciok" }
        send("setoption name EvalFile value ${net.absolutePath}")
        send("setoption name Threads value $threads")
        send("setoption name Hash value $hashMb")
        send("isready")
        readUntil { it == "readyok" }
    }

    private fun setOptionInternal(name: String, value: String) {
        if (options[name] == value) return
        send("setoption name $name value $value")
        options[name] = value
    }

    /** Sets UCI options (e.g. "Skill Level"); cached so repeated values are free. */
    suspend fun configure(values: Map<String, String>) = mutex.withLock {
        withContext(io) {
            startIfNeeded()
            values.forEach { (k, v) -> setOptionInternal(k, v) }
            send("isready")
            readUntil { it == "readyok" }
        }
    }

    suspend fun newGame() = mutex.withLock {
        withContext(io) {
            startIfNeeded()
            send("ucinewgame")
            send("isready")
            readUntil { it == "readyok" }
        }
    }

    override suspend fun search(fen: String, limits: SearchLimits, multiPv: Int): SearchResult = mutex.withLock {
        withContext(io) {
            try {
                startIfNeeded()
                setOptionInternal("MultiPV", multiPv.toString())
                send("position fen $fen")
                send(limits.toGoCommand())
                val lines = HashMap<Int, PvLine>()
                var best: String? = null
                var searching = true
                try {
                    while (searching) {
                        currentCoroutineContext().ensureActive()
                        val line = reader!!.readLine() ?: throw EngineException("Stockfish exited unexpectedly")
                        UciParser.parseInfo(line)?.let { pv ->
                            val prev = lines[pv.multiPv]
                            if (prev == null || pv.depth >= prev.depth) lines[pv.multiPv] = pv
                        }
                        if (line.startsWith("bestmove")) {
                            best = UciParser.parseBestMove(line)
                            searching = false
                        }
                    }
                } finally {
                    if (searching) withContext(NonCancellable) {
                        // Cancelled mid-search: stop the engine and drain to keep the stream in sync.
                        runCatching { send("stop"); readUntil { it.startsWith("bestmove") } }
                    }
                }
                SearchResult(best, lines.values.sortedBy { it.multiPv })
            } catch (e: java.io.IOException) {
                restartQuietly()
                throw EngineException("Engine I/O failed: ${e.message}")
            }
        }
    }

    private fun restartQuietly() {
        runCatching { process?.destroy() }
        process = null
    }

    override fun close() {
        runCatching {
            executor.submit {
                runCatching { send("quit") }
                runCatching { process?.waitFor(1, java.util.concurrent.TimeUnit.SECONDS) }
                runCatching { process?.destroy() }
            }.get()
        }.onFailure { Log.w("Stockfish", "close", it) }
        executor.shutdown()
    }
}

class EngineException(message: String) : RuntimeException(message)
