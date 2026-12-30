package name.lechners.sudomnia.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import name.lechners.sudomnia.rules.Level

/**
 * Settings storage.
 *
 * SharedPreferences rather than DataStore, for one concrete reason: it can be read
 * synchronously in the ViewModel's constructor, so the very first frame is already
 * drawn with the player's settings. A DataStore flow would render one frame with
 * the defaults and then correct itself, which is visible as a flicker on exactly
 * the setting someone just turned off.
 *
 * The version field exists so that changing a default later can be told apart from
 * a value the player chose. Without it, "conflicts default to off from now on"
 * would silently flip the setting for everyone who had deliberately left it on.
 */
class SudomniaPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    init {
        migrate()
    }

    fun load(): Settings {
        val d = Settings()
        return Settings(
            showConflicts = prefs.getBoolean(KEY_CONFLICTS, d.showConflicts),
            highlightSameDigit = prefs.getBoolean(KEY_SAME_DIGIT, d.highlightSameDigit),
            highlightPeers = prefs.getBoolean(KEY_PEERS, d.highlightPeers),
            dimCompletedDigits = prefs.getBoolean(KEY_DIM_DIGITS, d.dimCompletedDigits),
            warnOnWrong = prefs.getBoolean(KEY_WARN_WRONG, d.warnOnWrong),
            themeMode = prefs.getString(KEY_THEME, null)
                ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: d.themeMode,
            language = AppLanguage.of(prefs.getString(KEY_LANGUAGE, null)),
        )
    }

    fun save(settings: Settings) {
        prefs.edit {
            putBoolean(KEY_CONFLICTS, settings.showConflicts)
            putBoolean(KEY_SAME_DIGIT, settings.highlightSameDigit)
            putBoolean(KEY_PEERS, settings.highlightPeers)
            putBoolean(KEY_DIM_DIGITS, settings.dimCompletedDigits)
            putBoolean(KEY_WARN_WRONG, settings.warnOnWrong)
            putString(KEY_THEME, settings.themeMode.name)
            putString(KEY_LANGUAGE, settings.language.name)
            putInt(KEY_VERSION, CURRENT_VERSION)
        }
    }

    // --- Statistics ---------------------------------------------------------

    fun loadStats(): Stats {
        val map = Level.entries.associateWith { level ->
            LevelStats(
                started = prefs.getInt(statKey(level, "started"), 0),
                solved = prefs.getInt(statKey(level, "solved"), 0),
                bestMs = prefs.getLong(statKey(level, "best"), 0L),
                solvedNoAids = prefs.getInt(statKey(level, "noaids"), 0),
                solvedNoHints = prefs.getInt(statKey(level, "nohints"), 0),
            )
        }
        return Stats(map)
    }

    fun saveStats(stats: Stats) {
        prefs.edit {
            for (level in Level.entries) {
                val s = stats[level]
                putInt(statKey(level, "started"), s.started)
                putInt(statKey(level, "solved"), s.solved)
                putLong(statKey(level, "best"), s.bestMs)
                putInt(statKey(level, "noaids"), s.solvedNoAids)
                putInt(statKey(level, "nohints"), s.solvedNoHints)
            }
        }
    }

    private fun statKey(level: Level, field: String) = "stat_${level.name}_$field"

    // --- History ------------------------------------------------------------

    fun loadHistory(): History = History.decode(prefs.getString(KEY_HISTORY, null))

    fun saveHistory(history: History) {
        prefs.edit { putString(KEY_HISTORY, History.encode(history)) }
    }

    // --- Running game ---------------------------------------------------

    fun loadGame(): GameSnapshot? = GameSnapshot.decode(prefs.getString(KEY_GAME, null))

    fun saveGame(snapshot: GameSnapshot) {
        prefs.edit { putString(KEY_GAME, snapshot.encode()) }
    }

    fun clearGame() {
        prefs.edit { remove(KEY_GAME) }
    }

    // --- Last ended game ----------------------------------------------------

    fun loadEnded(): EndedGame? {
        val snapshot = GameSnapshot.decode(prefs.getString(KEY_ENDED, null)) ?: return null
        val outcome = prefs.getString(KEY_ENDED_OUTCOME, null)?.firstOrNull()?.let { Outcome.of(it) }
            ?: return null
        return EndedGame(snapshot, outcome, prefs.getBoolean(KEY_ENDED_LIVES, true))
    }

    fun saveEnded(ended: EndedGame) {
        prefs.edit {
            putString(KEY_ENDED, ended.snapshot.encode())
            putString(KEY_ENDED_OUTCOME, ended.outcome.code.toString())
            putBoolean(KEY_ENDED_LIVES, ended.lives)
        }
    }

    private fun migrate() {
        val from = prefs.getInt(KEY_VERSION, 0)
        if (from == CURRENT_VERSION) return
        // Version 1 is the first release; nothing to move yet. Later steps go here,
        // one `if (from < n)` block each, in order.
        prefs.edit { putInt(KEY_VERSION, CURRENT_VERSION) }
    }

    companion object {
        /** For attachBaseContext, which runs before anything else of the app is reachable. */
        fun readLanguage(context: Context): AppLanguage = AppLanguage.of(
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null)
        )

        private const val FILE = "sudomnia"
        // 1: settings only. 2: statistics and the running game were added -- neither
        // existed before, so there's nothing to migrate. 3: warnOnWrong, a new toggle
        // defaulting to "off" -- the missing key returns exactly that default, so
        // again nothing to migrate. The number just records that this version knows
        // about the toggle.
        // 4: themeMode, a new choice defaulting to "follow the system" -- a missing
        // key returns exactly that, so nothing to migrate.
        // 5: language, defaulting to "follow the device" -- likewise nothing to migrate.
        private const val CURRENT_VERSION = 5

        private const val KEY_VERSION = "settings_version"
        private const val KEY_CONFLICTS = "show_conflicts"
        private const val KEY_SAME_DIGIT = "highlight_same_digit"
        private const val KEY_PEERS = "highlight_peers"
        private const val KEY_DIM_DIGITS = "dim_completed_digits"
        private const val KEY_WARN_WRONG = "warn_on_wrong"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_GAME = "current_game"
        private const val KEY_HISTORY = "game_history"
        private const val KEY_ENDED = "ended_game"
        private const val KEY_ENDED_OUTCOME = "ended_outcome"
        private const val KEY_ENDED_LIVES = "ended_lives"
    }
}
