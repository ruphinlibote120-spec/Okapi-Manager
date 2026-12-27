package com.okapi.manager

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

// ================================================================== diagnostic et erreurs

internal fun MainActivity.diag(): String {
    val v = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "?" }
    return "Okapi Manager $v · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
        "Rôle : ${s.role} · Assemblée : ${s.assembleeNom}\n" +
        "Dernière synchro : ${if (s.lastSync == 0L) "jamais" else java.util.Date(s.lastSync).toString()} · En attente : ${db.dirtyCount()} · Conflits : ${sync.conflicts.size}"
}

internal fun MainActivity.installCrashHandler() {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        try {
            val trace = android.util.Log.getStackTraceString(e).take(3500)
            getSharedPreferences("ui", 0).edit().putString("crash", diag() + "\n\n" + trace).commit()
        } catch (_: Exception) {}
        prev?.uncaughtException(t, e)
    }
}

internal fun MainActivity.showCrashIfAny() {
    val p = getSharedPreferences("ui", 0)
    val rapport = p.getString("crash", null) ?: return
    p.edit().remove("crash").apply()
    AlertDialog.Builder(this).setTitle("Un problème est survenu")
        .setMessage("L'application s'est arrêtée lors de la dernière utilisation. Vos données sont conservées. Vous pouvez envoyer un rapport pour que le problème soit corrigé.")
        .setPositiveButton("Envoyer le rapport") { _, _ -> envoyerTexte("Rapport de problème Okapi Manager", rapport) }
        .setNegativeButton("Ignorer", null).show()
}

internal fun MainActivity.envoyerTexte(sujet: String, texte: String) {
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, sujet).putExtra(Intent.EXTRA_TEXT, texte), sujet))
}

/** Message d'erreur compréhensible à la place des messages techniques. */
internal fun clairErreur(m: String?): String {
    val t = (m ?: "").lowercase()
    return when {
        t.isBlank() -> "Une erreur est survenue. Réessayez."
        t.contains("jwt") || t.contains("expir") -> "Votre session a expiré : reconnectez-vous."
        t.contains("row-level security") || t.contains("permission denied") -> "Vous n'avez pas le droit de faire cette modification."
        t.contains("timeout") || t.contains("unable to resolve") || t.contains("failed to connect") -> "Pas de connexion Internet. Vos données restent sur le téléphone."
        else -> m ?: ""
    }
}

// ================================================================== sauvegardes

private fun MainActivity.contenuSauvegarde(): Pair<JSONObject, Int> {
    val tables = JSONObject(); var nb = 0
    for (t in Db.TABLES - "comptes_pieces") {
        val arr = JSONArray()
        for (o in db.all(t)) { val c = JSONObject(o.toString()); c.remove("photo"); arr.put(c); nb++ }
        tables.put(t, arr)
    }
    return tables to nb
}

internal fun MainActivity.sauvegarder(type: String, fin: (String?) -> Unit) {
    Thread {
        try {
            val (tables, nb) = contenuSauvegarde()
            val row = JSONObject().put("assemblee_id", s.assembleeId).put("type", type).put("nb", nb).put("contenu", tables)
            api.upsert("sauvegardes", JSONArray().put(row))
            getSharedPreferences("ui", 0).edit().putLong("lastbackup", System.currentTimeMillis()).apply()
            bg { fin(null) }
        } catch (x: Exception) { bg { fin(clairErreur(x.message)) } }
    }.start()
}

internal fun MainActivity.sauvegardeAutoSiBesoin() {
    if (!s.canWrite() || s.lastSync == 0L) return
    if (System.currentTimeMillis() - s.lastSync > 24L * 3600_000) return
    val last = getSharedPreferences("ui", 0).getLong("lastbackup", 0L)
    if (System.currentTimeMillis() - last < 7L * 24 * 3600_000) return
    sauvegarder("auto") { }
}

internal fun heureLocale(iso: String): String = try {
    java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
} catch (_: Exception) { iso.take(16).replace('T', ' ') }

