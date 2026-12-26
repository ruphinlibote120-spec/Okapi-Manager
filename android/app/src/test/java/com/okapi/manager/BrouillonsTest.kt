package com.okapi.manager

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.textfield.TextInputLayout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/** Une saisie non enregistrée survit à la fermeture et à la réouverture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrouillonsTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun session() {
        Session(app).apply { access = "t"; userId = "u"; assembleeId = "a"; assembleeNom = "Test"; role = "admin"; seenNotes = 100000 }
    }

    /** Comme un lancement de l'application : une activité toute neuve. */
    private fun lancer(): MainActivity {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().visible().get()
        repos()
        return a
    }

    private fun repos() = shadowOf(Looper.getMainLooper()).idle()

    private fun vues(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(vues(v.getChildAt(i)))
    }

    private fun champ(racine: View, libelle: String): EditText =
        vues(racine).filterIsInstance<TextInputLayout>().first { it.hint?.toString() == libelle }.editText!!

    private fun liste(racine: View, titre: String): Spinner =
        vues(racine).filterIsInstance<SheetSpinner>().first { it.titre == titre }

    private fun bouton(racine: View, texte: String): TextView? =
        vues(racine).filterIsInstance<TextView>().firstOrNull { it.text.toString() == texte }

    private fun brouillons() = app.getSharedPreferences("brouillons", Context.MODE_PRIVATE).all

    private fun personne(db: Db): String {
        val o = JSONObject().put("id", newId()).put("assemblee_id", "a").put("nom", "KABILA").put("prenom", "Jean")
            .put("sexe", "M").put("statut", "membre").put("service", "aucun").put("telephone", "0811")
            .put("deleted_at", JSONObject.NULL)
        db.save("proclamateurs", o, false)
        return o.getString("id")
    }

    @Test
    fun nouvelleFicheRevientApresFermeture() {
        val a = lancer()
        a.ficheScreen(null); repos()
        champ(a.content, "Nom *").setText("MUKENDI")
        champ(a.content, "Téléphone").setText("0990")
        liste(a.content, "Sexe").setSelection(1); repos()
        a.brouillons.capturer()

        val b = lancer()
        assertEquals("Nouveau proclamateur", b.titleView.text.toString())
        assertEquals("MUKENDI", champ(b.content, "Nom *").text.toString())
        assertEquals("0990", champ(b.content, "Téléphone").text.toString())
        assertEquals(1, liste(b.content, "Sexe").selectedItemPosition)
    }

    @Test
    fun rapportRevientPuisEnregistrerEffaceLeBrouillon() {
        val a = lancer()
        val pid = personne(a.db)
        a.rapportEdit(pid, a.moisCourant, { a.rapportsScreen() }); repos()
        champ(a.content, "Cours bibliques").setText("3")
        champ(a.content, "Observations").setText("Revisite")

        val b = lancer()
        assertEquals("3", champ(b.content, "Cours bibliques").text.toString())
        assertEquals("Revisite", champ(b.content, "Observations").text.toString())
        b.actionView.performClick(); repos()
        assertEquals(3, b.db.get("rapports", rapportId(pid, b.moisCourant))!!.getInt("cours_bibliques"))
        assertTrue(brouillons().isEmpty())
    }

    @Test
    fun uneValeurSynchroniseeEntreTempsNEstPasEcrasee() {
        val a = lancer()
        val pid = personne(a.db)
        a.ficheScreen(pid); repos()
        champ(a.content, "Téléphone").setText("0999")
        a.db.save("proclamateurs", a.db.get("proclamateurs", pid)!!.put("nom", "TSHILOMBO"), false)

        val b = lancer()
        assertEquals("0999", champ(b.content, "Téléphone").text.toString())
        assertEquals("TSHILOMBO", champ(b.content, "Nom *").text.toString())
    }

    @Test
    fun boutonEffacerRendLesValeursEnregistrees() {
        val a = lancer()
        val pid = personne(a.db)
        a.ficheScreen(pid); repos()
        champ(a.content, "Téléphone").setText("0999")

        val b = lancer()
        bouton(b.content, "Effacer cette saisie")!!.performClick(); repos()
        assertEquals("0811", champ(b.content, "Téléphone").text.toString())
        assertNull(bouton(b.content, "Effacer cette saisie"))
        assertTrue(brouillons().isEmpty())
    }

    @Test
    fun quitterLeFormulaireGardeLeBrouillonSansYRevenirDOffice() {
        val a = lancer()
        val pid = personne(a.db)
        a.ficheScreen(pid); repos()
        champ(a.content, "Téléphone").setText("0999")
        a.listScreen(); repos()

        val b = lancer()
        assertNotEquals("Jean KABILA", b.titleView.text.toString())
        b.ficheScreen(pid); repos()
        assertTrue(bouton(b.content, "Effacer cette saisie") != null)
        assertEquals("0999", champ(b.content, "Téléphone").text.toString())
    }

    @Test
    fun laReunionEnDialogueRevient() {
        val libelle = "Assistance (nombre de personnes présentes)"
        val a = lancer()
        a.reunionsScreen(); a.presenceDialog(null); repos()
        champ(ShadowAlertDialog.getLatestAlertDialog().window!!.decorView, libelle).setText("45")

        ShadowAlertDialog.reset()
        lancer()
        val d = ShadowAlertDialog.getLatestAlertDialog()
        assertEquals("45", champ(d.window!!.decorView, libelle).text.toString())
    }

    @Test
    fun uneOperationDesComptesRevient() {
        val libelle = "Offrandes : œuvre mondiale (W)"
        val a = lancer()
        a.rouvrirComptes(route("operation", "type" to OFFRANDE)); repos()
        champ(a.content, libelle).setText("1500")

        val b = lancer()
        assertEquals("1500", champ(b.content, libelle).text.toString())
    }

    @Test
    fun tournerLEcranNeRecreePasLApplication() {
        val info = app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)
        val rotation = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE
        assertEquals(rotation, info.configChanges and rotation)
    }
}
