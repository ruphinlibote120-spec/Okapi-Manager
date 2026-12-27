package com.okapi.manager

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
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

/** L'écran « À contrôler » montre l'avant et l'après, et seul le bon enregistrement clôt une correction. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ControleTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun session() {
        Session(app).apply { access = "t"; userId = "u"; assembleeId = "a"; assembleeNom = "Test"; role = "admin"; proprio = true; seenNotes = 100000 }
    }

    private fun lancer(): MainActivity {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().visible().get()
        shadowOf(Looper.getMainLooper()).idle()
        return a
    }

    private fun vues(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) yieldAll(vues(v.getChildAt(i)))
    }

    private fun textes(v: View) = vues(v).filterIsInstance<TextView>().map { it.text.toString() }.toList()

    private fun modification(action: String, avant: JSONObject?, apres: JSONObject) = JSONObject()
        .put("id", 7L).put("table_name", "proclamateurs").put("cle", "p1").put("action", action)
        .put("resume", "Fiche · Jean KABILA").put("auteur_nom", "Paul").put("created_at", "2026-12-27T10:00:00Z")
        .put("avant", avant ?: JSONObject.NULL).put("apres", apres)

    @Test
    fun avantEtApres() {
        val a = lancer()
        val m = modification("modifié", JSONObject().put("telephone", "0811").put("sourd", false),
            JSONObject().put("telephone", "0999").put("sourd", true))
        val lignes = a.detailModification(m)
        assertTrue(lignes.toString(), "Téléphone : 0811 → 0999" in lignes)
        assertTrue(lignes.toString(), "Sourd : Non → Oui" in lignes)
    }

    @Test
    fun ecranEtBoutons() {
        val a = lancer()
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        a.listeModifications(box, JSONArray().put(modification("modifié", JSONObject().put("telephone", "1"), JSONObject().put("telephone", "2"))))
        val t = textes(box)
        for (attendu in listOf("Tout accepter (1)", "Fiche · Jean KABILA", "Accepter", "Corriger", "Refuser"))
            assertTrue("$attendu absent de $t", attendu in t)
    }

    @Test
    fun uneNominationFaitUneSeuleCarte() {
        fun ligne(id: Long, table: String, cle: String, ctx: JSONObject, avant: JSONObject?, apres: JSONObject, action: String) =
            JSONObject().put("id", id).put("table_name", table).put("cle", cle).put("contexte", ctx).put("action", action)
                .put("auteur", "x").put("created_at", "2026-12-27T10:00:00Z").put("avant", avant ?: JSONObject.NULL).put("apres", apres)
        val poste = JSONObject().put("poste", "ancien").put("proclamateur_id", "p1")
        val lignes = listOf(
            ligne(3, "rapports", "r", JSONObject(), null, JSONObject().put("heures", 1), "ajouté"),
            ligne(2, "nominations", "n", poste, null, JSONObject().put("poste", "ancien"), "ajouté"),
            ligne(1, "proclamateurs", "p1", JSONObject(), JSONObject().put("privilege", ""), JSONObject().put("privilege", "ancien"), "modifié")
        )
        val groupes = regrouper(lignes).map { g -> g.map { it.getLong("id") } }
        assertEquals(listOf(listOf(3L), listOf(2L, 1L)), groupes)
    }

    @Test
    fun correctionSeulementPourLeBonElement() {
        val a = lancer()
        a.aCorriger = listOf(7L) to setOf("p1")
        val autre = JSONObject().put("id", "p2").put("assemblee_id", "a").put("nom", "X").put("deleted_at", JSONObject.NULL)
        a.db.save("proclamateurs", autre, true)
        assertEquals(listOf(7L) to setOf("p1"), a.aCorriger)
        a.db.save("proclamateurs", autre.put("id", "p1"), true)
        assertNull(a.aCorriger)
    }
}
