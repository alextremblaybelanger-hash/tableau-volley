package ca.tableauvolley.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Message envoyé de la tablette à la télé (une ligne JSON par message).
 *
 *  - {"type":"state", "now": <heure de la tablette>, "dark": true, "board": {...}}
 *  - {"type":"logo", "key": "...", "png": "<base64>"}
 *  - {"type":"ping", "now": ...}
 *
 * Les heures (chrono, temps d'arrêt, décompte) sont celles de la tablette :
 * la télé corrige l'écart avec sa propre horloge grâce à « now ».
 */
object BoardJson {
    const val SERVICE_TYPE = "_tableauvolley._tcp."

    /** Clé d'un logo pour la télé : le nom du fichier seulement. */
    fun logoKey(path: String?): String? = path?.substringAfterLast('/')

    fun encode(s: MatchState): JSONObject {
        val sets = JSONArray()
        s.sets.forEach {
            sets.put(
                JSONObject()
                    .put("a", it.a).put("b", it.b)
                    .put("ta", it.timeoutsA).put("tb", it.timeoutsB)
                    .put("w", it.winner?.name ?: JSONObject.NULL),
            )
        }
        return JSONObject()
            .put("nameA", s.nameA)
            .put("nameB", s.nameB)
            .put("timeouts", s.rules.timeoutsPerSet)
            .put("setCount", s.rules.setCount)
            .put("phase", s.phase.name)
            .put("setIndex", s.setIndex)
            .put("sets", sets)
            .put("serving", s.serving?.name ?: JSONObject.NULL)
            .put("swapped", s.swapped)
            .put("startedAt", s.startedAt)
            .put("endedAt", s.endedAt)
            .put("timeoutSide", s.timeoutSide?.name ?: JSONObject.NULL)
            .put("timeoutEndsAt", s.timeoutEndsAt)
            .put("lastSetEndAt", s.lastSetEndAt)
            .put("matchLabel", s.matchLabel)
            .put("logoA", logoKey(s.logoA) ?: JSONObject.NULL)
            .put("logoB", logoKey(s.logoB) ?: JSONObject.NULL)
            .put("logoOnlyA", s.logoOnlyA)
            .put("logoOnlyB", s.logoOnlyB)
            .put("countdownEndsAt", s.countdownEndsAt)
            .put("countdownPausedMs", s.countdownPausedMs)
    }

    /**
     * Relit le tableau. [shift] = écart d'horloge à ajouter aux heures de la tablette
     * pour les mettre à l'heure de la télé.
     */
    fun decode(o: JSONObject, shift: Long): MatchState {
        fun side(key: String): Side? = if (o.isNull(key)) null else runCatching { Side.valueOf(o.getString(key)) }.getOrNull()
        fun time(key: String): Long = o.optLong(key, 0L).let { if (it == 0L) 0L else it + shift }
        fun str(key: String): String? = if (!o.has(key) || o.isNull(key)) null else o.getString(key)

        val arr = o.optJSONArray("sets") ?: JSONArray()
        val sets = List(arr.length()) { i ->
            val x = arr.getJSONObject(i)
            SetState(
                a = x.optInt("a"), b = x.optInt("b"),
                timeoutsA = x.optInt("ta"), timeoutsB = x.optInt("tb"),
                winner = if (x.isNull("w")) null else runCatching { Side.valueOf(x.getString("w")) }.getOrNull(),
            )
        }.ifEmpty { listOf(SetState()) }
        return MatchState(
            nameA = o.optString("nameA"),
            nameB = o.optString("nameB"),
            rules = Rules(timeoutsPerSet = o.optInt("timeouts", 2), setCount = o.optInt("setCount", 3)),
            phase = runCatching { Phase.valueOf(o.getString("phase")) }.getOrDefault(Phase.WAITING),
            setIndex = o.optInt("setIndex").coerceIn(0, sets.size - 1),
            sets = sets,
            serving = side("serving"),
            swapped = o.optBoolean("swapped"),
            startedAt = time("startedAt"),
            endedAt = time("endedAt"),
            timeoutSide = side("timeoutSide"),
            timeoutEndsAt = time("timeoutEndsAt"),
            lastSetEndAt = time("lastSetEndAt"),
            matchLabel = o.optString("matchLabel"),
            logoA = str("logoA"),
            logoB = str("logoB"),
            logoOnlyA = o.optBoolean("logoOnlyA"),
            logoOnlyB = o.optBoolean("logoOnlyB"),
            countdownEndsAt = time("countdownEndsAt"),
            countdownPausedMs = o.optLong("countdownPausedMs", -1L),
        )
    }
}
