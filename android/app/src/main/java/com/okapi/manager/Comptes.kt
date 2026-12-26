package com.okapi.manager

// Calculs de la comptabilité (S-26, TO-62, S-30, S-25c). Aucun code Android ici : voir tests/ComptesTest.kt.
// Les montants sont en centimes (Long) ; chaque monnaie est calculée à part.

const val OFFRANDE = "offrande"
const val PAIEMENT = "paiement"
const val VERSEMENT = "versement"
const val AVANCE = "avance"
const val FILIALE = "filiale"
const val CONFIER = "confier"
const val RETRAIT = "retrait"
const val RECETTE = "recette"
const val REGULARISATION = "regularisation"

data class Ligne(val code: String, val libelle: String, val c: Long, val nature: String = "")

data class Op(
    val date: String, val type: String, val lignes: List<Ligne>,
    val id: String = "", val reference: String = "", val soldee: Boolean = false
) {
    val total: Long get() = lignes.sumOf { it.c }
    val mois: String get() = date.take(7)
}

/** Encaissements, compte principal (caisse), fonds confiés à la filiale. */
data class Soldes(val enc: Long, val caisse: Long, val confies: Long) {
    val total: Long get() = enc + caisse + confies
}

/** Les six colonnes du S-26. */
data class Colonnes(
    val encE: Long = 0, val encS: Long = 0, val cpE: Long = 0, val cpS: Long = 0, val auE: Long = 0, val auS: Long = 0
) {
    operator fun plus(o: Colonnes) =
        Colonnes(encE + o.encE, encS + o.encS, cpE + o.cpE, cpS + o.cpS, auE + o.auE, auS + o.auS)
}

fun colonnes(type: String, c: Long): Colonnes = when (type) {
    OFFRANDE -> Colonnes(encE = c)
    VERSEMENT -> Colonnes(encS = c, cpE = c)
    PAIEMENT, FILIALE -> Colonnes(cpS = c)
    CONFIER -> Colonnes(cpS = c, auE = c)
    RETRAIT -> Colonnes(auS = c, cpE = c)
    RECETTE, REGULARISATION -> Colonnes(cpE = c)
    else -> Colonnes()
}

fun totauxS26(ops: List<Op>, mois: String): Colonnes =
    ops.filter { it.mois == mois }.fold(Colonnes()) { a, o -> a + colonnes(o.type, o.total) }

private fun appliquer(s: Soldes, k: Colonnes) =
    Soldes(s.enc + k.encE - k.encS, s.caisse + k.cpE - k.cpS, s.confies + k.auE - k.auS)

fun soldesDebut(depart: Soldes, ops: List<Op>, mois: String): Soldes =
    ops.filter { it.mois < mois }.fold(depart) { s, o -> appliquer(s, colonnes(o.type, o.total)) }

fun soldesFin(depart: Soldes, ops: List<Op>, mois: String): Soldes =
    appliquer(soldesDebut(depart, ops, mois), totauxS26(ops, mois))

class S30(
    val a: Long, val b: Long, val c: Long, val autresRecus: Long,
    val depenses: Map<String, Long>, val f: Long, val j: Long
) {
    val d = b + c + autresRecus
    val e = depenses.values.sum()
    val g = e + f
    val h = d - g
    val i = a + h
    val k = maxOf(0L, i - j)
}

fun s30(depart: Soldes, ops: List<Op>, mois: String, j: Long = 0): S30 {
    val m = ops.filter { it.mois == mois }
    val recus = m.filter { it.type == OFFRANDE || it.type == RECETTE || it.type == REGULARISATION }.flatMap { it.lignes }
    val depenses = LinkedHashMap<String, Long>()
    for (o in m) {
        if (o.type != PAIEMENT && o.type != FILIALE) continue
        for (l in o.lignes) {
            if (o.type == FILIALE && l.nature == "boites") continue
            val cle = l.nature.ifBlank { l.libelle }
            depenses[cle] = (depenses[cle] ?: 0L) + l.c
        }
    }
    val f = m.filter { it.type == FILIALE }.flatMap { it.lignes }.filter { it.nature == "boites" }.sumOf { it.c }
    return S30(
        soldesDebut(depart, ops, mois).total,
        recus.filter { it.code == "C" }.sumOf { it.c },
        recus.filter { it.code == "W" }.sumOf { it.c },
        recus.filter { it.code != "C" && it.code != "W" }.sumOf { it.c },
        depenses, f, j
    )
}

class TO62(val boites: Long, val resolution: Long, val assemblee: Long, val autres: Long, val confies: Long, val reemploi: Long) {
    val total = boites + resolution + assemblee + autres
    val envoye = total + confies
}

