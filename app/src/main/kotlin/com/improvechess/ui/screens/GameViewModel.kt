package com.improvechess.ui.screens

import com.improvechess.text.Msg
import com.improvechess.R
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.improvechess.AppContainer
import com.improvechess.chess.Color
import com.improvechess.chess.EndReason
import com.improvechess.chess.GameResult
import com.improvechess.chess.GameSession
import com.improvechess.chess.GameStatus
import com.improvechess.chess.Material
import com.improvechess.chess.MaterialInfo
import com.improvechess.chess.Pos
import com.improvechess.engine.AdaptiveProfile
import com.improvechess.engine.BotLevels
import com.improvechess.ui.MoveSound
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.improvechess.ui.board.MoveTrail
import com.improvechess.ui.board.TrailMove

data class GameUiState(
    val loading: Boolean = true,
    val gameId: Long = 0,
    val userColor: Color = Color.WHITE,
    val level: Int = 1,
    val fen: String = Pos.START_FEN,
    val sanMoves: List<String> = emptyList(),
    val lastMove: String? = null,
    /** The last few moves, newest first, for looking back one at a time. */
    val trail: List<TrailMove> = emptyList(),
    val selected: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    val checkSquare: Int? = null,
    val userTurn: Boolean = false,
    val botThinking: Boolean = false,
    val status: GameStatus = GameStatus(GameResult.ONGOING, null),
    val material: MaterialInfo = MaterialInfo(emptyList(), emptyList(), 0),
    val pendingPromotion: Pair<Int, Int>? = null,
    val canTakeback: Boolean = false,
    val drawOfferPending: Boolean = false,
    val message: Msg? = null,
    val error: Msg? = null,
)

