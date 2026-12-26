package com.okapi.manager

import android.app.AlertDialog
import android.graphics.Typeface
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

// Écrans de la comptabilité : S-24, S-26, TO-62, S-30, S-25c, historique et réglages.

private var devise = "CDF"
private val DEVISES = listOf("CDF" to "Francs (FC)", "USD" to "Dollars (USD)")
private fun symbole() = if (devise == "CDF") "FC" else "USD"

private val TYPES = linkedMapOf(
    OFFRANDE to "Offrande", PAIEMENT to "Paiement", VERSEMENT to "Versement en caisse", AVANCE to "Avance en espèces",
    FILIALE to "Envoi à la filiale", CONFIER to "Fonds confiés à la filiale", RETRAIT to "Retour de fonds confiés",
    RECETTE to "Argent reçu en caisse", REGULARISATION to "Régularisation"
)

private val NATURES = linkedMapOf(
    "salle" to "Frais de fonctionnement de la Salle du Royaume",
    "circonscription" to "Dépenses du responsable de circonscription",
    "orateur" to "Frais de déplacement d'un orateur invité",
    "renovation" to "Projet de rénovation ou de maintenance",
    "autre" to "Autre"
)

private fun libelleDepense(cle: String) = when (cle) {
    "resolution" -> "Résolution : offrandes mensuelles pour l'œuvre mondiale"
    "excedent" -> "Versement de fonds excédentaires à l'œuvre mondiale"
    "assemblee" -> "Versement pour les frais de l'assemblée"
    else -> NATURES[cle] ?: cle
}

private val CODES = listOf("W", "C", "D", "E", "F", "P", "S")

// ------------------------------------------------------------------ données

private fun MainActivity.idReglages() = reunionId(s.assembleeId, "comptes", "reglages")
private fun MainActivity.idMois(mois: String) = reunionId(s.assembleeId, mois, "mois")

private fun MainActivity.reglagesComptes(): JSONObject =
    db.get("comptes", idReglages())?.optJSONObject("donnees") ?: JSONObject()

private fun MainActivity.donneesMois(mois: String): JSONObject =
    db.get("comptes", idMois(mois))?.optJSONObject("donnees") ?: JSONObject()

private fun MainActivity.moisClos(mois: String) = donneesMois(mois).optString("clos") == "true"

private fun MainActivity.enregistrerCompte(id: String, type: String, date: String, d: JSONObject, supprime: Boolean = false) {
    val o = db.get("comptes", id) ?: JSONObject().put("id", id)
    o.put("assemblee_id", s.assembleeId).put("type", type).put("date_ref", date).put("donnees", d)
    o.put("deleted_at", if (supprime) nowIso() else JSONObject.NULL)
    db.save("comptes", o, true)
    syncSoon()
}

private fun versOp(o: JSONObject): Op {
    val d = o.getJSONObject("donnees")
    val a = d.optJSONArray("lignes") ?: JSONArray()
    val lignes = (0 until a.length()).map {
        val l = a.getJSONObject(it)
        Ligne(l.optString("code"), l.optString("libelle"), l.optLong("montant"), l.optString("nature"))
    }
    return Op(o.optString("date_ref").take(10), d.optString("type"), lignes, o.optString("id"), d.optString("reference"), d.optBoolean("soldee"))
}

private fun MainActivity.operations(dev: String = devise): List<Op> =
    db.all("comptes").filter { it.optString("type") == "operation" && it.getJSONObject("donnees").optString("devise") == dev }
        .map { versOp(it) }.sortedWith(compareBy({ it.date }, { ordre(it.type) }))

private fun ordre(type: String) = listOf(OFFRANDE, RECETTE, RETRAIT, VERSEMENT, PAIEMENT, AVANCE, REGULARISATION, FILIALE, CONFIER).indexOf(type)

/** Mois (AAAA-MM) à partir duquel l'application tient les comptes. */
private fun MainActivity.moisDepart(): String = reglagesComptes().optJSONObject("depart")?.optString("mois") ?: ""

private fun MainActivity.depart(dev: String = devise): Soldes {
    val d = reglagesComptes().optJSONObject("depart")?.optJSONObject(dev) ?: return Soldes(0, 0, 0)
    return Soldes(0, d.optLong("caisse"), d.optLong("confies"))
}

private fun MainActivity.resolutionDe(mois: String): Long {
    // 20 000 FC tant qu'aucun autre montant n'est fixé.
    val r = reglagesComptes().optJSONObject("resolutions") ?: return 2000000L
    val cle = r.keys().asSequence().filter { it <= mois }.maxOrNull() ?: return 2000000L
    return r.optLong(cle)
}

private fun MainActivity.nomDe(id: String): String =
    if (id.isBlank()) "" else db.get("proclamateurs", id)?.let { nomComplet(it) } ?: ""

internal fun MainActivity.accesComptes(): Boolean {
    if (s.canWrite()) return true
    val moi = s.proclamateurId
    val r = reglagesComptes()
    return moi.isNotBlank() && listOf("prepose", "detenteur", "suppleant").any { r.optString(it) == moi }
}

private fun moisIso(m: String) = m.take(7)
private fun nomMois(m: String) = Labels.moisLong(m.take(7) + "-01")
private fun aujourdhui(): String = java.time.LocalDate.now().toString()

// ------------------------------------------------------------------ aides d'interface

private fun apres(f: () -> Unit) = object : android.text.TextWatcher {
    override fun afterTextChanged(x: android.text.Editable?) = f()
    override fun beforeTextChanged(x: CharSequence?, a: Int, b: Int, d: Int) {}
    override fun onTextChanged(x: CharSequence?, a: Int, b: Int, d: Int) {}
}

/** Dépenses courantes (FC) des mois terminés, du plus ancien au plus récent (12 au plus). */
private fun MainActivity.depensesMensuelles(): List<Long> {
    val debut = moisDepart()
    if (debut.isBlank()) return emptyList()
    val ops = operations("CDF")
    var m = java.time.YearMonth.parse(debut)
    val courant = java.time.YearMonth.now()
    val out = ArrayList<Long>()
    while (m < courant) {
        out.add(depensesCourantes(depart("CDF"), ops, m.toString()))
        m = m.plusMonths(1)
    }
    return out.takeLast(12)
}

