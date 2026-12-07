package ca.tableauvolley

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ca.tableauvolley.data.Db
import ca.tableauvolley.model.MatchController
import ca.tableauvolley.model.MatchRules
import ca.tableauvolley.model.MatchState
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.Phase
import ca.tableauvolley.model.Rules
import ca.tableauvolley.model.Side
import ca.tableauvolley.model.TMatch
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.Executors

enum class Screen { HOME, SIMPLE_SETUP, MATCH, TV_PREVIEW, TOURNAMENTS, WIZARD }

/** Ce qu'on garde sur la tablette : le match en cours et son historique pour Annuler. */
private class SavedMatch(
    val state: MatchState,
    val history: List<MatchState>,
) : java.io.Serializable

class AppModel(context: Context) {
    private val file = File(context.filesDir, "match-en-cours.bin")
    private val prefs = context.getSharedPreferences("tableau", Context.MODE_PRIVATE)
    private val io = Executors.newSingleThreadExecutor()

    val db = Db(context)

    /** Synchronisation automatique avec Supabase. */
    val sync = ca.tableauvolley.data.Sync(
        db,
        { prefs.getString("lastPull", "") ?: "" },
        { prefs.edit().putString("lastPull", it).apply() },
    )

    /** Identifiant de cette tablette (pour savoir qui a lancé un match). */
    val deviceId: String = prefs.getString("deviceId", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("deviceId", it).apply()
    }

    private var controller: MatchController? = null

    /** Diffusion vers la télé (créée par l'activité). */
    var cast: ca.tableauvolley.cast.CastManager? = null

    var screen by mutableStateOf(Screen.HOME)
    var match by mutableStateOf<MatchState?>(null)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var undoReturnsToWaiting by mutableStateOf(false)
        private set
    var tvDark by mutableStateOf(prefs.getBoolean("tvDark", true))
        private set

    /** Tournoi ouvert dans les 3 étapes (création ou modification). */
    var editingTournamentId by mutableStateOf<String?>(null)
    var editingIsNew by mutableStateOf(false)

    /** « Afficher un test » : la télé montre un tableau d'exemple pendant quelques secondes. */
    var tvTest by mutableStateOf(false)

    /** Ce que la télé doit afficher (le match, ou le tableau d'essai). */
    fun tvBoard(): MatchState? = if (tvTest) TEST_BOARD else match

    /** Message bref affiché en haut de la liste des tournois. */
    var toast by mutableStateOf<String?>(null)

    private var unlockedUntil by mutableLongStateOf(0L)

    init {
        load()?.let {
            controller = MatchController(it.state, it.history)
            sync(save = false)
            // Si l'app a été fermée pendant un match, on revient directement dessus.
            if (it.state.phase != Phase.MATCH_OVER && it.state.phase != Phase.WAITING) screen = Screen.MATCH
        }
    }

    // =================================================================
    // NIP
    // =================================================================

    fun isUnlocked() = System.currentTimeMillis() < unlockedUntil

    fun tryPin(pin: String): Boolean {
        val ok = pin == (prefs.getString("pin", "1234") ?: "1234")
        if (ok) unlockedUntil = System.currentTimeMillis() + 5 * 60_000L
        return ok
    }

    // =================================================================
    // Match simple
    // =================================================================

