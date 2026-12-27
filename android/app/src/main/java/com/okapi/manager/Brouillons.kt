package com.okapi.manager

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject

/** Une valeur saisie qui n'est pas un champ à l'écran (la photo, par exemple). */
class Saisie(val cle: String, val lire: () -> String, val ecrire: (String) -> Unit)

/**
 * Brouillons : tout ce qui est saisi et pas encore enregistré est gardé sur le téléphone,
 * revient à la réouverture, et s'efface avec « Enregistrer ».
 */
class Brouillons(private val act: MainActivity) {
    private val prefs = act.getSharedPreferences("brouillons", Context.MODE_PRIVATE)

    private class Formulaire(
        val cle: String, val route: JSONObject, val nouveau: Boolean, val champs: List<Saisie>,
        var base: Map<String, String>, var bandeau: View? = null
    )

    private var ecran: Formulaire? = null
    private var dialogue: Formulaire? = null
    private var precedent: Pair<String, Boolean>? = null   // clé et bandeau de l'écran qu'on vient de quitter

    /**
     * Suit tous les champs contenus dans [racine] (à appeler une fois le formulaire construit,
     * valeurs initiales posées) et y remet le brouillon s'il y en a un.
     * [sauf] : libellés des listes qui servent à naviguer et non à saisir.
     */
    fun garder(
        cle: String, route: JSONObject, racine: LinearLayout, nouveau: Boolean = false,
        dansDialogue: Boolean = false, sauf: Set<String> = emptySet(), autres: List<Saisie> = emptyList()
    ) {
        val champs = ArrayList<Saisie>()
        val vues = HashMap<String, View>()
        val vus = HashMap<String, Int>()
        fun ajouter(libelle: String, v: View, lire: () -> String, ecrire: (String) -> Unit) {
            val n = vus.getOrDefault(libelle, 0)
            vus[libelle] = n + 1
            champs.add(Saisie("$libelle#$n", lire, ecrire))
            vues["$libelle#$n"] = v
        }
        fun parcourir(v: View, indice: String) {
            when (v) {
                is TextInputLayout -> {
                    val h = v.hint?.toString().orEmpty()
                    for (i in 0 until v.childCount) parcourir(v.getChildAt(i), h)
                }
                is Spinner -> {
                    val titre = (v as? SheetSpinner)?.titre.orEmpty()
                    if (titre !in sauf || titre.isEmpty()) suivreListe(v, titre, ::ajouter)
                }
                is CompoundButton -> {
                    v.setOnClickListener { capturer() }
                    ajouter(v.text.toString(), v, { v.isChecked.toString() }, { v.isChecked = it == "true" })
                }
                is EditText -> {
                    if (v.inputType and InputType.TYPE_MASK_VARIATION == InputType.TYPE_TEXT_VARIATION_PASSWORD) return
                    val date = v.inputType == InputType.TYPE_NULL
                    if (date) ajouter(indice, v, { v.isoDate() }, { v.tag = it; v.setText(jjmmaaaa(it)) })
                    else ajouter(indice, v, { v.text.toString() }, { v.setText(it) })
                    v.addTextChangedListener(object : TextWatcher {
                        override fun afterTextChanged(e: Editable?) = capturer()
                        override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                        override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                    })
                }
                is ViewGroup -> for (i in 0 until v.childCount) parcourir(v.getChildAt(i), indice)
            }
        }
        parcourir(racine, "")
        champs.addAll(autres)

        val f = Formulaire(cle, route, nouveau, champs, champs.associate { it.cle to it.lire() })
        var repris = 0
        val garde = prefs.getString("b:$cle", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (garde != null) for (c in champs) {
            val paire = garde.optJSONArray(c.cle) ?: continue
            val avant = paire.getString(0)
            val saisi = paire.getString(1)
            val actuel = f.base.getValue(c.cle)
            // Fiche existante : on ne remet une valeur que si elle n'a pas changé entre-temps (synchronisation).
            if (saisi == actuel || (!nouveau && avant != actuel)) continue
            c.ecrire(saisi)
            vues[c.cle]?.let { ouvrirSection(it) }
            repris++
        }
        val meme = if (dansDialogue) null else precedent?.takeIf { it.first == cle }
        if (!dansDialogue) precedent = null
        if (repris > 0 && (meme == null || meme.second)) f.bandeau = bandeau(racine, f)
        if (dansDialogue) dialogue = f else ecran = f
        capturer()
    }

    private fun suivreListe(sp: Spinner, titre: String, ajouter: (String, View, () -> String, (String) -> Unit) -> Unit) {
        fun texte(i: Int) = sp.adapter?.getItem(i)?.toString().orEmpty()
        ajouter(titre, sp, { "${sp.selectedItemPosition}\t${texte(sp.selectedItemPosition.coerceAtLeast(0))}" }, { v ->
            val pos = v.substringBefore('\t').toIntOrNull() ?: 0
            val nom = v.substringAfter('\t')
            val n = sp.adapter?.count ?: 0
            // La liste a pu changer : on retrouve le choix par son texte.
            val i = if (pos in 0 until n && texte(pos) == nom) pos else (0 until n).firstOrNull { texte(it) == nom } ?: -1
            if (i >= 0) sp.setSelection(i)
        })
        val avant = sp.onItemSelectedListener
        sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                avant?.onItemSelected(p, v, pos, id)
                capturer()
            }
            override fun onNothingSelected(p: AdapterView<*>?) { avant?.onNothingSelected(p) }
        }
    }

    private fun ouvrirSection(v: View) {
        var p = v.parent
        while (p is View) {
            val fleche = p.getTag(R.id.fleche_section) as? TextView
            if (fleche != null && p.visibility != View.VISIBLE) { p.visibility = View.VISIBLE; fleche.text = "⌃" }
            p = (p as View).parent
        }
    }

    private fun bandeau(racine: LinearLayout, f: Formulaire): View {
        val boite = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        racine.addView(boite, 0)
        val k = act.card(boite, 0)
        k.background = act.bg(Ui.AMBER_L, 14)
        act.text(k, "Saisie non enregistrée retrouvée. Vérifiez puis enregistrez.", 14f, color = Ui.AMBER_T)
        act.button(k, "Effacer cette saisie", false, 8) {
            for (c in f.champs) f.base[c.cle]?.let { c.ecrire(it) }
            enregistre()
        }
        return boite
    }

    private fun modifie(f: Formulaire) = f.champs.any { it.lire() != f.base[it.cle] }

    private fun ecrireBrouillon(f: Formulaire) {
        if (!modifie(f)) { prefs.edit().remove("b:${f.cle}").apply(); return }
        val o = JSONObject()
        for (c in f.champs) {
            val v = c.lire()
            val b = f.base[c.cle] ?: continue
            if (f.nouveau || v != b) o.put(c.cle, JSONArray().put(b).put(v))
        }
        prefs.edit().putString("b:${f.cle}", o.toString()).apply()
    }

    private fun majRoute() {
        val f = listOfNotNull(dialogue, ecran).firstOrNull { modifie(it) }
        prefs.edit().apply { if (f == null) remove("route") else putString("route", f.route.toString()) }.apply()
    }

    /** Écrit les saisies en cours. */
    fun capturer() {
        if (ecran == null && dialogue == null) return
        ecran?.let { ecrireBrouillon(it) }
        dialogue?.let { ecrireBrouillon(it) }
        majRoute()
    }

    /** L'écran va être remplacé : le brouillon reste, mais l'application n'y reviendra pas d'elle-même. */
    fun quitterEcran() {
        val f = ecran
        precedent = null
        if (f == null) return
        ecrireBrouillon(f)
        precedent = f.cle to (f.bandeau != null)
        ecran = null
        majRoute()
    }

    fun fermerDialogue() {
        val f = dialogue ?: return
        ecrireBrouillon(f)
        dialogue = null
        majRoute()
    }

    /** Ce qui est à l'écran est enregistré (ou abandonné) : le brouillon disparaît. */
    fun enregistre() {
        val f = dialogue ?: ecran ?: return
        f.base = f.champs.associate { it.cle to it.lire() }
        f.bandeau?.let { (it.parent as? ViewGroup)?.removeView(it) }
        f.bandeau = null
        prefs.edit().remove("b:${f.cle}").apply()
        majRoute()
    }

    fun effacer(cle: String) = prefs.edit().remove("b:$cle").apply()

    fun toutEffacer() {
        ecran = null; dialogue = null; precedent = null
        prefs.edit().clear().apply()
    }

    /** Formulaire à rouvrir au lancement ; retiré aussitôt pour ne jamais bloquer le démarrage. */
    fun prendreRoute(): JSONObject? {
        val r = prefs.getString("route", null) ?: return null
        prefs.edit().remove("route").commit()
        return runCatching { JSONObject(r) }.getOrNull()
    }
}

