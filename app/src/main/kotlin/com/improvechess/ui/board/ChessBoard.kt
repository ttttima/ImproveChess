package com.improvechess.ui.board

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
import androidx.compose.ui.draw.scale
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
 * @param lastMove UCI of the move that led to [fen]; highlighted and animated.
 * @param arrows UCI moves drawn as arrows with a colour (review, and the optional last-moves trail).
 */
@Composable
fun ChessBoard(
    fen: String,
    flipped: Boolean,
    modifier: Modifier = Modifier,
    lastMove: String? = null,
    selected: Int? = null,
    legalTargets: Set<Int> = emptySet(),
    checkSquare: Int? = null,
    arrows: List<Pair<String, Color>> = emptyList(),
    /** Thickness of [arrows] relative to the default; below 1 draws slimmer lines. */
    arrowWidth: Float = 1f,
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
    // Moves made by dragging are not animated again once dropped.
    var droppedMove by remember { mutableStateOf<String?>(null) }

    val progress = remember { Animatable(1f) }
    LaunchedEffect(fen) {
        if (lastMove != null && droppedMove?.let { lastMove.startsWith(it) } != true) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
        droppedMove = null
    }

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
                        if (from != null && to != null && to != from) {
                            droppedMove = Pos.squareName(from) + Pos.squareName(to)
                            dragMove(from, to)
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
                    drawRect(BoardColors.LastMove, topLeft(Pos.squareOf(it)), Size(sq, sq))
                }
            }
            selected?.let { drawRect(BoardColors.Selected, topLeft(it), Size(sq, sq)) }
            checkSquare?.let { s ->
                val c = topLeft(s) + Offset(sq / 2, sq / 2)
                drawCircle(
                    Brush.radialGradient(
                        listOf(BoardColors.Check, BoardColors.Check.copy(alpha = 0.6f), Color.Transparent),
                        center = c, radius = sq * 0.6f,
                    ),
                    radius = sq * 0.6f, center = c,
                )
            }
            // Coordinates on the edge squares, in the opposite square colour.
            val style = TextStyle(fontSize = (sq / 5.2f).toSp(), fontWeight = FontWeight.SemiBold)
            for (i in 0..7) {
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
            for (t in legalTargets) {
                val c = topLeft(t) + Offset(sq / 2, sq / 2)
                if (pos.isEmpty(t)) drawCircle(BoardColors.MoveDot, radius = sq * 0.16f, center = c)
                else drawCircle(BoardColors.MoveDot, radius = sq * 0.44f, center = c, style = Stroke(width = sq * 0.09f))
            }
        }

        // Animation: the moved piece (and the rook when castling) slides from its origin.
        val anim = progress.value
        val slides = HashMap<Int, Int>() // destination -> origin
        if (anim < 1f && lastMove != null) {
            val from = Pos.squareOf(lastMove.substring(0, 2))
            val to = Pos.squareOf(lastMove.substring(2, 4))
            slides[to] = from
            val p = pos[to]
            if (p.lowercaseChar() == 'k' && kotlin.math.abs(Pos.file(to) - Pos.file(from)) == 2) {
                val r = Pos.rank(to) * 8
                if (Pos.file(to) == 6) slides[r + 5] = r + 7 else slides[r + 3] = r
            }
        }

        for (s in 0 until 64) {
            if (pos.isEmpty(s)) continue
            val p = pos[s]
            val dragging = dragFrom == s
            val target = topLeft(s)
            val o = when {
                dragging -> dragPos - Offset(sq / 2, sq / 2)
                slides.containsKey(s) -> {
                    val start = topLeft(slides.getValue(s))
                    start + (target - start) * anim
                }
                else -> target
            }
            Image(
                painter = painterResource(pieceDrawable(p)),
                contentDescription = stringResource(R.string.piece_on_square, pieceName(p), Pos.squareName(s)),
                modifier = Modifier
                    .zIndex(if (dragging) 2f else if (slides.containsKey(s)) 1f else 0f)
                    .offset { IntOffset(o.x.roundToInt(), o.y.roundToInt()) }
                    .size(sqDp)
                    .scale(if (dragging) 1.25f else 1f),
            )
        }

        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize().zIndex(3f)) {
                arrows.forEach { (uci, color) ->
                    if (uci.length >= 4) {
                        val a = topLeft(Pos.squareOf(uci.substring(0, 2))) + Offset(sq / 2, sq / 2)
                        val b = topLeft(Pos.squareOf(uci.substring(2, 4))) + Offset(sq / 2, sq / 2)
                        drawArrow(a, b, color, sq, arrowWidth)
                    }
                }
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
