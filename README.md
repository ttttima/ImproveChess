# ImproveChess

A calm chess app for Android: play a bot, every game is recorded, and afterwards a
coach analyses your play **across all your games** and tells you which skills to learn
next. No hints, best-move arrows or evaluation bar during a game: coaching starts only
when the game is over.

<!-- Screenshots: add images to docs/screenshots/ and link them here. -->


## Features

**Play**
- Full rules via [chesslib](https://github.com/bhlangonijr/chesslib): castling, en passant,
  promotion picker, check, checkmate, stalemate, threefold repetition, 50-move rule,
  insufficient material, resign, offer draw.
- Choose White, Black or Random, and a bot level from 1 to 10.
- **Adaptive bot** (switch on the New game screen): it reads the centipawn loss of your last
  300 analysed moves and, for each of its own moves, draws one of those losses and plays the
  Stockfish candidate (out of 8) that loses about that much. It slips and blunders about as
  often as you do, and gets stronger as you improve. Until 20 of your moves are analysed it
  uses a casual-player default.
- Tap-to-move and drag-to-move, legal-move dots, last-move and check highlights, board flips
  when you play Black, captured pieces with material difference, SAN move list, piece
  animation, optional sounds and haptics.
- Takebacks are off by default (Settings). No clocks in v1.
- An unfinished game survives the app being killed and resumes where you left it.

**Bot**
- [Stockfish 19](https://stockfishchess.org) is built from source for `arm64-v8a` and `x86_64`
  and runs as a separate process spoken to over UCI on a background thread.
- Levels are one table: [`BotLevels.kt`](app/src/main/kotlin/com/improvechess/engine/BotLevels.kt)
  (Stockfish *Skill Level*, depth cap, move time, and a "human mistake" chance for levels 1-3).
  At low levels the bot sometimes picks a weaker move from Stockfish's own candidate list,
  within a centipawn budget and preferring natural moves (captures, checks, development),
  so it plays like a weak human, not a random mover.
- Draw offers: the bot accepts when it is clearly worse (≤ −1.5) or when a long game
  (move 40+) is dead level.

**Recording**
- Every game is stored in Room: PGN, your colour, bot level, result, end reason, date, and
  think time per move (also written into the PGN as `[%emt]` comments).
- History screen with replay move by move.

**Analysis and coaching**
- After each game a WorkManager job analyses it offline with Stockfish at full strength
  (depth 18 / 0.9 s per position): evaluation before and after each of your moves.
- Per move: centipawn loss, classification (best, good, inaccuracy, mistake, blunder) and
  game phase (opening, middlegame, endgame).
- Rule-based detectors tag *why* a move went wrong: left a piece undefended, missed a free
  capture, missed fork / pin / skewer, missed mate in 1-3, allowed mate, same piece twice in
  the opening, late or no castling, undeveloped pieces after move 12, early queen sortie, bad
  trade when behind, pawn-structure damage, failed to convert a winning position, passive king
  in the endgame, moved too fast on a critical move. Serious mistakes that no rule explains are
  tagged as calculation slips.
- Review screen: accuracy, evaluation graph, and key moments you can step through with what
  you played, what was better and the reason.
- Coach screen across all games: top 3 weaknesses ranked by how much evaluation they cost,
  accuracy by phase, results by colour and by bot level, an accuracy trend, and for each
  weakness a plain-language explanation of what to study plus a concrete practice exercise.
  It suggests raising the bot level when you keep winning and lowering it when you keep losing.
- Text generation sits behind `CoachSummaryProvider`; v1 ships an offline rule-based
  implementation, so an LLM-written summary can be added later without touching the analysis.
  No network or API keys are needed.

## Build

Requirements: JDK 17+ (21 recommended), Android SDK with platform **37.2**, NDK
**29.0.14206865** and CMake **3.31.6** (Gradle installs missing SDK parts if licenses are accepted).

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

The first build downloads the Stockfish neural network (`nn-1a298aa575a0.nnue`, ~98 MB) from
`tests.stockfishchess.org`, checks its SHA-256 and caches it in `.nnue-cache/` (git-ignored).

CI (`.github/workflows/android.yml`) runs the unit tests and builds a debug APK on every push
(downloadable as a workflow artifact). Pushing a tag like `v1.0.0` also builds a release APK and
attaches it to a GitHub release.

## Project layout

```
app/src/main/cpp/            Stockfish 19 source + CMakeLists (built as an executable)
app/src/main/kotlin/com/improvechess/
  chess/                     GameSession (rules via chesslib), SAN, PGN, Pos (geometry)
  engine/                    UCI process, BotLevels table, BotPlayer
  data/                      Room entities/DAOs, repository, DataStore settings
  analysis/                  classifier, phases, detectors, analyzer, worker, coach
  ui/                        Compose board and screens
app/src/test/                unit tests (fixed FEN positions, no engine needed)
```

## Decisions where the brief was open

- **Engine packaging.** Stockfish is compiled by CMake as an executable named
  `libstockfish.so`, so Android extracts it to the native library directory, the only place an
  app may execute files from. The NNUE network is not embedded in the binary (that would ship
  it twice, once per ABI); it ships once as an asset and is copied to internal storage on first
  use. The APK is therefore ~120 MB. Other ABIs (32-bit ARM) are not built.
- **Draw rules.** Threefold repetition and the 50-move rule end the game automatically
  (no claim button), like most casual apps.
- **Time per move** is the time the game screen was visible while it was your turn; time
  in the background does not count.
- **Accuracy** uses the lichess formula on win-probability loss; game accuracy is the mean
  over your moves. Classification thresholds: 5 / 10 / 15 percentage points of win chance
  for inaccuracy / mistake / blunder.
- **Phases.** Endgame when little non-pawn material is left (≤ 13 pawns' worth in total, or
  ≤ 20 with queens off); otherwise moves 1-12 are the opening and the rest is middlegame.
- **Weakness cost** is the sum of centipawn loss (evaluations clamped to ±10 pawns) of every
  move carrying that tag; a move with two tags counts for both.
- **Level suggestions** look at your last 5 games at your current level (minimum 3):
  winning 80% suggests one level up, losing 80% one level down.
- **One game at a time.** Starting a new game discards an unfinished one.
- **Release signing.** Tagged CI builds are signed with the Android debug key so the APK
  installs directly. For a store release, add a real signing config.
- **Dependency injection** is a small hand-written container instead of Hilt, to keep the build
  simple.

## License

ImproveChess is free software, licensed under the **GNU General Public License v3.0**
(see [LICENSE](LICENSE)), because it bundles Stockfish.

Third-party components:
- **Stockfish** © the Stockfish developers (see `app/src/main/cpp/stockfish/AUTHORS`), GPL-3.0.
  Source included unmodified (minus its Makefile) in `app/src/main/cpp/stockfish/`.
- **chesslib** © Ben-Hur Carlos Vieira Langoni Junior, Apache License 2.0.
- **cburnett chess pieces** © Colin M.L. Burnett, CC BY-SA 3.0 / GPLv2+ (via lichess.org),
  converted to Android vector drawables.

Credits are also shown in the app under Settings → About.