internal fun route(ecran: String, vararg valeurs: Pair<String, Any?>): JSONObject {
    val o = JSONObject().put("e", ecran)
    for ((k, v) in valeurs) if (v != null) o.put(k, v)
    return o
}

/** Au lancement : revient sur le formulaire qui était ouvert avec une saisie non enregistrée. */
internal fun MainActivity.rouvrirSaisie() {
    val r = brouillons.prendreRoute() ?: return
    fun existe(t: String, id: String) = db.get(t, id)?.takeIf { it.isNull("deleted_at") } != null
    val id = r.str("id")
    if (r.str("mois").isNotBlank()) moisCourant = r.str("mois")
    when (r.str("e")) {
        "fiche" -> if (s.canWrite() && (id.isBlank() || existe("proclamateurs", id))) ficheScreen(id.ifBlank { null })
        "rapport" -> if (s.canWriteRapports() && existe("proclamateurs", id)) {
            tab = 2
            val book = Book(db)
            val q = book.membresDu(moisCourant).filter { !book.aRapport(it.str("id"), moisCourant) }.map { it.str("id") }
            val i = q.indexOf(id)
            if (r.optBoolean("rapide") && i >= 0) quickStep(q, i) else rapportEdit(id, moisCourant, { rapportsScreen() })
        }
        "visite" -> if (existe("visites", id)) visiteScreen(id)
        "presence" -> if (s.canWrite() && (id.isBlank() || existe("presences", id))) {
            reunionsScreen()
            presenceDialog(if (id.isBlank()) null else db.get("presences", id), r.str("date").takeIf { r.has("date") },
                r.str("type").takeIf { r.has("type") }, r.str("cle").takeIf { r.has("cle") })
        }
        "changement" -> if (s.canWrite()) runCatching { java.time.LocalDate.parse(r.str("lundi")) }.getOrNull()?.let {
            reunionsScreen(); changementDialog(it)
        }
        "assemblee" -> if (s.isAdmin()) assembleeDialog()
        "groupe" -> if (s.canWrite() && (id.isBlank() || existe("groupes", id))) {
            tab = 4; reglagesScreen()
            groupDialog(if (id.isBlank()) null else db.get("groupes", id))
        }
        "nomination" -> Poste.parCode(r.str("poste"))?.let { p ->
            val g = r.str("groupe")
            if (s.canWrite() && (!p.parGroupe || existe("groupes", g))) nominationScreen(p, g)
        }
        else -> rouvrirComptes(r)
    }
}
