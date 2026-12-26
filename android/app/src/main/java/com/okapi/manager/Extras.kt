package com.okapi.manager

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.util.Calendar

internal fun MainActivity.haptic(v: View? = null) {
    if (!getSharedPreferences("ui", 0).getBoolean("haptic", true)) return
    (v ?: window.decorView).performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
}

internal fun MainActivity.ok(msg: String = "✓ Enregistré") {
    haptic()
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------- photos

object Photos {
    private val cache = HashMap<String, android.graphics.Bitmap?>()
    fun bitmap(p: JSONObject): android.graphics.Bitmap? {
        val s = p.optString("photo", "")
        if (s.isBlank() || p.isNull("photo")) return null
        val key = p.optString("id") + s.length
        return cache.getOrPut(key) {
            try { val b = android.util.Base64.decode(s, android.util.Base64.DEFAULT); android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) } catch (_: Exception) { null }
        }
    }
    fun round(ctx: android.content.Context, b: android.graphics.Bitmap): android.graphics.drawable.Drawable =
        androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(ctx.resources, b).apply { isCircular = true }
    fun encode(ctx: android.content.Context, uri: Uri): String? = try {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (o.outWidth / (sample * 2) >= 320 && o.outHeight / (sample * 2) >= 320) sample *= 2
        val o2 = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val src = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o2) }
        if (src == null) null else {
            val side = minOf(src.width, src.height)
            val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val out = android.graphics.Bitmap.createScaledBitmap(sq, 160, 160, true)
            val bo = java.io.ByteArrayOutputStream()
            out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 72, bo)
            android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP)
        }
    } catch (_: Exception) { null }
}

internal fun MainActivity.choisirPhoto(done: (String?) -> Unit) {
    photoCallback = { uri -> done(if (uri == null) null else Photos.encode(this, uri)) }
    try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 71) } catch (_: Exception) { toast("Aucune application de photos.") }
}

internal fun MainActivity.blocPhoto(c: LinearLayout, o: JSONObject): Saisie {
    val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
    val av = TextView(this).apply { gravity = Gravity.CENTER; textSize = 22f; setTextColor(Color.WHITE) }
    fun draw() {
        val b = Photos.bitmap(o)
        if (b != null) { av.text = ""; av.background = Photos.round(this, b) }
        else { av.text = (o.optString("nom").take(1) + o.optString("prenom").take(1)).uppercase().ifBlank { "+" }; av.background = bg(Ui.G, 40) }
    }
    draw()
    row.addView(av, LinearLayout.LayoutParams(dp(72), dp(72)))
    val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL; col.setPadding(dp(14), 0, 0, 0)
    val ajout = TextView(this).apply { text = if (Photos.bitmap(o) == null) "Ajouter une photo" else "Changer la photo"; textSize = 14f; setTextColor(Ui.G); setTypeface(null, Typeface.BOLD); setPadding(0, dp(6), 0, dp(6)) }
    ajout.setOnClickListener {
        choisirPhoto { b64 ->
            if (b64 != null) { o.put("photo", b64); draw(); ajout.text = "Changer la photo"; toast("Photo choisie : touchez Enregistrer."); brouillons.capturer() }
        }
    }
    col.addView(ajout)
    val retire = TextView(this).apply { text = "Retirer la photo"; textSize = 13f; setTextColor(Ui.GREY); setPadding(0, dp(4), 0, dp(4)) }
    retire.setOnClickListener { o.put("photo", JSONObject.NULL); draw(); ajout.text = "Ajouter une photo"; brouillons.capturer() }
    col.addView(retire)
    row.addView(col)
    c.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
    return Saisie("photo", { o.str("photo") }) { v ->
        o.put("photo", if (v.isEmpty()) JSONObject.NULL else v); draw()
        ajout.text = if (v.isEmpty()) "Ajouter une photo" else "Changer la photo"
    }
}

