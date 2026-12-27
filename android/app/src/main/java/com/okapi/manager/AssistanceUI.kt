package com.okapi.manager

import android.app.AlertDialog
import android.graphics.Color
import android.view.View
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONObject
import java.time.LocalDate

private fun saisiesFaites(db: Db) = db.all("presences").map { it.str("date_reunion") to it.str("type") }
private fun particulieres(db: Db) = db.all("semaines_particulieres").associate {
    it.str("semaine").take(10) to Changement(it.str("motif"), it.str("autre_assemblee"), it.str("jour_semaine"), it.str("jour_weekend"))
}

/** Semaines dont une saisie obligatoire est attendue aujourd'hui. */
internal fun assistanceEnRetard(db: Db): List<Assistance.Semaine> =
    Assistance.enRetard(LocalDate.now(), saisiesFaites(db), particulieres(db))

/** Ce que la notification de 18 h doit annoncer aujourd'hui. */
internal fun assistanceANotifier(db: Db): List<Assistance.Semaine> =
    Assistance.aNotifier(LocalDate.now(), saisiesFaites(db), particulieres(db))

private fun nomType(t: String) = if (t == "weekend") "réunion de week-end" else "réunion de semaine"
private fun nomSemaine(l: LocalDate) = "Semaine du ${jjmmaaaa(l.toString())}"
private val NOMS_JOURS = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
private fun nomJour(d: LocalDate) = "${NOMS_JOURS[d.dayOfWeek.value - 1]} ${jjmmaaaa(d.toString()).take(5)}"
/** La nouvelle date d'une réunion déplacée, sinon null. */
private fun nouveauJour(c: Changement?, type: String): LocalDate? =
    c?.jour(type)?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
private fun nomChangement(c: Changement) =
    Assistance.MOTIFS.getValue(c.motif) + if (c.motif == Assistance.AUTRE_ASSEMBLEE && c.autre.isNotBlank()) " : ${c.autre}" else ""

internal fun resumeRetard(retard: List<Assistance.Semaine>): String {
    val lignes = retard.take(4).joinToString("\n") { s -> "${nomSemaine(s.lundi)} : ${s.manque.joinToString(" et ") { nomType(it) }}" }
    return if (retard.size > 4) "$lignes\n… et ${retard.size - 4} autre(s) semaine(s)" else lignes
}

/** Rappel à l'ouverture de l'application, pour ceux qui saisissent l'assistance. */
internal fun MainActivity.dialogueAssistance() {
    if (!s.canWrite() || s.lastSync == 0L) return
    val retard = assistanceEnRetard(db)
    if (retard.isEmpty()) return
    AlertDialog.Builder(this).setTitle("Assistance à saisir").setMessage(resumeRetard(retard)).setCancelable(false)
        .setPositiveButton("Saisir maintenant") { _, _ -> reunionsScreen() }
        .setNegativeButton("Plus tard", null).show()
}

internal fun MainActivity.carteAssistanceEnRetard(c: LinearLayout) {
    if (!s.canWrite()) return
    val retard = assistanceEnRetard(db)
    if (retard.isEmpty()) return
    val k = card(c, 0)
    k.background = bg(Ui.AMBER_L, 14, Color.parseColor("#E8C766"))
    text(k, "Assistance à saisir (obligatoire)", 15f, true, Ui.AMBER_T)
    text(k, resumeRetard(retard), 13f, color = Ui.AMBER_T, top = 4)
    button(k, "Saisir maintenant", true, 8) { reunionsScreen() }
}

/** En haut du S-88 : la semaine en cours, les semaines incomplètes et les changements de réunion. */
internal fun MainActivity.saisiesObligatoires(c: LinearLayout) {
    val today = LocalDate.now()
    val toutes = Assistance.semaines(today, saisiesFaites(db), particulieres(db))
    val courante = Assistance.lundi(today)
    val visibles = toutes.filter { it.lundi == courante || it.manque.isNotEmpty() }
        .filterIndexed { i, s -> s.aSaisir.isNotEmpty() || i < 6 }
    for (sem in visibles) {
        val k = card(c, 10)
        text(k, nomSemaine(sem.lundi) + if (sem.lundi == courante) " (en cours)" else "", 15f, true)
        val ch = sem.changement
        for (type in listOf("semaine", "weekend")) {
            val faite = type !in sem.manque
            val annulee = ch?.jour(type) == Assistance.ANNULEE
            val etat = if (faite) "saisie ✓" else if (annulee) "n'a pas lieu" else if (!sem.exige(type)) "non exigée" else "à saisir"
            val jour = nouveauJour(ch, type)?.let { " (${nomJour(it).lowercase()})" } ?: ""
            text(k, "${nomType(type).replaceFirstChar { it.uppercase() }}$jour : $etat", 13.5f,
                color = if (faite || !sem.exige(type)) grey else Ui.AMBER_T, top = 4)
        }
        if (ch != null) text(k, "Changement : ${nomChangement(ch)}", 13f, true, Ui.G, 6)
        if (!s.canWrite()) continue
        for (type in sem.manque) {
            if (ch?.jour(type) == Assistance.ANNULEE) continue
            button(k, "Saisir la ${nomType(type)}", sem.exige(type), 8) {
                val prevu = nouveauJour(ch, type)?.takeIf { !it.isAfter(today) }
                val date = prevu?.toString() ?: if (courante == sem.lundi) today.toString() else ""
                presenceDialog(null, date, type, "${sem.lundi}:$type")
            }
        }
        if (ch != null) {
            button(k, "Modifier le changement", false, 8) { changementDialog(sem.lundi) }
            button(k, "Annuler le changement", false, 6) {
                confirm("Remettre les réunions habituelles pour la ${nomSemaine(sem.lundi).lowercase()} ?") { enregistrerChangement(sem.lundi, null) }
            }
        } else if (sem.lundi == courante || sem.manque.isNotEmpty()) button(k, "Changement de réunion…", false, 6) { changementDialog(sem.lundi) }
    }
}

