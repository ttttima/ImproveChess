package com.improvechess

import com.improvechess.data.ThemeStyle
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.improvechess.data.ThemeMode
import com.improvechess.ui.Motion
import com.improvechess.ui.Page
import androidx.activity.BackEventCompat
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.improvechess.ui.screens.AboutScreen
import com.improvechess.ui.screens.AutolearnScreen
import com.improvechess.ui.screens.CoachScreen
import com.improvechess.ui.screens.GameScreen
import com.improvechess.ui.screens.HistoryScreen
import com.improvechess.ui.screens.HomeScreen
import com.improvechess.ui.screens.NewGameScreen
import com.improvechess.ui.screens.ReviewScreen
import com.improvechess.ui.screens.SettingsScreen
import com.improvechess.ui.theme.ImproveChessTheme
import com.improvechess.ui.theme.isDark
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.LaunchedEffect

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
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val mode = settings?.themeMode ?: ThemeMode.SYSTEM
            // The status bar icons follow the app's theme, which may differ from the phone's.
            val dark = mode.isDark()
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(style, style)
            }
            ImproveChessTheme(mode, settings?.themeStyle ?: ThemeStyle.MODERN, loaded = settings != null) { AppNavigation() }
        }
    }
}

@androidx.compose.runtime.Composable
private fun AppNavigation() {
    val nav = rememberNavController()
    fun back() { if (!nav.popBackStack()) Unit }
    // A new screen slides over the old one, which drifts aside and dims; back is the reverse.
    val go = tween<IntOffset>(420, easing = Motion.Arrive)
    val goFade = tween<Float>(420, easing = Motion.Arrive)
    // The back gesture: the page follows the finger, away from the edge the swipe started at.
    val follow = tween<IntOffset>(300, easing = Motion.Follow)
    val followFade = tween<Float>(300, easing = Motion.Follow)
    fun away(edge: Int) = if (edge == BackEventCompat.EDGE_RIGHT) -1 else 1
    NavHost(
        navController = nav,
        startDestination = "home",
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        enterTransition = { slideInHorizontally(go) { it } },
        exitTransition = { slideOutHorizontally(go) { -it / 4 } + fadeOut(goFade, targetAlpha = 0.4f) },
        popEnterTransition = { slideInHorizontally(go) { -it / 4 } + fadeIn(goFade, initialAlpha = 0.4f) },
        popExitTransition = { slideOutHorizontally(go) { it } },
        predictivePopEnterTransition = { edge -> slideInHorizontally(follow) { -away(edge) * it / 4 } + fadeIn(followFade, initialAlpha = 0.4f) },
        predictivePopExitTransition = { edge -> slideOutHorizontally(follow) { away(edge) * it } },
    ) {
        composable("home") {
            Page {
                HomeScreen(
                    onContinue = { nav.navigate("game/$it") },
                    onNewGame = { nav.navigate("new") },
                    onHistory = { nav.navigate("history") },
                    onCoach = { nav.navigate("coach") },
                    onAutolearn = { nav.navigate("autolearn") },
                    onSettings = { nav.navigate("settings") },
                )
            }
        }
        composable(
            "new?level={level}",
            arguments = listOf(navArgument("level") { type = NavType.IntType; defaultValue = -1 }),
        ) { entry ->
            Page {
                val preset = entry.arguments?.getInt("level")?.takeIf { it > 0 }
                NewGameScreen(
                    presetLevel = preset,
                    onBack = ::back,
                    onStarted = { id -> nav.navigate("game/$id") { popUpTo("home") } },
                )
            }
        }
        composable("game/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
            Page {
                GameScreen(
                    onBack = ::back,
                    onReview = { id -> nav.navigate("review/$id") { popUpTo("home") } },
                    onNewGame = { nav.navigate("new") { popUpTo("home") } },
                )
            }
        }
        composable("history") {
            Page { HistoryScreen(onBack = ::back, onOpen = { nav.navigate("review/$it") }) }
        }
        composable(
            "review/{id}?ply={ply}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("ply") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) {
            Page { ReviewScreen(onBack = ::back) }
        }
        composable("coach") {
            Page {
                CoachScreen(
                    onBack = ::back,
                    onOpenExample = { id, ply -> nav.navigate("review/$id?ply=$ply") },
                    onPlayLevel = { nav.navigate("new?level=$it") },
                )
            }
        }
        composable("autolearn") {
            Page { AutolearnScreen(onBack = ::back, onOpenGame = { id, ply -> nav.navigate("review/$id?ply=$ply") }) }
        }
        composable("settings") { Page { SettingsScreen(onBack = ::back, onAbout = { nav.navigate("about") }) } }
        composable("about") { Page { AboutScreen(onBack = ::back) } }
    }
}
