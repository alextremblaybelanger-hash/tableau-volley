package ca.tableauvolley.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

/** Une équipe de la banque, gardée d'un tournoi à l'autre. */
data class Team(
    val id: String = newId(),
    val name: String,
    /** Nom du fichier du logo sur la tablette (dossier logos), ou null. */
    val logo: String? = null,
    /** Le logo contient déjà le nom : on montre le logo seul. */
    val logoOnly: Boolean = false,
    /** Adresse du logo dans Supabase (pour les autres tablettes). */
    val logoUrl: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    /** Changé sur cette tablette, pas encore envoyé à Supabase. */
    val dirty: Boolean = true,
)

data class Tournament(
    val id: String = newId(),
    val name: String = "Nouveau tournoi",
    val place: String = "",
    /** Dates au format AAAA-MM-JJ. */
    val start: String = LocalDate.now().toString(),
    val end: String = LocalDate.now().toString(),
    val rules: Rules = Rules(),
    val teamIds: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = true,
) {
    fun days(): List<LocalDate> {
        val s = runCatching { LocalDate.parse(start) }.getOrDefault(LocalDate.now())
        val e = runCatching { LocalDate.parse(end) }.getOrDefault(s).let { if (it.isBefore(s)) s else it }
        val out = mutableListOf<LocalDate>()
        var d = s
        while (!d.isAfter(e) && out.size < 14) {
            out += d
            d = d.plusDays(1)
        }
        return out
    }
}

object MatchStatus {
    const val PLANNED = "planned"
    const val LIVE = "live"
    const val DONE = "done"
}

/** Un match prévu dans l'horaire du tournoi. */
data class TMatch(
    val id: String = newId(),
    val tournamentId: String,
    /** AAAA-MM-JJ */
    val day: String,
    /** HH:MM */
    val time: String,
    val teamA: String,
    val teamB: String,
    val status: String = MatchStatus.PLANNED,
    /** Tablette qui a lancé le match. */
    val device: String? = null,
    val setsA: Int = 0,
    val setsB: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val deleted: Boolean = false,
    val dirty: Boolean = true,
) {
    fun startMillis(): Long = runCatching {
        LocalDateTime.of(LocalDate.parse(day), LocalTime.parse(time))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrDefault(0L)
}

// ---------------------------------------------------------------------
// Conversion JSON (fichier local et Supabase)
// ---------------------------------------------------------------------

object Json {
    fun rules(r: Rules) = JSONObject()
        .put("pointsPerSet", r.pointsPerSet)
        .put("pointsLastSet", r.pointsLastSet)
        .put("setCount", r.setCount)
        .put("timeoutsPerSet", r.timeoutsPerSet)
        .put("timeoutSeconds", r.timeoutSeconds)
        .put("switchAt8", r.switchAt8)
        .put("maxServePoints", r.maxServePoints)

    fun rules(o: JSONObject?): Rules {
        if (o == null) return Rules()
        val d = Rules()
        return Rules(
            pointsPerSet = o.optInt("pointsPerSet", d.pointsPerSet),
            pointsLastSet = o.optInt("pointsLastSet", d.pointsLastSet),
            setCount = o.optInt("setCount", d.setCount),
            timeoutsPerSet = o.optInt("timeoutsPerSet", d.timeoutsPerSet),
            timeoutSeconds = o.optInt("timeoutSeconds", d.timeoutSeconds),
            switchAt8 = o.optBoolean("switchAt8", d.switchAt8),
            maxServePoints = o.optInt("maxServePoints", d.maxServePoints),
        )
    }

    /** Données partagées d'une équipe (sans le fichier local). */
    fun team(t: Team) = JSONObject()
        .put("id", t.id)
        .put("name", t.name)
        .put("logoOnly", t.logoOnly)
        .put("logoUrl", t.logoUrl ?: JSONObject.NULL)

    fun teamLocal(t: Team) = team(t)
        .put("logo", t.logo ?: JSONObject.NULL)
        .put("updatedAt", t.updatedAt)
        .put("deleted", t.deleted)
        .put("dirty", t.dirty)

    fun team(o: JSONObject, updatedAt: Long, deleted: Boolean, dirty: Boolean, logo: String?) = Team(
        id = o.getString("id"),
        name = o.optString("name", "ÉQUIPE"),
        logo = logo,
        logoOnly = o.optBoolean("logoOnly", false),
        logoUrl = o.optStringOrNull("logoUrl"),
        updatedAt = updatedAt,
        deleted = deleted,
        dirty = dirty,
    )

    fun tournament(t: Tournament) = JSONObject()
        .put("id", t.id)
        .put("name", t.name)
        .put("place", t.place)
        .put("start", t.start)
        .put("end", t.end)
        .put("rules", rules(t.rules))
        .put("teamIds", JSONArray(t.teamIds))

    fun tournamentLocal(t: Tournament) = tournament(t)
        .put("updatedAt", t.updatedAt)
        .put("deleted", t.deleted)
        .put("dirty", t.dirty)

    fun tournament(o: JSONObject, updatedAt: Long, deleted: Boolean, dirty: Boolean): Tournament {
        val ids = o.optJSONArray("teamIds")
        return Tournament(
            id = o.getString("id"),
            name = o.optString("name", "Tournoi"),
            place = o.optString("place", ""),
            start = o.optString("start", LocalDate.now().toString()),
            end = o.optString("end", LocalDate.now().toString()),
            rules = rules(o.optJSONObject("rules")),
            teamIds = if (ids == null) emptyList() else List(ids.length()) { ids.getString(it) },
            updatedAt = updatedAt,
            deleted = deleted,
            dirty = dirty,
        )
    }

    fun match(m: TMatch) = JSONObject()
        .put("id", m.id)
        .put("tournamentId", m.tournamentId)
        .put("day", m.day)
        .put("time", m.time)
        .put("teamA", m.teamA)
        .put("teamB", m.teamB)
        .put("status", m.status)
        .put("device", m.device ?: JSONObject.NULL)
        .put("setsA", m.setsA)
        .put("setsB", m.setsB)

    fun matchLocal(m: TMatch) = match(m)
        .put("updatedAt", m.updatedAt)
        .put("deleted", m.deleted)
        .put("dirty", m.dirty)

    fun match(o: JSONObject, updatedAt: Long, deleted: Boolean, dirty: Boolean) = TMatch(
        id = o.getString("id"),
        tournamentId = o.getString("tournamentId"),
        day = o.optString("day", LocalDate.now().toString()),
        time = o.optString("time", "09:00"),
        teamA = o.optString("teamA"),
        teamB = o.optString("teamB"),
        status = o.optString("status", MatchStatus.PLANNED),
        device = o.optStringOrNull("device"),
        setsA = o.optInt("setsA", 0),
        setsB = o.optInt("setsB", 0),
        updatedAt = updatedAt,
        deleted = deleted,
        dirty = dirty,
    )

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).ifEmpty { null }

    fun JSONObject.localTime() = optLong("updatedAt", 0L)
    fun JSONObject.localDeleted() = optBoolean("deleted", false)
    fun JSONObject.localDirty() = optBoolean("dirty", true)
    fun JSONObject.localLogo(): String? = optStringOrNull("logo")
}
