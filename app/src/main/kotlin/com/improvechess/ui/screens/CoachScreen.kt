package com.improvechess.ui.screens

import com.improvechess.ui.theme.LocalLook
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import com.improvechess.ui.theme.Accent
import com.improvechess.ui.LiveBar
import com.improvechess.ui.TileTopBar
import com.improvechess.ui.TileColumn
import com.improvechess.ui.Tile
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.analysis.AnalysisProgress
import com.improvechess.analysis.CoachReport
import com.improvechess.analysis.DataNeeds
import com.improvechess.engine.AdaptiveTuner
import com.improvechess.analysis.Phase
import com.improvechess.analysis.Trend
import com.improvechess.analysis.Wdl
import com.improvechess.analysis.WeaknessStat
import com.improvechess.chess.Color
import kotlin.math.roundToInt

@Composable
fun CoachScreen(
    onBack: () -> Unit,
    onOpenExample: (gameId: Long, ply: Int) -> Unit,
    onPlayLevel: (Int) -> Unit,
    vm: CoachViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val st by vm.state.collectAsStateWithLifecycle()
    val running by vm.progress.collectAsStateWithLifecycle()
    Scaffold(topBar = { TileTopBar(stringResource(R.string.coach_title), onBack) }) { padding ->
        val report = st.report ?: return@Scaffold
        TileColumn(padding) {
            st.summary?.let { s ->
                Tile(Modifier.appear(), inverted = true) {
                    Column(Modifier.animateContentSize().fillMaxWidth()) {
                        Text(s.headline.text(), style = MaterialTheme.typography.titleLarge)
                        s.paragraphs.forEach { Spacer(Modifier.height(6.dp)); Text(it.text(), style = MaterialTheme.typography.bodyMedium) }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (report.gamesAnalyzed == report.gamesPlayed) {
                                pluralStringResource(R.plurals.coach_games_analysed, report.gamesPlayed, report.gamesPlayed)
                            } else {
                                stringResource(R.string.coach_x_of_y_analysed, report.gamesAnalyzed, report.gamesPlayed)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Games still being analysed: overall progress across all of them.
                        if (st.pending.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            LiveBar(AnalysisProgress.overall(report.gamesPlayed, st.pending, running))
                        }
                    }
                }
            }
            DataMeter(report.movesCounted, report.gamesAnalyzed)
            if (report.gamesAnalyzed == 0) return@TileColumn

            report.levelAdvice?.let { a ->
                Section(stringResource(R.string.coach_bot_level)) {
                    Text(a.reason.text(), style = MaterialTheme.typography.bodyMedium)
                    if (a.change != 0) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onPlayLevel(a.suggestedLevel) }, modifier = Modifier.pressScale()) { Text(stringResource(R.string.coach_play_at_level, a.suggestedLevel)) }
                    }
                }
            }

            Text(stringResource(R.string.coach_learn_next), style = MaterialTheme.typography.titleLarge, modifier = Modifier.appear(2).padding(start = 6.dp, top = 10.dp))
            if (report.topWeaknesses.isEmpty()) {
                Text(stringResource(R.string.coach_no_weaknesses), Modifier.padding(horizontal = 6.dp))
            }
            report.topWeaknesses.forEachIndexed { i, w -> WeaknessCard(i + 1, w, onOpenExample) }

            if (report.phaseAccuracy.isNotEmpty()) Section(stringResource(R.string.coach_phase_accuracy)) { PhaseBars(report) }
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
                val games = report.trend.size
                val missing = DataNeeds.left(games, DataNeeds.TREND_GAMES)
                Text(
                    when (report.trendDirection) {
                        Trend.IMPROVING -> stringResource(R.string.coach_trend_up)
                        Trend.DECLINING -> stringResource(R.string.coach_trend_down)
                        Trend.STEADY -> stringResource(R.string.coach_trend_steady)
                        Trend.NOT_ENOUGH_DATA -> pluralStringResource(R.plurals.coach_trend_games_left, missing, missing, games, DataNeeds.TREND_GAMES)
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
        }
    }
}