/** Message d'état vide, centré, avec un grand symbole. */
internal fun MainActivity.vide(p: LinearLayout, glyph: String, titre: String, sous: String = "") {
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL; col.gravity = Gravity.CENTER_HORIZONTAL
    col.setPadding(dp(16), dp(36), dp(16), dp(20))
    col.addView(TextView(this).apply {
        text = glyph; textSize = 30f; gravity = Gravity.CENTER; setTextColor(Ui.G); background = bg(Ui.GL, 40)
    }, LinearLayout.LayoutParams(dp(80), dp(80)))
    col.addView(TextView(this).apply { text = titre; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Ui.INK); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
    if (sous.isNotBlank()) col.addView(TextView(this).apply { text = sous; textSize = 13f; gravity = Gravity.CENTER; setTextColor(Ui.GREY) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    p.addView(col, LinearLayout.LayoutParams(-1, -2))
}

// ---------------------------------------------------------------- contacts

internal fun numero(t: String): String = t.substringBefore("/").filter { it.isDigit() || it == '+' }

internal fun MainActivity.boutonsContact(p: LinearLayout, tel: android.widget.EditText) {
    val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
    fun b(label: String, go: (String) -> Intent) {
        val bt = button(row, label, false, 0) {
            val n = numero(tel.text.toString())
            if (n.isEmpty()) { toast("Aucun numéro de téléphone."); return@button }
            try { startActivity(go(n)) } catch (e: Exception) { toast("Application introuvable.") }
        }
        (bt.layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = 1f; leftMargin = dp(4); rightMargin = dp(4) }
        bt.textSize = 13f
    }
    b("Appeler") { Intent(Intent.ACTION_DIAL, Uri.parse("tel:$it")) }
    b("SMS") { Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$it")) }
    b("WhatsApp") {
        val w = if (it.startsWith("+")) it.drop(1) else if (it.startsWith("0")) "243" + it.drop(1) else it
        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$w"))
    }
    p.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
}

internal fun MainActivity.partagerRappel(sans: List<JSONObject>) {
    val mois = Labels.moisLong(moisCourant).lowercase()
    val msg = "Bonjour, nous rassemblons les rapports de prédication de $mois. Merci de me répondre avec ce modèle :\n\n" +
        "Participé à la prédication : oui / non\nHeures (si pionnier) : \nCours bibliques : \nPionnier auxiliaire : oui / non\n\n" +
        "— Secrétaire, assemblée ${s.assembleeNom}"
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg), "Envoyer le modèle (${sans.size} personne(s))"))
}

// ---------------------------------------------------------------- anniversaires

internal fun MainActivity.carteAnniversaires(c: LinearLayout) {
    val now = Calendar.getInstance()
    val mm = String.format("%02d", now.get(Calendar.MONTH) + 1)
    val an = now.get(Calendar.YEAR)
    val items = ArrayList<Pair<Int, String>>()
    for (p in db.all("proclamateurs")) {
        if (p.str("statut") != "membre" || p.str("notes").contains("approximatives")) continue
        val n = p.str("date_naissance"); val b = p.str("date_bapteme")
        if (n.length == 10 && n.substring(5, 7) == mm) items.add(n.substring(8, 10).toInt() to "🎂 ${nomComplet(p)} — ${n.substring(8, 10)}/$mm (${an - n.substring(0, 4).toInt()} ans)")
        if (b.length == 10 && b.substring(5, 7) == mm && an > b.substring(0, 4).toInt())
            items.add(b.substring(8, 10).toInt() to "💧 ${nomComplet(p)} — baptême le ${b.substring(8, 10)}/$mm (${an - b.substring(0, 4).toInt()} ans)")
    }
    if (items.isEmpty()) return
    val k = card(c, 14)
    text(k, "Ce mois-ci : anniversaires", 15f, true)
    for ((_, t) in items.sortedBy { it.first }) text(k, t, 14f, top = 6)
}

// ---------------------------------------------------------------- à surveiller

internal fun MainActivity.carteAlertes(c: LinearLayout, book: Book, m: String) {
    val alertes = ArrayList<Pair<JSONObject, String>>()
    for (p in book.membresDu(m)) {
        val pid = p.str("id")
        var n = 0
        for (i in 0..5) { if (book.participe(pid, addMonths(m, -i))) break; n++ }
        if (n in 4..5) alertes.add(p to "$n mois sans activité : proche de l'inactivité")
        val r = book.rapport(pid, m)
        if (serviceDuMois(p, m) == "pionnier_permanent" && r != null && r.optDouble("heures", 0.0) <= 0.0)
            alertes.add(p to "Pionnier permanent sans heures ce mois-ci")
    }
    if (alertes.isEmpty()) return
    val k = card(c, 10)
    text(k, "À surveiller (${alertes.size})", 15f, true)
    for ((p, t) in alertes) {
        val v = text(k, "⚠ ${nomComplet(p)}", 14f, top = 8)
        v.setOnClickListener { ficheScreen(p.str("id")) }
        text(k, t, 12f, color = Ui.GREY, top = 0).setPadding(dp(20), 0, 0, 0)
    }
}

// ---------------------------------------------------------------- export Excel (CSV)

private fun csv(v: String) = "\"" + v.replace("\"", "\"\"") + "\""

internal fun MainActivity.exporterExcel() {
    try {
        val dir = File(getExternalFilesDir(null), "pdf"); dir.mkdirs()
        val book = Book(db)
        val pr = db.all("proclamateurs").sortedBy { cleTri(it) }
        val f1 = File(dir, "Proclamateurs.csv")
        val sb = StringBuilder("﻿")
        sb.append("Prénom;Nom;Postnom;Sexe;Groupe;Ancien/Assistant;Service;Baptisé;Naissance;Baptême;Téléphone;Adresse;Situation;Notes\n")
        for (p in pr) sb.append(listOf(p.str("prenom"), p.str("nom"), p.str("postnom"), Labels.sexes[p.str("sexe")] ?: "", groupName(p.str("groupe_id")),
            Labels.privileges[p.str("privilege")] ?: "", if (p.str("service") == "aucun") "" else Labels.services[p.str("service")] ?: "",
            if (p.str("date_bapteme").isBlank()) "Non" else "Oui", jjmmaaaa(p.str("date_naissance")), jjmmaaaa(p.str("date_bapteme")), p.str("telephone"), p.str("adresse"),
            Labels.statuts[p.str("statut")] ?: "", p.str("notes")).joinToString(";") { csv(it) }).append("\n")
        f1.writeText(sb.toString())
        val f2 = File(dir, "Rapports.csv")
        val sr = StringBuilder("﻿")
        sr.append("Mois;Proclamateur;A participé;Cours bibliques;Pionnier auxiliaire;Heures;Observations\n")
        for (r in db.all("rapports").sortedBy { it.str("mois") }) {
            val p = db.get("proclamateurs", r.str("proclamateur_id")) ?: continue
            sr.append(listOf(Labels.moisLong(r.str("mois")), nomComplet(p), if (book.participe(r.str("proclamateur_id"), r.str("mois"))) "Oui" else "Non",
                r.optInt("cours_bibliques").toString(), if (r.optBoolean("pionnier_auxiliaire")) "Oui" else "", fmtNum(r.optDouble("heures", 0.0)), r.str("remarques"))
                .joinToString(";") { csv(it) }).append("\n")
        }
        f2.writeText(sr.toString())
        val uris = arrayListOf(FileProvider.getUriForFile(this, "$packageName.fileprovider", f1), FileProvider.getUriForFile(this, "$packageName.fileprovider", f2))
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/csv").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Sauvegarde (ouvrable dans Excel)"))
    } catch (e: Exception) { toast("Export impossible : ${e.message}") }
}

