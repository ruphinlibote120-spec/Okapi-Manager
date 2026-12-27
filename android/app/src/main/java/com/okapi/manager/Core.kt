package com.okapi.manager

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object Config {
    const val SUPABASE_URL = "https://yzrfgvvncxnzdomcgrcs.supabase.co"
    const val SUPABASE_KEY = "sb_publishable_mL05J7ceORgyGWS7NdAorA_FftpHIsB"
    const val RELEASES_API = "https://api.github.com/repos/ruphinlibote120-spec/Okapi-Manager/releases/latest"
    const val SCHEMA = "okapi"
    const val ACCES_URL = "https://yzrfgvvncxnzdomcgrcs.supabase.co/functions/v1/okapi-acces"
    const val LIEN_APP = "https://github.com/ruphinlibote120-spec/Okapi-Manager/releases/latest/download/OkapiManager.apk"
}

/** Libellés français des valeurs stockées. */
object Labels {
    val statuts = linkedMapOf(
        "membre" to "Membre de l'assemblée",
        "deplace" to "Déplacé (autre assemblée)",
        "decede" to "Décédé"
    )
    val privileges = linkedMapOf(
        "" to "Aucun",
        "ancien" to "Ancien",
        "assistant_ministeriel" to "Assistant"
    )
    val services = linkedMapOf(
        "aucun" to "Aucun",
        "pionnier_permanent" to "Pionnier permanent"
    )
    val esperances = linkedMapOf(
        "autre_brebis" to "Autre brebis",
        "oint" to "Oint"
    )
    val roles = linkedMapOf(
        "admin" to "Co-administrateur",
        "secretaire" to "Secrétaire",
        "lecteur" to "Lecteur (consultation)",
        "surveillant" to "Surveillant de groupe"
    )
    val sexes = linkedMapOf("" to "—", "M" to "Homme", "F" to "Femme")
    val mois = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre"
    )
    val moisCourt = listOf("Jan", "Fév", "Mar", "Avr", "Mai", "Juin", "Juil", "Août", "Sep", "Oct", "Nov", "Déc")

    fun moisLong(iso: String): String {
        val y = iso.substring(0, 4)
        val m = iso.substring(5, 7).toInt()
        return mois[m - 1].replaceFirstChar { it.uppercase() } + " " + y
    }
}

fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k, "")
fun JSONObject.strOrNull(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }

fun nowIso(): String {
    val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    return f.format(Date())
}

fun newId(): String = UUID.randomUUID().toString()

/** Identifiant déterministe : un seul rapport par proclamateur et par mois, sur tous les téléphones. */
fun rapportId(proclamateurId: String, mois: String): String =
    UUID.nameUUIDFromBytes("$proclamateurId|$mois".toByteArray()).toString()

fun reunionId(assemblee: String, mois: String, type: String): String =
    UUID.nameUUIDFromBytes("$assemblee|$mois|$type".toByteArray()).toString()

