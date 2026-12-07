package ca.tableauvolley.data

import ca.tableauvolley.model.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Adresse et clé publique du projet Supabase partagé par toutes les tablettes. */
object SupabaseConfig {
    const val URL = "https://dncnvjqllzqkodctgwsn.supabase.co"
    const val KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImRuY252anFsbHpxa29kY3Rnd3NuIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU2MDY4NzgsImV4cCI6MjExMTE4Mjg3OH0.N-LoG3kUWFPGG_3jBuMHYolTp1b0hImsiT_ymDDwkYo"
    const val BUCKET = "volley-logos"

    val enabled get() = URL.isNotBlank() && KEY.isNotBlank()
}

/**
 * Synchronisation automatique avec Supabase : sans bouton ni connexion.
 * 1. On reçoit ce qui a changé ailleurs (le plus récent gagne).
 * 2. On envoie les logos, puis ce qui a changé sur cette tablette.
 * 3. On télécharge les logos qui manquent.
 * Sans Internet, tout attend sur la tablette et part au prochain réseau.
 */
class Sync(private val db: Db, private val prefsLastPull: () -> String, private val savePull: (String) -> Unit) {

    /** Une passe complète. Retourne false si le réseau n'a pas répondu. */
    suspend fun once(): Boolean {
        if (!SupabaseConfig.enabled) return false
        return try {
            pull()
            push()
            downloadLogos()
            true
        } catch (_: Exception) {
            false
        }
    }

    // ---------- Recevoir ----------

    private suspend fun pull() {
        val since = prefsLastPull()
        var newest = since
        fun rows(table: String): List<JSONObject> {
            val filter = if (since.isEmpty()) "" else "&server_at=gt." + URLEncoder.encode(since, "UTF-8")
            val arr = JSONArray(http("GET", "/rest/v1/$table?select=*&order=server_at.asc$filter", null))
            return List(arr.length()) { arr.getJSONObject(it) }.onEach {
                val t = it.optString("server_at")
                if (t > newest) newest = t
            }
        }
        val (teams, tournaments, matches) = withContext(Dispatchers.IO) {
            Triple(rows("volley_teams"), rows("volley_tournaments"), rows("volley_matches"))
        }
        db.mergeRemote(
            teams.map { r -> Json.team(r.getJSONObject("data"), r.getLong("updated_at"), r.optBoolean("deleted"), false, null) },
            tournaments.map { r -> Json.tournament(r.getJSONObject("data"), r.getLong("updated_at"), r.optBoolean("deleted"), false) },
            matches.map { r -> Json.match(r.getJSONObject("data"), r.getLong("updated_at"), r.optBoolean("deleted"), false) },
        )
        if (newest != since) savePull(newest)
    }

    // ---------- Envoyer ----------

    private suspend fun push() {
        // Logos d'abord : la fiche de l'équipe contient l'adresse du logo.
        for (t in db.dirtyTeams()) {
            val f = db.logoFile(t) ?: continue
            if (t.logoUrl != null || t.deleted) continue
            val url = withContext(Dispatchers.IO) { upload(f) }
            db.setTeamLogoUrl(t.id, url, t.updatedAt)
        }
        val teams = db.dirtyTeams()
        val tournaments = db.dirtyTournaments()
        val matches = db.dirtyMatches()
        if (teams.isEmpty() && tournaments.isEmpty() && matches.isEmpty()) return
        withContext(Dispatchers.IO) {
            upsert("volley_teams", teams.map { row(it.id, Json.team(it), it.updatedAt, it.deleted) })
            upsert("volley_tournaments", tournaments.map { row(it.id, Json.tournament(it), it.updatedAt, it.deleted) })
            upsert("volley_matches", matches.map { row(it.id, Json.match(it), it.updatedAt, it.deleted) })
        }
        db.markSent(
            teams.associate { it.id to it.updatedAt },
            tournaments.associate { it.id to it.updatedAt },
            matches.associate { it.id to it.updatedAt },
        )
    }

    private fun row(id: String, data: JSONObject, updatedAt: Long, deleted: Boolean) =
        JSONObject().put("id", id).put("data", data).put("updated_at", updatedAt).put("deleted", deleted)

    private fun upsert(table: String, rows: List<JSONObject>) {
        if (rows.isEmpty()) return
        http(
            "POST", "/rest/v1/$table?on_conflict=id", JSONArray(rows).toString().toByteArray(),
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal", "Content-Type" to "application/json"),
        )
    }

    private fun upload(f: File): String {
        val name = f.name
        http(
            "POST", "/storage/v1/object/${SupabaseConfig.BUCKET}/$name", f.readBytes(),
            mapOf("Content-Type" to "image/png", "x-upsert" to "true"),
        )
        return "${SupabaseConfig.URL}/storage/v1/object/public/${SupabaseConfig.BUCKET}/$name"
    }

    // ---------- Logos manquants ----------

    private suspend fun downloadLogos() {
        val missing = db.teams.filter { !it.deleted && it.logoUrl != null && db.logoFile(it) == null }
        for (t in missing) {
            val url = t.logoUrl ?: continue
            val name = url.substringAfterLast('/')
            val ok = withContext(Dispatchers.IO) {
                try {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.connectTimeout = 8000
                    c.readTimeout = 15000
                    if (c.responseCode !in 200..299) return@withContext false
                    File(db.logoDir, name).outputStream().use { out -> c.inputStream.use { it.copyTo(out) } }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (ok) db.setTeamLogoFile(t.id, name)
        }
    }

    // ---------- HTTP ----------

    private fun http(method: String, path: String, body: ByteArray?, headers: Map<String, String> = emptyMap()): String {
        val c = URL(SupabaseConfig.URL + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 8000
        c.readTimeout = 15000
        c.setRequestProperty("apikey", SupabaseConfig.KEY)
        c.setRequestProperty("Authorization", "Bearer ${SupabaseConfig.KEY}")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) {
            c.doOutput = true
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw RuntimeException("Supabase $code : $text")
        return text
    }
}
