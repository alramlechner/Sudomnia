package name.lechners.sudomnia.ui.game

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import name.lechners.sudomnia.data.EndedGame
import name.lechners.sudomnia.data.GameRecord
import name.lechners.sudomnia.data.GameSnapshot
import name.lechners.sudomnia.data.History
import name.lechners.sudomnia.data.Outcome
import name.lechners.sudomnia.data.Settings
import name.lechners.sudomnia.data.Stats
import name.lechners.sudomnia.data.SudomniaPrefs
import name.lechners.sudomnia.game.MistakeAnalysis
import name.lechners.sudomnia.game.MistakeTally
import name.lechners.sudomnia.game.SudokuGame
import name.lechners.sudomnia.rules.Bits
import name.lechners.sudomnia.rules.Grader
import name.lechners.sudomnia.rules.Hint
import name.lechners.sudomnia.rules.HintFinder
import name.lechners.sudomnia.rules.Level
import name.lechners.sudomnia.rules.PuzzleFactory
import name.lechners.sudomnia.ui.analysis.AnalysisUi
import name.lechners.sudomnia.ui.board.BoardState

class SudokuViewModel(private val prefs: SudomniaPrefs) : ViewModel() {

    private val factory = PuzzleFactory()
    private val hintFinders = HashMap<Level, HintFinder>()
    private fun hintFinderFor(level: Level) = hintFinders.getOrPut(level) { HintFinder(level.units) }
    private var game: SudokuGame? = null

    // Read synchronously, before the first frame -- see SudomniaPrefs.
    private var settings: Settings = prefs.load()
    private var stats: Stats = prefs.loadStats()
    private var history: History = prefs.loadHistory()
    /** What the game just won was worth, for the win overlay. Cleared with the next game. */
    private var lastSolve: SolveSummary? = null

    /** The last game that ended, for the analysis -- survives restarts. */
    private var ended: EndedGame? = prefs.loadEnded()

    private val _ui = MutableStateFlow(
        GameUiState(settings = settings, stats = stats, history = history, canAnalyze = ended?.lives == false)
    )
    val ui: StateFlow<GameUiState> = _ui.asStateFlow()

    private val _analysis = MutableStateFlow<AnalysisUi?>(null)
    val analysis: StateFlow<AnalysisUi?> = _analysis.asStateFlow()
    private var analysisModel: MistakeAnalysis? = null

    private val _timer = MutableStateFlow(TimerState())
    val timer: StateFlow<TimerState> = _timer.asStateFlow()

    private var selected = -1
    private var armedNote = 0
    /** Digit armed for placing on board taps ("Zahl setzen"); exclusive with [armedNote]. */
    private var armedDigit = 0
    private var flashCell = -1
    private var flashNote = 0
    private var flashId = 0
    private var flashJob: Job? = null
    private var accumulatedMs = 0L
    private var startedAt = 0L

    /**
     * Identifies the currently valid ticker. Without it, starting a new game while
     * the previous ticker is inside its `delay` leaves that coroutine alive: it
     * wakes up, sees `running == true` again, and keeps ticking alongside the new
     * one. The display would still be right -- elapsed time is derived, not counted
     * -- but the tickers would accumulate, one per game played.
     */
    private var timerToken = 0

    /** Per game: has this win already been counted? Survives undo/redo across the last move. */
    private var countedSolved = false
    /** Per game: has the first move been counted as "started"? */
    private var countedStart = false
    /** Per game: has its end (win, loss or abandonment) gone into the history? */
    private var recordedEnd = false
    private var hintsUsed = 0
    /** Cleared for good the moment any aid is on -- switching them off at the end earns nothing. */
    private var aidsCleanRun = true
    /** A hint is being computed. Guards against a double tap counting two hints. */
    private var hintPending = false
    /** Per game: wrong entries so far. Only ever fed while [Settings.warnOnWrong] is on. */
    private var mistakes = MistakeTally()

    /**
     * The two reasons the clock may stand still, kept apart on purpose.
     *
     * [manuallyPaused] is the player's decision and hides the grid; [visible] follows
     * the activity's start/stop, stops the clock and changes nothing else. Returning
     * to the app therefore just carries on -- an extra tap for every notification the
     * player answers would be a toll, not a feature.
     */
    private var manuallyPaused = false
    private var activityVisible = true
    /** Only the game screen has a clock; the start screen and the analysis do not. */
    private var boardShown = false
    private val visible: Boolean get() = activityVisible && boardShown

