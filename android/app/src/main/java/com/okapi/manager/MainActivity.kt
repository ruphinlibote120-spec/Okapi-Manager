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
import android.widget.CheckBox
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
internal val NOTES: List<Pair<Int, List<String>>> = listOf(
    37 to listOf(
        "Rappel automatique le mardi et le samedi à 18 h : une notification vous demande de saisir l'assistance de la semaine.",
        "Changement de réunion : deux motifs de plus, notre semaine spéciale et la semaine spéciale d'une autre assemblée (à nommer). Le Mémorial est proposé toute l'année.",
        "Pour chaque réunion, indiquez son nouveau jour ou « N'a pas lieu » : une réunion qui n'a pas lieu n'est pas demandée.",
        "Un changement enregistré peut être modifié ou annulé."
    ),
    33 to listOf(
        "Une saisie non enregistrée est gardée sur le téléphone : elle revient à la réouverture de l'application.",
        "Tourner l'écran n'efface plus rien.",
        "La saisie gardée s'efface dès que vous touchez « Enregistrer », ou avec « Effacer cette saisie »."
    ),
    29 to listOf(
        "Nouvelle interface : accueil en tableau de bord, barre du bas plus claire, fiches en cartes et textes plus grands.",
        "Proclamateurs : les filtres sont rangés sous le bouton « Filtrer et trier ».",
        "Rapports : onglets « À saisir », « Reçus » et « Tous ».",
        "Mode sombre sur fond noir."
    ),
    26 to listOf(
        "Sauvegardes dans le cloud réparées.",
        "Synchronisation : une modification refusée ne bloque plus les autres, et elle est signalée dans Réglages.",
        "Code d'accès personnel : choisissez la personne qui le recevra, lui seul peut l'utiliser avec son nom.",
        "Sécurité : l'application est signée avec une nouvelle clé secrète."
    ),
    23 to listOf(
        "Assistance aux réunions : chaque semaine, deux saisies obligatoires (réunion de semaine et de week-end), avec un rappel qui ne peut pas être désactivé.",
        "Semaine particulière (Mémorial, assemblée régionale ou de circonscription) : une seule saisie, ou aucune, est alors acceptée.",
        "La liste des proclamateurs n'est plus incluse dans l'application : elle reste dans la base de l'assemblée."
    ),
    22 to listOf(
        "Comptes : calcul du solde maximal et document à signer, accord du détenteur de la caisse, passation entre le détenteur et son suppléant.",
        "Comptes : photos des accusés de réception et des factures, contrôle du plafond des dépenses."
    ),
    21 to listOf(
        "Nouveau : Comptes de l'assemblée (accueil ou Documents) : justificatifs S-24, feuille S-26, fin de mois et TO-62, rapport S-30, audit S-25c, historique.",
        "Réglages des comptes : préposé aux comptes, détenteur de la caisse, suppléant, auditeur, résolution mensuelle, soldes de départ."
    ),
    1 to listOf(
        "Première version d'Okapi Manager.",
        "Fiches des proclamateurs : identité, contact, statut, groupe, privilèges, baptême.",
        "Rapports mensuels : heures, publications, vidéos, nouvelles visites, études.",
        "Résumé du mois et liste des rapports manquants.",
        "Synchronisation entre plusieurs téléphones, avec fonctionnement hors connexion.",
        "Invitations par code pour ajouter des utilisateurs (co-administrateur, secrétaire, lecteur)."
    ),
    2 to listOf(
        "Nouveau tableau de bord : indicateurs du mois, graphiques de l'année de service, suivi de chaque proclamateur.",
        "Fiche du proclamateur alignée sur la S-21, avec la grille des 12 mois, les totaux et l'export PDF.",
        "Saisie du rapport mensuel selon la S-4 : participation, cours bibliques, pionnier auxiliaire, heures, observations.",
        "Assistance aux réunions (S-88), rapport mensuel S-1 et analyse annuelle S-10, calculés automatiquement, avec export PDF.",
        "Préparation de la visite du responsable de circonscription (S-61) : cases à cocher et questions de la page 2."
    ),
    3 to listOf(
        "Le tableau de bord s'ouvre dès le lancement, avec la liste des rapports reçus et manquants du mois.",
        "Importation de la liste de l'assemblée (proclamateurs, coordonnées, groupes de prédication, anciens, assistants, pionniers) depuis Réglages."
    ),
    4 to listOf(
        "Nouveau design : en-tête vert, cartes douces, boutons arrondis, anneau de progression des rapports reçus.",
        "Barre de navigation en bas : Accueil, Proclamateurs, Rapports, Documents, Réglages.",
        "Listes avec initiales, badges (ancien, assistant, pionnier) et état du rapport du mois.",
        "Noms affichés ainsi : Prénom NOM POSTNOM (prénom avec majuscule initiale, nom et postnom en majuscules).",
        "Assistance aux réunions : choisissez la date dans le calendrier et saisissez l'assistance ; les totaux et moyennes mensuelles (S-88), le S-1 et la moyenne annuelle (S-10) se calculent automatiquement.",
        "Liste des proclamateurs : choix de la présentation (ordre alphabétique avec lettres, par prénom, par groupe, par fonction, ancienneté de baptême, âge).",
        "Fiche du proclamateur plus courte : champs côte à côte, sections repliables, bouton Enregistrer en haut de l'écran (aussi pour les rapports).",
        "Barre de recherche dans les rapports du mois pour retrouver un nom très vite.",
        "Sexe attribué à chaque proclamateur ; ancien et assistant réservés aux frères ; filtres Hommes et Femmes.",
        "Visite du responsable de circonscription : on choisit une semaine entière, du mardi au dimanche.",
        "Nouvelle icône de l'application (KGN, Mangobo Okapi, 56 176)."
    ),
    5 to listOf(
        "Couleur bleue de l'icône pour toute l'application, et mode sombre (Réglages > Apparence).",
        "Saisie rapide des rapports : un proclamateur après l'autre avec « Enreg. + suivant ».",
        "Bouton « Reprendre les valeurs du mois précédent » dans un rapport.",
        "Boutons Appeler, SMS et WhatsApp sur la fiche.",
        "Message de rappel à envoyer à ceux qui n'ont pas remis leur rapport.",
        "Rappels automatiques : début de mois et avant le 20 septembre (S-10).",
        "Sauvegarde Excel des proclamateurs et des rapports.",
        "Anniversaires et dates de baptême du mois sur le tableau de bord.",
        "Carte « À surveiller » : proclamateurs proches de l'inactivité.",
        "Graphique des heures sur la fiche, détection et fusion des doublons.",
        "Petites animations, message « Enregistré » et écrans vides illustrés."
    ),
    17 to listOf(
        "Nouvelle icône de l'application : un okapi de face, sans texte, sur fond bleu (version monochrome pour les icônes thématiques d'Android 13 et plus)."
    ),
    16 to listOf(
        "Tableau de bord, « Ce mois » : trois cartes par ligne, une ligne par catégorie (proclamateurs, pionniers auxiliaires, pionniers permanents) avec le nombre de fiches, les heures et les cours bibliques, comme dans le S-1.",
        "Assistance aux réunions : week-end et semaine côte à côte, avec un raccourci pour la saisir."
    ),
    15 to listOf(
        "Les mentions « pionniers spéciaux » et « missionnaires » sont retirées partout : tableau de bord, S-1 (écran et PDF), filtres, fiche et S-21."
    ),
    13 to listOf(
        "Nouvelle connexion : plus d'e-mail ni de mot de passe. L'administrateur génère un code d'accès ; la personne le saisit avec son nom complet et son accès est relié à sa fiche automatiquement.",
        "Le code s'envoie directement par WhatsApp, par SMS ou par une autre application.",
        "Réglages > Utilisateurs : nommer un co-administrateur, changer le rôle d'une personne ou la radier.",
        "Le propriétaire garde le dernier mot : un co-administrateur peut tout faire, mais ne peut ni modifier ni radier le propriétaire.",
        "Le propriétaire voit dans le journal tout ce que chaque personne a fait, et peut afficher l'activité d'une personne précise.",
        "Fiche d'un proclamateur (homme) : nouvelle rubrique « Accès à l'application » pour le nommer co-administrateur ou lui donner un autre rôle.",
        "Plusieurs rôles à la fois : Surveillant de groupe, Lecteur, ou « Tout » pour un co-administrateur.",
        "Le propriétaire est administrateur et secrétaire de l'assemblée : ces rôles ne sont attribués qu'à lui.",
        "Petite animation à l'ouverture des écrans retirée."
    ),
    12 to listOf(
        "Nouvelle liste « Nouveaux proclamateurs » (Proclamateurs, en haut) : début de chacun et ce qu'il a donné comme premier rapport."
    ),
    11 to listOf(
        "Un nouveau proclamateur est compté à partir de son mois de début : il n'apparaît plus dans les mois précédents (rapports, S-1, tableau de bord, S-21).",
        "Quand vous changez le service (pionnier permanent), vous choisissez le mois d'effet : l'ancien service reste dans les mois passés.",
        "Un proclamateur déplacé ou décédé reste compté jusqu'au mois précédant sa radiation, et plus après."
    ),
    10 to listOf(
        "Rapport S-10 aligné sur le formulaire officiel : l'assistance moyenne utilise les moyennes mensuelles du S-88, divisées par 12.",
        "Année en cours : les actifs, inactifs et redevenus actifs sont calculés sur les mois déjà écoulés (valeurs provisoires), au lieu de compter à tort des inactifs.",
        "PDF du S-10 : en-tête comme le formulaire (numéro, nom, ville, province), territoires, rappel de la lettre au bureau de la prédication, lignes Secrétaire et Date.",
        "Explications du formulaire ajoutées à l'écran du S-10 (actifs, inactifs, territoires de campagnes spéciales)."
    ),
    9 to listOf(
        "Nouvelle icône de l'application : sobre, avec KGN, Mangobo Okapi et le numéro 56 176 (version monochrome pour les icônes thématiques d'Android 13 et plus).",
        "Toutes les dates se saisissent et s'affichent au format jour/mois/année (le calendrier enregistre la date sans changer vos données).",
        "Correction : la barre de recherche ne chevauche plus le sélecteur de mois."
    ),
    8 to listOf(
        "Sauvegarde automatique chaque semaine dans le cloud, avec restauration (Réglages > Sauvegardes dans le cloud).",
        "Journal des modifications : qui a changé quoi et quand.",
        "Conflits de synchronisation : si deux personnes modifient la même fiche, vous choisissez la bonne version.",
        "Si l'application s'arrête, un rapport de problème est proposé au lancement suivant.",
        "Nouveau rôle « Surveillant de groupe » : il voit et saisit seulement les rapports de son groupe.",
        "Rapport reçu par message : collez le texte de WhatsApp, l'application remplit les champs ; modèle de message à envoyer aux proclamateurs.",
        "Recherche globale (en haut du tableau de bord) et filtres rapides ou enregistrés dans la liste des proclamateurs.",
        "Échéances à venir : rapports, S-10 avant le 20 septembre, visite, anniversaires.",
        "Archives des années de service avec comparaison d'une année à l'autre.",
        "S-21 et nouveau S-4 (un rapport ou tous ceux du mois) en PDF plus proches des formulaires officiels.",
        "Envoi d'un PDF directement par WhatsApp ou par e-mail.",
        "Contrôle des données : anomalies signalées, et vérification automatique avant d'exporter S-1, S-10 ou S-88."
    ),
    7 to listOf(
        "Photo du proclamateur (facultative) : ajoutez-la depuis la fiche ; elle remplace les initiales dans les listes et se synchronise.",
        "Écran de connexion refait : logo de l'application, assemblée et numéro, message de bienvenue.",
        "Graphiques : lignes repères et valeurs au toucher d'une barre.",
        "Réglages > Apparence : taille du texte (normale, grande, très grande) et petites vibrations.",
        "Textes et couleurs plus cohérents d'un écran à l'autre."
    ),
    6 to listOf(
        "PDF S-1, S-10, S-88 et S-21 refaits comme les formulaires officiels : bandeau bleu avec le code du formulaire, cases, tableaux et pied de page numéroté.",
        "S-61 : rappel de l'offrande mensuelle de 20 000 FC sous la question sur l'offrande."
    )
)

