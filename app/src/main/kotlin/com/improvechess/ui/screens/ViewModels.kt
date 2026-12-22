package com.improvechess.ui.screens

import com.improvechess.data.ThemeStyle
import com.improvechess.data.Outcome
import com.improvechess.data.AnalysisState
import com.improvechess.text.Msg
import com.improvechess.R
import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.improvechess.engine.AdaptiveProfile
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.improvechess.AppContainer
import com.improvechess.ImproveChessApp
import com.improvechess.analysis.AnalysisWorker
import com.improvechess.analysis.Autolearn
import com.improvechess.analysis.CoachAggregator
import com.improvechess.analysis.CoachReport
import com.improvechess.analysis.CoachSummary
import com.improvechess.analysis.LevelAdvice
import com.improvechess.analysis.LevelAdvisor
import com.improvechess.chess.Color
import com.improvechess.chess.GameSession
import com.improvechess.data.AppSettings
import com.improvechess.data.ColorChoice
import com.improvechess.data.GameEntity
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.data.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

object AppViewModels {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { GameViewModel(createSavedStateHandle(), container()) }
        initializer { HomeViewModel(container()) }
        initializer { HistoryViewModel(container()) }
        initializer { ReviewViewModel(createSavedStateHandle(), container()) }
        initializer { CoachViewModel(container()) }
        initializer { AutolearnViewModel(container()) }
        initializer { SettingsViewModel(container()) }
    }

    private fun androidx.lifecycle.viewmodel.CreationExtras.container(): AppContainer =
        (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ImproveChessApp).container
}

class HomeViewModel(private val c: AppContainer) : ViewModel() {
    val update = c.updater.state
    val network = c.network.state

    fun retryNetwork() = c.network.ensure()

    init {
        c.autoCheckForUpdate()
    }

