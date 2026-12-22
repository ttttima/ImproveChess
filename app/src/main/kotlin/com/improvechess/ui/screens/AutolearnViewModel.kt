package com.improvechess.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.improvechess.AppContainer
import com.improvechess.analysis.Autolearn
import com.improvechess.analysis.LearnerProfile
import com.improvechess.analysis.Puzzle
import com.improvechess.chess.EndReason
import com.improvechess.chess.GameSession
import com.improvechess.chess.Pos
import com.improvechess.data.PuzzleProgressEntity
import com.improvechess.engine.Score
import com.improvechess.ui.MoveSound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PuzzleStep {
    /** Waiting for a move. */
    THINKING,
    /** The engine is judging the move. */
    CHECKING,
    SOLVED,
    /** The user asked for the answer. */
    SHOWN;

    val isOver get() = this == SOLVED || this == SHOWN
}

/** What the last try was, while the puzzle is still open. */
enum class Miss { WEAKER_MOVE, SAME_AS_IN_GAME, NOT_CHECKED }

data class AutolearnState(
    val loading: Boolean = true,
    val profile: LearnerProfile = LearnerProfile(),
    /** Puzzles that are due, the open one included. */
    val due: Int = 0,
    val total: Int = 0,
    /** When nothing is due: the time the next puzzle comes back. */
    val nextDueAt: Long? = null,
    val puzzle: Puzzle? = null,
    val step: PuzzleStep = PuzzleStep.THINKING,
    val miss: Miss? = null,
    /** 0 none, 1 the skill, 2 also the piece to move. */
    val hints: Int = 0,
    val fen: String = Pos.START_FEN,
    val lastMove: String? = null,
    val checkSquare: Int? = null,
    val selected: Int? = null,
    val legalTargets: Set<Int> = emptySet(),
    val pendingPromotion: Pair<Int, Int>? = null,
    /** The move that solved it, in chess notation. */
    val solvedWith: String? = null,
)

class AutolearnViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(AutolearnState())
    val state: StateFlow<AutolearnState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<MoveSound>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private var puzzles: List<Puzzle> = emptyList()
    private var progress: Map<Pair<Long, Int>, PuzzleProgressEntity> = emptyMap()
    /** The puzzle's position; moves are tried out on copies. */
    private var session = GameSession()
    private var missed = false
    private var job: Job? = null

    private data class Data(
        val puzzles: List<Puzzle>, val profile: LearnerProfile, val progress: Map<Pair<Long, Int>, PuzzleProgressEntity>,
    )

    init {
        viewModelScope.launch {
            combine(c.games.observeHistory(), c.games.observeAllUserMoves(), c.games.observePuzzleProgress()) { games, moves, seen ->
                Data(Autolearn.puzzles(games, moves), Autolearn.profile(games, moves), seen.associateBy { it.gameId to it.ply })
            }.flowOn(Dispatchers.Default).collect { d ->
                puzzles = d.puzzles
                progress = d.progress
                _state.update { it.copy(profile = d.profile) }
                count()
                // A new analysis may bring the first puzzle; an open one is never pulled away.
                if (_state.value.puzzle == null) open(pick())
            }
        }
    }

    private fun count() {
        val now = System.currentTimeMillis()
        val due = puzzles.count { Autolearn.isDue(progress[it.key], now) }
        _state.update {
            it.copy(
                due = due, total = puzzles.size,
                nextDueAt = if (due > 0) null else puzzles.mapNotNull { p -> progress[p.key]?.dueAt }.minOrNull(),
            )
        }
    }

    private fun pick(last: Puzzle? = null, ignoreDue: Boolean = false): Puzzle? =
        Autolearn.next(puzzles, progress, _state.value.profile, System.currentTimeMillis(), last, ignoreDue)

    private fun open(p: Puzzle?) {
        job?.cancel()
        missed = false
        _state.update {
            AutolearnState(loading = false, profile = it.profile, due = it.due, total = it.total, nextDueAt = it.nextDueAt, puzzle = p)
        }
        if (p != null) {
            session = GameSession(p.fen)
            showStart()
        }
    }

    private fun showStart() = _state.update {
        it.copy(
            fen = session.fen, lastMove = it.puzzle?.previousMove, selected = null, legalTargets = emptySet(),
            checkSquare = checkedKing(session),
        )
    }

    private fun checkedKing(s: GameSession): Int? = if (s.inCheck) Pos.fromFen(s.fen).kingSquare(s.sideToMove) else null

    fun next() {
        count()
        open(pick(_state.value.puzzle))
    }

    /** Goes on although nothing is due. */
    fun practiseAnyway() = open(pick(ignoreDue = true))

    fun hint() {
        val st = _state.value
        val p = st.puzzle ?: return
        if (st.step != PuzzleStep.THINKING) return
        if (st.hints < 2) {
            _state.update { it.copy(hints = it.hints + 1) }
            return
        }
        job?.cancel()
        play(p.bestUci)
        _state.update { it.copy(step = PuzzleStep.SHOWN, miss = null) }
        save(p, clean = false)
    }

    fun canDragFrom(square: Int): Boolean {
        val st = _state.value
        val p = st.puzzle ?: return false
        // Not while the last try is still on the board.
        return st.step == PuzzleStep.THINKING && st.pendingPromotion == null && st.fen == session.fen &&
            Pos.fromFen(st.fen).colorAt(square) == p.color
    }

    fun select(square: Int) {
        if (!canDragFrom(square)) return
        val targets = session.legalMovesFrom(square).map { Pos.squareOf(it.substring(2, 4)) }.toSet()
        _state.update { it.copy(selected = square, legalTargets = targets) }
    }

    fun onSquareTap(square: Int) {
        val st = _state.value
        val sel = st.selected
        when {
            sel != null && square in st.legalTargets -> attemptMove(sel, square)
            sel != square && canDragFrom(square) -> select(square)
            else -> clearSelection()
        }
    }

    private fun clearSelection() = _state.update { it.copy(selected = null, legalTargets = emptySet()) }

    fun attemptMove(from: Int, to: Int) {
        if (!canDragFrom(from)) return
        val uci = Pos.squareName(from) + Pos.squareName(to)
        when {
            session.needsPromotion(from, to) -> _state.update { it.copy(pendingPromotion = from to to) }
            session.isLegal(uci) -> judge(uci)
            else -> clearSelection()
        }
    }

    fun choosePromotion(piece: Char?) {
        val (from, to) = _state.value.pendingPromotion ?: return
        _state.update { it.copy(pendingPromotion = null) }
        if (piece == null) clearSelection() else judge(Pos.squareName(from) + Pos.squareName(to) + piece.lowercaseChar())
    }

    /** Shows [uci] played from the puzzle's position and returns the game after it. */
    private fun play(uci: String): GameSession {
        val capture = !Pos.fromFen(session.fen).isEmpty(Pos.squareOf(uci.substring(2, 4)))
        val after = GameSession(session.fen).also { it.play(uci) }
        val check = checkedKing(after)
        _state.update { it.copy(fen = after.fen, lastMove = uci, checkSquare = check, selected = null, legalTargets = emptySet()) }
        _events.tryEmit(if (check != null) MoveSound.CHECK else if (capture) MoveSound.CAPTURE else MoveSound.MOVE)
        return after
    }

    private fun judge(uci: String) {
        val p = _state.value.puzzle ?: return
        val after = play(uci)
        _state.update { it.copy(step = PuzzleStep.CHECKING, miss = null) }
        job = viewModelScope.launch {
            val solved = try {
                val known = uci == p.bestUci || uci == p.playedUci
                Autolearn.solves(p, uci, if (known) 0 else evaluate(after))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (solved == true) {
                _state.update { it.copy(step = PuzzleStep.SOLVED, solvedWith = after.sanMoves.last()) }
                save(p, clean = !missed && _state.value.hints == 0)
                return@launch
            }
            // A move the engine could not judge is not held against the user.
            if (solved == false) missed = true
            val miss = if (solved == null) Miss.NOT_CHECKED else if (uci == p.playedUci) Miss.SAME_AS_IN_GAME else Miss.WEAKER_MOVE
            _state.update { it.copy(step = PuzzleStep.THINKING, miss = miss) }
            delay(SHOW_MISS_MS)
            showStart()
        }
    }

    /** The position after the user's move, from the user's side. */
    private suspend fun evaluate(after: GameSession): Int {
        val status = after.status()
        return when {
            status.reason == EndReason.CHECKMATE -> Score.MATE_CP
            status.isOver -> 0
            else -> -c.bot.evaluate(after.fen)
        }
    }

    private fun save(p: Puzzle, clean: Boolean) {
        val row = Autolearn.schedule(progress[p.key], p, clean, System.currentTimeMillis())
        progress = progress + (p.key to row)
        // The game may have been deleted meanwhile; its puzzles go with it.
        c.appScope.launch { runCatching { c.games.savePuzzleProgress(row) } }
    }

    companion object {
        private const val SHOW_MISS_MS = 900L
    }
}
