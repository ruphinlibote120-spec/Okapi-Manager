package com.okapi.manager

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Les nominations écrivent au bon endroit et gardent l'historique. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NominationsTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun session() {
        Session(app).apply { access = "t"; userId = "u"; assembleeId = "a"; assembleeNom = "Test"; role = "admin"; seenNotes = 100000 }
    }

    private fun lancer(): MainActivity {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().visible().get()
        repos()
        return a
    }

    private fun repos() = shadowOf(Looper.getMainLooper()).idle()

    private fun textes(v: View): List<String> = when (v) {
        is ViewGroup -> (0 until v.childCount).flatMap { textes(v.getChildAt(it)) }
        is TextView -> listOf(v.text.toString())
        else -> emptyList()
    }

    private fun frere(db: Db, nom: String, sexe: String = "M"): String {
        val o = JSONObject().put("id", newId()).put("assemblee_id", "a").put("nom", nom).put("prenom", "Test")
            .put("sexe", sexe).put("statut", "membre").put("service", "aucun").put("privilege", "")
            .put("deleted_at", JSONObject.NULL)
        db.save("proclamateurs", o, false)
        return o.getString("id")
    }

    private fun MainActivity.fiche(id: String) = db.get("proclamateurs", id)!!
    private fun MainActivity.histo(p: Poste) = db.all("nominations").filter { it.str("poste") == p.code }

    @Test
    fun unSeulTitreEtHistorique() {
        val a = lancer()
        val x = frere(a.db, "UN")
        assertNull(a.nommer(Poste.ASSISTANT, x, "", "2026-01-10"))
        assertNull(a.nommer(Poste.ANCIEN, x, "", "2026-09-01"))
        assertEquals("ancien", a.fiche(x).str("privilege"))
        assertEquals("2026-09-01", a.histo(Poste.ASSISTANT).single().str("fin"))
        assertEquals("", a.histo(Poste.ANCIEN).single().str("fin"))
        assertNotNull(a.nommer(Poste.ANCIEN, x, "", "2026-10-01"))
        assertNotNull(a.retirer(Poste.ANCIEN, x, "", "2026-01-01"))
        assertNull(a.retirer(Poste.ANCIEN, x, "", "2026-12-01"))
        assertEquals("", a.fiche(x).str("privilege"))
    }

    @Test
    fun titreAncienSansHistoriqueSeRetire() {
        val a = lancer()
        val x = frere(a.db, "DEUX")
        a.db.save("proclamateurs", a.fiche(x).put("privilege", "ancien"), false)
        assertNull(a.retirer(Poste.ANCIEN, x, "", "2026-12-01"))
        val l = a.histo(Poste.ANCIEN).single()
        assertEquals("", l.str("debut"))
        assertEquals("2026-12-01", l.str("fin"))
    }

    @Test
    fun postesUniquesGroupesEtFreres() {
        val a = lancer()
        val x = frere(a.db, "TROIS")
        val y = frere(a.db, "QUATRE")
        val f = frere(a.db, "CINQ", "F")
        assertNotNull(a.nommer(Poste.COORDINATEUR, f, "", "2026-09-01"))
        assertNull(a.nommer(Poste.COORDINATEUR, x, "", "2026-09-01"))
        assertNull(a.nommer(Poste.COORDINATEUR, y, "", "2026-10-01"))
        assertEquals(listOf(y), a.titulaires(Poste.COORDINATEUR))
        assertNull(a.nommer(Poste.SURVEILLANT_GROUPE, x, "g1", "2026-09-01"))
        assertNotNull(a.nommer(Poste.ADJOINT_GROUPE, x, "g1", "2026-09-01"))
        assertNull(a.nommer(Poste.ADJOINT_GROUPE, y, "g1", "2026-09-01"))
        assertNull(a.nommer(Poste.SURVEILLANT_GROUPE, y, "g2", "2026-09-01"))
        assertEquals(listOf(x), a.titulaires(Poste.SURVEILLANT_GROUPE, "g1"))
    }

    @Test
    fun comptesEtPionnier() {
        val a = lancer()
        val x = frere(a.db, "SIX")
        val y = frere(a.db, "SEPT")
        val f = frere(a.db, "HUIT", "F")
        assertNull(a.nommer(Poste.PREPOSE, x, "", "2026-09-01"))
        assertNotNull(a.nommer(Poste.DETENTEUR, x, "", "2026-09-01"))
        assertNull(a.nommer(Poste.DETENTEUR, y, "", "2026-09-01"))
        assertNotNull(a.nommer(Poste.SUPPLEANT, y, "", "2026-09-01"))
        assertEquals(x, a.reglagesComptes().optString("prepose"))
        assertEquals(y, a.reglagesComptes().optString("detenteur"))
        assertNull(a.retirer(Poste.DETENTEUR, y, "", "2026-10-01"))
        assertEquals("", a.reglagesComptes().optString("detenteur"))
        assertEquals(x, a.reglagesComptes().optString("prepose"))

        assertNull(a.nommer(Poste.PIONNIER, f, "", "2026-09-01"))
        assertEquals("pionnier_permanent", a.fiche(f).str("service"))
        assertNull(a.retirer(Poste.PIONNIER, f, "", "2026-12-01"))
        assertEquals("aucun", a.fiche(f).str("service"))
        assertEquals(2, a.fiche(f).getJSONArray("service_histo").length())
    }

    @Test
    fun ecransSOuvrent() {
        val a = lancer()
        val x = frere(a.db, "NEUF")
        a.db.save("groupes", JSONObject().put("id", "g1").put("assemblee_id", "a").put("numero", 1).put("nom", "Groupe 1").put("deleted_at", JSONObject.NULL), false)
        a.nommer(Poste.ANCIEN, x, "", "2026-09-01")
        a.nominationsScreen(); repos()
        assertTrue(textes(a.content).any { it.contains("NEUF") })
        for (p in Poste.entries) {
            val g = if (p.parGroupe) "g1" else ""
            a.posteScreen(p, g); repos()
            a.nominationScreen(p, g); repos()
        }
        a.ficheScreen(x); repos()
        assertTrue(textes(a.content).any { it == "Ancien / assistant : Ancien" })
        a.rouvrirComptes(route("reglagescomptes")); repos()
        a.dashboardScreen(); repos()
        assertTrue(textes(a.content).any { it == "Nominations" })
    }
}