internal fun MainActivity.sauvegardesScreen() {
    tab = 4
    screen("Sauvegardes", { reglagesScreen() }, refresh = { if (titleView.text == "Sauvegardes") sauvegardesScreen() }) { c ->
        text(c, "Une copie de toutes les données de l'assemblée est faite automatiquement chaque semaine et gardée dans le cloud (les 12 dernières). Les photos n'en font pas partie.", 13f, color = grey)
        button(c, "Sauvegarder maintenant", true, 10) {
            toast("Sauvegarde en cours…")
            sauvegarder("manuelle") { e -> if (e == null) { ok("✓ Sauvegarde faite"); sauvegardesScreen() } else toast(e) }
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        text(box, "Chargement…", 13f, color = grey, top = 12)
        Thread {
            try {
                val rows = api.select("sauvegardes", "select=id,created_at,type,nb&assemblee_id=eq.${s.assembleeId}&order=created_at.desc&limit=12")
                bg {
                    box.removeAllViews()
                    if (rows.length() == 0) vide(box, "☁", "Aucune sauvegarde", "Touchez « Sauvegarder maintenant ».")
                    for (i in 0 until rows.length()) {
                        val r = rows.getJSONObject(i)
                        val k = card(box, 8)
                        text(k, heureLocale(r.getString("created_at")), 15f, true)
                        text(k, (if (r.str("type") == "auto") "Automatique" else "Manuelle") + " · ${r.optInt("nb")} éléments", 12.5f, color = grey, top = 2)
                        if (s.isAdmin()) button(k, "Restaurer cette sauvegarde", false, 8) {
                            confirm("Restaurer la sauvegarde du ${heureLocale(r.getString("created_at"))} ? Les modifications faites après cette date seront annulées (une sauvegarde de sécurité est faite avant).", "Restaurer") { restaurer(r.getString("id")) }
                        }
                    }
                }
            } catch (x: Exception) { bg { box.removeAllViews(); text(box, "Liste indisponible : " + clairErreur(x.message), 13f, color = grey, top = 8) } }
        }.start()
    }
}

private fun MainActivity.restaurer(id: String) {
    toast("Restauration en cours…")
    Thread {
        try {
            val (tables0, nb0) = contenuSauvegarde()
            api.upsert("sauvegardes", JSONArray().put(JSONObject().put("assemblee_id", s.assembleeId).put("type", "avant-restauration").put("nb", nb0).put("contenu", tables0)))
            val tables = api.select("sauvegardes", "select=contenu&id=eq.$id").getJSONObject(0).getJSONObject("contenu")
            var changes = 0
            // Les comptes ne sont jamais restaurés : ils ont leur propre historique et ne s'effacent pas.
            for (t in Db.TABLES - "comptes" - "comptes_pieces") {
                // Une sauvegarde faite avant l'existence d'une table ne doit pas la vider.
                if (!tables.has(t)) continue
                val arr = tables.optJSONArray(t) ?: JSONArray()
                val snap = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i); val rid = o.getString("id"); snap.add(rid)
                    val ex = db.get(t, rid)
                    val n = JSONObject(o.toString())
                    n.put("deleted_at", JSONObject.NULL)
                    if (ex != null) {
                        if (!ex.isNull("photo")) n.put("photo", ex.get("photo"))
                        if (ex.has("updated_at")) n.put("updated_at", ex.get("updated_at"))
                        if (ex.isNull("deleted_at") && sameRow(ex, n)) continue
                    } else n.remove("updated_at")
                    db.save(t, n, true); changes++
                }
                for (ex in db.all(t)) if (!snap.contains(ex.getString("id"))) { ex.put("deleted_at", nowIso()); db.save(t, ex, true); changes++ }
            }
            sync.run()
            bg { ok("✓ Restauré ($changes changement(s))"); home() }
        } catch (x: Exception) { bg { toast("Restauration impossible : " + clairErreur(x.message)) } }
    }.start()
}

// ================================================================== journal des modifications

internal fun MainActivity.journalScreen(userId: String? = null, nom: String = "") {
    tab = 4
    val titre = if (userId == null) "Journal des modifications" else "Activité de $nom"
    screen(titre, { reglagesScreen() }, refresh = { if (titleView.text == titre) journalScreen(userId, nom) }) { c ->
        text(c, if (userId == null) "Qui a modifié quoi, et quand (les 150 dernières actions)." else "Tout ce que cette personne a fait (les 150 dernières actions).", 13f, color = grey)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        text(box, "Chargement…", 13f, color = grey, top = 12)
        Thread {
            try {
                val rows = api.select("journal", "select=created_at,user_email,action,resume,table_name&assemblee_id=eq.${s.assembleeId}" + (if (userId != null) "&user_id=eq.$userId" else "") + "&order=created_at.desc&limit=150")
                bg {
                    box.removeAllViews()
                    if (rows.length() == 0) vide(box, "📋", "Journal vide", "Les prochaines modifications apparaîtront ici.")
                    for (i in 0 until rows.length()) {
                        val r = rows.getJSONObject(i)
                        val k = card(box, 6)
                        val ico = when (r.str("action")) { "ajouté" -> "＋"; "supprimé", "radié" -> "✕"; "nommé" -> "★"; "connecté" -> "→"; else -> "✎" }
                        text(k, "$ico ${r.str("action").replaceFirstChar { it.uppercase() }} · ${r.str("resume")}", 14f, true)
                        text(k, heureLocale(r.str("created_at")) + " · " + r.str("user_email").ifBlank { "—" }, 12f, color = grey, top = 2)
                    }
                }
            } catch (x: Exception) { bg { box.removeAllViews(); text(box, "Journal indisponible : " + clairErreur(x.message), 13f, color = grey, top = 8) } }
        }.start()
    }
}

