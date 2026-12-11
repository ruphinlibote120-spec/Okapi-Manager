package com.okapi.manager

import org.json.JSONObject
import java.util.Calendar

fun isoMonth(y: Int, m: Int) = String.format("%04d-%02d-01", y, m)

fun addMonths(iso: String, d: Int): String {
    var y = iso.substring(0, 4).toInt()
    val m = iso.substring(5, 7).toInt() - 1 + d
    y += Math.floorDiv(m, 12)
    return isoMonth(y, Math.floorMod(m, 12) + 1)
}

/** Année de service (septembre à août), identifiée par son année de début. */
fun serviceYearStart(iso: String): Int {
    val y = iso.substring(0, 4).toInt()
    val m = iso.substring(5, 7).toInt()
    return if (m >= 9) y else y - 1
}

fun serviceMonths(start: Int): List<String> = (0 until 12).map { addMonths(isoMonth(start, 9), it) }

fun anneeLabel(start: Int) = "$start–${start + 1}"

fun currentMonthIso(): String {
    val c = Calendar.getInstance()
    return isoMonth(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
}

fun shortMonth(iso: String): String = Labels.moisCourt[iso.substring(5, 7).toInt() - 1]

fun fmtNum(d: Double): String = if (d == Math.floor(d)) d.toInt().toString() else String.format("%.1f", d)

/** Affichage : « Prénom NOM POSTNOM » (prénom avec majuscule initiale seulement, nom et postnom en majuscules). */
fun nomComplet(o: JSONObject): String {
    val pre = o.str("prenom").trim().lowercase().split(" ", "-").let { _ ->
        o.str("prenom").trim().lowercase().replace(Regex("(^|[ -])(\\p{L})")) { it.groupValues[1] + it.groupValues[2].uppercase() }
    }
    return listOf(pre, o.str("nom").uppercase(), o.str("postnom").uppercase())
        .filter { it.isNotBlank() }.joinToString(" ")
}

/** Clé de tri alphabétique : nom, postnom, prénom. */
fun cleTri(o: JSONObject): String = (o.str("nom") + " " + o.str("postnom") + " " + o.str("prenom")).lowercase()

fun nomCourt(o: JSONObject): String {
    val p = o.str("prenom").firstOrNull()?.let { " $it." } ?: ""
    val pn = o.str("postnom").takeIf { it.isNotBlank() }?.let { " " + it.take(10) } ?: ""
    return o.str("nom").uppercase().take(14) + pn + p
}

class S1(
    val mois: String,
    var procFiches: Int = 0, var procCours: Int = 0,
    var auxFiches: Int = 0, var auxCours: Int = 0, var auxHeures: Double = 0.0,
    var permFiches: Int = 0, var permCours: Int = 0, var permHeures: Double = 0.0,
    var specFiches: Int = 0, var specCours: Int = 0, var specHeures: Double = 0.0,
    var missFiches: Int = 0, var missCours: Int = 0, var missHeures: Double = 0.0,
    var actifs: Int = 0, var assistanceWeekend: Int? = null
)

class S10(
    val start: Int,
    val moyenneSemaine: Int?, val moyenneWeekend: Int?,
    val moisSemaine: Int, val moisWeekend: Int,
    val actifs: Int, val inactifs: Int, val redevenus: Int,
    val sourds: Int, val aveugles: Int, val prives: Int
)

class MonthStat(
    val mois: String, val participants: Int, val cours: Int, val heures: Double,
    val auxiliaires: Int, val moySemaine: Int?, val moyWeekend: Int?
)

private fun mois10(v: String): String = if (v.length >= 7) v.substring(0, 7) + "-01" else ""

fun membreDuMois(p: JSONObject, mois: String): Boolean {
    val debut = mois10(p.optString("mois_debut", ""))
    if (debut.isNotEmpty() && mois < debut) return false
    val fin = mois10(p.optString("mois_fin", ""))
    if (fin.isNotEmpty()) return mois <= fin
    return p.optString("statut", "membre") == "membre"
}

/** Historique : liste de {mois, service}. Avant la première entrée, c'est l'ancien service qui compte. */
fun serviceDuMois(p: JSONObject, mois: String): String {
    val h = p.optJSONArray("service_histo")
        ?: p.optString("service_histo", "").takeIf { it.startsWith("[") }?.let { try { org.json.JSONArray(it) } catch (e: Exception) { null } }
    if (h == null || h.length() == 0) return p.optString("service", "aucun")
    var best = ""; var svc: String? = null
    for (i in 0 until h.length()) {
        val e = h.optJSONObject(i) ?: continue
        val m = mois10(e.optString("mois", ""))
        if (m <= mois && m >= best) { best = m; svc = e.optString("service", "aucun") }
    }
    return svc ?: h.optJSONObject(0)?.optString("avant", "aucun") ?: "aucun"
}

/** Calculs à partir des données locales : tout est dérivé des rapports (S-4 / S-21) et du relevé S-88. */
class Book(db: Db) {
    val membres: List<JSONObject> = db.all("proclamateurs").filter { it.str("statut") == "membre" }
        .sortedBy { cleTri(it) }
    private val rapports = HashMap<String, HashMap<String, JSONObject>>()
    private val reunions = db.all("reunions")
    private val presences = db.all("presences")

    init {
        for (r in db.all("rapports")) {
            rapports.getOrPut(r.str("proclamateur_id")) { HashMap() }[r.str("mois")] = r
        }
    }

    fun rapport(pid: String, mois: String): JSONObject? = rapports[pid]?.get(mois)

    private val tous: List<JSONObject> = db.all("proclamateurs")

    /** Le proclamateur est compté ce mois-là : il a commencé au plus tard ce mois et n'est pas encore radié. */
    fun membreEn(p: JSONObject, mois: String): Boolean = membreDuMois(p, mois)

    /** Proclamateurs comptés pour un mois donné (début, radiation). */
    fun membresDu(mois: String): List<JSONObject> =
        tous.filter { membreDuMois(it, mois) }.sortedBy { cleTri(it) }

    /** Service (pionnier permanent…) applicable ce mois-là, d'après l'historique ; sinon le service actuel. */
    fun serviceEn(p: JSONObject, mois: String): String = serviceDuMois(p, mois)

    fun participe(pid: String, mois: String): Boolean {
        val r = rapport(pid, mois) ?: return false
        return r.optBoolean("a_participe", true) || r.optDouble("heures", 0.0) > 0
    }

    fun aRapport(pid: String, mois: String) = rapport(pid, mois) != null

    /** Total mensuel calculé à partir des réunions saisies par date (ou, à défaut, d'un ancien relevé mensuel). */
    fun reunion(mois: String, type: String): JSONObject? {
        val du = presences.filter { it.str("type") == type && it.str("date_reunion").startsWith(mois.substring(0, 7)) }
        if (du.isNotEmpty()) return JSONObject().put("nombre_reunions", du.size).put("assistance_totale", du.sumOf { it.optInt("assistance") })
        return reunions.firstOrNull { it.str("mois") == mois && it.str("type") == type && it.isNull("deleted_at") }
    }

    fun moyenneReunion(mois: String, type: String): Int? = moyenneExacte(mois, type)?.let { Math.round(it).toInt() }

    private fun moyenneExacte(mois: String, type: String): Double? {
        val r = reunion(mois, type) ?: return null
        val n = r.optInt("nombre_reunions")
        if (n <= 0) return null
        return r.optInt("assistance_totale").toDouble() / n
    }

    /** Actif : au moins une activité de prédication au cours des six derniers mois (mois courant inclus). */
    fun actifSixMois(pid: String, mois: String): Boolean =
        (0..5).any { participe(pid, addMonths(mois, -it)) }

    fun s1(mois: String): S1 {
        val o = S1(mois)
        for (p in membresDu(mois)) {
            val pid = p.str("id")
            val r = rapport(pid, mois)
            if (r != null && participe(pid, mois)) {
                val cours = r.optInt("cours_bibliques")
                val h = r.optDouble("heures", 0.0)
                when (serviceDuMois(p, mois)) {
                    "missionnaire" -> { o.missFiches++; o.missCours += cours; o.missHeures += h }
                    "pionnier_special" -> { o.specFiches++; o.specCours += cours; o.specHeures += h }
                    "pionnier_permanent" -> { o.permFiches++; o.permCours += cours; o.permHeures += h }
                    else -> if (r.optBoolean("pionnier_auxiliaire")) {
                        o.auxFiches++; o.auxCours += cours; o.auxHeures += h
                    } else {
                        o.procFiches++; o.procCours += cours
                    }
                }
            }
            if (actifSixMois(pid, mois)) o.actifs++
        }
        o.assistanceWeekend = moyenneReunion(mois, "weekend")
        return o
    }

    fun s10(start: Int): S10 {
        val ms = serviceMonths(start)
        // Année en cours : seuls les mois déjà écoulés comptent (valeurs provisoires jusqu'à fin août).
        val fin = minOf(ms.last(), currentMonthIso())
        val ecoules = ms.filter { it <= fin }
        // Formulaire S-10 : somme des chiffres de la colonne « Assistance moyenne par semaine » du S-88
        // (un chiffre arrondi par mois), divisée par 12, arrondie à l'unité.
        fun moyenneAnnee(type: String): Pair<Int?, Int> {
            val vals = ms.mapNotNull { moyenneReunion(it, type) }
            if (vals.isEmpty()) return null to 0
            val div = if (vals.size == 12) 12 else vals.size
            return Math.round(vals.sum().toDouble() / div).toInt() to vals.size
        }
        val (ms1, n1) = moyenneAnnee("semaine")
        val (mw, n2) = moyenneAnnee("weekend")
        var actifs = 0; var inactifs = 0; var redevenus = 0
        // Actifs : activité au moins une fois pendant les six derniers mois (mars à août pour une année terminée)
        val derniers = (0..5).map { addMonths(fin, -it) }
        for (p in membres) {
            val pid = p.str("id")
            if (derniers.any { participe(pid, it) }) actifs++
            // Devenu inactif : six mois sans activité dont le sixième tombe dans l'année (septembre à août),
            // alors qu'il était actif juste avant. Ceux devenus inactifs les années précédentes ne sont pas comptés.
            val devenuInactif = ecoules.any { m ->
                (0..5).none { participe(pid, addMonths(m, -it)) } && participe(pid, addMonths(m, -6))
            }
            if (devenuInactif) inactifs++
            // Redevenu actif : activité de nouveau rapportée, dans l'année, après au moins six mois sans activité
            val redevenu = ecoules.any { m ->
                participe(pid, m) && (1..6).none { participe(pid, addMonths(m, -it)) } &&
                    (7..60).any { participe(pid, addMonths(m, -it)) }
            }
            if (redevenu) redevenus++
        }
        return S10(
            start, ms1, mw, n1, n2, actifs, inactifs, redevenus,
            membres.count { it.optBoolean("sourd") },
            membres.count { it.optBoolean("aveugle") },
            membres.count { it.optBoolean("prive_liberte") }
        )
    }

    fun serie(start: Int): List<MonthStat> = serviceMonths(start).map { m ->
        var part = 0; var cours = 0; var h = 0.0; var aux = 0
        for (p in membres) {
            val pid = p.str("id")
            val r = rapport(pid, m) ?: continue
            if (!participe(pid, m)) continue
            part++
            cours += r.optInt("cours_bibliques")
            h += r.optDouble("heures", 0.0)
            if (r.optBoolean("pionnier_auxiliaire")) aux++
        }
        MonthStat(m, part, cours, h, aux, moyenneReunion(m, "semaine"), moyenneReunion(m, "weekend"))
    }

    /** Proclamateurs actifs il y a six mois mais sans aucune activité depuis (inactifs actuels). */
    fun inactifsActuels(mois: String): List<JSONObject> =
        membres.filter { !actifSixMois(it.str("id"), mois) }

    /** Taux de participation sur les mois déjà écoulés de l'année de service, jusqu'au mois donné. */
    fun irreguliers(start: Int, jusqua: String): List<Pair<JSONObject, Int>> {
        val ms = serviceMonths(start).filter { it <= jusqua }
        if (ms.size < 2) return emptyList()
        val out = ArrayList<Pair<JSONObject, Int>>()
        for (p in membres) {
            val pid = p.str("id")
            if (!actifSixMois(pid, jusqua)) continue
            val n = ms.count { participe(pid, it) }
            val rate = n * 100 / ms.size
            if (rate < 60) out.add(p to rate)
        }
        return out.sortedBy { it.second }
    }
}
