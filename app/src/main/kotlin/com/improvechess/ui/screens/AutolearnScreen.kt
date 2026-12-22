package com.improvechess.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.R
import com.improvechess.analysis.LearnerProfile
import com.improvechess.analysis.Puzzle
import com.improvechess.appContainer
import com.improvechess.chess.Color
import com.improvechess.chess.Pos
import com.improvechess.text.Labels
import com.improvechess.ui.ActionTile
import com.improvechess.ui.MainButton
import com.improvechess.ui.Motion
import com.improvechess.ui.MoveSound
import com.improvechess.ui.Tile
import com.improvechess.ui.TileColumn
import com.improvechess.ui.TileTopBar
import com.improvechess.ui.appear
import com.improvechess.ui.board.ChessBoard
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Puzzles made from the user's own mistakes. Nothing is given away until they ask for a hint. */
@Composable
fun AutolearnScreen(
    onBack: () -> Unit,
    onOpenGame: (gameId: Long, ply: Int) -> Unit,
    vm: AutolearnViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val st by vm.state.collectAsStateWithLifecycle()
    val container = LocalContext.current.appContainer
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(Unit) {
        vm.events.collect { sound ->
            if (settings?.soundEnabled != false) container.feedback.play(sound)
            if (settings?.hapticsEnabled != false) container.feedback.vibrate(strong = sound != MoveSound.MOVE)
        }
    }
    val ready = if (st.due > 0) pluralStringResource(R.plurals.learn_ready, st.due, st.due) else null
    Scaffold(topBar = { TileTopBar(stringResource(R.string.learn_title), onBack, ready) }) { padding ->
        if (st.loading) return@Scaffold
        TileColumn(padding, edge = 8.dp) {
            val p = st.puzzle
            if (p == null) NothingToDo(st, vm::practiseAnyway) else PuzzleTiles(st, p, vm, onOpenGame)
            // It names skills, which would be a hint while a puzzle is open.
            if (p == null || st.step.isOver) AboutYou(st.profile)
            DataMeter(st.profile.movesCounted, st.profile.gamesAnalyzed)
        }
    }
    if (st.pendingPromotion != null) {
        PromotionDialog(color = st.puzzle?.color ?: Color.WHITE, onPick = vm::choosePromotion)
    }
}

@Composable
private fun PuzzleTiles(st: AutolearnState, p: Puzzle, vm: AutolearnViewModel, onOpenGame: (Long, Int) -> Unit) {
    // The second hint marks the piece to move.
    val marked = if (st.hints >= 2 && !st.step.isOver) Pos.squareOf(p.bestUci.substring(0, 2)) else null
    Tile(padding = PaddingValues(0.dp)) {
        ChessBoard(
            fen = st.fen,
            flipped = p.color == Color.BLACK,
            modifier = Modifier.fillMaxWidth(),
            lastMove = st.lastMove,
            selected = st.selected ?: marked,
            legalTargets = st.legalTargets,
            checkSquare = st.checkSquare,
            interactive = !st.step.isOver,
            canDragFrom = vm::canDragFrom,
            onSquareTap = vm::onSquareTap,
            onDragStart = vm::select,
            onDragMove = vm::attemptMove,
        )
    }
    Tile(Modifier.animateContentSize(tween(260, easing = Motion.Arrive))) { Explanation(st, p) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (st.step.isOver) {
            ActionTile(Icons.Filled.History, stringResource(R.string.learn_see_game), { onOpenGame(p.gameId, p.ply) }, Modifier.weight(1f))
            MainButton(stringResource(R.string.learn_next), vm::next, Modifier.weight(2f))
        } else {
            val thinking = st.step == PuzzleStep.THINKING
            val hint = when (st.hints) {
                0 -> R.string.learn_hint
                1 -> R.string.learn_hint_more
                else -> R.string.learn_show_answer
            }
            ActionTile(Icons.Filled.Lightbulb, stringResource(hint), vm::hint, Modifier.weight(1f), thinking)
            ActionTile(Icons.Filled.SkipNext, stringResource(R.string.learn_skip), vm::next, Modifier.weight(1f), thinking && st.due > 1)
        }
    }
}

@Composable
private fun Explanation(st: AutolearnState, p: Puzzle) {
    val body = MaterialTheme.typography.bodyMedium
    val title = when {
        st.step == PuzzleStep.CHECKING -> stringResource(R.string.learn_checking)
        st.step == PuzzleStep.SOLVED -> stringResource(R.string.learn_correct)
        st.step == PuzzleStep.SHOWN -> stringResource(R.string.learn_answer, p.bestSan)
        st.miss == Miss.SAME_AS_IN_GAME -> stringResource(R.string.learn_same_move)
        st.miss == Miss.WEAKER_MOVE -> stringResource(R.string.learn_wrong)
        st.miss == Miss.NOT_CHECKED -> stringResource(R.string.learn_not_checked)
        else -> stringResource(R.string.learn_find)
    }
    Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(4.dp))
    if (!st.step.isOver) {
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.gameDate))
        Text(
            stringResource(if (p.color == Color.WHITE) R.string.learn_from_white else R.string.learn_from_black, date),
            style = body, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        if (st.solvedWith != null && st.solvedWith != p.bestSan) {
            Text(stringResource(R.string.learn_engine_choice, p.bestSan), style = body)
        }
        Text(stringResource(R.string.learn_in_game, p.playedSan, p.winPctLoss.roundToInt()), style = body)
    }
    if (st.hints >= 1 || st.step.isOver) {
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.review_skill, stringResource(p.weakness.skill)), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(p.weakness.study), style = body)
    }
    if (st.hints >= 2 && !st.step.isOver) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.learn_hint_piece), style = body)
    }
}

@Composable
private fun NothingToDo(st: AutolearnState, onPractise: () -> Unit) {
    val (title, text) = when {
        st.profile.gamesAnalyzed == 0 -> stringResource(R.string.learn_none_title) to stringResource(R.string.learn_none_text)
        st.total == 0 -> stringResource(R.string.learn_clean_title) to stringResource(R.string.learn_clean_text)
        else -> {
            val at = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(st.nextDueAt ?: 0L))
            stringResource(R.string.learn_done_title) to stringResource(R.string.learn_done_text, at)
        }
    }
    Tile(Modifier.appear(), inverted = true) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
    if (st.total > 0) MainButton(stringResource(R.string.learn_practise_anyway), onPractise)
}

/** What the choice of puzzles rests on: the costliest skills and the way the user plays. */
@Composable
private fun AboutYou(profile: LearnerProfile) {
    val style = profile.style
    val lines = buildList {
        if (profile.needs.isNotEmpty()) {
            val skills = profile.needs.keys.take(3).map { stringResource(it.skill) }
            add(stringResource(R.string.learn_you_skills, skills.joinToString(", ")))
        }
        style.weakestPhase?.let { add(stringResource(R.string.learn_you_phase, stringResource(Labels.of(it)))) }
        style.costliestPiece?.let { add(stringResource(R.string.learn_you_piece, stringResource(pieceKind(it)))) }
        if (style.rushes) add(stringResource(R.string.learn_you_rush))
    }
    if (lines.isEmpty()) return
    Tile(Modifier.appear(2)) {
        Text(stringResource(R.string.learn_you_title), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private fun pieceKind(p: Char): Int = when (p) {
    'k' -> R.string.kind_king
    'q' -> R.string.kind_queen
    'r' -> R.string.kind_rook
    'b' -> R.string.kind_bishop
    'n' -> R.string.kind_knight
    else -> R.string.kind_pawn
}