class Session(ctx: Context) {
    private val p = ctx.getSharedPreferences("okapi_session", Context.MODE_PRIVATE)
    var access: String get() = p.getString("access", "") ?: ""; set(v) = p.edit().putString("access", v).apply()
    var refresh: String get() = p.getString("refresh", "") ?: ""; set(v) = p.edit().putString("refresh", v).apply()
    var userId: String get() = p.getString("uid", "") ?: ""; set(v) = p.edit().putString("uid", v).apply()
    var email: String get() = p.getString("email", "") ?: ""; set(v) = p.edit().putString("email", v).apply()
    var assembleeId: String get() = p.getString("aid", "") ?: ""; set(v) = p.edit().putString("aid", v).apply()
    var assembleeNom: String get() = p.getString("anom", "") ?: ""; set(v) = p.edit().putString("anom", v).apply()
    var role: String get() = p.getString("role", "") ?: ""; set(v) = p.edit().putString("role", v).apply()
    var seenNotes: Int get() = p.getInt("seen_notes", 0); set(v) = p.edit().putInt("seen_notes", v).apply()
    var aVille: String get() = p.getString("a_ville", "") ?: ""; set(v) = p.edit().putString("a_ville", v).apply()
    var aProvince: String get() = p.getString("a_prov", "") ?: ""; set(v) = p.edit().putString("a_prov", v).apply()
    var aNumero: String get() = p.getString("a_num", "") ?: ""; set(v) = p.edit().putString("a_num", v).apply()
    var terrTotal: Int get() = p.getInt("t_tot", -1); set(v) = p.edit().putInt("t_tot", v).apply()
    var terrNon: Int get() = p.getInt("t_non", -1); set(v) = p.edit().putInt("t_non", v).apply()
    var aide: String get() = p.getString("aide", "") ?: ""; set(v) = p.edit().putString("aide", v).apply()
    var lastSync: Long get() = p.getLong("last_sync", 0L); set(v) = p.edit().putLong("last_sync", v).apply()
    fun cursor(t: String): String = p.getString("c3_$t", "") ?: ""
    fun setCursor(t: String, v: String) = p.edit().putString("c3_$t", v).apply()
    fun loggedIn() = access.isNotEmpty() && userId.isNotEmpty()
    fun canWrite() = role == "admin" || role == "secretaire"
    fun canWriteRapports() = canWrite() || role == "surveillant"
    var groupeId: String get() = p.getString("gid", "") ?: ""; set(v) = p.edit().putString("gid", v).apply()
    var proclamateurId: String get() = p.getString("pid", "") ?: ""; set(v) = p.edit().putString("pid", v).apply()
    var proprio: Boolean get() = p.getBoolean("proprio", false); set(v) = p.edit().putBoolean("proprio", v).apply()
    var devPass: String get() = p.getString("devpass", "") ?: ""; set(v) = p.edit().putString("devpass", v).apply()
    fun isAdmin() = role == "admin"
    fun clear() = p.edit().clear().apply()
}

/** Deux versions d'une ligne sont-elles identiques (hors champs techniques) ? */
fun sameRow(a: JSONObject, b: JSONObject): Boolean {
    val skip = setOf("updated_at", "updated_by")
    val keys = (a.keys().asSequence() + b.keys().asSequence()).toSet() - skip
    return keys.all { k ->
        val x = if (a.isNull(k)) "null" else a.opt(k).toString()
        val y = if (b.isNull(k)) "null" else b.opt(k).toString()
        x == y || (x.toDoubleOrNull() != null && x.toDoubleOrNull() == y.toDoubleOrNull())
    }
}

class Db(ctx: Context) : SQLiteOpenHelper(ctx, "okapi.db", null, 7) {
    companion object {
        val TABLES = listOf("groupes", "proclamateurs", "rapports", "reunions", "visites", "presences", "semaines_particulieres", "comptes", "comptes_pieces", "nominations")
    }

    override fun onCreate(db: SQLiteDatabase) {
        for (t in TABLES) {
            db.execSQL("CREATE TABLE IF NOT EXISTS $t (id TEXT PRIMARY KEY, data TEXT NOT NULL, dirty INTEGER NOT NULL DEFAULT 0)")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
        if (o < 2) for (t in listOf("groupes", "proclamateurs", "rapports", "reunions", "visites")) db.execSQL("DROP TABLE IF EXISTS $t")
        onCreate(db)
    }

    fun all(t: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        readableDatabase.rawQuery("SELECT data FROM $t", null).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                if (o.isNull("deleted_at")) out.add(o)
            }
        }
        return out
    }

    fun get(t: String, id: String): JSONObject? {
        readableDatabase.rawQuery("SELECT data FROM $t WHERE id=?", arrayOf(id)).use { c ->
            return if (c.moveToFirst()) JSONObject(c.getString(0)) else null
        }
    }

    var surSaisie: ((String) -> Unit)? = null

    fun save(t: String, o: JSONObject, dirty: Boolean) {
        if (dirty) surSaisie?.invoke(o.getString("id"))
        val cv = ContentValues()
        cv.put("id", o.getString("id"))
        cv.put("data", o.toString())
        cv.put("dirty", if (dirty) 1 else 0)
        writableDatabase.insertWithOnConflict(t, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun isDirty(t: String, id: String): Boolean {
        readableDatabase.rawQuery("SELECT dirty FROM $t WHERE id=?", arrayOf(id)).use { c ->
            return c.moveToFirst() && c.getInt(0) == 1
        }
    }

    fun dirtyRows(t: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        readableDatabase.rawQuery("SELECT data FROM $t WHERE dirty=1", null).use { c ->
            while (c.moveToNext()) out.add(JSONObject(c.getString(0)))
        }
        return out
    }

    fun dirtyCount(): Int {
        var n = 0
        for (t in TABLES) {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM $t WHERE dirty=1", null).use { c ->
                if (c.moveToFirst()) n += c.getInt(0)
            }
        }
        return n
    }

    fun wipe() {
        for (t in TABLES) writableDatabase.execSQL("DELETE FROM $t")
    }
}

