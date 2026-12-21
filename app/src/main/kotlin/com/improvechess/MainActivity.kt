package com.improvechess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.IntOffset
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
    // Android 12 and older: apply the language chosen in Settings (13+ does this itself).
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.improvechess.text.AppLanguage.wrap(newBase))
    }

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
    // Short slide-and-fade between screens: quick enough to feel instant, soft enough not to jar.
    val ease = tween<Float>(220, easing = FastOutSlowInEasing)
    val slide = tween<IntOffset>(260, easing = FastOutSlowInEasing)
    NavHost(
        navController = nav,
        startDestination = "home",
        enterTransition = { fadeIn(ease) + slideInHorizontally(slide) { it / 10 } },
        exitTransition = { fadeOut(ease) + slideOutHorizontally(slide) { -it / 20 } },
        popEnterTransition = { fadeIn(ease) + slideInHorizontally(slide) { -it / 20 } },
        popExitTransition = { fadeOut(ease) + slideOutHorizontally(slide) { it / 10 } },
    ) {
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
