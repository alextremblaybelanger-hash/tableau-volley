package ca.tableauvolley.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ca.tableauvolley.model.Json
import ca.tableauvolley.model.Json.localDeleted
import ca.tableauvolley.model.Json.localDirty
import ca.tableauvolley.model.Json.localLogo
import ca.tableauvolley.model.Json.localTime
import ca.tableauvolley.model.MatchStatus
import ca.tableauvolley.model.TMatch
import ca.tableauvolley.model.Team
import ca.tableauvolley.model.Tournament
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Base de données locale de la tablette : équipes, tournois, matchs.
 * Tout est gardé dans un fichier et sauvegardé à chaque changement.
 */
class Db(context: Context) {
    private val file = File(context.filesDir, "tournois.json")
    val logoDir = File(context.filesDir, "logos").apply { mkdirs() }
    private val io = Executors.newSingleThreadExecutor()

    var teams by mutableStateOf(listOf<Team>())
        private set
    var tournaments by mutableStateOf(listOf<Tournament>())
        private set
    var matches by mutableStateOf(listOf<TMatch>())
        private set

    /** Augmente à chaque changement local (sert à lancer la synchronisation). */
    var localChanges by mutableIntStateOf(0)
        private set

    init {
        load()
    }

    // ---------- Lecture ----------

    fun liveTeams() = teams.filter { !it.deleted }.sortedBy { it.name }
    fun liveTournaments() = tournaments.filter { !it.deleted }.sortedByDescending { it.start }
    fun team(id: String?) = teams.firstOrNull { it.id == id }
    fun tournament(id: String?) = tournaments.firstOrNull { it.id == id && !it.deleted }

    /** Matchs d'un tournoi, dans l'ordre de l'horaire. */
    fun matchesOf(tournamentId: String) = matches
        .filter { it.tournamentId == tournamentId && !it.deleted }
        .sortedWith(compareBy({ it.day }, { it.time }, { it.updatedAt }))

    /** Numéro du match dans l'horaire (#1, #2…). */
    fun numberOf(m: TMatch): Int = matchesOf(m.tournamentId).indexOfFirst { it.id == m.id } + 1

    fun logoFile(team: Team?): File? =
        team?.logo?.let { File(logoDir, it) }?.takeIf { it.exists() }

    // ---------- Écriture (locale) ----------

    fun saveTeam(t: Team) {
        teams = teams.filter { it.id != t.id } + t.copy(updatedAt = now(), dirty = true)
        changed()
    }

    fun deleteTeam(id: String) {
        teams.firstOrNull { it.id == id }?.let { saveTeam(it.copy(deleted = true)) }
    }

    fun saveTournament(t: Tournament) {
        tournaments = tournaments.filter { it.id != t.id } + t.copy(updatedAt = now(), dirty = true)
        changed()
    }

    fun deleteTournament(id: String) {
        tournaments.firstOrNull { it.id == id }?.let {
            tournaments = tournaments.filter { x -> x.id != id } + it.copy(deleted = true, updatedAt = now(), dirty = true)
        }
        matches = matches.map { if (it.tournamentId == id && !it.deleted) it.copy(deleted = true, updatedAt = now(), dirty = true) else it }
        changed()
    }

    fun saveMatch(m: TMatch) {
        matches = matches.filter { it.id != m.id } + m.copy(updatedAt = now(), dirty = true)
        changed()
    }

    fun deleteMatch(id: String) {
        matches.firstOrNull { it.id == id }?.let { saveMatch(it.copy(deleted = true)) }
    }

    fun setMatchStatus(id: String?, status: String, device: String?, setsA: Int = 0, setsB: Int = 0) {
        val m = matches.firstOrNull { it.id == id } ?: return
        saveMatch(m.copy(status = status, device = if (status == MatchStatus.PLANNED) null else device, setsA = setsA, setsB = setsB))
    }

    // ---------- Synchronisation ----------

    /** Ce qui reste à envoyer à Supabase. */
    fun dirtyTeams() = teams.filter { it.dirty }
    fun dirtyTournaments() = tournaments.filter { it.dirty }
    fun dirtyMatches() = matches.filter { it.dirty }

