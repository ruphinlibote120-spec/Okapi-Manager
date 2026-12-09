package com.okapi.manager

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Nouveautés affichées au premier lancement après une mise à jour. Ajouter une entrée à chaque version. */
private val NOTES: List<Pair<Int, List<String>>> = listOf(
    1 to listOf(
        "Première version d'Okapi Manager.",
        "Fiches des proclamateurs : identité, contact, statut, groupe, privilèges, baptême.",
        "Rapports mensuels : heures, publications, vidéos, nouvelles visites, études.",
        "Résumé du mois et liste des rapports manquants.",
        "Synchronisation entre plusieurs téléphones, avec fonctionnement hors connexion.",
        "Invitations par code pour ajouter des utilisateurs (administrateur, secrétaire, lecteur)."
    )
)

class MainActivity : AppCompatActivity() {

    private lateinit var s: Session
    private lateinit var db: Db
    private lateinit var api: Api
    private lateinit var sync: Sync

    private lateinit var titleView: TextView
    private lateinit var backView: TextView
    private lateinit var syncView: TextView
    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout

    private var backAction: (() -> Unit)? = null
    private var again: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    private var pendingUpdate: Pair<Int, String>? = null
    private var moisCourant: String = previousMonth()
    private var syncing = false
    private var syncMessage: String? = null

    private val green = Color.parseColor("#2E5E4E")
    private val ink = Color.parseColor("#2B2B2B")
    private val grey = Color.parseColor("#6E6E6E")

