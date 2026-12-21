package com.improvechess.ui.screens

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.appContainer
import com.improvechess.chess.Color
import com.improvechess.chess.GameResult
import com.improvechess.engine.BotLevels
import com.improvechess.ui.board.ChessBoard
import com.improvechess.ui.board.TrailMove
import com.improvechess.ui.theme.BoardColors
import com.improvechess.ui.board.pieceDrawable

@OptIn(ExperimentalMaterial3Api::class)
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
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.game_title, Labels.botName(st.level).text()), style = MaterialTheme.typography.titleMedium)
                        Text(
                            Labels.botLabel(st.level).text(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val botColor = st.userColor.opposite
            // Which recent move is being looked at (0 = the last one); any new move puts it away.
            var back by remember(st.sanMoves.size) { mutableStateOf<Int?>(null) }
            val lookBack = settings?.moveArrows == true
            val viewed = if (lookBack) back?.let { st.trail.getOrNull(it) } else null
            PlayerStrip(
                name = stringResource(R.string.bot),
                captured = if (botColor == Color.WHITE) st.material.capturedByWhite else st.material.capturedByBlack,
                advantage = st.material.balance * botColor.sign,
                thinking = st.botThinking,
            )
            ChessBoard(
                fen = st.fen,
                flipped = st.userColor == Color.BLACK,
                modifier = Modifier.fillMaxWidth(),
                lastMove = viewed?.uci ?: st.lastMove,
                arrows = listOfNotNull(
                    viewed?.let { it.uci to (if (it.byUser) BoardColors.TrailUser else BoardColors.TrailBot).copy(alpha = 0.85f) },
                ),
                captured = viewed?.let { m -> m.captured?.let { Pos.squareOf(m.uci.substring(2, 4)) to it } },
                arrowWidth = 0.75f,
                animate = !st.loading,
                selected = st.selected,
                legalTargets = st.legalTargets,
                checkSquare = st.checkSquare,
                interactive = !st.loading && !st.status.isOver,
                canDragFrom = vm::canDragFrom,
                onSquareTap = vm::onSquareTap,
                onDragStart = vm::select,
                onDragMove = vm::attemptMove,
            )
            PlayerStrip(
                name = stringResource(R.string.you),
                captured = if (st.userColor == Color.WHITE) st.material.capturedByWhite else st.material.capturedByBlack,
                advantage = st.material.balance * st.userColor.sign,
                thinking = false,
            )
            MoveList(st.sanMoves, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            if (lookBack) {
                LookBackBar(
                    viewed = viewed,
                    count = st.trail.size,
                    onOlder = { back = ((back ?: -1) + 1).coerceAtMost(st.trail.size - 1) },
                    onNewer = { back = back?.let { if (it > 0) it - 1 else null } },
                )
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
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    OutlinedButton(onClick = { confirmResign = true }, enabled = !st.loading, modifier = Modifier.pressScale(!st.loading)) {
                        Icon(Icons.Filled.Flag, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.game_resign))
                    }
                    OutlinedButton(onClick = vm::offerDraw, enabled = st.userTurn && !st.drawOfferPending, modifier = Modifier.pressScale(st.userTurn && !st.drawOfferPending)) {
                        Icon(Icons.Filled.Handshake, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(stringResource(if (st.drawOfferPending) R.string.game_asking else R.string.game_offer_draw))
                    }
                    if (st.canTakeback || (settings?.takebacksEnabled == true)) {
                        OutlinedButton(onClick = vm::takeback, enabled = st.canTakeback, modifier = Modifier.pressScale(st.canTakeback)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.game_undo))
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Button(onClick = { onReview(st.gameId) }, modifier = Modifier.pressScale()) { Text(stringResource(R.string.game_review)) }
                    OutlinedButton(onClick = onNewGame, modifier = Modifier.pressScale()) { Text(stringResource(R.string.new_game)) }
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

@Composable
private fun PlayerStrip(name: String, captured: List<Char>, advantage: Int, thinking: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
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
                    1f, 0.35f, infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath",
                )
                Text(stringResource(R.string.game_thinking), Modifier.graphicsLayer { alpha = breath.value }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Looks back at the last moves one at a time: the left arrow shows the last move on the board,
 * then the one before it; the right arrow comes forward again and finally clears the board.
 */
@Composable
private fun LookBackBar(viewed: TrailMove?, count: Int, onOlder: () -> Unit, onNewer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val canGoBack = count > 0 && (viewed == null || viewed.age < count - 1)
        FilledTonalIconButton(onClick = onOlder, enabled = canGoBack, modifier = Modifier.pressScale(canGoBack, pressed = 0.85f)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.trail_older))
        }
        AnimatedContent(
            viewed,
            transitionSpec = {
                val older = (targetState?.age ?: -1) > (initialState?.age ?: -1)
                val dir = if (older) -1 else 1
                (slideInHorizontally(tween(220, easing = Motion.Arrive)) { dir * it / 5 } + fadeIn(tween(180)))
                    .togetherWith(slideOutHorizontally(tween(180)) { -dir * it / 5 } + fadeOut(tween(110)))
            },
            modifier = Modifier.width(230.dp),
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
                    Text(
                        stringResource(if (m.byUser) R.string.you else R.string.bot),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (m.byUser) BoardColors.TrailUser else BoardColors.TrailBot,
                    )
                    Text("${m.uci.substring(0, 2)} → ${m.uci.substring(2, 4)}", style = MaterialTheme.typography.titleSmall)
                    m.captured?.let {
                        Text("×", style = MaterialTheme.typography.titleSmall)
                        Image(painterResource(pieceDrawable(it)), stringResource(R.string.trail_captured, pieceName(it)), Modifier.size(22.dp))
                    }
                    Text(
                        "${m.age + 1}/$count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FilledTonalIconButton(onClick = onNewer, enabled = viewed != null, modifier = Modifier.pressScale(viewed != null, pressed = 0.85f)) {
            if (viewed?.age == 0) Icon(Icons.Filled.Close, stringResource(R.string.trail_hide))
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
            val highlight by animateColorAsState(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isCurrent) 1f else 0f), tween(200), label = "move",
            )
            Surface(
                modifier = Modifier.animateItem(),
                color = highlight,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                onClick = { onSelect?.invoke(i) },
                enabled = onSelect != null,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun PromotionDialog(color: Color, onPick: (Char?) -> Unit) {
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
