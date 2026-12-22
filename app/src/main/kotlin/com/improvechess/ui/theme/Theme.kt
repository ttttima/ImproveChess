package com.improvechess.ui.theme

import com.improvechess.data.ThemeStyle
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Immutable
import androidx.compose.animation.core.AnimationSpec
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
 * Every colour of the app is written in this file. There are two styles, each light and dark:
 *
 * Modern: black, white and pure greys (R = G = B), plus one accent. There is no green for good or
 * red for bad: state is shown by shape, fill or an icon, and whatever is selected is solid ink.
 *
 * Classic: a wooden board and warm browns, with green to red for how good a move was.
 */

/** Colours of the board, its marks and its arrows. */
@Immutable
class BoardPalette(
    val Light: Color, val Dark: Color, val LastMove: Color,
    /** The last move when arrows need the attention. */
    val LastMoveQuiet: Color,
    /** A ring around the picked square and the square a piece would drop on. */
    val Selected: Color,
    val MoveDot: Color, val Check: Color,
    /** A recent move looked back at during a game. */
    val TrailUser: Color, val TrailBot: Color,
    /** Review arrows: the engine's choice, and what was played. */
    val Better: Color, val Played: Color,
    /** Behind a captured piece's badge. */
    val Badge: Color, val BadgeEdge: Color,
)

/** Green to red for good to bad; only the classic style has these. */
@Immutable
class QualityPalette(val best: Color, val good: Color, val inaccuracy: Color, val mistake: Color, val blunder: Color)

/** What the Material colours do not cover. */
@Immutable
class Look(
    val accent: Color, val onAccent: Color,
    /** The arrow at the end of a screen's main button. */
    val buttonArrow: Color, val onButtonArrow: Color,
    val board: BoardPalette, val quality: QualityPalette?,
)

private val Orange = Color(0xFFFF4B1F)
private val Ink = Color(0xFF111111)

private val ModernLook = Look(
    // Black reads better on the orange than white.
    accent = Orange, onAccent = Ink, buttonArrow = Orange, onButtonArrow = Ink,
    board = BoardPalette(
        Light = Color(0xFFE2E2E2), Dark = Color(0xFF8E8E8E),
        LastMove = Orange.copy(alpha = 0.5f), LastMoveQuiet = Ink.copy(alpha = 0.22f),
        Selected = Ink, MoveDot = Ink.copy(alpha = 0.38f), Check = Orange,
        TrailUser = Orange.copy(alpha = 0.9f), TrailBot = Orange.copy(alpha = 0.9f),
        Better = Orange.copy(alpha = 0.92f), Played = Ink.copy(alpha = 0.85f),
        Badge = Color.White, BadgeEdge = Ink,
    ),
    quality = null,
)

private val WoodBoard = BoardPalette(
    Light = Color(0xFFF0D9B5), Dark = Color(0xFFB58863),
    LastMove = Color(0x66CDD26A), LastMoveQuiet = Color(0x66CDD26A),
    Selected = Color(0xFF20804A), MoveDot = Color(0x40000000), Check = Color(0xFFE53935),
    TrailUser = Color(0xD91E6FD9), TrailBot = Color(0xD9E8710A),
    Better = Color(0xCC2E7D32), Played = Color(0xCCC62828),
    Badge = Color(0xFFEF9A9A), BadgeEdge = Color.White,
)
private val ClassicLightLook = Look(
    accent = Color(0xFF7A5230), onAccent = Color.White, buttonArrow = Color(0xFFF0D9B5), onButtonArrow = Color(0xFF3B2412),
    board = WoodBoard,
    quality = QualityPalette(Color(0xFF2E7D32), Color(0xFF689F38), Color(0xFFF9A825), Color(0xFFEF6C00), Color(0xFFC62828)),
)
private val ClassicDarkLook = Look(
    accent = Color(0xFFE2BE93), onAccent = Color(0xFF3B2412), buttonArrow = Color(0xFF5C3F24), onButtonArrow = Color(0xFFF0D9B5),
    board = WoodBoard,
    quality = QualityPalette(Color(0xFF66BB6A), Color(0xFF9CCC65), Color(0xFFFBC02D), Color(0xFFFB8C00), Color(0xFFEF5350)),
)

val LocalLook = staticCompositionLocalOf { ModernLook }

/** It means "live now": the last move, the game to go on with, work in progress. */
val Accent: Color @Composable @ReadOnlyComposable get() = LocalLook.current.accent
val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalLook.current.onAccent
val BoardColors: BoardPalette @Composable @ReadOnlyComposable get() = LocalLook.current.board

/** One set of tones. A tile is drawn in the page's set, or in the opposite one to stand out. */
private data class Tones(
    val page: Color, val card: Color, val ink: Color, val mute: Color,
    val line: Color, val fill: Color, val edge: Color,
    /** Buttons and whatever is selected. */
    val main: Color = ink, val onMain: Color = card,
    val error: Color = ink,
)

private fun grey(level: Int) = Color(level, level, level)

private val Light = Tones(page = grey(0xEC), card = grey(0xFF), ink = grey(0x11), mute = grey(0x66), line = grey(0xE0), fill = grey(0xF0), edge = grey(0x8A))
private val LightInverse = Tones(page = grey(0x11), card = grey(0x11), ink = grey(0xFF), mute = grey(0xA0), line = grey(0x3A), fill = grey(0x26), edge = grey(0x8A))
private val Dark = Tones(page = grey(0x08), card = grey(0x19), ink = grey(0xF5), mute = grey(0x95), line = grey(0x33), fill = grey(0x26), edge = grey(0x7E))
private val DarkInverse = Tones(page = grey(0xF2), card = grey(0xF2), ink = grey(0x11), mute = grey(0x63), line = grey(0xD0), fill = grey(0xE0), edge = grey(0x7E))