    init {
        // Read synchronously so the very first frame already shows the game in
        // progress, rather than flashing a freshly generated one. Same reason the
        // settings are read here and not collected from a flow.
        if (!restoreSavedGame()) newGame(Level.EASY)
    }

    private fun restoreSavedGame(): Boolean {
        val saved = prefs.loadGame() ?: return false
        val restore = saved.toGame() ?: run { prefs.clearGame(); return false }
        val g = SudokuGame(restore.puzzle)
        if (!g.importHistory(restore.history, restore.applied, restore.branchAt)) {
            prefs.clearGame()
            return false
        }
        restore.ruledOut.copyInto(g.ruledOut)
        game = g
        selected = -1
        armedNote = 0
        armedDigit = 0
        clearFlash()
        countedSolved = saved.counted
        countedStart = true
        recordedEnd = saved.counted || MistakeTally(saved.mistakes).lost
        hintsUsed = saved.hintsUsed
        aidsCleanRun = !saved.aidsUsed
        mistakes = MistakeTally(saved.mistakes)
        accumulatedMs = saved.elapsedMs
        publish()
        syncTimer()
        return true
    }

    fun updateSettings(new: Settings) {
        settings = new
        prefs.save(new)
        publish()
        saveGame()
    }

    fun resetStats() {
        stats = Stats.EMPTY
        history = History()
        lastSolve = null
        prefs.saveStats(stats)
        prefs.saveHistory(history)
        publish()
    }

    /**
     * Gives up the running game: it goes into the history as abandoned and its moves are
     * kept for the analysis. A fresh puzzle is generated behind it, so the start screen
     * has no game to resume afterwards.
     *
     * @return whether the player can now look back at where a wrong digit went in
     */
    fun giveUp(): Boolean {
        val g = game ?: return false
        if (countedStart && !recordedEnd) recordEnd(Outcome.ABANDONED)
        newGame(g.puzzle.level)
        return ended?.lives == false
    }

    /** Opens the analysis of the last ended game, at its first wrong digit. */
    fun openAnalysis(): Boolean {
        val e = ended ?: return false
        val restore = e.snapshot.toGame() ?: return false
        val model = MistakeAnalysis(restore.puzzle, restore.history, restore.applied)
        analysisModel = model
        showAnalysisStep(e, model.wrongMoves.firstOrNull()?.step ?: model.total)
        return _analysis.value != null
    }

    fun closeAnalysis() {
        analysisModel = null
        _analysis.value = null
    }

    fun analysisGoTo(step: Int) {
        val e = ended ?: return
        showAnalysisStep(e, step)
    }

    fun analysisStep(delta: Int) {
        analysisGoTo((_analysis.value?.step ?: return) + delta)
    }

    fun analysisNextError() {
        val model = analysisModel ?: return
        model.nextWrongStep(_analysis.value?.step ?: return)?.let { analysisGoTo(it) }
    }

    fun analysisPreviousError() {
        val model = analysisModel ?: return
        model.previousWrongStep(_analysis.value?.step ?: return)?.let { analysisGoTo(it) }
    }

    private fun showAnalysisStep(e: EndedGame, wanted: Int) {
        val model = analysisModel ?: return
        val step = wanted.coerceIn(0, model.total)
        val pos = model.positionAt(step) ?: run { _analysis.value = null; return }
        val focus = model.wrongMoveAt(step)
        val solution = model.puzzle.solution
        val values = IntArray(model.puzzle.units.cells) { pos.valueAt(it) }
        val wrongNow = BooleanArray(model.puzzle.units.cells) { values[it] != 0 && values[it] != solution[it] }
        _analysis.value = AnalysisUi(
            board = BoardState(
                values = values,
                givens = BooleanArray(model.puzzle.units.cells) { pos.isGiven(it) },
                notes = pos.notes.copyOf(),
                conflicts = wrongNow,
                noteConflicts = IntArray(model.puzzle.units.cells),
                trial = BooleanArray(model.puzzle.units.cells),
                trialRoot = -1,
                struck = IntArray(model.puzzle.units.cells),
                selected = focus?.cell ?: -1,
                highlightDigit = 0,
                highlightPeers = false,
                hintCells = BooleanArray(model.puzzle.units.cells),
                hintUnits = 0,
                hintStrikes = IntArray(0),
                units = model.puzzle.units,
            ),
            level = model.puzzle.level,
            outcome = e.outcome,
            step = step,
            total = model.total,
            errorCount = model.wrongMoves.size,
            marks = model.marks,
            focus = focus,
            hasPreviousError = model.previousWrongStep(step) != null,
            hasNextError = model.nextWrongStep(step) != null,
        )
    }

