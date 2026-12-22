package com.improvechess.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.improvechess.data.ThemeMode

/*
 * The look: black, white and pure greys (R = G = B), plus one accent. Every colour of the app is
 * written in this file. There is no green for good or red for bad: state is shown by shape, fill
 * or an icon, and whatever is selected or active is solid ink.
 */

/** The only colour. It means "live now": the last move, the game to go on with, work in progress. */
val Accent = Color(0xFFFF4B1F)
/** Icons and text on [Accent]; black reads better on it than white. */
val OnAccent = Color(0xFF111111)

/** The board looks the same in both themes, so the pieces always stand out. */
object BoardColors {
    private val Ink = Color(0xFF111111)
    val Light = Color(0xFFE2E2E2)
    val Dark = Color(0xFF8E8E8E)
    val LastMove = Accent.copy(alpha = 0.5f)
    /** The last move when an arrow needs the accent for something else. */
    val LastMoveQuiet = Ink.copy(alpha = 0.22f)
    /** A ring around the picked square and the square a piece would drop on. */
    val Selected = Ink
    val MoveDot = Ink.copy(alpha = 0.38f)
    val Check = Accent
    /** A recent move looked back at during a game. */
    val Trail = Accent.copy(alpha = 0.9f)
    /** Review arrows: the engine's choice, and what was played. */
    val Better = Accent.copy(alpha = 0.92f)
    val Played = Ink.copy(alpha = 0.85f)
    /** Behind a captured piece's badge. */
    val Badge = Color.White
    val BadgeEdge = Ink
}

/** One set of greys. A tile is drawn in the page's set, or in the opposite one to stand out. */
private data class Greys(
    val page: Color, val card: Color, val ink: Color, val mute: Color,
    val line: Color, val fill: Color, val edge: Color,
)

private fun grey(level: Int) = Color(level, level, level)

private val Light = Greys(page = grey(0xEC), card = grey(0xFF), ink = grey(0x11), mute = grey(0x66), line = grey(0xE0), fill = grey(0xF0), edge = grey(0x8A))
private val LightInverse = Greys(page = grey(0x11), card = grey(0x11), ink = grey(0xFF), mute = grey(0xA0), line = grey(0x3A), fill = grey(0x26), edge = grey(0x8A))
private val Dark = Greys(page = grey(0x08), card = grey(0x19), ink = grey(0xF5), mute = grey(0x95), line = grey(0x33), fill = grey(0x26), edge = grey(0x7E))
private val DarkInverse = Greys(page = grey(0xF2), card = grey(0xF2), ink = grey(0x11), mute = grey(0x63), line = grey(0xD0), fill = grey(0xE0), edge = grey(0x7E))

private fun mix(a: Greys, b: Greys, p: Float): Greys = when (p) {
    0f -> a
    1f -> b
    else -> Greys(
        lerp(a.page, b.page, p), lerp(a.card, b.card, p), lerp(a.ink, b.ink, p), lerp(a.mute, b.mute, p),
        lerp(a.line, b.line, p), lerp(a.fill, b.fill, p), lerp(a.edge, b.edge, p),
    )
}

/** Names every role, because the ones left out would fall back to Material's own purple tints. */
private fun scheme(g: Greys, inverse: Greys): ColorScheme = lightColorScheme(
    primary = g.ink, onPrimary = g.card,
    primaryContainer = inverse.card, onPrimaryContainer = inverse.ink, inversePrimary = inverse.ink,
    secondary = g.ink, onSecondary = g.card, secondaryContainer = g.line, onSecondaryContainer = g.ink,
    tertiary = Accent, onTertiary = OnAccent, tertiaryContainer = Accent, onTertiaryContainer = OnAccent,
    background = g.page, onBackground = g.ink, surface = g.page, onSurface = g.ink,
    surfaceVariant = g.fill, onSurfaceVariant = g.mute, surfaceTint = g.ink,
    inverseSurface = inverse.card, inverseOnSurface = inverse.ink,
    error = g.ink, onError = g.card, errorContainer = g.fill, onErrorContainer = g.ink,
    outline = g.edge, outlineVariant = g.line, scrim = Color.Black,
    surfaceBright = g.card, surfaceDim = g.page,
    surfaceContainerLowest = g.card, surfaceContainerLow = g.card, surfaceContainer = g.card,
    surfaceContainerHigh = g.card, surfaceContainerHighest = g.card,
)

/** The opposite greys: a black tile on the light theme, a white one on the dark theme. */
private val LocalInverse = staticCompositionLocalOf<ColorScheme> { error("No theme") }

@Composable
fun Inverted(content: @Composable () -> Unit) {
    MaterialTheme(LocalInverse.current, MaterialTheme.shapes, MaterialTheme.typography, content)
}

/** The phone's own font, set tight and heavy for titles, with digits of equal width. */
private val Type = Typography().run {
    fun TextStyle.title(spacing: Float) = copy(fontWeight = FontWeight.SemiBold, letterSpacing = spacing.em, fontFeatureSettings = "tnum")
    fun TextStyle.plain() = copy(letterSpacing = 0.em, fontFeatureSettings = "tnum")
    Typography(
        displayLarge = displayLarge.title(-0.045f), displayMedium = displayMedium.title(-0.045f), displaySmall = displaySmall.title(-0.045f),
        headlineLarge = headlineLarge.title(-0.035f), headlineMedium = headlineMedium.title(-0.035f), headlineSmall = headlineSmall.title(-0.03f),
        titleLarge = titleLarge.title(-0.025f), titleMedium = titleMedium.title(-0.015f), titleSmall = titleSmall.title(-0.01f),
        bodyLarge = bodyLarge.plain(), bodyMedium = bodyMedium.plain(), bodySmall = bodySmall.plain(),
        labelLarge = labelLarge.title(-0.005f), labelMedium = labelMedium.plain(), labelSmall = labelSmall.plain(),
    )
}

private val Rounded = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ImproveChessTheme(mode: ThemeMode = ThemeMode.SYSTEM, loaded: Boolean = true, content: @Composable () -> Unit) {
    // Switching the theme cross-fades; the saved theme read at start-up applies at once.
    var animate by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) { animate = loaded }
    val dark by animateFloatAsState(if (mode.isDark()) 1f else 0f, if (animate) tween(350) else snap(), label = "theme")
    val greys = remember(dark) { mix(Light, Dark, dark) }
    val inverse = remember(dark) { mix(LightInverse, DarkInverse, dark) }
    CompositionLocalProvider(LocalInverse provides remember(greys, inverse) { scheme(inverse, greys) }) {
        MaterialTheme(remember(greys, inverse) { scheme(greys, inverse) }, Rounded, Type, content)
    }
}
