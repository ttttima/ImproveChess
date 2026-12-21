package com.improvechess.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.analysis.MoveClass
import com.improvechess.analysis.Weakness
import com.improvechess.chess.Color as Side
import com.improvechess.data.AnalysisState
import com.improvechess.data.MoveAnalysisEntity
import com.improvechess.data.Outcome
import com.improvechess.engine.Score
import com.improvechess.ui.board.ChessBoard
import com.improvechess.ui.theme.BoardColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    vm: ReviewViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val st by vm.state.collectAsStateWithLifecycle()
    val game = st.game
    val context = LocalContext.current
    var index by rememberSaveable { mutableIntStateOf(-1) }
    var focusPly by rememberSaveable { mutableIntStateOf(-1) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val lastIndex = st.fens.size - 1
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(lastIndex) {
        if (index < 0 && lastIndex > 0) {
            if (vm.initialPly >= 0) { index = vm.initialPly.coerceAtMost(lastIndex); focusPly = vm.initialPly }
            else index = lastIndex
        }
    }
    val i = index.coerceIn(0, lastIndex.coerceAtLeast(0))

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Game review") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete game") } },
        )
    }) { padding ->
        if (game == null) return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll)) {
            Header(st)
            val rowByPly = st.rows.associateBy { it.ply }
            val focused = rowByPly[focusPly]?.takeIf { focusPly == i }
            val arrows = buildList {
                if (focused != null) {
                    add(focused.uci to BoardColors.Played)
                    focused.bestMoveUci?.takeIf { it != focused.uci }?.let { add(it to BoardColors.Hint) }
                }
            }
            ChessBoard(
                fen = st.fens.getOrElse(i) { game.startFen },
                flipped = game.color == Side.BLACK,
                modifier = Modifier.fillMaxWidth(),
                lastMove = if (i > 0) st.moves.getOrNull(i - 1) else null,
                arrows = arrows,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { index = 0 }) { Icon(Icons.Filled.FirstPage, "Start") }
                IconButton(onClick = { index = (i - 1).coerceAtLeast(0) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous move") }
                IconButton(onClick = { index = (i + 1).coerceAtMost(lastIndex) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next move") }
                IconButton(onClick = { index = lastIndex }) { Icon(Icons.Filled.LastPage, "End") }
            }
            MoveList(st.sans, Modifier.fillMaxWidth().padding(horizontal = 12.dp), current = if (i > 0) i - 1 else null) { index = it + 1 }

            if (focused != null) {
                KeyMomentCard(focused, expanded = true, onClick = {})
            } else if (i > 0) {
                rowByPly[i - 1]?.takeIf { it.isUser }?.let { CurrentMoveLine(it) }
            }

            val evals = game.evals
            if (evals.size > 1) {
                SectionTitle("Evaluation")
                EvalGraph(evals, current = i, userColor = game.color, onSelect = { index = it; focusPly = -1 })
            }

            val key = keyMoments(st.rows)
            if (key.isNotEmpty()) {
                SectionTitle("Key moments")
                key.forEach { r ->
                    KeyMomentCard(r, expanded = false, onClick = {
                        index = r.ply
                        focusPly = r.ply
                        scope.launch { scroll.animateScrollTo(0) }
                    })
                }
            } else if (game.analysisState == AnalysisState.DONE) {
                Text(
                    "No mistakes found. Well played!",
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (game.analysisState == AnalysisState.FAILED) {
                TextButton(onClick = { vm.reanalyse(context) }, modifier = Modifier.padding(8.dp)) { Text("Try analysis again") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this game?") },
            text = { Text("It will be removed from your history and from coach statistics. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Mistakes and blunders; if a game has none, its inaccuracies. */
fun keyMoments(rows: List<MoveAnalysisEntity>): List<MoveAnalysisEntity> {
    val user = rows.filter { it.isUser }
    val serious = user.filter { it.classification == MoveClass.MISTAKE.name || it.classification == MoveClass.BLUNDER.name }
    return (serious.ifEmpty { user.filter { it.classification == MoveClass.INACCURACY.name } }).sortedBy { it.ply }
}

@Composable
private fun Header(st: ReviewState) {
    val game = st.game ?: return
    val outcome = when (game.outcome) {
        Outcome.WIN -> "You won"
        Outcome.LOSS -> "You lost"
        Outcome.DRAW -> "Draw"
        null -> "Unfinished"
    }
    val reason = game.endReason?.let { runCatching { com.improvechess.chess.EndReason.valueOf(it).label }.getOrNull() }
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(outcome, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(reason, com.improvechess.engine.BotLevels.name(game.botLevel), if (game.color == Side.WHITE) "as White" else "as Black").joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                game.accuracy?.let {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${it.roundToInt()}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("accuracy", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            when (game.analysisState) {
                AnalysisState.PENDING, AnalysisState.RUNNING, AnalysisState.NONE -> {
                    Spacer(Modifier.height(12.dp))
                    Text("Analysing your moves…", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                AnalysisState.FAILED -> {
                    Spacer(Modifier.height(8.dp))
                    Text("Analysis failed.", color = MaterialTheme.colorScheme.error)
                }
                AnalysisState.DONE -> st.summary?.let { s ->
                    Spacer(Modifier.height(12.dp))
                    Text(s.headline, style = MaterialTheme.typography.titleSmall)
                    s.paragraphs.forEach {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
}

private fun moveLabel(r: MoveAnalysisEntity): String {
    val n = r.fenBefore.split(' ').getOrNull(5) ?: "?"
    val dots = if (r.fenBefore.split(' ').getOrNull(1) == "w") "." else "…"
    return "$n$dots ${r.san}"
}

private fun evalText(cp: Int): String = when {
    Score.isMateCp(cp) -> if (cp > 0) "mate for you" else "mate against you"
    else -> "%+.1f".format(java.util.Locale.ROOT, cp / 100.0)
}

@Composable
private fun CurrentMoveLine(r: MoveAnalysisEntity) {
    val cls = runCatching { MoveClass.valueOf(r.classification) }.getOrNull()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(moveClassColor(r.classification), CircleShape))
        Spacer(Modifier.width(8.dp))
        Text("${moveLabel(r)} · ${cls?.label ?: ""}", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(evalText(r.evalAfter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun KeyMomentCard(r: MoveAnalysisEntity, expanded: Boolean, onClick: () -> Unit) {
    val cls = runCatching { MoveClass.valueOf(r.classification) }.getOrNull()
    val tags = r.tagList.mapNotNull { runCatching { Weakness.valueOf(it) }.getOrNull() }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(moveClassColor(r.classification), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(moveLabel(r), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(cls?.label ?: "", color = moveClassColor(r.classification), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text("−${r.winPctLoss.roundToInt()}% win", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append("You played ").append(r.san)
                    if (r.bestMoveSan != null && r.bestMoveUci != r.uci) append(" · better was ").append(r.bestMoveSan)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { AssistChip(onClick = onClick, label = { Text(it.title) }) }
                }
            }
            if (expanded) {
                tags.firstOrNull()?.let {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Skill: ${it.skill}", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(it.study, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Red arrow: your move. Green arrow: the engine's choice. Think ${r.thinkMs / 1000}s.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Evaluation after each ply from the user's side: above the line is good for you. */
@Composable
fun EvalGraph(evals: List<Int>, current: Int, userColor: Side, onSelect: (Int) -> Unit) {
    val line = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val axis = MaterialTheme.colorScheme.outline
    val cursor = MaterialTheme.colorScheme.tertiary
    Canvas(
        Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp)
            .pointerInput(evals.size) {
                detectTapGestures { o ->
                    val idx = (o.x / size.width * (evals.size - 1)).roundToInt().coerceIn(0, evals.size - 1)
                    onSelect(idx)
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val n = evals.size
        fun x(k: Int) = if (n <= 1) 0f else k * w / (n - 1)
        fun y(cp: Int): Float {
            val v = (cp * userColor.sign).coerceIn(-800, 800)
            // Squash like a win-probability curve so small edges stay visible.
            val p = (2 / (1 + kotlin.math.exp(-0.004 * v)) - 1).toFloat()
            return h / 2 - p * h / 2
        }
        drawLine(axis, Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1f)
        val path = Path().apply {
            moveTo(0f, h / 2)
            evals.forEachIndexed { k, e -> lineTo(x(k), y(e)) }
            lineTo(x(n - 1), h / 2)
            close()
        }
        drawPath(path, fill)
        val stroke = Path().apply {
            evals.forEachIndexed { k, e -> if (k == 0) moveTo(x(k), y(e)) else lineTo(x(k), y(e)) }
        }
        drawPath(stroke, line, style = Stroke(width = 3f))
        val cx = x(current.coerceIn(0, n - 1))
        drawLine(cursor, Offset(cx, 0f), Offset(cx, h), strokeWidth = 2f)
        drawCircle(cursor, radius = 6f, center = Offset(cx, y(evals[current.coerceIn(0, n - 1)])))
        drawRect(Color.Transparent)
    }
}