    /** Marque comme envoyés (seulement si rien n'a changé depuis). */
    fun markSent(teamIds: Map<String, Long>, tournamentIds: Map<String, Long>, matchIds: Map<String, Long>) {
        teams = teams.map { if (teamIds[it.id] == it.updatedAt) it.copy(dirty = false) else it }
        tournaments = tournaments.map { if (tournamentIds[it.id] == it.updatedAt) it.copy(dirty = false) else it }
        matches = matches.map { if (matchIds[it.id] == it.updatedAt) it.copy(dirty = false) else it }
        persist()
    }

    /** Applique ce qui vient de Supabase quand c'est plus récent que la version locale. */
    fun mergeRemote(remoteTeams: List<Team>, remoteTournaments: List<Tournament>, remoteMatches: List<TMatch>) {
        if (remoteTeams.isEmpty() && remoteTournaments.isEmpty() && remoteMatches.isEmpty()) return
        teams = merge(teams, remoteTeams, { it.id }, { it.updatedAt }) { remote, local -> remote.copy(logo = if (local?.logoUrl == remote.logoUrl) local?.logo else null) }
        tournaments = merge(tournaments, remoteTournaments, { it.id }, { it.updatedAt }) { r, _ -> r }
        matches = merge(matches, remoteMatches, { it.id }, { it.updatedAt }) { r, _ -> r }
        persist()
    }

    fun setTeamLogoFile(teamId: String, fileName: String) {
        teams = teams.map { if (it.id == teamId) it.copy(logo = fileName) else it }
        persist()
    }

    fun setTeamLogoUrl(teamId: String, url: String, updatedAt: Long) {
        teams = teams.map { if (it.id == teamId && it.updatedAt == updatedAt) it.copy(logoUrl = url) else it }
        persist()
    }

    private fun <T> merge(
        local: List<T>,
        remote: List<T>,
        id: (T) -> String,
        time: (T) -> Long,
        adopt: (remote: T, local: T?) -> T,
    ): List<T> {
        val map = LinkedHashMap<String, T>()
        local.forEach { map[id(it)] = it }
        remote.forEach { r ->
            val l = map[id(r)]
            if (l == null || time(r) > time(l)) map[id(r)] = adopt(r, l)
        }
        return map.values.toList()
    }

    // ---------- Fichier ----------

    private fun now() = System.currentTimeMillis()

    private fun changed() {
        localChanges++
        persist()
    }

    private fun persist() {
        val o = JSONObject()
            .put("teams", JSONArray(teams.map { Json.teamLocal(it) }))
            .put("tournaments", JSONArray(tournaments.map { Json.tournamentLocal(it) }))
            .put("matches", JSONArray(matches.map { Json.matchLocal(it) }))
        val text = o.toString()
        io.execute {
            try {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
            } catch (_: Exception) {
            }
        }
    }

    private fun load() {
        try {
            if (!file.exists()) return
            val o = JSONObject(file.readText())
            o.optJSONArray("teams")?.let { a ->
                teams = List(a.length()) { i ->
                    val x = a.getJSONObject(i)
                    Json.team(x, x.localTime(), x.localDeleted(), x.localDirty(), x.localLogo())
                }
            }
            o.optJSONArray("tournaments")?.let { a ->
                tournaments = List(a.length()) { i ->
                    val x = a.getJSONObject(i)
                    Json.tournament(x, x.localTime(), x.localDeleted(), x.localDirty())
                }
            }
            o.optJSONArray("matches")?.let { a ->
                matches = List(a.length()) { i ->
                    val x = a.getJSONObject(i)
                    Json.match(x, x.localTime(), x.localDeleted(), x.localDirty())
                }
            }
        } catch (_: Exception) {
        }
    }
}

/** Logos chargés en mémoire, une seule fois par fichier. */
object LogoCache {
    private val cache = HashMap<String, ImageBitmap?>()

    fun get(path: String?): ImageBitmap? {
        if (path == null) return null
        return cache.getOrPut(path) {
            try {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun put(path: String, bmp: Bitmap) {
        cache[path] = bmp.asImageBitmap()
    }
}
