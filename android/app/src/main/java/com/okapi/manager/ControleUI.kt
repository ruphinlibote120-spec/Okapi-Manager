package com.okapi.manager

import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

// ================================================================== modifications à contrôler (propriétaire)

private val champsTechniques = setOf("id", "assemblee_id", "updated_at", "updated_by", "created_at", "deleted_at", "cree_par", "user_id", "code", "utilise_par")

private val nomsChamps = mapOf(
    "nom" to "Nom", "postnom" to "Postnom", "prenom" to "Prénom", "sexe" to "Sexe", "date_naissance" to "Naissance",
    "telephone" to "Téléphone", "email" to "E-mail", "adresse" to "Adresse", "contact_urgence" to "Contact d'urgence",
    "statut" to "Statut", "privilege" to "Ancien / assistant", "service" to "Service", "service_histo" to "Historique du service",
    "date_bapteme" to "Baptême", "notes" to "Notes", "esperance" to "Espérance", "sourd" to "Sourd", "aveugle" to "Aveugle",
    "prive_liberte" to "Privé de liberté", "isole" to "Isolé", "photo" to "Photo", "mois_debut" to "Début", "mois_fin" to "Fin",
    "groupe_id" to "Groupe", "proclamateur_id" to "Proclamateur", "mois" to "Mois", "a_participe" to "A participé",
    "heures" to "Heures", "cours_bibliques" to "Cours bibliques", "remarques" to "Remarques",
    "pionnier_auxiliaire" to "Pionnier auxiliaire", "numero" to "Numéro", "date_reunion" to "Date", "type" to "Type",
    "assistance" to "Assistance", "nombre_reunions" to "Réunions", "assistance_totale" to "Assistance totale",
    "date_visite" to "Date", "items" to "Points", "semaine" to "Semaine du", "motif" to "Motif",
    "autre_assemblee" to "Autre assemblée", "jour_semaine" to "Réunion de semaine", "jour_weekend" to "Réunion du week-end",
    "date_ref" to "Date", "donnees" to "Détails", "role" to "Rôle", "roles" to "Rôles", "nom_affiche" to "Nom",
    "expire_le" to "Expire le", "ville" to "Ville", "province" to "Province", "territoires_total" to "Territoires",
    "territoires_non_travailles" to "Territoires non travaillés", "accepte_aide_filiale" to "Accepte l'aide",
    "montant" to "Montant", "libelle" to "Libellé", "devise" to "Devise", "date" to "Date", "clos" to "Mois clos",
    "prepose" to "Préposé aux comptes", "detenteur" to "Détenteur", "suppleant" to "Suppléant",
    "auditeur" to "Auditeur", "secretaire" to "Secrétaire", "solde_max" to "Solde maximum", "plafond" to "Plafond",
    "poste" to "Poste", "debut" to "Début", "fin" to "Fin", "note" to "Note"
)

internal fun nomChamp(k: String): String = nomsChamps[k] ?: k.replace('_', ' ').replaceFirstChar { it.uppercase() }

private fun MainActivity.valeurLisible(k: String, v: Any?): String {
    if (v == null || v == JSONObject.NULL) return "—"
    if (v is Boolean) return if (v) "Oui" else "Non"
    if (v is JSONArray) return if (v.length() == 0) "—" else (0 until v.length()).joinToString(", ") { valeurLisible(k, v.get(it)) }
    if (v is JSONObject) return v.keys().asSequence().joinToString(", ") { "${nomChamp(it)} : ${valeurLisible(it, v.get(it))}" }
    val t = v.toString()
    if (t.isBlank()) return "—"
    if (k == "photo" || t.length > 300) return "(fichier)"
    when (k) {
        "privilege" -> return Labels.privileges[t] ?: t
        "service" -> return Labels.services[t] ?: t
        "statut" -> return Labels.statuts[t] ?: t
        "esperance" -> return Labels.esperances[t] ?: t
        "sexe" -> return Labels.sexes[t] ?: t
        "role", "roles" -> return Labels.roles[t] ?: t
        "poste" -> return Poste.parCode(t)?.titre ?: t
    }
    if (t.length == 36 && t.count { it == '-' } == 4) {
        db.get("proclamateurs", t)?.let { return nomComplet(it) }
        if (db.get("groupes", t) != null) return groupName(t)
    }
    if (Regex("\\d{4}-\\d{2}-\\d{2}.*").matches(t)) return jjmmaaaa(t.substring(0, 10))
    return t.replace('_', ' ')
}