class ApiError(message: String, val code: Int = 0) : Exception(message)

class Api(private val s: Session) {

    private fun call(
        method: String, url: String, body: String?, token: String?,
        extra: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("apikey", Config.SUPABASE_KEY)
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept", "application/json")
        for ((k, v) in extra) c.setRequestProperty(k, v)
        if (body != null) {
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        c.disconnect()
        return code to text
    }

    private fun errText(code: Int, text: String): String {
        return try {
            val j = JSONObject(text)
            val m = j.optString("msg").ifBlank { j.optString("message").ifBlank { j.optString("error_description") } }
            if (m.isNotBlank()) m else "Erreur $code"
        } catch (e: Exception) {
            "Erreur $code"
        }
    }

    // ---------- Authentification ----------
    private fun storeTokens(j: JSONObject): Boolean {
        val at = j.optString("access_token")
        if (at.isBlank()) return false
        s.access = at
        s.refresh = j.optString("refresh_token")
        s.userId = j.optJSONObject("user")?.optString("id") ?: s.userId
        return true
    }

    fun signIn(email: String, password: String) {
        val body = JSONObject().put("email", email).put("password", password).toString()
        val (code, text) = call("POST", "${Config.SUPABASE_URL}/auth/v1/token?grant_type=password", body, null)
        if (code !in 200..299) {
            val m = errText(code, text)
            throw ApiError(if (m.contains("Invalid login", true)) "E-mail ou mot de passe incorrect." else m, code)
        }
        storeTokens(JSONObject(text))
        s.email = email
    }

    /** Retourne true si la session est ouverte, false si une confirmation par e-mail est nécessaire. */
    fun signUp(email: String, password: String): Boolean {
        val body = JSONObject().put("email", email).put("password", password).toString()
        val (code, text) = call("POST", "${Config.SUPABASE_URL}/auth/v1/signup", body, null)
        if (code !in 200..299) {
            val m = errText(code, text)
            throw ApiError(
                when {
                    m.contains("already", true) -> "Un compte existe déjà avec cet e-mail."
                    m.contains("Password", true) -> "Mot de passe trop faible (6 caractères minimum)."
                    m.contains("signups not allowed", true) || m.contains("disabled", true) ->
                        "Les inscriptions sont fermées sur ce serveur."
                    else -> m
                }, code
            )
        }
        s.email = email
        return storeTokens(JSONObject(text))
    }

    /** Connexion par code d'accès + nom : le serveur crée l'accès et le fusionne avec la fiche du proclamateur. */
    fun codeLogin(code: String, nom: String) {
        val body = JSONObject().put("code", code.trim()).put("nom", nom.trim()).toString()
        val (st, text) = call("POST", Config.ACCES_URL, body, null)
        if (st !in 200..299) {
            val m = try { JSONObject(text).optString("error") } catch (e: Exception) { "" }
            throw ApiError(if (m.isNotBlank()) m else "Erreur $st", st)
        }
        val j = JSONObject(text)
        if (!storeTokens(j)) throw ApiError("Connexion impossible. Réessayez.", st)
        s.email = j.optString("email")
        s.devPass = j.optString("password")
    }

    private fun refreshToken(): Boolean {
        if (s.refresh.isBlank()) return false
        val body = JSONObject().put("refresh_token", s.refresh).toString()
        val (code, text) = call("POST", "${Config.SUPABASE_URL}/auth/v1/token?grant_type=refresh_token", body, null)
        if (code !in 200..299) {
            // Accès par code : on rouvre la session avec l'identifiant technique de l'appareil
            if (s.devPass.isBlank() || s.email.isBlank()) return false
            return try { signIn(s.email, s.devPass); true } catch (x: Exception) { false }
        }
        return storeTokens(JSONObject(text))
    }

    // ---------- Base de données (schéma okapi) ----------
    private fun rest(
        method: String, path: String, body: String?, write: Boolean,
        prefer: String? = null
    ): String {
        var attempt = 0
        while (true) {
            val h = HashMap<String, String>()
            h[if (write) "Content-Profile" else "Accept-Profile"] = Config.SCHEMA
            if (prefer != null) h["Prefer"] = prefer
            val (code, text) = call(method, "${Config.SUPABASE_URL}/rest/v1/$path", body, s.access, h)
            if (code in 200..299) return text
            if ((code == 401 || (code == 400 && text.contains("JWT", true))) && attempt == 0 && refreshToken()) {
                attempt++
                continue
            }
            if (code == 401) {
                s.access = ""
                throw ApiError("Session expirée, reconnectez-vous.", 401)
            }
            throw ApiError(errText(code, text), code)
        }
    }

    fun select(table: String, query: String): JSONArray = JSONArray(rest("GET", "$table?$query", null, false))

    fun upsert(table: String, rows: JSONArray): JSONArray =
        JSONArray(
            rest(
                "POST", "$table?on_conflict=id", rows.toString(), true,
                "resolution=merge-duplicates,return=representation"
            )
        )

    fun rpc(fn: String, args: JSONObject): String = rest("POST", "rpc/$fn", args.toString(), true)

    fun delete(table: String, query: String) {
        rest("DELETE", "$table?$query", null, true)
    }

    fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    // ---------- Rôle de l'utilisateur ----------
    /** Recharge l'assemblée et le rôle de l'utilisateur. Retourne false s'il n'appartient à aucune assemblée. */
    fun loadMembership(): Boolean {
        val r = select(
            "membres_app",
            "select=assemblee_id,role,groupe_id,proclamateur_id,assemblees(nom,ville,province,numero,territoires_total,territoires_non_travailles,accepte_aide_filiale,cree_par)&user_id=eq.${s.userId}&limit=1"
        )
        if (r.length() == 0) return false
        val m = r.getJSONObject(0)
        s.assembleeId = m.getString("assemblee_id")
        s.role = m.getString("role")
        s.groupeId = m.str("groupe_id")
        s.proclamateurId = m.str("proclamateur_id")
        val a = m.optJSONObject("assemblees")
        s.proprio = a != null && a.optString("cree_par") == s.userId
        s.assembleeNom = a?.optString("nom") ?: ""
        s.aVille = a?.str("ville") ?: ""
        s.aProvince = a?.str("province") ?: ""
        s.aNumero = a?.str("numero") ?: ""
        s.terrTotal = if (a == null || a.isNull("territoires_total")) -1 else a.optInt("territoires_total")
        s.terrNon = if (a == null || a.isNull("territoires_non_travailles")) -1 else a.optInt("territoires_non_travailles")
        s.aide = if (a == null || a.isNull("accepte_aide_filiale")) "" else if (a.optBoolean("accepte_aide_filiale")) "oui" else "non"
        return true
    }

    // ---------- Mises à jour de l'application ----------
    fun latestRelease(): Pair<Int, String>? {
        val (code, text) = call("GET", Config.RELEASES_API, null, null, mapOf("Accept" to "application/vnd.github+json"))
        if (code !in 200..299) return null
        val j = JSONObject(text)
        val tag = j.optString("tag_name").removePrefix("v")
        val n = tag.substringAfter('.', "").toIntOrNull() ?: return null
        val assets = j.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name").endsWith(".apk")) return n to a.getString("browser_download_url")
        }
        return null
    }
}

