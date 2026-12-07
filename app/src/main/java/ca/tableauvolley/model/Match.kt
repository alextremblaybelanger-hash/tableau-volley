package ca.tableauvolley.model

import java.io.Serializable

/** Les deux équipes. A = équipe 1 (bleue), B = équipe 2 (rouge). */
enum class Side {
    A, B;

    fun other(): Side = if (this == A) B else A
}

/** Règles du match, réglables par tournoi ou par Match simple. */
data class Rules(
    val pointsPerSet: Int = 25,
    val pointsLastSet: Int = 15,
    val setCount: Int = 3,
    val timeoutsPerSet: Int = 2,
    val timeoutSeconds: Int = 30,
    /** Proposer d'inverser les côtés quand une équipe atteint 8 au dernier set. */
    val switchAt8: Boolean = false,
    /** Maximum de points de suite au service ; 0 = désactivé. */
    val maxServePoints: Int = 0,
) : Serializable

enum class Phase {
    /** Match prêt, pas encore commencé. */
    WAITING,

    /** On attend la réponse à « Qui sert en premier ? ». */
    CHOOSE_SERVER,

    /** Le set est en cours. */
    PLAYING,

    /** Les 3 sets sont joués. */
    MATCH_OVER,
}

enum class LogKind { POINT, SERVE_CHANGE }

/** Une ligne de la liste des points du set. */
data class LogEntry(
    val set: Int,
    val side: Side,
    val scoreA: Int,
    val scoreB: Int,
    val kind: LogKind = LogKind.POINT,
) : Serializable

data class SetState(
    val a: Int = 0,
    val b: Int = 0,
    val timeoutsA: Int = 0,
    val timeoutsB: Int = 0,
    val firstServer: Side? = null,
    val winner: Side? = null,
) : Serializable {
    fun score(side: Side) = if (side == Side.A) a else b
    fun timeoutsUsed(side: Side) = if (side == Side.A) timeoutsA else timeoutsB
}

data class MatchState(
    val nameA: String = "ÉQUIPE 1",
    val nameB: String = "ÉQUIPE 2",
    val rules: Rules = Rules(),
    val phase: Phase = Phase.WAITING,
    /** Index du set en cours (0, 1, 2). */
    val setIndex: Int = 0,
    val sets: List<SetState> = listOf(SetState()),
    val serving: Side? = null,
    /** Points marqués de suite au service par l'équipe au service. */
    val servePoints: Int = 0,
    /** true = l'équipe B est à gauche. */
    val swapped: Boolean = false,
    val log: List<LogEntry> = emptyList(),
    val startedAt: Long = 0L,
    val endedAt: Long = 0L,
    /** Temps d'arrêt en cours. */
    val timeoutSide: Side? = null,
    val timeoutEndsAt: Long = 0L,
    /** Moment de la dernière fin de set (la télé montre FIN DU SET pendant 10 s). */
    val lastSetEndAt: Long = 0L,
    /** Le changement de côté à 8 a déjà été proposé dans le dernier set. */
    val switch8Asked: Boolean = false,
    /** Il faut proposer le changement de côté à 8 maintenant. */
    val switch8Pending: Boolean = false,

    // ----- Match de tournoi -----
    val tournamentId: String? = null,
    val matchId: String? = null,
    /** « MATCH #3 · 10:30 » */
    val matchLabel: String = "",
    /** Chemin du fichier du logo sur la tablette. */
    val logoA: String? = null,
    val logoB: String? = null,
    val logoOnlyA: Boolean = false,
    val logoOnlyB: Boolean = false,

    // ----- Décompte « DÉBUT DANS » (mode attente) -----
    /** Fin du décompte ; 0 = pas de décompte. */
    val countdownEndsAt: Long = 0L,
    /** Temps restant quand le décompte est sur pause ; -1 = pas sur pause. */
    val countdownPausedMs: Long = -1L,
) : Serializable {

    fun logo(side: Side) = if (side == Side.A) logoA else logoB
    fun logoOnly(side: Side) = if (side == Side.A) logoOnlyA else logoOnlyB
    val hasCountdown: Boolean get() = countdownEndsAt != 0L || countdownPausedMs >= 0

    fun countdownMs(now: Long): Long = when {
        countdownPausedMs >= 0 -> countdownPausedMs
        countdownEndsAt == 0L -> 0L
        else -> (countdownEndsAt - now).coerceAtLeast(0L)
    }

    val current: SetState get() = sets[setIndex]
    val isLastSet: Boolean get() = setIndex == rules.setCount - 1
    val targetPoints: Int get() = if (isLastSet) rules.pointsLastSet else rules.pointsPerSet

    fun name(side: Side) = if (side == Side.A) nameA else nameB

    /** Sets gagnés (sets terminés seulement). */
    fun setsWon(side: Side): Int = sets.count { it.winner == side }

    fun finishedSets(): List<SetState> = sets.filter { it.winner != null }

    fun timeoutsLeft(side: Side): Int = rules.timeoutsPerSet - current.timeoutsUsed(side)

    /** Le gagnant si on termine le set maintenant (null = égalité). */
    fun leader(): Side? = when {
        current.a > current.b -> Side.A
        current.b > current.a -> Side.B
        else -> null
    }

    fun leftSide(): Side = if (swapped) Side.B else Side.A
    fun rightSide(): Side = leftSide().other()

    fun elapsedMs(now: Long): Long = when {
        startedAt == 0L -> 0L
        endedAt != 0L -> endedAt - startedAt
        else -> now - startedAt
    }

    fun timeoutRemainingMs(now: Long): Long =
        if (timeoutSide == null) 0L else (timeoutEndsAt - now).coerceAtLeast(0L)

    fun currentLog(): List<LogEntry> = log.filter { it.set == setIndex }
}