// ================================================================== conflits

internal fun MainActivity.carteRefus(c: LinearLayout) {
    val refus = sync.refusees.entries.toList()
    if (refus.isEmpty()) return
    val k = card(c, 10)
    k.background = bg(Ui.AMBER_L, 14, Ui.AMBER)
    text(k, "⚠ ${refus.size} modification(s) refusée(s) par le serveur", 15f, true, Ui.AMBER_T)
    text(k, "Elles restent sur ce téléphone. Le reste est synchronisé.", 12.5f, color = Ui.AMBER_T, top = 2)
    for ((cle, raison) in refus.take(8)) {
        val ligne = db.get(cle.first, cle.second) ?: continue
        text(k, "• ${resumeLigne(cle.first, ligne)} : ${clairErreur(raison)}", 12.5f, color = Ui.AMBER_T, top = 4)
    }
}

internal fun MainActivity.carteConflits(c: LinearLayout) {
    carteRefus(c)
    val n = sync.conflicts.size
    if (n == 0) return
    val k = card(c, 10)
    k.background = bg(Ui.AMBER_L, 14, Ui.AMBER)
    text(k, "⚠ $n modification(s) en conflit", 15f, true, Ui.AMBER_T)
    text(k, "Quelqu'un d'autre a modifié les mêmes données. Choisissez la bonne version.", 12.5f, color = Ui.AMBER_T, top = 2)
    button(k, "Résoudre", true, 8) { conflitsScreen() }
}

private fun MainActivity.resumeLigne(t: String, o: JSONObject): String = when (t) {
    "proclamateurs" -> nomComplet(o)
    "rapports" -> (db.get("proclamateurs", o.str("proclamateur_id"))?.let { nomComplet(it) } ?: "?") + " · " + Labels.moisLong(o.str("mois"))
    "groupes" -> "Groupe " + o.str("nom")
    "nominations" -> "Nomination : " + (db.get("proclamateurs", o.str("proclamateur_id"))?.let { nomComplet(it) } ?: "?") + " · " + (Poste.parCode(o.str("poste"))?.titre ?: o.str("poste"))
    "presences" -> "Assistance du " + jjmmaaaa(o.str("date_reunion"))
    "semaines_particulieres" -> "Semaine particulière du " + jjmmaaaa(o.str("semaine"))
    else -> t
}

internal fun MainActivity.conflitsScreen() {
    tab = 4
    screen("Conflits", { reglagesScreen() }, refresh = { if (titleView.text == "Conflits") conflitsScreen() }) { c ->
        val liste = sync.conflicts.toList()
        if (liste.isEmpty()) { vide(c, "✓", "Aucun conflit", "Tout est à jour."); return@screen }
        text(c, "Pour chaque ligne : gardez votre version (celle de ce téléphone) ou l'autre (celle du cloud).", 13f, color = grey)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        text(box, "Chargement…", 13f, color = grey, top = 10)
        Thread {
            try {
                val remotes = HashMap<String, JSONObject>()
                for ((t, ids) in liste.groupBy({ it.first }, { it.second })) {
                    val got = api.select(t, "select=*&id=in.(${ids.joinToString(",")})")
                    for (i in 0 until got.length()) remotes[got.getJSONObject(i).getString("id")] = got.getJSONObject(i)
                }
                bg {
                    box.removeAllViews()
                    for ((t, id) in liste) {
                        val loc = db.get(t, id) ?: continue
                        val rem = remotes[id] ?: continue
                        val k = card(box, 8)
                        text(k, resumeLigne(t, loc), 15f, true)
                        val skip = setOf("updated_at", "updated_by", "photo")
                        val keys = (loc.keys().asSequence() + rem.keys().asSequence()).toSet() - skip
                        var n = 0
                        for (key in keys.sorted()) {
                            val a = if (loc.isNull(key)) "" else loc.opt(key).toString()
                            val b = if (rem.isNull(key)) "" else rem.opt(key).toString()
                            if (a == b || (a.toDoubleOrNull() != null && a.toDoubleOrNull() == b.toDoubleOrNull())) continue
                            if (n++ < 8) text(k, "$key : moi « ${a.ifBlank { "vide" }} » · autre « ${b.ifBlank { "vide" }} »", 12.5f, color = grey, top = 4)
                        }
                        button(k, "Garder ma version", true, 10) {
                            loc.put("updated_at", rem.get("updated_at")); db.save(t, loc, true)
                            Thread { sync.run(); bg { ok(); conflitsScreen() } }.start()
                        }
                        button(k, "Garder l'autre version", false, 6) {
                            db.save(t, rem, false); sync.conflicts.remove(t to id); ok(); conflitsScreen()
                        }
                    }
                }
            } catch (x: Exception) { bg { box.removeAllViews(); text(box, "Impossible de charger : " + clairErreur(x.message), 13f, color = grey, top = 8) } }
        }.start()
    }
}

