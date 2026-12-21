package com.improvechess.analysis

import androidx.annotation.StringRes
import com.improvechess.R

/**
 * Why a move went wrong, phrased as a skill to learn. [study] says what to learn and
 * [practice] gives one concrete exercise; both are shown on the Coach screen. All four are
 * string resources (see res/values/strings.xml, "Weaknesses").
 */
enum class Weakness(
    @StringRes val title: Int,
    @StringRes val skill: Int,
    @StringRes val study: Int,
    @StringRes val practice: Int,
) {
    HUNG_PIECE(R.string.w_hung_piece_title, R.string.w_hung_piece_skill, R.string.w_hung_piece_study, R.string.w_hung_piece_practice),
    MISSED_FREE_CAPTURE(R.string.w_free_capture_title, R.string.w_free_capture_skill, R.string.w_free_capture_study, R.string.w_free_capture_practice),
    MISSED_FORK(R.string.w_fork_title, R.string.w_fork_skill, R.string.w_fork_study, R.string.w_fork_practice),
    MISSED_PIN(R.string.w_pin_title, R.string.w_pin_skill, R.string.w_pin_study, R.string.w_pin_practice),
    MISSED_SKEWER(R.string.w_skewer_title, R.string.w_skewer_skill, R.string.w_skewer_study, R.string.w_skewer_practice),
    MISSED_MATE(R.string.w_missed_mate_title, R.string.w_missed_mate_skill, R.string.w_missed_mate_study, R.string.w_missed_mate_practice),
    ALLOWED_MATE(R.string.w_allowed_mate_title, R.string.w_allowed_mate_skill, R.string.w_allowed_mate_study, R.string.w_allowed_mate_practice),
    SAME_PIECE_TWICE(R.string.w_same_piece_title, R.string.w_same_piece_skill, R.string.w_same_piece_study, R.string.w_same_piece_practice),
    LATE_CASTLING(R.string.w_late_castling_title, R.string.w_late_castling_skill, R.string.w_late_castling_study, R.string.w_late_castling_practice),
    UNDEVELOPED_PIECES(R.string.w_undeveloped_title, R.string.w_undeveloped_skill, R.string.w_undeveloped_study, R.string.w_undeveloped_practice),
    EARLY_QUEEN(R.string.w_early_queen_title, R.string.w_early_queen_skill, R.string.w_early_queen_study, R.string.w_early_queen_practice),
    BAD_TRADE_WHEN_BEHIND(R.string.w_bad_trade_title, R.string.w_bad_trade_skill, R.string.w_bad_trade_study, R.string.w_bad_trade_practice),
    PAWN_STRUCTURE(R.string.w_pawns_title, R.string.w_pawns_skill, R.string.w_pawns_study, R.string.w_pawns_practice),
    FAILED_TO_CONVERT(R.string.w_convert_title, R.string.w_convert_skill, R.string.w_convert_study, R.string.w_convert_practice),
    PASSIVE_KING_ENDGAME(R.string.w_passive_king_title, R.string.w_passive_king_skill, R.string.w_passive_king_study, R.string.w_passive_king_practice),
    TOO_FAST(R.string.w_too_fast_title, R.string.w_too_fast_skill, R.string.w_too_fast_study, R.string.w_too_fast_practice),
    CALCULATION(R.string.w_calculation_title, R.string.w_calculation_skill, R.string.w_calculation_study, R.string.w_calculation_practice);

    /**
     * Tactical tags explain why a move lost material or the game. Situational tags (late
     * castling, development, pawn structure, ...) describe the circumstances; when a move has a
     * tactical tag its cost goes to the tactical tags only, so each move is counted once.
     */
    val tactical: Boolean get() = this in TACTICAL

    companion object {
        val TACTICAL = setOf(
            HUNG_PIECE, MISSED_FREE_CAPTURE, MISSED_FORK, MISSED_PIN, MISSED_SKEWER,
            MISSED_MATE, ALLOWED_MATE, CALCULATION,
        )
    }
}
