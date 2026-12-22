package com.improvechess.ui.screens

import com.improvechess.ui.theme.LocalLook
import com.improvechess.data.ThemeStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.BuildConfig
import com.improvechess.R
import com.improvechess.chess.Color
import com.improvechess.data.AnalysisState
import com.improvechess.data.ColorChoice
import com.improvechess.data.GameEntity
import com.improvechess.data.Outcome
import com.improvechess.data.ThemeMode
import com.improvechess.engine.AdaptiveProfile
import com.improvechess.engine.BotLevels
import com.improvechess.engine.NetworkState
import com.improvechess.text.AppLanguage
import com.improvechess.text.Labels
import com.improvechess.text.Msg
import com.improvechess.analysis.DataNeeds
import com.improvechess.text.text
import com.improvechess.ui.GoArrow
import com.improvechess.ui.LiveBar
import com.improvechess.ui.MainButton
import com.improvechess.ui.Motion
import com.improvechess.ui.PillPicker
import com.improvechess.ui.RoundButton
import com.improvechess.ui.ScreenEdge
import com.improvechess.ui.Tile
import com.improvechess.ui.TileColumn
import com.improvechess.ui.TileGap
import com.improvechess.ui.TileTopBar
import com.improvechess.ui.appear
import com.improvechess.ui.board.ChessBoard
import java.text.DateFormat
import java.util.Date