    // ------------------------------------------------------------------ cycle de vie

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Session(this)
        db = Db(this)
        api = Api(s)
        sync = Sync(db, s, api)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(green)
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        backView = TextView(this).apply {
            text = "←"; textSize = 24f; setTextColor(Color.WHITE)
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { goBack() }
        }
        titleView = TextView(this).apply {
            textSize = 19f; setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD)
            maxLines = 1
        }
        syncView = TextView(this).apply {
            text = "⟳"; textSize = 22f; setTextColor(Color.WHITE)
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { syncNow(true) }
        }
        bar.addView(backView)
        bar.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(syncView)
        scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }
        scroll.addView(content)
        root.addView(bar)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })

        route()
    }

    override fun onResume() {
        super.onResume()
        if (s.loggedIn() && s.assembleeId.isNotEmpty()) syncNow(false)
        checkUpdate()
    }

    private fun goBack() {
        val b = backAction
        if (b != null) b() else finish()
    }

    private fun route() {
        when {
            !s.loggedIn() -> authScreen()
            s.assembleeId.isEmpty() -> afterLogin()
            else -> {
                home()
                showNotesIfNeeded()
            }
        }
    }

    // ------------------------------------------------------------------ utilitaires d'interface

    private fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()

    private fun bg(color: Int, radius: Int = 12, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun bg(f: () -> Unit) = main.post { f() }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun screen(
        title: String, back: (() -> Unit)?, refresh: (() -> Unit)? = null,
        build: (LinearLayout) -> Unit
    ) {
        titleView.text = title
        backView.visibility = if (back != null) View.VISIBLE else View.GONE
        backAction = back
        again = refresh
        content.removeAllViews()
        build(content)
        scroll.scrollTo(0, 0)
        syncView.visibility = if (s.loggedIn() && s.assembleeId.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun text(
        p: LinearLayout, t: String, size: Float = 15f, bold: Boolean = false,
        color: Int = ink, top: Int = 0
    ): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size; v.setTextColor(color)
        if (bold) v.setTypeface(null, Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(v, lp)
        return v
    }

    private fun button(
        p: LinearLayout, t: String, primary: Boolean = true, top: Int = 10,
        onClick: () -> Unit
    ): MaterialButton {
        val b = MaterialButton(this)
        b.text = t; b.isAllCaps = false; b.textSize = 15f
        if (!primary) {
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#E4DCCB"))
            b.setTextColor(ink)
        }
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(b, lp)
        return b
    }

    private fun card(p: LinearLayout, top: Int = 10): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = bg(Color.WHITE, 14, Color.parseColor("#E4DCCB"))
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(c, lp)
        return c
    }

    private fun field(
        p: LinearLayout, hint: String, value: String = "",
        type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        multi: Boolean = false
    ): EditText {
        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle)
        til.hint = hint
        val et = TextInputEditText(til.context)
        et.inputType = if (multi) type or InputType.TYPE_TEXT_FLAG_MULTI_LINE else type
        if (multi) et.minLines = 3
        et.setText(value)
        til.addView(et)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(8)
        p.addView(til, lp)
        return et
    }

    private fun dateField(p: LinearLayout, hint: String, value: String): EditText {
        val et = field(p, "$hint (appui long : effacer)", value, InputType.TYPE_NULL)
        et.isFocusable = false
        et.isClickable = true
        et.setOnClickListener {
            val cal = Calendar.getInstance()
            val cur = et.text.toString()
            if (cur.length == 10) {
                cal.set(cur.substring(0, 4).toInt(), cur.substring(5, 7).toInt() - 1, cur.substring(8, 10).toInt())
            }
            DatePickerDialog(this, { _, y, m, d ->
                et.setText(String.format("%04d-%02d-%02d", y, m + 1, d))
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        et.setOnLongClickListener { et.setText(""); true }
        return et
    }

    private fun spinner(p: LinearLayout, label: String, options: List<String>, sel: Int): Spinner {
        text(p, label, 12f, color = grey, top = 10)
        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, options)
        sp.setSelection(sel.coerceIn(0, maxOf(0, options.size - 1)))
        p.addView(sp, LinearLayout.LayoutParams(-1, dp(48)))
        return sp
    }

    private fun confirm(msg: String, ok: String = "Confirmer", then: () -> Unit) {
        AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton(ok) { _, _ -> then() }
            .setNegativeButton("Annuler", null).show()
    }

    private fun nomComplet(o: JSONObject): String =
        listOf(o.str("nom").uppercase(), o.str("postnom"), o.str("prenom"))
            .filter { it.isNotBlank() }.joinToString(" ")

    private fun previousMonth(): String {
        val c = Calendar.getInstance()
        c.add(Calendar.MONTH, -1)
        return String.format("%04d-%02d-01", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    private fun shiftMonth(iso: String, delta: Int): String {
        val c = Calendar.getInstance()
        c.set(iso.substring(0, 4).toInt(), iso.substring(5, 7).toInt() - 1, 1)
        c.add(Calendar.MONTH, delta)
        return String.format("%04d-%02d-01", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    private fun versionCode(): Int = try {
        val pi = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    } catch (e: Exception) {
        0
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun activeProclamateurs(): List<JSONObject> =
        db.all("proclamateurs").filter { it.str("statut") == "proclamateur" || it.str("statut") == "non_baptise" }
            .sortedBy { nomComplet(it) }

    private fun groupName(id: String): String {
        if (id.isBlank()) return ""
        val g = db.all("groupes").firstOrNull { it.str("id") == id } ?: return ""
        val n = g.str("numero")
        return if (n.isNotBlank()) "Groupe $n" + (if (g.str("nom").isNotBlank() && g.str("nom") != "Groupe $n") " – " + g.str("nom") else "")
        else g.str("nom")
    }

    // ------------------------------------------------------------------ connexion

    private fun authScreen(msg: String? = null) {
        screen("Okapi Manager", null) { c ->
            text(c, "Gestion des proclamateurs", 18f, true, green, 6)
            text(c, "Connectez-vous pour retrouver les données de votre assemblée.", 14f, color = grey, top = 4)
            val email = field(c, "Adresse e-mail", s.email, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            val pass = field(c, "Mot de passe", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            val err = text(c, msg ?: "", 14f, color = Color.parseColor("#B3261E"), top = 8)

            fun submit(create: Boolean) {
                val e = email.text.toString().trim()
                val p = pass.text.toString()
                if (e.isEmpty() || !e.contains("@")) { err.text = "Entrez une adresse e-mail valide."; return }
                if (p.length < 6) { err.text = "Le mot de passe doit avoir au moins 6 caractères."; return }
                err.text = "Connexion en cours…"
                Thread {
                    try {
                        if (create) {
                            val open = api.signUp(e, p)
                            if (!open) {
                                bg { authScreen("Compte créé. Confirmez votre e-mail, puis connectez-vous.") }
                                return@Thread
                            }
                        } else api.signIn(e, p)
                        bg { afterLogin() }
                    } catch (x: ApiError) {
                        bg { err.text = x.message }
                    } catch (x: Exception) {
                        bg { err.text = "Pas de connexion Internet." }
                    }
                }.start()
            }
            button(c, "Se connecter", true, 12) { submit(false) }
            button(c, "Créer un compte", false, 6) { submit(true) }
        }
    }

    private fun afterLogin() {
        screen("Okapi Manager", null) { c -> text(c, "Chargement…", 16f, color = grey, top = 20) }
        Thread {
            try {
                if (api.loadMembership()) {
                    sync.run()
                    bg { home(); showNotesIfNeeded() }
                } else bg { setupScreen() }
            } catch (x: ApiError) {
                bg { if (!s.loggedIn()) authScreen(x.message) else setupScreen(x.message) }
            } catch (x: Exception) {
                bg { setupScreen("Pas de connexion Internet.") }
            }
        }.start()
    }

    private fun setupScreen(msg: String? = null) {
        screen("Bienvenue", null) { c ->
            text(c, s.email, 13f, color = grey)
            val err = text(c, msg ?: "", 14f, color = Color.parseColor("#B3261E"), top = 4)
            val k1 = card(c, 12)
            text(k1, "Rejoindre une assemblée", 17f, true)
            text(k1, "Saisissez le code d'invitation donné par votre administrateur.", 13f, color = grey, top = 2)
            val nom1 = field(k1, "Votre nom (affiché aux autres)", "")
            val code = field(k1, "Code d'invitation", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
            button(k1, "Rejoindre", true, 10) {
                val cd = code.text.toString().trim()
                if (cd.isEmpty()) { err.text = "Entrez le code d'invitation."; return@button }
                err.text = "Vérification…"
                Thread {
                    try {
                        api.rpc("utiliser_invitation", JSONObject().put("p_code", cd).put("p_nom_affiche", nom1.text.toString().trim()))
                        bg { afterLogin() }
                    } catch (x: ApiError) {
                        bg { err.text = x.message }
                    } catch (x: Exception) {
                        bg { err.text = "Pas de connexion Internet." }
                    }
                }.start()
            }
            val k2 = card(c, 14)
            text(k2, "Créer une nouvelle assemblée", 17f, true)
            text(k2, "Vous en serez l'administrateur et pourrez inviter les autres.", 13f, color = grey, top = 2)
            val nom2 = field(k2, "Votre nom (affiché aux autres)", "")
            val nomA = field(k2, "Nom de l'assemblée", "")
            button(k2, "Créer l'assemblée", false, 10) {
                val n = nomA.text.toString().trim()
                if (n.isEmpty()) { err.text = "Entrez le nom de l'assemblée."; return@button }
                err.text = "Création…"
                Thread {
                    try {
                        api.rpc("creer_assemblee", JSONObject().put("p_nom", n).put("p_nom_affiche", nom2.text.toString().trim()))
                        bg { afterLogin() }
                    } catch (x: ApiError) {
                        bg { err.text = x.message }
                    } catch (x: Exception) {
                        bg { err.text = "Pas de connexion Internet." }
                    }
                }.start()
            }
            button(c, "Se déconnecter", false, 18) { logout() }
        }
    }

    private fun logout() {
        val dirty = db.dirtyCount()
        val msg = if (dirty > 0)
            "$dirty modification(s) ne sont pas encore envoyées et seront perdues. Se déconnecter quand même ?"
        else "Se déconnecter de cet appareil ?"
        confirm(msg, "Se déconnecter") {
            val seen = s.seenNotes
            db.wipe()
            s.clear()
            s.seenNotes = seen
            authScreen()
        }
    }

    // ------------------------------------------------------------------ synchronisation

    private fun syncNow(manual: Boolean) {
        if (syncing || !s.loggedIn() || s.assembleeId.isEmpty()) return
        syncing = true
        syncView.text = "…"
        Thread {
            var gone = false
            var err: String? = null
            try {
                if (!api.loadMembership()) gone = true
            } catch (x: ApiError) {
                if (x.code == 401) err = x.message
            } catch (x: Exception) {
            }
            if (!gone && err == null) err = sync.run()
            bg {
                syncing = false
                syncView.text = "⟳"
                syncMessage = err
                if (gone) {
                    db.wipe(); s.assembleeId = ""; s.role = ""
                    for (t in Db.TABLES) s.setCursor(t, "")
                    toast("Vous n'appartenez plus à cette assemblée.")
                    route()
                } else if (err != null && !s.loggedIn()) {
                    authScreen(err)
                } else {
                    if (manual) toast(err ?: "Synchronisé.")
                    again?.invoke()
                }
            }
        }.start()
    }

    private fun syncSoon() {
        Thread {
            sync.run()
            bg { again?.invoke() }
        }.start()
    }

    private fun syncLine(): String {
        val d = db.dirtyCount()
        val t = if (s.lastSync == 0L) "jamais" else
            android.text.format.DateUtils.getRelativeTimeSpanString(
                s.lastSync, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
            ).toString()
        var line = "Dernière synchronisation : $t"
        if (d > 0) line += "\n$d modification(s) en attente d'envoi"
        if (!syncMessage.isNullOrBlank()) line += "\n${syncMessage}"
        return line
    }

    // ------------------------------------------------------------------ accueil

    private fun home() {
        screen(s.assembleeNom.ifBlank { "Okapi Manager" }, null, refresh = { if (backAction == null && s.assembleeId.isNotEmpty()) home() }) { c ->
            val up = pendingUpdate
            if (up != null && up.first > versionCode()) {
                val k = card(c, 0)
                k.background = bg(Color.parseColor("#FFF4D6"), 14, Color.parseColor("#E8C766"))
                text(k, "Mise à jour disponible (version 1.${up.first})", 15f, true)
                button(k, "Mettre à jour maintenant", true, 8) { downloadUpdate(up.second) }
            }
            val k = card(c, if (up != null) 10 else 0)
            text(k, "Votre rôle : " + (Labels.roles[s.role] ?: s.role), 15f, true)
            text(k, syncLine(), 12f, color = grey, top = 4)

            val n = activeProclamateurs().size
            val total = db.all("proclamateurs").size
            button(c, "Proclamateurs  ($total)", true, 14) { listScreen() }
            button(c, "Rapports de ${Labels.moisLong(moisCourant).lowercase()}", true, 8) { rapportsScreen() }
            button(c, "Résumé du mois", true, 8) { resumeScreen() }
            button(c, "Réglages", false, 8) { reglagesScreen() }
            text(c, "$n proclamateur(s) actif(s)", 12f, color = grey, top = 12)
        }
    }

    // ------------------------------------------------------------------ liste des proclamateurs

    private var fQuery = ""
    private var fGroupe = ""
    private var fStatut = "actifs"

    private fun listScreen() {
        screen("Proclamateurs", { home() }, refresh = { if (titleView.text == "Proclamateurs") listScreen() }) { c ->
            if (s.canWrite()) button(c, "+ Ajouter un proclamateur", true, 0) { ficheScreen(null) }
            val search = field(c, "Rechercher un nom", fQuery, InputType.TYPE_CLASS_TEXT)
            val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
            val gIds = listOf("") + groupes.map { it.str("id") }
            val gNames = listOf("Tous les groupes") + groupes.map { groupName(it.str("id")) }
            val sg = spinner(c, "Groupe", gNames, gIds.indexOf(fGroupe).coerceAtLeast(0))
            val stKeys = listOf("actifs", "tous") + Labels.statuts.keys
            val stNames = listOf("Actifs (baptisés et non baptisés)", "Tous") + Labels.statuts.values
            val ss = spinner(c, "Statut", stNames, stKeys.indexOf(fStatut).coerceAtLeast(0))
            val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(listBox, LinearLayout.LayoutParams(-1, -2))

            fun render() {
                listBox.removeAllViews()
                var rows = db.all("proclamateurs")
                rows = when (fStatut) {
                    "actifs" -> rows.filter { it.str("statut") == "proclamateur" || it.str("statut") == "non_baptise" }
                    "tous" -> rows
                    else -> rows.filter { it.str("statut") == fStatut }
                }
                if (fGroupe.isNotEmpty()) rows = rows.filter { it.str("groupe_id") == fGroupe }
                val q = fQuery.trim().lowercase()
                if (q.isNotEmpty()) rows = rows.filter { nomComplet(it).lowercase().contains(q) }
                rows = rows.sortedBy { nomComplet(it) }
                text(listBox, "${rows.size} résultat(s)", 12f, color = grey, top = 10)
                if (rows.isEmpty()) {
                    text(listBox, "Aucun proclamateur.", 15f, color = grey, top = 8)
                }
                for (o in rows) {
                    val k = card(listBox, 8)
                    text(k, nomComplet(o), 16f, true)
                    val parts = ArrayList<String>()
                    groupName(o.str("groupe_id")).takeIf { it.isNotBlank() }?.let { parts.add(it) }
                    if (o.str("statut") != "proclamateur") parts.add(Labels.statuts[o.str("statut")] ?: "")
                    Labels.privileges[o.str("privilege")]?.takeIf { o.str("privilege").isNotBlank() }?.let { parts.add(it) }
                    if (o.str("service") != "aucun" && o.str("service").isNotBlank()) parts.add(Labels.services[o.str("service")] ?: "")
                    if (parts.isNotEmpty()) text(k, parts.joinToString(" · "), 13f, color = grey, top = 2)
                    k.setOnClickListener { ficheScreen(o.str("id")) }
                }
            }
            search.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) { fQuery = e?.toString() ?: ""; render() }
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            })
            sg.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { fGroupe = gIds[pos]; render() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            ss.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { fStatut = stKeys[pos]; render() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            render()
        }
    }

    // ------------------------------------------------------------------ fiche d'un proclamateur

    private fun ficheScreen(id: String?) {
        val existing = if (id != null) db.get("proclamateurs", id) else null
        val o = existing ?: JSONObject().apply {
            put("id", newId()); put("assemblee_id", s.assembleeId)
            put("statut", "proclamateur"); put("service", "aucun")
            put("deleted_at", JSONObject.NULL)
        }
        val ro = !s.canWrite()
        screen(if (existing == null) "Nouveau proclamateur" else "Fiche", { listScreen() }) { c ->
            val nom = field(c, "Nom *", o.str("nom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
            val postnom = field(c, "Postnom", o.str("postnom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
            val prenom = field(c, "Prénom", o.str("prenom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
            val sexeKeys = Labels.sexes.keys.toList()
            val sexe = spinner(c, "Sexe", Labels.sexes.values.toList(), sexeKeys.indexOf(o.str("sexe")).coerceAtLeast(0))
            val naiss = dateField(c, "Date de naissance", o.str("date_naissance"))
            val tel = field(c, "Téléphone", o.str("telephone"), InputType.TYPE_CLASS_PHONE)
            val mail = field(c, "E-mail", o.str("email"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            val adr = field(c, "Adresse", o.str("adresse"))
            val urg = field(c, "Personne à contacter en cas d'urgence", o.str("contact_urgence"))
            val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
            val gIds = listOf("") + groupes.map { it.str("id") }
            val groupe = spinner(c, "Groupe de prédication", listOf("Aucun") + groupes.map { groupName(it.str("id")) },
                gIds.indexOf(o.str("groupe_id")).coerceAtLeast(0))
            val stKeys = Labels.statuts.keys.toList()
            val statut = spinner(c, "Statut", Labels.statuts.values.toList(), stKeys.indexOf(o.str("statut")).coerceAtLeast(0))
            val prKeys = Labels.privileges.keys.toList()
            val priv = spinner(c, "Privilège", Labels.privileges.values.toList(), prKeys.indexOf(o.str("privilege")).coerceAtLeast(0))
            val seKeys = Labels.services.keys.toList()
            val serv = spinner(c, "Service de pionnier", Labels.services.values.toList(), seKeys.indexOf(o.str("service")).coerceAtLeast(0))
            val bapt = dateField(c, "Date de baptême", o.str("date_bapteme"))
            val notes = field(c, "Notes", o.str("notes"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, true)

            if (ro) {
                for (v in listOf(nom, postnom, prenom, naiss, tel, mail, adr, urg, bapt, notes)) v.isEnabled = false
                for (v in listOf(sexe, groupe, statut, priv, serv)) v.isEnabled = false
            } else {
                button(c, "Enregistrer", true, 16) {
                    val n = nom.text.toString().trim()
                    if (n.isEmpty()) { toast("Le nom est obligatoire."); return@button }
                    fun put(k: String, v: String) { o.put(k, if (v.isBlank()) JSONObject.NULL else v.trim()) }
                    put("nom", n); put("postnom", postnom.text.toString()); put("prenom", prenom.text.toString())
                    put("sexe", sexeKeys[sexe.selectedItemPosition])
                    put("date_naissance", naiss.text.toString()); put("telephone", tel.text.toString())
                    put("email", mail.text.toString()); put("adresse", adr.text.toString())
                    put("contact_urgence", urg.text.toString())
                    put("groupe_id", gIds[groupe.selectedItemPosition])
                    o.put("statut", stKeys[statut.selectedItemPosition])
                    put("privilege", prKeys[priv.selectedItemPosition])
                    o.put("service", seKeys[serv.selectedItemPosition])
                    put("date_bapteme", bapt.text.toString()); put("notes", notes.text.toString())
                    db.save("proclamateurs", o, true)
                    syncSoon()
                    listScreen()
                }
                if (existing != null) button(c, "Supprimer ce proclamateur", false, 6) {
                    confirm("Supprimer ${nomComplet(o)} ? Ses rapports ne seront plus affichés.", "Supprimer") {
                        o.put("deleted_at", nowIso())
                        db.save("proclamateurs", o, true)
                        syncSoon()
                        listScreen()
                    }
                }
            }

            if (existing != null) {
                text(c, "Rapports récents", 16f, true, green, 22)
                val reps = db.all("rapports").filter { it.str("proclamateur_id") == o.str("id") }
                    .sortedByDescending { it.str("mois") }.take(12)
                if (reps.isEmpty()) text(c, "Aucun rapport enregistré.", 14f, color = grey, top = 6)
                for (r in reps) {
                    val k = card(c, 6)
                    val d = if (r.optBoolean("a_participe", true))
                        "${fmt(r.optDouble("heures", 0.0))} h · ${r.optInt("publications")} publ. · ${r.optInt("etudes")} étude(s)"
                    else "N'a pas participé"
                    text(k, Labels.moisLong(r.str("mois")), 14f, true)
                    text(k, d, 13f, color = grey, top = 2)
                    k.setOnClickListener { rapportEdit(o.str("id"), r.str("mois"), { ficheScreen(id) }) }
                }
            }
        }
    }

    private fun fmt(d: Double): String = if (d == Math.floor(d)) d.toInt().toString() else String.format("%.1f", d)

    // ------------------------------------------------------------------ rapports du mois

    private var seulementManquants = false

    private fun monthBar(c: LinearLayout, onChange: () -> Unit) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        val prev = TextView(this).apply { text = "◀"; textSize = 22f; setPadding(dp(14), dp(8), dp(14), dp(8)); setTextColor(green) }
        val next = TextView(this).apply { text = "▶"; textSize = 22f; setPadding(dp(14), dp(8), dp(14), dp(8)); setTextColor(green) }
        val label = TextView(this).apply {
            text = Labels.moisLong(moisCourant); textSize = 18f; gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD); setTextColor(ink)
        }
        prev.setOnClickListener { moisCourant = shiftMonth(moisCourant, -1); onChange() }
        next.setOnClickListener { moisCourant = shiftMonth(moisCourant, 1); onChange() }
        r.addView(prev)
        r.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(next)
        c.addView(r, LinearLayout.LayoutParams(-1, -2))
    }

    private fun rapportsDuMois(mois: String): Map<String, JSONObject> =
        db.all("rapports").filter { it.str("mois") == mois }.associateBy { it.str("proclamateur_id") }

    private fun rapportsScreen() {
        screen("Rapports du mois", { home() }, refresh = { if (titleView.text == "Rapports du mois") rapportsScreen() }) { c ->
            monthBar(c) { rapportsScreen() }
            val actifs = activeProclamateurs()
            val reps = rapportsDuMois(moisCourant)
            val remis = actifs.count { reps.containsKey(it.str("id")) }
            text(c, "$remis rapport(s) remis sur ${actifs.size} proclamateur(s)", 14f, color = grey, top = 4)
            val sw = Switch(this)
            sw.text = "Voir seulement les rapports manquants"
            sw.isChecked = seulementManquants
            c.addView(sw, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            sw.setOnCheckedChangeListener { _, v -> seulementManquants = v; rapportsScreen() }
            for (p in actifs) {
                val r = reps[p.str("id")]
                if (seulementManquants && r != null) continue
                val k = card(c, 8)
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                val mark = TextView(this).apply {
                    text = if (r != null) "✓" else "○"; textSize = 20f
                    setTextColor(if (r != null) green else Color.parseColor("#B08A2E"))
                    setPadding(0, 0, dp(12), 0)
                }
                val col = LinearLayout(this)
                col.orientation = LinearLayout.VERTICAL
                text(col, nomComplet(p), 15f, true)
                val sub = when {
                    r == null -> "Pas de rapport"
                    !r.optBoolean("a_participe", true) -> "N'a pas participé"
                    else -> "${fmt(r.optDouble("heures", 0.0))} h · ${r.optInt("publications")} publ. · ${r.optInt("etudes")} étude(s)"
                }
                text(col, sub, 13f, color = grey, top = 2)
                row.addView(mark)
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                k.addView(row)
                k.setOnClickListener { rapportEdit(p.str("id"), moisCourant, { rapportsScreen() }) }
            }
        }
    }

    private fun rapportEdit(procId: String, mois: String, back: () -> Unit) {
        val p = db.get("proclamateurs", procId) ?: return
        val rid = rapportId(procId, mois)
        val existing = db.get("rapports", rid)?.takeIf { it.isNull("deleted_at") }
        val o = existing ?: JSONObject().apply {
            put("id", rid); put("assemblee_id", s.assembleeId); put("proclamateur_id", procId)
            put("mois", mois); put("a_participe", true)
            put("heures", 0); put("publications", 0); put("videos", 0); put("revisites", 0); put("etudes", 0)
            put("service", p.str("service").ifBlank { "aucun" })
            put("remarques", JSONObject.NULL); put("deleted_at", JSONObject.NULL)
        }
        val ro = !s.canWrite()
        screen(Labels.moisLong(mois), back) { c ->
            text(c, nomComplet(p), 18f, true, green)
            val sw = Switch(this)
            sw.text = "A participé au ministère ce mois-ci"
            sw.isChecked = o.optBoolean("a_participe", true)
            sw.isEnabled = !ro
            c.addView(sw, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            val num = InputType.TYPE_CLASS_NUMBER
            val dec = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            val h = field(c, "Heures", if (o.optDouble("heures", 0.0) == 0.0) "" else fmt(o.optDouble("heures")), dec)
            val pub = field(c, "Publications", if (o.optInt("publications") == 0) "" else o.optInt("publications").toString(), num)
            val vid = field(c, "Vidéos montrées", if (o.optInt("videos") == 0) "" else o.optInt("videos").toString(), num)
            val rev = field(c, "Nouvelles visites", if (o.optInt("revisites") == 0) "" else o.optInt("revisites").toString(), num)
            val etu = field(c, "Études bibliques", if (o.optInt("etudes") == 0) "" else o.optInt("etudes").toString(), num)
            val seKeys = Labels.services.keys.toList()
            val serv = spinner(c, "Service ce mois-ci", Labels.services.values.toList(), seKeys.indexOf(o.str("service")).coerceAtLeast(0))
            val rem = field(c, "Remarques", o.str("remarques"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, true)
            if (ro) {
                for (v in listOf(h, pub, vid, rev, etu, rem)) v.isEnabled = false
                serv.isEnabled = false
            } else {
                button(c, "Enregistrer le rapport", true, 16) {
                    o.put("a_participe", sw.isChecked)
                    o.put("heures", h.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0)
                    o.put("publications", pub.text.toString().toIntOrNull() ?: 0)
                    o.put("videos", vid.text.toString().toIntOrNull() ?: 0)
                    o.put("revisites", rev.text.toString().toIntOrNull() ?: 0)
                    o.put("etudes", etu.text.toString().toIntOrNull() ?: 0)
                    o.put("service", seKeys[serv.selectedItemPosition])
                    val r = rem.text.toString().trim()
                    o.put("remarques", if (r.isEmpty()) JSONObject.NULL else r)
                    o.put("deleted_at", JSONObject.NULL)
                    db.save("rapports", o, true)
                    syncSoon()
                    back()
                }
                if (existing != null) button(c, "Supprimer ce rapport", false, 6) {
                    confirm("Supprimer ce rapport ?", "Supprimer") {
                        o.put("deleted_at", nowIso())
                        db.save("rapports", o, true)
                        syncSoon()
                        back()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ résumé du mois

    private fun resumeScreen() {
        screen("Résumé du mois", { home() }, refresh = { if (titleView.text == "Résumé du mois") resumeScreen() }) { c ->
            monthBar(c) { resumeScreen() }
            val actifs = activeProclamateurs()
            val reps = rapportsDuMois(moisCourant)
            val ids = actifs.map { it.str("id") }.toSet()
            val rs = reps.values.filter { ids.contains(it.str("proclamateur_id")) }
            val actives = rs.filter { it.optBoolean("a_participe", true) }

            fun sum(list: List<JSONObject>, k: String) = list.sumOf { it.optInt(k) }
            fun sumH(list: List<JSONObject>) = list.sumOf { it.optDouble("heures", 0.0) }

            val k = card(c, 8)
            text(k, "Proclamateurs actifs : ${actifs.size}", 16f, true)
            text(k, "Rapports remis : ${rs.size}", 15f, top = 4)
            text(k, "Ont participé : ${actives.size}", 15f, top = 2)
            text(k, "Rapports manquants : ${actifs.size - rs.size}", 15f, top = 2)

            val t = card(c, 10)
            text(t, "Totaux du mois", 16f, true)
            text(t, "Heures : ${fmt(sumH(actives))}", 15f, top = 4)
            text(t, "Publications : ${sum(actives, "publications")}", 15f, top = 2)
            text(t, "Vidéos montrées : ${sum(actives, "videos")}", 15f, top = 2)
            text(t, "Nouvelles visites : ${sum(actives, "revisites")}", 15f, top = 2)
            text(t, "Études bibliques : ${sum(actives, "etudes")}", 15f, top = 2)

            val sv = card(c, 10)
            text(sv, "Par service", 16f, true)
            for ((key, lab) in Labels.services) {
                val g = actives.filter { it.str("service") == key }
                text(sv, "$lab : ${g.size} · ${fmt(sumH(g))} h · ${sum(g, "publications")} publ. · ${sum(g, "etudes")} étude(s)", 14f, top = 4)
            }

            val missing = actifs.filter { !reps.containsKey(it.str("id")) }
            if (missing.isNotEmpty()) {
                val m = card(c, 10)
                text(m, "Sans rapport (${missing.size})", 16f, true)
                for (p in missing) text(m, "• " + nomComplet(p), 14f, top = 3)
            }
        }
    }

    // ------------------------------------------------------------------ réglages

    private fun reglagesScreen() {
        screen("Réglages", { home() }, refresh = { if (titleView.text == "Réglages") reglagesScreen() }) { c ->
            val k = card(c, 0)
            text(k, s.email, 14f, true)
            text(k, "${s.assembleeNom} · ${Labels.roles[s.role] ?: s.role}", 13f, color = grey, top = 2)
            text(k, syncLine(), 12f, color = grey, top = 6)
            button(k, "Synchroniser maintenant", true, 8) { syncNow(true) }

            if (s.canWrite()) {
                val g = card(c, 12)
                text(g, "Groupes de prédication", 16f, true)
                val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
                if (groupes.isEmpty()) text(g, "Aucun groupe pour l'instant.", 13f, color = grey, top = 4)
                for (gr in groupes) {
                    val line = text(g, "• " + groupName(gr.str("id")), 15f, top = 8)
                    line.setOnClickListener { groupDialog(gr) }
                }
                button(g, "+ Ajouter un groupe", false, 10) { groupDialog(null) }
            }

            if (s.isAdmin()) {
                val m = card(c, 12)
                text(m, "Utilisateurs de l'application", 16f, true)
                button(m, "Inviter quelqu'un (générer un code)", true, 8) { inviteDialog() }
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                m.addView(box, LinearLayout.LayoutParams(-1, -2))
                text(box, "Chargement de la liste…", 13f, color = grey, top = 8)
                Thread {
                    try {
                        val rows = api.select("membres_app", "select=id,user_id,role,nom_affiche&assemblee_id=eq.${s.assembleeId}&order=created_at.asc")
                        bg {
                            box.removeAllViews()
                            for (i in 0 until rows.length()) {
                                val r = rows.getJSONObject(i)
                                val me = r.getString("user_id") == s.userId
                                val nm = r.str("nom_affiche").ifBlank { "(sans nom)" } + if (me) "  — vous" else ""
                                val line = text(box, "• $nm · ${Labels.roles[r.getString("role")] ?: ""}", 14f, top = 8)
                                if (!me) line.setOnClickListener {
                                    confirm("Retirer $nm de l'assemblée ?", "Retirer") {
                                        Thread {
                                            try {
                                                api.delete("membres_app", "id=eq.${r.getString("id")}")
                                                bg { reglagesScreen() }
                                            } catch (x: Exception) {
                                                bg { toast(x.message ?: "Erreur") }
                                            }
                                        }.start()
                                    }
                                }
                            }
                            if (rows.length() > 1) text(box, "Touchez un utilisateur pour le retirer.", 12f, color = grey, top = 8)
                        }
                    } catch (x: Exception) {
                        bg { box.removeAllViews(); text(box, "Liste indisponible hors connexion.", 13f, color = grey, top = 8) }
                    }
                }.start()
            }

            val a = card(c, 12)
            text(a, "Application", 16f, true)
            text(a, "Version ${versionName()}", 13f, color = grey, top = 2)
            button(a, "Vérifier les mises à jour", false, 8) { checkUpdate(true) }
            button(a, "Voir les nouveautés", false, 6) { showNotes(true) }
            button(c, "Se déconnecter", false, 16) { logout() }
        }
    }

    private fun groupDialog(g: JSONObject?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val num = field(box, "Numéro du groupe", g?.str("numero") ?: "", InputType.TYPE_CLASS_NUMBER)
        val nom = field(box, "Nom (facultatif)", g?.str("nom")?.takeIf { it != "Groupe ${g.str("numero")}" } ?: "")
        val b = AlertDialog.Builder(this).setTitle(if (g == null) "Nouveau groupe" else "Modifier le groupe").setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val n = num.text.toString().toIntOrNull()
                val nm = nom.text.toString().trim().ifBlank { if (n != null) "Groupe $n" else "" }
                if (nm.isBlank()) { toast("Indiquez un numéro ou un nom."); return@setPositiveButton }
                val o = g ?: JSONObject().apply {
                    put("id", newId()); put("assemblee_id", s.assembleeId); put("deleted_at", JSONObject.NULL)
                }
                o.put("numero", n ?: JSONObject.NULL); o.put("nom", nm)
                db.save("groupes", o, true)
                syncSoon(); reglagesScreen()
            }
            .setNegativeButton("Annuler", null)
        if (g != null) b.setNeutralButton("Supprimer") { _, _ ->
            g.put("deleted_at", nowIso()); db.save("groupes", g, true); syncSoon(); reglagesScreen()
        }
        b.show()
    }

    private fun inviteDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val rKeys = Labels.roles.keys.toList()
        val sp = spinner(box, "Rôle de la personne invitée", Labels.roles.values.toList(), 1)
        AlertDialog.Builder(this).setTitle("Inviter quelqu'un").setView(box)
            .setPositiveButton("Générer le code") { _, _ ->
                Thread {
                    try {
                        val raw = api.rpc("creer_invitation", JSONObject().put("p_assemblee", s.assembleeId).put("p_role", rKeys[sp.selectedItemPosition]))
                        val code = raw.trim().trim('"')
                        bg { showCode(code) }
                    } catch (x: Exception) {
                        bg { toast(x.message ?: "Impossible de générer le code (connexion requise).") }
                    }
                }.start()
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun showCode(code: String) {
        val msg = "Code : $code\n\nValable 7 jours, utilisable une seule fois. La personne installe Okapi Manager, crée un compte, puis choisit « Rejoindre une assemblée » et saisit ce code."
        AlertDialog.Builder(this).setTitle("Code d'invitation").setMessage(msg)
            .setPositiveButton("Partager") { _, _ ->
                val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Code d'invitation Okapi Manager : $code (valable 7 jours)")
                startActivity(Intent.createChooser(i, "Partager le code"))
            }
            .setNeutralButton("Copier") { _, _ ->
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("code", code))
                toast("Code copié.")
            }
            .setNegativeButton("Fermer", null).show()
    }

    // ------------------------------------------------------------------ nouveautés

    private fun showNotesIfNeeded() {
        if (NOTES.any { it.first > s.seenNotes }) showNotes(false)
    }

    private fun showNotes(all: Boolean) {
        val list = if (all) NOTES else NOTES.filter { it.first > s.seenNotes }
        if (list.isEmpty()) { toast("Aucune nouveauté."); return }
        val sb = StringBuilder()
        for ((n, items) in list.sortedByDescending { it.first }) {
            if (list.size > 1) sb.append("Version $n\n")
            for (i in items) sb.append("• ").append(i).append("\n")
            sb.append("\n")
        }
        val max = NOTES.maxOf { it.first }
        val b = AlertDialog.Builder(this).setTitle("Nouveautés").setMessage(sb.toString().trim())
            .setPositiveButton("OK") { _, _ -> s.seenNotes = max }
        if (!all && list.size > 1) b.setNeutralButton("Tout ignorer") { _, _ -> s.seenNotes = max }
        b.setOnCancelListener { s.seenNotes = max }
        b.show()
    }

    // ------------------------------------------------------------------ mises à jour

    private fun checkUpdate(manual: Boolean = false) {
        Thread {
            val r = try { api.latestRelease() } catch (e: Exception) { null }
            bg {
                if (r != null && r.first > versionCode()) {
                    pendingUpdate = r
                    if (manual) {
                        confirm("La version 1.${r.first} est disponible. La télécharger maintenant ?", "Mettre à jour") { downloadUpdate(r.second) }
                    } else if (backAction == null && s.assembleeId.isNotEmpty()) home()
                } else if (manual) {
                    toast(if (r == null) "Impossible de vérifier (connexion requise)." else "Vous avez la dernière version.")
                }
            }
        }.start()
    }

    private fun downloadUpdate(url: String) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            toast("Autorisez l'installation depuis cette application, puis relancez la mise à jour.")
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        val dir = getExternalFilesDir(null) ?: return
        val file = File(dir, "OkapiManager.apk")
        if (file.exists()) file.delete()
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Okapi Manager")
            .setDescription("Téléchargement de la mise à jour")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(this, null, "OkapiManager.apk")
        val id = dm.enqueue(req)
        toast("Téléchargement en cours…")
        val rec = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                try { unregisterReceiver(this) } catch (e: Exception) {}
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file)
                val inst = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(inst)
            }
        }
        val f = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rec, f, Context.RECEIVER_EXPORTED) else registerReceiver(rec, f)
    }
}