// ---------------------------------------------------------------- doublons

private fun jetons(p: JSONObject): Set<String> =
    java.text.Normalizer.normalize((p.str("nom") + " " + p.str("postnom") + " " + p.str("prenom")).lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").split(Regex("[^a-z0-9]+")).filter { it.length > 1 }.toSet()

internal fun MainActivity.doublonsScreen() {
    tab = 4
    screen("Doublons possibles", { reglagesScreen() }, refresh = { if (titleView.text == "Doublons possibles") doublonsScreen() }) { c ->
        val liste = db.all("proclamateurs")
        val paires = ArrayList<Pair<JSONObject, JSONObject>>()
        for (i in liste.indices) for (j in i + 1 until liste.size) {
            val a = jetons(liste[i]); val b = jetons(liste[j])
            if (minOf(a.size, b.size) >= 2 && (a.containsAll(b) || b.containsAll(a))) paires.add(liste[i] to liste[j])
        }
        text(c, "Deux fiches qui se ressemblent beaucoup. Vérifiez avant de fusionner : la fusion est définitive.", 13f, color = grey)
        if (paires.isEmpty()) vide(c, "✓", "Aucun doublon trouvé", "Toutes les fiches semblent différentes.")
        for ((a, b) in paires) {
            val k = card(c, 10)
            text(k, nomComplet(a), 15f, true)
            text(k, listOf(a.str("telephone"), a.str("adresse")).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }, 12f, color = grey)
            text(k, "et", 12f, color = grey, top = 6)
            text(k, nomComplet(b), 15f, true, top = 2)
            text(k, listOf(b.str("telephone"), b.str("adresse")).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }, 12f, color = grey)
            if (s.canWrite()) {
                button(k, "Fusionner dans « ${nomComplet(a)} »", false, 10) { confirm("Garder ${nomComplet(a)} et supprimer ${nomComplet(b)} ? Les rapports de la seconde fiche sont repris.", "Fusionner") { fusionner(a, b) } }
                button(k, "Fusionner dans « ${nomComplet(b)} »", false, 6) { confirm("Garder ${nomComplet(b)} et supprimer ${nomComplet(a)} ? Les rapports de la seconde fiche sont repris.", "Fusionner") { fusionner(b, a) } }
            }
        }
    }
}

