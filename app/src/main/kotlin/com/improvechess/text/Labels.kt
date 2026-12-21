package com.improvechess.text

import androidx.annotation.StringRes
import com.improvechess.R
import com.improvechess.analysis.MoveClass
import com.improvechess.analysis.Phase
import com.improvechess.chess.EndReason
import com.improvechess.engine.BotLevels

/**
 * Translated names for the enums and levels whose English `label`s stay in the domain code
 * (they are also written into exported PGN files, which stay in English).
 */
object Labels {
    @StringRes fun of(r: EndReason): Int = when (r) {
        EndReason.CHECKMATE -> R.string.end_checkmate
        EndReason.STALEMATE -> R.string.end_stalemate
        EndReason.THREEFOLD_REPETITION -> R.string.end_threefold
        EndReason.FIFTY_MOVE_RULE -> R.string.end_fifty_moves
        EndReason.INSUFFICIENT_MATERIAL -> R.string.end_insufficient
        EndReason.RESIGNATION -> R.string.end_resignation
        EndReason.DRAW_AGREED -> R.string.end_draw_agreed
    }

    @StringRes fun of(c: MoveClass): Int = when (c) {
        MoveClass.BEST -> R.string.class_best
        MoveClass.GOOD -> R.string.class_good
        MoveClass.INACCURACY -> R.string.class_inaccuracy
        MoveClass.MISTAKE -> R.string.class_mistake
        MoveClass.BLUNDER -> R.string.class_blunder
    }

    @StringRes fun of(p: Phase): Int = when (p) {
        Phase.OPENING -> R.string.phase_opening
        Phase.MIDDLEGAME -> R.string.phase_middlegame
        Phase.ENDGAME -> R.string.phase_endgame
    }

    private val LEVEL_LABELS = intArrayOf(
        R.string.bot_label_1, R.string.bot_label_2, R.string.bot_label_3, R.string.bot_label_4, R.string.bot_label_5,
        R.string.bot_label_6, R.string.bot_label_7, R.string.bot_label_8, R.string.bot_label_9, R.string.bot_label_10,
    )

    /** "Casual", "Master", ... or "Plays like you" for the adaptive bot. */
    fun botLabel(level: Int): Msg =
        if (BotLevels.isAdaptive(level)) Msg.of(R.string.bot_adaptive_label)
        else Msg.of(LEVEL_LABELS[level.coerceIn(BotLevels.MIN, BotLevels.MAX) - 1])

    /** "level 5" or "Adaptive", for sentences such as "You vs level 5". */
    fun botName(level: Int): Msg =
        if (BotLevels.isAdaptive(level)) Msg.of(R.string.bot_adaptive) else Msg.of(R.string.bot_level_n, level)

    /** "Level 5" or "Adaptive", at the start of a line. */
    fun botNameCap(level: Int): Msg =
        if (BotLevels.isAdaptive(level)) Msg.of(R.string.bot_adaptive) else Msg.of(R.string.bot_level_n_cap, level)
}