/**
 * Toutes les actions du marqueur. Chaque fonction retourne le nouvel état ;
 * l'historique pour « Annuler » est géré par [MatchController].
 */
object MatchRules {

    fun start(s: MatchState, now: Long): MatchState =
        if (s.phase != Phase.WAITING) s
        else s.copy(phase = Phase.CHOOSE_SERVER, startedAt = now)

    /** Les sets 1 et 3 demandent qui sert ; le set 2 commence avec l'autre équipe. */
    fun needsServerChoice(setIndex: Int, rules: Rules): Boolean =
        setIndex == 0 || setIndex == rules.setCount - 1

    fun chooseServer(s: MatchState, side: Side): MatchState {
        if (s.phase != Phase.CHOOSE_SERVER) return s
        val sets = s.sets.toMutableList()
        sets[s.setIndex] = sets[s.setIndex].copy(firstServer = side)
        return s.copy(phase = Phase.PLAYING, serving = side, servePoints = 0, sets = sets)
    }

    fun point(s: MatchState, side: Side): MatchState {
        if (s.phase != Phase.PLAYING) return s
        val cur = s.current
        val newSet = if (side == Side.A) cur.copy(a = cur.a + 1) else cur.copy(b = cur.b + 1)
        val sets = s.sets.toMutableList().also { it[s.setIndex] = newSet }
        val log = s.log.toMutableList()
        log += LogEntry(s.setIndex, side, newSet.a, newSet.b)

        var serving = side
        var servePoints: Int
        if (s.serving == side) {
            servePoints = s.servePoints + 1
            val max = s.rules.maxServePoints
            if (max > 0 && servePoints >= max) {
                serving = side.other()
                servePoints = 0
                log += LogEntry(s.setIndex, serving, newSet.a, newSet.b, LogKind.SERVE_CHANGE)
            }
        } else {
            // Gain de l'échange en réception : l'équipe prend le service, le compte repart à 0.
            servePoints = 0
        }

        var pending = s.switch8Pending
        var asked = s.switch8Asked
        if (s.rules.switchAt8 && s.isLastSet && !asked && (newSet.a >= 8 || newSet.b >= 8)) {
            pending = true
            asked = true
        }

        return s.copy(
            sets = sets,
            log = log,
            serving = serving,
            servePoints = servePoints,
            switch8Pending = pending,
            switch8Asked = asked,
        )
    }

    /** −1 : corrige une erreur ancienne. Le service ne change pas. */
    fun minus(s: MatchState, side: Side): MatchState {
        if (s.phase != Phase.PLAYING) return s
        val cur = s.current
        if (cur.score(side) == 0) return s
        val newSet = if (side == Side.A) cur.copy(a = cur.a - 1) else cur.copy(b = cur.b - 1)
        val sets = s.sets.toMutableList().also { it[s.setIndex] = newSet }
        // Retire le dernier point de cette équipe dans la liste, puis recalcule les pointages suivants.
        val log = s.log.toMutableList()
        val idx = log.indexOfLast { it.set == s.setIndex && it.side == side && it.kind == LogKind.POINT }
        if (idx >= 0) {
            log.removeAt(idx)
            for (i in idx until log.size) {
                val e = log[i]
                if (e.set != s.setIndex) continue
                log[i] = if (side == Side.A) e.copy(scoreA = e.scoreA - 1) else e.copy(scoreB = e.scoreB - 1)
            }
        }
        return s.copy(sets = sets, log = log)
    }

    fun timeout(s: MatchState, side: Side, now: Long): MatchState {
        if (s.phase != Phase.PLAYING || s.timeoutSide != null) return s
        if (s.timeoutsLeft(side) <= 0) return s
        val cur = s.current
        val newSet = if (side == Side.A) cur.copy(timeoutsA = cur.timeoutsA + 1) else cur.copy(timeoutsB = cur.timeoutsB + 1)
        val sets = s.sets.toMutableList().also { it[s.setIndex] = newSet }
        return s.copy(
            sets = sets,
            timeoutSide = side,
            timeoutEndsAt = now + s.rules.timeoutSeconds * 1000L,
        )
    }