private fun MainActivity.fusionner(garde: JSONObject, perdu: JSONObject) {
    for (k in listOf("postnom", "prenom", "sexe", "date_naissance", "date_bapteme", "telephone", "email", "adresse", "contact_urgence", "groupe_id", "privilege"))
        if (garde.str(k).isBlank() && perdu.str(k).isNotBlank()) garde.put(k, perdu.str(k))
    if (garde.str("service") == "aucun" && perdu.str("service") != "aucun") garde.put("service", perdu.str("service"))
    val notes = listOf(garde.str("notes"), perdu.str("notes")).filter { it.isNotBlank() }.joinToString(" ")
    garde.put("notes", if (notes.isBlank()) JSONObject.NULL else notes)
    db.save("proclamateurs", garde, true)
    for (r in db.all("rapports").filter { it.str("proclamateur_id") == perdu.str("id") }) {
        val nid = rapportId(garde.str("id"), r.str("mois"))
        if (db.get("rapports", nid)?.isNull("deleted_at") != true) {
            val n = JSONObject(r.toString()); n.put("id", nid); n.put("proclamateur_id", garde.str("id")); db.save("rapports", n, true)
        }
        r.put("deleted_at", nowIso()); db.save("rapports", r, true)
    }
    perdu.put("deleted_at", nowIso()); db.save("proclamateurs", perdu, true)
    syncSoon(); ok("✓ Fiches fusionnées"); doublonsScreen()
}

// ---------------------------------------------------------------- nouveautés

