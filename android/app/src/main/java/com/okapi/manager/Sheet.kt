package com.okapi.manager

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import org.json.JSONObject

/** Liste déroulante qui s'ouvre en feuille depuis le bas de l'écran (sections, compteurs, coche sur le choix actif). */
class SheetSpinner(private val act: MainActivity) : Spinner(act) {
    var titre: String = ""
    var sections: Map<Int, String> = emptyMap()   // index du premier élément -> titre de section
    var badges: List<String>? = null              // compteur affiché à droite de chaque élément
    var alertes: Set<Int> = emptySet()            // éléments dont le compteur est mis en évidence

    override fun performClick(): Boolean {
        act.ouvrirFeuille(this)
        return true
    }
}

internal fun MainActivity.ouvrirFeuille(sp: SheetSpinner) {
    val n = sp.adapter?.count ?: return
    val dlg = Dialog(this)
    dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)

    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Ui.CARD)
            val r = dp(28).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        setPadding(0, dp(8), 0, dp(14))
    }
    // poignée
    root.addView(View(this).apply { background = bg(Ui.LINE, 2) }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
        gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(10)
    })
    // titre
    root.addView(TextView(this).apply {
        text = sp.titre.ifBlank { "Choisir" }; textSize = 20f; setTextColor(Ui.INK)
        setTypeface(null, Typeface.BOLD); setPadding(dp(20), dp(2), dp(20), dp(10))
    }, LinearLayout.LayoutParams(-1, -2))

    val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val sel = sp.selectedItemPosition
    for (i in 0 until n) {
        sp.sections[i]?.let { titreSection ->
            liste.addView(TextView(this).apply {
                text = titreSection.uppercase(); textSize = 12.5f; setTextColor(Ui.GREY); letterSpacing = 0.06f
                setPadding(dp(20), dp(16), dp(20), dp(8))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        val actif = i == sel
        val ligne = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(13), dp(20), dp(13))
            if (actif) setBackgroundColor(Ui.GL)
            isClickable = true
            setOnClickListener { sp.setSelection(i); dlg.dismiss() }
        }
        ligne.addView(TextView(this).apply {
            text = if (actif) "✓" else ""; textSize = 16f; setTextColor(Ui.G); setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(dp(26), -2))
        val libelle = sp.adapter.getItem(i).toString().removePrefix("★ ")
        ligne.addView(TextView(this).apply {
            text = libelle; textSize = 16.5f; setTextColor(if (actif) Ui.G else Ui.INK)
            if (actif) setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        sp.badges?.getOrNull(i)?.let { b ->
            val alerte = i in sp.alertes
            ligne.addView(TextView(this).apply {
                text = b; textSize = 14f
                setTextColor(if (alerte) Ui.AMBER_T else if (actif) Ui.G else Ui.GREY)
                if (alerte) { background = bg(Ui.AMBER_L, 10); setPadding(dp(8), dp(2), dp(8), dp(2)) }
            }, LinearLayout.LayoutParams(-2, -2))
        }
        liste.addView(ligne, LinearLayout.LayoutParams(-1, -2))
        if (i < n - 1) liste.addView(View(this).apply { setBackgroundColor(Ui.LINE) }, LinearLayout.LayoutParams(-1, 1).apply {
            leftMargin = dp(20); rightMargin = dp(20)
        })
    }

    // la feuille prend la hauteur de son contenu, au plus 75 % de l'écran
    val maxH = (resources.displayMetrics.heightPixels * 0.75).toInt()
    liste.measure(
        View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    )
    val h = minOf(liste.measuredHeight, maxH)
    val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(liste) }
    root.addView(scroll, LinearLayout.LayoutParams(-1, h))

    dlg.setContentView(root)
    dlg.setCanceledOnTouchOutside(true)
    dlg.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setGravity(Gravity.BOTTOM)
    }
    dlg.show()
}

/** Applique un filtre « Afficher » à une liste de proclamateurs (utilisé par la liste et par les compteurs). */
internal fun MainActivity.appliquerFiltre(cle: String, rows: List<JSONObject>, book: Book, ref: String): List<JSONObject> = when (cle) {
    "membres" -> rows.filter { it.str("statut") == "membre" }
    "sans_rapport" -> rows.filter { it.str("statut") == "membre" && !book.aRapport(it.str("id"), moisCourant) }
    "sans_groupe" -> rows.filter { it.str("statut") == "membre" && it.str("groupe_id").isBlank() }
    "sans_tel" -> rows.filter { it.str("statut") == "membre" && it.str("telephone").isBlank() }
    "sans_sexe" -> rows.filter { it.str("statut") == "membre" && it.str("sexe").isBlank() }
    "baptises" -> rows.filter { it.str("statut") == "membre" && it.str("date_bapteme").isNotBlank() }
    "non_baptises" -> rows.filter { it.str("statut") == "membre" && it.str("date_bapteme").isBlank() }
    "anciens" -> rows.filter { it.str("statut") == "membre" && it.str("privilege") == "ancien" }
    "assistants" -> rows.filter { it.str("statut") == "membre" && it.str("privilege") == "assistant_ministeriel" }
    "perm" -> rows.filter { it.str("statut") == "membre" && it.str("service") == "pionnier_permanent" }
    "inactifs" -> rows.filter { it.str("statut") == "membre" && !book.actifSixMois(it.str("id"), ref) }
    "hommes" -> rows.filter { it.str("statut") == "membre" && it.str("sexe") == "M" }
    "femmes" -> rows.filter { it.str("statut") == "membre" && it.str("sexe") == "F" }
    "deplaces" -> rows.filter { it.str("statut") == "deplace" }
    "decedes" -> rows.filter { it.str("statut") == "decede" }
    else -> rows
}
