package com.improvechess.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.analysis.CoachReport
import com.improvechess.analysis.Phase
import com.improvechess.analysis.Trend
import com.improvechess.analysis.Wdl
import com.improvechess.analysis.WeaknessStat
import com.improvechess.chess.Color
import com.improvechess.ui.theme.QualityColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachScreen(
    onBack: () -> Unit,
    onOpenExample: (gameId: Long, ply: Int) -> Unit,
    onPlayLevel: (Int) -> Unit,
    vm: CoachViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val st by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Coach") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        val report = st.report ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            st.summary?.let { s ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp).fillMaxWidth()) {
                        Text(s.headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        s.paragraphs.forEach { Spacer(Modifier.height(6.dp)); Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (report.gamesAnalyzed == report.gamesPlayed) {
                                "${report.gamesPlayed} game${if (report.gamesPlayed == 1) "" else "s"} analysed"
                            } else {
                                "${report.gamesAnalyzed} of ${report.gamesPlayed} games analysed"
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (report.gamesAnalyzed == 0) return@Column

            report.levelAdvice?.let { a ->
                Section("Bot level") {
                    Text(a.reason, style = MaterialTheme.typography.bodyMedium)
                    if (a.change != 0) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onPlayLevel(a.suggestedLevel) }) { Text("Play at level ${a.suggestedLevel}") }
                    }
                }
            }

            Text("What to learn next", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
            if (report.topWeaknesses.isEmpty()) {
                Text("No recurring weaknesses yet. Keep playing; patterns show up after a few games.")
            }
            report.topWeaknesses.forEachIndexed { i, w -> WeaknessCard(i + 1, w, onOpenExample) }

            if (report.phaseAccuracy.values.any { it != null }) Section("Accuracy by phase") { PhaseBars(report) }
            Section("Results by colour") {
                listOf(Color.WHITE, Color.BLACK).forEach { c ->
                    val wdl = report.resultsByColor[c] ?: Wdl()
                    if (wdl.total > 0) WdlRow(if (c == Color.WHITE) "White" else "Black", wdl)
                }
            }
            report.adaptive?.let { a ->
                Section("Adaptive bot") {
                    WdlRow("${a.games} game${if (a.games == 1) "" else "s"}", a.results)
                    Spacer(Modifier.height(6.dp))
                    Text(adaptiveSummary(a), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Section("Results by bot level") {
                report.resultsByLevel.filter { it.value.total > 0 }.forEach { (lvl, wdl) -> WdlRow(com.improvechess.engine.BotLevels.name(lvl).replaceFirstChar { it.uppercase() }, wdl) }
            }
            Section("Accuracy trend") {
                if (report.trend.size >= 2) TrendChart(report.trend.map { it.accuracy })
                Spacer(Modifier.height(6.dp))
                Text(
                    when (report.trendDirection) {
                        Trend.IMPROVING -> "Improving: your last 5 games are more accurate than the 5 before."
                        Trend.DECLINING -> "Dipping: your last 5 games are less accurate than the 5 before."
                        Trend.STEADY -> "Steady over your last 10 games."
                        Trend.NOT_ENOUGH_DATA -> "Play at least 6 games to see a trend."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (report.allWeaknesses.size > 3) {
                Section("All patterns") {
                    report.allWeaknesses.drop(3).forEach {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(it.weakness.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("${it.occurrences}×", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun WeaknessCard(rank: Int, w: WeaknessStat, onOpenExample: (Long, Int) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$rank", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Learn: ${w.weakness.skill}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${w.weakness.title} cost you about ${"%.1f".format(java.util.Locale.ROOT, w.totalCost / 100.0)} pawns " +
                            "in ${w.gamesAffected} game${if (w.gamesAffected == 1) "" else "s"} (${w.occurrences}×)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("What to study", style = MaterialTheme.typography.labelLarge)
            Text(w.weakness.study, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text("Practice", style = MaterialTheme.typography.labelLarge)
            Text(w.weakness.practice, style = MaterialTheme.typography.bodyMedium)
            w.examples.firstOrNull()?.let { (gameId, ply) ->
                TextButton(onClick = { onOpenExample(gameId, ply) }) { Text("See an example from your games") }
            }
        }
    }
}

@Composable
private fun PhaseBars(report: CoachReport) {
    Phase.entries.forEach { p ->
        val acc = report.phaseAccuracy[p] ?: return@forEach
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(p.label, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
            Box(
                Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(QualityColors.Good.copy(alpha = 0.15f))
                    drawRect(QualityColors.Good, size = size.copy(width = size.width * (acc / 100).toFloat()))
                }
            }
            Text("${acc.roundToInt()}%", Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WdlRow(label: String, wdl: Wdl) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp))) {
            if (wdl.total == 0) {
                Canvas(Modifier.fillMaxSize()) { drawRect(QualityColors.Good.copy(alpha = 0.15f)) }
            } else {
                if (wdl.wins > 0) Canvas(Modifier.weight(wdl.wins.toFloat()).fillMaxHeight()) { drawRect(QualityColors.Best) }
                if (wdl.draws > 0) Canvas(Modifier.weight(wdl.draws.toFloat()).fillMaxHeight()) { drawRect(androidx.compose.ui.graphics.Color.Gray) }
                if (wdl.losses > 0) Canvas(Modifier.weight(wdl.losses.toFloat()).fillMaxHeight()) { drawRect(QualityColors.Blunder) }
            }
        }
        Text("${wdl.wins}W ${wdl.draws}D ${wdl.losses}L", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TrendChart(values: List<Double>) {
    val line = MaterialTheme.colorScheme.primary
    val avg = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width
        val h = size.height
        fun x(i: Int) = if (values.size <= 1) 0f else i * w / (values.size - 1)
        fun y(v: Double) = (h - (v / 100.0 * h)).toFloat()
        listOf(50.0, 75.0, 100.0).forEach { drawLine(grid, Offset(0f, y(it)), Offset(w, y(it)), strokeWidth = 1f) }
        val p = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
        drawPath(p, line, style = Stroke(width = 3f))
        values.forEachIndexed { i, v -> drawCircle(line, 4f, Offset(x(i), y(v))) }
        // 5-game moving average
        if (values.size >= 5) {
            val ma = Path()
            for (i in 4 until values.size) {
                val m = values.subList(i - 4, i + 1).average()
                if (i == 4) ma.moveTo(x(i), y(m)) else ma.lineTo(x(i), y(m))
            }
            drawPath(ma, avg, style = Stroke(width = 2f))
        }
    }
}


private fun adaptiveSummary(a: com.improvechess.analysis.AdaptiveStats): String = buildString {
    val pct = kotlin.math.round(a.userScore * 100).toInt()
    append("You scored $pct%. ")
    if (a.userAccuracy != null && a.botAccuracy != null) {
        val you = kotlin.math.round(a.userAccuracy).toInt()
        val bot = kotlin.math.round(a.botAccuracy).toInt()
        append("Accuracy: you $you%, bot $bot%. ")
    }
    append(
        when {
            a.scale > 1.0 -> "You have been losing more than half, so the bot now makes its mistakes about ${kotlin.math.round((a.scale - 1) * 100).toInt()}% bigger."
            a.scale < 1.0 -> "You have been winning most games, so the bot now plays about ${kotlin.math.round((1 - a.scale) * 100).toInt()}% more precisely than your profile."
            else -> "Results are even, so the bot copies your move quality as it is."
        }
    )
}