internal fun MainActivity.dialogueNouveautes(list: List<Pair<Int, List<String>>>, all: Boolean, max: Int) {
    val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(dp(22), dp(8), dp(22), dp(4))
    for ((n, items) in list.sortedByDescending { it.first }) {
        box.addView(TextView(this).apply { text = "Version $n"; textSize = 14f; setTextColor(Ui.G); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        for (i in items) box.addView(TextView(this).apply { text = "✓  $i"; textSize = 14f; setTextColor(Ui.INK) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
    }
    val b = AlertDialog.Builder(this).setTitle("Nouveautés").setView(ScrollView(this).apply { addView(box) })
        .setPositiveButton("Super !") { _, _ -> s.seenNotes = max }
    if (!all && list.size > 1) b.setNeutralButton("Tout ignorer") { _, _ -> s.seenNotes = max }
    b.setOnCancelListener { s.seenNotes = max }
    b.show()
}

// ---------------------------------------------------------------- nouveaux proclamateurs

private var nouveauxPeriode = 12

/** Liste à part : proclamateurs commencés récemment, avec leur premier rapport. */
internal fun MainActivity.nouveauxScreen() {
    tab = 1
    screen("Nouveaux proclamateurs", { listScreen() }, refresh = { if (titleView.text == "Nouveaux proclamateurs") nouveauxScreen() }) { c ->
        val periodes = listOf(3 to "3 derniers mois", 6 to "6 derniers mois", 12 to "12 derniers mois", 0 to "Depuis toujours")
        val sp = spinner(c, "Période", periodes.map { it.second }, periodes.indexOfFirst { it.first == nouveauxPeriode }.coerceAtLeast(0))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))

        fun render() {
            box.removeAllViews()
            val now = currentMonthIso()
            val limite = if (nouveauxPeriode == 0) "" else addMonths(now, -(nouveauxPeriode - 1))
            val rapports = db.all("rapports").filter { it.isNull("deleted_at") }.groupBy { it.str("proclamateur_id") }
            val rows = db.all("proclamateurs")
                .filter { it.str("statut") == "membre" }
                .mapNotNull { o ->
                    val d = o.str("mois_debut").takeIf { it.length >= 7 }
                    d?.let { o to (it.substring(0, 7) + "-01") }
                }
                .filter { (_, d) -> d <= now && (limite.isEmpty() || d >= limite) }
                .sortedWith(compareByDescending<Pair<JSONObject, String>> { it.second }.thenBy { cleTri(it.first) })
            text(box, "${rows.size} nouveau(x) proclamateur(s)", 12f, color = grey, top = 10)
            if (rows.isEmpty()) vide(box, "🌱", "Aucun nouveau proclamateur", "Les proclamateurs ajoutés pendant cette période apparaîtront ici, avec leur premier rapport.")
            for ((p, debut) in rows) {
                val premier = rapports[p.str("id")].orEmpty().minByOrNull { it.str("mois") }
                val sub = "Début : " + Labels.moisLong(debut)
                val trailing = if (premier == null) Triple("Pas de rapport", Ui.AMBER_L, Ui.AMBER_T) else Triple("Rapport reçu", Ui.GL, Ui.G)
                personRow(box, p, sub, emptyList(), trailing, 8) { ficheScreen(p.str("id")) }
                val k = card(box, 2)
                if (premier == null) {
                    text(k, "Premier rapport : pas encore reçu.", 13f, color = grey)
                } else {
                    text(k, "Premier rapport : " + Labels.moisLong(premier.str("mois")), 13f, true, green)
                    val parts = ArrayList<String>()
                    parts.add(if (premier.optBoolean("a_participe", true) || premier.optDouble("heures", 0.0) > 0) "A participé" else "N'a pas participé")
                    if (premier.optInt("cours_bibliques") > 0) parts.add("${premier.optInt("cours_bibliques")} cours biblique(s)")
                    if (premier.optBoolean("pionnier_auxiliaire")) parts.add("Pionnier auxiliaire")
                    if (premier.optDouble("heures", 0.0) > 0) parts.add("${fmtNum(premier.optDouble("heures"))} h")
                    text(k, parts.joinToString(" · "), 14f, top = 4)
                    premier.str("remarques").takeIf { it.isNotBlank() }?.let { text(k, "Observations : $it", 12.5f, color = grey, top = 4) }
                }
            }
        }
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { nouveauxPeriode = periodes[pos].first; render() }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        render()
    }
}