    /** Fin du temps d'arrêt (à 0:00 ou « Terminer maintenant »). Il reste compté. */
    fun endTimeout(s: MatchState): MatchState = s.copy(timeoutSide = null, timeoutEndsAt = 0L)

    /** « Annuler le temps d'arrêt » : il n'est pas compté. */
    fun cancelTimeout(s: MatchState): MatchState {
        val side = s.timeoutSide ?: return s
        val cur = s.current
        val newSet = if (side == Side.A) cur.copy(timeoutsA = (cur.timeoutsA - 1).coerceAtLeast(0))
        else cur.copy(timeoutsB = (cur.timeoutsB - 1).coerceAtLeast(0))
        val sets = s.sets.toMutableList().also { it[s.setIndex] = newSet }
        return s.copy(sets = sets, timeoutSide = null, timeoutEndsAt = 0L)
    }

    fun swapSides(s: MatchState): MatchState = s.copy(swapped = !s.swapped)

    /** Décompte « DÉBUT DANS » : ajouter ou enlever du temps (en ms). */
    fun shiftCountdown(s: MatchState, deltaMs: Long, now: Long): MatchState {
        val left = (s.countdownMs(now) + deltaMs).coerceAtLeast(0L)
        return if (s.countdownPausedMs >= 0) s.copy(countdownPausedMs = left)
        else s.copy(countdownEndsAt = now + left, countdownPausedMs = -1L)
    }

    fun toggleCountdownPause(s: MatchState, now: Long): MatchState =
        if (s.countdownPausedMs >= 0) s.copy(countdownEndsAt = now + s.countdownPausedMs, countdownPausedMs = -1L)
        else s.copy(countdownPausedMs = s.countdownMs(now))

    /** Réponse à la question du changement de côté à 8 points. */
    fun answerSwitch8(s: MatchState, swap: Boolean): MatchState =
        s.copy(switch8Pending = false, swapped = if (swap) !s.swapped else s.swapped)

    /**
     * Termine le set en cours. Refusé en cas d'égalité.
     * Après le dernier set, le match est terminé.
     */
    fun endSet(s: MatchState, swap: Boolean, now: Long): MatchState {
        if (s.phase != Phase.PLAYING) return s
        val winner = s.leader() ?: return s
        val sets = s.sets.toMutableList()
        sets[s.setIndex] = s.current.copy(winner = winner)
        val base = s.copy(
            sets = sets,
            timeoutSide = null,
            timeoutEndsAt = 0L,
            switch8Pending = false,
            lastSetEndAt = now,
        )
        if (s.isLastSet) {
            return base.copy(phase = Phase.MATCH_OVER, endedAt = now, serving = null)
        }
        val next = s.setIndex + 1
        val swapped = if (swap) !s.swapped else s.swapped
        sets += SetState()
        return if (needsServerChoice(next, s.rules)) {
            base.copy(
                setIndex = next, sets = sets, swapped = swapped,
                phase = Phase.CHOOSE_SERVER, serving = null, servePoints = 0,
            )
        } else {
            // Set 2 : l'équipe qui recevait au début du set 1 sert.
            val first = (s.sets[0].firstServer ?: Side.A).other()
            sets[next] = sets[next].copy(firstServer = first)
            base.copy(
                setIndex = next, sets = sets, swapped = swapped,
                phase = Phase.PLAYING, serving = first, servePoints = 0,
            )
        }
    }
}

/** Garde l'état et l'historique pour « Annuler ». */
class MatchController(initial: MatchState, history: List<MatchState> = emptyList()) {
    var state: MatchState = initial
        private set
    private val undoStack = ArrayDeque(history)

    val history: List<MatchState> get() = undoStack.toList()
    val canUndo: Boolean get() = undoStack.isNotEmpty()

    /** Annuler maintenant ramènerait au match en attente (« Revenir en attente ? »). */
    val undoReturnsToWaiting: Boolean
        get() = undoStack.lastOrNull()?.phase == Phase.WAITING && state.phase != Phase.WAITING

    fun apply(change: (MatchState) -> MatchState): Boolean {
        val next = change(state)
        if (next == state) return false
        undoStack.addLast(state)
        while (undoStack.size > MAX_HISTORY) undoStack.removeFirst()
        state = next
        return true
    }

    /** Change l'état sans l'ajouter à l'historique (ex. fin automatique du temps d'arrêt). */
    fun replace(next: MatchState) {
        state = next
    }

    fun undo(): Boolean {
        val prev = undoStack.removeLastOrNull() ?: return false
        // Un temps d'arrêt terminé automatiquement ne revient pas avec Annuler.
        state = if (prev.timeoutSide != null && state.timeoutSide == null && prev.timeoutEndsAt <= System.currentTimeMillis()) {
            prev.copy(timeoutSide = null, timeoutEndsAt = 0L)
        } else prev
        return true
    }

    companion object {
        const val MAX_HISTORY = 300
    }
}
