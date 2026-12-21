package com.improvechess.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.improvechess.data.ThemeMode

object BoardColors {
    val Light = Color(0xFFF0D9B5)
    val Dark = Color(0xFFB58863)
    val LastMove = Color(0x66CDD26A)
    val Selected = Color(0x7020804A)
    val MoveDot = Color(0x40000000)
    val Check = Color(0xFFE53935)
    val Hint = Color(0xCC2E7D32)
    val Played = Color(0xCCC62828)
    /** Last-moves trail during a game: your moves blue, the bot's orange. */
    val TrailUser = Color(0xFF1E6FD9)
    val TrailBot = Color(0xFFE8710A)
}

object QualityColors {
    val Best = Color(0xFF2E7D32)
    val Good = Color(0xFF689F38)
    val Inaccuracy = Color(0xFFF9A825)
    val Mistake = Color(0xFFEF6C00)
    val Blunder = Color(0xFFC62828)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF7A5230),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0D9B5),
    onPrimaryContainer = Color(0xFF3B2412),
    secondary = Color(0xFF5E6B4E),
    secondaryContainer = Color(0xFFDDE6CC),
    background = Color(0xFFF7F4EF),
    surface = Color(0xFFF7F4EF),
    surfaceVariant = Color(0xFFECE6DD),
    surfaceContainer = Color(0xFFF0EBE3),
    surfaceContainerHigh = Color(0xFFEAE4DA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE2BE93),
    onPrimary = Color(0xFF3B2412),
    primaryContainer = Color(0xFF5C3F24),
    onPrimaryContainer = Color(0xFFF0D9B5),
    secondary = Color(0xFFBFCBA9),
    secondaryContainer = Color(0xFF3F4A33),
    background = Color(0xFF1B1A18),
    surface = Color(0xFF1B1A18),
    surfaceVariant = Color(0xFF2B2926),
    surfaceContainer = Color(0xFF24221F),
    surfaceContainerHigh = Color(0xFF2E2B28),
)

@Composable
fun ImproveChessTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