// ================================================================== rapport reçu par message

internal class RapportLu(val participe: Boolean?, val heures: Double?, val cours: Int?, val aux: Boolean?)

internal fun lireRapport(t: String): RapportLu {
    val low = t.lowercase()
    fun nombre(vararg mots: String): String? {
        for (m in mots) Regex("$m[^0-9\\n]{0,25}(\\d+(?:[.,]\\d+)?)").find(low)?.let { return it.groupValues[1] }
        return null
    }
    fun ouiNon(vararg mots: String): Boolean? {
        for (m in mots) Regex("$m[^\\n]{0,40}").find(low)?.let { l ->
            val x = l.value
            if (Regex("\\b(oui|yes|ok|✓|x)\\b").containsMatchIn(x)) return true
            if (Regex("\\b(non|no|pas)\\b").containsMatchIn(x)) return false
        }
        return null
    }
    return RapportLu(
        ouiNon("particip", "prédication", "predication", "ministère"),
        nombre("heures?", "hrs?", "h :")?.replace(',', '.')?.toDoubleOrNull(),
        nombre("cours")?.toIntOrNull(),
        ouiNon("auxiliaire")
    )
}

internal fun MainActivity.collerRapportDialog(remplir: (RapportLu) -> Unit) {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
    val et = field(box, "Collez le message reçu", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, true)
    try {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cb.primaryClip?.getItemAt(0)?.text?.let { if (it.length < 600) et.setText(it) }
    } catch (_: Exception) {}
    AlertDialog.Builder(this).setTitle("Rapport reçu par message").setView(box)
        .setPositiveButton("Remplir le rapport") { _, _ ->
            val r = lireRapport(et.text.toString())
            if (r.participe == null && r.heures == null && r.cours == null && r.aux == null) toast("Rien de reconnu. Format : Heures : 10, Cours : 2, Participé : oui.")
            else { remplir(r); toast("Vérifiez les valeurs puis enregistrez.") }
        }.setNegativeButton("Annuler", null).show()
}

// ================================================================== recherche globale

