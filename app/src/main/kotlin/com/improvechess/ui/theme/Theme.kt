package com.improvechess.ui.theme

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.ColorScheme
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.animateColorAsState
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
    /** A recent move shown during a game: yours blue, the bot's orange. */
    val TrailUser = Color(0xFF1E6FD9)
    val TrailBot = Color(0xFFE8710A)
    /** Behind a captured piece's badge; light enough for black pieces, dark enough for white. */
    val Captured = Color(0xFFEF9A9A)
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
private fun ColorScheme.crossFaded(animate: Boolean): ColorScheme {
    val spec: AnimationSpec<Color> = if (animate) tween(350) else snap()
    @Composable
    fun fade(c: Color) = animateColorAsState(c, spec, label = "theme").value
    return copy(
        primary = fade(primary), onPrimary = fade(onPrimary),
        primaryContainer = fade(primaryContainer), onPrimaryContainer = fade(onPrimaryContainer),
        secondaryContainer = fade(secondaryContainer), onSecondaryContainer = fade(onSecondaryContainer),
        background = fade(background), onBackground = fade(onBackground),
        surface = fade(surface), onSurface = fade(onSurface),
        surfaceVariant = fade(surfaceVariant), onSurfaceVariant = fade(onSurfaceVariant),
        surfaceContainer = fade(surfaceContainer), surfaceContainerHigh = fade(surfaceContainerHigh),
        surfaceContainerHighest = fade(surfaceContainerHighest),
        outline = fade(outline), outlineVariant = fade(outlineVariant),
    )
}

@Composable
fun ImproveChessTheme(mode: ThemeMode = ThemeMode.SYSTEM, loaded: Boolean = true, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // Switching the theme cross-fades; the saved theme read at start-up applies at once.
    var animate by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) { animate = loaded }
    MaterialTheme(
        colorScheme = (if (dark) DarkColors else LightColors).crossFaded(animate),
        typography = Typography(),
        content = content,
    )
}