class MainActivity : AppCompatActivity() {

    internal var photoCallback: ((Uri?) -> Unit)? = null

    override fun attachBaseContext(newBase: Context) {
        val k = when (newBase.getSharedPreferences("ui", 0).getInt("taille", 0)) { 1 -> 1.15f; 2 -> 1.3f; else -> 1f }
        if (k == 1f) { super.attachBaseContext(newBase); return }
        val cfg = android.content.res.Configuration(newBase.resources.configuration)
        cfg.fontScale = cfg.fontScale * k
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 71) { val cb = photoCallback; photoCallback = null; cb?.invoke(if (resultCode == RESULT_OK) data?.data else null) }
    }


    internal lateinit var s: Session
    internal lateinit var db: Db
    internal lateinit var api: Api
    internal lateinit var sync: Sync

    internal lateinit var titleView: TextView
    internal lateinit var backView: TextView
    internal lateinit var syncView: TextView
    internal lateinit var scroll: ScrollView
    internal lateinit var content: LinearLayout
    internal lateinit var header: LinearLayout
    internal lateinit var subView: TextView
    internal lateinit var actionView: TextView
    internal lateinit var nav: LinearLayout
    internal val navIcons = ArrayList<NavIcon>()
    internal val navLabels = ArrayList<TextView>()
    private val navPills = ArrayList<android.widget.FrameLayout>()
    private lateinit var logoView: android.widget.ImageView
    internal var tab = 0
    internal lateinit var brouillons: Brouillons

    internal var backAction: (() -> Unit)? = null
    internal var again: (() -> Unit)? = null
    internal val main = Handler(Looper.getMainLooper())

    internal var pendingUpdate: Pair<Int, String>? = null
    internal var moisCourant: String = previousMonth()
    internal var syncing = false
    internal var syncMessage: String? = null

    internal val green get() = Ui.G
    internal val ink get() = Ui.INK
    internal val grey get() = Ui.GREY

    // ------------------------------------------------------------------ cycle de vie

    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = getSharedPreferences("ui", 0).getInt("theme", 0)
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(when (theme) {
            1 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            2 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })
        super.onCreate(savedInstanceState)
        installCrashHandler()
        Notify.schedule(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 5)
        Ui.apply((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES)
        s = Session(this)
        brouillons = Brouillons(this)
        db = Db(this)
        api = Api(s)
        sync = Sync(db, s, api)

        window.statusBarColor = Ui.GD
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Ui.BG))
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG) }
        header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.GD)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val voile = Color.parseColor("#24FFFFFF")
        logoView = android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher); visibility = View.GONE
            contentDescription = "Okapi Manager"
        }
        backView = TextView(this).apply {
            text = "‹"; textSize = 28f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; includeFontPadding = false
            contentDescription = "Retour"
            background = bg(voile, 14)
            setOnClickListener { goBack() }
        }
        subView = TextView(this).apply { textSize = 14f; setTextColor(Color.parseColor("#C9DAF8")); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        titleView = TextView(this).apply {
            textSize = 22f; setTextColor(Color.WHITE); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(subView); titles.addView(titleView)
        syncView = TextView(this).apply {
            text = "⟳"; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            contentDescription = "Synchroniser"
            background = bg(voile, 14)
            setOnClickListener { syncNow(true) }
        }
        header.addView(logoView, LinearLayout.LayoutParams(dp(46), dp(46)).apply { rightMargin = dp(12) })
        header.addView(backView, LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(12) })
        header.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actionView = TextView(this).apply {
            textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.parseColor("#0A2F6E")); visibility = View.GONE
            setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
            background = bg(Color.WHITE, 14); setPadding(dp(16), 0, dp(16), 0)
        }
        header.addView(actionView, LinearLayout.LayoutParams(-2, dp(44)).apply { leftMargin = dp(8) })
        header.addView(syncView, LinearLayout.LayoutParams(dp(44), dp(44)).apply { leftMargin = dp(8) })
        scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
            clipChildren = false
        }
        scroll.addView(content)

        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Ui.CARD)
            elevation = dp(8).toFloat()
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val items = listOf<Pair<String, () -> Unit>>(
            "Accueil" to { home() }, "Proclamateurs" to { listScreen() }, "Rapports" to { rapportsScreen() },
            "Documents" to { documentsScreen() }, "Réglages" to { reglagesScreen() }
        )
        val largeurs = listOf(1f, 1.35f, 1f, 1.15f, 1f)
        for ((i, item) in items.withIndex()) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                minimumHeight = dp(56)
                setOnClickListener { haptic(this); tab = i; item.second() }
            }
            val ic = NavIcon(this, i)
            val pastille = android.widget.FrameLayout(this)
            pastille.addView(ic, android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            val lb = TextView(this).apply { text = item.first; setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11.5f); gravity = Gravity.CENTER; maxLines = 1 }
            navIcons.add(ic); navLabels.add(lb); navPills.add(pastille)
            col.addView(pastille, LinearLayout.LayoutParams(dp(52), dp(32)))
            col.addView(lb, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) })
            nav.addView(col, LinearLayout.LayoutParams(0, -2, largeurs[i]))
        }
        root.addView(header)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav)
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

    override fun onPause() {
        if (::brouillons.isInitialized) brouillons.capturer()
        super.onPause()
    }

    internal fun goBack() {
        val b = backAction
        if (b != null) b() else finish()
    }

    internal fun route() {
        when {
            !s.loggedIn() -> authScreen()
            s.assembleeId.isEmpty() -> afterLogin()
            else -> {
                home()
                if (intent?.getStringExtra("ecran") == "assistance") { intent.removeExtra("ecran"); reunionsScreen() }
                else { rouvrirSaisie(); dialogueAssistance() }
                showNotesIfNeeded()
            }
        }
    }

    // ------------------------------------------------------------------ utilitaires d'interface

    internal fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()

    internal fun bg(color: Int, radius: Int = 12, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    internal fun bg(f: () -> Unit) = main.post { f() }

    internal fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    internal fun screen(
        title: String, back: (() -> Unit)?, refresh: (() -> Unit)? = null,
        racine: Boolean = false, sous: String? = null,
        build: (LinearLayout) -> Unit
    ) {
        titleView.text = title
        backView.visibility = if (back != null && !racine) View.VISIBLE else View.GONE
        backAction = back
        again = refresh
        brouillons.quitterEcran()
        content.removeAllViews()
        actionView.visibility = View.GONE
        build(content)
        scroll.scrollTo(0, 0)
        content.animate().cancel(); content.alpha = 1f; content.translationY = 0f
        val ready = s.loggedIn() && s.assembleeId.isNotEmpty()
        if (actionView.visibility != View.VISIBLE) syncView.visibility = if (ready) View.VISIBLE else View.GONE
        header.visibility = if (back == null && !s.loggedIn()) View.GONE else View.VISIBLE
        val accueil = ready && title == "Tableau de bord"
        logoView.visibility = if (accueil) View.VISIBLE else View.GONE
        subView.text = sous ?: if (back == null && ready) s.assembleeNom else ""
        subView.visibility = if (subView.text.isEmpty()) View.GONE else View.VISIBLE
        nav.visibility = if (ready) View.VISIBLE else View.GONE
        for (i in navIcons.indices) {
            val on = i == tab
            navIcons[i].tint = if (on) Ui.G else Ui.GREY
            navPills[i].background = if (on) bg(Ui.GL, 16) else null
            navLabels[i].setTextColor(if (on) Ui.G else Ui.GREY)
            navLabels[i].setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }


    internal fun text(
        p: LinearLayout, t: String, size: Float = 15f, bold: Boolean = false,
        color: Int = ink, top: Int = 0
    ): TextView {
        val v = TextView(this)
        v.text = t; v.textSize = size + 1f; v.setTextColor(color)
        if (bold) v.setTypeface(null, Typeface.BOLD)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(v, lp)
        return v
    }

    internal fun button(
        p: LinearLayout, t: String, primary: Boolean = true, top: Int = 10,
        onClick: () -> Unit
    ): MaterialButton {
        val b = MaterialButton(this)
        b.text = t; b.isAllCaps = false; b.textSize = 16f
        b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        b.cornerRadius = dp(14); b.insetTop = 0; b.insetBottom = 0; b.minimumHeight = dp(52)
        b.stateListAnimator = null; b.elevation = 0f
        if (primary) {
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(Ui.G)
            b.setTextColor(Color.WHITE)
        } else {
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(Ui.GL)
            b.setTextColor(Ui.G)
        }
        b.setOnClickListener { haptic(b); onClick() }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(b, lp)
        return b
    }

    internal fun card(p: LinearLayout, top: Int = 10): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = bg(Ui.CARD, 20, Ui.LINE)
        c.setPadding(dp(16), dp(16), dp(16), dp(16))
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(top)
        p.addView(c, lp)
        return c
    }

    internal fun field(
        p: LinearLayout, hint: String, value: String = "",
        type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
        multi: Boolean = false
    ): EditText {
        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle)
        til.hint = hint
        til.setBoxCornerRadii(dp(14).toFloat(), dp(14).toFloat(), dp(14).toFloat(), dp(14).toFloat())
        til.boxBackgroundColor = Ui.CARD
        til.setBoxStrokeColorStateList(android.content.res.ColorStateList.valueOf(Ui.G))
        val et = TextInputEditText(til.context)
        et.inputType = if (multi) type or InputType.TYPE_TEXT_FLAG_MULTI_LINE else type
        if (multi) et.minLines = 3
        et.setText(value)
        til.addView(et)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.topMargin = dp(10)
        p.addView(til, lp)
        return et
    }

    internal fun dateField(p: LinearLayout, hint: String, value: String): EditText {
        val et = field(p, hint, jjmmaaaa(value), InputType.TYPE_NULL)
        et.tag = if (value.length == 10) value else ""
        et.isFocusable = false
        et.isClickable = true
        et.setOnClickListener {
            val cal = Calendar.getInstance()
            val cur = et.isoDate()
            if (cur.length == 10) {
                cal.set(cur.substring(0, 4).toInt(), cur.substring(5, 7).toInt() - 1, cur.substring(8, 10).toInt())
            }
            DatePickerDialog(this, { _, y, m, d ->
                val iso = String.format("%04d-%02d-%02d", y, m + 1, d)
                et.tag = iso
                et.setText(jjmmaaaa(iso))
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        et.setOnLongClickListener { et.tag = ""; et.setText(""); true }
        return et
    }

    internal fun spinner(
        p: LinearLayout, label: String, options: List<String>, sel: Int,
        sections: Map<Int, String> = emptyMap(), badges: List<String>? = null, alertes: Set<Int> = emptySet()
    ): Spinner {
        text(p, label, 13f, color = grey, top = 10)
        val sp = SheetSpinner(this)
        sp.titre = label; sp.sections = sections; sp.badges = badges; sp.alertes = alertes
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, options)
        sp.setSelection(sel.coerceIn(0, maxOf(0, options.size - 1)))
        val box = LinearLayout(this)
        box.background = bg(Ui.CARD, 14, Ui.LINE)
        box.setPadding(dp(6), 0, dp(6), 0)
        box.addView(sp, LinearLayout.LayoutParams(-1, dp(50)))
        p.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        return sp
    }

    internal fun confirm(msg: String, ok: String = "Confirmer", then: () -> Unit) {
        AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton(ok) { _, _ -> then() }
            .setNegativeButton("Annuler", null).show()
    }

    internal fun previousMonth(): String {
        val c = Calendar.getInstance()
        c.add(Calendar.MONTH, -1)
        return String.format("%04d-%02d-01", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    internal fun shiftMonth(iso: String, delta: Int): String {
        val c = Calendar.getInstance()
        c.set(iso.substring(0, 4).toInt(), iso.substring(5, 7).toInt() - 1, 1)
        c.add(Calendar.MONTH, delta)
        return String.format("%04d-%02d-01", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    internal fun versionCode(): Int = try {
        val pi = packageManager.getPackageInfo(packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    } catch (e: Exception) {
        0
    }

    internal fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    internal fun groupName(id: String): String {
        if (id.isBlank()) return ""
        val g = db.all("groupes").firstOrNull { it.str("id") == id } ?: return ""
        val n = g.str("numero")
        return if (n.isNotBlank()) "Groupe $n" + (if (g.str("nom").isNotBlank() && g.str("nom") != "Groupe $n") " – " + g.str("nom") else "")
        else g.str("nom")
    }

    // ------------------------------------------------------------------ connexion

    internal fun authScreen(msg: String? = null) {
        screen("Okapi Manager", null) { c ->
            val hero = LinearLayout(this)
            hero.orientation = LinearLayout.VERTICAL; hero.gravity = Gravity.CENTER
            hero.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Ui.GD, Ui.G)).apply { cornerRadius = dp(24).toFloat() }
            hero.setPadding(dp(20), dp(34), dp(20), dp(30))
            val logo = android.widget.ImageView(this).apply { setImageResource(R.mipmap.ic_launcher_round); elevation = dp(6).toFloat() }
            hero.addView(logo, LinearLayout.LayoutParams(dp(96), dp(96)))
            hero.addView(TextView(this).apply { text = "Okapi Manager"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
            hero.addView(TextView(this).apply { text = "Gestion des proclamateurs"; textSize = 14f; setTextColor(Color.parseColor("#CFE0FA")); gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
            hero.addView(TextView(this).apply { text = "Mangobo Okapi · n° 56 176"; textSize = 12f; setTextColor(Color.parseColor("#9DB8E3")); gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
            c.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

            text(c, "Bienvenue", 20f, true, Ui.INK, 18)
            text(c, "Entrez le code d'accès que l'administrateur vous a donné, puis votre nom complet tel qu'il figure dans la liste de l'assemblée.", 14f, color = grey, top = 4)
            val codeF = field(c, "Code d'accès", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
            val nomF = field(c, "Votre nom complet (prénom, nom, postnom)", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
            val err = text(c, msg ?: "", 14f, color = Ui.RED, top = 8)
            button(c, "Entrer", true, 12) {
                val cd = codeF.text.toString().trim()
                val nm = nomF.text.toString().trim()
                if (cd.isEmpty()) { err.text = "Entrez le code d'accès."; return@button }
                if (nm.split(Regex("\\s+")).size < 2) { err.text = "Écrivez votre nom complet (prénom et nom)."; return@button }
                err.text = "Vérification…"
                Thread {
                    try {
                        api.codeLogin(cd, nm)
                        bg { afterLogin() }
                    } catch (x: ApiError) {
                        bg { err.text = x.message }
                    } catch (x: Exception) {
                        bg { err.text = "Pas de connexion Internet." }
                    }
                }.start()
            }

            // Propriétaire : connexion par e-mail (reste disponible)
            val adm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
            val lien = text(c, "Propriétaire : se connecter avec e-mail et mot de passe", 13f, color = Ui.G, top = 22)
            c.addView(adm, LinearLayout.LayoutParams(-1, -2))
            lien.setOnClickListener { adm.visibility = if (adm.visibility == android.view.View.GONE) android.view.View.VISIBLE else android.view.View.GONE }
            val email = field(adm, "Adresse e-mail", s.email, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            val pass = field(adm, "Mot de passe", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            button(adm, "Se connecter", false, 8) {
                val e = email.text.toString().trim()
                val p = pass.text.toString()
                if (e.isEmpty() || !e.contains("@")) { err.text = "Entrez une adresse e-mail valide."; return@button }
                if (p.length < 6) { err.text = "Le mot de passe doit avoir au moins 6 caractères."; return@button }
                err.text = "Connexion en cours…"
                Thread {
                    try {
                        api.signIn(e, p)
                        bg { afterLogin() }
                    } catch (x: ApiError) {
                        bg { err.text = x.message }
                    } catch (x: Exception) {
                        bg { err.text = "Pas de connexion Internet." }
                    }
                }.start()
            }
        }
    }

    internal fun afterLogin() {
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

    internal fun setupScreen(msg: String? = null) {
        screen("Bienvenue", null) { c ->
            text(c, s.email, 13f, color = grey)
            val err = text(c, msg ?: "", 14f, color = Ui.RED, top = 4)
            val k1 = card(c, 12)
            text(k1, "Rejoindre une assemblée", 17f, true)
            text(k1, "Utilisez le code d'accès personnel donné par votre administrateur, sur l'écran de connexion, avec votre nom complet.", 13f, color = grey, top = 2)
            button(k1, "J'ai un code d'accès", true, 10) { logout() }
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

    internal fun logout() {
        val dirty = db.dirtyCount()
        val msg = if (dirty > 0)
            "$dirty modification(s) ne sont pas encore envoyées et seront perdues. Se déconnecter quand même ?"
        else "Se déconnecter de cet appareil ?"
        confirm(msg, "Se déconnecter") {
            val seen = s.seenNotes
            db.wipe()
            brouillons.toutEffacer()
            s.clear()
            s.seenNotes = seen
            authScreen()
        }
    }

    // ------------------------------------------------------------------ synchronisation

    internal fun syncNow(manual: Boolean) {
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
                    db.wipe(); brouillons.toutEffacer(); s.assembleeId = ""; s.role = ""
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

    internal fun syncSoon() {
        Thread {
            sync.run()
            bg { again?.invoke() }
        }.start()
    }

    internal fun syncLine(): String {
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

    internal fun home() {
        tab = 0
        if (s.role == "surveillant") rapportsScreen() else dashboardScreen()
        sauvegardeAutoSiBesoin()
        showCrashIfAny()
    }

    // ------------------------------------------------------------------ liste des proclamateurs

    internal var fQuery = ""
    internal var fGroupe = ""
    internal var fStatut = "membres"

    internal val filtres = linkedMapOf(
        "membres" to "Membres de l'assemblée",
        "tous" to "Tous",
        "sans_rapport" to "Sans rapport ce mois-ci",
        "sans_groupe" to "Sans groupe",
        "sans_tel" to "Sans téléphone",
        "sans_sexe" to "Sexe non renseigné",
        "baptises" to "Baptisés",
        "non_baptises" to "Non baptisés",
        "anciens" to "Anciens",
        "assistants" to "Assistants",
        "perm" to "Pionniers permanents",
        "inactifs" to "Inactifs (6 mois sans activité)",
        "deplaces" to "Déplacés",
        "decedes" to "Décédés",
        "hommes" to "Hommes (frères)",
        "femmes" to "Femmes (sœurs)"
    )

    internal var fTri = "nom"

    internal val tris = linkedMapOf(
        "nom" to "Ordre alphabétique (par nom, avec lettres)",
        "prenom" to "Ordre alphabétique (par prénom)",
        "groupe" to "Par groupe de prédication",
        "fonction" to "Par fonction (anciens, assistants, pionniers…)",
        "bapteme" to "Ancienneté de baptême (du plus ancien)",
        "age" to "Âge (du plus âgé au plus jeune)"
    )

    internal fun filtresPerso(): List<JSONObject> = try {
        val a = JSONArray(getSharedPreferences("ui", 0).getString("filtres", "[]")); (0 until a.length()).map { a.getJSONObject(it) }
    } catch (_: Exception) { emptyList() }

    internal fun enregistrerFiltre() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val nom = field(box, "Nom du filtre", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        AlertDialog.Builder(this).setTitle("Enregistrer ce filtre").setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val n = nom.text.toString().trim(); if (n.isEmpty()) return@setPositiveButton
                val a = JSONArray(filtresPerso().filter { it.str("nom") != n }.map { it.toString() }.map { JSONObject(it) })
                a.put(JSONObject().put("nom", n).put("statut", fStatut).put("groupe", fGroupe).put("tri", fTri))
                getSharedPreferences("ui", 0).edit().putString("filtres", a.toString()).apply()
                ok(); listScreen()
            }.setNeutralButton("Supprimer un filtre") { _, _ ->
                val l = filtresPerso()
                if (l.isEmpty()) toast("Aucun filtre enregistré.") else AlertDialog.Builder(this).setTitle("Supprimer quel filtre ?")
                    .setItems(l.map { it.str("nom") }.toTypedArray()) { _, i ->
                        val a = JSONArray(); l.forEachIndexed { j, o -> if (j != i) a.put(o) }
                        getSharedPreferences("ui", 0).edit().putString("filtres", a.toString()).apply(); listScreen()
                    }.show()
            }.setNegativeButton("Annuler", null).show()
    }

    /** Panneau « Filtrer et trier » ouvert ou fermé sur la liste des proclamateurs. */
    internal var panneauFiltres = false

    internal fun listScreen() {
        tab = 1
        val nbMembres = db.all("proclamateurs").count { it.str("statut") == "membre" }
        screen("Proclamateurs", { home() }, refresh = { if (titleView.text == "Proclamateurs") listScreen() }, racine = true, sous = "$nbMembres membres") { c ->
            val search = field(c, "Rechercher un nom", fQuery, InputType.TYPE_CLASS_TEXT)
            val panneau = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val barre = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            var bascule: TextView? = null
            bascule = button(barre, if (panneauFiltres) "Filtrer et trier  ▴" else "Filtrer et trier  ▾", false, 0) {
                panneauFiltres = !panneauFiltres
                panneau.visibility = if (panneauFiltres) View.VISIBLE else View.GONE
                bascule?.text = if (panneauFiltres) "Filtrer et trier  ▴" else "Filtrer et trier  ▾"
            }
            (bascule.layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = 1f }
            if (s.canWrite()) {
                val ajout = button(barre, "+ Ajouter", true, 0) { ficheScreen(null) }
                (ajout.layoutParams as LinearLayout.LayoutParams).apply { width = ViewGroup.LayoutParams.WRAP_CONTENT; leftMargin = dp(8) }
            }
            c.addView(barre, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            panneau.visibility = if (panneauFiltres) View.VISIBLE else View.GONE
            c.addView(panneau, LinearLayout.LayoutParams(-1, -2))
            val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
            val gIds = listOf("") + groupes.map { it.str("id") }
            val gNames = listOf("Tous les groupes") + groupes.map { groupName(it.str("id")) }
            val sg = spinner(panneau, "Groupe", gNames, gIds.indexOf(fGroupe).coerceAtLeast(0))
            val stKeys = filtres.keys.toList()
            val bookN = Book(db); val tousN = db.all("proclamateurs"); val refN = currentMonthIso()
            val nombres = stKeys.map { appliquerFiltre(it, tousN, bookN, refN).size }
            val verifier = setOf("sans_rapport", "sans_groupe", "sans_tel", "sans_sexe")
            val ss = spinner(panneau, "Afficher", filtres.values.toList(), stKeys.indexOf(fStatut).coerceAtLeast(0),
                sections = mapOf(
                    stKeys.indexOf("membres") to "Général", stKeys.indexOf("sans_rapport") to "À vérifier",
                    stKeys.indexOf("baptises") to "Statut et service", stKeys.indexOf("hommes") to "Genre"),
                badges = nombres.map { it.toString() },
                alertes = stKeys.indices.filter { stKeys[it] in verifier && nombres[it] > 0 }.toSet())
            val triKeys = tris.keys.toList()
            val st = spinner(panneau, "Présenter par", tris.values.toList(), triKeys.indexOf(fTri).coerceAtLeast(0))
            val perso = filtresPerso()
            if (perso.isNotEmpty()) {
                val sp = spinner(panneau, "Mes filtres enregistrés", listOf("— choisir —") + perso.map { it.str("nom") }, 0)
                sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        if (pos > 0) { val f = perso[pos - 1]; fStatut = f.str("statut"); fGroupe = f.str("groupe"); fTri = f.str("tri"); listScreen() }
                    }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            }
            button(panneau, "Enregistrer ce filtre sous un nom", false, 6) { enregistrerFiltre() }
            button(c, "Nouveaux proclamateurs et premier rapport", false, 8) { nouveauxScreen() }
            val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(listBox, LinearLayout.LayoutParams(-1, -2))

            fun render() {
                listBox.removeAllViews()
                val book = Book(db)
                var rows = db.all("proclamateurs")
                val ref = currentMonthIso()
                rows = appliquerFiltre(fStatut, rows, book, ref)
                if (fGroupe.isNotEmpty()) rows = rows.filter { it.str("groupe_id") == fGroupe }
                val q = fQuery.trim().lowercase()
                if (q.isNotEmpty()) rows = rows.filter { nomComplet(it).lowercase().contains(q) }
                fun fonctionDe(o: JSONObject): String = when {
                    o.str("privilege") == "ancien" -> "Anciens"
                    o.str("privilege") == "assistant_ministeriel" -> "Assistants"
                    o.str("service") == "pionnier_permanent" -> "Pionniers permanents"
                    else -> "Proclamateurs"
                }
                fun cleGroupe(o: JSONObject): Pair<Int, String> {
                    val g = db.get("groupes", o.str("groupe_id"))
                    return if (g == null || o.str("groupe_id").isBlank()) 9999 to "Sans groupe"
                    else g.optInt("numero", 9998) to groupName(g.str("id"))
                }
                val ordreFonction = listOf("Anciens", "Assistants", "Pionniers permanents", "Proclamateurs")
                var sections: List<Pair<String, List<JSONObject>>> = when (fTri) {
                    "prenom" -> listOf("" to rows.sortedBy { (it.str("prenom") + " " + it.str("nom")).lowercase() })
                    "groupe" -> rows.groupBy { cleGroupe(it) }.toList().sortedBy { it.first.first }
                        .map { it.first.second to it.second.sortedBy { o -> cleTri(o) } }
                    "fonction" -> rows.groupBy { fonctionDe(it) }.toList().sortedBy { ordreFonction.indexOf(it.first) }
                        .map { it.first to it.second.sortedBy { o -> cleTri(o) } }
                    "bapteme" -> listOf("" to rows.sortedWith(compareBy({ it.str("date_bapteme").ifBlank { "9999" } }, { cleTri(it) })))
                    "age" -> listOf("" to rows.sortedWith(compareBy({ it.str("date_naissance").ifBlank { "9999" } }, { cleTri(it) })))
                    else -> rows.sortedBy { cleTri(it) }.groupBy { it.str("nom").take(1).uppercase().ifBlank { "#" } }.toList()
                }
                text(listBox, "${rows.size} résultat(s) · ${filtres[fStatut]}" + (if (fGroupe.isNotEmpty()) " · ${groupName(fGroupe)}" else ""), 12f, color = grey, top = 10)
                if (rows.isEmpty()) vide(listBox, "👤", "Aucun proclamateur", "Changez le filtre ou la recherche, ou ajoutez-en un.")
                for ((titre, liste) in sections) {
                    if (titre.isNotBlank()) {
                        val h = text(listBox, if (fTri == "nom") titre else "$titre  ·  ${liste.size}", if (fTri == "nom") 15f else 14f, true, green, 16)
                        h.letterSpacing = 0.04f
                    }
                    for (o in liste) {
                        val infos = ArrayList<String>()
                        if (fTri != "groupe") groupName(o.str("groupe_id")).takeIf { it.isNotBlank() }?.let { infos.add(it) }
                        if (o.str("statut") == "membre") infos.add(if (o.str("date_bapteme").isBlank()) "Non baptisé" else "Baptisé")
                        if (fTri == "bapteme" && o.str("date_bapteme").isNotBlank()) infos.add("depuis " + o.str("date_bapteme").substring(0, 4))
                        if (fTri == "age" && o.str("date_naissance").isNotBlank())
                            infos.add("né(e) en " + o.str("date_naissance").substring(0, 4))
                        val chips = if (fTri == "fonction") profilChips(o).filter { it.first != titre.removeSuffix("s") } else profilChips(o)
                        personRow(listBox, o, infos.joinToString(" · "), chips, null, 6) { ficheScreen(o.str("id")) }
                    }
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
            st.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { fTri = triKeys[pos]; render() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            ss.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { fStatut = stKeys[pos]; render() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            render()
        }
    }

    // ------------------------------------------------------------------ fiche d'un proclamateur (S-21)

    internal var anneeFiche: Int = serviceYearStart(currentMonthIso())

    internal fun ficheScreen(id: String?) {
        tab = 1
        val existing = if (id != null) db.get("proclamateurs", id) else null
        val o = existing ?: JSONObject().apply {
            put("id", newId()); put("assemblee_id", s.assembleeId)
            put("statut", "membre"); put("service", "aucun"); put("esperance", "autre_brebis")
            put("sourd", false); put("aveugle", false); put("prive_liberte", false); put("isole", false)
            put("deleted_at", JSONObject.NULL)
        }
        val ro = !s.canWrite()
        screen(if (existing == null) "Nouveau proclamateur" else nomComplet(o), { listScreen() }) { c ->
            // --- en-tête de la fiche
            var actionsContact: LinearLayout? = null
            if (existing != null) {
                val tete = card(c, 0)
                val ligne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                ligne.addView(avatar(o, 68), LinearLayout.LayoutParams(dp(68), dp(68)).apply { rightMargin = dp(14) })
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(this).apply { text = nomComplet(o); textSize = 19f; setTextColor(ink); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) })
                val puces = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (p in profilChips(o)) chip(puces, p.first, p.second, p.third)
                groupName(o.str("groupe_id")).takeIf { it.isNotBlank() }?.let { chip(puces, it, Ui.BLUE_L, Ui.BLUE) }
                col.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(puces) },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
                ligne.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                tete.addView(ligne)
                actionsContact = tete
            }
            // --- identité
            val bodyI = section(c, "Identité", "", true)
            val photo = if (!ro) blocPhoto(bodyI, o) else null
            val nom = field(bodyI, "Nom *", o.str("nom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
            val (cl, cr) = colonnes(bodyI)
            val postnom = field(cl, "Postnom", o.str("postnom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
            val prenom = field(cr, "Prénom", o.str("prenom"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
            val (sl, sr) = colonnes(bodyI)
            val sexeKeys = Labels.sexes.keys.toList()
            val sexe = spinner(sl, "Sexe", Labels.sexes.values.toList(), sexeKeys.indexOf(o.str("sexe")).coerceAtLeast(0))
            val groupes = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
            val gIds = listOf("") + groupes.map { it.str("id") }
            val groupe = spinner(sr, "Groupe", listOf("Aucun") + groupes.map { groupName(it.str("id")) },
                gIds.indexOf(o.str("groupe_id")).coerceAtLeast(0))

            // --- service
            val prKeys = Labels.privileges.keys.toList()
            val seKeys = Labels.services.keys.toList()
            val bodyS = section(c, "Service et baptême", resumeService(o), true)
            val (pl, pr) = colonnes(bodyS)
            val priv = spinner(pl, "Ancien / assistant", Labels.privileges.values.toList(), prKeys.indexOf(o.str("privilege")).coerceAtLeast(0))
            val serv = spinner(pr, "Pionnier permanent", Labels.services.values.toList(), seKeys.indexOf(o.str("service")).coerceAtLeast(0))
            val (dl, dr) = colonnes(bodyS)
            val bapt = dateField(dl, "Baptême", o.str("date_bapteme"))
            val naiss = dateField(dr, "Naissance", o.str("date_naissance"))
            val esKeys = Labels.esperances.keys.toList()
            val stKeys = Labels.statuts.keys.toList()
            // Mois à partir duquel un nouveau service, un début ou une radiation s'applique (jamais avant)
            val refMois = currentMonthIso()
            val moisChoix = (-36..1).map { addMonths(refMois, it) }.reversed()
            val moisLabels = moisChoix.map { Labels.moisLong(it) }
            val depuis = spinner(bodyS, if (existing == null) "Début de l'activité (compté à partir de ce mois)" else "Changement de service ou de situation : effectif à partir de",
                moisLabels, moisChoix.indexOf(refMois).coerceAtLeast(0))
            val (el, er) = colonnes(bodyS)
            val esp = spinner(el, "Espérance", Labels.esperances.values.toList(), esKeys.indexOf(o.str("esperance")).coerceAtLeast(0))
            val statut = spinner(er, "Situation", Labels.statuts.values.toList(), stKeys.indexOf(o.str("statut")).coerceAtLeast(0))
            fun appliquerSexe() {
                if (sexeKeys[sexe.selectedItemPosition] == "F") { priv.setSelection(0); priv.isEnabled = false } else priv.isEnabled = !ro
            }
            appliquerSexe()
            sexe.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { appliquerSexe() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }

            // --- contacts
            val bodyC = section(c, "Contacts", listOf(o.str("telephone"), o.str("adresse")).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Aucun contact" }, false)
            val tel = field(bodyC, "Téléphone", o.str("telephone"), InputType.TYPE_CLASS_PHONE)
            boutonsContact(actionsContact ?: bodyC, tel)
            val mail = field(bodyC, "E-mail", o.str("email"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
            val adr = field(bodyC, "Adresse", o.str("adresse"))
            val urg = field(bodyC, "Personne à contacter en cas d'urgence", o.str("contact_urgence"))

            // --- situations particulières et notes
            fun sw(p: LinearLayout, label: String, v: Boolean): Switch {
                val x = Switch(this); x.text = label; x.isChecked = v; x.isEnabled = !ro
                p.addView(x, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                return x
            }
            val nb = listOf("sourd", "aveugle", "prive_liberte", "isole").count { o.optBoolean(it) }
            val bodyP = section(c, "Situations particulières et notes", if (nb > 0) "$nb situation(s) indiquée(s)" else "Sourd, aveugle, privé de liberté, isolé, notes", false)
            val sourd = sw(bodyP, "Sourd (langue des signes)", o.optBoolean("sourd"))
            val aveugle = sw(bodyP, "Aveugle", o.optBoolean("aveugle"))
            val prive = sw(bodyP, "Privé de liberté (prison, hôpital psychiatrique…)", o.optBoolean("prive_liberte"))
            val isole = sw(bodyP, "Vit dans un endroit isolé", o.optBoolean("isole"))
            val notes = field(bodyP, "Notes", o.str("notes"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, true)

            if (existing != null && s.isAdmin() && o.str("sexe") == "M") {
                val bodyA = section(c, "Accès à l'application", "Co-administrateur ou autre rôle", false)
                val info = text(bodyA, "Chargement…", 13f, color = grey, top = 4)
                var membre: JSONObject? = null
                var proprio = false
                button(bodyA, "Nommer co-administrateur ou donner des rôles", true, 8) {
                    if (proprio) toast("C'est le propriétaire : son rôle ne peut pas être modifié.")
                    else accesDialog(o.str("id"), nomComplet(o), membre)
                }
                Thread {
                    try {
                        val rows = api.select("membres_app", "select=id,user_id,role,roles,groupe_id,assemblees(cree_par)&proclamateur_id=eq.${o.str("id")}&limit=1")
                        bg {
                            if (rows.length() > 0) {
                                val m = rows.getJSONObject(0)
                                membre = m
                                proprio = m.optJSONObject("assemblees")?.optString("cree_par") == m.getString("user_id")
                                info.text = if (proprio) "Propriétaire, administrateur et secrétaire." else "Rôles actuels : " + rolesLabel(rolesDe(m))
                            } else info.text = "Pas encore d'accès. Le bouton génère un code à lui envoyer."
                        }
                    } catch (x: Exception) { bg { info.text = "Indisponible hors connexion." } }
                }.start()
            }

            if (ro) {
                for (v in listOf(nom, postnom, prenom, naiss, bapt, tel, mail, adr, urg, notes)) v.isEnabled = false
                for (v in listOf(sexe, esp, priv, serv, groupe, statut, depuis)) v.isEnabled = false
            } else {
                setAction("Enregistrer") {
                    val n = nom.text.toString().trim()
                    if (n.isEmpty()) { toast("Le nom est obligatoire."); return@setAction }
                    fun put(k: String, v: String) { o.put(k, if (v.isBlank()) JSONObject.NULL else v.trim()) }
                    put("nom", n); put("postnom", postnom.text.toString()); put("prenom", prenom.text.toString())
                    put("sexe", sexeKeys[sexe.selectedItemPosition])
                    put("date_naissance", naiss.isoDate()); put("date_bapteme", bapt.isoDate())
                    o.put("esperance", esKeys[esp.selectedItemPosition])
                    put("privilege", if (sexeKeys[sexe.selectedItemPosition] == "F") "" else prKeys[priv.selectedItemPosition])
                    val moisEff = moisChoix[depuis.selectedItemPosition]
                    val ancienService = o.str("service").ifBlank { "aucun" }
                    val nouveauService = seKeys[serv.selectedItemPosition]
                    if (existing == null) {
                        o.put("mois_debut", moisEff)
                        if (nouveauService != "aucun") o.put("service_histo", org.json.JSONArray().put(JSONObject().put("mois", moisEff).put("service", nouveauService).put("avant", "aucun")))
                    } else if (nouveauService != ancienService) {
                        val h = org.json.JSONArray(o.optJSONArray("service_histo")?.toString() ?: "[]")
                        val libre = JSONObject().put("mois", moisEff).put("service", nouveauService).put("avant", if (h.length() == 0) ancienService else h.getJSONObject(0).optString("avant", "aucun"))
                        val out = org.json.JSONArray()
                        for (i in 0 until h.length()) { val e = h.getJSONObject(i); if (!e.optString("mois").startsWith(moisEff.substring(0, 7))) out.put(e) }
                        out.put(libre)
                        o.put("service_histo", out)
                    }
                    o.put("service", nouveauService)
                    put("groupe_id", gIds[groupe.selectedItemPosition])
                    val nouveauStatut = stKeys[statut.selectedItemPosition]
                    if (nouveauStatut != "membre" && o.str("statut") == "membre") o.put("mois_fin", addMonths(moisEff, -1).let { if (existing == null) moisEff else it })
                    if (nouveauStatut == "membre") o.put("mois_fin", JSONObject.NULL)
                    o.put("statut", nouveauStatut)
                    put("telephone", tel.text.toString()); put("email", mail.text.toString())
                    put("adresse", adr.text.toString()); put("contact_urgence", urg.text.toString())
                    o.put("sourd", sourd.isChecked); o.put("aveugle", aveugle.isChecked)
                    o.put("prive_liberte", prive.isChecked); o.put("isole", isole.isChecked)
                    put("notes", notes.text.toString())
                    db.save("proclamateurs", o, true)
                    brouillons.enregistre()
                    syncSoon()
                    ok()
                    listScreen()
                }
            }
            // --- fiche S-21 (repliée)
            if (existing != null) {
                val bodyF = section(c, "Fiche d'activité S-21", "Mois, cours, heures · année de service ${anneeLabel(anneeFiche)}", false)
                s21Section(bodyF, o)
                if (!ro) button(c, "Supprimer ce proclamateur", false, 16) {
                    confirm("Supprimer ${nomComplet(o)} ? Ses rapports ne seront plus affichés.", "Supprimer") {
                        o.put("deleted_at", nowIso())
                        db.save("proclamateurs", o, true)
                        brouillons.enregistre()
                        syncSoon()
                        listScreen()
                    }
                }
            }
            if (!ro) {
                val id0 = if (existing == null) null else o.str("id")
                brouillons.garder("fiche:${id0 ?: "nouveau"}", route("fiche", "id" to id0), c, nouveau = existing == null,
                    autres = listOfNotNull(photo))
            }
        }
    }

    private fun resumeService(o: JSONObject): String =
        listOf(Labels.privileges[o.str("privilege")]?.takeIf { o.str("privilege").isNotBlank() },
            Labels.services[o.str("service")]?.takeIf { o.str("service") != "aucun" },
            if (o.str("date_bapteme").isBlank()) "Non baptisé" else "Baptisé")
            .filterNotNull().joinToString(" · ")

    /** Deux colonnes côte à côte. */
    internal fun colonnes(p: LinearLayout): Pair<LinearLayout, LinearLayout> {
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
        val a = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val b = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        row.addView(a, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
        p.addView(row, LinearLayout.LayoutParams(-1, -2))
        return a to b
    }

    /** Section repliable : un en-tête (titre, résumé, flèche) et un corps. */
    internal fun section(p: LinearLayout, titre: String, resume: String, ouvert: Boolean): LinearLayout {
        val k = card(p, 12)
        val head = LinearLayout(this); head.orientation = LinearLayout.HORIZONTAL; head.gravity = Gravity.CENTER_VERTICAL
        val col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL
        col.addView(TextView(this).apply { text = titre; textSize = 17f; setTextColor(Ui.INK); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) })
        if (resume.isNotBlank()) col.addView(TextView(this).apply { text = resume; textSize = 13.5f; setTextColor(Ui.GREY); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        head.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val arrow = TextView(this).apply { text = if (ouvert) "⌃" else "⌄"; textSize = 20f; setTextColor(Ui.GREY) }
        head.addView(arrow)
        k.addView(head)
        val body = LinearLayout(this); body.orientation = LinearLayout.VERTICAL
        body.visibility = if (ouvert) View.VISIBLE else View.GONE
        body.setTag(R.id.fleche_section, arrow)
        k.addView(body)
        head.setOnClickListener {
            val on = body.visibility != View.VISIBLE
            body.visibility = if (on) View.VISIBLE else View.GONE
            arrow.text = if (on) "⌃" else "⌄"
        }
        return body
    }

    /** Bouton d'action en haut de l'écran (Enregistrer). */
    internal fun setAction(label: String, fn: () -> Unit) {
        actionView.text = label
        actionView.visibility = View.VISIBLE
        actionView.setOnClickListener { fn() }
        syncView.visibility = View.GONE
    }

    /** Reproduit la fiche S-21 : un mois par ligne, de septembre à août, avec les totaux. */
    internal fun s21Section(c: LinearLayout, p: JSONObject) {
        val pid = p.str("id")
        val yr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val prev = TextView(this).apply { text = "◀"; textSize = 20f; setPadding(dp(12), dp(6), dp(12), dp(6)); setTextColor(green) }
        val next = TextView(this).apply { text = "▶"; textSize = 20f; setPadding(dp(12), dp(6), dp(12), dp(6)); setTextColor(green) }
        val lab = TextView(this).apply {
            text = "Année de service ${anneeLabel(anneeFiche)}"; textSize = 15f; gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD); setTextColor(ink)
        }
        prev.setOnClickListener { anneeFiche--; ficheScreen(pid) }
        next.setOnClickListener { anneeFiche++; ficheScreen(pid) }
        yr.addView(prev); yr.addView(lab, LinearLayout.LayoutParams(0, -2, 1f)); yr.addView(next)
        c.addView(yr, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        fun row(parent: LinearLayout, cells: List<String>, bold: Boolean, bgc: Int? = null): LinearLayout {
            val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
            if (bgc != null) r.setBackgroundColor(bgc)
            r.setPadding(dp(6), dp(8), dp(6), dp(8))
            val w = listOf(1.5f, 1.1f, 1f, 0.9f, 1f)
            for ((i, t) in cells.withIndex()) {
                val tv = TextView(this); tv.text = t; tv.textSize = if (i == 0) 13.5f else 13f
                tv.setTextColor(ink); if (bold) tv.setTypeface(null, Typeface.BOLD)
                if (i > 0) tv.gravity = Gravity.CENTER
                r.addView(tv, LinearLayout.LayoutParams(0, -2, w[i]))
            }
            parent.addView(r, LinearLayout.LayoutParams(-1, -2))
            return r
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(Ui.CARD, 10, Ui.LINE)
        }
        c.addView(box, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        val book = Book(db)
        val mois12 = serviceMonths(anneeFiche)
        val lab12 = mois12.map { shortMonth(it).take(3) }
        c.addView(BarChart(this, lab12, listOf(mois12.map { (book.rapport(pid, it)?.optDouble("heures", 0.0) ?: 0.0).toFloat() }), listOf(Ui.G)),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        text(c, "Heures de service par mois", 11f, color = grey, top = 2)
        row(box, listOf("Mois", "Participé", "Cours", "Aux.", "Heures"), true, Ui.GL)
        var cours = 0; var heures = 0.0; var part = 0
        val ref = currentMonthIso()
        for (m in serviceMonths(anneeFiche)) {
            val r = book.rapport(pid, m)
            val participe = r != null && book.participe(pid, m)
            if (participe) part++
            cours += r?.optInt("cours_bibliques") ?: 0
            heures += r?.optDouble("heures", 0.0) ?: 0.0
            val cells = listOf(
                shortMonth(m) + when (serviceDuMois(p, m)) { "pionnier_permanent" -> " · PP"; else -> "" },
                if (r == null) (if (m > ref || !book.membreEn(p, m)) "" else "—") else if (participe) "✓" else "✗",
                if (r != null && r.optInt("cours_bibliques") > 0) r.optInt("cours_bibliques").toString() else "",
                if (r != null && r.optBoolean("pionnier_auxiliaire")) "✓" else "",
                if (r != null && r.optDouble("heures", 0.0) > 0) fmtNum(r.optDouble("heures")) else ""
            )
            val line = row(box, cells, false)
            line.setOnClickListener { rapportEdit(pid, m, { ficheScreen(pid) }) }
            val obs = r?.str("remarques") ?: ""
            if (obs.isNotBlank()) text(box, "   ↳ $obs", 12f, color = grey, top = 0).setPadding(dp(8), 0, dp(8), dp(4))
        }
        row(box, listOf("Total", "$part mois", cours.toString(), "", fmtNum(heures)), true, Ui.GL)
        text(c, "Touchez un mois pour saisir ou modifier son rapport.", 12f, color = grey, top = 6)
        button(c, "Exporter cette fiche en PDF", false, 8) { exportS21(p, anneeFiche) }
    }

    internal fun exportS21(p: JSONObject, start: Int) {
        val pid = p.str("id")
        val book = Book(db)
        val b = PdfBuilder()
        b.footer = "Assemblée ${s.assembleeNom}"
        b.header("S-21", "ACTIVITÉ DU PROCLAMATEUR", "Fiche du dossier de l'assemblée")
        b.fields(listOf("Nom" to nomComplet(p), "Année de service" to anneeLabel(start),
            "Date de naissance" to p.str("date_naissance").let { if (it.length == 10) dateFr(it) else "" },
            "Date de baptême" to p.str("date_bapteme").let { if (it.length == 10) dateFr(it) else "" }))
        b.checks(listOf("Homme" to (p.str("sexe") == "M"), "Femme" to (p.str("sexe") == "F")))
        b.checks(listOf("Autre brebis" to (p.str("esperance") != "oint"), "Oint" to (p.str("esperance") == "oint")))
        b.checks(listOf("Ancien" to (p.str("privilege") == "ancien"), "Assistant ministériel" to (p.str("privilege") == "assistant_ministeriel"),
            "Pionnier permanent" to (p.str("service") == "pionnier_permanent")))
        b.space(4f)
        var cours = 0; var heures = 0.0; var part = 0
        val rows = ArrayList<List<String>>()
        for (m in serviceMonths(start)) {
            val r = book.rapport(pid, m)
            val participe = r != null && book.participe(pid, m)
            if (participe) part++
            cours += r?.optInt("cours_bibliques") ?: 0
            heures += r?.optDouble("heures", 0.0) ?: 0.0
            rows.add(listOf(
                Labels.moisLong(m).substringBefore(' '),
                if (participe) "✓" else "",
                if (r != null && r.optInt("cours_bibliques") > 0) r.optInt("cours_bibliques").toString() else "",
                if (r != null && r.optBoolean("pionnier_auxiliaire")) "✓" else "",
                if (r != null && r.optDouble("heures", 0.0) > 0) fmtNum(r.optDouble("heures")) else "",
                r?.str("remarques") ?: ""
            ))
        }
        rows.add(listOf("Total", "$part mois", cours.toString(), "", fmtNum(heures), ""))
        b.table(listOf("Mois", "Participation à la prédication", "Cours bibliques", "Pionnier auxiliaire", "Heures", "Observations"), rows,
            listOf(1.3f, 1.4f, 1.1f, 1.1f, 0.9f, 2.3f), boldLast = true)
        sharePdf(b, "S-21 ${nomComplet(p)} ${anneeLabel(start)}")
    }

    internal fun sharePdf(b: PdfBuilder, name: String) {
        try {
            val safe = name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").replace('–', '-').trim()
            val dir = File(getExternalFilesDir(null), "pdf")
            val f = File(dir, "$safe.pdf")
            b.save(f)
            partagerFichierPdf(f, safe)
        } catch (e: Exception) {
            toast("Impossible de créer le PDF : ${e.message}")
        }
    }

    // ------------------------------------------------------------------ rapports du mois (saisie S-4)

    /** Onglet de l'écran Rapports : 0 à saisir, 1 reçus, 2 tous. */
    internal var filtreRapports = 0

    /** Barre de progression (pourcentage des rapports saisis). */
    private fun jauge(pct: Int): View {
        val fond = LinearLayout(this).apply { background = bg(Ui.SOFT, 5); weightSum = 100f }
        fond.addView(View(this).apply { background = bg(Ui.G, 5) }, LinearLayout.LayoutParams(0, -1, pct.coerceIn(0, 100).toFloat()))
        return fond
    }

    internal fun monthBar(c: LinearLayout, onChange: () -> Unit) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.background = bg(Ui.CARD, 16, Ui.LINE)
        val prev = TextView(this).apply { text = "‹"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(Ui.G) }
        val next = TextView(this).apply { text = "›"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(Ui.G) }
        val label = TextView(this).apply {
            text = Labels.moisLong(moisCourant); textSize = 17f; gravity = Gravity.CENTER
            setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)); setTextColor(ink)
        }
        prev.setOnClickListener { moisCourant = shiftMonth(moisCourant, -1); onChange() }
        next.setOnClickListener { moisCourant = shiftMonth(moisCourant, 1); onChange() }
        r.addView(prev, LinearLayout.LayoutParams(dp(52), dp(48)))
        r.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(next, LinearLayout.LayoutParams(dp(52), dp(48)))
        c.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); bottomMargin = dp(4) })
    }

    internal var rQuery = ""

    internal fun saisieRapide() {
        val book = Book(db)
        val q = book.membresDu(moisCourant).filter { !book.aRapport(it.str("id"), moisCourant) }.map { it.str("id") }
        quickStep(q, 0)
    }

    internal fun quickStep(q: List<String>, i: Int) {
        if (i >= q.size) { ok("✓ Tous les rapports sont saisis"); rapportsScreen(); return }
        rapportEdit(q[i], moisCourant, { rapportsScreen() }, { quickStep(q, i + 1) }, "Saisie rapide · ${i + 1} sur ${q.size}")
    }

    internal fun rapportsScreen() {
        tab = 2
        screen("Rapports", { home() }, refresh = { if (titleView.text == "Rapports") rapportsScreen() }, racine = true, sous = Labels.moisLong(moisCourant)) { c ->
            monthBar(c) { rapportsScreen() }
            val book = Book(db)
            val actifs = book.membresDu(moisCourant)
            val remis = actifs.count { book.aRapport(it.str("id"), moisCourant) }
            val reste = actifs.size - remis
            val resume = card(c, 6)
            val haut = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            haut.addView(TextView(this).apply { text = "$remis sur ${actifs.size}"; textSize = 24f; setTextColor(ink); setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD)) },
                LinearLayout.LayoutParams(0, -2, 1f))
            haut.addView(TextView(this).apply { text = if (reste == 0) "Tout est saisi" else "$reste à saisir"; textSize = 15f; setTextColor(if (reste == 0) Ui.BLUE else Ui.AMBER_T) })
            resume.addView(haut)
            resume.addView(jauge(if (actifs.isEmpty()) 0 else remis * 100 / actifs.size), LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(10) })
            if (s.canWriteRapports() && reste > 0) button(resume, "Saisie rapide, un par un", true, 12) { saisieRapide() }
            val search = field(c, "Rechercher un nom", rQuery, InputType.TYPE_CLASS_TEXT)
            val onglets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            c.addView(onglets, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(box, LinearLayout.LayoutParams(-1, -2))
            fun sansAccent(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            fun render() {
                box.removeAllViews()
                val q = sansAccent(rQuery.trim())
                var n = 0
                for (p in actifs) {
                    val pid = p.str("id")
                    val r = book.rapport(pid, moisCourant)
                    if (filtreRapports == 0 && r != null) continue
                    if (filtreRapports == 1 && r == null) continue
                    if (q.isNotEmpty() && !sansAccent(nomComplet(p) + " " + p.str("prenom") + " " + p.str("nom")).contains(q)) continue
                    n++
                    val sub = when {
                        r == null -> "Pas encore de rapport"
                        !book.participe(pid, moisCourant) -> "N'a pas participé"
                        else -> {
                            val parts = ArrayList<String>()
                            parts.add("A participé")
                            if (r.optInt("cours_bibliques") > 0) parts.add("${r.optInt("cours_bibliques")} cours")
                            if (r.optDouble("heures", 0.0) > 0) parts.add("${fmtNum(r.optDouble("heures"))} h")
                            if (r.optBoolean("pionnier_auxiliaire")) parts.add("pion. aux.")
                            parts.joinToString(" · ")
                        }
                    }
                    val badge = if (r != null) Triple("Reçu", Ui.GL, Ui.G) else Triple("À saisir", Ui.AMBER_L, Ui.AMBER_T)
                    personRow(box, p, sub, emptyList(), badge) { rapportEdit(pid, moisCourant, { rapportsScreen() }) }
                }
                if (n == 0) vide(box, if (q.isNotEmpty()) "🔍" else "✓", if (q.isNotEmpty()) "Aucun nom ne correspond" else "Tout est à jour", if (q.isNotEmpty()) "« $rQuery »" else if (filtreRapports == 1) "Aucun rapport reçu pour ce mois." else "Tous les rapports du mois sont saisis.")
                if (remis > 0 && s.canWrite()) button(box, "S-4 de tous les rapports du mois (PDF)", false, 12) { exportS4Tous(moisCourant) }
            }
            search.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(e: android.text.Editable?) { rQuery = e?.toString() ?: ""; render() }
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            })
            fun dessinerOnglets() {
                onglets.removeAllViews()
                val libelles = listOf("À saisir $reste", "Reçus $remis", "Tous")
                for ((i, lib) in libelles.withIndex()) {
                    val actif = i == filtreRapports
                    onglets.addView(TextView(this).apply {
                        text = lib; textSize = 15f; gravity = Gravity.CENTER
                        setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
                        setTextColor(if (actif) Color.WHITE else ink)
                        background = if (actif) bg(Ui.G, 22) else bg(Ui.CARD, 22, Ui.LINE)
                        setOnClickListener { haptic(this); filtreRapports = i; dessinerOnglets(); render() }
                    }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (i > 0) leftMargin = dp(8) })
                }
            }
            dessinerOnglets()
            render()
        }
    }

    /** Saisie d'un rapport mensuel (formulaire S-4 / ligne du mois de la fiche S-21). */
    internal fun rapportEdit(procId: String, mois: String, back: () -> Unit, next: (() -> Unit)? = null, info: String? = null) {
        val p = db.get("proclamateurs", procId) ?: return
        val rid = rapportId(procId, mois)
        val existing = db.get("rapports", rid)?.takeIf { it.isNull("deleted_at") }
        val o = existing ?: JSONObject().apply {
            put("id", rid); put("assemblee_id", s.assembleeId); put("proclamateur_id", procId)
            put("mois", mois); put("a_participe", true)
            put("heures", 0); put("cours_bibliques", 0); put("pionnier_auxiliaire", false)
            put("remarques", JSONObject.NULL); put("deleted_at", JSONObject.NULL)
        }
        val ro = !s.canWriteRapports()
        val svcMois = serviceDuMois(p, mois)
        val permanent = svcMois != "aucun" && svcMois.isNotBlank()
        screen(Labels.moisLong(mois), back) { c ->
            if (info != null) text(c, info, 12f, color = grey)
            text(c, nomComplet(p), 18f, true, green)
            val slot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(slot, LinearLayout.LayoutParams(-1, -2))
            if (permanent) text(c, Labels.services[svcMois] ?: "", 13f, color = grey, top = 2)
            val sw = Switch(this)
            sw.text = "A participé à la prédication ce mois-ci"
            sw.isChecked = o.optBoolean("a_participe", true)
            sw.isEnabled = !ro
            c.addView(sw, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            val compteur = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            c.addView(compteur, LinearLayout.LayoutParams(-1, -2))
            val zone = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val cours = field(zone, "Cours bibliques", if (o.optInt("cours_bibliques") == 0) "" else o.optInt("cours_bibliques").toString(), InputType.TYPE_CLASS_NUMBER)
            fun pas(signe: String, delta: Int, description: String) = TextView(this).apply {
                text = signe; textSize = 28f; gravity = Gravity.CENTER; setTextColor(Ui.G); background = bg(Ui.GL, 18)
                contentDescription = description
                setOnClickListener {
                    haptic(this)
                    val n = maxOf(0, (cours.text.toString().toIntOrNull() ?: 0) + delta)
                    cours.setText(if (n == 0) "" else n.toString())
                }
            }
            if (!ro) compteur.addView(pas("−", -1, "Retirer un cours"), LinearLayout.LayoutParams(dp(56), dp(56)).apply { topMargin = dp(10); rightMargin = dp(10) })
            compteur.addView(zone, LinearLayout.LayoutParams(0, -2, 1f))
            if (!ro) compteur.addView(pas("+", 1, "Ajouter un cours"), LinearLayout.LayoutParams(dp(56), dp(56)).apply { topMargin = dp(10); leftMargin = dp(10) })
            val aux = Switch(this)
            aux.text = "Pionnier auxiliaire ce mois-ci"
            aux.isChecked = o.optBoolean("pionnier_auxiliaire")
            aux.isEnabled = !ro
            if (!permanent) c.addView(aux, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            val hBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            c.addView(hBox, LinearLayout.LayoutParams(-1, -2))
            val h = field(hBox, "Heures (pionnier)", if (o.optDouble("heures", 0.0) == 0.0) "" else fmtNum(o.optDouble("heures")),
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            fun updateH() { hBox.visibility = if (permanent || aux.isChecked) View.VISIBLE else View.GONE }
            updateH()
            aux.setOnCheckedChangeListener { _, _ -> updateH() }
            val rem = field(c, "Observations", o.str("remarques"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, true)
            if (ro) {
                cours.isEnabled = false; h.isEnabled = false; rem.isEnabled = false
            } else {
                val prev = if (existing == null) db.get("rapports", rapportId(procId, addMonths(mois, -1)))?.takeIf { it.isNull("deleted_at") } else null
                if (prev != null) button(slot, "Reprendre les valeurs du mois précédent", false, 8) {
                    sw.isChecked = prev.optBoolean("a_participe", true)
                    cours.setText(if (prev.optInt("cours_bibliques") == 0) "" else prev.optInt("cours_bibliques").toString())
                    aux.isChecked = prev.optBoolean("pionnier_auxiliaire")
                    h.setText(if (prev.optDouble("heures", 0.0) == 0.0) "" else fmtNum(prev.optDouble("heures")))
                    ok("Valeurs reprises")
                }
                button(c, "Coller un rapport reçu par message", false, 8) {
                    collerRappel@ run {
                        collerRapportDialog { r ->
                            r.participe?.let { sw.isChecked = it }
                            r.cours?.let { cours.setText(it.toString()) }
                            r.aux?.let { aux.isChecked = it }
                            r.heures?.let { h.setText(fmtNum(it)) }
                        }
                    }
                }
                if (next != null) button(c, "Passer au suivant sans enregistrer", false, 12) { next() }
                setAction(if (next != null) "Enreg. + suivant" else "Enregistrer") {
                    o.put("a_participe", sw.isChecked)
                    o.put("cours_bibliques", cours.text.toString().toIntOrNull() ?: 0)
                    val isAux = !permanent && aux.isChecked
                    o.put("pionnier_auxiliaire", isAux)
                    o.put("heures", if (permanent || isAux) (h.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0) else 0.0)
                    val r = rem.text.toString().trim()
                    o.put("remarques", if (r.isEmpty()) JSONObject.NULL else r)
                    o.put("deleted_at", JSONObject.NULL)
                    db.save("rapports", o, true)
                    brouillons.enregistre()
                    syncSoon()
                    ok()
                    (next ?: back)()
                }
                if (existing != null) button(c, "Exporter le S-4 (PDF)", false, 6) { exportS4(p, mois) }
                if (existing != null) button(c, "Supprimer ce rapport", false, 6) {
                    confirm("Supprimer ce rapport ?", "Supprimer") {
                        o.put("deleted_at", nowIso())
                        db.save("rapports", o, true)
                        brouillons.enregistre()
                        syncSoon()
                        back()
                    }
                }
            }
            if (!ro) brouillons.garder("rapport:$rid",
                route("rapport", "id" to procId, "mois" to mois, "rapide" to (next != null)), c, nouveau = existing == null)
        }
    }

    // ------------------------------------------------------------------ réglages

    internal fun reglagesScreen() {
        tab = 4
        screen("Réglages", { home() }, refresh = { if (titleView.text == "Réglages") reglagesScreen() }) { c ->
            val k = card(c, 0)
            text(k, s.email, 14f, true)
            text(k, "${s.assembleeNom} · " + (if (s.proprio) "Propriétaire · Administrateur · Secrétaire" else (Labels.roles[s.role] ?: s.role)), 13f, color = grey, top = 2)
            text(k, syncLine(), 12f, color = grey, top = 6)
            button(k, "Synchroniser maintenant", true, 8) { syncNow(true) }

            val ap = card(c, 12)
            text(ap, "Apparence", 16f, true)
            val sth = spinner(ap, "", listOf("Automatique (selon le téléphone)", "Clair", "Sombre"), getSharedPreferences("ui", 0).getInt("theme", 0))
            sth.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != getSharedPreferences("ui", 0).getInt("theme", 0)) {
                        getSharedPreferences("ui", 0).edit().putInt("theme", pos).apply()
                        recreate()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            val stl = spinner(ap, "Taille du texte", listOf("Normale", "Grande", "Très grande"), getSharedPreferences("ui", 0).getInt("taille", 0))
            stl.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != getSharedPreferences("ui", 0).getInt("taille", 0)) {
                        getSharedPreferences("ui", 0).edit().putInt("taille", pos).apply(); recreate()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            val sh = android.widget.Switch(this)
            sh.text = "Petites vibrations au toucher"
            sh.isChecked = getSharedPreferences("ui", 0).getBoolean("haptic", true)
            sh.setOnCheckedChangeListener { _, on -> getSharedPreferences("ui", 0).edit().putBoolean("haptic", on).apply() }
            ap.addView(sh, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            if (s.isAdmin()) {
                val a = card(c, 12)
                text(a, "Assemblée", 16f, true)
                text(a, "Ville, numéro, territoires : utilisés dans les rapports S-1 et S-10.", 12f, color = grey, top = 2)
                button(a, "Informations de l'assemblée", false, 8) { assembleeDialog() }
            }
            carteConflits(c)
            val sv = card(c, 12)
            text(sv, "Données et rappels", 16f, true)
            if (s.canWrite()) button(sv, "Sauvegardes dans le cloud", false, 8) { sauvegardesScreen() }
            if (s.canWrite()) button(sv, "Journal des modifications", false, 6) { journalScreen() }
            button(sv, "Contrôle des données", false, 6) { controleScreen() }
            button(sv, "Envoyer un rapport de problème", false, 6) { envoyerTexte("Rapport Okapi Manager", diag()) }
            button(sv, "Sauvegarde Excel (proclamateurs + rapports)", false, 8) { exporterExcel() }
            if (s.canWrite()) button(sv, "Chercher les doublons", false, 6) { doublonsScreen() }
            val sn = android.widget.Switch(this)
            sn.text = "Rappels : début de mois et rapport S-10"
            sn.isChecked = getSharedPreferences("ui", 0).getBoolean("notif", true)
            sn.setOnCheckedChangeListener { _, on -> getSharedPreferences("ui", 0).edit().putBoolean("notif", on).apply() }
            sv.addView(sn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            if (s.canWrite()) text(sv, "Le rappel de l'assistance aux réunions est obligatoire et reste toujours actif.", 12f, color = grey, top = 4)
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
                text(m, if (s.proprio) "Vous êtes le propriétaire : vous avez le dernier mot." else "Vous êtes co-administrateur : vous pouvez tout faire, le propriétaire voit l'historique.", 12f, color = grey, top = 2)
                button(m, "Inviter quelqu'un (générer un code)", true, 8) { inviteDialog() }
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                m.addView(box, LinearLayout.LayoutParams(-1, -2))
                text(box, "Chargement de la liste…", 13f, color = grey, top = 8)
                Thread {
                    try {
                        val rows = api.select("membres_app", "select=id,user_id,role,roles,groupe_id,nom_affiche,assemblees(cree_par)&assemblee_id=eq.${s.assembleeId}&order=created_at.asc")
                        bg {
                            box.removeAllViews()
                            var autres = 0
                            for (i in 0 until rows.length()) {
                                val r = rows.getJSONObject(i)
                                val me = r.getString("user_id") == s.userId
                                val owner = r.optJSONObject("assemblees")?.optString("cree_par") == r.getString("user_id")
                                val nm = r.str("nom_affiche").ifBlank { "(sans nom)" }
                                val rl = if (owner) "Propriétaire · Administrateur · Secrétaire" else rolesLabel(rolesDe(r))
                                val line = text(box, "• $nm · $rl" + if (me) "  — vous" else "", 14f, top = 8)
                                if (!me && !owner) { autres++; line.setOnClickListener { membreDialog(r, nm) } }
                            }
                            if (autres > 0) text(box, "Touchez une personne pour la nommer, la radier ou voir son activité.", 12f, color = grey, top = 8)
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

    internal fun groupDialog(g: JSONObject?) {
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
                brouillons.enregistre()
                syncSoon(); reglagesScreen()
            }
            .setNegativeButton("Annuler") { _, _ -> brouillons.enregistre() }
        if (g != null) b.setNeutralButton("Supprimer") { _, _ ->
            g.put("deleted_at", nowIso()); db.save("groupes", g, true); brouillons.enregistre(); syncSoon(); reglagesScreen()
        }
        b.show().setOnDismissListener { brouillons.fermerDialogue() }
        val gid = g?.str("id")
        brouillons.garder("groupe:${gid ?: "nouveau"}", route("groupe", "id" to gid), box, nouveau = g == null, dansDialogue = true)
    }

    internal class ChoixRoles(val tout: CheckBox, val cases: LinkedHashMap<String, CheckBox>, val spg: Spinner, val grs: List<JSONObject>) {
        fun roles(): List<String> = if (tout.isChecked) listOf("admin") else cases.filter { it.value.isChecked }.keys.toList()
        /** Le groupe n'est nécessaire que si le seul pouvoir est celui de surveillant de groupe. */
        fun groupe(): String? = if (roles() == listOf("surveillant")) grs.getOrNull(spg.selectedItemPosition)?.str("id") else null
        fun erreur(): String? = when {
            roles().isEmpty() -> "Choisissez au moins un rôle."
            roles() == listOf("surveillant") && grs.isEmpty() -> "Créez d'abord un groupe de prédication."
            else -> null
        }
    }

    /** Cases à cocher : « Tout » (co-administrateur) ou plusieurs rôles à la fois. */
    internal fun choixRoles(box: LinearLayout, init: List<String>, groupeInit: String = ""): ChoixRoles {
        text(box, "Rôles (plusieurs possibles). Le rôle de secrétaire est réservé au propriétaire.", 12f, color = grey, top = 10)
        val tout = CheckBox(this).apply { text = "Tout : co-administrateur (tous les rôles sauf secrétaire)"; isChecked = "admin" in init }
        box.addView(tout)
        val cases = LinkedHashMap<String, CheckBox>()
        for ((k, label) in listOf("surveillant" to "Surveillant de groupe (rapports de son groupe)", "lecteur" to "Lecteur (consultation)")) {
            val cb = CheckBox(this).apply { text = label; isChecked = "admin" in init || k in init }
            box.addView(cb); cases[k] = cb
        }
        var busy = false
        tout.setOnCheckedChangeListener { _, on -> if (!busy) { busy = true; cases.values.forEach { it.isChecked = on }; busy = false } }
        cases.values.forEach { cb -> cb.setOnCheckedChangeListener { _, _ -> if (!busy) { busy = true; tout.isChecked = false; busy = false } } }
        val grs = db.all("groupes").sortedBy { it.optInt("numero", 9999) }
        val spg = spinner(box, "Groupe (pour un surveillant de groupe)", grs.map { groupName(it.str("id")) }.ifEmpty { listOf("Aucun groupe") },
            grs.indexOfFirst { it.str("id") == groupeInit }.coerceAtLeast(0))
        return ChoixRoles(tout, cases, spg, grs)
    }

    /** Rôles d'une ligne membres_app (colonne roles, ou l'ancien rôle unique). */
    internal fun rolesDe(r: JSONObject): List<String> {
        val a = r.optJSONArray("roles")
        val l = if (a != null && a.length() > 0) (0 until a.length()).map { a.getString(it) } else listOf(r.optString("role"))
        return l.filter { it.isNotBlank() }
    }

    internal fun rolesLabel(l: List<String>): String {
        if ("admin" in l) return "Co-administrateur (tout)"
        return listOf("secretaire", "surveillant", "lecteur").filter { it in l }.joinToString(" + ") { Labels.roles[it]?.substringBefore(" (") ?: it }
    }

    internal fun inviteDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val gens = Book(db).membres
        if (gens.isEmpty()) { toast("Aucun proclamateur dans la liste."); return }
        val qui = spinner(box, "Pour qui ?", listOf("Choisir la personne…") + gens.map { nomComplet(it) }, 0)
        val ch = choixRoles(box, listOf("lecteur"))
        AlertDialog.Builder(this).setTitle("Inviter quelqu'un").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Générer le code") { _, _ ->
                val choisi = gens.getOrNull(qui.selectedItemPosition - 1)
                if (choisi == null) { toast("Choisissez la personne qui recevra le code."); return@setPositiveButton }
                val err = ch.erreur()
                if (err != null) { toast(err); return@setPositiveButton }
                val roles = ch.roles(); val grp = ch.groupe()
                Thread {
                    try {
                        val j = JSONObject().put("p_assemblee", s.assembleeId).put("p_roles", JSONArray(roles))
                            .put("p_proclamateur", choisi.getString("id"))
                        if (grp != null) j.put("p_groupe", grp)
                        val code = api.rpc("creer_invitation_roles", j).trim().trim('"')
                        bg { showCode(code, nomComplet(choisi)) }
                    } catch (x: Exception) {
                        bg { toast(x.message ?: "Impossible de générer le code (connexion requise).") }
                    }
                }.start()
            }
            .setNegativeButton("Annuler", null).show()
    }

    internal fun showCode(code: String, nom: String) {
        val texte = "Okapi Manager – code d'accès : $code\n\n1) Touchez ce lien pour télécharger l'application (le téléchargement démarre tout de suite) : ${Config.LIEN_APP}\n2) Installez-la, ouvrez-la, puis entrez ce code et votre nom complet (prénom, nom, postnom).\nLe code est valable 7 jours et ne marche qu'une seule fois, pour $nom seulement."
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        text(box, code, 30f, true, Ui.G, 6).gravity = Gravity.CENTER
        text(box, "Réservé à $nom. Valable 7 jours, utilisable une seule fois. La personne ouvre l'application, entre ce code et son nom complet : son accès est relié à sa fiche automatiquement.", 13f, color = grey, top = 8)
        val dlg = AlertDialog.Builder(this).setTitle("Code d'accès").setView(box)
            .setNegativeButton("Fermer", null).create()
        button(box, "Envoyer par WhatsApp", true, 14) {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage("com.whatsapp").putExtra(Intent.EXTRA_TEXT, texte)
            try { startActivity(i) } catch (x: Exception) {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=" + Uri.encode(texte)))) }
                catch (y: Exception) { toast("WhatsApp n'est pas installé.") }
            }
        }
        button(box, "Envoyer par SMS", false, 6) {
            try { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", texte)) }
            catch (x: Exception) { toast("Aucune application de messages trouvée.") }
        }
        button(box, "Autre application…", false, 6) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texte), "Partager le code"))
        }
        button(box, "Copier le message", false, 6) {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", texte))
            toast("Message copié.")
        }
        dlg.show()
    }

    /** Donne un rôle à un proclamateur : change son rôle s'il a déjà un accès, sinon génère un code d'accès. */
    /** Donne des rôles à un proclamateur : change ses rôles s'il a déjà un accès, sinon génère un code d'accès. */
    internal fun accesDialog(proclamateurId: String, nom: String, membre: JSONObject?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val ch = choixRoles(box, if (membre != null) rolesDe(membre) else listOf("admin"), membre?.str("groupe_id") ?: "")
        val b = AlertDialog.Builder(this).setTitle(nom).setView(box)
            .setPositiveButton(if (membre == null) "Générer le code" else "Enregistrer") { _, _ ->
                val err = ch.erreur()
                if (err != null) { toast(err); return@setPositiveButton }
                val roles = ch.roles(); val grp = ch.groupe()
                Thread {
                    try {
                        if (membre == null) {
                            val j = JSONObject().put("p_assemblee", s.assembleeId).put("p_roles", JSONArray(roles))
                                .put("p_proclamateur", proclamateurId)
                            if (grp != null) j.put("p_groupe", grp)
                            val code = api.rpc("creer_invitation_roles", j).trim().trim('"')
                            bg { showCode(code, nom) }
                        } else {
                            val j = JSONObject().put("p_membre", membre.getString("id")).put("p_roles", JSONArray(roles))
                            if (grp != null) j.put("p_groupe", grp)
                            api.rpc("changer_roles_membre", j)
                            bg { toast("Rôles mis à jour."); ficheScreen(proclamateurId) }
                        }
                    } catch (x: Exception) { bg { toast(x.message ?: "Erreur") } }
                }.start()
            }
            .setNegativeButton("Annuler", null)
        if (membre != null) b.setNeutralButton("Radier") { _, _ ->
            confirm("Radier $nom ? Cette personne ne pourra plus ouvrir les données de l'assemblée.", "Radier") {
                Thread {
                    try {
                        api.rpc("radier_membre", JSONObject().put("p_membre", membre.getString("id")))
                        bg { toast("$nom est radié(e)."); ficheScreen(proclamateurId) }
                    } catch (x: Exception) { bg { toast(x.message ?: "Erreur") } }
                }.start()
            }
        }
        b.show()
    }

    /** Actions sur une personne : nommer / changer le rôle, voir son activité, radier. */
    internal fun membreDialog(r: JSONObject, nom: String) {
        val items = arrayOf("Nommer ou changer les rôles", "Voir son activité", "Radier de l'application")
        AlertDialog.Builder(this).setTitle(nom).setItems(items) { _, which ->
            when (which) {
                0 -> roleDialog(r, nom)
                1 -> journalScreen(r.getString("user_id"), nom)
                2 -> confirm("Radier $nom ? Cette personne ne pourra plus ouvrir les données de l'assemblée.", "Radier") {
                    Thread {
                        try {
                            api.rpc("radier_membre", JSONObject().put("p_membre", r.getString("id")))
                            bg { toast("$nom est radié(e)."); reglagesScreen() }
                        } catch (x: Exception) { bg { toast(x.message ?: "Erreur") } }
                    }.start()
                }
            }
        }.setNegativeButton("Fermer", null).show()
    }

    internal fun roleDialog(r: JSONObject, nom: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val ch = choixRoles(box, rolesDe(r), r.str("groupe_id"))
        AlertDialog.Builder(this).setTitle("Rôles de $nom").setView(box)
            .setPositiveButton("Enregistrer") { _, _ ->
                val err = ch.erreur()
                if (err != null) { toast(err); return@setPositiveButton }
                val roles = ch.roles(); val grp = ch.groupe()
                Thread {
                    try {
                        val j = JSONObject().put("p_membre", r.getString("id")).put("p_roles", JSONArray(roles))
                        if (grp != null) j.put("p_groupe", grp)
                        api.rpc("changer_roles_membre", j)
                        bg { toast("Rôles mis à jour."); reglagesScreen() }
                    } catch (x: Exception) { bg { toast(x.message ?: "Erreur") } }
                }.start()
            }
            .setNegativeButton("Annuler", null).show()
    }

    internal fun showNotesIfNeeded() {
        if (NOTES.any { it.first > s.seenNotes }) showNotes(false)
    }

    internal fun showNotes(all: Boolean) {
        val list = if (all) NOTES else NOTES.filter { it.first > s.seenNotes }
        if (list.isEmpty()) { toast("Aucune nouveauté."); return }
        dialogueNouveautes(list, all, NOTES.maxOf { it.first })
    }

    // ------------------------------------------------------------------ mises à jour

    internal fun checkUpdate(manual: Boolean = false) {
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

    internal fun downloadUpdate(url: String) {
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
