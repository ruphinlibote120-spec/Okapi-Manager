package com.okapi.manager

import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.Spinner
import org.json.JSONObject

// ------------------------------------------------------------------ qui occupe quoi

private fun MainActivity.lignesPoste(p: Poste, groupe: String) = db.all("nominations")
    .filter { it.str("poste") == p.code && (!p.parGroupe || it.str("groupe_id") == groupe) }

private fun MainActivity.ouvertes(p: Poste, personne: String, groupe: String) =
    lignesPoste(p, groupe).filter { it.str("proclamateur_id") == personne && it.str("fin").isBlank() }

internal fun MainActivity.titulaires(p: Poste, groupe: String = ""): List<String> = when (p.source) {
    Source.PRIVILEGE -> db.all("proclamateurs").filter { it.str("statut") == "membre" && it.str("privilege") == p.code }
        .sortedBy { cleTri(it) }.map { it.str("id") }
    Source.SERVICE -> db.all("proclamateurs").filter { it.str("statut") == "membre" && it.str("service") == p.code }
        .sortedBy { cleTri(it) }.map { it.str("id") }
    Source.COMPTES -> listOf(reglagesComptes().optString(p.code)).filter { it.isNotBlank() }
    Source.HISTORIQUE -> lignesPoste(p, groupe).filter { it.str("fin").isBlank() }.map { it.str("proclamateur_id") }.distinct()
}

private fun MainActivity.nomPersonne(id: String) = db.get("proclamateurs", id)?.let { nomComplet(it) } ?: "Personne introuvable"

private fun MainActivity.auditeurPrecedent(): String? {
    val precedent = trimestreDe(java.time.YearMonth.parse(trimestreDe(moisCourant.take(7)).first).minusMonths(1).toString()).first
    return db.get("comptes", reunionId(s.assembleeId, precedent, "audit"))?.optJSONObject("donnees")?.optString("auditeur")
}

private fun autreTitre(p: Poste): Poste? = when (p) {
    Poste.ANCIEN -> Poste.ASSISTANT
    Poste.ASSISTANT -> Poste.ANCIEN
    else -> null
}

// ------------------------------------------------------------------ nommer et retirer

/** Retourne la raison du refus, ou null si la nomination est possible. */
internal fun MainActivity.verifierNomination(p: Poste, personne: String, groupe: String, date: String): String? {
    val o = db.get("proclamateurs", personne) ?: return "Choisissez une personne."
    if (date.length != 10) return "Choisissez la date d'effet."
    if (o.str("statut") != "membre") return "Cette personne n'est plus membre de l'assemblée."
    if (p.freres && o.str("sexe") != "M") return "Ce poste est réservé aux frères (vérifiez le sexe sur la fiche)."
    if (p.parGroupe && groupe.isBlank()) return "Choisissez un groupe."
    if (personne in titulaires(p, groupe)) return "Cette personne occupe déjà ce poste."
    if (p.parGroupe) {
        val autre = if (p == Poste.SURVEILLANT_GROUPE) Poste.ADJOINT_GROUPE else Poste.SURVEILLANT_GROUPE
        if (personne in titulaires(autre, groupe)) return "Le surveillant et l'adjoint d'un groupe sont deux frères différents."
    }
    val tenus = Poste.entries.filter { it.source == Source.COMPTES }.associateWith { reglagesComptes().optString(it.code) }
    conflitComptes(p, personne, tenus, auditeurPrecedent())?.let { return it }
    val remplacees = if (p.unique) titulaires(p, groupe).flatMap { ouvertes(p, it, groupe) } else emptyList()
    val autres = autreTitre(p)?.let { ouvertes(it, personne, "") } ?: emptyList()
    (remplacees + autres).map { it.str("debut") }.filter { it > date }.maxOrNull()?.let {
        return "La date d'effet précède la nomination en cours (${jjmmaaaa(it)})."
    }
    return null
}