/** Shown until Stockfish's network has been downloaded (once, on a fresh install). */
@Composable
private fun EngineDownloadCard(state: NetworkState, onRetry: () -> Unit) {
    AnimatedVisibility(state !is NetworkState.Ready, enter = fadeIn(), exit = fadeOut() + shrinkVertically()) {
        Tile(Modifier.animateContentSize()) {
            Text(stringResource(R.string.net_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            when (state) {
                is NetworkState.Failed -> {
                    Text(state.message.text(), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRetry) { Text(stringResource(R.string.net_retry)) }
                }
                else -> {
                    Text(stringResource(R.string.net_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                    val p = (state as? NetworkState.Downloading)?.progress
                    LiveBar(p)
                    if (p != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.net_progress, (p * 100).toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    onContinue: (Long) -> Unit,
    onNewGame: () -> Unit,
    onHistory: () -> Unit,
    onCoach: () -> Unit,
    onAutolearn: () -> Unit,
    onSettings: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val home by vm.unfinished.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val puzzles by vm.puzzlesDue.collectAsStateWithLifecycle()
    val advice by vm.levelAdvice.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val engineReady = network is NetworkState.Ready
    Scaffold { padding ->
        TileColumn(padding) { screen ->
            Row(Modifier.appear().padding(start = 6.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ImproveChess", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(R.string.home_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RoundButton(Icons.Filled.Settings, stringResource(R.string.home_settings), onSettings)
            }
            EngineDownloadCard(network, vm::retryNetwork)
            // Wait for the database before drawing the play tile, so the tiles never jump.
            val loaded = home as? HomeGame.Loaded
            if (loaded != null) {
                HomeTiles(loaded, stats, puzzles, engineReady, screen, onContinue, onNewGame, onHistory, onCoach, onAutolearn)
            }
            UpdateCard(update, showIdle = false)
            advice?.takeIf { it.change != 0 }?.let { a ->
                Tile(Modifier.appear(5)) {
                    Text(
                        if (a.change > 0) stringResource(R.string.home_ready_for_level, a.suggestedLevel) else stringResource(R.string.home_try_level, a.suggestedLevel),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(a.reason.text(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HomeTiles(
    home: HomeGame.Loaded, stats: HomeStats, puzzles: Int, engineReady: Boolean, screen: Dp,
    onContinue: (Long) -> Unit, onNewGame: () -> Unit, onHistory: () -> Unit, onCoach: () -> Unit, onAutolearn: () -> Unit,
) {
    val unfinished = home.game
    val big = (screen * 0.36f).coerceIn(200.dp, 300.dp)
    val small = (screen * 0.19f).coerceIn(122.dp, 160.dp)
    PlayTile(
        home, engineReady, big,
        onClick = { if (unfinished != null) onContinue(unfinished.id) else onNewGame() },
        modifier = Modifier.appear(1),
    )
    val history: @Composable (Modifier) -> Unit = { m ->
        HomeTile(
            Icons.Filled.History, stringResource(R.string.home_history),
            if (stats.games > 0) pluralStringResource(R.plurals.games_count, stats.games, stats.games) else null,
            small, onHistory, m,
        ) { OutcomeDots(stats.lastOutcomes) }
    }
    val coach: @Composable (Modifier) -> Unit = { m ->
        HomeTile(
            Icons.Filled.School, stringResource(R.string.home_coach),
            stats.accuracies.takeIf { it.isNotEmpty() }?.let {
                stringResource(R.string.history_accuracy, kotlin.math.round(it.average()).toInt())
            },
            small, onCoach, m,
        ) { Sparkline(stats.accuracies, Modifier.width(76.dp).height(32.dp)) }
    }
    val autolearn: @Composable (Modifier) -> Unit = { m ->
        HomeTile(
            Icons.Filled.Extension, stringResource(R.string.learn_title),
            if (puzzles > 0) pluralStringResource(R.plurals.learn_ready, puzzles, puzzles) else null,
            small, onAutolearn, m,
        )
    }
    if (unfinished != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            HomeTile(Icons.Filled.Add, stringResource(R.string.new_game), null, small, onNewGame, Modifier.weight(1f).appear(2), engineReady)
            history(Modifier.weight(1f).appear(3))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            autolearn(Modifier.weight(1f).appear(4))
            coach(Modifier.weight(1f).appear(5))
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            history(Modifier.weight(1f).appear(2))
            coach(Modifier.weight(1f).appear(3))
        }
        autolearn(Modifier.appear(4))
    }
}

/** The way into a game: the one left unfinished, with its position, or a new one. */
@Composable
private fun PlayTile(home: HomeGame.Loaded, enabled: Boolean, height: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Tile(modifier.height(height), onClick, enabled, inverted = true) {
        val game = home.game
        val picture = (height - 36.dp - 56.dp - 12.dp).coerceAtMost(172.dp)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                if (game != null) {
                    Text(Labels.botNameCap(game.botLevel).text(), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.home_move, game.moves.size / 2 + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (game != null && home.fen != null) {
                Box(
                    Modifier.size(picture).clip(RoundedCornerShape(14.dp))
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(1.dp).clearAndSetSemantics {},
                ) {
                    ChessBoard(home.fen, flipped = game.color == Color.BLACK, coordinates = false)
                }
            } else {
                // The knight in the colour that shows on this tile.
                val onDark = MaterialTheme.colorScheme.surfaceContainer.luminance() < 0.5f
                Image(painterResource(if (onDark) R.drawable.piece_wn else R.drawable.piece_bn), null, Modifier.size(picture))
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(if (game != null) R.string.home_continue else R.string.new_game),
                Modifier.weight(1f).padding(end = 12.dp),
                style = MaterialTheme.typography.headlineMedium,
            )
            GoArrow(enabled = enabled)
        }
    }
}

@Composable
private fun HomeTile(
    icon: ImageVector, title: String, detail: String?, height: Dp, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, corner: @Composable () -> Unit = {},
) {
    Tile(modifier.height(height), onClick, enabled) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, null, Modifier.size(26.dp))
            corner()
        }
        Spacer(Modifier.weight(1f))
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = if (detail == null) 2 else 1, overflow = TextOverflow.Ellipsis)
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The last results, newest last: solid for a win, grey for a draw, a ring for a loss. */
@Composable
private fun OutcomeDots(outcomes: List<Outcome>) {
    val quality = LocalLook.current.quality
    val win = quality?.best ?: MaterialTheme.colorScheme.onSurface
    val loss = quality?.blunder ?: MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.outline
    Row(Modifier.height(26.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        outcomes.forEach { o ->
            Box(
                when (o) {
                    Outcome.WIN -> Modifier.size(11.dp).background(win, CircleShape)
                    Outcome.DRAW -> Modifier.size(11.dp).background(soft, CircleShape)
                    Outcome.LOSS -> Modifier.size(11.dp).border(1.5.dp, loss, CircleShape)
                }
            )
        }
    }
}

@Composable
private fun Sparkline(values: List<Double>, modifier: Modifier = Modifier) {
    if (values.size < 2) return
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val low = values.min()
        val span = (values.max() - low).coerceAtLeast(1.0)
        val r = 3.5.dp.toPx()
        fun at(i: Int) = Offset(
            r + (size.width - 2 * r) * i / (values.size - 1),
            r + (size.height - 2 * r) * (1 - ((values[i] - low) / span).toFloat()),
        )
        val path = Path().apply { values.indices.forEach { i -> at(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
        drawPath(path, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(ink, r, at(values.lastIndex))
    }
}

@Composable
fun NewGameScreen(
    presetLevel: Int?,
    onBack: () -> Unit,
    onStarted: (Long) -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var initialised by rememberSaveable { mutableStateOf(false) }
    var color by rememberSaveable { mutableStateOf(ColorChoice.WHITE) }
    var level by rememberSaveable { mutableIntStateOf(3) }
    var adaptive by rememberSaveable { mutableStateOf(false) }
    var starting by rememberSaveable { mutableStateOf(false) }
    val profile by vm.adaptiveProfile.collectAsStateWithLifecycle()
    LaunchedEffect(settings) {
        if (!initialised) {
            color = settings.lastColor
            val initial = presetLevel ?: settings.lastLevel
            adaptive = presetLevel == null && BotLevels.isAdaptive(initial)
            level = if (BotLevels.isAdaptive(initial)) 3 else initial
            initialised = true
        }
    }
    Scaffold(topBar = { TileTopBar(stringResource(R.string.new_game), onBack) }) { padding ->
        TileColumn(padding) {
            Tile(Modifier.appear()) {
                Text(stringResource(R.string.new_play_as), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                PillPicker(ColorChoice.entries, color, { color = it }) { c ->
                    stringResource(
                        when (c) {
                            ColorChoice.WHITE -> R.string.white
                            ColorChoice.BLACK -> R.string.black
                            ColorChoice.RANDOM -> R.string.random
                        }
                    )
                }
            }
            Tile(Modifier.appear(1), padding = PaddingValues(0.dp)) {
                Row(
                    Modifier.selectable(adaptive, role = Role.Switch) { adaptive = !adaptive }.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(stringResource(R.string.new_adaptive), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.new_adaptive_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = adaptive, onCheckedChange = null)
                }
            }
            Tile(Modifier.appear(2)) {
                AnimatedContent(
                    adaptive,
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(100)))
                            .using(SizeTransform(clip = false) { _, _ -> tween(300, easing = Motion.Arrive) })
                    },
                    label = "adaptive",
                ) { isAdaptive ->
                    if (isAdaptive) {
                        Text(
                            adaptiveDescription(profile).map { it.text() }.joinToString(" "),
                            Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        LevelPicker(level) { level = it }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.new_no_hints),
                Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MainButton(
                stringResource(R.string.new_start),
                onClick = { starting = true; vm.startGame(color, if (adaptive) BotLevels.ADAPTIVE else level, onStarted) },
                enabled = !starting,
            )
        }
    }
}

/** The level as a big number that rolls up for a stronger bot, down for a weaker one. */
@Composable
private fun LevelPicker(level: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.new_bot_level), style = MaterialTheme.typography.titleMedium)
        AnimatedContent(
            level,
            transitionSpec = {
                val up = if (targetState > initialState) 1 else -1
                (slideInVertically(tween(200)) { up * it / 2 } + fadeIn(tween(200)))
                    .togetherWith(slideOutVertically(tween(160)) { -up * it / 2 } + fadeOut(tween(120)))
                    .using(SizeTransform(clip = false))
            },
            label = "level",
        ) { l ->
            Row {
                Text("$l", Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
                Text(
                    Labels.botLabel(l).text(), Modifier.alignByBaseline().padding(start = 10.dp),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Slider(
            value = level.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(BotLevels.MIN, BotLevels.MAX)) },
            valueRange = BotLevels.MIN.toFloat()..BotLevels.MAX.toFloat(),
            steps = BotLevels.MAX - BotLevels.MIN - 1,
        )
        Crossfade(
            when {
                level <= 3 -> R.string.new_level_desc_easy
                level <= 6 -> R.string.new_level_desc_club
                level <= 8 -> R.string.new_level_desc_strong
                else -> R.string.new_level_desc_max
            },
            animationSpec = tween(220),
            label = "levelDescription",
        ) {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun adaptiveDescription(p: AdaptiveProfile?): List<Msg> = when {
    p == null -> listOf(Msg.of(R.string.adaptive_reading))
    p.usesDefault -> listOf(
        Msg.of(
            R.string.adaptive_default, p.losses.size, AdaptiveProfile.MIN_MOVES,
            DataNeeds.moreMoves(DataNeeds.left(p.losses.size, AdaptiveProfile.MIN_MOVES)),
        )
    )
    else -> listOfNotNull(
        Msg.of(R.string.adaptive_profile, p.losses.size, p.averageLoss / 100.0, kotlin.math.round(p.seriousShare * 100).toInt()),
        when {
            p.scale > 1.0 -> Msg.of(R.string.adaptive_weaker_now)
            p.scale < 1.0 -> Msg.of(R.string.adaptive_stronger_now)
            else -> null
        },
    )
}

/** Language choice: follow the phone, or one of the app's languages, each named in itself. */
@Composable
private fun LanguagePicker() {
    val context = LocalContext.current
    val current = remember { AppLanguage.current(context) }
    (listOf("") + AppLanguage.SUPPORTED).forEach { tag ->
        val selected = current == tag || (current !in AppLanguage.SUPPORTED && tag.isEmpty())
        Row(
            Modifier.fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = {
                    if (!selected) context.findActivity()?.let { AppLanguage.set(it, tag) }
                })
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (tag) {
                    "" -> stringResource(R.string.settings_language_system)
                    "en" -> "English"
                    "pl" -> "Polski"
                    "ru" -> "Русский"
                    else -> tag
                },
                Modifier.weight(1f),
            )
            RadioButton(selected = selected, onClick = null)
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    vm: HistoryViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val games by vm.games.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    Scaffold(topBar = { TileTopBar(stringResource(R.string.history_title), onBack) }) { padding ->
        val list = games
        when {
            list == null -> Unit
            list.isEmpty() -> Column(
                Modifier.appear().fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.history_empty_sub), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ScreenEdge, end = ScreenEdge,
                    top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + ScreenEdge,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                    // Only the first screenful arrives one by one; scrolling stays instant.
                    Box(Modifier.animateItem().then(if (i < 10) Modifier.appear(i) else Modifier)) {
                        GameRow(g, progress[g.id], onClick = { onOpen(g.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun GameRow(g: GameEntity, progress: Float?, onClick: () -> Unit) {
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(g.startedAt))
    Tile(onClick = onClick, padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp).animateContentSize()) {
                Text(
                    stringResource(R.string.history_vs, if (g.color == Color.WHITE) stringResource(R.string.white) else stringResource(R.string.black), Labels.botName(g.botLevel).text()),
                    style = MaterialTheme.typography.titleMedium,
                )
                val analysis = when (g.analysisState) {
                    AnalysisState.DONE -> g.accuracy?.let { stringResource(R.string.history_accuracy, kotlin.math.round(it).toInt()) } ?: ""
                    AnalysisState.FAILED -> stringResource(R.string.history_analysis_failed)
                    else -> stringResource(R.string.history_analysing) +
                        (progress?.let { " " + stringResource(R.string.percent, (it * 100).toInt()) } ?: "")
                }
                val moves = g.moves.size / 2 + g.moves.size % 2
                Text(
                    listOf(date, pluralStringResource(R.plurals.moves_count, moves, moves), analysis).filter { it.isNotEmpty() }.joinToString(" · "),
                    maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (g.analysisState != AnalysisState.DONE && g.analysisState != AnalysisState.FAILED) {
                    LiveBar(progress, Modifier.padding(top = 8.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutcomeChip(g.outcome)
                g.endReason?.let {
                    Text(
                        runCatching { com.improvechess.chess.EndReason.valueOf(it) }.getOrNull()?.let { r -> stringResource(Labels.of(r)) } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Solid for a win, grey for a draw, an outline for a loss. */
@Composable
private fun OutcomeChip(outcome: Outcome?) {
    val c = MaterialTheme.colorScheme
    val quality = LocalLook.current.quality
    val win = quality?.best ?: c.primary
    val loss = quality?.blunder ?: c.onSurface
    val (look, on) = when (outcome) {
        Outcome.WIN -> Modifier.background(win, CircleShape) to if (quality == null) c.onPrimary else c.surfaceContainer
        Outcome.LOSS -> Modifier.border(1.5.dp, loss, CircleShape) to loss
        else -> Modifier.background(c.outlineVariant, CircleShape) to c.onSurface
    }
    Text(
        when (outcome) {
            Outcome.WIN -> stringResource(R.string.history_won)
            Outcome.LOSS -> stringResource(R.string.history_lost)
            Outcome.DRAW -> stringResource(R.string.history_draw)
            null -> "—"
        },
        look.padding(horizontal = 12.dp, vertical = 5.dp),
        color = on,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onAbout: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resolver = context.contentResolver
    val snackbar = remember { SnackbarHostState() }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-chess-pgn")) { uri ->
        if (uri != null) vm.exportGames(resolver, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importGames(resolver, uri)
    }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it.resolve(context.resources)); vm.messageShown() }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { TileTopBar(stringResource(R.string.settings_title), onBack) },
    ) { padding ->
        TileColumn(padding) {
            RowsTile {
                SwitchRow(stringResource(R.string.settings_takebacks), stringResource(R.string.settings_takebacks_sub), s.takebacksEnabled, vm::setTakebacks)
                SwitchRow(stringResource(R.string.settings_arrows), stringResource(R.string.settings_arrows_sub), s.moveArrows, vm::setMoveArrows)
                SwitchRow(stringResource(R.string.settings_sounds), stringResource(R.string.settings_sounds_sub), s.soundEnabled, vm::setSound)
                SwitchRow(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_sub), s.hapticsEnabled, vm::setHaptics)
            }
            GroupTitle(stringResource(R.string.settings_theme))
            Tile(padding = PaddingValues(12.dp)) {
                PillPicker(ThemeStyle.entries, s.themeStyle, vm::setThemeStyle) {
                    stringResource(if (it == ThemeStyle.MODERN) R.string.settings_style_modern else R.string.settings_style_classic)
                }
                Spacer(Modifier.height(10.dp))
                PillPicker(ThemeMode.entries, s.themeMode, vm::setTheme) { mode ->
                    stringResource(
                        when (mode) {
                            ThemeMode.SYSTEM -> R.string.settings_theme_system
                            ThemeMode.LIGHT -> R.string.settings_theme_light
                            ThemeMode.DARK -> R.string.settings_theme_dark
                        }
                    )
                }
            }
            GroupTitle(stringResource(R.string.settings_language))
            RowsTile { LanguagePicker() }
            GroupTitle(stringResource(R.string.settings_updates))
            RowsTile {
                SwitchRow(
                    stringResource(R.string.settings_auto_update),
                    stringResource(R.string.settings_auto_update_sub),
                    s.autoUpdateCheck,
                    vm::setAutoUpdateCheck,
                )
                ActionRow(
                    Icons.Filled.Refresh, stringResource(R.string.settings_check_updates),
                    stringResource(R.string.settings_installed, BuildConfig.VERSION_NAME),
                ) { vm.checkForUpdate() }
            }
            UpdateCard(update, showIdle = true)
            GroupTitle(stringResource(R.string.settings_your_games))
            RowsTile {
                ActionRow(Icons.Filled.Upload, stringResource(R.string.settings_export), stringResource(R.string.settings_export_sub)) {
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(Date())
                    exportLauncher.launch("improvechess-games-$day.pgn")
                }
                ActionRow(Icons.Filled.Download, stringResource(R.string.settings_import), stringResource(R.string.settings_import_sub)) {
                    importLauncher.launch(arrayOf("*/*"))
                }
                ActionRow(Icons.Filled.DeleteForever, stringResource(R.string.settings_reset), stringResource(R.string.settings_reset_sub), MaterialTheme.colorScheme.error) { confirmReset = true }
            }
            RowsTile {
                ActionRow(Icons.Filled.Info, stringResource(R.string.settings_about), stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), onClick = onAbout)
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            icon = { Icon(Icons.Filled.DeleteForever, null) },
            title = { Text(stringResource(R.string.reset_title)) },
            text = { Text(stringResource(R.string.reset_text)) },
            confirmButton = { TextButton(onClick = { confirmReset = false; vm.resetData() }) { Text(stringResource(R.string.reset_confirm)) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text, Modifier.padding(start = 18.dp, top = 8.dp),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A tile of rows that reach its edges. */
@Composable
private fun RowsTile(rows: @Composable ColumnScope.() -> Unit) = Tile(padding = PaddingValues(vertical = 6.dp), content = rows)

@Composable
private fun rowColors() = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected = checked, onClick = { onChange(!checked) }, role = Role.Switch),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = rowColors(),
    )
}

@Composable
private fun ActionRow(
    icon: ImageVector, title: String, subtitle: String,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(icon, null, tint = color) },
        headlineContent = { Text(title, color = color) },
        supportingContent = { Text(subtitle) },
        colors = rowColors(),
    )
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    Scaffold(topBar = { TileTopBar(stringResource(R.string.about_title), onBack) }) { padding ->
        TileColumn(padding) {
            Tile(inverted = true) {
                Text("ImproveChess ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.about_intro), style = MaterialTheme.typography.bodyMedium)
            }
            Credit(
                "Stockfish",
                stringResource(R.string.about_stockfish),
                "https://stockfishchess.org",
            ) { uri.openUri(it) }
            Credit(
                "chesslib",
                stringResource(R.string.about_chesslib),
                "https://github.com/bhlangonijr/chesslib",
            ) { uri.openUri(it) }
            Credit(
                stringResource(R.string.about_pieces_title),
                stringResource(R.string.about_pieces),
                "https://github.com/lichess-org/lila/tree/master/public/piece/cburnett",
            ) { uri.openUri(it) }
            Credit(
                stringResource(R.string.about_source),
                "github.com/ttttima/ImproveChess",
                "https://github.com/ttttima/ImproveChess",
            ) { uri.openUri(it) }
            Text(
                stringResource(R.string.about_model),
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Credit(title: String, body: String, url: String, open: (String) -> Unit) {
    Tile(onClick = { open(url) }) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
