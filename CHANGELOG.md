# Changelog

Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
versioning based on [SemVer](https://semver.org/).

## [1.7.1] – 2026-12-30

### Changed
- **"Aids" is now called "Settings".** The screen has long held more than the aids -
  theme, language, version - and nobody looks for the language under "Aids". The aids
  keep their own section there.

## [1.7.0] – 2026-12-30

### Added
- **Choose the language in the settings.** Sudomnia can be switched to English, German or
  Spanish regardless of the device language. The default stays "Automatic", which follows
  the device as before.

## [1.6.5] – 2026-12-10

### Fixed
- **Hints no longer repeat what you have already crossed out.** The hint ignores your
  pencil marks when reasoning, so a chain could start with an elimination you had long
  since made. Steps whose strikes are all already missing from your notes are now left
  out; the reasoning itself is still derived from the board alone.

## [1.6.4] – 2026-12-04

### Fixed
- **Taking back the last placed digit.** Once all nine of a digit were placed, its key
  went grey even when the selected cell held that digit, so a misplaced last one could
  only be removed with the delete key. The key now stays enabled in that case and
  toggles the digit off as usual.

## [1.6.3] – 2026-11-30

### Removed
- **The self-hosted build is gone.** Sudomnia is distributed through Google Play only
  (internal and public track). The self-update, the client certificate and the pinned
  server certificate went with it; there is a single build variant and no flavour.
  Nothing changes for players using the store version.

## [1.6.2] – 2026-11-28

### Fixed
- **Game analysis in landscape.** The board no longer fills the width and pushes the
  controls far below the fold; on a landscape screen the board now takes the full
  height, with the move description, slider and buttons beside it.

## [1.6.1] – 2026-11-23

### Changed
- Internal: built with JDK 25 and Gradle 9.5.0. No change in behaviour.

## [1.6.0] – 2026-11-21

### Added
- **Three kids' levels.** "Kindersudoku starten" now asks for Easy, Medium or Hard
  (24, 18 or 12 of 36 clues). All three stay singles-only, so none ever needs guessing.
  Medium is the level 1.5.x had; saved games and statistics from it carry over.

## [1.5.1] – 2026-11-21

### Changed
- A digit armed on the note row now lights its twins on the board -- placed digits and
  matching pencil marks -- exactly as an armed digit on the digit row already did.

## [1.5.0] – 2026-11-20

### Added
- **Kids' Sudoku**: a 6x6 board with 2x3 boxes and the digits 1 to 6, started from its
  own button on the start screen ("Kindersudoku starten") -- not hidden in the settings.
  Every puzzle has 18 clues, is unique, and falls to hidden singles alone, so nothing
  ever needs guessing or a technique a child has not met.
- Pencil marks, undo, hints, the wrong-entry warning and statistics all work on the
  small board. Kids' games are counted in the statistics under their own filter and
  are never rated, so they cannot move the 9x9 rating.

### Changed
- `rules/` no longer assumes nine: `Units` is a class (`Units.NINE`, `Units.SIX`), and
  `Grid`, `Solver`, `Digger`, `GridGenerator`, `HumanSolver` and `HintFinder` take it
  as a parameter. The 9x9 game is unchanged.
- The difficulty picker lists the four classic bands (`Level.classic`); the kids' game
  is `Level.KIDS` and has no entry there.

## [1.4.9] – 2026-10-28

### Added
- With "report wrong entries" on, the toolbar shows the three lives as hearts next
  to the level; each lost life is struck through.

## [1.4.8] – 2026-10-28

### Changed
- "Start branch" and "Give up" share one row.
- Messages no longer shove the board down: the wrong-entry / full-but-wrong notice
  has a reserved line under the toolbar, hints float over the lower screen, and the
  update banner is shown on the start screen only.

## [1.4.7] – 2026-10-28

### Fixed
- The build kept stamping the previous version name (1.4.6 showed as 1.4.5): the
  Gradle configuration cache did not notice version.properties had changed.

## [1.4.6] – 2026-10-28

### Added
- Analysis timeline: every move is a tick above the slider -- green for a correct
  digit, red for a wrong one, small grey for notes and erasing.

## [1.4.5] – 2026-10-28

### Changed
- "Give up" moved from the start screen into the game screen (below the keypad).

## [1.4.4] – 2026-10-28

### Added
- **Start screen** (like Chessomnia): resume, new game, give up, statistics,
  settings. Finishing or leaving a game returns there.
- **Game analysis.** After a game ended without the 3-lives rule, the start screen
  offers to review it: step through the moves, jump between wrong digits, and see
  the board as it stood when each one was placed (with the correct digit named).

## [1.4.3] – 2026-10-26

### Changed
- A branch ends three ways: keep, discard, dead end (see below).

## [1.4.2] – 2026-10-25

### Added
- A trial branch now marks the cell of its first digit (solid frame and corner flag).
- A branch can end three ways: keep, discard, or **dead end**. Only a dead end turns
  the first digit into a struck-out pencil mark in its cell; a plain discard (the
  attempt decided nothing) leaves no trace. Tapping the struck mark removes the
  strike. Saved games keep the struck marks.

## [1.4.1] – 2026-10-17

### Changed
- After a digit is entered into a cell that was selected first, the cell is
  deselected, so the board is ready for the next cell.

## [1.4.0] – 2026-10-13

### Added
- **Place-digit mode.** With no cell selected, a key on the digit row arms that
  digit; tapping cells on the board then places it. Arming it ends the pencil
  mode and vice versa, and it ends by itself once all nine of the digit are set.
- A long press on a key of either row switches to that mode without writing
  anything; a long press on a board cell selects it and leaves the mode.
- What was just set or removed (entry or pencil mark) lights up for 2.5 seconds.

### Changed
- The selected cell and the armed keys are marked with a dashed frame instead of
  a fill, which the pencil row already used for "mark on this cell".
- New icons for "new game" (circular arrow) and the automatic theme (sun and moon).
- The new-game dialog has a title and says that a new puzzle is started.

## [1.3.0] – 2026-10-12

### Added
- **A theme button** (light / dark / automatic) in the top bar, with a hint
  bubble when automatic is chosen.
- **Landscape layout**: the board fills the height, the controls sit beside it.
- Links to the source code on GitHub and to the open-source licences in the
  aids dialog.

### Changed
- The top bar uses icons throughout; erase, hint, undo and redo moved up from
  the bottom rows.

## [1.2.0] – 2026-10-11

### Added
- **A light theme.** The app now follows the system's light/dark setting.
- **Pencil a digit across the board.** With no cell selected, a key on the notes
  row arms that digit; tapping cells on the board then toggles it as a note
  instead of selecting the cell. A blue frame around the board and a line above
  the row show the mode; tapping the armed digit again ends it.

### Changed
- The grid no longer is a light sheet on a dark app: it shares the colour family
  of the surrounding screen in both themes.

## [1.1.0] – 2026-09-24

### Added
- **A proper statistics screen** instead of a text dialog: a rating with a title
  (Beginner … Grandmaster) and its trend, win rate, streak, best time, a rating
  curve, solve times with a running median per difficulty, a 12-week play
  calendar, and a filter per difficulty. The rating can be shared as text.
- **Every finished game is now remembered** (won, lost by three mistakes, or
  abandoned) with its time, mistakes, hints and the puzzle's graded difficulty.
  Stored on the device only, capped at 2,000 games. History starts with this
  update; the old counters are kept as they were.
- **The rating** is reasoning per minute, measured with the same grader that
  labels the difficulty, so an easy and an expert game are comparable without
  per-level fudge factors. Hints, mistakes and aids cost points, a lost game is
  worth little, abandoning a game after two minutes counts too. Provisional
  ("?") until ten games.
- The win screen shows the rating change and "faster than N % of your games".

## [1.0.3] – 2026-09-22

### Fixed
- **"Fehler melden" crashed the app on the Play build.** The FileProvider it
  needs to share the diagnostics report was declared only in the selfhosted
  flavour's manifest; the Play flavour had no provider at all, so tapping the
  button threw immediately. Now declared once for both flavours.

## [1.0.2] – 2026-09-21

### Changed
- **The board uses the full screen width past the "Larger" accessibility text
  size** (system font scale >= 1.3), dropping its side padding and its tablet
  width cap. `fontScale` only scales text (sp), never the screen's actual
  width (dp) -- so someone who deliberately turned the system font up gets a
  genuinely bigger 9x9 grid and bigger digits, not just a grid that survives
  the setting.

## [1.0.1] – 2026-09-21

### Fixed
- **Board could render invisible.** Its size was the vertical space left over
  after the fixed rows around it, inside a column that could not scroll -- if
  those rows claimed more height than usual (larger system-bar insets, a
  longer translation), the leftover shrank to zero and the 9x9 grid vanished
  while every other row kept rendering normally. The board's side is now
  derived from the available width instead, and the screen scrolls as a
  fallback if content still doesn't fit vertically.

## [1.0.0] – 2026-09-18

First release.

### Added
- **Spanish** as a third language, alongside English (default) and German --
  app, store listing and feature graphic.

### Changed
- Added contact address `sudomnia@lechners.name` (imprint, privacy, suggestion
  in the error report).
- The update server's hostname is no longer in the repo; `BASE_URL` now comes
  from the untracked `local.properties`.

## [0.6.0] – 2026-09-14

### Added
- **Warning for wrong entries** -- the fifth aid, and the only one **off** by
  default. When enabled, it compares every entered digit against the solution and
  reports immediately. The other four aids talk about the *rules*, this one reads
  the *answer* -- which is why it costs something: **three wrong entries end the
  game.** The warning counts down the remaining attempts out loud, so the third one
  is never a surprise, and the hint in the settings dialog states the cost before
  the switch is flipped.
- No check happens inside a **branch**: an assumption there is *allowed* to be
  wrong. Undo does not refund a used attempt -- otherwise the cost wouldn't be one
  -- and the counter lives in the save state, so restarting the app doesn't give
  fresh attempts either.

## [0.5.1] – 2026-09-10

### Fixed
- **Conflict marking overlooked notes.** It only marked entered digits; a pencil
  candidate whose digit was already set in the row, column or box went unnoticed.
  Now it turns red -- the same statement about the same rule. Two *notes* of the
  same digit in one unit remain allowed, that's what notes are for.

## [0.5.0] – 2026-09-09

### Added
- **The technique ladder is here.** `HumanSolver` solves a puzzle the way a person
  would: hidden/naked single, locked candidates, naked/hidden pair and triple,
  X-Wing, Swordfish, simple colouring, XY-Wing -- and **never by guessing**. The
  highest technique needed is the level (`Grader`), measured instead of guessed.
- **The hint now justifies every step.** It takes the next step of the ladder from
  the board as it stands, names the technique and the reason, and where needed
  walks through a chain of steps up to the digit that can be entered. Struck
  candidates are shown crossed out in the grid. Blank reveals without justification
  are thereby gone for puzzles from this generator.
- **Four levels** instead of three: Easy, Medium, Hard, Expert. "Provisional" has
  disappeared from the header, replaced by the clue count.

### Fixed
- **Puzzles that required guessing.** The old "Hard" level just meant "singles
  don't suffice" and otherwise took anything that was unique -- measured across
  150 such puzzles, **53% could not be solved by any human technique**. The digger
  now undoes a removal as soon as the ladder can no longer finish the puzzle.

### Release preparation
- **English as the default language**, German as a translation (`values-de`). Up
  to this point the app was German-only.
- **Two flavours** (`play`, `selfhosted`). The Play build does not contain the
  self-update -- Google forbids apps from the store updating themselves any other
  way -- and therefore holds **not a single permission**. The selfhosted flavour
  stays as before; `deploy.sh` builds it.
- **A fresh clone now compiles** (`assemblePlayDebug`). Previously it failed on
  the missing client certificate, which deliberately isn't in the repo.
- **Store material and project page**: `store/` with the listing texts in both
  languages, data-safety answers, 512 icon and feature graphics; `docs/` as the
  project page including the privacy policy the Play listing points to;
  `RELEASING.md` for both distribution paths; a CI workflow that checks the
  permissions of the Play flavour.
- **AAB instead of APK for Play** via the Play Publisher plugin. The Play tasks
  of the selfhosted flavour are disabled.

## [0.4.5] – 2026-09-08

### Added
- **Pause** in the header: stops the clock and hides the board (it isn't drawn,
  no translucent veil). Resumes with a tap anywhere.

### Fixed
- **The clock kept running when the app wasn't visible** -- screen off, app
  switcher, home button. It used to be stopped only on "new game" and "solved";
  the ViewModel didn't know about lifecycle events at all, and the elapsed time
  comes from `elapsedRealtime()`, which keeps running even in deep sleep. Now one
  place decides whether the clock may run. `onStop` also saves the game state --
  the process can die in the background, and previously only the time up to the
  last board change survived.

## [0.4.4] – 2026-09-08

### Added
- **Branch** -- a trial attempt for the point where no cell is forced anymore.
  "Start branch" sets a marker, everything entered afterwards is provisional and
  shown **yellow** in the grid (cell and digit). "Discard" undoes the whole
  attempt in one step, "Commit" makes it permanent. Undo stops at the marker
  while the branch is open; the branch survives closing the app and is committed
  automatically on solving.

## [0.4.3] – 2026-09-07

### Fixed
- The update button failed with `IllegalArgumentException: password empty`. Since
  8u301, the JDK writes PKCS12 with PBES2/PBKDF2, and Android's BouncyCastle
  rejects a zero-length password there. The client certificate now has a password
  and is written in the old PKCS12 format.

### Added
- **Share error report** (aids dialog): log, crashes and stack traces go out
  through the normal share sheet. No upload path in the app.

## [0.4.2] – 2026-09-07

### Changed
- **Input no longer has a mode.** Instead of a "notes" toggle, two rows sit under
  the board: digits on top, note buttons below. Select the cell first, then
  decide -- three candidates are three taps. The note buttons show the candidate
  state of the selected cell; with no editable cell, both rows are visibly dead.

### Added
- **Auto-update** over the house server's mTLS port, so it works without a VPN
  too. Banner above the board, version line in the aids dialog, SHA-256 check of
  the download.

## [0.4.0] – 2026-09-03

First playable state: generator with guaranteed unique solution, three levels,
notes, undo/redo, timer, hint function, statistics, saved game state, aids that
can be switched off, app icon, signed release build.