private fun MainActivity.ligneNomination(p: Poste, personne: String, groupe: String, debut: String?, note: String) =
    JSONObject().put("id", newId()).put("assemblee_id", s.assembleeId).put("poste", p.code)
        .put("proclamateur_id", personne).put("groupe_id", if (p.parGroupe) groupe else JSONObject.NULL)
        .put("debut", debut ?: JSONObject.NULL).put("fin", JSONObject.NULL).put("note", note).put("deleted_at", JSONObject.NULL)

/** Clôt l'historique ; s'il n'y en a pas (nomination faite avant cette rubrique), une ligne sans date de début est créée. */
private fun MainActivity.fermer(p: Poste, personne: String, groupe: String, date: String, note: String = "") {
    val lignes = ouvertes(p, personne, groupe).ifEmpty { listOf(ligneNomination(p, personne, groupe, null, "")) }
    for (l in lignes) {
        l.put("fin", date)
        if (note.isNotBlank()) l.put("note", listOf(l.str("note"), note).filter { it.isNotBlank() }.joinToString(" · "))
        db.save("nominations", l, true)
    }
}

/** Écrit (ou efface) le titulaire là où le reste de l'application le lit. */
private fun MainActivity.ecrireSource(p: Poste, personne: String, nomme: Boolean, date: String) {
    when (p.source) {
        Source.PRIVILEGE, Source.SERVICE -> {
            val o = db.get("proclamateurs", personne) ?: return
            if (p.source == Source.PRIVILEGE) o.put("privilege", if (nomme) p.code else "")
            else appliquerService(o, if (nomme) p.code else "aucun", date.take(7) + "-01")
            db.save("proclamateurs", o, true)
        }
        Source.COMPTES -> {
            val ligne = db.get("comptes", idReglages())
            val r = JSONObject(reglagesComptes().toString()).put(p.code, if (nomme) personne else "")
            enregistrerCompte(idReglages(), "reglages", ligne?.str("date_ref")?.ifBlank { null } ?: currentMonthIso(), r)
        }
        Source.HISTORIQUE -> {}
    }
}

internal fun MainActivity.nommer(p: Poste, personne: String, groupe: String, date: String, note: String = ""): String? {
    verifierNomination(p, personne, groupe, date)?.let { return it }
    if (p.unique) for (ancien in titulaires(p, groupe)) fermer(p, ancien, groupe, date)
    autreTitre(p)?.let { if (personne in titulaires(it)) fermer(it, personne, "", date) }
    ecrireSource(p, personne, true, date)
    db.save("nominations", ligneNomination(p, personne, groupe, date, note), true)
    syncSoon()
    return null
}

internal fun MainActivity.retirer(p: Poste, personne: String, groupe: String, date: String, note: String = ""): String? {
    if (personne !in titulaires(p, groupe)) return "Cette personne n'occupe plus ce poste."
    if (date.length != 10) return "Choisissez la date d'effet."
    ouvertes(p, personne, groupe).map { it.str("debut") }.filter { it > date }.maxOrNull()?.let {
        return "La date précède la nomination (${jjmmaaaa(it)})."
    }
    fermer(p, personne, groupe, date, note)
    ecrireSource(p, personne, false, date)
    syncSoon()
    return null
}

// ------------------------------------------------------------------ écrans

private fun MainActivity.titrePoste(p: Poste, groupe: String) =
    if (p.parGroupe) "${p.titre} · ${groupName(groupe)}" else p.titre

/** Les postes liés aux comptes ne se voient qu'avec l'accès aux comptes. */
private fun MainActivity.visible(p: Poste) = p.source != Source.COMPTES || accesComptes()

private fun aujourdhui() = java.time.LocalDate.now().toString()

private fun libelleDate(p: Poste, iso: String) =
    if (p.source == Source.SERVICE) Labels.moisLong(iso).lowercase() else jjmmaaaa(iso)

