package com.okapi.manager

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.Calendar

// ====================================================================== éléments communs

internal fun MainActivity.kpi(
    c: LinearLayout, items: List<Pair<String, String>>,
    compact: Boolean = false, top: Int = 10, clicks: Map<Int, () -> Unit> = emptyMap(), couleurs: List<Int> = emptyList()
) {
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    for ((i, pair) in items.withIndex()) {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.VERTICAL
        k.gravity = Gravity.CENTER_VERTICAL
        k.background = bg(Ui.CARD, 18, Ui.LINE)
        k.minimumHeight = dp(80)
        k.setPadding(dp(12), dp(12), dp(10), dp(12))
        k.addView(TextView(this).apply { text = pair.second; textSize = if (compact) 24f else 28f; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(couleurs.getOrNull(i) ?: Ui.INK) })
        k.addView(TextView(this).apply { text = pair.first; textSize = 13f; setTextColor(Ui.GREY) })
        clicks[i]?.let { act -> k.setOnClickListener { haptic(k); act() } }
        val lp = LinearLayout.LayoutParams(0, -1, 1f)
        if (i > 0) lp.leftMargin = dp(8)
        row.addView(k, lp)
    }
    c.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
}

/** Raccourcis du tableau de bord : une icône et un mot par carte. */
internal fun MainActivity.tuiles(c: LinearLayout, items: List<Triple<String, String, () -> Unit>>) {
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    for ((i, item) in items.withIndex()) {
        val k = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = bg(Ui.CARD, 18, Ui.LINE); minimumHeight = dp(80)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setOnClickListener { haptic(this); item.third() }
        }
        k.addView(TextView(this).apply { text = item.first; textSize = 22f; gravity = Gravity.CENTER })
        k.addView(TextView(this).apply { text = item.second; textSize = 13f; gravity = Gravity.CENTER; setTextColor(Ui.INK); setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)) })
        row.addView(k, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) leftMargin = dp(8) })
    }
    c.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
}

internal fun MainActivity.chip(p: LinearLayout, label: String, bgc: Int, fg: Int) {
    val v = TextView(this)
    v.text = label; v.textSize = 12.5f; v.setTextColor(fg)
    v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
    v.background = bg(bgc, 20)
    v.setPadding(dp(9), dp(3), dp(9), dp(3))
    p.addView(v, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(6) })
}

/** Photo de la personne, ou ses initiales sur un carré arrondi. */
internal fun MainActivity.avatar(p: JSONObject, taille: Int): TextView = TextView(this).apply {
    text = (p.str("nom").take(1) + p.str("prenom").take(1)).uppercase().ifBlank { "?" }
    textSize = taille / 3f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
    setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
    background = bg(Ui.AVATARS[Math.abs(p.str("id").hashCode()) % Ui.AVATARS.size], taille / 3)
    Photos.bitmap(p)?.let { b -> text = ""; background = Photos.round(this@avatar, b) }
}

internal fun MainActivity.personRow(
    parent: LinearLayout, p: JSONObject, sub: String, chips: List<Triple<String, Int, Int>>,
    trailing: Triple<String, Int, Int>? = null, top: Int = 8, onClick: () -> Unit
) {
    val k = card(parent, top)
    val row = LinearLayout(this)
    row.orientation = LinearLayout.HORIZONTAL
    row.gravity = Gravity.CENTER_VERTICAL
    row.addView(avatar(p, 48), LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
    val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
    col.addView(TextView(this).apply { text = nomComplet(p); textSize = 16.5f; setTextColor(Ui.INK); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) })
    if (sub.isNotBlank()) col.addView(TextView(this).apply { text = sub; textSize = 14f; setTextColor(Ui.GREY) })
    if (chips.isNotEmpty()) {
        val cr = LinearLayout(this); cr.orientation = LinearLayout.HORIZONTAL
        for (c in chips) chip(cr, c.first, c.second, c.third)
        col.addView(cr, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(5) })
    }
    row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
    if (trailing != null) {
        val tv = TextView(this).apply { text = trailing.first; textSize = 13f; setTextColor(trailing.third); background = bg(trailing.second, 20); setPadding(dp(10), dp(4), dp(10), dp(4))
            setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)) }
        row.addView(tv)
    } else row.addView(TextView(this).apply { text = "›"; textSize = 24f; setTextColor(Ui.GREY) })
    k.addView(row)
    k.setOnClickListener { onClick() }
}

internal fun MainActivity.profilChips(o: JSONObject): List<Triple<String, Int, Int>> {
    val r = ArrayList<Triple<String, Int, Int>>()
    when (o.str("privilege")) {
        "ancien" -> r.add(Triple("Ancien", Ui.GL, Ui.G))
        "assistant_ministeriel" -> r.add(Triple("Assistant", Ui.BLUE_L, Ui.BLUE))
    }
    when (o.str("service")) {
        "pionnier_permanent" -> r.add(Triple("Pionnier permanent", Ui.AMBER_L, Ui.AMBER_T))
    }
    if (o.str("statut") == "deplace") r.add(Triple("Déplacé", Ui.SOFT, Ui.GREY))
    if (o.str("statut") == "decede") r.add(Triple("Décédé", Ui.SOFT, Ui.GREY))
    return r
}

internal fun MainActivity.yearBar(c: LinearLayout, year: Int, onChange: (Int) -> Unit) {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    val prev = TextView(this).apply { text = "◀"; textSize = 22f; setPadding(dp(14), dp(8), dp(14), dp(8)); setTextColor(green) }
    val next = TextView(this).apply { text = "▶"; textSize = 22f; setPadding(dp(14), dp(8), dp(14), dp(8)); setTextColor(green) }
    val label = TextView(this).apply {
        text = "Année de service ${anneeLabel(year)}"; textSize = 16f; gravity = Gravity.CENTER
        setTypeface(null, Typeface.BOLD); setTextColor(ink)
    }
    prev.setOnClickListener { onChange(year - 1) }
    next.setOnClickListener { onChange(year + 1) }
    r.addView(prev); r.addView(label, LinearLayout.LayoutParams(0, -2, 1f)); r.addView(next)
    c.addView(r, LinearLayout.LayoutParams(-1, -2))
}

internal fun MainActivity.tableRow(parent: LinearLayout, cells: List<String>, weights: List<Float>, bold: Boolean, shade: Boolean = false) {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    if (shade) r.setBackgroundColor(Ui.GL)
    r.setPadding(dp(8), dp(9), dp(8), dp(9))
    for ((i, t) in cells.withIndex()) {
        val tv = TextView(this)
        tv.text = t; tv.textSize = 13.5f; tv.setTextColor(ink)
        if (bold) tv.setTypeface(null, Typeface.BOLD)
        if (i > 0) tv.gravity = Gravity.CENTER
        r.addView(tv, LinearLayout.LayoutParams(0, -2, weights[i]))
    }
    parent.addView(r, LinearLayout.LayoutParams(-1, -2))
}