    fun newGame(level: Level) {
        // A game that was begun and is neither won nor lost ends here, by the
        // player's choice -- it goes into the history as such.
        if (countedStart && !recordedEnd) recordEnd(Outcome.ABANDONED)
        lastSolve = null
        _ui.value = GameUiState(
            generating = true, level = level, settings = settings, stats = stats, history = history,
            canAnalyze = ended?.lives == false,
        )
        stopTimer()
        manuallyPaused = false
        viewModelScope.launch {
            // Generation is 50-150 ms of pure computation. On the main thread that
            // would be a visible stall on every new puzzle.
            val puzzle = withContext(Dispatchers.Default) { factory.generate(level) }
            game = SudokuGame(puzzle)
            selected = -1
            armedNote = 0
            armedDigit = 0
            clearFlash()
            accumulatedMs = 0L
            countedSolved = false
            countedStart = false
            recordedEnd = false
            hintsUsed = 0
            aidsCleanRun = true
            hintPending = false
            mistakes = MistakeTally()
            publish()
            saveGame()
            syncTimer()
        }
    }

    fun onCellTap(cell: Int) {
        val g = game ?: return
        if (armedNote != 0) {
            if (!mistakes.lost && !g.isGiven(cell) && g.valueAt(cell) == 0) {
                g.toggleNote(cell, armedNote)
                flash(cell, armedNote)
                onBoardChanged()
            }
            return
        }
        if (armedDigit != 0) {
            placeDigit(cell, armedDigit)
            return
        }
        selected = if (selected == cell) -1 else cell
        publish()
    }

    /** A long press always selects that cell, leaving any armed placing mode. */
    fun onCellLongPress(cell: Int) {
        if (game == null) return
        armedNote = 0
        armedDigit = 0
        selected = cell
        publish()
    }

    /** A long press on a key never writes: it switches to that digit's placing mode. */
    fun onDigitLongPress(digit: Int) {
        if (game == null || mistakes.lost) return
        selected = -1
        armedDigit = digit
        armedNote = 0
        publish()
    }

    fun onNoteLongPress(digit: Int) {
        if (game == null || mistakes.lost) return
        selected = -1
        armedNote = digit
        armedDigit = 0
        publish()
    }

    private fun flash(cell: Int, note: Int) {
        flashCell = cell
        flashNote = note
        flashId++
        flashJob?.cancel()
        flashJob = viewModelScope.launch {
            delay(FLASH_MS)
            flashCell = -1
            flashNote = 0
            publish()
        }
    }

    private fun clearFlash() {
        flashJob?.cancel()
        flashCell = -1
        flashNote = 0
    }

    /**
     * Places a digit in the selected cell. There is no note mode any more: the
     * keypad has a second, separate row for pencil marks, so what a tap means is
     * decided by *which* key was hit, not by a state the player set beforehand.
     *
     * Tapping the digit that is already there clears the cell -- that toggle lives
     * in [SudokuGame.setDigit] and is what makes the pressed-looking key honest.
     *
     * This is also where a wrong entry is caught, when the player asked for that
     * (`Settings.warnOnWrong`). It has to be here and not in [onBoardChanged]: undo,
     * redo and discarding a branch all go through that funnel, and replaying a move
     * is not making it.
     */
    fun onDigit(digit: Int) {
        val g = game ?: return
        if (mistakes.lost) return
        val cell = selected
        if (cell < 0) {
            // Nothing selected: the key arms (or disarms) a digit for the board taps,
            // and switches the pencil row off -- the two armed modes exclude each other.
            armedDigit = if (armedDigit == digit) 0 else digit
            armedNote = 0
            publish()
            return
        }
        if (g.isGiven(cell)) return
        // Cell first, key second: the entry is done, so the focus moves off the cell.
        selected = -1
        placeDigit(cell, digit)
    }

