package com.okapi.manager

import org.json.JSONArray
import org.json.JSONObject

/**
 * Nominations : le seul endroit où l'on nomme et où l'on retire.
 * Les postes déjà présents dans l'application restent enregistrés à leur place (fiche, réglages des comptes) ;
 * la table « nominations » garde l'historique, et porte à elle seule les postes nouveaux.
 */
enum class Source { PRIVILEGE, SERVICE, COMPTES, HISTORIQUE }

enum class Poste(
    val code: String, val titre: String, val source: Source, val rubrique: String,
    val unique: Boolean = true, val freres: Boolean = true, val parGroupe: Boolean = false
) {
    ANCIEN("ancien", "Anciens", Source.PRIVILEGE, "Anciens et assistants", unique = false),
    ASSISTANT("assistant_ministeriel", "Assistants", Source.PRIVILEGE, "Anciens et assistants", unique = false),
    PIONNIER("pionnier_permanent", "Pionniers permanents", Source.SERVICE, "Pionniers", unique = false, freres = false),
    COORDINATEUR("coordinateur", "Coordinateur du collège des anciens", Source.HISTORIQUE, "Collège des anciens"),
    SECRETAIRE("secretaire", "Secrétaire", Source.COMPTES, "Collège des anciens"),
    SERVICE("surveillant_service", "Surveillant au service", Source.HISTORIQUE, "Collège des anciens"),
    SURVEILLANT_GROUPE("surveillant_groupe", "Surveillant de groupe", Source.HISTORIQUE, "Groupes de prédication", parGroupe = true),
    ADJOINT_GROUPE("adjoint_groupe", "Adjoint", Source.HISTORIQUE, "Groupes de prédication", parGroupe = true),
    PREPOSE("prepose", "Préposé aux comptes", Source.COMPTES, "Comptes"),
    DETENTEUR("detenteur", "Détenteur de la caisse", Source.COMPTES, "Comptes"),
    SUPPLEANT("suppleant", "Suppléant du détenteur", Source.COMPTES, "Comptes"),
    AUDITEUR("auditeur", "Auditeur du trimestre", Source.COMPTES, "Comptes");

    /** Ces trois postes ouvrent les comptes de l'assemblée dans l'application. */
    val ouvreComptes get() = this == PREPOSE || this == DETENTEUR || this == SUPPLEANT

    companion object {
        fun parCode(c: String): Poste? = entries.firstOrNull { it.code == c }
    }
}

/**
 * Empêche deux responsabilités incompatibles. [tenus] : poste des comptes -> identifiant de la personne.
 * Seuls les couples qui touchent le poste nommé sont vérifiés, pour qu'une ancienne incohérence ne bloque pas le reste.
 */
fun conflitComptes(poste: Poste, personne: String, tenus: Map<Poste, String>, auditeurPrecedent: String?): String? {
    if (poste.source != Source.COMPTES) return null
    for ((autre, qui) in tenus) {
        if (autre == poste || qui != personne) continue
        fun v(p: Poste) = if (p == poste || p == autre) personne else ""
        val e = erreurRoles(v(Poste.PREPOSE), v(Poste.DETENTEUR), v(Poste.SUPPLEANT), v(Poste.AUDITEUR), v(Poste.SECRETAIRE), null)
        if (e != null) return e
        if (setOf(poste, autre) == setOf(Poste.DETENTEUR, Poste.SUPPLEANT))
            return "Le détenteur de la caisse ne peut pas être son propre suppléant."
    }
    if (poste == Poste.AUDITEUR) return erreurRoles("", "", "", personne, "", auditeurPrecedent)
    return null
}

/**
 * Change le service d'une fiche à partir du mois [moisEff] : les mois passés gardent l'ancien service.
 */
fun appliquerService(o: JSONObject, nouveau: String, moisEff: String) {
    val ancien = o.str("service").ifBlank { "aucun" }
    if (nouveau == ancien) return
    val h = JSONArray(o.optJSONArray("service_histo")?.toString() ?: "[]")
    val entree = JSONObject().put("mois", moisEff).put("service", nouveau)
        .put("avant", if (h.length() == 0) ancien else h.getJSONObject(0).optString("avant", "aucun"))
    val out = JSONArray()
    for (i in 0 until h.length()) {
        val e = h.getJSONObject(i)
        if (!e.optString("mois").startsWith(moisEff.substring(0, 7))) out.put(e)
    }
    out.put(entree)
    o.put("service_histo", out)
    o.put("service", nouveau)
}