fun to62(ops: List<Op>, mois: String): TO62 {
    val m = ops.filter { it.mois == mois }
    val l = m.filter { it.type == FILIALE }.flatMap { it.lignes }
    fun s(vararg n: String) = l.filter { it.nature in n }.sumOf { it.c }
    return TO62(
        s("boites"), s("resolution", "excedent"), s("assemblee"),
        l.filter { it.nature !in listOf("boites", "resolution", "excedent", "assemblee") }.sumOf { it.c },
        m.filter { it.type == CONFIER }.sumOf { it.total },
        m.filter { it.type == RETRAIT }.sumOf { it.total }
    )
}

/** Offrandes « œuvre mondiale » du mois pas encore envoyées à la filiale. */
fun resteBoites(ops: List<Op>, mois: String): Long =
    ops.filter { it.mois == mois && it.type == OFFRANDE }.flatMap { it.lignes }.filter { it.code == "W" }.sumOf { it.c } -
        to62(ops, mois).boites

/** 0 = la caisse est juste ; négatif = il manque de l'argent. */
fun ecartCaisse(solde: Long, especes: Long, nonComptabilises: Long, avances: Long): Long =
    especes + nonComptabilises + avances - solde

fun avancesNonSoldees(ops: List<Op>, mois: String): Long =
    ops.filter { it.type == AVANCE && !it.soldee && it.mois <= mois }.sumOf { it.total }

/** Dates des offrandes qui n'ont été suivies d'aucun versement en caisse dans les 7 jours. */
fun semainesSansVersement(ops: List<Op>): List<String> {
    fun jour(d: String) = java.time.LocalDate.parse(d).toEpochDay()
    val versements = ops.filter { it.type == VERSEMENT }.map { jour(it.date) }
    return ops.filter { it.type == OFFRANDE }.map { it.date }.distinct().sorted().filter { d ->
        versements.none { it - jour(d) in 0..6 }
    }
}

/** Trimestres d'audit : sept.–nov., déc.–févr., mars–mai, juin–août. */
fun trimestreDe(mois: String): Pair<String, String> {
    var y = mois.substring(0, 4).toInt()
    val m = mois.substring(5, 7).toInt()
    val debut = when (m) { 9, 10, 11 -> 9; 12, 1, 2 -> 12; 3, 4, 5 -> 3; else -> 6 }
    if (debut == 12 && m != 12) y--
    val fin = if (debut == 12) String.format("%04d-02", y + 1) else String.format("%04d-%02d", y, debut + 2)
    return String.format("%04d-%02d", y, debut) to fin
}

/** Règles du S-27c sur les responsables. Retourne null si tout est permis. Les identifiants vides sont ignorés. */
fun erreurRoles(prepose: String, detenteur: String, suppleant: String, auditeur: String, secretaire: String, auditeurPrecedent: String?): String? = when {
    prepose.isNotBlank() && prepose == detenteur -> "Le préposé aux comptes ne peut pas être le détenteur de la caisse."
    prepose.isNotBlank() && prepose == suppleant -> "Le préposé aux comptes ne peut pas être le suppléant du détenteur."
    auditeur.isNotBlank() && auditeur == secretaire -> "Le secrétaire ne peut pas être l'auditeur."
    auditeur.isNotBlank() && auditeur == prepose -> "Le préposé aux comptes ne peut pas être l'auditeur."
    auditeur.isNotBlank() && auditeur == auditeurPrecedent -> "La même personne ne peut pas auditer deux fois de suite."
    else -> null
}

/** « 1 392,97 » → 139297. Null si vide ou illisible. */
fun lireMontant(t: String): Long? {
    val v = t.filter { !it.isWhitespace() && it != '\u00A0' && it != '\u202F' }.replace(',', '.')
    if (!v.matches(Regex("-?\\d{1,12}(\\.\\d{1,2})?"))) return null
    return java.math.BigDecimal(v).movePointRight(2).toLong()
}

fun ecrireMontant(c: Long): String {
    val a = Math.abs(c)
    val entier = (a / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
    val dec = if (a % 100 == 0L) "" else "," + (a % 100).toString().padStart(2, '0')
    return (if (c < 0) "-" else "") + entier + dec
}

/** Dépenses de l'assemblée du mois (ligne [e] du S-30) sans les versements d'excédent. */
fun depensesCourantes(depart: Soldes, ops: List<Op>, mois: String): Long {
    val r = s30(depart, ops, mois)
    return r.e - (r.depenses["excedent"] ?: 0L)
}

/** Fourchette du solde maximal : 2 à 3 fois la dépense mensuelle moyenne, ajustement annuel compris. */
fun soldeMaximal(mensuelles: List<Long>, ajustementAnnuel: Long): Pair<Long, Long> {
    val douze = mensuelles.takeLast(12)
    if (douze.isEmpty()) return 0L to 0L
    val moyenne = douze.sum() / douze.size + ajustementAnnuel / 12
    return 2 * moyenne to 3 * moyenne
}
