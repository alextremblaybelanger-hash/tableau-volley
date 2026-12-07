package ca.tableauvolley

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ca.tableauvolley.model.MatchController
import ca.tableauvolley.model.MatchRules
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Rules
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.util.concurrent.Executors

enum class Screen { HOME, SIMPLE_SETUP, MATCH, TV_PREVIEW }

/** Ce qu'on garde sur la tablette : le match en cours et son historique pour Annuler. */
private class SavedMatch(
    val state: MatchState,
    val history: List<MatchState>,
) : java.io.Serializable

class AppModel(context: Context) {
    private val file = File(context.filesDir, "match-en-cours.bin")
    private val prefs = context.getSharedPreferences("tableau", Context.MODE_PRIVATE)
    private val io = Executors.newSingleThreadExecutor()

    private var controller: MatchController? = null

    var screen by mutableStateOf(Screen.HOME)
    var match by mutableStateOf<MatchState?>(null)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var undoReturnsToWaiting by mutableStateOf(false)
        private set
    var tvDark by mutableStateOf(prefs.getBoolean("tvDark", true))
        private set

    init {
        load()?.let {
            controller = MatchController(it.state, it.history)
            sync(save = false)
            // Si l'app a été fermée pendant un match, on revient directement dessus.
            if (it.state.phase != Phase.MATCH_OVER) screen = Screen.MATCH
        }
    }

    // ---------- Match ----------

    fun newSimpleMatch(nameA: String, nameB: String, rules: Rules) {
        prefs.edit()
            .putString("nameA", nameA).putString("nameB", nameB)
            .putInt("pts", rules.pointsPerSet).putInt("ptsLast", rules.pointsLastSet)
            .putInt("to", rules.timeoutsPerSet).putInt("toSec", rules.timeoutSeconds)
            .putBoolean("sw8", rules.switchAt8).putInt("maxServe", rules.maxServePoints)
            .apply()
        val c = MatchController(MatchState(nameA = nameA, nameB = nameB, rules = rules))
        c.apply { MatchRules.start(it, System.currentTimeMillis()) }
        controller = c
        sync()
        screen = Screen.MATCH
    }

    fun lastNames(): Pair<String, String> =
        (prefs.getString("nameA", "ÉQUIPE 1") ?: "ÉQUIPE 1") to (prefs.getString("nameB", "ÉQUIPE 2") ?: "ÉQUIPE 2")

    fun lastRules(): Rules = Rules(
        pointsPerSet = prefs.getInt("pts", 25),
        pointsLastSet = prefs.getInt("ptsLast", 15),
        timeoutsPerSet = prefs.getInt("to", 2),
        timeoutSeconds = prefs.getInt("toSec", 30),
        switchAt8 = prefs.getBoolean("sw8", false),
        maxServePoints = prefs.getInt("maxServe", 0),
    )

    fun act(change: (MatchState) -> MatchState) {
        val c = controller ?: return
        if (c.apply(change)) sync()
    }

    fun undo() {
        val c = controller ?: return
        if (c.undo()) sync()
    }

    /** Appelé plusieurs fois par seconde : termine le temps d'arrêt à 0:00. */
    fun tick(now: Long) {
        val c = controller ?: return
        val s = c.state
        if (s.timeoutSide != null && now >= s.timeoutEndsAt) {
            c.replace(MatchRules.endTimeout(s))
            sync()
        }
    }

    fun abandonMatch() {
        controller = null
        match = null
        canUndo = false
        undoReturnsToWaiting = false
        io.execute { file.delete() }
        screen = Screen.HOME
    }

    fun chooseTvDark(dark: Boolean) {
        tvDark = dark
        prefs.edit().putBoolean("tvDark", dark).apply()
    }

    private fun sync(save: Boolean = true) {
        val c = controller ?: return
        match = c.state
        canUndo = c.canUndo
        undoReturnsToWaiting = c.undoReturnsToWaiting
        if (save) {
            val snapshot = SavedMatch(c.state, c.history)
            io.execute { write(snapshot) }
        }
    }

    // ---------- Sauvegarde ----------

    private fun write(m: SavedMatch) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            ObjectOutputStream(tmp.outputStream().buffered()).use { it.writeObject(m) }
            tmp.renameTo(file)
        } catch (_: Exception) {
        }
    }

    private fun load(): SavedMatch? = try {
        if (!file.exists()) null
        else ObjectInputStream(file.inputStream().buffered()).use { it.readObject() as SavedMatch }
    } catch (_: Exception) {
        // Sauvegarde d'une ancienne version de l'app : on repart à neuf.
        null
    }
}