/** Choix de la date d'effet : un mois pour le service de pionnier, un jour sinon. Retourne la date choisie. */
private fun MainActivity.champEffet(p: Poste, c: LinearLayout): () -> String {
    if (p.source != Source.SERVICE) {
        val d = dateField(c, "Date d'effet", aujourdhui())
        return { d.isoDate() }
    }
    val ref = currentMonthIso()
    val mois = (-36..1).map { addMonths(ref, it) }.reversed()
    val sp = spinner(c, "À partir du mois de", mois.map { Labels.moisLong(it) }, mois.indexOf(ref))
    return { mois[sp.selectedItemPosition] }
}

internal fun MainActivity.nominationsScreen() {
    tab = 0
    screen("Nominations", { home() }, refresh = { if (titleView.text == "Nominations") nominationsScreen() }) { c ->
        if (s.role == "surveillant") { vide(c, "🔒", "Accès réservé", ""); return@screen }
        text(c, "Toutes les nominations se font ici. Touchez un poste pour nommer, retirer ou voir l'historique.", 13f, color = grey)
        fun ligne(k: LinearLayout, p: Poste, groupe: String, label: String) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(4)) }
            text(box, label, 13f, color = grey)
            val qui = titulaires(p, groupe)
            text(box, if (qui.isEmpty()) "Personne" else qui.joinToString("\n") { nomPersonne(it) }, 15f, qui.isNotEmpty(), if (qui.isEmpty()) grey else ink)
            box.setOnClickListener { haptic(box); posteScreen(p, groupe) }
            k.addView(box, LinearLayout.LayoutParams(-1, -2))
        }
        for ((rubrique, postes) in Poste.entries.filter { visible(it) }.groupBy { it.rubrique }) {
            text(c, rubrique, 17f, true, Ui.INK, 18)
            if (postes.first().parGroupe) {
                val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
                if (groupes.isEmpty()) text(c, "Créez d'abord un groupe de prédication dans Réglages.", 13f, color = grey, top = 6)
                for (g in groupes) {
                    val k = card(c, 8)
                    text(k, groupName(g.str("id")), 15f, true, Ui.G)
                    for (p in postes) ligne(k, p, g.str("id"), p.titre)
                }
            } else {
                val k = card(c, 8)
                for (p in postes) ligne(k, p, "", p.titre)
            }
        }
    }
}

internal fun MainActivity.posteScreen(p: Poste, groupe: String = "") {
    tab = 0
    val titre = titrePoste(p, groupe)
    screen(titre, { nominationsScreen() }, refresh = { if (titleView.text == titre) posteScreen(p, groupe) }) { c ->
        if (s.role == "surveillant" || !visible(p)) { vide(c, "🔒", "Accès réservé", ""); return@screen }
        val editer = s.canWrite()
        val qui = titulaires(p, groupe)
        if (qui.isEmpty()) text(c, "Personne n'occupe ce poste.", 14f, color = grey)
        for (id in qui) {
            val k = card(c, 8)
            text(k, nomPersonne(id), 16f, true)
            val debut = ouvertes(p, id, groupe).map { it.str("debut") }.filter { it.isNotBlank() }.maxOrNull()
            text(k, if (debut == null) "Date de début non renseignée" else "Depuis ${if (p.source == Source.SERVICE) "" else "le "}${libelleDate(p, debut)}", 13f, color = grey, top = 2)
            if (db.get("proclamateurs", id)?.str("statut") != "membre") text(k, "⚠ N'est plus membre de l'assemblée", 13f, color = Ui.RED, top = 2)
            if (editer) button(k, "Retirer", false, 8) { dialogueRetrait(p, id, groupe) }
        }
        if (editer) button(c, "Nommer", true, 12) { nominationScreen(p, groupe) }

        val histo = lignesPoste(p, groupe).sortedByDescending { it.str("fin").ifBlank { "9999" } + it.str("debut") }
        if (histo.isNotEmpty()) text(c, "Historique", 17f, true, Ui.INK, 18)
        for (l in histo) {
            val k = card(c, 6)
            text(k, nomPersonne(l.str("proclamateur_id")), 15f, true)
            val du = l.str("debut").let { if (it.isBlank()) "Début non renseigné" else "Du ${libelleDate(p, it)}" }
            val au = l.str("fin").let {
                when {
                    it.isNotBlank() -> "au ${libelleDate(p, it)}"
                    l.str("proclamateur_id") in qui -> "à aujourd'hui"
                    else -> "retiré, date non renseignée"
                }
            }
            text(k, "$du, $au", 13f, color = grey, top = 2)
            if (l.str("note").isNotBlank()) text(k, l.str("note"), 13f, top = 2)
            if (editer && l.str("proclamateur_id") !in qui) k.setOnClickListener {
                confirm("Effacer cette ligne de l'historique (saisie par erreur) ?", "Effacer") {
                    l.put("deleted_at", nowIso()); db.save("nominations", l, true); syncSoon(); posteScreen(p, groupe)
                }
            }
        }
    }
}