/** How much of the play that dependable advice needs is there, and exactly how much is missing. Gone once it is complete. */
@Composable
internal fun DataMeter(moves: Int, games: Int) {
    val left = DataNeeds.left(moves, DataNeeds.PROFILE_MOVES)
    if (left == 0) return
    val ink = MaterialTheme.colorScheme.onSurface
    val track = MaterialTheme.colorScheme.outlineVariant
    Tile(Modifier.appear(1)) {
        val more = DataNeeds.moreMoves(left).text()
        val about = DataNeeds.gamesFor(left, moves, games)
        Text(
            if (about == null) stringResource(R.string.data_left, more)
            else pluralStringResource(R.plurals.data_left_games, about, more, about),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().drawIn().height(8.dp).clip(RoundedCornerShape(4.dp))) {
            drawRect(track)
            drawRect(ink, size = size.copy(width = size.width * moves / DataNeeds.PROFILE_MOVES))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.data_have, moves, DataNeeds.PROFILE_MOVES),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Tile(Modifier.appear(2)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun WeaknessCard(rank: Int, w: WeaknessStat, onOpenExample: (Long, Int) -> Unit) {
    Tile(Modifier.appear(rank + 2)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$rank", style = MaterialTheme.typography.displayMedium)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.coach_learn, stringResource(w.weakness.skill)), style = MaterialTheme.typography.titleMedium)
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
    val ink = LocalLook.current.quality?.good ?: MaterialTheme.colorScheme.onSurface
    val track = MaterialTheme.colorScheme.outlineVariant
    Phase.entries.forEach { p ->
        val acc = report.phaseAccuracy[p] ?: 0.0
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Labels.of(p)), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
            if (!report.phaseIsReliable(p)) {
                val left = DataNeeds.moreMoves(DataNeeds.left(report.phaseMoves[p] ?: 0, DataNeeds.PHASE_MOVES))
                Text(
                    stringResource(R.string.coach_phase_needs, left.text()),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Row
            }
            Box(
                Modifier.weight(1f).drawIn().height(14.dp).clip(RoundedCornerShape(7.dp)),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(track)
                    drawRect(ink, size = size.copy(width = size.width * (acc / 100).toFloat()))
                }
            }
            Text(stringResource(R.string.percent, acc.roundToInt()), Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Wins in ink (or green), draws in grey, losses in the lightest grey (or red), in the order of the numbers beside them. */
@Composable
private fun WdlRow(label: String, wdl: Wdl) {
    val c = MaterialTheme.colorScheme
    val quality = LocalLook.current.quality
    val win = quality?.best ?: c.onSurface
    val loss = quality?.blunder ?: c.outlineVariant
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(80.dp), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.weight(1f).drawIn().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (wdl.total == 0) {
                Canvas(Modifier.fillMaxSize()) { drawRect(c.outlineVariant) }
            } else {
                if (wdl.wins > 0) Canvas(Modifier.weight(wdl.wins.toFloat()).fillMaxHeight()) { drawRect(win) }
                if (wdl.draws > 0) Canvas(Modifier.weight(wdl.draws.toFloat()).fillMaxHeight()) { drawRect(c.outline) }
                if (wdl.losses > 0) Canvas(Modifier.weight(wdl.losses.toFloat()).fillMaxHeight()) { drawRect(loss) }
            }
        }
        Text(stringResource(R.string.wdl, wdl.wins, wdl.draws, wdl.losses), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TrendChart(values: List<Double>) {
    val line = MaterialTheme.colorScheme.onSurface
    val avg = MaterialTheme.colorScheme.outline
    val accent = Accent
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().drawIn(900).padding(end = 8.dp).height(120.dp)) {
        val w = size.width
        val h = size.height
        fun x(i: Int) = if (values.size <= 1) 0f else i * w / (values.size - 1)
        fun y(v: Double) = (h - (v / 100.0 * h)).toFloat()
        listOf(50.0, 75.0, 100.0).forEach { drawLine(grid, Offset(0f, y(it)), Offset(w, y(it)), strokeWidth = 1.dp.toPx()) }
        val p = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
        // 5-game moving average
        if (values.size >= 5) {
            val ma = Path()
            for (i in 4 until values.size) {
                val m = values.subList(i - 4, i + 1).average()
                if (i == 4) ma.moveTo(x(i), y(m)) else ma.lineTo(x(i), y(m))
            }
            drawPath(ma, avg, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
        }
        drawPath(p, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        // The latest game.
        val last = Offset(x(values.lastIndex), y(values.last()))
        drawCircle(accent, 11.dp.toPx(), last, alpha = 0.22f)
        drawCircle(accent, 5.dp.toPx(), last)
    }
}


private fun adaptiveSummary(a: com.improvechess.analysis.AdaptiveStats): List<Msg> = buildList {
    add(Msg.of(R.string.coach_adaptive_score, kotlin.math.round(a.userScore * 100).toInt()))
    if (a.userAccuracy != null && a.botAccuracy != null) {
        add(Msg.of(R.string.coach_adaptive_accuracy, kotlin.math.round(a.userAccuracy).toInt(), kotlin.math.round(a.botAccuracy).toInt()))
    }
    val left = DataNeeds.left(a.results.total, AdaptiveTuner.MIN_GAMES)
    add(
        when {
            left > 0 -> Msg.plural(R.plurals.coach_adaptive_games_left, left, left)
            a.scale > 1.0 -> Msg.of(R.string.coach_adaptive_weaker, kotlin.math.round((a.scale - 1) * 100).toInt())
            a.scale < 1.0 -> Msg.of(R.string.coach_adaptive_stronger, kotlin.math.round((1 - a.scale) * 100).toInt())
            else -> Msg.of(R.string.coach_adaptive_even)
        }
    )
}
