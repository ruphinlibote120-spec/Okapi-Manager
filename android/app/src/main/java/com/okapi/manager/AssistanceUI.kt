package com.okapi.manager

import android.app.AlertDialog
import android.graphics.Color
import android.widget.LinearLayout
import org.json.JSONObject
import java.time.LocalDate

private fun saisiesFaites(db: Db) = db.all("presences").map { it.str("date_reunion") to it.str("type") }
private fun particulieres(db: Db) = db.all("semaines_particulieres").associate { it.str("semaine").take(10) to it.str("motif") }

/** Semaines dont une saisie obligatoire est attendue aujourd'hui. */
internal fun assistanceEnRetard(db: Db): List<Assistance.Semaine> =
    Assistance.enRetard(LocalDate.now(), saisiesFaites(db), particulieres(db))

private fun nomType(t: String) = if (t == "weekend") "réunion de week-end" else "réunion de semaine"
private fun nomSemaine(l: LocalDate) = "Semaine du ${jjmmaaaa(l.toString())}"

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

/** En haut du S-88 : la semaine en cours, les semaines incomplètes et les semaines particulières. */
internal fun MainActivity.saisiesObligatoires(c: LinearLayout) {
    val today = LocalDate.now()
    val toutes = Assistance.semaines(today, saisiesFaites(db), particulieres(db))
    val courante = Assistance.lundi(today)
    val visibles = toutes.filter { it.lundi == courante || it.manque.isNotEmpty() }
        .filterIndexed { i, s -> s.motif == null || i < 6 }
    for (sem in visibles) {
        val k = card(c, 10)
        text(k, nomSemaine(sem.lundi) + if (sem.lundi == courante) " (en cours)" else "", 15f, true)
        for (type in listOf("semaine", "weekend")) {
            val faite = type !in sem.manque
            val etat = if (faite) "saisie ✓" else if (sem.motif != null) "non exigée" else "à saisir"
            text(k, "${nomType(type).replaceFirstChar { it.uppercase() }} : $etat", 13.5f, color = if (faite || sem.motif != null) grey else Ui.AMBER_T, top = 4)
        }
        if (sem.motif != null) text(k, "Semaine particulière : ${Assistance.MOTIFS[sem.motif]}", 13f, true, Ui.G, 6)
        if (!s.canWrite()) continue
        for (type in sem.manque) button(k, "Saisir la ${nomType(type)}", sem.motif == null, 8) {
            val date = if (Assistance.lundi(today) == sem.lundi) today.toString() else ""
            presenceDialog(null, date, type, "${sem.lundi}:$type")
        }
        if (sem.motif != null) button(k, "Annuler la semaine particulière", false, 8) {
            confirm("Exiger à nouveau les deux saisies pour la ${nomSemaine(sem.lundi).lowercase()} ?") { enregistrerSemaine(sem.lundi, null) }
        } else if (sem.manque.isNotEmpty()) button(k, "Semaine particulière…", false, 6) { semaineParticuliereDialog(sem.lundi) }
    }
}

private fun MainActivity.semaineParticuliereDialog(lundi: LocalDate) {
    val motifs = Assistance.motifsPermis(lundi)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
    text(box, "Une seule saisie, ou aucune, n'est permise que pendant le Mémorial, l'assemblée régionale ou l'assemblée de circonscription.", 13f, color = grey)
    val sp = spinner(box, "Motif", listOf("Choisir le motif") + motifs.map { Assistance.MOTIFS.getValue(it) }, 0)
    AlertDialog.Builder(this).setTitle(nomSemaine(lundi)).setView(box)
        .setPositiveButton("Enregistrer") { _, _ ->
            val i = sp.selectedItemPosition - 1
            if (i < 0) toast("Choisissez le motif.") else enregistrerSemaine(lundi, motifs[i])
        }
        .setNegativeButton("Annuler", null).show()
}

/** motif = null : la semaine redevient ordinaire. */
private fun MainActivity.enregistrerSemaine(lundi: LocalDate, motif: String?) {
    val id = reunionId(s.assembleeId, lundi.toString(), "particuliere")
    val o = db.get("semaines_particulieres", id) ?: JSONObject().apply { put("id", id); put("assemblee_id", s.assembleeId) }
    o.put("semaine", lundi.toString())
    if (motif == null) o.put("deleted_at", nowIso()) else { o.put("motif", motif); o.put("deleted_at", JSONObject.NULL) }
    db.save("semaines_particulieres", o, true)
    syncSoon(); reunionsScreen()
}