/** Les champs changés, une ligne « Champ : avant → après » chacun. */
internal fun MainActivity.detailModification(m: JSONObject): List<String> {
    val avant = m.optJSONObject("avant")
    val apres = m.optJSONObject("apres")
    val out = ArrayList<String>()
    fun paires(a: JSONObject?, b: JSONObject, prefixe: String = "") {
        for (k in b.keys()) {
            if (k in champsTechniques) continue
            val nouveau = b.opt(k)
            val ancien = a?.opt(k)
            if (nouveau is JSONObject && (ancien == null || ancien is JSONObject)) {
                paires(ancien as JSONObject?, nouveau, prefixe); continue
            }
            val y = valeurLisible(k, nouveau)
            if (a == null) {
                if (y != "—" && y != "Non") out.add("$prefixe${nomChamp(k)} : $y")
            } else {
                val x = valeurLisible(k, ancien)
                if (x != y || k == "photo") out.add("$prefixe${nomChamp(k)} : $x → $y")
            }
        }
    }
    if (apres != null && m.str("action") != "supprimé") paires(avant, apres)
    return out
}

/** Nombre de modifications en attente, pour la carte de l'accueil (appel réseau). */
internal fun MainActivity.compterModifications() {
    if (!s.proprio) return
    try {
        nbAControler = api.select("controle", "select=id&assemblee_id=eq.${s.assembleeId}&statut=eq.en_attente&limit=1000").length()
    } catch (_: Exception) {
    }
}

internal fun MainActivity.carteControle(c: LinearLayout) {
    if (!s.proprio || nbAControler == 0) return
    val k = card(c, 8)
    k.background = bg(Ui.AMBER_L, 14)
    text(k, if (nbAControler == 1) "1 modification à contrôler" else "$nbAControler modifications à contrôler", 16f, true)
    button(k, "Contrôler", true, 8) { modificationsScreen() }
}

private const val TITRE = "À contrôler"

internal fun MainActivity.modificationsScreen() {
    tab = 4
    screen(TITRE, { home() }, refresh = { if (titleView.text == TITRE) modificationsScreen() }) { c ->
        text(c, "Les changements faits par les autres. Ils sont déjà appliqués : acceptez, corrigez ou refusez.", 13f, color = grey)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        text(box, "Chargement…", 13f, color = grey, top = 12)
        Thread {
            try {
                val rows = api.select("controle", "select=*&assemblee_id=eq.${s.assembleeId}&statut=eq.en_attente&order=id.desc&limit=100")
                if (rows.length() < 100) nbAControler = rows.length()
                bg { listeModifications(box, rows) }
            } catch (x: Exception) {
                bg { box.removeAllViews(); text(box, "Liste indisponible : " + clairErreur(x.message), 13f, color = grey, top = 8) }
            }
        }.start()
    }
}

