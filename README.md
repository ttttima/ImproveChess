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
  300 analysed moves (leaving out moves made once the game was already decided) and, for each
  of its own moves, draws one of those losses and plays the Stockfish candidate that loses about
  that much (6 candidates for precise moves, 16 when copying a big mistake). It slips and
  blunders about as often as you do, and gets stronger as you improve. If you score under 40%
  over your last 10 adaptive games it makes its mistakes bigger (up to 1.5×); over 60%, smaller.
  The Coach screen shows your score and both sides' accuracy in adaptive games. Until 20 of your
  moves are analysed it uses a casual-player default.
- Tap-to-move and drag-to-move, legal-move dots, last-move and check highlights, board flips
  when you play Black, captured pieces with material difference, SAN move list, piece
  animation, optional sounds and haptics.
- Takebacks are off by default (Settings). No clocks in v1.
- "Show last moves" (Settings, off by default) adds two buttons under the board that step it back
  through the last 5 positions, with the move that led there highlighted. The game is unchanged:
  a tap on the board, or any new move, returns to it.
- English, Polish and Russian. Settings → Language picks one or follows the phone; on
  Android 13+ the choice also appears in the phone's per-app language settings. All text,
  including the coach's advice, lives in `res/values*/strings.xml`, and a unit test fails if
  a string is missing from a language or its placeholders differ. Chess notation (SAN) and
  exported PGN files stay in English.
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
- **In-app updates** (Home and Settings → Updates): the app checks this repository's latest
  GitHub release (once a day at start-up, or on demand), shows its notes, downloads the APK and
  hands it to Android's installer, which asks you to confirm and restarts the app on the new
  version. The first time, Android asks you to allow ImproveChess to install apps. Android only
  accepts an update signed with the same key as the installed app, so a tampered APK cannot
  install. The check can be turned off in Settings.
- **Export and import** (Settings → Your games): all games as one PGN file with every header
  needed to rebuild them; imported games are analysed again. Uninstalling the app deletes its
  data, so keep an export as a backup.
- **Reset data** (same place, after a confirmation) deletes every game, its analysis and the
  statistics built on them. Settings and the downloaded engine network stay.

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
  tagged as calculation slips. "Left a piece undefended" also catches material lost a few
  moves later along the engine's line (for example after a check), and undefended pawns.
- Review screen: accuracy, evaluation graph, and key moments you can step through with what
  you played, what was better and the reason.
- Coach screen across all games: top 3 weaknesses ranked by how much evaluation they cost,
  accuracy by phase, results by colour and by bot level, an accuracy trend, and for each
  weakness a plain-language explanation of what to study plus a concrete practice exercise.
  It suggests raising the bot level when you keep winning and lowering it when you keep losing.
- **Autolearn** turns your own serious mistakes into puzzles. It starts with the skills that cost
  you most (recent games weigh more) and with your habits: weakest phase, the piece you lose most
  with, moving too fast. Hints come only on request: the skill, then the piece, then the answer.
  Stockfish accepts any move about as good as the best one. A puzzle solved at the first try
  without a hint returns after 3, 7, 21, then 60 days; otherwise the next day.
- Advice that needs more data says exactly how much: 200 of your moves for weaknesses and style,
  30 per phase for its accuracy, 10 games for the trend, 3 at a level for level advice
  ([`DataNeeds.kt`](app/src/main/kotlin/com/improvechess/analysis/DataNeeds.kt)).
- Text generation sits behind `CoachSummaryProvider`; v1 ships an offline rule-based
  implementation, so an LLM-written summary can be added later without touching the analysis.
  No API keys are needed, and analysis runs offline.

## Build

Requirements: JDK 17+ (21 recommended), Android SDK with platform **37.2**, NDK
**29.0.14206865** and CMake **3.31.6** (Gradle installs missing SDK parts if licenses are accepted).

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

The APK does not contain the Stockfish neural network (`nn-1a298aa575a0.nnue`, ~98 MB); the app
downloads it once on first launch (see Engine packaging). `./gradlew :app:fetchNnue` caches a
copy in `.nnue-cache/` (git-ignored) for `scripts/host-network.sh`, which `scripts/release.sh` runs.

CI (`.github/workflows/android.yml`) runs the unit tests and builds a debug APK on every push
(downloadable as a workflow artifact).

### Releases

Releases are built and signed on the maintainer's PC, not in CI, so the signing key never
leaves that machine:

```bash
scripts/release.sh v1.2.3 notes.md   # notes optional; GitHub generates them if omitted
```

The script checks that the working tree is clean and pushed, runs the tests, builds the release
APK (versionCode 10203, versionName 1.2.3), refuses a debug-signed APK, tags the commit, and
creates the GitHub release with the APK attached, using the GitHub login stored in Git's
credential manager. The in-app updater then offers it to every installed copy.

Every release must be signed with the same key, otherwise Android refuses to install an update.
The key lives outside the repo, and a git-ignored `keystore.properties` points to it
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Back up both: if the key is lost,
installed copies can no longer be updated. Without `keystore.properties`, local release builds
fall back to the debug key for testing.

v1.0.0 was signed with a temporary CI key and has no updater, so moving from v1.0.0 needs one
manual reinstall: export your games first, install the new version, then import them.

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
  app may execute files from. Other ABIs (32-bit ARM) are not built.
- **Engine network downloaded once, not shipped.** The NNUE network is 98.5 of the old 101 MB
  APK and almost never changes, so every update re-downloaded it. Now the APK is ~3 MB: on first
  launch the app downloads the network from this repository's `net-<hash>` pre-release (falling
  back to `tests.stockfishchess.org`), checks size and SHA-256, and keeps it in internal storage,
  where it survives updates. Home shows the progress and keeps Play disabled until it is there;
  analysis waits for it. After that the app is fully offline. Installs that had 1.2.0 or older
  already have the file and download nothing. A new network gets a new name, so the next
  release script run hosts it and the app fetches it once.
- **Draw rules.** Threefold repetition and the 50-move rule end the game automatically
  (no claim button), like most casual apps.
- **Time per move** is the time the game screen was visible while it was your turn; time
  in the background does not count.
- **Accuracy** uses the lichess formula on win-probability loss; game accuracy is the mean
  over your moves. Classification thresholds: 5 / 10 / 15 percentage points of win chance
  for inaccuracy / mistake / blunder.
- **Phases.** Endgame when little non-pawn material is left (≤ 13 pawns' worth in total, or
  ≤ 20 with queens off); otherwise moves 1-12 are the opening and the rest is middlegame.
- **Weakness cost** is the centipawn loss (evaluations clamped to ±10 pawns) of the moves
  carrying that tag, and each move is counted once: if it has tactical tags (hung piece,
  missed capture / fork / pin / skewer / mate, allowed mate, calculation) they share its cost;
  otherwise its situational tags (castling, development, pawn structure, ...) share it.
- **Decided games.** Moves made when you were already lost (−6 pawns or worse), or winning by 6+
  and still winning after the move, are left out of accuracy, weakness cost and the adaptive
  profile, because clamped evaluations would make them look perfect. Throwing away a win still
  counts. When these rules change, existing games are re-analysed automatically.
- **Level suggestions** look at your last 5 games at your current level (minimum 3):
  winning 80% suggests one level up, losing 80% one level down.
- **One game at a time.** Starting a new game discards an unfinished one.
- **Distribution: GitHub releases only.** F-Droid does not accept an app that downloads a
  binary blob; Google Play is not set up.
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