class Sync(private val db: Db, private val s: Session, private val api: Api) {

    private val lock = Any()

    /** Lignes modifiées ici ET ailleurs depuis la dernière synchronisation : (table, id). */
    val conflicts = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String>>()

    private fun plusRecent(remote: String, base: String): Boolean = try {
        java.time.OffsetDateTime.parse(remote).isAfter(java.time.OffsetDateTime.parse(base))
    } catch (e: Exception) { remote > base }

    /** Modifications que le serveur refuse : (table, id) -> raison. Elles restent sur le téléphone. */
    val refusees = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, String>()

    /** Récupère seulement certaines tables (rappels en arrière-plan). Les erreurs sont ignorées. */
    fun rafraichir(tables: List<String>) {
        synchronized(lock) {
            if (s.loggedIn() && s.assembleeId.isNotEmpty()) try { for (t in tables) pull(t) } catch (_: Exception) {}
        }
    }

    /** Envoie les modifications locales puis récupère celles des autres. Retourne un message d'erreur ou null. */
    fun run(): String? = synchronized(lock) {
        if (!s.loggedIn() || s.assembleeId.isEmpty()) return null
        try {
            conflicts.clear()
            refusees.clear()
            for (t in Db.TABLES) push(t)
            for (t in Db.TABLES) pull(t)
            s.lastSync = System.currentTimeMillis()
            if (refusees.isEmpty()) null
            else "${refusees.size} modification(s) refusée(s) par le serveur : voir Réglages."
        } catch (e: ApiError) {
            e.message
        } catch (e: java.io.IOException) {
            "Pas de connexion : les données restent sur le téléphone."
        } catch (e: Exception) {
            e.message ?: "Erreur de synchronisation"
        }
    }

