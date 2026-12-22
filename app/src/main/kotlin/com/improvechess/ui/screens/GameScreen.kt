package com.improvechess.ui.screens

import androidx.compose.material.icons.filled.Add
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.PaddingValues
import com.improvechess.ui.theme.Accent
import com.improvechess.ui.MainButton
import com.improvechess.ui.ActionTile
import com.improvechess.ui.TileTopBar
import com.improvechess.ui.TileColumn
import com.improvechess.ui.Tile
import com.improvechess.chess.Material
import com.improvechess.chess.Pos
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import com.improvechess.ui.pressScale
import com.improvechess.ui.popIn
import com.improvechess.ui.Motion
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import com.improvechess.ui.board.pieceName
import com.improvechess.text.text
import com.improvechess.text.Labels
import com.improvechess.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.appContainer
import com.improvechess.chess.Color
import com.improvechess.chess.GameResult
import com.improvechess.ui.board.ChessBoard
import com.improvechess.ui.board.PastPosition
import com.improvechess.ui.theme.BoardColors
import com.improvechess.ui.board.pieceDrawable

@Composable
fun GameScreen(
    onBack: () -> Unit,
    onReview: (Long) -> Unit,
    onNewGame: () -> Unit,
    vm: GameViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = context.appContainer
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val snackbar = remember { SnackbarHostState() }
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    var resultDismissed by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.onPause() }

    LaunchedEffect(Unit) {
        vm.events.collect { sound ->
            val s = settings
            if (s?.soundEnabled != false) container.feedback.play(sound)
            if (s?.hapticsEnabled != false) container.feedback.vibrate(strong = sound != com.improvechess.ui.MoveSound.MOVE)
        }
    }
    LaunchedEffect(st.message) {
        st.message?.let { snackbar.showSnackbar(it.resolve(context.resources)); vm.dismissMessage() }
    }

    Scaffold(
        topBar = {
            TileTopBar(stringResource(R.string.game_title, Labels.botName(st.level).text()), onBack, Labels.botLabel(st.level).text())
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        TileColumn(padding, edge = 8.dp) {
            val botColor = st.userColor.opposite
            // How many moves back the board is showing (0 = the game as it is); any new move returns to it.
            var back by remember(st.sanMoves.size) { mutableIntStateOf(0) }
            val lookBack = settings?.moveArrows == true
            val viewed = if (lookBack) st.trail.getOrNull(back - 1) else null
            val shownFen = viewed?.fen ?: st.fen
            val material = remember(shownFen) { Material.of(shownFen) }
            val pastCheck = remember(viewed) {
                viewed?.let { Pos.fromFen(it.fen) }?.let { p -> p.kingSquare(p.sideToMove).takeIf { p.inCheck(p.sideToMove) } }
            }
            Tile(padding = PaddingValues(0.dp)) {
                PlayerStrip(
                    name = stringResource(R.string.bot),
                    color = botColor,
                    captured = if (botColor == Color.WHITE) material.capturedByWhite else material.capturedByBlack,
                    advantage = material.balance * botColor.sign,
                    thinking = st.botThinking,
                )
                ChessBoard(
                    fen = shownFen,
                    flipped = st.userColor == Color.BLACK,
                    modifier = Modifier.fillMaxWidth(),
                    lastMove = if (viewed != null) viewed.lastMove else st.lastMove,
                    animate = !st.loading,
                    selected = st.selected.takeIf { viewed == null },
                    legalTargets = if (viewed == null) st.legalTargets else emptySet(),
                    checkSquare = if (viewed == null) st.checkSquare else pastCheck,
                    interactive = viewed != null || (!st.loading && !st.status.isOver),
                    // The past cannot be played on: a tap on the board returns to the game.
                    canDragFrom = { viewed == null && vm.canDragFrom(it) },
                    onSquareTap = { if (viewed != null) back = 0 else vm.onSquareTap(it) },
                    onDragStart = vm::select,
                    onDragMove = vm::attemptMove,
                )
                PlayerStrip(
                    name = stringResource(R.string.you),
                    color = st.userColor,
                    captured = if (st.userColor == Color.WHITE) material.capturedByWhite else material.capturedByBlack,
                    advantage = material.balance * st.userColor.sign,
                    thinking = false,
                )
            }
            AnimatedVisibility(
                st.sanMoves.isNotEmpty(),
                enter = fadeIn(tween(260)) + expandVertically(tween(320, easing = Motion.Arrive)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(240)),
            ) {
                Tile(padding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                    MoveList(st.sanMoves, Modifier.fillMaxWidth())
                    if (lookBack) {
                        LookBackBar(
                            viewed = viewed,
                            count = st.trail.size,
                            onOlder = { back = (back + 1).coerceAtMost(st.trail.size) },
                            onNewer = { back = (back - 1).coerceAtLeast(0) },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            AnimatedContent(
                st.status.isOver,
                transitionSpec = {
                    (fadeIn(tween(260, delayMillis = 120)) + slideInVertically(tween(320, delayMillis = 120, easing = Motion.Arrive)) { it / 3 })
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "actions",
            ) { over ->
                if (!over) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile(Icons.Filled.Flag, stringResource(R.string.game_resign), { confirmResign = true }, Modifier.weight(1f), !st.loading)
                        ActionTile(
                            Icons.Filled.Handshake,
                            stringResource(if (st.drawOfferPending) R.string.game_asking else R.string.game_offer_draw),
                            vm::offerDraw, Modifier.weight(1f), st.userTurn && !st.drawOfferPending,
                        )
                        if (st.canTakeback || (settings?.takebacksEnabled == true)) {
                            ActionTile(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.game_undo), vm::takeback, Modifier.weight(1f), st.canTakeback)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ActionTile(Icons.Filled.Add, stringResource(R.string.new_game), onNewGame, Modifier.weight(1f))
                        MainButton(stringResource(R.string.game_review), { onReview(st.gameId) }, Modifier.weight(2f))
                    }
                }
            }
        }
    }

    if (confirmResign) {
        AlertDialog(
            onDismissRequest = { confirmResign = false },
            title = { Text(stringResource(R.string.game_resign_title)) },
            text = { Text(stringResource(R.string.game_resign_text)) },
            confirmButton = { TextButton(onClick = { confirmResign = false; vm.resign() }) { Text(stringResource(R.string.game_resign)) } },
            dismissButton = { TextButton(onClick = { confirmResign = false }) { Text(stringResource(R.string.game_keep_playing)) } },
        )
    }

    st.pendingPromotion?.let {
        PromotionDialog(color = st.userColor, onPick = vm::choosePromotion)
    }

    // Let the last move land before the result covers the board.
    var showResult by remember { mutableStateOf(false) }
    val finished = st.status.isOver && !st.loading
    LaunchedEffect(finished) {
        if (finished) delay(650)
        showResult = finished
    }
    if (showResult && finished && !resultDismissed) {
        val userWon = st.status.result == GameResult.winFor(st.userColor)
        val title = when {
            st.status.result == GameResult.DRAW -> stringResource(R.string.game_draw)
            userWon -> stringResource(R.string.game_you_won)
            else -> stringResource(R.string.game_you_lost)
        }
        AlertDialog(
            onDismissRequest = { resultDismissed = true },
            title = { Text(title) },
            text = {
                Text(stringResource(R.string.game_over_text, st.status.reason?.let { stringResource(Labels.of(it)) } ?: ""))
            },
            confirmButton = { TextButton(onClick = { resultDismissed = true; onReview(st.gameId) }) { Text(stringResource(R.string.game_review_short)) } },
            dismissButton = { TextButton(onClick = { resultDismissed = true; onNewGame() }) { Text(stringResource(R.string.new_game)) } },
        )
    }
}

/** One side of the board: a disc in the side's colour, the name, what it has taken. */
@Composable
private fun PlayerStrip(name: String, color: Color, captured: List<Char>, advantage: Int, thinking: Boolean) {
    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(12.dp)
                .background(if (color == Color.WHITE) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(10.dp))
        // On the board's grey, where pieces of both colours show in either theme.
        if (captured.isNotEmpty()) Row(
            Modifier.background(BoardColors.Dark, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy((-6).dp),
        ) {
            captured.forEachIndexed { i, p ->
                // The n-th piece of a kind keeps its identity, so only a new capture pops in.
                key(p, captured.take(i).count { it == p }) {
                    Image(painterResource(pieceDrawable(p)), null, Modifier.popIn().size(18.dp))
                }
            }
        }
        if (advantage > 0) {
            Spacer(Modifier.width(6.dp))
            Text("+$advantage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(thinking, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
            val breath = rememberInfiniteTransition(label = "thinking").animateFloat(
                1f, 0.25f, infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.game_thinking), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(7.dp))
                Box(Modifier.graphicsLayer { alpha = breath.value }.size(9.dp).background(Accent, CircleShape))
            }
        }
    }
}

/**
 * Steps the board back through the last positions; the right button comes forward again, up to
 * the game as it is now.
 */
@Composable
private fun LookBackBar(viewed: PastPosition?, count: Int, onOlder: () -> Unit, onNewer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val canGoBack = count > 0 && (viewed == null || viewed.back < count)
        FilledTonalIconButton(onClick = onOlder, enabled = canGoBack, modifier = Modifier.pressScale(canGoBack, pressed = 0.85f)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.trail_older))
        }
        AnimatedContent(
            viewed,
            transitionSpec = {
                val older = (targetState?.back ?: 0) > (initialState?.back ?: 0)
                val dir = if (older) -1 else 1
                (slideInHorizontally(tween(220, easing = Motion.Arrive)) { dir * it / 5 } + fadeIn(tween(180)))
                    .togetherWith(slideOutHorizontally(tween(180)) { -dir * it / 5 } + fadeOut(tween(110)))
            },
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
            label = "lookBack",
        ) { m ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (m == null) {
                    Text(
                        stringResource(R.string.trail_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (m.lastMove == null) {
                        Text(stringResource(R.string.trail_start), style = MaterialTheme.typography.titleSmall)
                    } else {
                        Text(
                            stringResource(if (m.byUser) R.string.you else R.string.bot),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text("${m.lastMove.substring(0, 2)} → ${m.lastMove.substring(2, 4)}", style = MaterialTheme.typography.titleSmall)
                    }
                    m.captured?.let {
                        Text("×", style = MaterialTheme.typography.titleSmall)
                        Image(painterResource(pieceDrawable(it)), stringResource(R.string.trail_captured, pieceName(it)), Modifier.size(22.dp))
                    }
                    Text(
                        "−${m.back}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FilledTonalIconButton(onClick = onNewer, enabled = viewed != null, modifier = Modifier.pressScale(viewed != null, pressed = 0.85f)) {
            if (viewed?.back == 1) Icon(Icons.Filled.Close, stringResource(R.string.trail_hide))
            else Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.trail_newer))
        }
    }
}

@Composable
fun MoveList(sans: List<String>, modifier: Modifier = Modifier, current: Int? = null, onSelect: ((Int) -> Unit)? = null) {
    val listState = rememberLazyListState()
    LaunchedEffect(sans.size, current) {
        val target = current ?: (sans.size - 1)
        if (target >= 0) listState.animateScrollToItem(target.coerceAtLeast(0))
    }
    LazyRow(modifier.height(36.dp), state = listState, verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(sans) { i, san ->
            val label = if (i % 2 == 0) "${i / 2 + 1}. $san" else san
            val isCurrent = current == i
            val ink = MaterialTheme.colorScheme.primary
            val highlight by animateColorAsState(ink.copy(alpha = if (isCurrent) 1f else 0f), tween(200), label = "move")
            val text by animateColorAsState(if (isCurrent) MaterialTheme.colorScheme.onPrimary else ink, tween(200), label = "moveText")
            Surface(
                modifier = Modifier.animateItem(),
                color = highlight,
                contentColor = text,
                shape = CircleShape,
                onClick = { onSelect?.invoke(i) },
                enabled = onSelect != null,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
internal fun PromotionDialog(color: Color, onPick: (Char?) -> Unit) {
    AlertDialog(
        onDismissRequest = { onPick(null) },
        title = { Text(stringResource(R.string.game_promote_to)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf('q', 'r', 'b', 'n').forEach { p ->
                    val ch = if (color == Color.WHITE) p.uppercaseChar() else p
                    IconButton(onClick = { onPick(p) }, modifier = Modifier.popIn().pressScale(pressed = 0.85f).size(64.dp)) {
                        Image(painterResource(pieceDrawable(ch)), contentDescription = pieceName(ch), Modifier.size(56.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.cancel)) } },
    )
}
