package com.improvechess.ui.screens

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
import com.improvechess.ui.board.MoveTrail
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
        st.message?.let { snackbar.showSnackbar(it); vm.dismissMessage() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Bot · ${BotLevels.name(st.level)}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            BotLevels.label(st.level),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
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
            PlayerStrip(
                name = "Bot",
                captured = if (botColor == Color.WHITE) st.material.capturedByWhite else st.material.capturedByBlack,
                advantage = st.material.balance * botColor.sign,
                thinking = st.botThinking,
            )
            ChessBoard(
                fen = st.fen,
                flipped = st.userColor == Color.BLACK,
                modifier = Modifier.fillMaxWidth(),
                lastMove = st.lastMove,
                arrows = if (settings?.moveArrows == true) {
                    st.trail.map { m ->
                        m.uci to (if (m.byUser) BoardColors.TrailUser else BoardColors.TrailBot)
                            .copy(alpha = MoveTrail.alpha(m.age))
                    }
                } else emptyList(),
                arrowWidth = 0.55f,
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
                name = "You",
                captured = if (st.userColor == Color.WHITE) st.material.capturedByWhite else st.material.capturedByBlack,
                advantage = st.material.balance * st.userColor.sign,
                thinking = false,
            )
            MoveList(st.sanMoves, Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            Spacer(Modifier.weight(1f))
            if (!st.status.isOver) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    OutlinedButton(onClick = { confirmResign = true }, enabled = !st.loading) {
                        Icon(Icons.Filled.Flag, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Resign")
                    }
                    OutlinedButton(onClick = vm::offerDraw, enabled = st.userTurn && !st.drawOfferPending) {
                        Icon(Icons.Filled.Handshake, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (st.drawOfferPending) "Asking…" else "Offer draw")
                    }
                    if (st.canTakeback || (settings?.takebacksEnabled == true)) {
                        OutlinedButton(onClick = vm::takeback, enabled = st.canTakeback) {
                            Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Undo")
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Button(onClick = { onReview(st.gameId) }) { Text("Review game") }
                    OutlinedButton(onClick = onNewGame) { Text("New game") }
                }
            }
        }
    }

    if (confirmResign) {
        AlertDialog(
            onDismissRequest = { confirmResign = false },
            title = { Text("Resign this game?") },
            text = { Text("The game will be saved as a loss and analysed.") },
            confirmButton = { TextButton(onClick = { confirmResign = false; vm.resign() }) { Text("Resign") } },
            dismissButton = { TextButton(onClick = { confirmResign = false }) { Text("Keep playing") } },
        )
    }

    st.pendingPromotion?.let {
        PromotionDialog(color = st.userColor, onPick = vm::choosePromotion)
    }

    if (st.status.isOver && !resultDismissed && !st.loading) {
        val userWon = st.status.result == GameResult.winFor(st.userColor)
        val title = when {
            st.status.result == GameResult.DRAW -> "Draw"
            userWon -> "You won!"
            else -> "You lost"
        }
        AlertDialog(
            onDismissRequest = { resultDismissed = true },
            title = { Text(title) },
            text = {
                Text("${st.status.reason?.label ?: ""}. Your moves are being analysed in the background; the review will show what to learn from this game.")
            },
            confirmButton = { TextButton(onClick = { resultDismissed = true; onReview(st.gameId) }) { Text("Review") } },
            dismissButton = { TextButton(onClick = { resultDismissed = true; onNewGame() }) { Text("New game") } },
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
                captured.forEach { p ->
                    Image(painterResource(pieceDrawable(p)), null, Modifier.size(18.dp))
                }
            }
            if (advantage > 0) {
                Spacer(Modifier.width(6.dp))
                Text("+$advantage", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(thinking, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
                Text("thinking…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            Surface(
                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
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
        title = { Text("Promote to") },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf('q', 'r', 'b', 'n').forEach { p ->
                    val ch = if (color == Color.WHITE) p.uppercaseChar() else p
                    IconButton(onClick = { onPick(p) }, modifier = Modifier.size(64.dp)) {
                        Image(painterResource(pieceDrawable(ch)), contentDescription = "Promote to $p", Modifier.size(56.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text("Cancel") } },
    )
}