    private fun push(t: String) {
        // Comptes : la clôture d'un mois part après ses opérations, sinon le serveur refuserait leurs dernières modifications.
        val rows = db.dirtyRows(t).sortedBy { it.optString("type") == "mois" }
        if (rows.isEmpty()) return
        // Les pièces jointes sont lourdes : petits paquets.
        val lot = if (t == "comptes_pieces") 5 else 100
        for (chunk in rows.chunked(lot)) {
            val remote = HashMap<String, JSONObject>()
            val ids = chunk.joinToString(",") { it.getString("id") }
            val got = api.select(t, "select=*&id=in.($ids)")
            for (i in 0 until got.length()) remote[got.getJSONObject(i).getString("id")] = got.getJSONObject(i)
            val arr = ArrayList<JSONObject>()
            for (r in chunk) {
                val rem = remote[r.getString("id")]
                if (rem != null && !sameRow(r, rem)) {
                    val base = r.optString("updated_at", "")
                    if (base.isEmpty() || plusRecent(rem.optString("updated_at"), base)) {
                        conflicts.add(t to r.getString("id")); continue
                    }
                }
                val c = JSONObject(r.toString())
                c.remove("updated_at"); c.remove("updated_by")
                arr.add(c)
            }
            envoyer(t, arr)
        }
    }

    /** Envoie un paquet ; s'il est refusé, envoie ligne par ligne pour isoler celle qui bloque. */
    private fun envoyer(t: String, lignes: List<JSONObject>) {
        if (lignes.isEmpty()) return
        // On ne clôture pas un mois dont une opération n'a pas pu partir.
        if (t == "comptes" && lignes.size == 1 && lignes[0].optString("type") == "mois" &&
            refusees.keys.any { it.first == "comptes" }
        ) {
            refusees[t to lignes[0].getString("id")] = "Clôture en attente : une opération du mois a été refusée."
            return
        }
        try {
            val back = api.upsert(t, JSONArray(lignes))
            for (i in 0 until back.length()) db.save(t, back.getJSONObject(i), false)
        } catch (e: ApiError) {
            // Seul un refus portant sur les données est isolé ; le reste (session, serveur) arrête la synchronisation.
            if (e.code !in listOf(400, 403, 409, 422)) throw e
            if (lignes.size == 1) refusees[t to lignes[0].getString("id")] = e.message ?: "Refusée par le serveur"
            else for (l in lignes) envoyer(t, listOf(l))
        }
    }

    private fun pull(t: String) {
        // Le repère est le couple (horodatage, id) : des lignes enregistrées au même instant ne sont jamais sautées.
        var cur = s.cursor(t)
        val page = if (t == "comptes_pieces") 10 else 1000
        while (true) {
            var q = "select=*&assemblee_id=eq.${s.assembleeId}&order=updated_at.asc,id.asc&limit=$page"
            if (cur.isNotEmpty()) {
                val quand = cur.substringBefore('|')
                val id = cur.substringAfter('|')
                q += "&or=" + api.enc("(updated_at.gt.\"$quand\",and(updated_at.eq.\"$quand\",id.gt.$id))")
            }
            val rows = api.select(t, q)
            for (i in 0 until rows.length()) {
                val o = rows.getJSONObject(i)
                if (!db.isDirty(t, o.getString("id"))) db.save(t, o, false)
            }
            if (rows.length() > 0) {
                val dernier = rows.getJSONObject(rows.length() - 1)
                cur = dernier.getString("updated_at") + "|" + dernier.getString("id")
                s.setCursor(t, cur)
            }
            if (rows.length() < page) break
        }
    }
}
