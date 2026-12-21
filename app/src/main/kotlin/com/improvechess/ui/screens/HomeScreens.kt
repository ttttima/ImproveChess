package com.improvechess.ui.screens

import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.DeleteForever
import com.improvechess.ui.pressScale
import com.improvechess.ui.appear
import com.improvechess.ui.Motion
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import com.improvechess.engine.NetworkState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateContentSize
import com.improvechess.text.AppLanguage
import com.improvechess.text.text
import com.improvechess.text.Msg
import com.improvechess.text.Labels
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.tween
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Refresh
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Download
import com.improvechess.engine.AdaptiveProfile
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.improvechess.BuildConfig
import com.improvechess.R
import com.improvechess.analysis.MoveClass
import com.improvechess.chess.Color
import com.improvechess.data.AnalysisState
import com.improvechess.data.ColorChoice
import com.improvechess.data.GameEntity
import com.improvechess.data.Outcome
import com.improvechess.data.ThemeMode
import com.improvechess.engine.BotLevels
import com.improvechess.ui.theme.QualityColors
import java.text.DateFormat
import java.util.Date

/** Shown until Stockfish's network has been downloaded (once, on a fresh install). */
@Composable
private fun EngineDownloadCard(state: NetworkState, onRetry: () -> Unit) {
    AnimatedVisibility(state !is NetworkState.Ready, enter = fadeIn(), exit = fadeOut() + shrinkVertically()) {
        Card(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Column(Modifier.padding(16.dp).animateContentSize()) {
                Text(stringResource(R.string.net_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                when (state) {
                    is NetworkState.Failed -> {
                        Text(state.message.text(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onRetry) { Text(stringResource(R.string.net_retry)) }
                    }
                    else -> {
                        Text(stringResource(R.string.net_body), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        val p = (state as? NetworkState.Downloading)?.progress
                        if (p == null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else {
                            val shown by animateFloatAsState(p, label = "net")
                            LinearProgressIndicator({ shown }, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(4.dp))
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
}

@Composable
fun HomeScreen(
    onContinue: (Long) -> Unit,
    onNewGame: () -> Unit,
    onHistory: () -> Unit,
    onCoach: () -> Unit,
    onSettings: () -> Unit,
    vm: HomeViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val home by vm.unfinished.collectAsStateWithLifecycle()
    val advice by vm.levelAdvice.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val engineReady = network is NetworkState.Ready
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.piece_wn), null, Modifier.appear().size(84.dp))
            Spacer(Modifier.height(12.dp))
            Text("ImproveChess", Modifier.appear(1), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.home_tagline),
                Modifier.appear(2),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(36.dp))
            EngineDownloadCard(network, vm::retryNetwork)
            // Wait for the database before drawing the play buttons, so they never jump.
            val loaded = home as? HomeGame.Loaded
            AnimatedVisibility(loaded != null, enter = fadeIn(tween(200))) {
                Column {
                    val unfinished = loaded?.game
                    unfinished?.let { g ->
                        Button(onClick = { onContinue(g.id) }, enabled = engineReady, modifier = Modifier.pressScale(engineReady).fillMaxWidth().height(56.dp)) {
                            Text(stringResource(R.string.home_continue, g.moves.size / 2 + 1))
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    val newGameButton: @Composable () -> Unit = { Text(stringResource(R.string.new_game)) }
                    if (unfinished == null) {
                        Button(onClick = onNewGame, enabled = engineReady, modifier = Modifier.pressScale(engineReady).fillMaxWidth().height(56.dp)) { newGameButton() }
                    } else {
                        OutlinedButton(onClick = onNewGame, enabled = engineReady, modifier = Modifier.pressScale(engineReady).fillMaxWidth().height(56.dp)) { newGameButton() }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.appear(4).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onHistory, modifier = Modifier.weight(1f).pressScale().height(52.dp)) {
                    Icon(Icons.Filled.History, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.home_history))
                }
                FilledTonalButton(onClick = onCoach, modifier = Modifier.weight(1f).pressScale().height(52.dp)) {
                    Icon(Icons.Filled.School, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.home_coach))
                }
            }
            UpdateCard(update, showIdle = false, modifier = Modifier.padding(top = 24.dp))
            val shownAdvice = advice?.takeIf { it.change != 0 }
            AnimatedVisibility(shownAdvice != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                val a = shownAdvice ?: return@AnimatedVisibility
                Card(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (a.change > 0) stringResource(R.string.home_ready_for_level, a.suggestedLevel) else stringResource(R.string.home_try_level, a.suggestedLevel),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(a.reason.text(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            IconButton(onClick = onSettings, modifier = Modifier.appear(5).pressScale(pressed = 0.85f)) { Icon(Icons.Filled.Settings, stringResource(R.string.home_settings)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.new_game)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
            Text(stringResource(R.string.new_play_as), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ColorChoice.entries.forEachIndexed { i, c ->
                    SegmentedButton(
                        selected = color == c,
                        onClick = { color = c },
                        shape = SegmentedButtonDefaults.itemShape(i, ColorChoice.entries.size),
                    ) {
                        Text(
                            stringResource(
                                when (c) {
                                    ColorChoice.WHITE -> R.string.white
                                    ColorChoice.BLACK -> R.string.black
                                    ColorChoice.RANDOM -> R.string.random
                                }
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.new_adaptive), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.new_adaptive_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = adaptive, onCheckedChange = { adaptive = it })
            }
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                adaptive,
                transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(100)))
                        .using(SizeTransform(clip = false) { _, _ -> tween(300, easing = Motion.Arrive) })
                },
                label = "adaptive",
            ) { isAdaptive -> Column(Modifier.fillMaxWidth()) {
            if (isAdaptive) {
                Text(
                    adaptiveDescription(profile).map { it.text() }.joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(stringResource(R.string.new_bot_level), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                // The label rolls up for a stronger bot, down for a weaker one.
                AnimatedContent(
                    level,
                    transitionSpec = {
                        val up = if (targetState > initialState) 1 else -1
                        (slideInVertically(tween(200)) { up * it / 2 } + fadeIn(tween(200)))
                            .togetherWith(slideOutVertically(tween(160)) { -up * it / 2 } + fadeOut(tween(120)))
                            .using(SizeTransform(clip = false))
                    },
                    contentAlignment = Alignment.CenterEnd,
                    label = "level",
                ) { l ->
                    Text(stringResource(R.string.new_level_value, l, Labels.botLabel(l).text()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Slider(
                value = level.toFloat(),
                onValueChange = { level = it.toInt().coerceIn(BotLevels.MIN, BotLevels.MAX) },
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
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }
            } }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.new_no_hints),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { starting = true; vm.startGame(color, if (adaptive) BotLevels.ADAPTIVE else level, onStarted) },
                enabled = !starting,
                modifier = Modifier.pressScale(!starting).fillMaxWidth().height(56.dp),
            ) { Text(stringResource(R.string.new_start)) }
        }
    }
}

private fun adaptiveDescription(p: AdaptiveProfile?): List<Msg> = when {
    p == null -> listOf(Msg.of(R.string.adaptive_reading))
    p.usesDefault -> listOf(Msg.of(R.string.adaptive_default, p.losses.size, AdaptiveProfile.MIN_MOVES))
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
    Text(stringResource(R.string.settings_language), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
    (listOf("") + AppLanguage.SUPPORTED).forEach { tag ->
        val selected = current == tag || (current !in AppLanguage.SUPPORTED && tag.isEmpty())
        Row(
            Modifier.fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = {
                    if (!selected) context.findActivity()?.let { AppLanguage.set(it, tag) }
                })
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            Text(
                when (tag) {
                    "" -> stringResource(R.string.settings_language_system)
                    "en" -> "English"
                    "pl" -> "Polski"
                    "ru" -> "Русский"
                    else -> tag
                }
            )
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    vm: HistoryViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val games by vm.games.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.history_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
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
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                    // Only the first screenful arrives one by one; scrolling stays instant.
                    Column(Modifier.animateItem().then(if (i < 10) Modifier.appear(i) else Modifier)) {
                        GameRow(g, progress[g.id], onClick = { onOpen(g.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun GameRow(g: GameEntity, progress: Float?, onClick: () -> Unit) {
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(g.startedAt))
    val (label, color) = when (g.outcome) {
        Outcome.WIN -> stringResource(R.string.history_won) to QualityColors.Best
        Outcome.LOSS -> stringResource(R.string.history_lost) to QualityColors.Blunder
        Outcome.DRAW -> stringResource(R.string.history_draw) to MaterialTheme.colorScheme.onSurfaceVariant
        null -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Text(stringResource(R.string.history_vs, if (g.color == Color.WHITE) stringResource(R.string.white) else stringResource(R.string.black), Labels.botName(g.botLevel).text()))
        },
        supportingContent = {
            val analysis = when (g.analysisState) {
                AnalysisState.DONE -> g.accuracy?.let { stringResource(R.string.history_accuracy, kotlin.math.round(it).toInt()) } ?: ""
                AnalysisState.FAILED -> stringResource(R.string.history_analysis_failed)
                else -> stringResource(R.string.history_analysing) +
                    (progress?.let { " " + stringResource(R.string.percent, (it * 100).toInt()) } ?: "")
            }
            val moves = g.moves.size / 2 + g.moves.size % 2
            Column(Modifier.animateContentSize()) {
                Text(
                    listOf(date, pluralStringResource(R.plurals.moves_count, moves, moves), analysis).filter { it.isNotEmpty() }.joinToString(" · "),
                    maxLines = 2,
                )
                if (g.analysisState != AnalysisState.DONE && g.analysisState != AnalysisState.FAILED) {
                    AnalysisBar(progress, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(label, color = color, fontWeight = FontWeight.SemiBold)
                g.endReason?.let {
                    Text(
                        runCatching { com.improvechess.chess.EndReason.valueOf(it) }.getOrNull()?.let { r -> stringResource(Labels.of(r)) } ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.settings_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SwitchRow(stringResource(R.string.settings_takebacks), stringResource(R.string.settings_takebacks_sub), s.takebacksEnabled, vm::setTakebacks)
            SwitchRow(stringResource(R.string.settings_arrows), stringResource(R.string.settings_arrows_sub), s.moveArrows, vm::setMoveArrows)
            SwitchRow(stringResource(R.string.settings_sounds), stringResource(R.string.settings_sounds_sub), s.soundEnabled, vm::setSound)
            SwitchRow(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_sub), s.hapticsEnabled, vm::setHaptics)
            HorizontalDivider()
            LanguagePicker()
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.settings_theme), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            ThemeMode.entries.forEach { mode ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = s.themeMode == mode, onClick = { vm.setTheme(mode) }, role = Role.RadioButton)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = s.themeMode == mode, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        when (mode) {
                            ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                            ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                            ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                        }
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.settings_updates), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            SwitchRow(
                stringResource(R.string.settings_auto_update),
                stringResource(R.string.settings_auto_update_sub),
                s.autoUpdateCheck,
                vm::setAutoUpdateCheck,
            )
            ListItem(
                modifier = Modifier.clickable { vm.checkForUpdate() },
                leadingContent = { Icon(Icons.Filled.Refresh, null) },
                headlineContent = { Text(stringResource(R.string.settings_check_updates)) },
                supportingContent = { Text(stringResource(R.string.settings_installed, BuildConfig.VERSION_NAME)) },
            )
            UpdateCard(update, showIdle = true, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.settings_your_games), Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            ListItem(
                modifier = Modifier.clickable {
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                    exportLauncher.launch("improvechess-games-$day.pgn")
                },
                leadingContent = { Icon(Icons.Filled.Upload, null) },
                headlineContent = { Text(stringResource(R.string.settings_export)) },
                supportingContent = { Text(stringResource(R.string.settings_export_sub)) },
            )
            ListItem(
                modifier = Modifier.clickable { importLauncher.launch(arrayOf("*/*")) },
                leadingContent = { Icon(Icons.Filled.Download, null) },
                headlineContent = { Text(stringResource(R.string.settings_import)) },
                supportingContent = { Text(stringResource(R.string.settings_import_sub)) },
            )
            ListItem(
                modifier = Modifier.clickable { confirmReset = true },
                leadingContent = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                headlineContent = { Text(stringResource(R.string.settings_reset), color = MaterialTheme.colorScheme.error) },
                supportingContent = { Text(stringResource(R.string.settings_reset_sub)) },
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))
            ListItem(
                modifier = Modifier.clickable(onClick = onAbout),
                leadingContent = { Icon(Icons.Filled.Info, null) },
                headlineContent = { Text(stringResource(R.string.settings_about)) },
                supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            icon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.reset_title)) },
            text = { Text(stringResource(R.string.reset_text)) },
            confirmButton = {
                TextButton(
                    onClick = { confirmReset = false; vm.resetData() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.reset_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected = checked, onClick = { onChange(!checked) }, role = Role.Switch),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.about_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("ImproveChess ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.about_intro))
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Credit(title: String, body: String, url: String, open: (String) -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { open(url) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

fun moveClassColor(cls: String): androidx.compose.ui.graphics.Color = when (runCatching { MoveClass.valueOf(cls) }.getOrNull()) {
    MoveClass.BEST -> QualityColors.Best
    MoveClass.GOOD -> QualityColors.Good
    MoveClass.INACCURACY -> QualityColors.Inaccuracy
    MoveClass.MISTAKE -> QualityColors.Mistake
    MoveClass.BLUNDER -> QualityColors.Blunder
    null -> androidx.compose.ui.graphics.Color.Gray
}
