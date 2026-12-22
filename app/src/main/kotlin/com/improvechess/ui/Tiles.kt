package com.improvechess.ui

import androidx.compose.ui.graphics.luminance
import com.improvechess.ui.theme.LocalLook
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.improvechess.R
import com.improvechess.analysis.MoveClass
import com.improvechess.ui.theme.Accent
import com.improvechess.ui.theme.Inverted
import com.improvechess.ui.theme.OnAccent

/** Space between tiles, and between tiles and the edge of the screen. */
val TileGap = 10.dp
val ScreenEdge = 12.dp

/** Everything in the app sits on a tile. An [inverted] one is black on light, white on dark. */
@Composable
fun Tile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    inverted: Boolean = false,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tile = @Composable {
        val color = MaterialTheme.colorScheme.surfaceContainer
        val on = MaterialTheme.colorScheme.onSurface
        val inside = @Composable { Column(Modifier.fillMaxWidth().padding(padding), content = content) }
        if (onClick == null) {
            Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color, on, content = inside)
        } else {
            Surface(onClick, modifier.pressScale(enabled, pressed = 0.97f).fillMaxWidth(), enabled, MaterialTheme.shapes.medium, color, on, content = inside)
        }
    }
    if (inverted) Inverted(tile) else tile()
}

/** A scrolling column of tiles that is at least as tall as the screen, so a weighted spacer works. */
@Composable
fun TileColumn(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    edge: Dp = ScreenEdge,
    content: @Composable ColumnScope.(screenHeight: Dp) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val height = maxHeight
        val free = height - padding.calculateTopPadding() - padding.calculateBottomPadding()
        Column(
            Modifier.verticalScroll(scroll).heightIn(min = height).padding(padding).padding(start = edge, end = edge, bottom = ScreenEdge),
            verticalArrangement = Arrangement.spacedBy(TileGap),
        ) { content(free) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileTopBar(title: String, onBack: () -> Unit, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        navigationIcon = {
            RoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack, Modifier.padding(start = 8.dp, end = 10.dp))
        },
        actions = actions,
    )
}

/** A round button that sits straight on the page. */
@Composable
fun RoundButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.pressScale(pressed = 0.88f).size(44.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Icon(icon, description, Modifier.size(22.dp)) }
}

/** The accent arrow: where to tap to go on. At most one on a screen. */
@Composable
fun GoArrow(size: Dp = 56.dp, enabled: Boolean = true, color: Color = Accent, onColor: Color = OnAccent) {
    val back by animateColorAsState(if (enabled) color else MaterialTheme.colorScheme.surfaceVariant, tween(250), label = "go")
    val on by animateColorAsState(if (enabled) onColor else MaterialTheme.colorScheme.onSurfaceVariant, tween(250), label = "goIcon")
    Box(Modifier.size(size).background(back, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(size * 0.46f), tint = on)
    }
}

/** A screen's main button: solid ink, with the accent arrow at its end. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        modifier = modifier.pressScale(enabled, pressed = 0.97f).fillMaxWidth(),
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Row(Modifier.heightIn(min = 64.dp).padding(start = 26.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            val look = LocalLook.current
            Inverted { GoArrow(48.dp, enabled, look.buttonArrow, look.onButtonArrow) }
        }
    }
}

/** A tile with an icon over a word, for a row of equal actions. */
@Composable
fun ActionTile(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val ink by animateColorAsState(MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f), tween(200), label = "action")
    Surface(
        onClick = onClick,
        modifier = modifier.pressScale(enabled),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = ink,
    ) {
        Column(
            Modifier.heightIn(min = 68.dp).padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Picks one of a few options; the solid pill glides to the chosen one. */
@Composable
fun <T> PillPicker(options: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    val at = animateFloatAsState(
        options.indexOf(selected).coerceAtLeast(0).toFloat(),
        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "pill",
    )
    val ink = MaterialTheme.colorScheme.primary
    Row(
        modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .padding(4.dp)
            .drawBehind {
                val w = size.width / options.size
                drawRoundRect(ink, Offset(at.value * w, 0f), Size(w, size.height), CornerRadius(size.height / 2))
            }
            .selectableGroup(),
    ) {
        options.forEach { option ->
            val on = option == selected
            val color by animateColorAsState(
                if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, tween(220), label = "pillText",
            )
            Box(
                Modifier.weight(1f).clip(CircleShape).selectable(on, role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 44.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(option), color = color, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A small label that cannot be tapped. */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium,
    )
}

/** Work going on right now, in the accent. Without a [progress] the bar moves back and forth. */
@Composable
fun LiveBar(progress: Float?, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    if (progress == null) {
        LinearProgressIndicator(modifier.fillMaxWidth(), color = Accent, trackColor = track, gapSize = 0.dp)
    } else {
        val shown by animateFloatAsState(progress, tween(400), label = "live")
        LinearProgressIndicator({ shown }, modifier.fillMaxWidth(), color = Accent, trackColor = track, gapSize = 0.dp, drawStopIndicator = {})
    }
}

/**
 * How good a move was, in chess notation. The heavier the mark, the worse the move: a ring for
 * a good one, solid ink for a blunder. The classic style colours them green to red.
 */
@Composable
fun MoveMark(cls: MoveClass?, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    val c = MaterialTheme.colorScheme
    val quality = LocalLook.current.quality
    val tint = quality?.let {
        when (cls) {
            MoveClass.BEST -> it.best
            MoveClass.GOOD -> it.good
            MoveClass.INACCURACY -> it.inaccuracy
            MoveClass.MISTAKE -> it.mistake
            MoveClass.BLUNDER -> it.blunder
            null -> null
        }
    }
    val (back, on) = if (tint != null) {
        if (cls == MoveClass.BEST || cls == MoveClass.GOOD) Color.Transparent to tint
        else tint to if (tint.luminance() > 0.25f) Color.Black else Color.White
    } else when (cls) {
        MoveClass.BLUNDER -> c.primary to c.onPrimary
        MoveClass.MISTAKE -> c.onSurfaceVariant to c.surfaceContainer
        MoveClass.INACCURACY -> c.outlineVariant to c.onSurface
        else -> Color.Transparent to c.onSurface
    }
    val ring = if (cls == MoveClass.BEST) tint ?: c.onSurface else if (cls == MoveClass.GOOD) tint ?: c.outline else Color.Transparent
    Box(
        modifier.size(size).background(back, CircleShape).border(1.5.dp, ring, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        when (cls) {
            MoveClass.BEST -> Icon(Icons.Filled.Check, null, Modifier.size(size * 0.62f), tint = on)
            MoveClass.GOOD -> Box(Modifier.size(size * 0.22f).background(tint ?: c.outline, CircleShape))
            MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER -> Text(
                when (cls) { MoveClass.INACCURACY -> "?!"; MoveClass.MISTAKE -> "?"; else -> "??" },
                color = on, fontSize = 13.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold,
            )
            null -> Unit
        }
    }
}
