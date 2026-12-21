package com.improvechess.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Shared timing, so every movement in the app feels like the same material. */
object Motion {
    /** Starts fast and lands softly: for things arriving on screen. */
    val Arrive = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Close to linear, so a page dragged by the back gesture stays under the finger. */
    val Follow = CubicBezierEasing(0.25f, 0.35f, 0.6f, 1f)
}

/**
 * A screen as a sheet of paper: while it moves it has rounded corners and a soft shadow, both
 * of which melt away as it settles. Driven by the navigation transition, so the back gesture
 * scrubs it too.
 */
@Composable
fun AnimatedVisibilityScope.Page(content: @Composable () -> Unit) {
    val edge = MaterialTheme.colorScheme.outline
    val away by transition.animateFloat({ tween(300) }, label = "page") { if (it == EnterExitState.Visible) 0f else 1f }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            // Rounds quickly at the start of the gesture, then holds.
            val lift = (away * 5f).coerceIn(0f, 1f)
            if (lift > 0f) {
                shape = RoundedCornerShape(32.dp.toPx() * lift)
                clip = true
                shadowElevation = 16.dp.toPx() * lift
            }
        }.drawWithContent {
            drawContent()
            // A hairline keeps the edge visible on the dark theme, where shadows do not show.
            val lift = (away * 5f).coerceIn(0f, 1f)
            if (lift > 0f) {
                drawRoundRect(edge, cornerRadius = CornerRadius(32.dp.toPx() * lift), style = Stroke(2.dp.toPx()), alpha = 0.5f * lift)
            }
        },
    ) { content() }
}

/** Sinks slightly under the finger and springs back on release. Does not consume the touch. */
@Composable
fun Modifier.pressScale(enabled: Boolean = true, pressed: Float = 0.96f): Modifier {
    var down by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(
        if (down && enabled) pressed else 1f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return this
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                down = true
                try { waitForUpOrCancellation(PointerEventPass.Initial) } finally { down = false }
            }
        }
}

/** Fades and rises into place once, a beat later for each [index]; not repeated when coming back. */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    var shown by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown) {
            p.animateTo(1f, tween(380, delayMillis = index.coerceIn(0, 8) * 45, easing = Motion.Arrive))
            shown = true
        }
    }
    return graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 18.dp.toPx() }
}

/** Pops in with a small overshoot. */
@Composable
fun Modifier.popIn(): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
    return graphicsLayer { scaleX = p.value; scaleY = p.value; alpha = p.value.coerceIn(0f, 1f) }
}

/** Draws bars and charts in from the left, once. */
@Composable
fun Modifier.drawIn(durationMs: Int = 700): Modifier {
    var shown by rememberSaveable { mutableStateOf(false) }
    val p = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown) { p.animateTo(1f, tween(durationMs, delayMillis = 150, easing = Motion.Arrive)); shown = true }
    }
    return drawWithContent {
        if (p.value >= 1f) drawContent() else clipRect(right = size.width * p.value) { this@drawWithContent.drawContent() }
    }
}