    private fun placeDigit(cell: Int, digit: Int) {
        val g = game ?: return
        if (mistakes.lost || g.isGiven(cell)) return
        g.setDigit(cell, digit)
        flash(cell, 0)

        // Inside a trial branch nothing is checked. The branch exists precisely to
        // assume a digit and follow where it leads, so a wrong one there is the tool
        // working, not the player slipping -- charging a life for it would make the
        // two features contradict each other.
        val before = mistakes
        if (settings.warnOnWrong && !g.inBranch) {
            mistakes = mistakes.after(g.valueAt(cell), g.puzzle.solution[cell])
        }
        onBoardChanged(wrongCell = if (mistakes != before) cell else -1)
    }

    /** Adds or removes a single pencil mark on the selected cell. */
    fun onNote(digit: Int) {
        val g = game ?: return
        val cell = selected
        if (cell < 0) {
            // Nothing selected: the key arms (or disarms) a digit for the board taps.
            armedNote = if (armedNote == digit) 0 else digit
            armedDigit = 0
            publish()
            return
        }
        if (g.isGiven(cell)) return
        g.toggleNote(cell, digit)
        flash(cell, digit)
        onBoardChanged()
    }

    fun onErase() {
        val g = game ?: return
        if (selected < 0) return
        val had = g.valueAt(selected) != 0 || g.notes[selected] != 0
        g.clearCell(selected)
        if (had) flash(selected, 0)
        onBoardChanged()
    }

    fun onUndo() = game?.let { it.undo(); onBoardChanged() }

    fun onRedo() = game?.let { it.redo(); onBoardChanged() }

    // --- Zweig --------------------------------------------------------------

    /**
     * Opens a trial branch. Nothing on the board changes, so this does *not* go
     * through [onBoardChanged]: opening a branch must not count as the first move of
     * the game, and the standing hint is still valid for the position it was computed
     * against.
     */
    fun onBeginBranch() {
        val g = game ?: return
        if (g.isSolved()) return
        g.beginBranch()
        publish()
        saveGame()
    }

    /** Keeps the attempt. Again no board change -- only the provisional mark goes. */
    fun onCommitBranch() {
        val g = game ?: return
        g.commitBranch()
        publish()
        saveGame()
    }

    /** Throws the attempt away; the board really moves, so the usual funnel applies. */
    fun onDiscardBranch(deadEnd: Boolean = false) {
        val g = game ?: return
        g.discardBranch(deadEnd)
        onBoardChanged()
    }

    // --- Pause ---------------------------------------------------------------

    /**
     * The player stops the clock. The grid goes away with it -- a paused clock in
     * front of a readable board is an invitation to think on for free, and thinking
     * is the whole of the game.
     */
    fun onPause() {
        val g = game ?: return
        if (g.isSolved()) return
        manuallyPaused = true
        syncTimer()
        publish()
        saveGame()      // the accumulated time is now final until the player is back
    }

    fun onResume() {
        manuallyPaused = false
        syncTimer()
        publish()
    }

    /**
     * The activity became visible or stopped. Called from `MainActivity.onStart` /
     * `onStop`, so it covers the screen going off, the app switcher and any other way
     * of leaving -- without this the clock ran all night on a dark screen.
     *
     * Leaving also saves: the process can be killed while stopped, and only the time
     * up to the last board change would otherwise survive.
     */
    fun onVisibilityChanged(nowVisible: Boolean) {
        if (activityVisible == nowVisible) return
        activityVisible = nowVisible
        syncTimer()
        publish()
        if (!nowVisible) saveGame()
    }

    /** The game screen came up or went away; the clock only runs while it is shown. */
    fun onBoardShown(shown: Boolean) {
        if (boardShown == shown) return
        boardShown = shown
        syncTimer()
        publish()
        if (!shown) saveGame()
    }

    // --- Tipp ---------------------------------------------------------------

