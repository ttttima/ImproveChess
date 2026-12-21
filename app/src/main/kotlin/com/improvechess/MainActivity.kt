package com.improvechess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.improvechess.data.AppSettings
import com.improvechess.ui.screens.AboutScreen
import com.improvechess.ui.screens.CoachScreen
import com.improvechess.ui.screens.GameScreen
import com.improvechess.ui.screens.HistoryScreen
import com.improvechess.ui.screens.HomeScreen
import com.improvechess.ui.screens.NewGameScreen
import com.improvechess.ui.screens.ReviewScreen
import com.improvechess.ui.screens.SettingsScreen
import com.improvechess.ui.theme.ImproveChessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = appContainer
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            ImproveChessTheme(settings.themeMode) { AppNavigation() }
        }
    }
}

@androidx.compose.runtime.Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    fun back() { if (!nav.popBackStack()) Unit }
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onContinue = { nav.navigate("game/$it") },
                onNewGame = { nav.navigate("new") },
                onHistory = { nav.navigate("history") },
                onCoach = { nav.navigate("coach") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable(
            "new?level={level}",
            arguments = listOf(navArgument("level") { type = NavType.IntType; defaultValue = -1 }),
        ) { entry ->
            val preset = entry.arguments?.getInt("level")?.takeIf { it > 0 }
            NewGameScreen(
                presetLevel = preset,
                onBack = ::back,
                onStarted = { id -> nav.navigate("game/$id") { popUpTo("home") } },
            )
        }
        composable("game/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            GameScreen(
                onBack = ::back,
                onReview = { id -> nav.navigate("review/$id") { popUpTo("home") } },
                onNewGame = { nav.navigate("new") { popUpTo("home") } },
            )
        }
        composable("history") {
            HistoryScreen(onBack = ::back, onOpen = { nav.navigate("review/$it") })
        }
        composable(
            "review/{id}?ply={ply}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("ply") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) {
            ReviewScreen(onBack = ::back)
        }
        composable("coach") {
            CoachScreen(
                onBack = ::back,
                onOpenExample = { id, ply -> nav.navigate("review/$id?ply=$ply") },
                onPlayLevel = { nav.navigate("new?level=$it") },
            )
        }
        composable("settings") { SettingsScreen(onBack = ::back, onAbout = { nav.navigate("about") }) }
        composable("about") { AboutScreen(onBack = ::back) }
    }
}