internal fun MainActivity.listeModifications(box: LinearLayout, rows: JSONArray) {
    box.removeAllViews()
    if (rows.length() == 0) {
        vide(box, "✅", "Rien à contrôler", "Les prochaines modifications des autres apparaîtront ici.")
        return
    }
    val tous = JSONArray()
    for (i in 0 until rows.length()) tous.put(rows.getJSONObject(i).getLong("id"))
    button(box, "Tout accepter (${rows.length()})", false, 10) {
        confirm("Accepter les ${tous.length()} modifications affichées ?", "Tout accepter") {
            appelControle { api.rpc("accepter_controles", JSONObject().put("p_ids", tous)) }
        }
    }
    for (groupe in regrouper((0 until rows.length()).map { rows.getJSONObject(it) })) {
        // La carte porte le nom de la nomination, ou de la seule écriture.
        val m = groupe.first()
        val k = card(box, 8)
        text(k, m.str("resume"), 15f, true)
        text(k, "${m.str("action").replaceFirstChar { it.uppercase() }} par ${m.str("auteur_nom").ifBlank { "—" }} · ${heureLocale(m.str("created_at"))}", 12f, color = grey, top = 2)
        for ((n, x) in groupe.withIndex()) {
            if (n > 0) text(k, x.str("resume"), 13f, true, top = 8)
            for (ligne in detailModification(x).take(12)) text(k, ligne, 13f, top = 4)
        }
        val ids = JSONArray()
        for (x in groupe) ids.put(x.getLong("id"))
        button(k, "Accepter", true, 10) { appelControle { decider(ids, "accepte") } }
        if (corrigeable(m)) button(k, "Corriger", false, 6) { corriger(groupe) }
        button(k, "Refuser", false, 6) {
            val effet = if (m.str("table_name") == "nominations") "La situation d'avant cette nomination reviendra."
            else when (m.str("action")) {
                "ajouté" -> "Cet ajout sera retiré."
                "supprimé" -> "L'élément supprimé sera rétabli."
                else -> "Les anciennes valeurs reviendront."
            }
            confirm("Refuser cette modification ? $effet", "Refuser") { refuser(ids, false) }
        }
    }
}

private val postesDesComptes = setOf("prepose", "detenteur", "suppleant", "auditeur", "secretaire")
private val champsDeNomination = setOf("privilege", "service", "service_histo")

private fun instant(m: JSONObject): Long = try {
    java.time.OffsetDateTime.parse(m.str("created_at")).toEpochSecond()
} catch (_: Exception) { 0L }

/**
 * Une nomination écrit à plusieurs endroits (historique, fiche, réglages des comptes) : ces écritures de la même
 * personne, envoyées dans les deux mêmes minutes, forment une seule carte. Le reste garde une carte par écriture.
 */
internal fun regrouper(lignes: List<JSONObject>): List<List<JSONObject>> {
    val prises = HashSet<Long>()
    val groupes = ArrayList<Pair<Long, List<JSONObject>>>()
    fun ctx(m: JSONObject, k: String) = m.optJSONObject("contexte")?.optString(k).orEmpty()
    for (n in lignes.filter { it.str("table_name") == "nominations" }.sortedBy { it.str("action") != "ajouté" }) {
        if (!prises.add(n.getLong("id"))) continue
        val g = arrayListOf(n)
        var avant = 0
        while (avant != g.size) {
            avant = g.size
            val postes = g.map { ctx(it, "poste") }.filter { it.isNotEmpty() }.toSet()
            val gens = g.map { ctx(it, "proclamateur_id") }.filter { it.isNotEmpty() }.toSet()
            for (x in lignes) {
                if (x.getLong("id") in prises || x.str("auteur") != n.str("auteur") || kotlin.math.abs(instant(x) - instant(n)) > 120) continue
                val lie = when (x.str("table_name")) {
                    "nominations" -> (ctx(x, "poste") in postes && ctx(x, "groupe_id") == ctx(n, "groupe_id")) || ctx(x, "proclamateur_id") in gens
                    "proclamateurs" -> x.str("cle") in gens && x.optJSONObject("avant") != null &&
                        x.optJSONObject("apres")?.keys()?.asSequence()?.all { it in champsDeNomination } == true
                    "comptes" -> ctx(x, "type") == "reglages" && postes.any { it in postesDesComptes }
                    else -> false
                }
                if (lie) { g.add(x); prises.add(x.getLong("id")) }
            }
        }
        groupes.add(g.maxOf { it.getLong("id") } to g)
    }
    for (m in lignes) if (m.getLong("id") !in prises) groupes.add(m.getLong("id") to listOf(m))
    return groupes.sortedByDescending { it.first }.map { it.second }
}