    fun newSimpleMatch(nameA: String, nameB: String, rules: Rules) {
        prefs.edit()
            .putString("nameA", nameA).putString("nameB", nameB)
            .putInt("pts", rules.pointsPerSet).putInt("ptsLast", rules.pointsLastSet)
            .putInt("to", rules.timeoutsPerSet).putInt("toSec", rules.timeoutSeconds)
            .putBoolean("sw8", rules.switchAt8).putInt("maxServe", rules.maxServePoints)
            .apply()
        releaseCurrentTournamentMatch()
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

    // =================================================================
    // Tournois
    // =================================================================

    /** Un match est en cours (commencé, pas terminé) sur cette tablette. */
    fun hasLiveMatch(): Boolean = match?.let { it.phase == Phase.PLAYING || it.phase == Phase.CHOOSE_SERVER } ?: false

    /**
     * Toucher la carte d'un tournoi : retourne au match en cours de ce tournoi,
     * sinon prépare le prochain match en attente. Retourne false si un autre match joue.
     */
    fun openTournament(tournamentId: String): Boolean {
        val m = match
        if (m != null && m.tournamentId == tournamentId && m.phase != Phase.MATCH_OVER) {
            screen = Screen.MATCH
            return true
        }
        if (hasLiveMatch()) return false
        val next = nextMatch(tournamentId, exclude = null)
        if (next != null) loadWaiting(next) else {
            // Aucun match à venir : écran d'attente vide, avec Match rapide.
            releaseCurrentTournamentMatch()
            val t = db.tournament(tournamentId) ?: return true
            controller = MatchController(MatchState(nameA = "—", nameB = "—", rules = t.rules, tournamentId = tournamentId, matchLabel = "AUCUN MATCH À VENIR"))
            sync()
        }
        screen = Screen.MATCH
        return true
    }

    /** Matchs du tournoi pas encore terminés, dans l'ordre de l'horaire. */
    fun upcoming(tournamentId: String): List<TMatch> =
        db.matchesOf(tournamentId).filter { it.status != MatchStatus.DONE }

    fun liveElsewhere(m: TMatch) = m.status == MatchStatus.LIVE && m.device != deviceId

    private fun nextMatch(tournamentId: String, exclude: String?): TMatch? =
        upcoming(tournamentId).firstOrNull { it.id != exclude && it.status == MatchStatus.PLANNED }

    fun matchLabel(m: TMatch): String {
        val t = ca.tableauvolley.ui.hFormat(m.time).uppercase()
        val t2 = db.tournament(m.tournamentId)
        val multiDay = t2 != null && t2.days().size > 1
        val day = if (multiDay) " · " + dayShort(m.day).uppercase() else ""
        return "MATCH #${db.numberOf(m)} · $t$day"
    }

    /** Met un match du tournoi en attente sur cette tablette (et sur la télé). */
    fun loadWaiting(m: TMatch) {
        if (hasLiveMatch()) return
        releaseCurrentTournamentMatch()
        val t = db.tournament(m.tournamentId) ?: return
        val a = db.team(m.teamA)
        val b = db.team(m.teamB)
        val now = System.currentTimeMillis()
        val start = m.startMillis()
        controller = MatchController(
            MatchState(
                nameA = a?.name ?: "ÉQUIPE 1",
                nameB = b?.name ?: "ÉQUIPE 2",
                rules = t.rules,
                tournamentId = t.id,
                matchId = m.id,
                matchLabel = matchLabel(m),
                logoA = db.logoFile(a)?.absolutePath,
                logoB = db.logoFile(b)?.absolutePath,
                logoOnlyA = a?.logoOnly == true && db.logoFile(a) != null,
                logoOnlyB = b?.logoOnly == true && db.logoFile(b) != null,
                // Décompte jusqu'à l'heure prévue si le match commence dans moins d'une heure, sinon 5:00.
                countdownEndsAt = if (start > now && start - now <= 60 * 60_000L) start else now + 5 * 60_000L,
            ),
        )
        sync()
    }

    /** « + Match rapide » : deux équipes choisies à la main, ajoutées à l'horaire maintenant. */
    fun quickMatch(tournamentId: String, teamA: String, teamB: String) {
        val now = LocalTime.now()
        val m = TMatch(
            tournamentId = tournamentId,
            day = LocalDate.now().toString(),
            time = "%02d:%02d".format(now.hour, now.minute),
            teamA = teamA,
            teamB = teamB,
        )
        db.saveMatch(m)
        loadWaiting(m)
    }

    /** Après la fin du match : prépare le match suivant de l'horaire. */
    fun goToNextMatch() {
        val m = match ?: return
        val tid = m.tournamentId ?: return
        val next = nextMatch(tid, exclude = m.matchId)
        if (next != null) {
            controller = null
            match = null
            loadWaiting(next)
        } else {
            toast = "Tous les matchs du tournoi sont joués"
            screen = Screen.TOURNAMENTS
        }
    }

    /** Si un match de tournoi était en attente ou commencé ici, il redevient « prévu ». */
    private fun releaseCurrentTournamentMatch() {
        val m = match ?: return
        if (m.matchId != null && m.phase != Phase.MATCH_OVER) {
            db.setMatchStatus(m.matchId, MatchStatus.PLANNED, null)
        }
    }

    fun backFromMatch() {
        screen = if (match?.tournamentId != null) Screen.TOURNAMENTS else Screen.HOME
    }

    fun startEditing(tournamentId: String, isNew: Boolean) {
        editingTournamentId = tournamentId
        editingIsNew = isNew
        screen = Screen.WIZARD
    }

    // =================================================================
    // Actions du match
    // =================================================================

    fun act(change: (MatchState) -> MatchState) {
        val c = controller ?: return
        val before = c.state
        if (c.apply(change)) {
            afterChange(before, c.state)
            sync()
        }
    }

    fun undo() {
        val c = controller ?: return
        val before = c.state
        if (c.undo()) {
            afterChange(before, c.state)
            sync()
        }
    }

    /** Change l'état sans l'ajouter à l'historique (décompte d'attente). */
    fun adjust(change: (MatchState) -> MatchState) {
        val c = controller ?: return
        c.replace(change(c.state))
        sync()
    }

    /** Tient l'horaire du tournoi à jour : match lancé, terminé, ou remis en attente. */
    private fun afterChange(before: MatchState, after: MatchState) {
        val id = after.matchId ?: return
        if (before.phase == after.phase) return
        when (after.phase) {
            Phase.WAITING -> db.setMatchStatus(id, MatchStatus.PLANNED, null)
            Phase.MATCH_OVER -> db.setMatchStatus(id, MatchStatus.DONE, deviceId, after.setsWon(Side.A), after.setsWon(Side.B))
            else -> if (before.phase == Phase.WAITING || before.phase == Phase.MATCH_OVER) {
                db.setMatchStatus(id, MatchStatus.LIVE, deviceId)
            }
        }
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
        releaseCurrentTournamentMatch()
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

    companion object {
        private val TEST_BOARD = MatchState(
            nameA = "ÉQUIPE 1", nameB = "ÉQUIPE 2", phase = Phase.PLAYING, serving = Side.A,
            sets = listOf(ca.tableauvolley.model.SetState(a = 12, b = 9)), startedAt = System.currentTimeMillis(),
        )
        private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.CANADA_FRENCH)

        fun dayShort(day: String): String =
            runCatching { LocalDate.parse(day).format(dayFmt) }.getOrDefault(day)
    }
}
