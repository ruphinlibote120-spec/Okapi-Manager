package com.okapi.manager

import android.app.AlertDialog
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.textfield.TextInputLayout
import org.junit.Assert.assertEquals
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
import java.time.LocalDate

/** Le dialogue « Changement de réunion » : saisie, contrôle, effet sur la semaine, brouillon. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChangementReunionTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val nomAutre = "Nom de cette assemblée"

    @Before
    fun session() {
        Session(app).apply { access = "t"; userId = "u"; assembleeId = "a"; assembleeNom = "Test"; role = "admin"; seenNotes = 100000 }
        ShadowAlertDialog.reset()
    }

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

    private fun texte(racine: View, t: String): TextView? =
        vues(racine).filterIsInstance<TextView>().firstOrNull { it.text.toString() == t }

    private fun champ(d: AlertDialog, libelle: String): EditText =
        vues(d.window!!.decorView).filterIsInstance<TextInputLayout>().first { it.hint?.toString() == libelle }.editText!!

    private fun liste(d: AlertDialog, titre: String): Spinner =
        vues(d.window!!.decorView).filterIsInstance<SheetSpinner>().first { it.titre == titre }

    private fun ouvrir(a: MainActivity): AlertDialog {
        a.reunionsScreen(); repos()
        texte(a.content, "Changement de réunion…")!!.performClick(); repos()
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    private fun choisirAutreAssemblee(d: AlertDialog) {
        liste(d, "Motif").setSelection(1 + Assistance.MOTIFS.keys.indexOf(Assistance.AUTRE_ASSEMBLEE)); repos()
    }

    private fun enregistrer(d: AlertDialog) {
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick(); repos()
    }

    @Test
    fun semaineSpecialeDUneAutreAssemblee() {
        val a = lancer()
        val d = ouvrir(a)
        choisirAutreAssemblee(d)
        liste(d, "Réunion de week-end").setSelection(1); repos()

        enregistrer(d)
        assertTrue("sans nom d'assemblée, le dialogue reste ouvert", d.isShowing)
        assertTrue(a.db.all("semaines_particulieres").isEmpty())

        champ(d, nomAutre).setText("Tshopo")
        enregistrer(d)
        val o = a.db.all("semaines_particulieres").single()
        assertEquals(Assistance.AUTRE_ASSEMBLEE, o.getString("motif"))
        assertEquals("Tshopo", o.getString("autre_assemblee"))
        assertEquals("inchange", o.getString("jour_semaine"))
        assertEquals("annulee", o.getString("jour_weekend"))
        assertTrue(texte(a.content, "Changement : Semaine spéciale d'une autre assemblée : Tshopo") != null)
        assertTrue(texte(a.content, "Réunion de week-end : n'a pas lieu") != null)
        assertNull(texte(a.content, "Saisir la réunion de week-end"))
    }

    @Test
    fun nouveauJourDeLaReunion() {
        val a = lancer()
        val d = ouvrir(a)
        liste(d, "Motif").setSelection(1); repos()
        liste(d, "Réunion de semaine").setSelection(3); repos()   // le mardi
        enregistrer(d)
        val mardi = Assistance.lundi(LocalDate.now()).plusDays(1).toString()
        assertEquals(mardi, a.db.all("semaines_particulieres").single().getString("jour_semaine"))
        assertTrue(texte(a.content, "Modifier le changement") != null)
    }

    @Test
    fun leChangementNonEnregistreRevient() {
        val d = ouvrir(lancer())
        choisirAutreAssemblee(d)
        champ(d, nomAutre).setText("Makiso")

        ShadowAlertDialog.reset()
        lancer()
        val e = ShadowAlertDialog.getLatestAlertDialog()
        assertEquals("Makiso", champ(e, nomAutre).text.toString())
    }
}