private fun MainActivity.decider(ids: JSONArray, decision: String, forcer: Boolean = false): String =
    api.rpc("decider_controles", JSONObject().put("p_ids", ids).put("p_decision", decision).put("p_forcer", forcer))

/** Appel au serveur hors de l'écran principal, puis actualisation. */
private fun MainActivity.appelControle(appel: () -> Unit) {
    Thread {
        var err: String? = null
        try { appel() } catch (x: Exception) { err = x.message }
        bg {
            if (err != null) toast(clairErreur(err))
            if (titleView.text == TITRE) modificationsScreen()
        }
    }.start()
}

private fun MainActivity.refuser(ids: JSONArray, forcer: Boolean) {
    Thread {
        var err: String? = null
        var rechange: JSONArray? = null
        try {
            val r = JSONObject(decider(ids, "refuse", forcer))
            if (!r.optBoolean("ok")) rechange = r.optJSONArray("rechange")
        } catch (x: Exception) { err = x.message }
        bg {
            val champs = rechange
            if (champs != null) {
                val noms = (0 until champs.length()).joinToString(", ") { nomChamp(champs.getString(it)) }
                confirm("Changé à nouveau depuis : $noms. Revenir quand même à l'ancienne valeur ?", "Refuser quand même") { refuser(ids, true) }
            } else {
                if (err != null) toast(clairErreur(err)) else toast("Modification refusée.")
                if (titleView.text == TITRE) modificationsScreen()
                syncNow(false)
            }
        }
    }.start()
}

private val tablesAvecFormulaire = setOf("proclamateurs", "rapports", "groupes", "visites", "presences", "comptes", "semaines_particulieres", "nominations")

private fun corrigeable(m: JSONObject) = m.str("table_name") in tablesAvecFormulaire && m.str("action") != "supprimé"

/** Ouvre le formulaire habituel ; l'enregistrement du propriétaire marque la modification « corrigée ». */
private fun MainActivity.corriger(groupe: List<JSONObject>) {
    val m = groupe.first()
    val t = m.str("table_name")
    val cle = m.str("cle")
    Thread {
        sync.run() // le formulaire doit partir de la dernière version
        bg {
            val o = db.get(t, cle)?.takeIf { it.isNull("deleted_at") }
            if (o == null) { toast("Élément introuvable. Vérifiez la connexion, puis réessayez."); return@bg }
            aCorriger = groupe.map { it.getLong("id") } to groupe.map { it.str("cle") }.toSet()
            when (t) {
                "proclamateurs" -> ficheScreen(cle)
                "rapports" -> rapportEdit(o.str("proclamateur_id"), o.str("mois"), { modificationsScreen() })
                "groupes" -> { reglagesScreen(); groupDialog(o) }
                "visites" -> visiteScreen(cle)
                "presences" -> { reunionsScreen(); presenceDialog(o) }
                "comptes" -> if (o.str("type") == "operation") operationScreen(cle, retour = { modificationsScreen() }) else comptesScreen()
                "nominations" -> Poste.parCode(o.str("poste"))?.let { posteScreen(it, o.str("groupe_id")) } ?: nominationsScreen()
                else -> reunionsScreen()
            }
        }
    }.start()
}

/** Appelé à chaque enregistrement local : si c'est un élément à corriger, la modification est close. */
internal fun MainActivity.saisieEnregistree(cle: String) {
    val (ids, cles) = aCorriger ?: return
    if (cle !in cles) return
    aCorriger = null
    Thread {
        try { decider(JSONArray(ids), "corrige"); compterModifications() } catch (_: Exception) {}
    }.start()
}