class GameViewModel(
    savedState: SavedStateHandle,
    private val c: AppContainer,
) : ViewModel() {
    private val gameId: Long = checkNotNull(savedState.get<Long>("id")) { "game id missing" }

    private val _state = MutableStateFlow(GameUiState(gameId = gameId))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MoveSound>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    val takebacksEnabled = c.settings.settings.map { it.takebacksEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private var session = GameSession()
    private val times = mutableListOf<Long>()
    private var takebacks = 0
    private var userColor = Color.WHITE
    private var level = 1
    private var botJob: Job? = null
    private var adaptiveProfile: AdaptiveProfile? = null

    // Think time counts only while the game screen is visible.
    private var turnAccumulatedMs = 0L
    private var turnResumedAt: Long? = null

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch { takebacksEnabled.collect { publish() } }
    }

    private suspend fun load() {
        val g = c.games.get(gameId)
        if (g == null) {
            _state.update { it.copy(loading = false, error = Msg.of(R.string.game_missing)) }
            return
        }
        userColor = g.color
        level = g.botLevel
        session = runCatching { GameSession.fromMoves(g.startFen, g.moves) }.getOrElse {
            // A corrupt move list should never happen; fall back to the longest legal prefix.
            val s = GameSession(g.startFen)
            for (m in g.moves) if (!s.play(m)) break
            s
        }
        times.clear()
        times += g.times.take(session.ply)
        while (times.size < session.ply) times += 0L
        takebacks = g.takebacks
        val status = if (g.finished) {
            GameStatus(g.gameResult, g.endReason?.let { runCatching { EndReason.valueOf(it) }.getOrNull() })
        } else session.status()
        _state.update { it.copy(loading = false, userColor = userColor, level = level, status = status) }
        publish()
        if (!g.finished && status.isOver) finish(status.result, status.reason!!)
        else if (!status.isOver) onTurnStart()
    }

    private fun publish() {
        val s = session
        val over = _state.value.status.isOver
        val userTurn = !over && s.sideToMove == userColor
        val check = if (s.inCheck) Pos.fromFen(s.fen).kingSquare(s.sideToMove) else null
        val userPlies = (0 until s.ply).count { moverOf(it) == userColor }
        _state.update {
            it.copy(
                fen = s.fen,
                sanMoves = s.sanMoves.toList(),
                lastMove = s.lastMoveUci,
                trail = MoveTrail.of(s.movesUci, s.fens, userMovedFirst = moverOf(0) == userColor),
                checkSquare = check,
                userTurn = userTurn && !it.botThinking,
                material = Material.of(s.fen),
                canTakeback = takebacksEnabled.value && userTurn && !it.botThinking && userPlies > 0,
            )
        }
    }

    private fun moverOf(ply: Int): Color {
        val startsWhite = Pos.fromFen(session.startFen).whiteToMove
        return if ((ply % 2 == 0) == startsWhite) Color.WHITE else Color.BLACK
    }

    private fun onTurnStart() {
        if (_state.value.status.isOver) return
        if (session.sideToMove == userColor) {
            turnAccumulatedMs = 0
            turnResumedAt = SystemClock.elapsedRealtime()
        } else {
            botMove()
        }
    }

    fun onResume() {
        if (turnResumedAt == null && _state.value.userTurn) turnResumedAt = SystemClock.elapsedRealtime()
    }

    fun onPause() {
        turnResumedAt?.let { turnAccumulatedMs += SystemClock.elapsedRealtime() - it }
        turnResumedAt = null
    }

    private fun userThinkMs(): Long {
        val running = turnResumedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0L
        return turnAccumulatedMs + running
    }

    fun canDragFrom(square: Int): Boolean {
        val st = _state.value
        if (!st.userTurn || st.pendingPromotion != null) return false
        return Pos.fromFen(st.fen).colorAt(square) == userColor
    }

    fun select(square: Int) {
        if (!canDragFrom(square)) return
        val targets = session.legalMovesFrom(square).map { Pos.squareOf(it.substring(2, 4)) }.toSet()
        _state.update { it.copy(selected = square, legalTargets = targets) }
    }

    fun onSquareTap(square: Int) {
        val st = _state.value
        if (!st.userTurn || st.pendingPromotion != null) return
        val sel = st.selected
        when {
            sel != null && square in st.legalTargets -> attemptMove(sel, square)
            sel == square -> clearSelection()
            canDragFrom(square) -> select(square)
            else -> clearSelection()
        }
    }

    private fun clearSelection() = _state.update { it.copy(selected = null, legalTargets = emptySet()) }

    fun attemptMove(from: Int, to: Int) {
        if (!_state.value.userTurn) return
        val uci = Pos.squareName(from) + Pos.squareName(to)
        when {
            session.needsPromotion(from, to) -> _state.update { it.copy(pendingPromotion = from to to) }
            session.isLegal(uci) -> playUser(uci)
            else -> clearSelection()
        }
    }

    fun choosePromotion(piece: Char?) {
        val (from, to) = _state.value.pendingPromotion ?: return
        _state.update { it.copy(pendingPromotion = null) }
        if (piece == null) { clearSelection(); return }
        playUser(Pos.squareName(from) + Pos.squareName(to) + piece.lowercaseChar())
    }

    private fun playUser(uci: String) {
        val think = userThinkMs()
        turnResumedAt = null
        val captured = !Pos.fromFen(session.fen).isEmpty(Pos.squareOf(uci.substring(2, 4))) ||
            (Pos.fromFen(session.fen)[Pos.squareOf(uci.substring(0, 2))].lowercaseChar() == 'p' && uci[0] != uci[2])
        if (!session.play(uci)) { clearSelection(); return }
        times += think
        _state.update { it.copy(selected = null, legalTargets = emptySet(), message = null) }
        afterMove(captured)
    }

    private fun afterMove(captured: Boolean) {
        publish()
        val status = session.status()
        _events.tryEmit(
            when {
                status.isOver -> MoveSound.GAME_END
                session.inCheck -> MoveSound.CHECK
                captured -> MoveSound.CAPTURE
                else -> MoveSound.MOVE
            }
        )
        viewModelScope.launch {
            if (status.isOver) finish(status.result, status.reason!!)
            else {
                c.games.saveProgress(gameId, session.movesUci.toList(), session.sanMoves.toList(), times.toList(), takebacks)
                onTurnStart()
            }
        }
    }

    private fun botMove() {
        if (botJob?.isActive == true) return
        _state.update { it.copy(botThinking = true, userTurn = false) }
        botJob = viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            val fen = session.fen
            val move = runCatching {
                if (BotLevels.isAdaptive(level)) {
                    val profile = adaptiveProfile ?: c.games.adaptiveProfile().also { adaptiveProfile = it }
                    c.bot.chooseAdaptiveMove(fen, profile)
                } else {
                    c.bot.chooseMove(fen, BotLevels.forLevel(level))
                }
            }.getOrElse {
                _state.update { s -> s.copy(message = Msg.of(R.string.game_engine_fallback)) }
                session.legalMovesUci().random()
            }
            // A short minimum delay so instant replies don't feel mechanical.
            val elapsed = SystemClock.elapsedRealtime() - started
            if (elapsed < MIN_BOT_DELAY_MS) delay(MIN_BOT_DELAY_MS - elapsed)
            if (session.fen != fen) return@launch // position changed (takeback) meanwhile
            val captured = !Pos.fromFen(fen).isEmpty(Pos.squareOf(move.substring(2, 4))) ||
                (Pos.fromFen(fen)[Pos.squareOf(move.substring(0, 2))].lowercaseChar() == 'p' && move[0] != move[2])
            if (!session.play(move)) {
                session.play(session.legalMovesUci().random())
            }
            times += SystemClock.elapsedRealtime() - started
            _state.update { it.copy(botThinking = false) }
            afterMove(captured)
        }
    }

    fun resign() {
        if (_state.value.status.isOver) return
        botJob?.cancel()
        viewModelScope.launch { finish(GameResult.winFor(userColor.opposite), EndReason.RESIGNATION) }
    }

    fun offerDraw() {
        val st = _state.value
        if (st.status.isOver || st.drawOfferPending || !st.userTurn) return
        _state.update { it.copy(drawOfferPending = true) }
        viewModelScope.launch {
            val accepted = runCatching { c.bot.acceptsDraw(session.fen) }.getOrDefault(false)
            _state.update { it.copy(drawOfferPending = false) }
            if (accepted) finish(GameResult.DRAW, EndReason.DRAW_AGREED)
            else _state.update { it.copy(message = Msg.of(R.string.game_draw_declined)) }
        }
    }

    fun takeback() {
        val st = _state.value
        if (!st.canTakeback) return
        // Undo the bot's reply (if any) and the user's last move.
        var undidUserMove = false
        while (session.ply > 0) {
            if (moverOf(session.ply - 1) == userColor) undidUserMove = true
            session.undo()
            if (times.isNotEmpty()) times.removeAt(times.lastIndex)
            if (undidUserMove && session.sideToMove == userColor) break
        }
        takebacks++
        _state.update { it.copy(selected = null, legalTargets = emptySet(), message = null) }
        publish()
        viewModelScope.launch {
            c.games.saveProgress(gameId, session.movesUci.toList(), session.sanMoves.toList(), times.toList(), takebacks)
        }
        onTurnStart()
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private suspend fun finish(result: GameResult, reason: EndReason) {
        turnResumedAt = null
        _state.update { it.copy(status = GameStatus(result, reason), userTurn = false, botThinking = false, selected = null, legalTargets = emptySet()) }
        c.games.finish(gameId, session.movesUci.toList(), session.sanMoves.toList(), times.toList(), result, reason, takebacks)
        c.enqueueAnalysis(gameId)
        publish()
    }

    companion object {
        const val MIN_BOT_DELAY_MS = 450L
    }
}