internal fun MainActivity.chartCard(c: LinearLayout, title: String, sub: String? = null, chart: View) {
    val k = card(c, 10)
    text(k, title, 15f, true)
    if (sub != null) text(k, sub, 12f, color = grey, top = 2)
    k.addView(chart, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
}

internal var anneeReunions = serviceYearStart(currentMonthIso())
internal var anneeS10 = serviceYearStart(currentMonthIso())

// ====================================================================== tableau de bord

internal fun MainActivity.dashboardScreen() {
    tab = 0
    screen("Tableau de bord", null, refresh = { if (titleView.text == "Tableau de bord" && s.assembleeId.isNotEmpty()) home() }) { c ->
        val up = pendingUpdate
        if (up != null && up.first > versionCode()) {
            val k = card(c, 0)
            k.background = bg(Ui.AMBER_L, 14, Color.parseColor("#E8C766"))
            text(k, "Mise à jour disponible (version 1.${up.first})", 15f, true)
            button(k, "Mettre à jour maintenant", true, 8) { downloadUpdate(up.second) }
        }
        carteConflits(c)
        carteControle(c)
        monthBar(c) { dashboardScreen() }
        val book = Book(db)
        val m = moisCourant
        val start = serviceYearStart(m)
        val membres = book.membresDu(m)
        val participants = membres.count { book.participe(it.str("id"), m) }
        val remis = membres.count { book.aRapport(it.str("id"), m) }
        val one = book.s1(m)
        val inactifs = membres.size - one.actifs
        val taux = if (membres.isEmpty()) 0 else participants * 100 / membres.size

        val pctRecus = if (membres.isEmpty()) 0 else remis * 100 / membres.size
        val hero = LinearLayout(this)
        hero.orientation = LinearLayout.VERTICAL
        hero.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#0A2F6E"), Color.parseColor("#1559BC"))).apply { cornerRadius = dp(24).toFloat() }
        hero.setPadding(dp(18), dp(18), dp(18), dp(18))
        val haut = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        haut.addView(Ring(this, pctRecus, Color.parseColor("#F5B942"), Color.parseColor("#33FFFFFF"), "reçus", Color.WHITE))
        val hc = LinearLayout(this); hc.orientation = LinearLayout.VERTICAL
        hc.addView(TextView(this).apply { text = "Rapports de ${Labels.moisLong(m).lowercase()}"; textSize = 14f; setTextColor(Color.parseColor("#D3E2FB")) })
        hc.addView(TextView(this).apply { text = "$remis sur ${membres.size}"; textSize = 30f; setTextColor(Color.WHITE); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) })
        hc.addView(TextView(this).apply {
            text = if (membres.size - remis == 0) "Tous les rapports sont reçus" else "${membres.size - remis} à recevoir"
            textSize = 15f; setTextColor(if (membres.size - remis == 0) Color.parseColor("#BFE8D4") else Color.parseColor("#FFDB94"))
        })
        haut.addView(hc, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(16) })
        hero.addView(haut)
        val versRapports = button(hero, if (s.canWriteRapports()) "Saisir les rapports" else "Voir les rapports", true, 14) { rapportsScreen() }
        versRapports.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        versRapports.setTextColor(Color.parseColor("#0A2F6E"))
        c.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val raccourcis = mutableListOf<Triple<String, String, () -> Unit>>(Triple("🔍", "Rechercher") { rechercheScreen() })
        if (accesComptes()) raccourcis.add(Triple("💰", "Comptes") { comptesScreen() })
        raccourcis.add(Triple("📅", "Assistance") { reunionsScreen() })
        raccourcis.add(Triple("📌", "Nominations") { nominationsScreen() })
        // À quatre, deux rangées : « Nominations » ne tient pas sur un quart d'écran.
        for (rangee in raccourcis.chunked(if (raccourcis.size > 3) 2 else 3)) tuiles(c, rangee)
        LinearLayout(this).also { zone ->
            zone.orientation = LinearLayout.VERTICAL
            c.addView(zone, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            carteAssistanceEnRetard(zone)
        }

        fun rubrique(t: String) = text(c, t, 17f, true, Ui.INK, 18)
        rubrique("Effectifs")
        kpi(c, listOf("Actifs" to "${one.actifs}", "Inactifs (6 mois)" to "$inactifs", "Participation" to "$taux %"), true, 8,
            couleurs = listOf(Ui.G, Ui.AMBER_T, Ui.BLUE))
        rubrique("Proclamateurs")
        kpi(c, listOf("Fiches" to "${one.procFiches}", "Heures" to "—", "Cours bibliques" to "${one.procCours}"), true, 8)
        rubrique("Pionniers auxiliaires")
        kpi(c, listOf("Fiches" to "${one.auxFiches}", "Heures" to fmtNum(one.auxHeures), "Cours bibliques" to "${one.auxCours}"), true, 8)
        rubrique("Pionniers permanents")
        kpi(c, listOf("Fiches" to "${one.permFiches}", "Heures" to fmtNum(one.permHeures), "Cours bibliques" to "${one.permCours}"), true, 8)
        val mw = book.moyenneReunion(m, "weekend")
        val ms = book.moyenneReunion(m, "semaine")
        rubrique("Assistance aux réunions")
        kpi(c, listOf("Week-end" to (mw?.toString() ?: "—"), "Semaine" to (ms?.toString() ?: "—"), "Saisir" to "+"), true, 8,
            mapOf(2 to { reunionsScreen() }), couleurs = listOf(Ui.G, Ui.G, Ui.G))

        val serie = book.serie(start)
        val labels = serie.map { shortMonth(it.mois) }
        val vert = Ui.G
        val brun = Ui.AMBER
        val sable = Ui.BLUE
        text(c, "Année de service ${anneeLabel(start)}", 17f, true, green, 22)
        chartCard(c, "Proclamateurs ayant participé", "par mois",
            BarChart(this, labels, listOf(serie.map { it.participants.toFloat() }), listOf(vert)))
        chartCard(c, "Cours bibliques", "par mois",
            BarChart(this, labels, listOf(serie.map { it.cours.toFloat() }), listOf(brun)))
        chartCard(c, "Heures de prédication", "pionniers, par mois",
            BarChart(this, labels, listOf(serie.map { it.heures.toFloat() }), listOf(sable)))
        chartCard(c, "Assistance moyenne aux réunions", "par mois",
            BarChart(this, labels,
                listOf(serie.map { it.moySemaine?.toFloat() }, serie.map { it.moyWeekend?.toFloat() }),
                listOf(vert, brun), listOf("Semaine", "Week-end")))

        // Listes de suivi
        val sans = membres.filter { !book.aRapport(it.str("id"), m) }
        val recus = membres.filter { book.aRapport(it.str("id"), m) }
        val kr = card(c, 14)
        text(kr, "Rapports reçus en ${Labels.moisLong(m).lowercase()} (${recus.size} / ${membres.size})", 15f, true)
        if (recus.isEmpty()) text(kr, "Aucun rapport pour l'instant.", 13f, color = grey, top = 4)
        for (p in recus) {
            val pid = p.str("id")
            val r = book.rapport(pid, m)
            val det = if (!book.participe(pid, m)) "n'a pas participé" else
                listOfNotNull("a participé", r?.optInt("cours_bibliques")?.takeIf { it > 0 }?.let { "$it cours" },
                    r?.optDouble("heures", 0.0)?.takeIf { it > 0 }?.let { "${fmtNum(it)} h" }).joinToString(" · ")
            val tv = text(kr, "✓ ${nomComplet(p)} — $det", 14f, top = 6)
            tv.setOnClickListener { rapportEdit(pid, m, { dashboardScreen() }) }
        }
        val k1 = card(c, 10)
        text(k1, "Sans rapport en ${Labels.moisLong(m).lowercase()} (${sans.size})", 15f, true)
        if (sans.isEmpty()) text(k1, "Tous les rapports sont saisis.", 13f, color = grey, top = 4)
        for (p in sans) {
            val t = text(k1, "• " + nomComplet(p), 14f, top = 6)
            t.setOnClickListener { rapportEdit(p.str("id"), m, { dashboardScreen() }) }
        }
        if (sans.isNotEmpty() && s.canWrite()) button(k1, "Envoyer un rappel (message)", false, 10) { partagerRappel(sans) }
        carteEcheances(c)
        carteAlertes(c, book, m)
        carteAnniversaires(c)
        val irr = book.irreguliers(start, m)
        val k2 = card(c, 10)
        text(k2, "À encourager : participation irrégulière (${irr.size})", 15f, true)
        text(k2, "Moins de 60 % des mois écoulés de l'année de service.", 12f, color = grey, top = 2)
        if (irr.isEmpty()) text(k2, "Aucun pour l'instant.", 13f, color = grey, top = 4)
        for ((p, rate) in irr) {
            val t = text(k2, "• ${nomComplet(p)} — $rate %", 14f, top = 6)
            t.setOnClickListener { ficheScreen(p.str("id")) }
        }
        val ina = book.inactifsActuels(m)
        val k3 = card(c, 10)
        text(k3, "Inactifs : aucune activité depuis 6 mois (${ina.size})", 15f, true)
        if (ina.isEmpty()) text(k3, "Aucun.", 13f, color = grey, top = 4)
        for (p in ina) {
            val t = text(k3, "• " + nomComplet(p), 14f, top = 6)
            t.setOnClickListener { ficheScreen(p.str("id")) }
        }

        // Grille d'activité de chaque proclamateur
        text(c, "Suivi de chaque proclamateur", 17f, true, green, 22)
        val ref = currentMonthIso()
        val months = serviceMonths(start)
        val rows = membres.map { p ->
            val pid = p.str("id")
            nomCourt(p) to months.map { mo ->
                when {
                    book.participe(pid, mo) -> 2
                    book.aRapport(pid, mo) -> 1
                    mo <= ref -> 0
                    else -> -1
                }
            }
        }
        val kg = card(c, 8)
        text(kg, "Septembre à août · ● a participé  ● rapport sans participation  ● aucun rapport", 11.5f, color = grey)
        if (rows.isEmpty()) text(kg, "Aucun proclamateur.", 13f, color = grey, top = 6)
        else kg.addView(ActivityGrid(this, rows, months.map { shortMonth(it) }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        button(c, "Rapport mensuel S-1", false, 16) { s1Screen() }
        button(c, "Analyse annuelle S-10", false, 6) { s10Screen() }
    }
}

// ====================================================================== S-88 : assistance aux réunions (par date)

private val JOURS = listOf("dim.", "lun.", "mar.", "mer.", "jeu.", "ven.", "sam.")

/** Affichage jour/mois/année (la base garde le format AAAA-MM-JJ). */
internal fun jjmmaaaa(iso: String): String =
    if (iso.length >= 10 && iso[4] == '-') "${iso.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}" else iso

internal fun android.widget.EditText.isoDate(): String = (tag as? String) ?: ""

internal fun dateFr(iso: String): String {
    if (iso.length < 10) return iso
    val c = Calendar.getInstance()
    c.set(iso.substring(0, 4).toInt(), iso.substring(5, 7).toInt() - 1, iso.substring(8, 10).toInt())
    return "${JOURS[c.get(Calendar.DAY_OF_WEEK) - 1]} ${iso.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}"
}

internal fun MainActivity.reunionsScreen() {
    tab = 3
    screen("Assistance aux réunions", { documentsScreen() }, refresh = { if (titleView.text == "Assistance aux réunions") reunionsScreen() }) { c ->
        yearBar(c, anneeReunions) { anneeReunions = it; reunionsScreen() }
        text(c, "Choisissez la date de la réunion et indiquez l'assistance : l'application calcule le total et la moyenne de chaque mois (S-88), puis la moyenne annuelle (S-10).", 12.5f, color = grey, top = 4)
        if (s.canWrite()) button(c, "+ Enregistrer une réunion", true, 10) { presenceDialog(null) }
        saisiesObligatoires(c)
        val book = Book(db)
        val ref = currentMonthIso()
        val all = db.all("presences")
        for (m in serviceMonths(anneeReunions)) {
            val du = all.filter { it.str("date_reunion").startsWith(m.substring(0, 7)) }
            if (du.isEmpty() && m > ref) continue
            val k = card(c, 10)
            text(k, Labels.moisLong(m), 16f, true)
            for ((type, lab) in listOf("semaine" to "Réunion de semaine", "weekend" to "Réunion de week-end")) {
                val lst = du.filter { it.str("type") == type }.sortedBy { it.str("date_reunion") }
                val head = LinearLayout(this); head.orientation = LinearLayout.HORIZONTAL; head.gravity = Gravity.CENTER_VERTICAL
                head.addView(TextView(this).apply { text = lab; textSize = 13f; setTextColor(Ui.GREY) }, LinearLayout.LayoutParams(0, -2, 1f))
                val moy = book.moyenneReunion(m, type)
                if (moy != null) chip(head, "Moyenne : $moy", Ui.GL, Ui.G)
                k.addView(head, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
                if (lst.isEmpty()) text(k, "Aucune réunion enregistrée", 13f, color = grey, top = 4)
                for (p in lst) {
                    val r = text(k, "${dateFr(p.str("date_reunion"))}   ·   ${p.optInt("assistance")} personnes", 14.5f, top = 8)
                    r.setOnClickListener { presenceDialog(p) }
                }
                if (lst.isNotEmpty()) text(k, "${lst.size} réunion(s) · total ${lst.sumOf { it.optInt("assistance") }}", 12f, color = grey, top = 4)
            }
        }
        val t = book.s10(anneeReunions)
        val k = card(c, 14)
        text(k, "Assistance moyenne de l'année", 15f, true)
        text(k, "Réunion de semaine : ${t.moyenneSemaine ?: "—"}", 14f, top = 6)
        text(k, "Réunion de week-end : ${t.moyenneWeekend ?: "—"}", 14f, top = 2)
        text(k, "Somme des moyennes mensuelles divisée par 12 (reportée dans le S-10).", 12f, color = grey, top = 4)
        button(c, "Exporter le S-88 en PDF", false, 12) { avantExport { exportS88(anneeReunions) } }
    }
}

private fun MainActivity.exportS88(start: Int) {
    val book = Book(db)
    val b = PdfBuilder()
    b.footer = "Assemblée ${s.assembleeNom}"
    b.header("S-88", "RELEVÉ DE L'ASSISTANCE AUX RÉUNIONS", "Assemblée locale")
    b.fields(listOf("Assemblée" to s.assembleeNom, "Année de service" to anneeLabel(start),
        "Ville / Province" to listOf(s.aVille, s.aProvince).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" }, "Numéro de l'assemblée" to s.aNumero.ifBlank { "—" }))
    b.section("Réunion de semaine et réunion de week-end")
    val rows = ArrayList<List<String>>()
    for (m in serviceMonths(start)) {
        val a = book.reunion(m, "semaine"); val w = book.reunion(m, "weekend")
        fun cell(r: JSONObject?, t: String) = if (r == null) listOf("", "", "") else
            listOf(r.optInt("nombre_reunions").toString(), r.optInt("assistance_totale").toString(), (book.moyenneReunion(m, t) ?: "").toString())
        rows.add(listOf(Labels.moisLong(m).substringBefore(' ')) + cell(a, "semaine") + cell(w, "weekend"))
    }
    val t = book.s10(start)
    rows.add(listOf("Moyenne annuelle", "", "", (t.moyenneSemaine ?: "").toString(), "", "", (t.moyenneWeekend ?: "").toString()))
    b.table(listOf("Mois", "Sem. : réunions", "Sem. : total", "Sem. : moyenne", "W-E : réunions", "W-E : total", "W-E : moyenne"), rows,
        listOf(1.6f, 1f, 1f, 1.1f, 1f, 1f, 1.1f), boldLast = true)
    b.text("Moyenne annuelle = somme des moyennes mensuelles divisée par 12 (reportée dans le S-10).")
    sharePdf(b, "S-88 ${anneeLabel(start)}")
}

internal fun MainActivity.presenceDialog(ex: JSONObject?, dateInitiale: String? = null, typeInitial: String? = null, cle: String? = null) {
    if (!s.canWrite()) { toast("Consultation seulement."); return }
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
    val today = Calendar.getInstance().let { String.format("%04d-%02d-%02d", it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    val date = dateField(box, "Date de la réunion (touchez pour ouvrir le calendrier)", ex?.str("date_reunion") ?: dateInitiale ?: today)
    fun weekendOf(iso: String): Boolean {
        if (iso.length != 10) return false
        val c = Calendar.getInstance()
        c.set(iso.substring(0, 4).toInt(), iso.substring(5, 7).toInt() - 1, iso.substring(8, 10).toInt())
        val d = c.get(Calendar.DAY_OF_WEEK)
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY
    }
    val sp = spinner(box, "Type de réunion", listOf("Réunion de semaine", "Réunion de week-end"),
        if (ex != null) (if (ex.str("type") == "weekend") 1 else 0) else if (typeInitial != null) (if (typeInitial == "weekend") 1 else 0) else if (weekendOf(today)) 1 else 0)
    if (ex == null) date.addTextChangedListener(object : android.text.TextWatcher {
        override fun afterTextChanged(e: android.text.Editable?) { sp.setSelection(if (weekendOf(date.isoDate())) 1 else 0) }
        override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
    })
    val n = field(box, "Assistance (nombre de personnes présentes)", ex?.optInt("assistance")?.toString() ?: "", InputType.TYPE_CLASS_NUMBER)
    val b = AlertDialog.Builder(this).setTitle(if (ex == null) "Nouvelle réunion" else "Modifier la réunion")
        .setView(android.widget.ScrollView(this).apply { addView(box) })
        .setPositiveButton("Enregistrer") { _, _ ->
            val d = date.isoDate()
            val a = n.text.toString().toIntOrNull()
            if (d.length != 10 || a == null) { toast("Indiquez la date et l'assistance."); return@setPositiveButton }
            val o = ex ?: JSONObject().apply { put("id", newId()); put("assemblee_id", s.assembleeId) }
            o.put("date_reunion", d); o.put("type", if (sp.selectedItemPosition == 1) "weekend" else "semaine")
            o.put("assistance", a); o.put("deleted_at", JSONObject.NULL)
            db.save("presences", o, true)
            brouillons.enregistre()
            anneeReunions = serviceYearStart(d.substring(0, 7) + "-01")
            syncSoon(); reunionsScreen()
        }
        .setNegativeButton("Annuler") { _, _ -> brouillons.enregistre() }
    if (ex != null) b.setNeutralButton("Supprimer") { _, _ ->
        ex.put("deleted_at", nowIso()); db.save("presences", ex, true); brouillons.enregistre(); syncSoon(); reunionsScreen()
    }
    b.show().setOnDismissListener { brouillons.fermerDialogue() }
    val pid = ex?.str("id")
    brouillons.garder("presence:${pid ?: cle ?: "nouveau"}",
        route("presence", "id" to pid, "date" to dateInitiale, "type" to typeInitial, "cle" to cle),
        box, nouveau = ex == null, dansDialogue = true)
}

// ====================================================================== S-1 : rapport mensuel de l'assemblée

internal fun MainActivity.s1Screen() {
    tab = 3
    screen("Rapport S-1", { home() }, refresh = { if (titleView.text == "Rapport S-1") s1Screen() }) { c ->
        monthBar(c) { s1Screen() }
        val o = Book(db).s1(moisCourant)
        text(c, "ACTIVITÉ DE PRÉDICATION ET ASSISTANCE AUX RÉUNIONS DE L'ASSEMBLÉE LOCALE", 12.5f, true, grey, 4)
        val h = card(c, 8)
        text(h, s.assembleeNom, 15f, true)
        val loc = listOf(s.aVille, s.aProvince).filter { it.isNotBlank() }.joinToString(", ")
        text(h, (if (loc.isBlank()) "Ville et province non renseignées" else loc) +
            (if (s.aNumero.isNotBlank()) " · n° ${s.aNumero}" else ""), 13f, color = grey, top = 2)
        if (loc.isBlank() && s.isAdmin()) button(h, "Compléter les informations de l'assemblée", false, 8) { assembleeDialog() }

        val w = listOf(2.3f, 1.3f, 1.3f, 1.2f)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(Ui.CARD, 10, Ui.LINE)
        }
        c.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        tableRow(box, listOf("", "Fiches", "Cours bibliques", "Heures"), w, true, true)
        tableRow(box, listOf("Proclamateurs", "${o.procFiches}", "${o.procCours}", "—"), w, false)
        tableRow(box, listOf("Pionniers auxiliaires", "${o.auxFiches}", "${o.auxCours}", fmtNum(o.auxHeures)), w, false)
        tableRow(box, listOf("Pionniers permanents", "${o.permFiches}", "${o.permCours}", fmtNum(o.permHeures)), w, false)
        kpi(c, listOf("Proclamateurs actifs" to "${o.actifs}", "Assistance moyenne week-end" to (o.assistanceWeekend?.toString() ?: "—")))
        if (o.assistanceWeekend == null) text(c, "Saisissez l'assistance de ce mois dans « Assistance aux réunions ».", 12f, color = grey, top = 4)


        button(c, "Exporter le S-1 en PDF", true, 14) { avantExport {
            val b = PdfBuilder()
            b.footer = "Assemblée ${s.assembleeNom}"
            b.header("S-1", "ACTIVITÉ DE PRÉDICATION ET ASSISTANCE AUX RÉUNIONS", "Rapport mensuel de l'assemblée locale")
            b.fields(listOf("Assemblée" to s.assembleeNom, "Rapport de" to Labels.moisLong(moisCourant),
                "Ville / Province" to loc.ifBlank { "—" }, "Numéro de l'assemblée" to s.aNumero.ifBlank { "—" }))
            b.section("Activité de prédication")
            b.table(
                listOf("", "Nombre de fiches d'activité", "Cours bibliques", "Heures"),
                listOf(
                    listOf("Proclamateurs", "${o.procFiches}", "${o.procCours}", ""),
                    listOf("Pionniers auxiliaires", "${o.auxFiches}", "${o.auxCours}", fmtNum(o.auxHeures)),
                    listOf("Pionniers permanents", "${o.permFiches}", "${o.permCours}", fmtNum(o.permHeures))
                ), listOf(2.2f, 2f, 1.5f, 1.2f)
            )
            b.section("Assemblée")
            b.line("Proclamateurs actifs", "${o.actifs}")
            b.line("Assistance moyenne à la réunion de week-end", o.assistanceWeekend?.toString() ?: "—")
            sharePdf(b, "S-1 ${Labels.moisLong(moisCourant)}")
        } }
    }
}

// ====================================================================== S-10 : analyse annuelle

internal fun MainActivity.s10Screen() {
    tab = 3
    screen("Analyse annuelle S-10", { home() }, refresh = { if (titleView.text == "Analyse annuelle S-10") s10Screen() }) { c ->
        yearBar(c, anneeS10) { anneeS10 = it; s10Screen() }
        val t = Book(db).s10(anneeS10)
        text(c, "À saisir sur JW Hub avant le 20 septembre. Calculé d'après les S-21 et le S-88 de l'année de service (septembre à août).", 12.5f, color = grey, top = 4)
        if (anneeS10 == serviceYearStart(currentMonthIso()))
            text(c, "Année en cours : valeurs provisoires, calculées sur les mois déjà écoulés. Le rapport définitif se fait après août.", 12f, color = grey, top = 4)

        val k = card(c, 10)
        text(k, s.assembleeNom, 15f, true)
        text(k, "Assistance moyenne aux réunions", 14f, true, green, 10)
        text(k, "Réunion de week-end : ${t.moyenneWeekend ?: "—"}  (${t.moisWeekend} mois saisis)", 14f, top = 4)
        text(k, "Réunion de semaine : ${t.moyenneSemaine ?: "—"}  (${t.moisSemaine} mois saisis)", 14f, top = 2)
        if (t.moisWeekend in 1..11 || t.moisSemaine in 1..11)
            text(k, "Année incomplète : la moyenne est faite sur les mois saisis. (Assemblée créée en cours d'année : rapport pour les mois depuis sa création.)", 12f, color = grey, top = 4)
        text(k, "Somme des moyennes mensuelles du S-88 divisée par 12, arrondie à l'unité.", 12f, color = grey, top = 2)

        kpi(c, listOf("Proclamateurs actifs" to "${t.actifs}", "Proclamateurs inactifs" to "${t.inactifs}"))
        kpi(c, listOf("Redevenus actifs" to "${t.redevenus}", "Sourds (langue des signes)" to "${t.sourds}"))
        kpi(c, listOf("Aveugles" to "${t.aveugles}", "Privés de liberté" to "${t.prives}"))
        text(c, "Actifs (pionniers compris, baptisés ou non, réguliers ou irréguliers) : activité rapportée au moins une fois pendant les six derniers mois, de mars à août. Inactifs : six mois sans activité, le sixième mois tombant entre septembre et août ; ceux devenus inactifs les années précédentes et qui le sont toujours ne sont pas comptés. Redevenus actifs : inactifs qui ont de nouveau rapporté une activité dans l'année (une même personne peut être dans les deux nombres).", 12f, color = grey, top = 8)

        val tk = card(c, 12)
        text(tk, "Territoires", 14f, true, green)
        text(tk, "Nombre de territoires : " + (if (s.terrTotal >= 0) s.terrTotal.toString() else "non renseigné"), 14f, top = 6)
        text(tk, "Non travaillés pendant l'année : " + (if (s.terrNon >= 0) s.terrNon.toString() else "non renseigné"), 14f, top = 2)
        text(tk, "Accepterait des groupes de la filiale : " + (when (s.aide) { "oui" -> "Oui"; "non" -> "Non"; else -> "S.o." }), 14f, top = 2)
        text(tk, "Les territoires parcourus lors de campagnes spéciales sont considérés comme travaillés : ne pas les compter dans les territoires non travaillés.", 12f, color = grey, top = 6)
        if (s.aide == "oui") text(tk, "En cas de préjugés ou d'autres situations pouvant influencer le choix des personnes à envoyer, expliquez-les dans une lettre séparée adressée au bureau de la prédication (département pour le service).", 12f, color = grey, top = 4)
        if (s.isAdmin()) button(tk, "Modifier ces informations", false, 8) { assembleeDialog() }

        button(c, "Exporter le S-10 en PDF", true, 14) { avantExport {
            val b = PdfBuilder()
            b.footer = "Assemblée ${s.assembleeNom}"
            b.header("S-10", "RAPPORT D'ANALYSE DE L'ASSEMBLÉE LOCALE", "Année de service ${anneeLabel(anneeS10)}")
            b.fields(listOf("Numéro de l'assemblée" to s.aNumero.ifBlank { "—" },
                "Nom de l'assemblée / Ville / Dép., prov. ou État" to listOf(s.assembleeNom, s.aVille, s.aProvince).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "—" },
                "Année de service" to anneeLabel(anneeS10)))
            b.section("Assistance moyenne aux réunions")
            b.line("Assistance moyenne — réunion de week-end", t.moyenneWeekend?.toString() ?: "—")
            b.line("Assistance moyenne — réunion de semaine", t.moyenneSemaine?.toString() ?: "—")
            b.space(6f)
            b.section("Proclamateurs")
            b.line("Proclamateurs actifs", "${t.actifs}")
            b.line("Proclamateurs inactifs", "${t.inactifs}")
            b.line("Proclamateurs redevenus actifs", "${t.redevenus}")
            b.line("Proclamateurs sourds (langue des signes)", "${t.sourds}")
            b.line("Proclamateurs aveugles", "${t.aveugles}")
            b.line("Proclamateurs dans des lieux de privation de liberté", "${t.prives}")
            b.space(6f)
            b.section("Territoires")
            b.line("Nombre de territoires", if (s.terrTotal >= 0) s.terrTotal.toString() else "—")
            b.line("Territoires non travaillés (campagnes spéciales exclues)", if (s.terrNon >= 0) s.terrNon.toString() else "—")
            b.line("La filiale peut envoyer des groupes pour aider à parcourir ces territoires", when (s.aide) { "oui" -> "Oui"; "non" -> "Non"; else -> "S.o." })
            if (s.aide == "oui") { b.space(4f); b.text("Si des préjugés ou d'autres situations peuvent influencer le choix des personnes à envoyer, les expliquer dans une lettre séparée adressée au bureau de la prédication (département pour le service).") }
            b.signatures("Secrétaire", "Date")
            sharePdf(b, "S-10 ${anneeLabel(anneeS10)}")
        } }
    }
}

internal fun MainActivity.assembleeDialog() {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
    val nom = field(box, "Nom de l'assemblée", s.assembleeNom)
    val ville = field(box, "Ville", s.aVille)
    val prov = field(box, "Département, province ou État", s.aProvince)
    val num = field(box, "Numéro de l'assemblée", s.aNumero, InputType.TYPE_CLASS_TEXT)
    val tot = field(box, "Nombre de territoires", if (s.terrTotal >= 0) s.terrTotal.toString() else "", InputType.TYPE_CLASS_NUMBER)
    val non = field(box, "Territoires non travaillés dans l'année", if (s.terrNon >= 0) s.terrNon.toString() else "", InputType.TYPE_CLASS_NUMBER)
    val aideKeys = listOf("", "oui", "non")
    val sp = spinner(box, "Accepterait des groupes envoyés par la filiale", listOf("S.o.", "Oui", "Non"), aideKeys.indexOf(s.aide).coerceAtLeast(0))
    AlertDialog.Builder(this).setTitle("Informations de l'assemblée").setView(android.widget.ScrollView(this).apply { addView(box) })
        .setPositiveButton("Enregistrer") { _, _ ->
            val args = JSONObject()
                .put("p_assemblee", s.assembleeId)
                .put("p_nom", nom.text.toString().trim())
                .put("p_ville", ville.text.toString().trim())
                .put("p_province", prov.text.toString().trim())
                .put("p_numero", num.text.toString().trim())
                .put("p_territoires_total", tot.text.toString().toIntOrNull() ?: JSONObject.NULL)
                .put("p_territoires_non_travailles", non.text.toString().toIntOrNull() ?: JSONObject.NULL)
                .put("p_accepte_aide", when (aideKeys[sp.selectedItemPosition]) { "oui" -> true; "non" -> false; else -> JSONObject.NULL })
            Thread {
                try {
                    api.rpc("modifier_assemblee", args)
                    api.loadMembership()
                    runOnUiThread { brouillons.effacer("assemblee"); toast("Enregistré."); again?.invoke() }
                } catch (x: Exception) {
                    runOnUiThread { toast(x.message ?: "Connexion requise pour modifier ces informations.") }
                }
            }.start()
        }
        .setNegativeButton("Annuler") { _, _ -> brouillons.enregistre() }.show().setOnDismissListener { brouillons.fermerDialogue() }
    brouillons.garder("assemblee", route("assemblee"), box, dansDialogue = true)
}

// ====================================================================== visite du responsable de circonscription (S-61)

private val S61_PAGE1: List<Pair<String, List<Pair<String, String>>>> = listOf(
    "Coordinateur du collège des anciens" to listOf(
        "nominations" to "Noms des frères dont la nomination ou la radiation est recommandée (formulaire S-62 envoyé au moins un mois avant la visite)",
        "ordre_jour" to "Points à inclure dans l'ordre du jour de la réunion avec les anciens",
        "visites_pastorales" to "Liste de ceux que le responsable de circonscription visitera",
        "hote" to "Nom et coordonnées de l'hôte du responsable de circonscription",
        "repas" to "Noms des proclamateurs qui offriront les repas du midi",
        "page2" to "Une réponse cochée pour chaque question de la page 2 (voir plus bas)"
    ),
    "Secrétaire" to listOf(
        "s88" to "Relevés de l'assistance aux réunions (S-88)",
        "comptes" to "Dossier courant des comptes, dossier des approbations permanentes et deux derniers rapports d'audit de l'assemblée",
        "comptes_salle" to "Documents comptables du comité de gestion de la salle du Royaume (si l'assemblée est l'assemblée de correspondance)",
        "coordonnees" to "Coordonnées de tous les proclamateurs"
    ),
    "Responsable de la prédication" to listOf(
        "s13" to "Fiches Registre d'attribution des territoires (S-13)",
        "s28" to "État mensuel du stock de publications (S-28), si l'assemblée est coordinatrice pour sa langue",
        "territoires" to "Territoires variés pour la semaine (et liste des lieux de témoignage public)",
        "predication_rc" to "Liste des proclamateurs qui prêcheront avec le responsable de circonscription ou sa femme"
    )
)

private val S61_PAGE2: List<Pair<String, String>> = listOf(
    "q_jwhub_contacts" to "Les coordonnées du coordinateur du collège des anciens et du secrétaire sur JW Hub sont-elles à jour ?",
    "q_offrande" to "L'assemblée a-t-elle approuvé une résolution pour soutenir l'œuvre mondiale par une offrande mensuelle ?",
    "q_donnees_membres" to "Les données des membres sont-elles mises à jour selon les instructions sur JW Hub (S-135) ?",
    "q_pionnier_radie" to "Si un pionnier permanent a été radié ou a changé de nom ou d'assemblée, la filiale en a-t-elle été informée ?",
    "q_renvois" to "La filiale a-t-elle été informée des renvois ou retraits volontaires depuis la dernière visite ?",
    "q_reintegrations" to "La filiale a-t-elle été informée des réintégrations ou décès de personnes renvoyées ou retirées ?",
    "q_restrictions" to "Si un comité d'anciens a imposé des restrictions à un proclamateur, ses progrès spirituels sont-ils suivis de près ?",
    "q_faute_grave" to "Pour un proclamateur dans une forme de service (Guide pastoral ch. 6 § 12-13) accusé d'une faute grave ou l'ayant confessée, le département pour le service ou le Béthel ont-ils été consultés ?",
    "q_lettre_intro" to "Une lettre d'introduction a-t-elle été envoyée pour tout proclamateur qui a quitté l'assemblée ?",
    "q_dossier" to "Les instructions du Guide pastoral (ch. 17) sur le dossier de l'assemblée et la durée de conservation des documents sont-elles suivies ?",
    "q_groupe_publications" to "La filiale a-t-elle été informée de tout changement dans le groupe pour les publications ?",
    "q_catastrophes" to "Le collège des anciens applique-t-il les dernières instructions sur la préparation aux catastrophes (liste à jour des coordonnées et contacts d'urgence de tous les proclamateurs) ?",
    "q_to5" to "Après un rapport d'incident et de risque (TO-5), le nécessaire a-t-il été fait pour éviter que la situation se reproduise ?",
    "q_incarcere" to "Si un proclamateur incarcéré ne reçoit pas d'aide spirituelle, l'assemblée référente de l'établissement en a-t-elle été informée ?",
    "q_isoles" to "Des dispositions ont-elles été prises pour prendre soin des proclamateurs qui vivent dans des endroits isolés ?"
)

internal fun MainActivity.visitesScreen() {
    tab = 3
    screen("Visite du responsable de circonscription", { home() }, refresh = { if (titleView.text == "Visite du responsable de circonscription") visitesScreen() }) { c ->
        text(c, "Préparation de la semaine de visite d'après le formulaire S-61 : cochez ou décochez chaque élément.", 13f, color = grey)
        if (s.canWrite()) button(c, "+ Nouvelle visite (choisir la semaine)", true, 10) { choisirSemaine() }
        val list = db.all("visites").sortedByDescending { it.str("date_visite") }
        if (list.isEmpty()) text(c, "Aucune visite enregistrée.", 15f, color = grey, top = 14)
        for (v in list) {
            val (done, total) = visiteProgress(v)
            val k = card(c, 10)
            text(k, semaineLabel(v.str("date_visite")), 16f, true)
            text(k, "$done / $total éléments prêts", 13f, color = grey, top = 2)
            k.setOnClickListener { visiteScreen(v.str("id")) }
        }
    }
}

private fun MainActivity.visiteProgress(v: JSONObject): Pair<Int, Int> {
    val items = v.optJSONObject("items") ?: JSONObject()
    val membres = Book(db).membres
    var done = 0; var total = 0
    for ((_, list) in S61_PAGE1) for ((key, _) in list) {
        total++; if (items.optBoolean("chk:$key")) done++
    }
    total++; if (membres.isNotEmpty() && membres.all { items.optBoolean("s21:${it.str("id")}") }) done++
    for ((key, _) in S61_PAGE2) { total++; if (items.optString("q:$key").isNotEmpty()) done++ }
    return done to total
}

private val visiteHandler = android.os.Handler(android.os.Looper.getMainLooper())

internal fun MainActivity.visiteScreen(id: String) {
    tab = 3
    val v = db.get("visites", id) ?: return
    val ro = !s.canWrite()
    val items = v.optJSONObject("items") ?: JSONObject().also { v.put("items", it) }
    val book = Book(db)
    val dv = v.str("date_visite")
    fun save() {
        db.save("visites", v, true)
        visiteHandler.removeCallbacksAndMessages(null)
        visiteHandler.postDelayed({ syncSoon() }, 2000)
    }
    screen("Semaine du ${mardiDe(dv).substring(8, 10)}/${mardiDe(dv).substring(5, 7)}", { visitesScreen() }) { c ->
        text(c, semaineLabel(dv), 13f, color = grey)
        val prog = text(c, "", 14f, true, green)
        fun refreshProg() {
            val (d, t) = visiteProgress(v)
            prog.text = "Préparation : $d / $t éléments prêts"
        }
        refreshProg()

        fun check(parent: LinearLayout, key: String, label: String, info: String? = null) {
            val cb = CheckBox(this)
            cb.text = label; cb.textSize = 14f; cb.setTextColor(ink)
            cb.isChecked = items.optBoolean(key)
            cb.isEnabled = !ro
            cb.setOnCheckedChangeListener { _, on -> items.put(key, on); save(); refreshProg() }
            parent.addView(cb, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            if (info != null) text(parent, info, 12f, color = Color.parseColor("#9A6B12")).setPadding(dp(32), 0, 0, dp(4))
        }

        // Infos automatiques
        val vm = dv.substring(0, 7) + "-01"
        val due = minOf(addMonths(vm, -1), addMonths(currentMonthIso(), -1))
        val ys = serviceYearStart(due)
        val sansTel = book.membres.count { it.str("telephone").isBlank() }
        val sansUrg = book.membres.count { it.str("contact_urgence").isBlank() }
        val moisS88 = serviceMonths(ys).filter { it <= due }.count { book.reunion(it, "semaine") == null || book.reunion(it, "weekend") == null }

        for ((section, list) in S61_PAGE1) {
            val k = card(c, 12)
            text(k, section, 15f, true, green)
            for ((key, label) in list) {
                val info = when (key) {
                    "coordonnees" -> if (sansTel + sansUrg > 0) "$sansTel sans téléphone · $sansUrg sans contact d'urgence" else null
                    "s88" -> if (moisS88 > 0) "$moisS88 mois du relevé S-88 incomplets" else null
                    else -> null
                }
                check(k, "chk:$key", label, info)
            }
            if (section == "Secrétaire") {
                text(k, "Fiches S-21 (année de service ${anneeLabel(ys)})", 14f, true, ink, 12)
                val manque = ArrayList<String>()
                for (p in book.membres) {
                    val pid = p.str("id")
                    val vides = serviceMonths(ys).filter { it <= due && !book.aRapport(pid, it) }
                    val info = if (vides.isEmpty()) "Tous les mois sont remplis" else "Mois sans rapport : " + vides.joinToString(", ") { shortMonth(it) }
                    if (vides.isNotEmpty()) manque.add(pid)
                    check(k, "s21:$pid", "${nomComplet(p)}", info)
                }
                if (book.membres.isEmpty()) text(k, "Aucun proclamateur.", 13f, color = grey, top = 4)
            }
        }

        val k2 = card(c, 12)
        text(k2, "Questions de la page 2", 15f, true, green)
        text(k2, "Une réponse est demandée pour chaque question.", 12f, color = grey, top = 2)
        val keys = listOf("", "oui", "non", "so")
        for ((key, label) in S61_PAGE2) {
            text(k2, label, 13.5f, top = 12)
            if (key == "q_offrande") text(k2, "Rappel : l'approbation permanente prévoit une offrande mensuelle de 20 000 FC.", 12f, color = Ui.GREY, top = 2)
            val sp = spinner(k2, "", listOf("— non répondu", "Oui", "Non", "S.o."), keys.indexOf(items.optString("q:$key")).coerceAtLeast(0))
            sp.isEnabled = !ro
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, vw: View?, pos: Int, i: Long) {
                    if (items.optString("q:$key") != keys[pos]) { items.put("q:$key", keys[pos]); save(); refreshProg() }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

        val boiteNotes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(boiteNotes, LinearLayout.LayoutParams(-1, -2))
        val notes = field(boiteNotes, "Notes", v.str("notes"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, true)
        notes.isEnabled = !ro
        if (!ro) {
            brouillons.garder("visite:$id", route("visite", "id" to id), boiteNotes)
            button(c, "Enregistrer les notes", true, 12) {
                val t = notes.text.toString().trim()
                v.put("notes", if (t.isEmpty()) JSONObject.NULL else t)
                save(); brouillons.enregistre(); toast("Enregistré.")
            }
            button(c, "Supprimer cette visite", false, 6) {
                confirm("Supprimer cette visite et sa liste de préparation ?", "Supprimer") {
                    v.put("deleted_at", nowIso()); db.save("visites", v, true); brouillons.enregistre(); syncSoon(); visitesScreen()
                }
            }
        }
    }
}


// ====================================================================== documents (formulaires officiels)

internal fun MainActivity.documentsScreen() {
    tab = 3
    screen("Documents", null, refresh = { if (titleView.text == "Documents") documentsScreen() }) { c ->
        if (s.role == "surveillant") {
            if (accesComptes()) button(c, "Comptes de l'assemblée", true, 0) { comptesScreen() }
            vide(c, "🔒", "Réservé au secrétaire", "Les formulaires de l'assemblée ne sont pas accessibles aux surveillants de groupe."); return@screen
        }
        text(c, "Rapports et formulaires de l'assemblée, calculés d'après les fiches saisies.", 13f, color = grey, top = 0)
        var rangee: LinearLayout? = null
        var cases = 0
        fun hub(title: String, code: String, sub: String, go: () -> Unit) {
            val row = rangee.takeIf { cases % 2 == 1 } ?: LinearLayout(this).also {
                it.orientation = LinearLayout.HORIZONTAL
                c.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
                rangee = it
            }
            val k = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = bg(Ui.CARD, 20, Ui.LINE)
                setPadding(dp(14), dp(14), dp(14), dp(14)); minimumHeight = dp(140)
                setOnClickListener { haptic(this); go() }
            }
            k.addView(TextView(this).apply {
                text = code; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Ui.G)
                setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); background = bg(Ui.GL, 16)
            }, LinearLayout.LayoutParams(dp(52), dp(52)))
            k.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(Ui.INK); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            k.addView(TextView(this).apply { text = sub; textSize = 13f; setTextColor(Ui.GREY) })
            row.addView(k, LinearLayout.LayoutParams(0, -1, 1f).apply { if (cases % 2 == 1) leftMargin = dp(10) })
            cases++
        }
        if (accesComptes()) hub("Comptes", "💰", "S-24, S-26, TO-62, S-30, audit") { comptesScreen() }
        hub("Assistance aux réunions", "S-88", "Nombre de réunions et assistance de chaque mois") { reunionsScreen() }
        hub("Rapport mensuel", "S-1", "Activité de prédication et assistance de l'assemblée") { s1Screen() }
        hub("Analyse annuelle", "S-10", "Actifs, inactifs, moyennes, territoires") { s10Screen() }
        hub("Visite du responsable", "S-61", "Préparation de la semaine spéciale, cases à cocher") { visitesScreen() }
        hub("Échéances", "📅", "Ce qui arrive : rapports, S-10, visite, anniversaires") { echeancesScreen() }
        hub("Archives des années", "🗂", "Comparer les années de service") { archivesScreen() }
        hub("Contrôle des données", "✔", "Anomalies à corriger avant d'envoyer") { controleScreen() }
        if (cases % 2 == 1) rangee?.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = dp(10) })
    }
}


// ====================================================================== semaine spéciale : du mardi au dimanche

private fun cal(iso: String): Calendar {
    val c = Calendar.getInstance()
    c.set(iso.substring(0, 4).toInt(), iso.substring(5, 7).toInt() - 1, iso.substring(8, 10).toInt(), 12, 0, 0)
    return c
}

private fun iso(c: Calendar) = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

/** Mardi de la semaine de visite qui contient la date (le lundi renvoie le mardi suivant). */
internal fun mardiDe(iso: String): String {
    val c = cal(iso)
    val d = c.get(Calendar.DAY_OF_WEEK)
    val delta = when (d) {
        Calendar.MONDAY -> 1
        Calendar.SUNDAY -> -5
        else -> -(d - Calendar.TUESDAY)
    }
    c.add(Calendar.DAY_OF_MONTH, delta)
    return iso(c)
}

internal fun semaineLabel(iso: String): String {
    val m = mardiDe(iso)
    val c = cal(m); c.add(Calendar.DAY_OF_MONTH, 5)
    val dim = iso(c)
    return "Semaine du mar. ${m.substring(8, 10)}/${m.substring(5, 7)} au dim. ${dim.substring(8, 10)}/${dim.substring(5, 7)}/${dim.substring(0, 4)}"
}

private fun MainActivity.creerVisite(mardi: String) {
    if (db.all("visites").any { mardiDe(it.str("date_visite")) == mardi }) {
        visiteScreen(db.all("visites").first { mardiDe(it.str("date_visite")) == mardi }.str("id")); return
    }
    val v = JSONObject().apply {
        put("id", newId()); put("assemblee_id", s.assembleeId); put("date_visite", mardi)
        put("items", JSONObject()); put("notes", JSONObject.NULL); put("deleted_at", JSONObject.NULL)
    }
    db.save("visites", v, true)
    syncSoon()
    visiteScreen(v.str("id"))
}

private fun MainActivity.choisirSemaine() {
    val today = Calendar.getInstance()
    val debut = cal(mardiDe(iso(today))).apply { add(Calendar.DAY_OF_MONTH, -14) }
    val mardis = ArrayList<String>()
    for (i in 0 until 30) { mardis.add(iso(debut)); debut.add(Calendar.DAY_OF_MONTH, 7) }
    val items = mardis.map { semaineLabel(it) } + "Autre semaine (ouvrir le calendrier)…"
    AlertDialog.Builder(this).setTitle("Semaine de la visite (mardi au dimanche)")
        .setItems(items.toTypedArray()) { _, i ->
            if (i < mardis.size) creerVisite(mardis[i])
            else DatePickerDialog(this, { _, y, mo, d ->
                creerVisite(mardiDe(String.format("%04d-%02d-%02d", y, mo + 1, d)))
            }, today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH)).show()
        }
        .setNegativeButton("Annuler", null).show()
}
