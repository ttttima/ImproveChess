package com.improvechess.analysis

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.improvechess.ImproveChessApp
import com.improvechess.data.AnalysisState
import com.improvechess.engine.BotLevels
import com.improvechess.engine.StockfishEngine

/** Analyses one finished game at full engine strength and stores the per-move results. */
class AnalysisWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val gameId = inputData.getLong(KEY_GAME_ID, -1)
        val container = (applicationContext as ImproveChessApp).container
        val repo = container.games
        val game = repo.get(gameId) ?: return Result.success()
        if (!game.finished) return Result.success()
        // On a fresh install the engine's network may still be downloading.
        if (!container.network.awaitReady()) return Result.retry()
        repo.setAnalysisState(gameId, AnalysisState.RUNNING)
        val cores = Runtime.getRuntime().availableProcessors()
        val engine = StockfishEngine(applicationContext, threads = (cores / 2).coerceIn(1, 4), hashMb = 64)
        return try {
            engine.configure(mapOf("Skill Level" to "20"))
            engine.newGame()
            val output = GameAnalyzer(engine, BotLevels.ANALYSIS_LIMITS).analyze(game) { done, total ->
                container.analysisProgress.set(gameId, done.toFloat() / total)
            }
            repo.saveAnalysis(game, output.rows, output.accuracy, output.evalSeries)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                repo.setAnalysisState(gameId, AnalysisState.PENDING)
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Analysis of game $gameId failed", e)
            if (runAttemptCount < 2) {
                repo.setAnalysisState(gameId, AnalysisState.PENDING)
                Result.retry()
            } else {
                repo.setAnalysisState(gameId, AnalysisState.FAILED)
                Result.failure()
            }
        } finally {
            container.analysisProgress.clear(gameId)
            engine.close()
        }
    }

    companion object {
        private const val TAG = "AnalysisWorker"

        /** Bump when detectors, classification or accuracy rules change: stored games are re-analysed. */
        const val ANALYSIS_VERSION = 2
        private const val KEY_GAME_ID = "gameId"
        private const val TAG_ALL = "analysis"

        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(TAG_ALL)
        }

        fun enqueue(context: Context, gameId: Long, replace: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
                .setInputData(workDataOf(KEY_GAME_ID to gameId))
                .addTag(TAG_ALL)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "analyze-$gameId",
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
