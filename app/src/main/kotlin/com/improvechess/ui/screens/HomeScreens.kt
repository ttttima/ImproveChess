package com.improvechess.ui.screens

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
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(32.dp))
            Image(painterResource(R.drawable.piece_wn), null, Modifier.size(84.dp))
            Spacer(Modifier.height(12.dp))
            Text("ImproveChess", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Play. Review. Get better.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(36.dp))
            // Wait for the database before drawing the play buttons, so they never jump.
            val loaded = home as? HomeGame.Loaded
            AnimatedVisibility(loaded != null, enter = fadeIn(tween(200))) {
                Column {
                    val unfinished = loaded?.game
                    unfinished?.let { g ->
                        Button(onClick = { onContinue(g.id) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text("Continue game · move ${g.moves.size / 2 + 1}")
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    val newGameButton: @Composable () -> Unit = { Text("New game") }
                    if (unfinished == null) {
                        Button(onClick = onNewGame, modifier = Modifier.fillMaxWidth().height(56.dp)) { newGameButton() }
                    } else {
                        OutlinedButton(onClick = onNewGame, modifier = Modifier.fillMaxWidth().height(56.dp)) { newGameButton() }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onHistory, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.History, null); Spacer(Modifier.width(8.dp)); Text("History")
                }
                FilledTonalButton(onClick = onCoach, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.School, null); Spacer(Modifier.width(8.dp)); Text("Coach")
                }
            }
            UpdateCard(update, showIdle = false, modifier = Modifier.padding(top = 24.dp))
            val shownAdvice = advice?.takeIf { it.change != 0 }
            AnimatedVisibility(shownAdvice != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                val a = shownAdvice ?: return@AnimatedVisibility
                Card(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (a.change > 0) "Ready for level ${a.suggestedLevel}?" else "Try level ${a.suggestedLevel}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(a.reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings") }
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
            title = { Text("New game") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
            Text("Play as", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ColorChoice.entries.forEachIndexed { i, c ->
                    SegmentedButton(
                        selected = color == c,
                        onClick = { color = c },
                        shape = SegmentedButtonDefaults.itemShape(i, ColorChoice.entries.size),
                    ) {
                        Text(c.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Adaptive bot", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Plays moves as good as yours",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = adaptive, onCheckedChange = { adaptive = it })
            }
            Spacer(Modifier.height(16.dp))
            if (adaptive) {
                Text(
                    adaptiveDescription(profile),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Bot level", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                Text("$level · ${BotLevels.forLevel(level).label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = level.toFloat(),
                onValueChange = { level = it.toInt().coerceIn(BotLevels.MIN, BotLevels.MAX) },
                valueRange = BotLevels.MIN.toFloat()..BotLevels.MAX.toFloat(),
                steps = BotLevels.MAX - BotLevels.MIN - 1,
            )
            Text(
                when {
                    level <= 3 -> "Makes human-like mistakes. Good for learning the basics."
                    level <= 6 -> "Solid club play. Punishes loose pieces."
                    level <= 8 -> "Strong and precise."
                    else -> "Near full engine strength."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "No hints during the game. Your coach reviews it afterwards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { starting = true; vm.startGame(color, if (adaptive) BotLevels.ADAPTIVE else level, onStarted) },
                enabled = !starting,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Start") }
        }
    }
}

private fun adaptiveDescription(p: AdaptiveProfile?): String = when {
    p == null -> "Reading your games…"
    p.usesDefault -> "Not enough analysed games yet (${p.losses.size} of ${AdaptiveProfile.MIN_MOVES} moves). " +
        "It starts like a casual player and copies you once you have played a few games."
    else -> "Copies your last ${p.losses.size} analysed moves: you lose about " +
        String.format(java.util.Locale.ROOT, "%.1f", p.averageLoss / 100.0) + " pawns per move, and " +
        "${kotlin.math.round(p.seriousShare * 100).toInt()}% of your moves are mistakes or blunders. " +
        "The bot plays the same way, and gets stronger as you improve." +
        when {
            p.scale > 1.0 -> " You have been losing most adaptive games, so it currently plays a little weaker."
            p.scale < 1.0 -> " You have been winning most adaptive games, so it currently plays a little stronger."
            else -> ""
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    vm: HistoryViewModel = viewModel(factory = AppViewModels.Factory),
) {
    val games by vm.games.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("History") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        val list = games
        when {
            list == null -> Unit
            list.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No games yet", style = MaterialTheme.typography.titleMedium)
                Text("Finished games appear here with their analysis.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(list, key = { it.id }) { g ->
                    GameRow(g, onClick = { onOpen(g.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun GameRow(g: GameEntity, onClick: () -> Unit) {
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(g.startedAt))
    val (label, color) = when (g.outcome) {
        Outcome.WIN -> "Won" to QualityColors.Best
        Outcome.LOSS -> "Lost" to QualityColors.Blunder
        Outcome.DRAW -> "Draw" to MaterialTheme.colorScheme.onSurfaceVariant
        null -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = {
            Text("You (${if (g.color == Color.WHITE) "White" else "Black"}) vs ${BotLevels.name(g.botLevel)}")
        },
        supportingContent = {
            val analysis = when (g.analysisState) {
                AnalysisState.DONE -> g.accuracy?.let { "Accuracy ${kotlin.math.round(it).toInt()}%" } ?: ""
                AnalysisState.FAILED -> "Analysis failed"
                else -> "Analysing…"
            }
            val moves = g.moves.size / 2 + g.moves.size % 2
            Text(
                listOf(date, "$moves move${if (moves == 1) "" else "s"}", analysis).filter { it.isNotEmpty() }.joinToString(" · "),
                maxLines = 2,
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(label, color = color, fontWeight = FontWeight.SemiBold)
                g.endReason?.let {
                    Text(
                        runCatching { com.improvechess.chess.EndReason.valueOf(it).label }.getOrDefault(""),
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
    val resolver = LocalContext.current.contentResolver
    val snackbar = remember { SnackbarHostState() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-chess-pgn")) { uri ->
        if (uri != null) vm.exportGames(resolver, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importGames(resolver, uri)
    }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SwitchRow("Allow takebacks", "Undo your last move during a game", s.takebacksEnabled, vm::setTakebacks)
            SwitchRow("Show last moves", "Arrows for the last 5 moves in a game, yours and the bot's", s.moveArrows, vm::setMoveArrows)
            SwitchRow("Sounds", "Move and capture sounds", s.soundEnabled, vm::setSound)
            SwitchRow("Haptics", "Vibrate on moves", s.hapticsEnabled, vm::setHaptics)
            HorizontalDivider()
            Text("Theme", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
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
                            ThemeMode.SYSTEM -> "Follow system"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        }
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text("Updates", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            SwitchRow(
                "Check automatically",
                "Look for a new version on GitHub when the app starts, once a day",
                s.autoUpdateCheck,
                vm::setAutoUpdateCheck,
            )
            ListItem(
                modifier = Modifier.clickable { vm.checkForUpdate() },
                leadingContent = { Icon(Icons.Filled.Refresh, null) },
                headlineContent = { Text("Check for updates") },
                supportingContent = { Text("Installed: ${BuildConfig.VERSION_NAME}") },
            )
            UpdateCard(update, showIdle = true, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text("Your games", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            ListItem(
                modifier = Modifier.clickable {
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                    exportLauncher.launch("improvechess-games-$day.pgn")
                },
                leadingContent = { Icon(Icons.Filled.Upload, null) },
                headlineContent = { Text("Export games") },
                supportingContent = { Text("Save all games as a PGN file. Keep it as a backup: uninstalling deletes your history.") },
            )
            ListItem(
                modifier = Modifier.clickable { importLauncher.launch(arrayOf("*/*")) },
                leadingContent = { Icon(Icons.Filled.Download, null) },
                headlineContent = { Text("Import games") },
                supportingContent = { Text("Restore games from an exported PGN file. They are analysed again.") },
            )
            HorizontalDivider(Modifier.padding(top = 8.dp))
            ListItem(
                modifier = Modifier.clickable(onClick = onAbout),
                leadingContent = { Icon(Icons.Filled.Info, null) },
                headlineContent = { Text("About & licenses") },
                supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}") },
            )
        }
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
            title = { Text("About") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("ImproveChess ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
            Text("A calm chess app that records your games and coaches you afterwards. Free software under the GNU General Public License v3.0.")
            Credit(
                "Stockfish",
                "Chess engine by the Stockfish developers (see AUTHORS). Licensed under the GNU GPL v3.0. " +
                    "The engine and its neural network are bundled unmodified; source is included in this app's repository.",
                "https://stockfishchess.org",
            ) { uri.openUri(it) }
            Credit(
                "chesslib",
                "Chess rules library by Ben-Hur Carlos Vieira Langoni Junior. Apache License 2.0.",
                "https://github.com/bhlangonijr/chesslib",
            ) { uri.openUri(it) }
            Credit(
                "cburnett pieces",
                "Chess piece set by Colin M.L. Burnett, CC BY-SA 3.0 / GPLv2+, via lichess.org.",
                "https://github.com/lichess-org/lila/tree/master/public/piece/cburnett",
            ) { uri.openUri(it) }
            Credit(
                "Source code",
                "github.com/ttttima/ImproveChess",
                "https://github.com/ttttima/ImproveChess",
            ) { uri.openUri(it) }
            Text(
                "Move classification and accuracy use the win-probability model popularised by lichess.org.",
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