private fun sansAccent(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

internal fun MainActivity.rechercheScreen() {
    tab = 0
    screen("Rechercher", { home() }) { c ->
        val et = field(c, "Un nom, un document, un réglage…", "", InputType.TYPE_CLASS_TEXT)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        val pages = listOf(
            Triple("Tableau de bord", "accueil tableau bord rapports reçus") { home() },
            Triple("Rapports du mois (S-4)", "rapport rapports saisie s-4 s4 mois") { rapportsScreen() },
            Triple("Assistance aux réunions (S-88)", "assistance reunion reunions s-88 s88") { reunionsScreen() },
            Triple("Rapport mensuel (S-1)", "s-1 s1 rapport mensuel") { s1Screen() },
            Triple("Analyse annuelle (S-10)", "s-10 s10 analyse annuelle") { s10Screen() },
            Triple("Visite du responsable (S-61)", "s-61 s61 visite circonscription responsable semaine speciale") { visitesScreen() },
            Triple("Échéances à venir", "echeance calendrier date limite rappel") { echeancesScreen() },
            Triple("Archives des années", "archive annee historique comparer") { archivesScreen() },
            Triple("Nominations", "nomination nommer retirer ancien assistant pionnier coordinateur secretaire surveillant adjoint caisse caissier compte auditeur") { nominationsScreen() },
            Triple("Contrôle des données", "controle verification erreur probleme anomalie") { controleScreen() },
            Triple("Sauvegardes", "sauvegarde restaurer copie") { sauvegardesScreen() },
            Triple("Journal des modifications", "journal historique modifications qui") { journalScreen() },
            Triple("Doublons possibles", "doublon fusion fusionner") { doublonsScreen() },
            Triple("Réglages", "reglage parametre apparence theme") { reglagesScreen() }
        )
        fun render() {
            box.removeAllViews()
            val q = sansAccent(et.text.toString().trim())
            if (q.length < 2) { vide(box, "🔍", "Que cherchez-vous ?", "Tapez au moins deux lettres."); return }
            val gens = db.all("proclamateurs").filter { sansAccent(nomComplet(it)).contains(q) }.sortedBy { cleTri(it) }.take(30)
            if (gens.isNotEmpty()) text(box, "Proclamateurs (${gens.size})", 14f, true, Ui.G, 8)
            for (p in gens) {
                val sub = listOfNotNull(groupName(p.str("groupe_id")).takeIf { p.str("groupe_id").isNotBlank() }, Labels.privileges[p.str("privilege")]?.takeIf { p.str("privilege").isNotBlank() },
                    Labels.services[p.str("service")]?.takeIf { p.str("service") != "aucun" }).joinToString(" · ")
                personRow(box, p, sub, emptyList(), null, 6) { ficheScreen(p.str("id")) }
            }
            val ps = pages.filter { sansAccent(it.first).contains(q) || it.second.contains(q) }
            if (ps.isNotEmpty()) text(box, "Écrans et documents", 14f, true, Ui.G, 12)
            for ((titre, _, go) in ps) { val k = card(box, 6); text(k, titre, 15f, true); k.setOnClickListener { go() } }
            if (gens.isEmpty() && ps.isEmpty()) vide(box, "🔍", "Aucun résultat", "Essayez un autre mot.")
        }
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) { render() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        render()
    }
}

internal fun MainActivity.boutonRecherche(c: LinearLayout) {
    val k = card(c, 0)
    k.addView(TextView(this).apply { text = "🔍  Rechercher un nom, un document…"; textSize = 14f; setTextColor(Ui.GREY) })
    k.setOnClickListener { rechercheScreen() }
}

// ================================================================== échéances

private class Echeance(val date: Calendar, val titre: String, val detail: String, val go: (() -> Unit)?)

private fun cal(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
private fun joursJusque(c: Calendar): Int {
    val now = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    return Math.round((c.timeInMillis - now.timeInMillis) / 86400000.0).toInt()
}

private fun MainActivity.echeances(): List<Echeance> {
    val now = Calendar.getInstance(); val y = now.get(Calendar.YEAR)
    val out = ArrayList<Echeance>()
    var s10 = cal(y, Calendar.SEPTEMBER, 20); if (joursJusque(s10) < 0) s10 = cal(y + 1, Calendar.SEPTEMBER, 20)
    out.add(Echeance(s10, "Rapport S-10 à saisir sur JW Hub", "Avant le 20 septembre", { s10Screen() }))
    var m1 = cal(y, now.get(Calendar.MONTH), 1); if (joursJusque(m1) <= 0) m1 = cal(y, now.get(Calendar.MONTH) + 1, 1)
    val moisRapports = Labels.moisLong(String.format("%04d-%02d-01", m1.get(Calendar.YEAR), m1.get(Calendar.MONTH) + 1)).substringBefore(' ').lowercase()
    out.add(Echeance(m1, "Recueillir les rapports du mois précédent", "Début de mois ($moisRapports)", { rapportsScreen() }))
    for (v in db.all("visites")) {
        val d = v.str("date_visite"); if (d.length != 10) continue
        val c = cal(d.substring(0, 4).toInt(), d.substring(5, 7).toInt() - 1, d.substring(8, 10).toInt())
        if (joursJusque(c) >= 0) out.add(Echeance(c, "Visite du responsable de circonscription", semaineLabel(d), { visiteScreen(v.str("id")) }))
    }
    for (p in db.all("proclamateurs")) {
        if (p.str("statut") != "membre" || p.str("notes").contains("approximatives")) continue
        for ((champ, lib, ico) in listOf(Triple("date_naissance", "Anniversaire", "🎂"), Triple("date_bapteme", "Anniversaire de baptême", "💧"))) {
            val d = p.str(champ); if (d.length != 10) continue
            var c = cal(y, d.substring(5, 7).toInt() - 1, d.substring(8, 10).toInt())
            if (joursJusque(c) < 0) c = cal(y + 1, d.substring(5, 7).toInt() - 1, d.substring(8, 10).toInt())
            if (joursJusque(c) <= 30) out.add(Echeance(c, "$ico ${nomComplet(p)}", lib, { ficheScreen(p.str("id")) }))
        }
    }
    return out.sortedBy { it.date.timeInMillis }
}

internal fun MainActivity.echeancesScreen() {
    tab = 3
    screen("Échéances", { documentsScreen() }) { c ->
        text(c, "Ce qui arrive : rapports, formulaires, visite, anniversaires des 30 prochains jours.", 13f, color = grey)
        for (e in echeances()) {
            val j = joursJusque(e.date)
            val k = card(c, 8)
            val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
            val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
            col.addView(TextView(this).apply { text = e.titre; textSize = 14.5f; setTextColor(Ui.INK); setTypeface(null, Typeface.BOLD) })
            col.addView(TextView(this).apply { text = e.detail + " · " + String.format("%02d/%02d/%04d", e.date.get(Calendar.DAY_OF_MONTH), e.date.get(Calendar.MONTH) + 1, e.date.get(Calendar.YEAR)); textSize = 12f; setTextColor(Ui.GREY) })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            chip(row, if (j <= 0) "Aujourd'hui" else if (j == 1) "Demain" else "Dans $j j", if (j <= 7) Ui.AMBER_L else Ui.GL, if (j <= 7) Ui.AMBER_T else Ui.G)
            k.addView(row)
            e.go?.let { g -> k.setOnClickListener { g() } }
        }
    }
}

internal fun MainActivity.carteEcheances(c: LinearLayout) {
    val proches = echeances().filter { joursJusque(it.date) <= 14 }.take(3)
    if (proches.isEmpty()) return
    val k = card(c, 10)
    text(k, "Bientôt", 15f, true)
    for (e in proches) {
        val j = joursJusque(e.date)
        val t = text(k, "• ${e.titre} — " + (if (j <= 0) "aujourd'hui" else if (j == 1) "demain" else "dans $j jours"), 13.5f, top = 6)
        e.go?.let { g -> t.setOnClickListener { g() } }
    }
    button(k, "Toutes les échéances", false, 8) { echeancesScreen() }
}

// ================================================================== archives

internal fun MainActivity.archivesScreen() {
    tab = 3
    screen("Archives des années", { documentsScreen() }) { c ->
        val book = Book(db)
        val annees = (db.all("rapports").map { it.str("mois") } + db.all("presences").map { it.str("date_reunion") })
            .filter { it.length >= 7 }.map { serviceYearStart(it.substring(0, 7) + "-01") }.toSortedSet().toList().reversed()
        text(c, "Une carte par année de service : touchez-la pour ouvrir le S-10 de cette année.", 13f, color = grey)
        if (annees.isEmpty()) { vide(c, "🗂", "Aucune année", "Les années apparaîtront avec les rapports."); return@screen }
        fun totaux(a: Int): Triple<Double, Int, Int> {
            var h = 0.0; var co = 0; var part = 0
            for (m in serviceMonths(a)) for (p in book.membres) { val r = book.rapport(p.str("id"), m) ?: continue; h += r.optDouble("heures", 0.0); co += r.optInt("cours_bibliques"); if (book.participe(p.str("id"), m)) part++ }
            return Triple(h, co, part)
        }
        for ((i, a) in annees.withIndex()) {
            val t = book.s10(a); val (h, co, part) = totaux(a)
            val k = card(c, 10)
            text(k, "Année de service " + anneeLabel(a), 16f, true)
            text(k, "Actifs ${t.actifs} · Inactifs ${t.inactifs} · Redevenus ${t.redevenus}", 13.5f, top = 6)
            text(k, "Assistance moyenne : semaine ${t.moyenneSemaine ?: "—"} · week-end ${t.moyenneWeekend ?: "—"}", 13.5f, top = 2)
            text(k, "Heures ${fmtNum(h)} · Cours $co · Mois de participation $part", 13.5f, top = 2)
            val prec = annees.getOrNull(i + 1)
            if (prec != null) {
                val tp = book.s10(prec); val d = t.actifs - tp.actifs
                text(k, "Par rapport à ${anneeLabel(prec)} : actifs " + (if (d > 0) "+$d" else "$d") +
                    (if (t.moyenneWeekend != null && tp.moyenneWeekend != null) " · week-end " + (t.moyenneWeekend - tp.moyenneWeekend).let { if (it > 0) "+$it" else "$it" } else ""), 12.5f, color = if (d >= 0) Ui.G else Ui.RED, top = 6)
            }
            k.setOnClickListener { anneeS10 = a; s10Screen() }
        }
    }
}

// ================================================================== contrôle des données

internal class Probleme(val titre: String, val detail: String, val go: () -> Unit)

internal fun MainActivity.problemes(): List<Probleme> {
    val out = ArrayList<Probleme>()
    val ref = currentMonthIso()
    val today = Calendar.getInstance().let { String.format("%04d-%02d-%02d", it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    val membres = db.all("proclamateurs").filter { it.str("statut") == "membre" }
    for (p in membres) {
        val n = nomComplet(p); val go = { ficheScreen(p.str("id")) }
        if (p.str("sexe").isBlank()) out.add(Probleme(n, "Sexe non renseigné", go))
        if (p.str("groupe_id").isBlank()) out.add(Probleme(n, "Aucun groupe de prédication", go))
        val nai = p.str("date_naissance"); val bap = p.str("date_bapteme")
        if (nai.length == 10 && nai > today) out.add(Probleme(n, "Date de naissance dans le futur", go))
        if (bap.length == 10 && bap > today) out.add(Probleme(n, "Date de baptême dans le futur", go))
        if (nai.length == 10 && bap.length == 10) {
            if (bap < nai) out.add(Probleme(n, "Baptisé(e) avant sa naissance", go))
            else if (bap.substring(0, 4).toInt() - nai.substring(0, 4).toInt() < 6) out.add(Probleme(n, "Baptisé(e) avant 6 ans : à vérifier", go))
        }
        if (p.str("sexe") == "F" && p.str("privilege").isNotBlank()) out.add(Probleme(n, "Une femme ne peut pas être ancien ou assistant", go))
    }
    val ids = membres.map { it.str("id") }.toSet()
    for (r in db.all("rapports")) {
        val p = db.get("proclamateurs", r.str("proclamateur_id")) ?: continue
        val n = nomComplet(p) + " · " + Labels.moisLong(r.str("mois")); val go = { rapportEdit(p.str("id"), r.str("mois"), { controleScreen() }) }
        val h = r.optDouble("heures", 0.0)
        if (h > 300) out.add(Probleme(n, "${fmtNum(h)} heures : valeur très élevée", go))
        if (!r.optBoolean("a_participe", true) && h > 0) out.add(Probleme(n, "Des heures sont saisies mais « n'a pas participé »", go))
        if (r.str("mois") == addMonths(ref, -1) || r.str("mois") == ref) {
            val pionnier = serviceDuMois(p, r.str("mois")) != "aucun" || r.optBoolean("pionnier_auxiliaire")
            if (pionnier && r.optBoolean("a_participe", true) && h <= 0) out.add(Probleme(n, "Pionnier sans heures", go))
        }
        if (p.str("statut") != "membre" && r.str("mois") >= ref) out.add(Probleme(n, "Rapport pour un proclamateur déplacé ou décédé", go))
    }
    val prec = moisCourant
    for ((type, lib) in listOf("semaine" to "de semaine", "weekend" to "de week-end"))
        if (db.all("presences").none { it.str("date_reunion").startsWith(prec.substring(0, 7)) && it.str("type") == type })
            out.add(Probleme("Assistance ${Labels.moisLong(prec)}", "Aucune réunion $lib enregistrée", { reunionsScreen() }))
    if (s.aVille.isBlank() || s.aNumero.isBlank() || s.terrTotal < 0) out.add(Probleme("Informations de l'assemblée", "Ville, numéro ou territoires manquants (utilisés dans le S-10)", { reglagesScreen() }))
    val sansRapport = membres.count { Book(db).let { b -> !b.aRapport(it.str("id"), prec) } }
    if (sansRapport > 0) out.add(Probleme("Rapports de ${Labels.moisLong(prec)}", "$sansRapport proclamateur(s) sans rapport saisi", { rapportsScreen() }))
    val liste = db.all("proclamateurs")
    var doublons = 0
    for (i in liste.indices) for (j in i + 1 until liste.size) {
        val a = sansAccent(nomComplet(liste[i])).split(" ").toSet(); val b = sansAccent(nomComplet(liste[j])).split(" ").toSet()
        if (minOf(a.size, b.size) >= 2 && (a.containsAll(b) || b.containsAll(a))) doublons++
    }
    if (doublons > 0) out.add(Probleme("Doublons", "$doublons paire(s) de fiches qui se ressemblent", { doublonsScreen() }))
    if (ids.isEmpty()) out.add(Probleme("Proclamateurs", "Aucun proclamateur enregistré", { listScreen() }))
    return out
}

internal fun MainActivity.controleScreen() {
    tab = 3
    screen("Contrôle des données", { documentsScreen() }, refresh = { if (titleView.text == "Contrôle des données") controleScreen() }) { c ->
        val pb = problemes()
        if (pb.isEmpty()) { vide(c, "✓", "Tout est en ordre", "Aucune anomalie trouvée."); return@screen }
        text(c, "${pb.size} point(s) à vérifier avant d'envoyer les rapports. Touchez une ligne pour corriger.", 13f, color = grey)
        for (p in pb) {
            val k = card(c, 6)
            text(k, p.titre, 14.5f, true)
            text(k, "⚠ " + p.detail, 12.5f, color = Ui.AMBER_T, top = 2)
            k.setOnClickListener { p.go() }
        }
    }
}

/** Contrôle automatique avant l'export d'un formulaire. */
internal fun MainActivity.avantExport(run: () -> Unit) {
    val n = problemes().count { !it.detail.contains("sans rapport saisi") && !it.titre.startsWith("Doublons") }
    if (n == 0) { run(); return }
    AlertDialog.Builder(this).setTitle("$n point(s) à vérifier")
        .setMessage("Des anomalies ont été trouvées dans les données (champs manquants, dates, heures…). Voulez-vous les voir avant d'exporter ?")
        .setPositiveButton("Voir") { _, _ -> controleScreen() }
        .setNeutralButton("Exporter quand même") { _, _ -> run() }
        .setNegativeButton("Annuler", null).show()
}

// ================================================================== S-4 (rapport de prédication) et partage

internal fun MainActivity.dessinerS4(b: PdfBuilder, p: JSONObject, mois: String) {
    val book = Book(db)
    val r = book.rapport(p.str("id"), mois)
    b.footer = "Assemblée ${s.assembleeNom}"
    b.header("S-4", "RAPPORT DE PRÉDICATION", "Rapport de service du proclamateur")
    b.fields(listOf("Nom" to nomComplet(p), "Mois" to Labels.moisLong(mois)))
    b.checks(listOf("A participé à une forme quelconque du ministère pendant ce mois" to (r != null && book.participe(p.str("id"), mois))))
    b.fields(listOf("Cours bibliques dirigés" to (r?.optInt("cours_bibliques")?.takeIf { it > 0 }?.toString() ?: "")))
    b.checks(listOf("Pionnier auxiliaire (cocher si c'est le cas)" to (r?.optBoolean("pionnier_auxiliaire") == true)))
    b.fields(listOf("Heures (pionniers)" to (r?.optDouble("heures", 0.0)?.takeIf { it > 0 }?.let { fmtNum(it) } ?: ""),
        "Observations" to (r?.str("remarques") ?: "")))
}

internal fun MainActivity.exportS4(p: JSONObject, mois: String) {
    val b = PdfBuilder(); dessinerS4(b, p, mois)
    sharePdf(b, "S-4 ${nomComplet(p)} ${Labels.moisLong(mois)}")
}

internal fun MainActivity.exportS4Tous(mois: String) {
    val book = Book(db)
    val gens = book.membres.filter { book.aRapport(it.str("id"), mois) }.sortedBy { cleTri(it) }
    if (gens.isEmpty()) { toast("Aucun rapport saisi pour ce mois."); return }
    val b = PdfBuilder()
    for ((i, p) in gens.withIndex()) { if (i > 0) b.pageBreak(); dessinerS4(b, p, mois) }
    sharePdf(b, "S-4 tous les rapports ${Labels.moisLong(mois)}")
}

internal fun MainActivity.partagerFichierPdf(f: File, nom: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
    fun base() = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, nom)
        .putExtra(Intent.EXTRA_TEXT, nom).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    AlertDialog.Builder(this).setTitle(nom).setItems(arrayOf("Envoyer par WhatsApp", "Envoyer par e-mail", "Autre application…", "Ouvrir le PDF")) { _, w ->
        try {
            when (w) {
                0 -> startActivity(base().setPackage("com.whatsapp"))
                1 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, nom).putExtra(Intent.EXTRA_TEXT, "Veuillez trouver ci-joint : $nom.").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Envoyer par e-mail"))
                2 -> startActivity(Intent.createChooser(base(), "Partager le PDF"))
                else -> startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        } catch (e: Exception) { toast(if (w == 0) "WhatsApp n'est pas installé." else "Aucune application disponible.") }
    }.setNegativeButton("Fermer", null).show()
}
