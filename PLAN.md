# ImproveChess — implementation plan

## Shape
Single `:app` module, Kotlin + Jetpack Compose (Material 3), one activity, MVVM with
`ViewModel` + `StateFlow`, manual DI through a small `AppContainer` (no Hilt: less
build surface, nothing to learn).

```
com.improvechess
├─ chess/      chesslib wrappers: GameSession (rules, SAN, end detection), PGN codec, material
├─ engine/     Stockfish over UCI (process + stdin/stdout on Dispatchers.IO), BotLevels table,
│              BotPlayer (humanised weak moves at levels 1-3), EngineFiles (net install)
├─ data/       Room (games, analysis rows), DataStore settings, repositories
├─ analysis/   MoveClassifier, PhaseDetector, accuracy, WeaknessDetectors (rule based, pure
│              functions over FEN + engine facts), GameAnalyzer, AnalysisWorker (WorkManager),
│              Coach aggregation, CoachSummaryProvider interface (offline rule-based impl)
└─ ui/         theme, board composable, screens: Home, NewGame, Game, History, Replay,
               Review, Coach, Settings, About
```

## Engine
* Stockfish 19 source vendored in `app/src/main/cpp/stockfish`, built by CMake for
  `arm64-v8a` and `x86_64` as an executable named `libstockfish.so` so Android installs it
  in `nativeLibraryDir` where it may be executed.
* The ~100 MB NNUE network is not embedded twice (once per ABI). It is downloaded by a
  Gradle task (SHA-256 checked, cached in `.nnue-cache/`, git-ignored), shipped once as an
  asset and copied to `filesDir` on first engine start; `EvalFile` points at it.
* All engine I/O runs on a dedicated single-thread dispatcher.

## Levels
`BotLevels.TABLE` (one table): Skill Level, depth cap, movetime, and "human blunder"
probability + max centipawn give-away for levels 1-3. Bot asks for `MultiPV` at low
levels and picks a plausible weaker move (not random: among top N within a cp window).

## Game flow
`GameViewModel` owns a `GameSession`; state (FEN list, SAN list, per-move think time) is
saved to Room as an *unfinished* game after every move, so process death resumes it.
`SavedStateHandle` keeps the game id. Finished game → enqueue `AnalysisWorker`.

## Analysis
Worker replays the PGN, runs Stockfish at full strength (fixed depth / movetime) on
every position, stores eval before/after each user move plus best move and PV.
Classifier: win-probability-based loss mapped to best/good/inaccuracy/mistake/blunder.
Detectors are pure functions `(MoveContext) -> List<Tag>` with fixed-FEN unit tests.
Coach screen aggregates rows across games, ranks tags by total eval cost.

## Ambiguities -> decisions (also in README)
* "time spent per move": wall-clock ms from when the move became available to the user.
* Accuracy: lichess-style formula from win-probability loss.
* Level advice: last 5 finished games at the current level; >=4 wins -> raise, >=4 losses -> lower.
* Draw offers: the bot accepts if its eval (from its side) is <= -150 cp or the position is
  a dead draw by material, otherwise declines.
