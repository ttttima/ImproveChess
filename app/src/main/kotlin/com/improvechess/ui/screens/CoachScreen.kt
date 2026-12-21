package com.improvechess.ui.screens

import com.improvechess.ui.pressScale
import com.improvechess.ui.drawIn
import com.improvechess.ui.appear
import androidx.compose.animation.animateContentSize
import com.improvechess.text.text
import com.improvechess.text.Msg
import com.improvechess.text.Labels
import com.improvechess.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.improvechess.analysis.AnalysisProgress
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
    val running by vm.progress.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.coach_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        val report = st.report ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            st.summary?.let { s ->
                Card(Modifier.appear(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.animateContentSize().padding(16.dp).fillMaxWidth()) {
                        Text(s.headline.text(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        s.paragraphs.forEach { Spacer(Modifier.height(6.dp)); Text(it.text(), style = MaterialTheme.typography.bodyMedium) }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (report.gamesAnalyzed == report.gamesPlayed) {
                                pluralStringResource(R.plurals.coach_games_analysed, report.gamesPlayed, report.gamesPlayed)
                            } else {
                                stringResource(R.string.coach_x_of_y_analysed, report.gamesAnalyzed, report.gamesPlayed)
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                        // Games still being analysed: overall progress across all of them.
                        if (st.pending.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            AnalysisBar(AnalysisProgress.overall(report.gamesPlayed, st.pending, running), Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (report.gamesAnalyzed == 0) return@Column

            report.levelAdvice?.let { a ->
                Section(stringResource(R.string.coach_bot_level)) {
                    Text(a.reason.text(), style = MaterialTheme.typography.bodyMedium)
                    if (a.change != 0) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onPlayLevel(a.suggestedLevel) }, modifier = Modifier.pressScale()) { Text(stringResource(R.string.coach_play_at_level, a.suggestedLevel)) }
                    }
                }
            }

            Text(stringResource(R.string.coach_learn_next), style = MaterialTheme.typography.titleLarge, modifier = Modifier.appear(2).padding(top = 8.dp))
            if (report.topWeaknesses.isEmpty()) {
                Text(stringResource(R.string.coach_no_weaknesses))
            }
            report.topWeaknesses.forEachIndexed { i, w -> WeaknessCard(i + 1, w, onOpenExample) }

            if (report.phaseAccuracy.values.any { it != null }) Section(stringResource(R.string.coach_phase_accuracy)) { PhaseBars(report) }
            Section(stringResource(R.string.coach_by_colour)) {
                listOf(Color.WHITE, Color.BLACK).forEach { c ->
                    val wdl = report.resultsByColor[c] ?: Wdl()
                    if (wdl.total > 0) WdlRow(if (c == Color.WHITE) stringResource(R.string.white) else stringResource(R.string.black), wdl)
                }
            }
            report.adaptive?.let { a ->
                Section(stringResource(R.string.coach_adaptive)) {
                    WdlRow(pluralStringResource(R.plurals.games_count, a.games, a.games), a.results)
                    Spacer(Modifier.height(6.dp))
                    Text(adaptiveSummary(a).map { it.text() }.joinToString(" "), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Section(stringResource(R.string.coach_by_level)) {
                report.resultsByLevel.filter { it.value.total > 0 }.forEach { (lvl, wdl) -> WdlRow(Labels.botNameCap(lvl).text(), wdl) }
            }
            Section(stringResource(R.string.coach_trend)) {
                if (report.trend.size >= 2) TrendChart(report.trend.map { it.accuracy })
                Spacer(Modifier.height(6.dp))
                Text(
                    when (report.trendDirection) {
                        Trend.IMPROVING -> stringResource(R.string.coach_trend_up)
                        Trend.DECLINING -> stringResource(R.string.coach_trend_down)
                        Trend.STEADY -> stringResource(R.string.coach_trend_steady)
                        Trend.NOT_ENOUGH_DATA -> stringResource(R.string.coach_trend_none)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (report.allWeaknesses.size > 3) {
                Section(stringResource(R.string.coach_all_patterns)) {
                    report.allWeaknesses.drop(3).forEach {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(stringResource(it.weakness.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(R.string.coach_times, it.occurrences), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Card(Modifier.appear(2), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun WeaknessCard(rank: Int, w: WeaknessStat, onOpenExample: (Long, Int) -> Unit) {
    Card(Modifier.appear(rank + 2), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$rank", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.coach_learn, stringResource(w.weakness.skill)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        pluralStringResource(
                            R.plurals.coach_cost, w.gamesAffected,
                            w.gamesAffected, stringResource(w.weakness.title), w.totalCost / 100.0, w.occurrences,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.coach_what_to_study), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(w.weakness.study), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.coach_practice), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(w.weakness.practice), style = MaterialTheme.typography.bodyMedium)
            w.examples.firstOrNull()?.let { (gameId, ply) ->
                TextButton(onClick = { onOpenExample(gameId, ply) }) { Text(stringResource(R.string.coach_see_example)) }
            }
        }
    }
}

@Composable
private fun PhaseBars(report: CoachReport) {
    Phase.entries.forEach { p ->
        val acc = report.phaseAccuracy[p] ?: return@forEach
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Labels.of(p)), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
            Box(
                Modifier.weight(1f).drawIn().height(14.dp).clip(RoundedCornerShape(7.dp)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(QualityColors.Good.copy(alpha = 0.15f))
                    drawRect(QualityColors.Good, size = size.copy(width = size.width * (acc / 100).toFloat()))
                }
            }
            Text(stringResource(R.string.percent, acc.roundToInt()), Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun WdlRow(label: String, wdl: Wdl) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.weight(1f).drawIn().height(14.dp).clip(RoundedCornerShape(7.dp))) {
            if (wdl.total == 0) {
                Canvas(Modifier.fillMaxSize()) { drawRect(QualityColors.Good.copy(alpha = 0.15f)) }
            } else {
                if (wdl.wins > 0) Canvas(Modifier.weight(wdl.wins.toFloat()).fillMaxHeight()) { drawRect(QualityColors.Best) }
                if (wdl.draws > 0) Canvas(Modifier.weight(wdl.draws.toFloat()).fillMaxHeight()) { drawRect(androidx.compose.ui.graphics.Color.Gray) }
                if (wdl.losses > 0) Canvas(Modifier.weight(wdl.losses.toFloat()).fillMaxHeight()) { drawRect(QualityColors.Blunder) }
            }
        }
        Text(stringResource(R.string.wdl, wdl.wins, wdl.draws, wdl.losses), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TrendChart(values: List<Double>) {
    val line = MaterialTheme.colorScheme.primary
    val avg = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().drawIn(900).height(120.dp)) {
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


private fun adaptiveSummary(a: com.improvechess.analysis.AdaptiveStats): List<Msg> = buildList {
    add(Msg.of(R.string.coach_adaptive_score, kotlin.math.round(a.userScore * 100).toInt()))
    if (a.userAccuracy != null && a.botAccuracy != null) {
        add(Msg.of(R.string.coach_adaptive_accuracy, kotlin.math.round(a.userAccuracy).toInt(), kotlin.math.round(a.botAccuracy).toInt()))
    }
    add(
        when {
            a.scale > 1.0 -> Msg.of(R.string.coach_adaptive_weaker, kotlin.math.round((a.scale - 1) * 100).toInt())
            a.scale < 1.0 -> Msg.of(R.string.coach_adaptive_stronger, kotlin.math.round((1 - a.scale) * 100).toInt())
            else -> Msg.of(R.string.coach_adaptive_even)
        }
    )
}