    /**
     * One press advances the hint: locate, then reveal, then enter it.
     *
     * The digit only appears in the second step because the justification names it --
     * "only this cell in block 5 can take a 7" is already the answer.
     */
    fun onHint() {
        val g = game ?: return
        if (g.isSolved()) return
        when (_ui.value.hint?.stage) {
            null -> if (!hintPending) requestHint(g)
            HintStage.LOCATE -> {
                _ui.value = _ui.value.copy(hint = _ui.value.hint!!.copy(stage = HintStage.REVEAL))
                publish()
            }
            // Mid-chain: on to the next deduction. The board has not moved, so the
            // chain computed for it is still the truth.
            HintStage.REVEAL -> if (!_ui.value.hint!!.isLast) {
                val h = _ui.value.hint!!
                _ui.value = _ui.value.copy(hint = h.copy(stage = HintStage.LOCATE, index = h.index + 1))
                publish()
            } else {
                // Only a step that *places* something can be entered. An elimination
                // is shown and then dismissed: the app does not reach into the
                // player's pencil marks, and striking a candidate they never wrote
                // down would be a change they cannot see.
                when (val h = _ui.value.hint!!.hint) {
                    is Hint.Deduce -> if (h.last.technique.places) g.setDigit(h.last.cell, h.last.digit)
                    is Hint.Reveal -> g.setDigit(h.cell, h.digit)
                    Hint.DeadEnd -> Unit
                }
                selected = -1
                onBoardChanged()
            }
        }
    }

    fun onDismissHint() {
        _ui.value = _ui.value.copy(hint = null, hintDeadEnd = false)
        publish()
    }

    private fun requestHint(g: SudokuGame) {
        val board = IntArray(g.puzzle.units.cells) { g.valueAt(it) }
        val notes = g.notes.copyOf()
        hintPending = true
        viewModelScope.launch {
            // Proving the board dead runs a full solve. It is sub-millisecond, but it
            // happens on a button press and must not risk a dropped frame.
            val hint = withContext(Dispatchers.Default) {
                hintFinderFor(g.puzzle.level).find(board, g.puzzle.solution, notes)
            }
            hintPending = false
            if (game !== g) return@launch          // a new game started meanwhile
            if (hint is Hint.DeadEnd) {
                _ui.value = _ui.value.copy(hint = null, hintDeadEnd = true)
            } else {
                hintsUsed++
                _ui.value = _ui.value.copy(hint = HintState(hint, HintStage.LOCATE), hintDeadEnd = false)
            }
            publish()
            saveGame()
        }
    }

    // --- Zustandswechsel ----------------------------------------------------

    /**
     * The single place a board change is funnelled through.
     *
     * It owns three things that must not be spread out: a hint expires (one computed
     * against an older board is not merely stale, it can be wrong), the win is counted
     * exactly once, and the game is saved.
     *
     * @param wrongCell set by [onDigit] when that entry was the wrong digit. It is
     *   cleared by every other change, so the warning lasts exactly as long as the
     *   position it was about.
     */
    private fun onBoardChanged(wrongCell: Int = -1) {
        val wasSolved = _ui.value.solved
        _ui.value = _ui.value.copy(hint = null, hintDeadEnd = false, wrongCell = wrongCell)

        val g = game
        if (g != null && !countedStart) {
            countedStart = true
            stats = stats.withStarted(g.puzzle.level)
            prefs.saveStats(stats)
        }

        publish()
        if (!wasSolved && _ui.value.solved) onSolved()
        if (mistakes.lost) {
            syncTimer()
            if (!recordedEnd) recordEnd(Outcome.LOST)
        }
        saveGame()
    }

    private fun onSolved() {
        stopTimer()   // syncTimer would do it too; being explicit here costs nothing
        val g = game ?: return
        // A full, conflict-free grid is the solution, so the open attempt worked --
        // leaving it provisional would offer to discard a finished puzzle.
        g.commitBranch()
        if (countedSolved) return
        countedSolved = true
        stats = stats.withSolved(
            level = g.puzzle.level,
            ms = accumulatedMs,
            noAids = aidsCleanRun,
            noHints = hintsUsed == 0,
        )
        prefs.saveStats(stats)
        recordEnd(Outcome.SOLVED)
        publish()
        saveGame()
    }

