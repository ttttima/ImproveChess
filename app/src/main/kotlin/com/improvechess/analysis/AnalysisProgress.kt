package com.improvechess.analysis

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** How far the running analyses are (game id → 0..1), reported by [AnalysisWorker] for the UI. */
class AnalysisProgress {
    private val _running = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val running: StateFlow<Map<Long, Float>> = _running.asStateFlow()

    fun set(gameId: Long, fraction: Float) = _running.update { it + (gameId to fraction.coerceIn(0f, 1f)) }

    fun clear(gameId: Long) = _running.update { it - gameId }

    /** Progress of one game; null while it waits its turn or is not being analysed. */
    fun of(gameId: Long): Flow<Float?> = running.map { it[gameId] }.distinctUntilChanged()

    companion object {
        /**
         * Progress over all [total] finished games, of which [pending] are queued or running
         * (failed ones count as finished); null while none of the pending ones has started.
         */
        fun overall(total: Int, pending: Set<Long>, running: Map<Long, Float>): Float? {
            val started = running.filterKeys { it in pending }
            if (total <= 0 || started.isEmpty()) return null
            return ((total - pending.size + started.values.sum()) / total).coerceIn(0f, 1f)
        }
    }
}