private fun MainActivity.dialogueRetrait(p: Poste, personne: String, groupe: String) {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
    val effet = champEffet(p, box)
    val note = field(box, "Note (facultatif)")
    AlertDialog.Builder(this).setTitle("Retirer ${nomPersonne(personne)} : ${titrePoste(p, groupe)} ?").setView(box)
        .setPositiveButton("Retirer") { _, _ ->
            val erreur = retirer(p, personne, groupe, effet(), note.text.toString().trim())
            if (erreur != null) toast(erreur) else { ok(); posteScreen(p, groupe) }
        }
        .setNegativeButton("Annuler", null).show()
}

internal fun MainActivity.nominationScreen(p: Poste, groupe: String = "") {
    tab = 0
    screen("Nommer", { posteScreen(p, groupe) }) { c ->
        if (!s.canWrite()) { vide(c, "🔒", "Accès réservé", "Administrateur et secrétaire."); return@screen }
        text(c, titrePoste(p, groupe), 17f, true)
        val deja = titulaires(p, groupe)
        val gens = db.all("proclamateurs")
            .filter { it.str("statut") == "membre" && (!p.freres || it.str("sexe") == "M") && it.str("id") !in deja }
            .sortedBy { cleTri(it) }
        if (gens.isEmpty()) { vide(c, "👤", "Aucune personne à nommer", ""); return@screen }
        val choix: Spinner = spinner(c, "Personne", listOf("— à choisir —") + gens.map { nomComplet(it) }, 0)
        val effet = champEffet(p, c)
        val note = field(c, "Note (facultatif)")
        setAction("Nommer") {
            val o = gens.getOrNull(choix.selectedItemPosition - 1)
            if (o == null) { toast("Choisissez une personne."); return@setAction }
            val id = o.str("id")
            val date = effet()
            val refus = verifierNomination(p, id, groupe, date)
            if (refus != null) { toast(refus); return@setAction }
            val avis = ArrayList<String>()
            if (o.str("date_bapteme").isBlank()) avis.add("Aucune date de baptême sur la fiche.")
            if (p.unique) for (a in deja) avis.add("${nomPersonne(a)} sera retiré de ce poste.")
            autreTitre(p)?.let { if (id in titulaires(it)) avis.add("Ce titre remplace celui qui figure sur la fiche.") }
            if (p.ouvreComptes) avis.add("${nomComplet(o)} aura accès aux comptes dans l'application.")
            confirm("Nommer ${nomComplet(o)} : ${titrePoste(p, groupe)} ?" + avis.joinToString("") { "\n\n• $it" }, "Nommer") {
                val erreur = nommer(p, id, groupe, date, note.text.toString().trim())
                if (erreur != null) toast(erreur) else { brouillons.enregistre(); ok(); posteScreen(p, groupe) }
            }
        }
        brouillons.garder("nomination:${p.code}:$groupe", route("nomination", "poste" to p.code, "groupe" to groupe), c, nouveau = true)
    }
}