    /**
     * Puts the game that just ended into the history, once. The puzzle's score comes
     * from the Grader, which solves it like a person would -- cheap, but not a thing
     * for the main thread, and not worth storing with the running game.
     */
    private fun recordEnd(outcome: Outcome) {
        val g = game ?: return
        if (recordedEnd) return
        recordedEnd = true
        val level = g.puzzle.level
        val givens = g.puzzle.givens
        val duration = if (_timer.value.running) elapsedNow() else accumulatedMs
        val mistakesNow = mistakes.count
        val hints = hintsUsed
        val clean = aidsCleanRun
        val at = System.currentTimeMillis()
        val keep = EndedGame(snapshotOf(g, duration), outcome, settings.warnOnWrong)
        ended = keep
        prefs.saveEnded(keep)
        viewModelScope.launch {
            val score = withContext(Dispatchers.Default) { Grader(level.units).grade(givens).score }
            val record = GameRecord(at, level, score, duration, mistakesNow, hints, clean, outcome)
            val before = history.rating()
            history = history.plus(record)
            prefs.saveHistory(history)
            if (outcome == Outcome.SOLVED && game === g) {
                val after = history.rating()
                lastSolve = SolveSummary(
                    ratingDelta = if (before != null && after != null) after - before else null,
                    fasterThanPercent = history.fasterThanShare(level, duration),
                )
            }
            publish()
        }
    }

    private fun saveGame() {
        val g = game ?: return
        prefs.saveGame(snapshotOf(g, if (_timer.value.running) elapsedNow() else accumulatedMs))
    }

    private fun snapshotOf(g: SudokuGame, elapsedMs: Long): GameSnapshot =
        GameSnapshot(
                givens = g.puzzle.toLine(),
                solution = g.puzzle.solution.joinToString("") { it.toString() },
                level = g.puzzle.level,
                edits = g.exportHistory().map { GameSnapshot.encodeEdit(it) },
                applied = g.appliedCount,
                elapsedMs = elapsedMs,
                hintsUsed = hintsUsed,
                aidsUsed = !aidsCleanRun,
                counted = countedSolved,
                branchAt = g.branchStart,
                mistakes = mistakes.count,
                ruledOut = g.ruledOut.withIndex().filter { it.value != 0 }
                    .joinToString(",") { "${it.index}:${it.value}" },
        )