/** Motif du changement et, pour chaque réunion de la semaine, son nouveau jour ou son annulation. */
internal fun MainActivity.changementDialog(lundi: LocalDate) {
    if (!s.canWrite()) { toast("Consultation seulement."); return }
    val actuel = particulieres(db)[lundi.toString()]
    val motifs = Assistance.MOTIFS.keys.toList()
    val valeurs = Assistance.choixJour(lundi)
    val libelles = listOf("Jour habituel", "N'a pas lieu") + valeurs.drop(2).map { nomJour(LocalDate.parse(it)) }
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8)) }
    text(box, "Indiquez le motif, puis pour chaque réunion son nouveau jour ou « N'a pas lieu ».", 13f, color = grey)
    val motif = spinner(box, "Motif", listOf("Choisir le motif") + motifs.map { Assistance.MOTIFS.getValue(it) }, motifs.indexOf(actuel?.motif) + 1)
    val zoneAutre = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    box.addView(zoneAutre, LinearLayout.LayoutParams(-1, -2))
    val autre = field(zoneAutre, "Nom de cette assemblée", actuel?.autre ?: "")
    fun montrerAutre() {
        zoneAutre.visibility = if (motifs.getOrNull(motif.selectedItemPosition - 1) == Assistance.AUTRE_ASSEMBLEE) View.VISIBLE else View.GONE
    }
    montrerAutre()
    motif.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) = montrerAutre()
        override fun onNothingSelected(p: AdapterView<*>?) {}
    }
    val sem = spinner(box, "Réunion de semaine", libelles, valeurs.indexOf(actuel?.jourSemaine))
    val we = spinner(box, "Réunion de week-end", libelles, valeurs.indexOf(actuel?.jourWeekend))

    val d = AlertDialog.Builder(this).setTitle(nomSemaine(lundi))
        .setView(ScrollView(this).apply { addView(box) })
        .setPositiveButton("Enregistrer", null)
        .setNegativeButton("Annuler") { _, _ -> brouillons.enregistre() }
        .show()
    d.setOnDismissListener { brouillons.fermerDialogue() }
    // Le dialogue reste ouvert tant qu'il manque quelque chose.
    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val m = motifs.getOrNull(motif.selectedItemPosition - 1) ?: ""
        val nom = autre.text.toString().trim()
        val js = valeurs[sem.selectedItemPosition]
        val jw = valeurs[we.selectedItemPosition]
        val erreur = Assistance.erreur(m, nom, js, jw)
        if (erreur != null) toast(erreur) else {
            brouillons.enregistre()
            d.dismiss()
            enregistrerChangement(lundi, Changement(m, if (m == Assistance.AUTRE_ASSEMBLEE) nom else "", js, jw))
        }
    }
    brouillons.garder("changement:$lundi", route("changement", "lundi" to lundi.toString()), box, dansDialogue = true)
}

/** changement = null : la semaine redevient ordinaire. */
private fun MainActivity.enregistrerChangement(lundi: LocalDate, changement: Changement?) {
    val id = reunionId(s.assembleeId, lundi.toString(), "particuliere")
    val o = db.get("semaines_particulieres", id) ?: JSONObject().apply { put("id", id); put("assemblee_id", s.assembleeId) }
    o.put("semaine", lundi.toString())
    if (changement == null) o.put("deleted_at", nowIso()) else {
        o.put("motif", changement.motif)
        o.put("autre_assemblee", changement.autre)
        o.put("jour_semaine", changement.jourSemaine)
        o.put("jour_weekend", changement.jourWeekend)
        o.put("deleted_at", JSONObject.NULL)
    }
    db.save("semaines_particulieres", o, true)
    syncSoon(); reunionsScreen()
}
