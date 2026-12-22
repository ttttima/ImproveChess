package com.improvechess.ui.board

import com.improvechess.ui.popIn
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.Spring
import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.improvechess.R
import com.improvechess.chess.Pos
import com.improvechess.ui.theme.BoardColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@DrawableRes
fun pieceDrawable(p: Char): Int = when (p) {
    'K' -> R.drawable.piece_wk
    'Q' -> R.drawable.piece_wq
    'R' -> R.drawable.piece_wr
    'B' -> R.drawable.piece_wb
    'N' -> R.drawable.piece_wn
    'P' -> R.drawable.piece_wp
    'k' -> R.drawable.piece_bk
    'q' -> R.drawable.piece_bq
    'r' -> R.drawable.piece_br
    'b' -> R.drawable.piece_bb
    'n' -> R.drawable.piece_bn
    else -> R.drawable.piece_bp
}

/** "white knight", in the app's language, for screen readers. */
@Composable
fun pieceName(p: Char): String = stringResource(
    when (p) {
        'K' -> R.string.piece_white_king; 'Q' -> R.string.piece_white_queen; 'R' -> R.string.piece_white_rook
        'B' -> R.string.piece_white_bishop; 'N' -> R.string.piece_white_knight; 'P' -> R.string.piece_white_pawn
        'k' -> R.string.piece_black_king; 'q' -> R.string.piece_black_queen; 'r' -> R.string.piece_black_rook
        'b' -> R.string.piece_black_bishop; 'n' -> R.string.piece_black_knight; else -> R.string.piece_black_pawn
    }
)

/**
 * A chess board. Stateless: the caller owns selection and moves.
 *
 * Any change of [fen] is animated (see [BoardDiff]): moves, takebacks, stepping back and forth.
 *
 * @param lastMove UCI of the move that led to [fen]; highlighted.
 * @param animate false while the first position is still loading, so it appears in place.
 * @param arrows UCI moves drawn as arrows with a colour (review, and looking back at recent moves).
 * @param captured a taken piece shown as a small badge on the corner of a square.
 * @param coordinates letters and numbers on the edge squares; off for a small preview.
 */
