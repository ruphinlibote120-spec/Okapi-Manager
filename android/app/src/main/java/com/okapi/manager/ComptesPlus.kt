package com.okapi.manager

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject

// Pièces jointes, passation de la caisse et documents à signer.

/** Photo réduite (1600 px au plus), remise à l'endroit, en JPEG. */
private fun MainActivity.encoderDocument(uri: Uri): String? = try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var pas = 1
    while (maxOf(o.outWidth, o.outHeight) / (pas * 2) >= 1600) pas *= 2
    val src = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = pas }) }
    val angle = try {
        contentResolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
        } ?: 0f
    } catch (_: Exception) { 0f }
    if (src == null) null else {
        val k = minOf(1f, 1600f / maxOf(src.width, src.height))
        val b = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postScale(k, k); postRotate(angle) }, true)
        val out = java.io.ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, 70, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
} catch (_: Exception) { null }

private fun MainActivity.enregistrerPiece(o: JSONObject) {
    db.save("comptes_pieces", o, true)
    syncSoon()
}

/** Liste des photos d'un mois (ou d'une opération) avec ajout. */
internal fun MainActivity.blocPieces(c: LinearLayout, mois: String, operationId: String, refaire: () -> Unit) {
    val clos = db.get("comptes", reunionId(s.assembleeId, mois, "mois"))?.optJSONObject("donnees")?.optString("clos") == "true"
    val k = card(c, 12)
    text(k, if (operationId.isBlank()) "Pièces jointes du mois" else "Justificatif en photo", 16f, true)
    val pieces = db.all("comptes_pieces").filter {
        val d = it.getJSONObject("donnees")
        if (operationId.isBlank()) d.optString("mois") == mois else d.optString("operation") == operationId
    }.sortedBy { it.getJSONObject("donnees").optString("ajoute_le") }
    for (p in pieces) {
        val d = p.getJSONObject("donnees")
        val ligne = text(k, "📎 " + d.optString("legende").ifBlank { "Photo" } + " · " + jjmmaaaa(d.optString("ajoute_le")), 14f, color = Ui.G, top = 8)
        ligne.setOnClickListener {
            val bytes = Base64.decode(d.optString("image"), Base64.DEFAULT)
            val img = ImageView(this).apply { setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)); adjustViewBounds = true }
            val dlg = AlertDialog.Builder(this).setView(ScrollView(this).apply { addView(img) }).setPositiveButton("Fermer", null)
            if (!clos) dlg.setNegativeButton("Retirer") { _, _ ->
                confirm("Retirer cette pièce ?", "Retirer") { p.put("deleted_at", nowIso()); enregistrerPiece(p); refaire() }
            }
            dlg.show()
        }
    }
    val legende = field(k, "Description (ex. accusé de réception, facture)")
    button(k, "Joindre une photo", false, 8) {
        val texte = legende.text.toString().trim()
        photoCallback = { uri ->
            if (uri != null) {
                val image = encoderDocument(uri)
                if (image == null) toast("Impossible de lire cette photo.")
                else {
                    val d = JSONObject().put("mois", mois).put("operation", operationId).put("legende", texte)
                        .put("ajoute_le", java.time.LocalDate.now().toString()).put("image", image)
                    legende.setText("")
                    enregistrerPiece(JSONObject().put("id", newId()).put("assemblee_id", s.assembleeId).put("date_ref", "$mois-01")
                        .put("donnees", d).put("deleted_at", JSONObject.NULL))
                    ok("✓ Photo jointe"); refaire()
                }
            }
        }
        try { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 71) } catch (_: Exception) { toast("Aucune application de photos.") }
    }
}

private fun MainActivity.nomFrere(id: String) = if (id.isBlank()) "……………………" else db.get("proclamateurs", id)?.let { nomComplet(it) } ?: "……………………"

internal fun MainActivity.exporterSoldeMaximal(montant: Long) {
    val b = PdfBuilder()
    b.header("", "Solde maximal approuvé", s.assembleeNom)
    b.line("Solde maximal du compte principal", ecrireMontant(montant) + " FC")
    b.line("Date d'approbation par le collège des anciens", "")
    b.text("Montant choisi entre deux et trois fois la dépense mensuelle moyenne prévue. À revoir au moins une fois par an et à classer dans le dossier des approbations permanentes.")
    b.signatures("Coordinateur du collège des anciens", "Secrétaire")
    b.signatures("Responsable de la prédication", "")
    sharePdf(b, "Solde maximal")
}

internal fun MainActivity.exporterAccord(detenteur: String, suppleant: String) {
    val b = PdfBuilder()
    b.header("", "Accord sur la garde de la caisse", s.assembleeNom)
    b.line("Détenteur de la caisse", nomFrere(detenteur))
    b.line("Suppléant", nomFrere(suppleant))
    b.space()
    b.text("Les deux frères soussignés acceptent les engagements suivants :")
    b.text("1. Protéger la caisse et garder secret l'endroit où elle se trouve.")
    b.text("2. N'utiliser l'argent que pour des achats autorisés.")
    b.text("3. Ne jamais s'en servir pour des besoins personnels, même pour peu de temps.")
    b.text("4. Rendre la totalité du montant si le collège des anciens le demande.")
    b.signatures("Détenteur de la caisse", "Suppléant")
    b.text("Original : dossier d'archives. Une copie pour chacun des deux frères.")
    sharePdf(b, "Accord caisse")
}