    private fun publish() {
        val g = game
        if (g == null) {
            _ui.value = _ui.value.copy(generating = true, board = null)
            return
        }
        val values = IntArray(g.puzzle.units.cells) { g.valueAt(it) }
        val editable = selected >= 0 && !g.isGiven(selected)

        // The single gate. Conflicts are computed either way -- solved detection
        // needs them -- but when the aid is off the board is handed an all-false
        // array and never learns that anything was wrong. Deciding this here rather
        // than in the drawing code means there is exactly one place that could ever
        // leak the answer.
        val realConflicts = g.conflicts()
        val shown =
            if (settings.showConflicts) realConflicts else BooleanArray(g.puzzle.units.cells)
        // Pencil marks go through the very same gate. They are not computed unless
        // they are shown -- unlike the entries, whose conflicts the solved detection
        // needs either way.
        val shownNoteConflicts =
            if (settings.showConflicts) g.noteConflicts() else IntArray(g.puzzle.units.cells)

        // A digit whose nine are all placed goes dead on the keypad when the aid dims
        // them -- a mode armed with it could no longer be switched off, so leave it.
        if (armedDigit != 0 && settings.dimCompletedDigits &&
            g.remaining().getOrElse(armedDigit) { 0 } <= 0
        ) armedDigit = 0

        // An armed digit -- "Zahl setzen" or a note -- lights all its twins on the board
        // (placed digits and matching pencil marks), and it outranks the selected cell's
        // digit: it is what the next tap will place or note.
        val highlight = when {
            !settings.highlightSameDigit -> 0
            armedDigit != 0 -> armedDigit
            armedNote != 0 -> armedNote
            selected >= 0 -> values[selected]
            else -> 0
        }

        val full = g.isFull()
        val solved = g.isSolved()
        val trial = g.trialCells()

        if (!settings.allAidsOff) aidsCleanRun = false

        // What the board shows of the hint. The pattern is visible from the first
        // stage -- that stage *is* "look here" -- while the units and the struck
        // candidates only appear with the reasoning, because they give it away.
        val hint = _ui.value.hint
        val hintCells = BooleanArray(g.puzzle.units.cells)
        var hintUnits = 0
        var hintStrikes = IntArray(0)
        val hintStep = hint?.step
        if (hintStep != null) {
            for (c in hintStep.pattern) hintCells[c] = true
            if (hint.stage == HintStage.REVEAL) {
                for (u in hintStep.units) hintUnits = hintUnits or (1 shl u)
                hintStrikes = IntArray(hintStep.eliminations.size) { i ->
                    val e = hintStep.eliminations[i]
                    e.cell * 16 + e.digit
                }
            }
        } else if (hint?.hint is Hint.Reveal) {
            hintCells[(hint.hint as Hint.Reveal).cell] = true
        }

        _ui.value = _ui.value.copy(
            board = BoardState(
                values = values,
                givens = BooleanArray(g.puzzle.units.cells) { g.isGiven(it) },
                notes = g.notes.copyOf(),
                conflicts = shown,
                noteConflicts = shownNoteConflicts,
                trial = trial,
                trialRoot = g.branchRoot(),
                struck = g.ruledOut.copyOf(),
                selected = selected,
                highlightDigit = highlight,
                highlightPeers = settings.highlightPeers,
                hintCells = hintCells,
                hintUnits = hintUnits,
                hintStrikes = hintStrikes,
                units = g.puzzle.units,
                flashCell = flashCell,
                flashNote = flashNote,
                flashId = flashId,
            ),
            generating = false,
            level = g.puzzle.level,
            clueCount = g.puzzle.clueCount,
            remaining = g.remaining().toList(),
            selectionEditable = editable,
            selectedDigit = if (editable) values[selected] else 0,
            selectedNotes = if (editable) g.notes[selected] else 0,
            armedNote = if (selected < 0) armedNote else 0,
            armedDigit = if (selected < 0) armedDigit else 0,
            canUndo = g.canUndo,
            canRedo = g.canRedo,
            paused = manuallyPaused,
            inBranch = g.inBranch,
            branchCells = trial.count { it },
            solved = solved,
            mistakes = mistakes.count,
            lost = mistakes.lost,
            settings = settings,
            stats = stats,
            history = history,
            lastSolve = lastSolve,
            hintsUsed = hintsUsed,
            aidsCleanRun = aidsCleanRun,
            fullButWrong = full && !solved,
            canAnalyze = ended?.lives == false,
            gameRunning = countedStart && !solved && !mistakes.lost,
        )
    }

    companion object {
        private const val TICK_MS = 500L
        private const val FLASH_MS = 2500L

        fun factory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SudokuViewModel(SudomniaPrefs(context.applicationContext)) as T
            }
    }

    // --- Clock -------------------------------------------------------------
    // Elapsed time is derived from a monotonic clock rather than counted up per
    // tick, so a missed or late tick cannot make the displayed time drift.

    /**
     * The one place that decides whether the clock runs: a game is loaded, it is not
     * finished, the app is on screen and the player has not paused. Every caller just
     * changes one of those facts and asks again -- scattered start/stop calls are how
     * a clock ends up running in the background.
     */
    private fun syncTimer() {
        val g = game
        val over = g == null || g.isSolved() || mistakes.lost
        if (!over && visible && !manuallyPaused) startTimer() else stopTimer()
    }

    private fun startTimer() {
        // Restarting a running clock would move startedAt forward while accumulatedMs
        // still holds the old total -- the elapsed time in between would be lost.
        if (_timer.value.running) return
        startedAt = SystemClock.elapsedRealtime()
        val token = ++timerToken
        _timer.value = TimerState(accumulatedMs, running = true)
        viewModelScope.launch {
            while (timerToken == token) {
                delay(TICK_MS)
                if (timerToken != token) break
                _timer.value = TimerState(elapsedNow(), running = true)
            }
        }
    }

    private fun stopTimer() {
        if (_timer.value.running) accumulatedMs = elapsedNow()
        timerToken++
        _timer.value = TimerState(accumulatedMs, running = false)
    }

    private fun elapsedNow(): Long =
        accumulatedMs + (SystemClock.elapsedRealtime() - startedAt)

}