@Composable
fun ChessBoard(
    fen: String,
    flipped: Boolean,
    modifier: Modifier = Modifier,
    lastMove: String? = null,
    lastMoveColor: Color = BoardColors.LastMove,
    selected: Int? = null,
    legalTargets: Set<Int> = emptySet(),
    checkSquare: Int? = null,
    arrows: List<Pair<String, Color>> = emptyList(),
    captured: Pair<Int, Char>? = null,
    /** Thickness of [arrows] relative to the default; below 1 draws slimmer lines. */
    arrowWidth: Float = 1f,
    animate: Boolean = true,
    coordinates: Boolean = true,
    interactive: Boolean = false,
    canDragFrom: (Int) -> Boolean = { false },
    onSquareTap: (Int) -> Unit = {},
    onDragStart: (Int) -> Unit = {},
    onDragMove: (from: Int, to: Int) -> Unit = { _, _ -> },
) {
    val pos = remember(fen) { Pos.fromFen(fen) }
    val textMeasurer = rememberTextMeasurer()
    val boardDescription = stringResource(R.string.board_description)
    val tap by rememberUpdatedState(onSquareTap)
    val dragStart by rememberUpdatedState(onDragStart)
    val dragMove by rememberUpdatedState(onDragMove)
    val canDrag by rememberUpdatedState(canDragFrom)

    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    // A dropped piece: springs home, unless the move is accepted and carries it on from there.
    var release by remember { mutableStateOf<Release?>(null) }
    val scope = rememberCoroutineScope()

    // Created during composition so the first frame of a new position already starts from the old one.
    val previous = remember { Previous() }
    val move = remember(fen) {
        val old = previous.pos
        val diff = if (old == null || !previous.animate || !animate) BoardDiff.NONE else BoardDiff.of(old, pos)
        val dropped = release?.takeIf { it.square in diff.slides.values }
        previous.pos = pos
        MoveAnim(diff, dropped?.square, dropped?.at?.value)
    }
    SideEffect { previous.animate = animate }
    LaunchedEffect(move) {
        release = null
        move.progress.animateTo(1f, tween(move.durationMs, easing = FastOutSlowInEasing))
    }

    // Move dots grow in when a piece is picked and fade out when it is put down.
    var dots by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    val dotSize = remember { Animatable(0f) }
    LaunchedEffect(legalTargets) {
        if (legalTargets.isNotEmpty()) {
            dots = legalTargets.associateWith { !pos.isEmpty(it) }
            dotSize.snapTo(0.4f)
            dotSize.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
        } else {
            dotSize.animateTo(0f, tween(120))
        }
    }
    val checkGlow = animateFloatAsState(if (checkSquare != null) 1f else 0f, tween(350), label = "check")

    // Arrows that were not there before are drawn from tail to head.
    val arrowKeys = arrows.map { it.first }
    val arrowAnim = remember(arrowKeys) {
        ArrowAnim(arrowKeys.toSet() - previous.arrows).also { previous.arrows = arrowKeys.toSet() }
    }
    LaunchedEffect(arrowAnim) { arrowAnim.progress.animateTo(1f, tween(320, delayMillis = 60, easing = FastOutSlowInEasing)) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = boardDescription },
    ) {
        val boardPx = constraints.maxWidth.toFloat()
        val sq = boardPx / 8f
        val density = LocalDensity.current
        val sqDp = with(density) { sq.toDp() }

        fun squareAt(o: Offset): Int? {
            val col = (o.x / sq).toInt()
            val row = (o.y / sq).toInt()
            if (col !in 0..7 || row !in 0..7) return null
            return if (!flipped) (7 - row) * 8 + col else row * 8 + (7 - col)
        }
        fun topLeft(s: Int): Offset {
            val f = Pos.file(s)
            val r = Pos.rank(s)
            val col = if (!flipped) f else 7 - f
            val row = if (!flipped) 7 - r else r
            return Offset(col * sq, row * sq)
        }

        val gestures = if (interactive) Modifier
            .pointerInput(flipped, sq) {
                detectTapGestures { o -> squareAt(o)?.let { tap(it) } }
            }
            .pointerInput(flipped, sq) {
                detectDragGestures(
                    onDragStart = { o ->
                        val s = squareAt(o)
                        if (s != null && canDrag(s)) {
                            dragFrom = s
                            dragPos = o
                            dragStart(s)
                        }
                    },
                    onDrag = { change, amount ->
                        if (dragFrom != null) {
                            change.consume()
                            dragPos += amount
                        }
                    },
                    onDragEnd = {
                        val from = dragFrom
                        val to = squareAt(dragPos)
                        dragFrom = null
                        if (from != null) {
                            val r = Release(from, dragPos - Offset(sq / 2, sq / 2))
                            release = r
                            scope.launch {
                                r.at.animateTo(topLeft(from), spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
                                if (release === r) release = null
                            }
                            if (to != null && to != from) dragMove(from, to)
                        }
                    },
                    onDragCancel = { dragFrom = null },
                )
            } else Modifier

        Canvas(Modifier.fillMaxSize().then(gestures)) {
            for (s in 0 until 64) {
                val light = (Pos.file(s) + Pos.rank(s)) % 2 == 1
                val tl = topLeft(s)
                drawRect(if (light) BoardColors.Light else BoardColors.Dark, tl, Size(sq, sq))
            }
            lastMove?.let { m ->
                listOf(m.substring(0, 2), m.substring(2, 4)).forEach {
                    drawRect(lastMoveColor, topLeft(Pos.squareOf(it)), Size(sq, sq), alpha = move.progress.value)
                }
            }
            fun ring(s: Int) {
                val w = sq * 0.07f
                drawRect(BoardColors.Selected, topLeft(s) + Offset(w / 2, w / 2), Size(sq - w, sq - w), style = Stroke(w))
            }
            selected?.let { ring(it) }
            // So does the legal square under a dragged piece.
            if (dragFrom != null) squareAt(dragPos)?.takeIf { it in legalTargets }?.let {
                ring(it)
            }
            checkSquare?.let { s ->
                val c = topLeft(s) + Offset(sq / 2, sq / 2)
                drawCircle(
                    Brush.radialGradient(
                        listOf(BoardColors.Check, BoardColors.Check.copy(alpha = 0.6f), Color.Transparent),
                        center = c, radius = sq * 0.6f,
                    ),
                    radius = sq * 0.6f * (0.7f + 0.3f * checkGlow.value), center = c, alpha = checkGlow.value,
                )
            }
            // Coordinates on the edge squares, in the opposite square colour.
            val style = TextStyle(fontSize = (sq / 5.2f).toSp(), fontWeight = FontWeight.SemiBold)
            if (coordinates) for (i in 0..7) {
                // Bottom row, i-th column from the left; left column, i-th row from the bottom.
                val bottomSq = if (!flipped) i else 63 - i
                val fileLight = (Pos.file(bottomSq) + Pos.rank(bottomSq)) % 2 == 1
                val fileLabel = "${'a' + Pos.file(bottomSq)}"
                val ft = textMeasurer.measure(fileLabel, style.copy(color = if (fileLight) BoardColors.Dark else BoardColors.Light))
                val tl = topLeft(bottomSq)
                drawText(ft, topLeft = Offset(tl.x + sq - ft.size.width - sq * 0.06f, tl.y + sq - ft.size.height))

                val leftSq = if (!flipped) i * 8 else (7 - i) * 8 + 7
                val rankLight = (Pos.file(leftSq) + Pos.rank(leftSq)) % 2 == 1
                val rt = textMeasurer.measure("${'1' + Pos.rank(leftSq)}", style.copy(color = if (rankLight) BoardColors.Dark else BoardColors.Light))
                val ltl = topLeft(leftSq)
                drawText(rt, topLeft = Offset(ltl.x + sq * 0.06f, ltl.y + sq * 0.02f))
            }
            val grow = dotSize.value
            if (grow > 0f) for ((t, capture) in dots) {
                val c = topLeft(t) + Offset(sq / 2, sq / 2)
                val a = grow.coerceIn(0f, 1f)
                if (!capture) drawCircle(BoardColors.MoveDot, radius = sq * 0.16f * grow, center = c, alpha = a)
                else drawCircle(BoardColors.MoveDot, radius = sq * 0.44f * (0.8f + 0.2f * grow), center = c, style = Stroke(width = sq * 0.09f), alpha = a)
            }
        }

        // Captured pieces shrink away as the capturing piece lands.
        if (move.progress.value < 1f) move.diff.gone.forEach { (s, p) ->
            Image(
                painter = painterResource(pieceDrawable(p)),
                contentDescription = null,
                modifier = Modifier
                    .offset { topLeft(s).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                    .size(sqDp)
                    .graphicsLayer {
                        val k = 1f - move.progress.value
                        alpha = k; scaleX = 0.7f + 0.3f * k; scaleY = 0.7f + 0.3f * k
                    },
            )
        }

        for (s in 0 until 64) {
            if (pos.isEmpty(s)) continue
            key(s) {
                val p = pos[s]
                val dragging = dragFrom == s
                val released = release?.takeIf { it.square == s }
                val from = move.diff.slides[s]
                val appeared = s in move.diff.appeared
                val lift = animateFloatAsState(
                    if (dragging) 1.3f else if (selected == s) 1.08f else 1f,
                    spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "lift",
                )
                Image(
                    painter = painterResource(pieceDrawable(p)),
                    contentDescription = stringResource(R.string.piece_on_square, pieceName(p), Pos.squareName(s)),
                    // Positions are read while placing, not composing: only the piece itself moves each frame.
                    modifier = Modifier
                        .zIndex(if (dragging || released != null) 2f else if (from != null) 1f else 0f)
                        .offset {
                            val target = topLeft(s)
                            val o = when {
                                dragging -> dragPos - Offset(sq / 2, sq / 2)
                                released != null -> released.at.value
                                from != null -> {
                                    val start = move.dropAt?.takeIf { from == move.dropFrom } ?: topLeft(from)
                                    start + (target - start) * move.progress.value
                                }
                                else -> target
                            }
                            IntOffset(o.x.roundToInt(), o.y.roundToInt())
                        }
                        .size(sqDp)
                        .graphicsLayer {
                            val dropped = if (from != null && from == move.dropFrom) 0.3f * (1f - move.progress.value) else 0f
                            scaleX = lift.value + dropped
                            scaleY = scaleX
                            alpha = if (appeared) move.progress.value else 1f
                        },
                )
            }
        }

        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize().zIndex(3f)) {
                arrows.forEach { (uci, color) ->
                    if (uci.length >= 4) {
                        val a = topLeft(Pos.squareOf(uci.substring(0, 2))) + Offset(sq / 2, sq / 2)
                        val b = topLeft(Pos.squareOf(uci.substring(2, 4))) + Offset(sq / 2, sq / 2)
                        val grown = if (uci in arrowAnim.fresh) arrowAnim.progress.value else 1f
                        if (grown > 0.02f) drawArrow(a, a + (b - a) * grown, color.copy(alpha = color.alpha * grown), sq, arrowWidth)
                    }
                }
            }
        }

        captured?.let { (square, piece) ->
            key(square, piece, arrowKeys) {
                val badge = sq * 0.52f
                Image(
                    painter = painterResource(pieceDrawable(piece)),
                    contentDescription = stringResource(R.string.trail_captured, pieceName(piece)),
                    modifier = Modifier
                        .zIndex(4f)
                        .offset {
                            // On the square's top right corner, kept inside the board.
                            val at = topLeft(square) + Offset(sq - badge * 0.7f, -badge * 0.3f)
                            IntOffset(at.x.coerceIn(0f, boardPx - badge).roundToInt(), at.y.coerceIn(0f, boardPx - badge).roundToInt())
                        }
                        .popIn()
                        .size(with(density) { badge.toDp() })
                        .background(BoardColors.Badge, CircleShape)
                        .border(1.5.dp, BoardColors.BadgeEdge, CircleShape)
                        .padding(2.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawArrow(a: Offset, b: Offset, color: Color, sq: Float, width: Float = 1f) {
    val angle = atan2(b.y - a.y, b.x - a.x)
    val head = sq * 0.38f * (0.5f + width / 2)
    val end = Offset(b.x - cos(angle) * head * 0.8f, b.y - sin(angle) * head * 0.8f)
    drawLine(color, a, end, strokeWidth = sq * 0.16f * width, cap = StrokeCap.Round)
    val path = Path().apply {
        moveTo(b.x, b.y)
        lineTo(b.x - cos(angle - 0.5f) * head, b.y - sin(angle - 0.5f) * head)
        lineTo(b.x - cos(angle + 0.5f) * head, b.y - sin(angle + 0.5f) * head)
        close()
    }
    drawPath(path, color)
}

/** What the board showed last; plain fields, only read when the position or arrows change. */
private class Previous {
    var pos: Pos? = null
    var animate = false
    var arrows: Set<String> = emptySet()
}

private class MoveAnim(val diff: BoardDiff, val dropFrom: Int?, val dropAt: Offset?) {
    val progress = Animatable(if (diff.isEmpty) 1f else 0f)
    /** Dropped pieces only settle; the rest take a little longer the further they go. */
    val durationMs: Int = if (dropFrom != null) 120 else {
        val far = diff.slides.maxOfOrNull { (to, from) ->
            maxOf(kotlin.math.abs(Pos.file(to) - Pos.file(from)), kotlin.math.abs(Pos.rank(to) - Pos.rank(from)))
        } ?: 1
        190 + 18 * far
    }
}

private class ArrowAnim(val fresh: Set<String>) {
    val progress = Animatable(if (fresh.isEmpty()) 1f else 0f)
}

private class Release(val square: Int, start: Offset) {
    val at = Animatable(start, Offset.VectorConverter)
}
