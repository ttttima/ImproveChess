package com.improvechess.engine

/**
 * How strong the bot plays at one level. Tune [BotLevels.TABLE]: it is the only place
 * that maps the 1-10 slider to engine settings.
 *
 * @param skill Stockfish "Skill Level" (0..20).
 * @param depth hard depth cap per move.
 * @param moveTimeMs time cap per move (whichever of depth / time is hit first).
 * @param humanErrorChance probability (0..1) of deliberately choosing a weaker but natural move.
 * @param humanErrorMaxCp the weaker move may lose at most this many centipawns versus the best.
 * @param multiPv how many candidate lines to ask for (needed for the weaker-move choice).
 */
data class BotLevel(
    val level: Int,
    val label: String,
    val skill: Int,
    val depth: Int,
    val moveTimeMs: Long,
    val humanErrorChance: Double,
    val humanErrorMaxCp: Int,
    val multiPv: Int,
) {
    val limits: SearchLimits get() = SearchLimits(depth = depth, moveTimeMs = moveTimeMs)
}

object BotLevels {
    //                 level label          skill depth  ms   err%  maxCp multiPv
    val TABLE: List<BotLevel> = listOf(
        BotLevel(1, "Beginner",        0,  1,   50, 0.35, 400, 5),
        BotLevel(2, "Novice",          1,  2,   80, 0.25, 280, 5),
        BotLevel(3, "Casual",          3,  3,  120, 0.15, 180, 4),
        BotLevel(4, "Club starter",    5,  5,  150, 0.0,    0, 1),
        BotLevel(5, "Club player",     8,  6,  250, 0.0,    0, 1),
        BotLevel(6, "Strong club",    10,  8,  350, 0.0,    0, 1),
        BotLevel(7, "Expert",         13, 10,  500, 0.0,    0, 1),
        BotLevel(8, "Candidate master", 16, 12, 700, 0.0,   0, 1),
        BotLevel(9, "Master",         18, 16, 1000, 0.0,    0, 1),
        BotLevel(10, "Full strength", 20, 22, 1500, 0.0,    0, 1),
    )

    const val MIN = 1
    const val MAX = 10

    fun forLevel(level: Int): BotLevel = TABLE[level.coerceIn(MIN, MAX) - 1]

    /** Stored as the game's level when the bot adapts to the user's own move quality. */
    const val ADAPTIVE = 0

    /** Search settings for the adaptive bot: strong enough to rank candidates, many lines to choose from. */
    val ADAPTIVE_LIMITS = SearchLimits(depth = 10, moveTimeMs = 400)
    /** Candidate lines: few for precise moves (deeper search), many when copying a big mistake. */
    const val ADAPTIVE_MULTIPV_PRECISE = 6
    const val ADAPTIVE_MULTIPV_WIDE = 16
    const val ADAPTIVE_WIDE_FROM_CP = 150

    fun isAdaptive(level: Int) = level == ADAPTIVE

    /** "level 5" or "Adaptive", for sentences such as "You vs level 5". */
    fun name(level: Int) = if (isAdaptive(level)) "Adaptive" else "level $level"

    fun label(level: Int) = if (isAdaptive(level)) "Plays like you" else forLevel(level).label

    /** Full-strength settings used by post-game analysis. */
    val ANALYSIS_LIMITS = SearchLimits(depth = 18, moveTimeMs = 900)
}