private fun MainActivity.montantField(p: LinearLayout, hint: String, c: Long = 0): EditText {
    val et = field(p, hint, if (c == 0L) "" else ecrireMontant(c), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    et.keyListener = DigitsKeyListener.getInstance("0123456789,. -")
    return et
}

/** Montant saisi ; 0 si vide, null (avec message) si illisible ou négatif. */
private fun MainActivity.montant(e: EditText, negatif: Boolean = false): Long? {
    val t = e.text.toString().trim()
    if (t.isEmpty()) return 0
    val v = lireMontant(t)
    if (v == null || (v < 0 && !negatif)) { toast("Montant illisible : $t"); return null }
    return v
}

private fun MainActivity.ligneMontant(p: LinearLayout, label: String, valeur: String, gras: Boolean = false, top: Int = 6) {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.addView(TextView(this).apply { text = label; textSize = 14f; setTextColor(Ui.INK); if (gras) setTypeface(null, Typeface.BOLD) },
        LinearLayout.LayoutParams(0, -2, 1f))
    r.addView(TextView(this).apply { text = valeur; textSize = 14f; gravity = Gravity.END; setTextColor(Ui.INK); setTypeface(null, Typeface.BOLD) },
        LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
    p.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
}

private fun MainActivity.choix(p: LinearLayout, label: String, options: List<String>, sel: Int, onPick: (Int) -> Unit = {}): Spinner {
    val sp = spinner(p, label, options, sel)
    sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
        var dernier = sp.selectedItemPosition
        override fun onItemSelected(a: AdapterView<*>?, v: View?, pos: Int, id: Long) {
            if (pos != dernier) { dernier = pos; onPick(pos) }
        }
        override fun onNothingSelected(a: AdapterView<*>?) {}
    }
    return sp
}

private fun MainActivity.barreComptes(c: LinearLayout, refaire: () -> Unit) {
    monthBar(c, refaire)
    choix(c, "Monnaie", DEVISES.map { it.second }, DEVISES.indexOfFirst { it.first == devise }) { devise = DEVISES[it].first; refaire() }
}

private fun MainActivity.ecranComptes(titre: String, back: () -> Unit, refaire: () -> Unit, build: (LinearLayout) -> Unit) {
    tab = 3
    screen(titre, back, refresh = { if (titleView.text == titre) refaire() }) { c ->
        if (!accesComptes()) vide(c, "🔒", "Accès réservé", "Administrateur, secrétaire et responsables des comptes.")
        else build(c)
    }
}

internal fun MainActivity.soldeCaisse(dev: String, mois: String): Long = soldesFin(depart(dev), operations(dev), mois).caisse

// ------------------------------------------------------------------ accueil des comptes

internal fun MainActivity.comptesScreen() {
    ecranComptes("Comptes", { home() }, { comptesScreen() }) { c ->
        barreComptes(c) { comptesScreen() }
        val m = moisIso(moisCourant)
        if (moisDepart().isBlank()) {
            val k = card(c, 10)
            text(k, "Commencez par les soldes de départ", 15f, true)
            text(k, "Indiquez l'argent présent dans la caisse au début du premier mois.", 13f, color = grey, top = 4)
            if (s.canWrite()) button(k, "Saisir les soldes de départ", true, 8) { reglagesComptesScreen() }
        }
        val f = soldesFin(depart(), operations(), m)
        val k = card(c, 10)
        text(k, "Total des fonds · ${nomMois(m)}" + if (moisClos(m)) " · clôturé" else "", 13f, color = grey)
        text(k, "${ecrireMontant(f.total)} ${symbole()}", 28f, true, Ui.G, 2)
        ligneMontant(k, "Caisse", ecrireMontant(f.caisse))
        ligneMontant(k, "Encaissements à verser", ecrireMontant(f.enc))
        ligneMontant(k, "Fonds confiés à la filiale", ecrireMontant(f.confies))
        if (moisDepart().isNotBlank() && !moisClos(m)) button(c, "+ Nouvelle opération", true, 12) { operationScreen(null) }
        button(c, "Feuille de comptes (S-26)", false, 8) { feuilleScreen() }
        button(c, "Fin de mois et TO-62", false, 8) { finMoisScreen() }
        button(c, "Rapport mensuel (S-30)", false, 8) { s30Screen() }
        button(c, "Audit trimestriel (S-25c)", false, 8) { auditScreen() }
        button(c, "Historique", false, 8) { historiqueScreen() }
        button(c, "Réglages des comptes", false, 8) { reglagesComptesScreen() }
    }
}

// ------------------------------------------------------------------ opération (S-24)

private fun MainActivity.operationScreen(id: String?, typeInit: String = OFFRANDE, retour: () -> Unit = { comptesScreen() }) {
    val row = if (id == null) null else db.get("comptes", id)
    val d = row?.getJSONObject("donnees") ?: JSONObject()
    if (row != null) devise = d.optString("devise", devise)
    var type = if (row == null) typeInit else d.optString("type")
    val ancien = row?.let { versOp(it) }
    ecranComptes(if (row == null) "Nouvelle opération" else TYPES[type] ?: "Opération", retour, {}) { c ->
        val types = TYPES.keys.filter { it != REGULARISATION || s.canWrite() || type == REGULARISATION }
        val zone = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (row == null) choix(c, "Type d'opération", types.map { TYPES[it]!! }, types.indexOf(type)) { operationScreen(null, types[it], retour) }
        c.addView(zone, LinearLayout.LayoutParams(-1, -2))
        val jour = aujourdhui()
        val date = dateField(zone, "Date", row?.optString("date_ref")?.take(10)
            ?: if (type == FILIALE) java.time.YearMonth.parse(moisIso(moisCourant)).atEndOfMonth().toString()
            else if (jour.take(7) == moisIso(moisCourant)) jour else moisIso(moisCourant) + "-01")
        choix(zone, "Monnaie", DEVISES.map { it.second }, DEVISES.indexOfFirst { it.first == devise }) { devise = DEVISES[it].first }
        fun ancienMontant(code: String) = ancien?.lignes?.filter { it.code == code }?.sumOf { it.c } ?: 0L
        fun ancienNature(n: String) = ancien?.lignes?.filter { it.nature == n }?.sumOf { it.c } ?: 0L

        var lire: () -> List<Ligne>? = { null }
        var libelleLibre: EditText? = null
        var benef: EditText? = null
        var ref: EditText? = null
        var approuve: CheckBox? = null
        var soldee: CheckBox? = null
        var resolutionBox: CheckBox? = null

        when (type) {
            OFFRANDE -> {
                val w = montantField(zone, "Offrandes : œuvre mondiale (W)", ancienMontant("W"))
                val cc = montantField(zone, "Offrandes : dépenses de l'assemblée locale (C)", ancienMontant("C"))
                val autre = ancien?.lignes?.firstOrNull { it.code != "W" && it.code != "C" }
                val extra = section(zone, "Autre ligne (facultatif)", "", autre != null)
                val lib = field(extra, "Libellé", autre?.libelle ?: "")
                val code = choix(extra, "Code (secrétaire)", listOf("F", "P", "S", "E"), maxOf(0, listOf("F", "P", "S", "E").indexOf(autre?.code)))
                val mt = montantField(extra, "Montant", autre?.c ?: 0)
                lire = {
                    val vw = montant(w); val vc = montant(cc); val va = montant(mt)
                    if (vw == null || vc == null || va == null) null else listOfNotNull(
                        if (vw > 0) Ligne("W", "Offrandes : œuvre mondiale", vw) else null,
                        if (vc > 0) Ligne("C", "Offrandes : assemblée locale", vc) else null,
                        if (va > 0) Ligne(listOf("F", "P", "S", "E")[code.selectedItemPosition], lib.text.toString().trim().ifBlank { "Autre offrande" }, va) else null
                    )
                }
            }
            PAIEMENT -> {
                val mt = montantField(zone, "Montant", ancien?.total ?: 0)
                val natures = NATURES.keys.toList()
                val nat = choix(zone, "Nature de la dépense (pour le S-30)", NATURES.values.toList(), maxOf(0, natures.indexOf(ancien?.lignes?.firstOrNull()?.nature)))
                libelleLibre = field(zone, "Détail (ex. électricité)", ancien?.lignes?.firstOrNull()?.libelle ?: "")
                benef = field(zone, "Bénéficiaire", d.optString("beneficiaire"))
                ref = field(zone, "Référence de la facture", d.optString("reference"))
                val code = choix(zone, "Code (secrétaire)", CODES, maxOf(0, CODES.indexOf(ancien?.lignes?.firstOrNull()?.code ?: "E")))
                approuve = CheckBox(this).apply { text = "Approuvé par le coordinateur (initiales sur le justificatif)"; isChecked = d.optBoolean("approuve") }
                zone.addView(approuve)
                val limite = reglagesComptes().optLong("plafond")
                val resolution = CheckBox(this).apply { text = "Résolution de l'assemblée adoptée (dépense au-dessus du plafond)"; isChecked = d.optBoolean("resolution") }
                zone.addView(resolution)
                fun voirPlafond() {
                    val v = lireMontant(mt.text.toString()) ?: 0L
                    resolution.visibility = if (devise == "CDF" && limite > 0 && v > limite && natures[nat.selectedItemPosition] != "renovation") View.VISIBLE else View.GONE
                }
                mt.addTextChangedListener(apres { voirPlafond() }); voirPlafond()
                resolutionBox = resolution
                lire = {
                    montant(mt)?.let { v ->
                        val n = natures[nat.selectedItemPosition]
                        val lib = libelleLibre!!.text.toString().trim().ifBlank { NATURES[n]!! }
                        if (v > 0) listOf(Ligne(CODES[code.selectedItemPosition], lib, v, n)) else emptyList()
                    }
                }
            }
            FILIALE -> {
                val m = moisIso(date.isoDate())
                val reste = maxOf(0L, resteBoites(operations(), m))
                val neuf = ancien == null
                val bo = montantField(zone, "Œuvre mondiale (boîtes)", if (neuf) reste else ancienNature("boites"))
                val re = montantField(zone, "Résolution mensuelle", if (neuf && devise == "CDF") resolutionDe(m) else ancienNature("resolution"))
                val ex = montantField(zone, "Fonds excédentaires", ancienNature("excedent"))
                val asm = montantField(zone, "Frais de l'assemblée", ancienNature("assemblee"))
                val au = montantField(zone, "Autre catégorie JW Hub", ancienNature("autre"))
                ref = field(zone, "Numéro de référence TO-62", d.optString("reference"))
                lire = {
                    val v = listOf(bo, re, ex, asm, au).map { montant(it) }
                    if (v.any { it == null }) null else listOf(
                        Triple("", "Œuvre mondiale (boîtes)", "boites"), Triple("E", "Résolution mensuelle", "resolution"),
                        Triple("E", "Versement de fonds excédentaires", "excedent"), Triple("E", "Frais de l'assemblée", "assemblee"),
                        Triple("E", "Autre versement", "autre")
                    ).mapIndexedNotNull { i, t -> if (v[i]!! > 0) Ligne(t.first, t.second, v[i]!!, t.third) else null }
                }
            }
            else -> {
                val propose = if (type == VERSEMENT && ancien == null) maxOf(0L, soldesFin(depart(), operations(), moisIso(date.isoDate())).enc) else ancien?.total ?: 0L
                val mt = montantField(zone, if (type == REGULARISATION) "Montant (négatif s'il manque de l'argent)" else "Montant", propose)
                if (type == AVANCE) {
                    benef = field(zone, "Remis à", d.optString("beneficiaire"))
                    soldee = CheckBox(this).apply { text = "Avance soldée (reçu remis et monnaie rendue)"; isChecked = d.optBoolean("soldee") }
                    zone.addView(soldee)
                }
                if (type == RECETTE || type == REGULARISATION) libelleLibre = field(zone, "Libellé", ancien?.lignes?.firstOrNull()?.libelle ?: "")
                val code = if (type == RECETTE) choix(zone, "Code (secrétaire)", CODES, CODES.indexOf(ancien?.lignes?.firstOrNull()?.code ?: "F")) else null
                lire = {
                    montant(mt, type == REGULARISATION)?.let { v ->
                        val co = when (type) { VERSEMENT -> "D"; RECETTE -> CODES[code!!.selectedItemPosition]; else -> "" }
                        val lib = libelleLibre?.text?.toString()?.trim().orEmpty().ifBlank { if (type == VERSEMENT) "Versement en caisse" else TYPES[type]!! }
                        if (v != 0L) listOf(Ligne(co, lib, v)) else emptyList()
                    }
                }
            }
        }
        val rempli = field(zone, "Rempli par", d.optString("rempli_par").ifBlank { nomDe(reglagesComptes().optString("prepose")) })
        val verifie = field(zone, "Vérifié par", d.optString("verifie_par").ifBlank { nomDe(reglagesComptes().optString("detenteur")) })

        fun enregistrer() {
            val lignes = lire() ?: return
            if (lignes.isEmpty()) { toast("Saisissez un montant."); return }
            val jourOp = date.isoDate()
            val m = moisIso(jourOp)
            if (jourOp.length != 10) { toast("Choisissez la date."); return }
            if (moisDepart().isBlank() || m < moisDepart()) { toast("La date est avant le début des comptes (voir Réglages des comptes)."); return }
            if (moisClos(m) || (ancien != null && moisClos(ancien.mois))) { toast("Ce mois est clôturé : faites une régularisation dans un mois ouvert."); return }
            val total = lignes.sumOf { it.c }
            val solde = soldesFin(depart(), operations().filter { it.id != id }, m)
            val manque = when (type) {
                VERSEMENT -> if (total > solde.enc) "Le versement dépasse les encaissements (${ecrireMontant(solde.enc)})." else null
                PAIEMENT, FILIALE, CONFIER, AVANCE -> if (total > solde.caisse) "La caisse n'a que ${ecrireMontant(solde.caisse)} ${symbole()}." else null
                RETRAIT -> if (total > solde.confies) "Les fonds confiés ne sont que de ${ecrireMontant(solde.confies)} ${symbole()}." else null
                else -> null
            }
            if (manque != null) { toast(manque); return }
            val suite = {
                val a = JSONArray()
                for (l in lignes) a.put(JSONObject().put("code", l.code).put("libelle", l.libelle).put("montant", l.c).put("nature", l.nature))
                val n = JSONObject().put("type", type).put("devise", devise).put("lignes", a)
                    .put("rempli_par", rempli.text.toString().trim()).put("verifie_par", verifie.text.toString().trim())
                benef?.let { n.put("beneficiaire", it.text.toString().trim()) }
                ref?.let { n.put("reference", it.text.toString().trim()) }
                approuve?.let { n.put("approuve", it.isChecked) }
                soldee?.let { n.put("soldee", it.isChecked) }
                resolutionBox?.let { n.put("resolution", it.isChecked) }
                enregistrerCompte(id ?: newId(), "operation", jourOp, n)
                brouillons.enregistre()
                moisCourant = "$m-01"
                ok()
                retour()
            }
            val plafondFixe = reglagesComptes().optLong("plafond")
            val auDessus = type == PAIEMENT && devise == "CDF" && plafondFixe > 0 && total > plafondFixe &&
                lignes.none { it.nature == "renovation" } && resolutionBox?.isChecked != true
            if (auDessus) confirm("Cette dépense dépasse le plafond et il n'y a pas de résolution de l'assemblée. Enregistrer quand même ?", "Enregistrer") { suite() }
            else if (approuve != null && !approuve!!.isChecked) confirm("Le coordinateur n'a pas encore approuvé cette dépense. Enregistrer quand même ?", "Enregistrer") { suite() }
            else suite()
        }
        if (row == null || !moisClos(ancien!!.mois)) setAction("Enregistrer") { enregistrer() }
        if (row != null) {
            button(c, "Exporter le justificatif (S-24) en PDF", false, 12) { exporterS24(ancien!!, d) }
            blocPieces(c, ancien!!.mois, ancien.id) { operationScreen(id, typeInit, retour) }
            if (!moisClos(ancien!!.mois)) button(c, "Supprimer cette opération", false, 6) {
                confirm("Supprimer cette opération ? Elle restera dans le journal.", "Supprimer") {
                    enregistrerCompte(row.getString("id"), "operation", ancien.date, d, true)
                    brouillons.enregistre()
                    retour()
                }
            }
        }
        if (row == null || !moisClos(ancien!!.mois))
            brouillons.garder("operation:${id ?: "nouveau:$type"}",
                route("operation", "id" to id, "type" to type, "mois" to moisCourant, "devise" to devise),
                c, nouveau = row == null, sauf = setOf("Type d'opération"))
    }
}

// ------------------------------------------------------------------ feuille de comptes (S-26)

private class Rangee(val date: String, val libelle: String, val code: String, val k: Colonnes, val id: String, val detail: Boolean = false, val montantDetail: Long = 0)

private fun rangees(ops: List<Op>): List<Rangee> {
    val out = ArrayList<Rangee>()
    for (o in ops) {
        if (o.type == AVANCE) continue
        when (o.type) {
            OFFRANDE -> for (l in o.lignes) out.add(Rangee(o.date, l.libelle, l.code, colonnes(o.type, l.c), o.id))
            FILIALE -> {
                out.add(Rangee(o.date, "Pour la filiale : n° ${o.reference.ifBlank { "……" }}", "", colonnes(o.type, o.total), o.id))
                for (l in o.lignes) out.add(Rangee(o.date, l.libelle, l.code, Colonnes(), o.id, true, l.c))
            }
            else -> for (l in o.lignes) out.add(Rangee(o.date, l.libelle, l.code, colonnes(o.type, l.c), o.id))
        }
    }
    return out
}

private fun MainActivity.feuilleScreen() {
    ecranComptes("Feuille de comptes", { comptesScreen() }, { feuilleScreen() }) { c ->
        barreComptes(c) { feuilleScreen() }
        val m = moisIso(moisCourant)
        val ops = operations()
        val mois = ops.filter { it.mois == m }
        if (mois.isEmpty()) vide(c, "📄", "Aucune opération", "Les opérations de ${nomMois(m)} apparaîtront ici.")
        for (r in rangees(mois)) {
            val k = card(c, 6)
            val montant = when {
                r.detail -> "[${ecrireMontant(r.montantDetail)}]"
                r.k.encE != 0L -> "+${ecrireMontant(r.k.encE)}"
                r.k.encS != 0L -> ecrireMontant(r.k.encS)
                r.k.cpS != 0L -> "−${ecrireMontant(r.k.cpS)}"
                r.k.cpE != 0L -> "+${ecrireMontant(r.k.cpE)}"
                else -> ""
            }
            val ou = when {
                r.detail -> "Détail"
                r.k.encE != 0L -> "Encaissements"
                r.k.encS != 0L -> "Encaissements → caisse"
                r.k.auE != 0L -> "Caisse → fonds confiés"
                r.k.auS != 0L -> "Fonds confiés → caisse"
                else -> "Caisse"
            }
            ligneMontant(k, (if (r.code.isNotBlank()) r.code + "  " else "") + r.libelle, montant, top = 0)
            text(k, "${jjmmaaaa(r.date)} · $ou", 12f, color = grey, top = 2)
            k.setOnClickListener { operationScreen(r.id) { feuilleScreen() } }
        }
        val av = mois.filter { it.type == AVANCE }
        if (av.isNotEmpty()) {
            text(c, "Avances (hors S-26)", 13f, true, grey, 12)
            for (o in av) {
                val k = card(c, 6)
                ligneMontant(k, o.lignes.first().libelle + if (o.soldee) " · soldée" else " · non soldée", ecrireMontant(o.total), top = 0)
                text(k, jjmmaaaa(o.date), 12f, color = grey, top = 2)
                k.setOnClickListener { operationScreen(o.id) { feuilleScreen() } }
            }
        }
        val avant = soldesDebut(depart(), ops, m)
        val t = totauxS26(ops, m)
        val fin = soldesFin(depart(), ops, m)
        val k = card(c, 12)
        text(k, "Résumé (${symbole()})", 16f, true)
        ligneMontant(k, "Encaissements : solde final", ecrireMontant(fin.enc))
        ligneMontant(k, "Caisse : mois précédent", ecrireMontant(avant.caisse))
        ligneMontant(k, "Caisse : entrées", ecrireMontant(t.cpE))
        ligneMontant(k, "Caisse : sorties", ecrireMontant(t.cpS))
        ligneMontant(k, "Caisse : solde final", ecrireMontant(fin.caisse), true)
        ligneMontant(k, "Fonds confiés : solde final", ecrireMontant(fin.confies))
        ligneMontant(k, "Total des fonds", ecrireMontant(fin.total), true)
        button(c, "Exporter le S-26 en PDF", true, 12) {
            val b = PdfBuilder(); pdfS26(b, m); sharePdf(b, "S-26 ${nomMois(m)} ${symbole()}")
        }
    }
}

// ------------------------------------------------------------------ fin de mois (rapprochement et TO-62)

private fun MainActivity.finMoisScreen() {
    ecranComptes("Fin de mois", { comptesScreen() }, { finMoisScreen() }) { c ->
        barreComptes(c) { finMoisScreen() }
        val m = moisIso(moisCourant)
        val ops = operations()
        val fin = soldesFin(depart(), ops, m)
        val dm = donneesMois(m)
        val clos = moisClos(m)

        val r = card(c, 10)
        text(r, "1. Rapprochement de la caisse", 16f, true)
        ligneMontant(r, "Solde final du S-26", ecrireMontant(fin.caisse))
        val especes = montantField(r, "Espèces comptées dans la caisse", dm.optLong("especes_$devise"))
        val nonCompta = montantField(r, "Paiements pas encore inscrits", dm.optLong("noncompta_$devise"))
        val avances = avancesNonSoldees(ops, m)
        ligneMontant(r, "Avances non soldées", ecrireMontant(avances))
        val verdict = text(r, "", 14f, true, top = 8)
        fun verifier() {
            val e = lireMontant(especes.text.toString())
            val n = lireMontant(nonCompta.text.toString()) ?: 0L
            if (e == null) { verdict.text = "Comptez la caisse, puis saisissez le montant."; verdict.setTextColor(Ui.GREY); return }
            val ecart = ecartCaisse(fin.caisse, e, n, avances)
            verdict.text = if (ecart == 0L) "✓ Aucun écart" else if (ecart < 0) "Il manque ${ecrireMontant(-ecart)} ${symbole()}" else "Il y a ${ecrireMontant(ecart)} ${symbole()} de trop"
            verdict.setTextColor(if (ecart == 0L) Ui.BLUE else Ui.RED)
        }
        val veille = apres { verifier() }
        especes.addTextChangedListener(veille); nonCompta.addTextChangedListener(veille); verifier()

        val t = to62(ops, m)
        val k = card(c, 12)
        text(k, "2. TO-62 (avant le 6 du mois suivant)", 16f, true)
        ligneMontant(k, "Œuvre mondiale (boîtes)", ecrireMontant(t.boites))
        ligneMontant(k, "Œuvre mondiale (résolution)", ecrireMontant(t.resolution))
        ligneMontant(k, "Frais de l'assemblée", ecrireMontant(t.assemblee))
        ligneMontant(k, "Autres catégories JW Hub", ecrireMontant(t.autres))
        ligneMontant(k, "Total offrandes et versements", ecrireMontant(t.total), true)
        ligneMontant(k, "Fonds confiés à la filiale", ecrireMontant(t.confies))
        ligneMontant(k, "Total des fonds envoyés", ecrireMontant(t.envoye), true)
        ligneMontant(k, "Retour de fonds confiés", ecrireMontant(t.reemploi))
        val envoi = ops.firstOrNull { it.mois == m && it.type == FILIALE }
        if (!clos) button(k, if (envoi == null) "Inscrire l'envoi à la filiale" else "Modifier l'envoi à la filiale", false, 8) {
            if (envoi != null) operationScreen(envoi.id) { finMoisScreen() } else operationScreen(null, FILIALE) { finMoisScreen() }
        }
        val refTo = field(k, "Référence", dm.optString("reference_$devise").ifBlank { envoi?.reference ?: "" })
        val conf = field(k, "Confirmation JW Hub (date et numéro)", dm.optString("confirmation_$devise"))
        val rempli = field(k, "Rempli par", dm.optString("rempli_par").ifBlank { nomDe(reglagesComptes().optString("prepose")) })
        val appr = field(k, "Approuvé par (secrétaire ou détenteur)", dm.optString("approuve_par"))

        fun sauver(clore: Boolean) {
            val n = JSONObject(donneesMois(m).toString())
            val e = lireMontant(especes.text.toString())
            if (e != null) n.put("especes_$devise", e) else n.remove("especes_$devise")
            n.put("noncompta_$devise", lireMontant(nonCompta.text.toString()) ?: 0L)
            n.put("reference_$devise", refTo.text.toString().trim()).put("confirmation_$devise", conf.text.toString().trim())
            n.put("rempli_par", rempli.text.toString().trim()).put("approuve_par", appr.text.toString().trim())
            if (clore) n.put("clos", "true")
            enregistrerCompte(idMois(m), "mois", "$m-01", n)
            brouillons.enregistre()
        }
        if (!clos) setAction("Enregistrer") { sauver(false); ok() }
        button(c, "Exporter le TO-62 en PDF", false, 12) {
            if (!clos) sauver(false)
            val b = PdfBuilder(); pdfTo62(b, m); sharePdf(b, "TO-62 ${nomMois(m)} ${symbole()}")
        }
        blocPieces(c, m, "") { finMoisScreen() }
        button(c, "Passation de la caisse (détenteur ⇄ suppléant)", false, 12) { passationScreen() }
        if (clos) text(c, "Mois clôturé : il ne change plus. Une erreur se corrige par une régularisation.", 13f, color = grey, top = 10)
        else button(c, "Valider la fin du mois", true, 8) {
            val pb = ArrayList<String>()
            for ((code, nom) in DEVISES) {
                val o = operations(code)
                val f = soldesFin(depart(code), o, m)
                val saisi = if (code == devise) lireMontant(especes.text.toString()) else donneesMois(m).let { if (it.has("especes_$code")) it.optLong("especes_$code") else null }
                val nc = if (code == devise) lireMontant(nonCompta.text.toString()) ?: 0L else donneesMois(m).optLong("noncompta_$code")
                if (f.total == 0L && o.none { it.mois == m }) continue
                if (saisi == null) pb.add("$nom : la caisse n'a pas été comptée.")
                else if (ecartCaisse(f.caisse, saisi, nc, avancesNonSoldees(o, m)) != 0L) pb.add("$nom : la caisse ne correspond pas au S-26.")
                if (f.enc != 0L) pb.add("$nom : des encaissements ne sont pas versés en caisse.")
                if (resteBoites(o, m) != 0L) pb.add("$nom : les offrandes « œuvre mondiale » ne sont pas envoyées en entier.")
            }
            if (pb.isNotEmpty()) AlertDialog.Builder(this).setTitle("Impossible de clôturer").setMessage(pb.joinToString("\n\n")).setPositiveButton("Compris", null).show()
            else confirm("Clôturer ${nomMois(m)} ? Les opérations de ce mois ne pourront plus être modifiées.", "Clôturer") {
                sauver(true); ok("✓ Mois clôturé"); finMoisScreen()
            }
        }
        if (!clos) brouillons.garder("finmois:$m:$devise", route("finmois", "mois" to moisCourant, "devise" to devise), c, sauf = setOf("Monnaie"))
    }
}

// ------------------------------------------------------------------ rapport mensuel (S-30)

private fun MainActivity.avenir(m: String): JSONArray = donneesMois(m).optJSONArray("avenir_$devise") ?: JSONArray()
private fun total(a: JSONArray) = (0 until a.length()).sumOf { a.getJSONObject(it).optLong("montant") }

private fun communication(m: String, r: S30) =
    "Vous pourrez consulter une copie du Rapport mensuel sur la situation des comptes de l'assemblée locale pour le mois de " +
        "${nomMois(m)} au tableau d'affichage. L'assemblée a reçu au total ${ecrireMontant(r.b)} ${symbole()}. " +
        "Les dépenses mensuelles de l'assemblée se sont élevées à ${ecrireMontant(r.e)} ${symbole()}. " +
        "À la fin du mois, le solde disponible était de ${ecrireMontant(r.i)} ${symbole()}."

private fun MainActivity.s30Screen() {
    ecranComptes("Rapport S-30", { comptesScreen() }, { s30Screen() }) { c ->
        barreComptes(c) { s30Screen() }
        val m = moisIso(moisCourant)
        val av = avenir(m)
        val r = s30(depart(), operations(), m, total(av))
        val k = card(c, 10)
        ligneMontant(k, "Fonds au début du mois [a]", ecrireMontant(r.a), true)
        text(k, "Encaissements", 13f, true, Ui.G, 10)
        ligneMontant(k, "Assemblée locale (C) [b]", ecrireMontant(r.b))
        ligneMontant(k, "Œuvre mondiale (W) [c]", ecrireMontant(r.c))
        if (r.autresRecus != 0L) ligneMontant(k, "Autres sommes reçues", ecrireMontant(r.autresRecus))
        ligneMontant(k, "Total [d]", ecrireMontant(r.d), true)
        text(k, "Dépenses", 13f, true, Ui.G, 10)
        for ((cle, v) in r.depenses) ligneMontant(k, libelleDepense(cle), ecrireMontant(v))
        ligneMontant(k, "Total assemblée [e]", ecrireMontant(r.e), true)
        ligneMontant(k, "Œuvre mondiale envoyée [f]", ecrireMontant(r.f))
        ligneMontant(k, "Total [g]", ecrireMontant(r.g), true)
        ligneMontant(k, "Excédent (déficit) [h]", ecrireMontant(r.h), true, 10)
        ligneMontant(k, "Total en fin de mois [i]", ecrireMontant(r.i), true)
        ligneMontant(k, "Dépenses importantes à venir [j]", ecrireMontant(r.j))
        ligneMontant(k, "Solde disponible [k]", ecrireMontant(r.k), true)
        val maximum = reglagesComptes().optLong("solde_max")
        if (devise == "CDF" && maximum > 0) {
            val trois = (0L..2L).map { java.time.YearMonth.parse(m).minusMonths(it).toString() }
            if (moisDepart().isNotBlank() && trois.all { it >= moisDepart() && s30(depart(), operations(), it, total(avenir(it))).k > maximum })
                text(k, "Au-dessus du solde maximal (${ecrireMontant(maximum)} FC) depuis 3 mois : le secrétaire peut proposer un versement de l'excédent.", 13f, color = Ui.RED, top = 8)
        }

        val v = card(c, 12)
        text(v, "Dépenses importantes à venir", 16f, true)
        fun sauverAvenir(a: JSONArray) {
            enregistrerCompte(idMois(m), "mois", "$m-01", JSONObject(donneesMois(m).toString()).put("avenir_$devise", a))
            s30Screen()
        }
        for (x in 0 until av.length()) {
            val o = av.getJSONObject(x)
            val t = text(v, "• ${o.optString("libelle")} : ${ecrireMontant(o.optLong("montant"))}" + if (moisClos(m)) "" else "  ✕", 14f, top = 6)
            if (!moisClos(m)) t.setOnClickListener {
                confirm("Retirer « ${o.optString("libelle")} » ?", "Retirer") {
                    val n = JSONArray()
                    for (y in 0 until av.length()) if (y != x) n.put(av.getJSONObject(y))
                    sauverAvenir(n)
                }
            }
        }
        if (!moisClos(m)) {
            val lib = field(v, "Dépense prévue (ex. Mémorial)")
            val mt = montantField(v, "Montant")
            button(v, "Ajouter", false, 8) {
                val x = montant(mt)
                if (x != null && x > 0 && lib.text.isNotBlank()) {
                    val n = JSONArray(av.toString()).put(JSONObject().put("libelle", lib.text.toString().trim()).put("montant", x))
                    brouillons.enregistre()
                    sauverAvenir(n)
                }
            }
            brouillons.garder("s30:$m:$devise", route("s30", "mois" to moisCourant, "devise" to devise), v, nouveau = true)
        }
        val com = card(c, 12)
        text(com, "Communication à l'assemblée", 16f, true)
        text(com, communication(m, r), 14f, top = 6)
        button(c, "Exporter le S-30 en PDF", true, 12) {
            val b = PdfBuilder(); pdfS30(b, m); sharePdf(b, "S-30 ${nomMois(m)} ${symbole()}")
        }
    }
}

// ------------------------------------------------------------------ audit trimestriel (S-25c)

private val QUESTIONS = listOf(
    "Les reçus correspondent-ils à la colonne « Encaissements/Entrées » ?",
    "Toutes les offrandes sont-elles bien enregistrées ?",
    "Les codes des offrandes sont-ils corrects ?",
    "Les versements en caisse sont-ils faits chaque semaine ?",
    "Y a-t-il un justificatif pour toutes les dépenses ?",
    "Le coordinateur a-t-il initialé chaque dépense ?",
    "Chaque dépense non courante au-dessus du plafond a-t-elle une résolution ?",
    "Les offrandes « œuvre mondiale » sont-elles envoyées en entier ?",
    "Les résolutions mensuelles sont-elles versées en entier ?",
    "Les dépenses prises en charge par la filiale sont-elles payées rapidement ?",
    "Les TO-62 correspondent-ils aux accusés de réception ?",
    "L'excédent du solde maximal a-t-il été envoyé ?",
    "Le solde de caisse rapproché est-il égal au solde final ?",
    "Les S-24 des dépenses sont-ils disponibles et bien remplis ?",
    "Les ajustements sont-ils approuvés par le coordinateur et le secrétaire ?",
    "Le solde rapproché des fonds confiés est-il égal au solde final ?",
    "Les virements des fonds confiés sont-ils approuvés ?",
    "Les ajustements des fonds confiés sont-ils approuvés ?",
    "Les instructions pour la comptabilité sont-elles suivies ?",
    "Les écritures sont-elles soignées et exactes ?"
)
private val REPONSES = listOf("—", "Oui", "Non", "SO")

private fun moisDuTrimestre(debut: String): List<String> = (0..2).map { java.time.YearMonth.parse(debut).plusMonths(it.toLong()).toString() }

/** Réponses que l'application peut calculer elle-même (index de la question → Oui/Non). */
private fun MainActivity.calculees(mois: List<String>): Map<Int, String> {
    val out = HashMap<Int, String>()
    val tout = DEVISES.map { (code, _) -> code to operations(code) }
    val ops = tout.flatMap { it.second }.filter { it.mois in mois }
    if (ops.isEmpty()) return out
    fun oui(b: Boolean) = if (b) "Oui" else "Non"
    out[3] = oui(tout.all { (_, o) -> semainesSansVersement(o).none { it.take(7) in mois } })
    out[7] = oui(tout.all { (_, o) -> mois.all { resteBoites(o, it) <= 0 } })
    out[8] = oui(mois.all { m ->
        val du = resolutionDe(m)
        du == 0L || to62(operations("CDF"), m).resolution >= du
    })
    val comptes = tout.flatMap { (code, o) ->
        mois.mapNotNull { m ->
            val dm = donneesMois(m)
            if (!dm.has("especes_$code")) null
            else ecartCaisse(soldesFin(depart(code), o, m).caisse, dm.optLong("especes_$code"), dm.optLong("noncompta_$code"), avancesNonSoldees(o, m)) == 0L
        }
    }
    if (comptes.isNotEmpty()) out[12] = oui(comptes.all { it })
    val limite = reglagesComptes().optLong("plafond")
    if (limite <= 0) out[6] = "SO" else {
        val grosses = db.all("comptes").filter { it.optString("type") == "operation" && it.optString("date_ref").take(7) in mois }
            .filter {
                val x = it.getJSONObject("donnees")
                val o = versOp(it)
                x.optString("devise") == "CDF" && o.type == PAIEMENT && o.total > limite && o.lignes.none { l -> l.nature == "renovation" }
            }
        out[6] = if (grosses.isEmpty()) "SO" else oui(grosses.all { it.getJSONObject("donnees").optBoolean("resolution") })
    }
    return out
}

private fun MainActivity.auditScreen() {
    ecranComptes("Audit trimestriel", { comptesScreen() }, { auditScreen() }) { c ->
        monthBar(c) { auditScreen() }
        val (debut, finT) = trimestreDe(moisIso(moisCourant))
        val id = reunionId(s.assembleeId, debut, "audit")
        val d = db.get("comptes", id)?.optJSONObject("donnees") ?: JSONObject()
        val rep = d.optJSONObject("reponses") ?: JSONObject()
        val auditeur = d.optString("auditeur").ifBlank { reglagesComptes().optString("auditeur") }
        text(c, "${nomMois(debut)} à ${nomMois(finT)}", 16f, true, top = 10)
        text(c, "Auditeur : " + nomDe(auditeur).ifBlank { "à choisir dans les réglages" }, 13f, color = grey, top = 2)
        text(c, "L'auditeur n'est ni le secrétaire ni le préposé aux comptes. L'application propose les réponses qu'elle sait calculer ; il les vérifie et signe sur papier.", 12.5f, color = grey, top = 4)
        val calc = calculees(moisDuTrimestre(debut))
        val spinners = QUESTIONS.mapIndexed { i, q ->
            val k = card(c, 8)
            text(k, q, 14f)
            calc[i]?.let { text(k, "Calculé par l'application : $it", 12f, color = if (it == "Oui") Ui.BLUE else Ui.RED, top = 2) }
            choix(k, "", REPONSES, maxOf(0, REPONSES.indexOf(rep.optString("$i", calc[i] ?: "—"))))
        }
        val remarques = field(c, "Remarques", d.optString("remarques"), multi = true)
        val date = dateField(c, "Date de l'audit", d.optString("date"))
        fun lire(): JSONObject {
            val r = JSONObject()
            spinners.forEachIndexed { i, sp -> if (sp.selectedItemPosition > 0) r.put("$i", REPONSES[sp.selectedItemPosition]) }
            return JSONObject().put("auditeur", auditeur).put("reponses", r).put("remarques", remarques.text.toString().trim()).put("date", date.isoDate())
        }
        if (s.canWrite()) setAction("Enregistrer") { enregistrerCompte(id, "audit", "$debut-01", lire()); brouillons.enregistre(); ok() }
        button(c, "Exporter le S-25c en PDF", true, 12) {
            val b = PdfBuilder(); pdfS25c(b, debut, finT, lire()); sharePdf(b, "S-25c ${nomMois(debut)} - ${nomMois(finT)}")
        }
        if (s.canWrite()) brouillons.garder("audit:$debut", route("audit", "mois" to moisCourant), c)
    }
}

// ------------------------------------------------------------------ historique

private fun MainActivity.historiqueScreen() {
    ecranComptes("Historique des comptes", { comptesScreen() }, { historiqueScreen() }) { c ->
        val mois = (db.all("comptes").filter { it.optString("type") == "operation" || it.optString("type") == "mois" }
            .map { it.optString("date_ref").take(7) }).distinct().sortedDescending()
        if (mois.isEmpty()) vide(c, "🗂", "Rien pour l'instant", "Chaque mois saisi restera ici.")
        var annee = 0
        for (m in mois) {
            val a = serviceYearStart("$m-01")
            if (a != annee) { annee = a; text(c, "Année de service ${a + 1}", 14f, true, Ui.G, 12) }
            val k = card(c, 6)
            ligneMontant(k, nomMois(m), if (moisClos(m)) "Clôturé" else "En cours", true, 0)
            k.setOnClickListener { moisCourant = "$m-01"; feuilleScreen() }
            button(k, "Imprimer le dossier du mois", false, 6) {
                val b = PdfBuilder()
                val avant = devise
                var premier = true
                for ((code, _) in DEVISES) {
                    val o = operations(code)
                    if (o.none { it.mois == m } && soldesFin(depart(code), o, m).total == 0L) continue
                    devise = code
                    if (!premier) b.pageBreak()
                    premier = false
                    pdfS26(b, m); b.pageBreak(); pdfTo62(b, m); b.pageBreak(); pdfS30(b, m)
                }
                devise = avant
                sharePdf(b, "Comptes ${nomMois(m)}")
            }
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        button(c, "Voir le journal des modifications", false, 16) {
            box.removeAllViews()
            text(box, "Chargement…", 13f, color = grey, top = 8)
            Thread {
                try {
                    val rows = api.select("comptes_historique", "select=created_at,ancien,nouveau,user_id&assemblee_id=eq.${s.assembleeId}&order=created_at.desc&limit=100")
                    val noms = api.select("membres_app", "select=user_id,nom_affiche&assemblee_id=eq.${s.assembleeId}")
                    val qui = (0 until noms.length()).associate { noms.getJSONObject(it).optString("user_id") to noms.getJSONObject(it).str("nom_affiche") }
                    bg {
                        box.removeAllViews()
                        for (i in 0 until rows.length()) {
                            val r = rows.getJSONObject(i)
                            val n = r.getJSONObject("nouveau")
                            val d = n.getJSONObject("donnees")
                            val quoi = when (n.optString("type")) {
                                "operation" -> {
                                    val o = versOp(n)
                                    "${TYPES[o.type]} du ${jjmmaaaa(o.date)} : ${ecrireMontant(o.total)} ${if (d.optString("devise") == "CDF") "FC" else "USD"}"
                                }
                                "mois" -> (if (d.optString("clos") == "true") "Clôture de " else "Fin de mois ") + nomMois(n.optString("date_ref"))
                                "audit" -> "Audit " + nomMois(n.optString("date_ref"))
                                else -> "Réglages des comptes"
                            }
                            val action = if (r.isNull("ancien")) "Ajout" else if (!n.isNull("deleted_at")) "Suppression" else "Modification"
                            val k = card(box, 6)
                            text(k, "$action · $quoi", 14f, true)
                            val avant = r.optJSONObject("ancien")
                            if (action == "Modification" && avant != null && n.optString("type") == "operation")
                                text(k, "Avant : ${ecrireMontant(versOp(avant).total)}", 12.5f, color = grey, top = 2)
                            text(k, heureLocale(r.getString("created_at")) + " · " + (qui[r.str("user_id")] ?: "").ifBlank { "—" }, 12f, color = grey, top = 2)
                        }
                    }
                } catch (x: Exception) { bg { box.removeAllViews(); text(box, "Journal indisponible hors connexion.", 13f, color = grey, top = 8) } }
            }.start()
        }
        c.addView(box, LinearLayout.LayoutParams(-1, -2))
        text(c, "Le dossier papier reste la référence : imprimez-le chaque mois.", 12.5f, color = grey, top = 12)
    }
}

// ------------------------------------------------------------------ réglages des comptes

private fun MainActivity.reglagesComptesScreen() {
    ecranComptes("Réglages des comptes", { comptesScreen() }, { reglagesComptesScreen() }) { c ->
        val r = JSONObject(reglagesComptes().toString())
        val editer = s.canWrite()
        val freres = db.all("proclamateurs").filter { it.str("sexe") == "M" && it.str("statut") == "membre" }.sortedBy { cleTri(it) }
        val ids = listOf("") + freres.map { it.str("id") }
        val noms = listOf("— à choisir —") + freres.map { nomComplet(it) }

        val roles = card(c, 0)
        text(roles, "Responsables des comptes", 16f, true)
        fun role(cle: String, label: String): () -> String {
            if (!editer) { ligneMontant(roles, label, nomDe(r.optString(cle)).ifBlank { "—" }); return { r.optString(cle) } }
            val sp = choix(roles, label, noms, maxOf(0, ids.indexOf(r.optString(cle))))
            return { ids[sp.selectedItemPosition] }
        }
        val prepose = role("prepose", "Préposé aux comptes")
        val detenteur = role("detenteur", "Détenteur de la caisse")
        val suppleant = role("suppleant", "Suppléant du détenteur (choisi par le collège)")
        val auditeur = role("auditeur", "Auditeur du trimestre (choisi par le collège)")
        val secretaire = role("secretaire", "Secrétaire")
        text(roles, "Le détenteur ne doit pas être un parent du préposé. Chaque responsable utilise l'application avec son propre accès (Réglages > Inviter).", 12f, color = grey, top = 8)

        val res = card(c, 12)
        text(res, "Résolution mensuelle (FC)", 16f, true)
        val m = moisIso(moisCourant)
        val annee = serviceYearStart("$m-01")
        ligneMontant(res, "En cours", ecrireMontant(resolutionDe(m)))
        text(res, "Modifiable au début de chaque année de service (septembre). Les anciens montants sont gardés.", 12f, color = grey, top = 2)
        val dejaFixee = r.optJSONObject("resolutions")?.has("$annee-09") == true
        val resol = if (editer && (!dejaFixee || m.endsWith("-09")))
            montantField(res, "Montant à partir de septembre $annee", resolutionDe(m)) else null

        val lim = card(c, 12)
        text(lim, "Limites", 16f, true)
        val max = montantField(lim, "Solde maximal (FC)", r.optLong("solde_max"))
        val plafond = montantField(lim, "Plafond des dépenses non courantes (FC)", r.optLong("plafond"))
        val prevues = montantField(lim, "Hausse (ou baisse, avec -) des dépenses prévue sur un an (FC)", r.optLong("ajustement"))
        val calcul = text(lim, "", 13f, top = 6)
        val historiques = depensesMensuelles()
        fun recalculer() {
            val (bas, haut) = soldeMaximal(historiques, lireMontant(prevues.text.toString()) ?: 0L)
            calcul.text = if (historiques.isEmpty()) "Le calcul apparaîtra après le premier mois de dépenses."
            else "Entre ${ecrireMontant(bas)} et ${ecrireMontant(haut)} FC (moyenne de ${historiques.size} mois). Le collège choisit."
        }
        prevues.addTextChangedListener(apres { recalculer() }); recalculer()
        button(lim, "Document du solde maximal (PDF à signer)", false, 8) {
            val v = lireMontant(max.text.toString()) ?: 0L
            if (v <= 0) toast("Saisissez d'abord le solde maximal choisi.") else exporterSoldeMaximal(v)
        }
        button(lim, "Accord du détenteur de la caisse (PDF à signer)", false, 6) { exporterAccord(detenteur(), suppleant()) }

        val dep = card(c, 12)
        text(dep, "Soldes de départ", 16f, true)
        val d = r.optJSONObject("depart") ?: JSONObject()
        val moisD = d.optString("mois").ifBlank { m }
        if (editer && d.optString("mois").isBlank()) monthBar(dep) { reglagesComptesScreen() }
        text(dep, "Argent présent au début de ${nomMois(moisD)}.", 12.5f, color = grey, top = 2)
        val fige = db.all("comptes").any { it.optString("type") == "mois" && it.getJSONObject("donnees").optString("clos") == "true" }
        val champs = DEVISES.map { (code, nom) ->
            val o = d.optJSONObject(code) ?: JSONObject()
            Triple(code, montantField(dep, "Caisse · $nom", o.optLong("caisse")), montantField(dep, "Fonds confiés · $nom", o.optLong("confies")))
        }
        if (fige) {
            champs.forEach { it.second.isEnabled = false; it.third.isEnabled = false }
            text(dep, "Figés : un mois est déjà clôturé.", 12f, color = grey, top = 4)
        }

        if (!editer) {
            max.isEnabled = false; plafond.isEnabled = false; prevues.isEnabled = false
            champs.forEach { it.second.isEnabled = false; it.third.isEnabled = false }
            text(c, "Seuls l'administrateur et le secrétaire modifient ces réglages.", 13f, color = grey, top = 10)
        } else setAction("Enregistrer") {
            val precedent = trimestreDe(java.time.YearMonth.parse(trimestreDe(m).first).minusMonths(1).toString()).first
            val dernier = db.get("comptes", reunionId(s.assembleeId, precedent, "audit"))?.optJSONObject("donnees")?.optString("auditeur")
            val erreur = erreurRoles(prepose(), detenteur(), suppleant(), auditeur(), secretaire(), dernier)
            if (erreur != null) { toast(erreur); return@setAction }
            val vMax = montant(max) ?: return@setAction
            val vPlafond = montant(plafond) ?: return@setAction
            r.put("prepose", prepose()).put("detenteur", detenteur()).put("suppleant", suppleant())
                .put("auditeur", auditeur()).put("secretaire", secretaire()).put("solde_max", vMax).put("plafond", vPlafond)
                .put("ajustement", montant(prevues, true) ?: return@setAction)
            val resolutions = r.optJSONObject("resolutions") ?: JSONObject()
            if (resol != null) {
                val v = montant(resol) ?: return@setAction
                resolutions.put("$annee-09", v)
            }
            r.put("resolutions", resolutions)
            if (!fige) {
                val n = JSONObject().put("mois", moisD)
                for ((code, caisse, confies) in champs) {
                    n.put(code, JSONObject().put("caisse", montant(caisse) ?: return@setAction).put("confies", montant(confies) ?: return@setAction))
                }
                r.put("depart", n)
            }
            enregistrerCompte(idReglages(), "reglages", "$moisD-01", r)
            brouillons.enregistre()
            ok()
            comptesScreen()
        }
        if (editer) brouillons.garder("reglagescomptes", route("reglagescomptes", "mois" to moisCourant), c)
    }
}

// ------------------------------------------------------------------ brouillons

internal fun MainActivity.rouvrirComptes(r: JSONObject) {
    if (!accesComptes()) return
    if (r.str("devise").isNotBlank()) devise = r.str("devise")
    val id = r.str("id")
    when (r.str("e")) {
        "operation" -> if (id.isBlank() || db.get("comptes", id)?.takeIf { it.isNull("deleted_at") } != null)
            operationScreen(id.ifBlank { null }, r.str("type"))
        "finmois" -> finMoisScreen()
        "s30" -> s30Screen()
        "audit" -> auditScreen()
        "reglagescomptes" -> reglagesComptesScreen()
        "passation" -> passationScreen()
    }
}

// ------------------------------------------------------------------ PDF

private fun pdfM(c: Long) = if (c == 0L) "" else ecrireMontant(c).replace(' ', '\u00A0')
private fun pdfZ(c: Long) = ecrireMontant(c).replace(' ', '\u00A0')

private fun MainActivity.assembleeTitre() = s.assembleeNom + (if (s.aVille.isNotBlank()) ", ${s.aVille}" else "")

private fun MainActivity.exporterS24(o: Op, d: JSONObject) {
    val b = PdfBuilder()
    b.header("S-24", "Justificatif d'opération", "${assembleeTitre()} · ${jjmmaaaa(o.date)} · ${symbole()}")
    b.checks(listOf(
        "Offrande" to (o.type == OFFRANDE || o.type == RECETTE),
        "Paiement" to (o.type in listOf(PAIEMENT, FILIALE, CONFIER)),
        "Versement en caisse" to (o.type == VERSEMENT),
        "Avance en espèces" to (o.type == AVANCE)
    ))
    b.table(listOf("Libellé", "Code", "Montant"),
        o.lignes.map { listOf(it.libelle, it.code, pdfZ(it.c)) } + listOf(listOf("TOTAL", "", pdfZ(o.total))), listOf(5f, 1f, 2f), true)
    val benef = d.optString("beneficiaire")
    if (benef.isNotBlank()) b.line("Bénéficiaire", benef)
    if (o.reference.isNotBlank()) b.line("Référence", o.reference)
    b.signatures("Rempli par : ${d.optString("rempli_par")}", "Vérifié par : ${d.optString("verifie_par")}")
    if (o.type == REGULARISATION) b.signatures("Secrétaire", "Coordinateur du collège des anciens")
    if (o.type == REGULARISATION) b.signatures("Préposé aux comptes", "")
    if (o.type == PAIEMENT) b.signatures("Approbation du coordinateur (initiales)", "")
    sharePdf(b, "S-24 ${o.date} ${TYPES[o.type]}")
}

private fun MainActivity.pdfS26(b: PdfBuilder, m: String) {
    val ops = operations()
    val t = totauxS26(ops, m)
    val avant = soldesDebut(depart(), ops, m)
    val fin = soldesFin(depart(), ops, m)
    b.footer = "S-26 · ${assembleeTitre()}"
    b.header("S-26", "Feuille de comptes", "${assembleeTitre()} · ${nomMois(m)} · ${symbole()}")
    val lignes = rangees(ops.filter { it.mois == m }).map {
        listOf(it.date.takeLast(2), if (it.detail) "   ${it.libelle} [${pdfZ(it.montantDetail)}]" else it.libelle, it.code,
            pdfM(it.k.encE), pdfM(it.k.encS), pdfM(it.k.cpE), pdfM(it.k.cpS), pdfM(it.k.auE), pdfM(it.k.auS))
    }
    b.table(listOf("Date", "Libellé", "CO", "Enc. entrées", "Enc. sorties", "Caisse entrées", "Caisse sorties", "Confiés entrées", "Confiés sorties"),
        lignes + listOf(listOf("", "TOTAUX DES COLONNES", "", pdfZ(t.encE), pdfZ(t.encS), pdfZ(t.cpE), pdfZ(t.cpS), pdfZ(t.auE), pdfZ(t.auS))),
        listOf(1.3f, 6f, 1f, 2f, 2f, 2f, 2f, 2f, 2f), true)
    b.section("Rapprochement du compte principal (caisse)")
    val dm = donneesMois(m)
    val avances = avancesNonSoldees(ops, m)
    val especes = if (dm.has("especes_$devise")) dm.optLong("especes_$devise") else null
    val nc = dm.optLong("noncompta_$devise")
    b.line("1. Espèces dans la caisse", especes?.let { pdfZ(it) } ?: "")
    b.line("2. Paiements effectués non encore comptabilisés", pdfZ(nc))
    b.line("3. Avances en espèces non soldées", pdfZ(avances))
    b.line("4. Solde de caisse rapproché (lignes 1 à 3)", especes?.let { pdfZ(it + nc + avances) } ?: "")
    b.section("Résumé de la feuille de comptes")
    b.table(listOf("", "Solde précédent", "Entrées", "Sorties", "Solde final"), listOf(
        listOf("Encaissements", pdfZ(avant.enc), pdfZ(t.encE), pdfZ(t.encS), pdfZ(fin.enc)),
        listOf("Compte principal", pdfZ(avant.caisse), pdfZ(t.cpE), pdfZ(t.cpS), pdfZ(fin.caisse)),
        listOf("Fonds confiés", pdfZ(avant.confies), pdfZ(t.auE), pdfZ(t.auS), pdfZ(fin.confies))
    ), listOf(2.5f, 1.5f, 1.5f, 1.5f, 1.5f))
    b.line("Total de tous les fonds", pdfZ(fin.total))
}

private fun MainActivity.pdfTo62(b: PdfBuilder, m: String) {
    val t = to62(operations(), m)
    val dm = donneesMois(m)
    b.footer = "TO-62 · ${assembleeTitre()}"
    b.header("TO-62", "Relevé de transfert de fonds", "${assembleeTitre()} · ${nomMois(m)} · ${symbole()}")
    b.line("Œuvre mondiale (boîtes à offrandes)", pdfZ(t.boites))
    b.line("Œuvre mondiale (résolution)", pdfZ(t.resolution))
    b.line("Versement pour les frais de l'assemblée", pdfZ(t.assemblee))
    b.line("Autres catégories JW Hub", pdfZ(t.autres))
    b.line("Total des offrandes et versements", pdfZ(t.total))
    b.line("Envoi de fonds confiés", pdfZ(t.confies))
    b.line("TOTAL DES FONDS ENVOYÉS", pdfZ(t.envoye))
    b.line("Demande de réemploi de fonds confiés", pdfZ(t.reemploi))
    b.line("Numéro de référence", dm.optString("reference_$devise"))
    b.line("Confirmation JW Hub", dm.optString("confirmation_$devise"))
    b.signatures("Rempli par : ${dm.optString("rempli_par")}", "Approuvé par : ${dm.optString("approuve_par")}")
}

private fun MainActivity.pdfS30(b: PdfBuilder, m: String) {
    val r = s30(depart(), operations(), m, total(avenir(m)))
    b.footer = "S-30 · ${assembleeTitre()}"
    b.header("S-30", "Situation des comptes (version caisse)", "${assembleeTitre()} · ${nomMois(m)} · ${symbole()}")
    b.line("Total des fonds au début du mois (a)", pdfZ(r.a))
    b.section("Encaissements")
    b.line("Offrandes pour l'assemblée locale (b)", pdfZ(r.b))
    b.line("Offrandes pour l'œuvre mondiale (c)", pdfZ(r.c))
    if (r.autresRecus != 0L) b.line("Autres sommes reçues", pdfZ(r.autresRecus))
    b.line("Total des encaissements (d)", pdfZ(r.d))
    b.section("Dépenses")
    for ((cle, v) in r.depenses) b.line(libelleDepense(cle), pdfZ(v))
    b.line("Total des dépenses de l'assemblée (e)", pdfZ(r.e))
    b.line("Offrandes pour l'œuvre mondiale envoyées (f)", pdfZ(r.f))
    b.line("Total des dépenses (g)", pdfZ(r.g))
    b.line("Excédent (déficit) (h)", pdfZ(r.h))
    b.line("Total des fonds à la fin du mois (i)", pdfZ(r.i))
    b.section("Dépenses importantes à venir")
    val av = avenir(m)
    for (x in 0 until av.length()) b.line(av.getJSONObject(x).optString("libelle"), pdfZ(av.getJSONObject(x).optLong("montant")))
    b.line("Total (j)", pdfZ(r.j))
    b.line("Solde disponible à la fin du mois (k)", pdfZ(r.k))
    b.section("Communication à lire à l'assemblée")
    b.text(communication(m, r))
    b.signatures("Préposé aux comptes", "Vérifié par le secrétaire")
}

private fun MainActivity.pdfS25c(b: PdfBuilder, debut: String, finT: String, d: JSONObject) {
    val rep = d.optJSONObject("reponses") ?: JSONObject()
    b.footer = "S-25c · ${assembleeTitre()}"
    b.header("S-25c", "Rapport d'audit (version caisse)", "${assembleeTitre()} · ${nomMois(debut)} à ${nomMois(finT)}")
    b.line("Date de l'audit", jjmmaaaa(d.optString("date")))
    b.line("Auditeur", nomDe(d.optString("auditeur")))
    val parties = mapOf(0 to "Vérification des encaissements", 4 to "Vérification des dépenses", 12 to "Vérification du compte principal",
        15 to "Vérification du compte secondaire", 18 to "Examen des procédures générales")
    var debutPartie = 0
    for (p in parties.keys.sorted()) {
        debutPartie = p
        val suivante = parties.keys.sorted().firstOrNull { it > p } ?: QUESTIONS.size
        b.section(parties[p]!!)
        b.table(listOf("Question", "Réponse"), (debutPartie until suivante).map { listOf(QUESTIONS[it], rep.optString("$it")) }, listOf(8f, 1.3f))
    }
    b.text("Remarques : " + d.optString("remarques"))
    b.signatures("Auditeur", "Secrétaire et préposé aux comptes")
}
