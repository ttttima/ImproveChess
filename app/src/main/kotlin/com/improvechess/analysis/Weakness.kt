package com.improvechess.analysis

/**
 * Why a move went wrong, phrased as a skill to learn. [study] says what to learn and
 * [practice] gives one concrete exercise; both are shown on the Coach screen.
 */
enum class Weakness(
    val title: String,
    val skill: String,
    val study: String,
    val practice: String,
) {
    HUNG_PIECE(
        title = "Leaving pieces undefended",
        skill = "Piece safety",
        study = "Before every move, check which of your pieces are attacked and which are defended. " +
            "A piece that is attacked more times than it is defended, or attacked by something cheaper, is in danger.",
        practice = "For your next 10 games, say \"what does my move leave hanging?\" before touching a piece. " +
            "Solve 15 \"hanging piece\" puzzles a day for a week.",
    ),
    MISSED_FREE_CAPTURE(
        title = "Missing free material",
        skill = "Spotting loose pieces",
        study = "Scan the board for your opponent's undefended pieces and for pieces you can win with a cheaper attacker. " +
            "Free material is the simplest advantage in chess.",
        practice = "At the start of each of your turns, list every capture you have and ask whether it wins material. " +
            "Do 10 \"win material\" puzzles a day.",
    ),
    MISSED_FORK(
        title = "Missing forks",
        skill = "Double attacks",
        study = "A fork attacks two targets at once so your opponent can only save one. Knights, pawns and queens fork most often; " +
            "look for undefended pieces and a king that can be checked at the same time.",
        practice = "Solve 15 fork puzzles daily for two weeks. In games, look for squares that hit two of your opponent's pieces.",
    ),
    MISSED_PIN(
        title = "Missing pins",
        skill = "Pins",
        study = "A pin attacks a piece that cannot move without exposing something more valuable behind it. " +
            "Look for enemy pieces lined up with their king or queen on a file, rank or diagonal.",
        practice = "Do a themed set of 30 pin puzzles. In your games, note every time two enemy pieces share a line.",
    ),
    MISSED_SKEWER(
        title = "Missing skewers",
        skill = "Skewers",
        study = "A skewer attacks a valuable piece (often the king) that must move and expose a piece behind it. " +
            "It is a pin in reverse: watch for enemy king or queen lined up in front of another piece.",
        practice = "Solve 20 skewer puzzles. Practise rook and bishop endgames where skewers decide the game.",
    ),
    MISSED_MATE(
        title = "Missing checkmates",
        skill = "Finishing the game",
        study = "When you are attacking, look at every check first. Learn the basic mating patterns: back-rank mate, " +
            "smothered mate, the queen-and-king mate and mates with two rooks.",
        practice = "Solve 10 mate-in-1 and 10 mate-in-2 puzzles daily. Always check all forcing moves (checks, captures, threats) first.",
    ),
    ALLOWED_MATE(
        title = "Allowing checkmate",
        skill = "King safety",
        study = "Before each move, ask what your opponent's checks would be afterwards. Watch your back rank and " +
            "the squares around your king, especially when enemy queens and rooks are near.",
        practice = "Make \"what are their checks?\" part of your move routine. Practise defending: solve \"defend against mate\" puzzles.",
    ),
    SAME_PIECE_TWICE(
        title = "Moving the same piece twice in the opening",
        skill = "Opening development",
        study = "In the opening every move should bring a new piece into play. Moving one piece repeatedly gives your " +
            "opponent free development time.",
        practice = "Play 5 games where you aim to develop all knights and bishops and castle within the first 8 moves.",
    ),
    LATE_CASTLING(
        title = "Castling late or not at all",
        skill = "King safety in the opening",
        study = "A king left in the centre gets attacked once the position opens. Castle early, usually by move 8-10, " +
            "unless there is a clear reason not to.",
        practice = "Make castling a goal in your next 10 games and note the move number you castled. Aim for before move 10.",
    ),
    UNDEVELOPED_PIECES(
        title = "Leaving pieces undeveloped",
        skill = "Piece activity",
        study = "Pieces on their starting squares do not take part in the fight. By move 12 all knights and bishops " +
            "should normally be developed, and your rooks connected.",
        practice = "After the opening, count your undeveloped minor pieces each move. Aim for zero by move 12.",
    ),
    EARLY_QUEEN(
        title = "Bringing the queen out too early",
        skill = "Opening principles",
        study = "An early queen gets chased by minor pieces, and each chase gains your opponent time. Develop knights and " +
            "bishops first; the queen usually comes out after castling.",
        practice = "For your next 10 games, do not move your queen before move 6 unless it wins material.",
    ),
    BAD_TRADE_WHEN_BEHIND(
        title = "Trading pieces when behind",
        skill = "Trading decisions",
        study = "When you are behind in material, each trade makes the opponent's extra material count more. " +
            "Keep pieces on the board and look for activity and counterplay.",
        practice = "Replay your lost games and mark every trade. Ask: \"was I ahead or behind when I traded?\"",
    ),
    PAWN_STRUCTURE(
        title = "Damaging your pawn structure",
        skill = "Pawn structure",
        study = "Doubled and isolated pawns are long-term weaknesses that are hard to defend in endgames. " +
            "Before a pawn move or pawn capture, think about which pawns will be left without neighbours.",
        practice = "Study 3 annotated games about pawn structure (isolated queen pawn, doubled pawns). Before each pawn move, ask what weakness it leaves.",
    ),
    FAILED_TO_CONVERT(
        title = "Not converting winning positions",
        skill = "Converting an advantage",
        study = "When you are ahead, simplify: trade pieces (not pawns), remove your opponent's counterplay and play safe, " +
            "forcing moves. Avoid needless complications.",
        practice = "Play winning positions out against the bot at a higher level (for example a queen up). Practise basic endgames until they are automatic.",
    ),
    PASSIVE_KING_ENDGAME(
        title = "Passive king in the endgame",
        skill = "Endgame king activity",
        study = "In the endgame the king is a strong piece. Once queens are off, bring it towards the centre and in front of your pawns.",
        practice = "Practise king-and-pawn endgames (opposition, key squares) for 15 minutes a day for a week.",
    ),
    TOO_FAST(
        title = "Moving too fast in critical moments",
        skill = "Time management",
        study = "Some positions decide the game: when there is only one good move or the tension is high. Those are the moves that deserve your time.",
        practice = "Before every capture, check and sharp position, stop and count to ten. Compare your think times in Review afterwards.",
    ),
    CALCULATION(
        title = "Calculation slips",
        skill = "Calculation and visualisation",
        study = "Some mistakes come from not seeing your opponent's best reply. Train yourself to look one move deeper: " +
            "\"if I play this, what is their most forcing answer?\"",
        practice = "Solve puzzles without moving the pieces until you have seen the whole line. Start with 2-3 move combinations.",
    );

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