    /** The unfinished game; [Loading] until the database has answered. */
    val unfinished: StateFlow<HomeGame> = c.games.observeUnfinished()
        .map { g -> HomeGame.Loaded(g, g?.let(::currentFen)) as HomeGame }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeGame.Loading)

    val stats: StateFlow<HomeStats> = c.games.observeHistory().map(HomeStats::of)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeStats())

    /** Autolearn puzzles waiting to be solved. */
    val puzzlesDue: StateFlow<Int> = combine(
        c.games.observeHistory(), c.games.observeAllUserMoves(), c.games.observePuzzleProgress(),
    ) { games, moves, seen ->
        val progress = seen.associateBy { it.gameId to it.ply }
        val now = System.currentTimeMillis()
        Autolearn.puzzles(games, moves).count { Autolearn.isDue(progress[it.key], now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val levelAdvice: StateFlow<LevelAdvice?> = c.games.observeHistory()
        .map { LevelAdvisor.advise(it.sortedBy { g -> g.startedAt }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val settings: StateFlow<AppSettings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** The user's recent move quality, which the adaptive bot copies. */
    val adaptiveProfile: StateFlow<AdaptiveProfile?> = c.games.observeHistory()
        .map { c.games.adaptiveProfile() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Creates a game and reports its id. */
    fun startGame(choice: ColorChoice, level: Int, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            c.settings.setNewGameDefaults(choice, level)
            val color = when (choice) {
                ColorChoice.WHITE -> Color.WHITE
                ColorChoice.BLACK -> Color.BLACK
                ColorChoice.RANDOM -> if (Random.nextBoolean()) Color.WHITE else Color.BLACK
            }
            c.appScope.launch { runCatching { c.botEngine.newGame() } }
            onCreated(c.games.createGame(color, level))
        }
    }
}

class HistoryViewModel(c: AppContainer) : ViewModel() {
    val progress = c.analysisProgress.running
    val games: StateFlow<List<GameEntity>?> = c.games.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

data class ReviewState(
    val game: GameEntity? = null,
    val fens: List<String> = emptyList(),
    val sans: List<String> = emptyList(),
    val moves: List<String> = emptyList(),
    val rows: List<MoveAnalysisEntity> = emptyList(),
    val summary: CoachSummary? = null,
)

class ReviewViewModel(savedState: SavedStateHandle, private val c: AppContainer) : ViewModel() {
    val gameId: Long = checkNotNull(savedState.get<Long>("id"))
    val initialPly: Int = savedState.get<Int>("ply") ?: -1
    val progress = c.analysisProgress.of(gameId)

    val state: StateFlow<ReviewState> = combine(
        c.games.observeGame(gameId).filterNotNull(),
        c.games.observeAnalysis(gameId),
    ) { game, rows ->
        val session = runCatching { GameSession.fromMoves(game.startFen, game.moves) }.getOrNull()
        ReviewState(
            game = game,
            fens = session?.fens?.toList() ?: listOf(game.startFen),
            sans = session?.sanMoves?.toList() ?: emptyList(),
            moves = session?.movesUci?.toList() ?: emptyList(),
            rows = rows,
            summary = if (rows.isNotEmpty()) c.summaries.summarizeGame(game, rows) else null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReviewState())

    fun reanalyse(context: android.content.Context) = AnalysisWorker.enqueue(context, gameId, replace = true)

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            c.games.delete(gameId)
            onDone()
        }
    }
}

data class CoachState(val report: CoachReport? = null, val summary: CoachSummary? = null,
    /** Finished games whose analysis is queued or running. */
    val pending: Set<Long> = emptySet(),
)

class CoachViewModel(private val c: AppContainer) : ViewModel() {
    val progress = c.analysisProgress.running
    val state: StateFlow<CoachState> = combine(
        c.games.observeHistory(),
        c.games.observeAllUserMoves(),
        c.games.observeBotAccuracy(),
    ) { games, moves, bot ->
        val report = CoachAggregator.build(games, moves, bot.associate { it.gameId to it.accuracy })
        val pending = games.filter { it.finished && it.analysisState != AnalysisState.DONE && it.analysisState != AnalysisState.FAILED }
        CoachState(report, c.summaries.summarize(report), pending.map { it.id }.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CoachState())
}

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    fun setTakebacks(v: Boolean) = viewModelScope.launch { c.settings.setTakebacks(v) }
    fun setMoveArrows(v: Boolean) = viewModelScope.launch { c.settings.setMoveArrows(v) }
    fun setSound(v: Boolean) = viewModelScope.launch { c.settings.setSound(v) }
    fun setHaptics(v: Boolean) = viewModelScope.launch { c.settings.setHaptics(v) }
    fun setTheme(v: ThemeMode) = viewModelScope.launch { c.settings.setTheme(v) }
    fun setThemeStyle(v: ThemeStyle) = viewModelScope.launch { c.settings.setThemeStyle(v) }
    fun setAutoUpdateCheck(v: Boolean) = viewModelScope.launch { c.settings.setAutoUpdateCheck(v) }

    val update = c.updater.state
    fun checkForUpdate() = c.updater.check()

    private val _message = MutableStateFlow<Msg?>(null)
    /** Result of the last export, import or reset, shown once. */
    val message: StateFlow<Msg?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    fun resetData() = viewModelScope.launch {
        _message.value = runCatching { c.resetData(); Msg.of(R.string.reset_done) }
            .getOrElse { Msg.of(R.string.reset_failed, it.message ?: it.javaClass.simpleName) }
    }

    fun exportGames(resolver: ContentResolver, uri: Uri) = viewModelScope.launch {
        _message.value = runCatching {
            val text = c.games.exportPgn()
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri)) { "cannot open file" }.use { it.write(text.toByteArray()) }
            }
            val n = Regex("""(?m)^\[Event """).findAll(text).count()
            Msg.plural(R.plurals.exported_games, n, n)
        }.getOrElse { Msg.of(R.string.export_failed, it.message ?: it.javaClass.simpleName) }
    }

    fun importGames(resolver: ContentResolver, uri: Uri) = viewModelScope.launch {
        _message.value = runCatching {
            val text = withContext(Dispatchers.IO) {
                requireNotNull(resolver.openInputStream(uri)) { "cannot open file" }.use { it.readBytes().decodeToString() }
            }
            val r = c.games.importPgn(text)
            r.games.forEach { c.enqueueAnalysis(it.id) }
            // "Imported 3 games, 1 already here, 2 not readable. Analysis runs in the background."
            Msg.of(
                R.string.import_result,
                Msg.plural(R.plurals.imported_games, r.games.size, r.games.size),
                if (r.duplicates > 0) Msg.of(R.string.import_duplicates, r.duplicates) else "",
                if (r.skipped > 0) Msg.of(R.string.import_skipped, r.skipped) else "",
                Msg.of(R.string.import_analysis_note),
            )
        }.getOrElse { Msg.of(R.string.import_failed, it.message ?: it.javaClass.simpleName) }
    }
}

sealed interface HomeGame {
    data object Loading : HomeGame
    /** [fen] is the position the game was left in. */
    data class Loaded(val game: GameEntity?, val fen: String?) : HomeGame
}

private fun currentFen(g: GameEntity): String =
    runCatching { GameSession.fromMoves(g.startFen, g.moves).fens.last() }.getOrDefault(g.startFen)

/** What the Home tiles say about past games: how many, how the last ones ended (newest last), and their accuracy. */
data class HomeStats(val games: Int = 0, val lastOutcomes: List<Outcome> = emptyList(), val accuracies: List<Double> = emptyList()) {
    companion object {
        /** [games] newest first. */
        fun of(games: List<GameEntity>) = HomeStats(
            games.size,
            games.mapNotNull { it.outcome }.take(5).reversed(),
            games.mapNotNull { it.accuracy }.take(10).reversed(),
        )
    }
}
