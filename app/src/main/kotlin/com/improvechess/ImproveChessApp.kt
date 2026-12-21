package com.improvechess

import android.app.Application
import android.content.Context
import com.improvechess.analysis.AnalysisWorker
import com.improvechess.analysis.CoachSummaryProvider
import com.improvechess.analysis.RuleBasedSummaryProvider
import com.improvechess.data.AnalysisState
import com.improvechess.data.AppDatabase
import com.improvechess.data.GameRepository
import com.improvechess.data.SettingsRepository
import com.improvechess.engine.BotPlayer
import com.improvechess.engine.StockfishEngine
import com.improvechess.ui.Feedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hand-written dependency container; one per process. */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db: AppDatabase by lazy { AppDatabase.create(app) }
    val games: GameRepository by lazy { GameRepository(db) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    /** The engine the bot plays with; analysis runs its own instance in the worker. */
    val botEngine: StockfishEngine by lazy { StockfishEngine(app, threads = 1, hashMb = 32) }
    val bot: BotPlayer by lazy { BotPlayer(botEngine) }
    val summaries: CoachSummaryProvider = RuleBasedSummaryProvider()
    val feedback: Feedback by lazy { Feedback(app) }

    fun enqueueAnalysis(gameId: Long) = AnalysisWorker.enqueue(app, gameId)
}

class ImproveChessApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Re-queue analysis that was interrupted (process death, reboot, crash).
        container.appScope.launch {
            runCatching {
                // Analysis rules changed since these games were analysed: analyse them again.
                if (container.settings.analysisVersion() < AnalysisWorker.ANALYSIS_VERSION) {
                    container.games.markAllForReanalysis()
                    container.settings.setAnalysisVersion(AnalysisWorker.ANALYSIS_VERSION)
                }
                container.games.needingAnalysis()
                    .filter { it.analysisState != AnalysisState.FAILED }
                    .forEach { container.enqueueAnalysis(it.id) }
            }
        }
    }
}

val Context.appContainer: AppContainer get() = (applicationContext as ImproveChessApp).container