private fun MainActivity.pdfPassation(p: JSONObject) {
    val b = PdfBuilder()
    for (exemplaire in 1..2) {
        if (exemplaire == 2) b.pageBreak()
        b.header("S-24", "Passation de la caisse", "${s.assembleeNom} · ${jjmmaaaa(p.optString("date"))} · exemplaire $exemplaire sur 2")
        b.line("Remise par", p.optString("de"))
        b.line("Reçue par", p.optString("a"))
        for ((code, nom) in listOf("CDF" to "FC", "USD" to "USD")) if (p.has("especes_$code")) {
            b.line("Espèces recomptées ($nom)", ecrireMontant(p.optLong("especes_$code")))
            b.line("Solde de la caisse sur le S-26 ($nom)", ecrireMontant(p.optLong("solde_$code")))
        }
        if (p.optString("remarque").isNotBlank()) b.text("Remarque : " + p.optString("remarque"))
        b.text("Tous les justificatifs de versement et de paiement sont remis avec la caisse.")
        b.signatures("Remis par", "Reçu par")
    }
    sharePdf(b, "Passation caisse ${p.optString("date")}")
}

/** Passation de la caisse : on recompte, les deux frères signent le S-24 en deux exemplaires. */
internal fun MainActivity.passationScreen() {
    tab = 3
    screen("Passation de la caisse", { comptesScreen() }) { c ->
        if (!accesComptes()) { vide(c, "🔒", "Accès réservé", ""); return@screen }
        val jour = java.time.LocalDate.now().toString()
        val m = jour.take(7)
        val idMois = reunionId(s.assembleeId, m, "mois")
        val dm = db.get("comptes", idMois)?.optJSONObject("donnees") ?: JSONObject()
        val r = db.get("comptes", reunionId(s.assembleeId, "comptes", "reglages"))?.optJSONObject("donnees") ?: JSONObject()
        val det = r.optString("detenteur"); val sup = r.optString("suppleant")
        if (det.isBlank() || sup.isBlank()) {
            text(c, "Nommez d'abord le détenteur et son suppléant dans les réglages des comptes.", 14f, color = grey)
            return@screen
        }
        val anciennes = dm.optJSONArray("passations") ?: JSONArray()
        val sens = spinner(c, "Sens de la passation", listOf("${nomFrere(det)} → ${nomFrere(sup)} (suppléant)", "${nomFrere(sup)} → ${nomFrere(det)} (retour)"),
            if (anciennes.length() % 2 == 0) 0 else 1)
        val champs = listOf("CDF" to "FC", "USD" to "USD").map { (code, nom) ->
            val solde = soldeCaisse(code, m)
            text(c, "Caisse selon le S-26 : ${ecrireMontant(solde)} $nom", 13f, color = grey, top = 12)
            val e = field(c, "Espèces recomptées ($nom)", "", android.text.InputType.TYPE_CLASS_PHONE)
            Triple(code, e, solde)
        }
        val remarque = field(c, "Remarque (écart éventuel)")
        button(c, "Enregistrer et imprimer les 2 exemplaires", true, 12) {
            val p = JSONObject().put("date", jour)
                .put("de", nomFrere(if (sens.selectedItemPosition == 0) det else sup))
                .put("a", nomFrere(if (sens.selectedItemPosition == 0) sup else det))
                .put("remarque", remarque.text.toString().trim())
            var saisi = false
            for ((code, e, solde) in champs) {
                val t = e.text.toString().trim()
                if (t.isEmpty()) {
                    if (solde != 0L) { toast("Recomptez aussi la caisse en ${if (code == "CDF") "FC" else "USD"}."); return@button }
                    continue
                }
                val v = lireMontant(t)
                if (v == null || v < 0) { toast("Montant illisible : $t"); return@button }
                p.put("especes_$code", v).put("solde_$code", solde); saisi = true
            }
            if (!saisi) { toast("Saisissez les espèces recomptées."); return@button }
            if (dm.optString("clos") == "true") { toast("Ce mois est clôturé."); return@button }
            val n = JSONObject(dm.toString()).put("passations", JSONArray(anciennes.toString()).put(p))
            val row = db.get("comptes", idMois) ?: JSONObject().put("id", idMois)
            row.put("assemblee_id", s.assembleeId).put("type", "mois").put("date_ref", "$m-01").put("donnees", n).put("deleted_at", JSONObject.NULL)
            db.save("comptes", row, true); syncSoon()
            brouillons.enregistre(); ok(); pdfPassation(p); passationScreen()
        }
        for (i in anciennes.length() - 1 downTo 0) {
            val p = anciennes.getJSONObject(i)
            val k = card(c, 8)
            text(k, "${jjmmaaaa(p.optString("date"))} : ${p.optString("de")} → ${p.optString("a")}", 14f, true)
            text(k, "Toucher pour réimprimer", 12f, color = grey, top = 2)
            k.setOnClickListener { pdfPassation(p) }
        }
        brouillons.garder("passation", route("passation"), c, nouveau = true)
    }
}
