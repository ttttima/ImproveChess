package com.improvechess

import kotlinx.coroutines.flow.first
import com.improvechess.update.Updater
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
import com.improvechess.engine.EngineNetwork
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
    /** Stockfish's network, downloaded once instead of shipped in the APK. */
    val network = EngineNetwork(app, appScope)
    val analysisProgress = com.improvechess.analysis.AnalysisProgress()

    fun enqueueAnalysis(gameId: Long) = AnalysisWorker.enqueue(app, gameId)

    /** Deletes every game and all that is learned from them; settings and the engine stay. */
    suspend fun resetData() {
        AnalysisWorker.cancelAll(app)
        games.deleteAll()
    }

    val updater: Updater by lazy { Updater(app, appScope) }

    /** Checks GitHub for a newer release at most once a day, if the user left it switched on. */
    fun autoCheckForUpdate() = appScope.launch {
        runCatching {
            val now = System.currentTimeMillis()
            if (!settings.settings.first().autoUpdateCheck) return@launch
            if (now - settings.lastUpdateCheck() < 24 * 60 * 60 * 1000L) return@launch
            settings.setLastUpdateCheck(now)
            updater.check()
        }
    }
}

class ImproveChessApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.network.ensure()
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

/** The container, or null if the application object is not ours (e.g. in a test process). */
fun appContainerOrNull(context: Context): AppContainer? = (context.applicationContext as? ImproveChessApp)?.container