private val ClassicLight = Tones(
    page = Color(0xFFF7F4EF), card = Color(0xFFEAE4DA), ink = Color(0xFF1D1B18), mute = Color(0xFF5C554B),
    line = Color(0xFFD5CCBD), fill = Color(0xFFDDD5C7), edge = Color(0xFF857A6B),
    main = Color(0xFF7A5230), onMain = Color.White, error = Color(0xFFB3261E),
)
private val ClassicLightInverse = Tones(
    page = Color(0xFFF0D9B5), card = Color(0xFFF0D9B5), ink = Color(0xFF3B2412), mute = Color(0xFF6B4A2E),
    line = Color(0xFFD6B98C), fill = Color(0xFFE3C799), edge = Color(0xFF8A6A48),
    main = Color(0xFF7A5230), onMain = Color.White, error = Color(0xFFB3261E),
)
private val ClassicDark = Tones(
    page = Color(0xFF1B1A18), card = Color(0xFF2B2926), ink = Color(0xFFECE6DD), mute = Color(0xFFB5AA9A),
    line = Color(0xFF46413A), fill = Color(0xFF3A3631), edge = Color(0xFF948978),
    main = Color(0xFFE2BE93), onMain = Color(0xFF3B2412), error = Color(0xFFF2B8B5),
)
private val ClassicDarkInverse = Tones(
    page = Color(0xFF5C3F24), card = Color(0xFF5C3F24), ink = Color(0xFFF0D9B5), mute = Color(0xFFD6BC98),
    line = Color(0xFF7D5B3A), fill = Color(0xFF704F30), edge = Color(0xFFA88560),
    main = Color(0xFFE2BE93), onMain = Color(0xFF3B2412), error = Color(0xFFF2B8B5),
)

private fun mix(a: Tones, b: Tones, p: Float): Tones = when (p) {
    0f -> a
    1f -> b
    else -> Tones(
        lerp(a.page, b.page, p), lerp(a.card, b.card, p), lerp(a.ink, b.ink, p), lerp(a.mute, b.mute, p),
        lerp(a.line, b.line, p), lerp(a.fill, b.fill, p), lerp(a.edge, b.edge, p),
        lerp(a.main, b.main, p), lerp(a.onMain, b.onMain, p), lerp(a.error, b.error, p),
    )
}

/** Names every role, because the ones left out would fall back to Material's own purple tints. */
private fun scheme(g: Tones, inverse: Tones, look: Look): ColorScheme = lightColorScheme(
    primary = g.main, onPrimary = g.onMain,
    primaryContainer = inverse.card, onPrimaryContainer = inverse.ink, inversePrimary = inverse.ink,
    secondary = g.main, onSecondary = g.onMain, secondaryContainer = g.line, onSecondaryContainer = g.ink,
    tertiary = look.accent, onTertiary = look.onAccent, tertiaryContainer = look.accent, onTertiaryContainer = look.onAccent,
    background = g.page, onBackground = g.ink, surface = g.page, onSurface = g.ink,
    surfaceVariant = g.fill, onSurfaceVariant = g.mute, surfaceTint = g.ink,
    inverseSurface = inverse.card, inverseOnSurface = inverse.ink,
    error = g.error, onError = g.card, errorContainer = g.fill, onErrorContainer = g.ink,
    outline = g.edge, outlineVariant = g.line, scrim = Color.Black,
    surfaceBright = g.card, surfaceDim = g.page,
    surfaceContainerLowest = g.card, surfaceContainerLow = g.card, surfaceContainer = g.card,
    surfaceContainerHigh = g.card, surfaceContainerHighest = g.card,
)

/** The opposite tones: in the modern style, a black tile on the light theme and a white one on the dark theme. */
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
fun ImproveChessTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    style: ThemeStyle = ThemeStyle.MODERN,
    loaded: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Switching the theme cross-fades; the saved theme read at start-up applies at once.
    var animate by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) { animate = loaded }
    val spec: AnimationSpec<Float> = if (animate) tween(350) else snap()
    val isDark = mode.isDark()
    val dark by animateFloatAsState(if (isDark) 1f else 0f, spec, label = "theme")
    val classic by animateFloatAsState(if (style == ThemeStyle.CLASSIC) 1f else 0f, spec, label = "style")
    val look = if (style == ThemeStyle.MODERN) ModernLook else if (isDark) ClassicDarkLook else ClassicLightLook
    val tones = remember(dark, classic) { mix(mix(Light, Dark, dark), mix(ClassicLight, ClassicDark, dark), classic) }
    val inverse = remember(dark, classic) { mix(mix(LightInverse, DarkInverse, dark), mix(ClassicLightInverse, ClassicDarkInverse, dark), classic) }
    CompositionLocalProvider(
        LocalLook provides look,
        LocalInverse provides remember(tones, inverse, look) { scheme(inverse, tones, look) },
    ) {
        MaterialTheme(remember(tones, inverse, look) { scheme(tones, inverse, look) }, Rounded, Type, content)
    }
}
