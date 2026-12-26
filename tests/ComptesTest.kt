// Vérification des calculs avec les spécimens officiels S-190c (S-26) et S-191c (S-30).
import com.okapi.manager.*

var echecs = 0
fun <T> eq(nom: String, attendu: T, obtenu: T) {
    if (attendu != obtenu) { echecs++; println("ÉCHEC $nom : attendu $attendu, obtenu $obtenu") }
}
fun m(s: String) = lireMontant(s)!!
fun off(j: Int, w: String?, c: String?) = Op("20XX-03-%02d".format(j), OFFRANDE, listOfNotNull(
    w?.let { Ligne("W", "Œuvre mondiale", m(it)) }, c?.let { Ligne("C", "Assemblée locale", m(it)) }))
fun dep(j: Int, s: String) = Op("20XX-03-%02d".format(j), VERSEMENT, listOf(Ligne("D", "Dépôt en caisse", m(s))))
fun pay(j: Int, s: String, nature: String) = Op("20XX-03-%02d".format(j), PAIEMENT, listOf(Ligne("E", nature, m(s), nature)))

fun main() {
    eq("lire", 139297L, m("1 392,97")); eq("lire point", 1050L, m("10.5")); eq("lire vide", null, lireMontant("")); eq("lire texte", null, lireMontant("abc"))
    eq("lire 3 décimales", null, lireMontant("1,234"))
    eq("écrire", "1 392,97", ecrireMontant(139297)); eq("écrire entier", "67 000", ecrireMontant(6700000)); eq("écrire négatif", "-0,05", ecrireMontant(-5))

    val ops = listOf(
        off(1, "266,20", "267,90"), pay(1, "36,20", "circonscription"), off(4, "150,25", "84,60"), pay(4, "6,20", "salle"),
        dep(5, "768,95"), pay(6, "127,80", "salle"), off(8, "75,50", "53,78"), off(11, "89,00", "81,00"), dep(12, "299,28"),
        off(15, "105,17", "72,25"), off(18, "85,15", "61,00"), dep(19, "323,57"), pay(21, "80,00", "salle"),
        off(22, "341,70", "131,80"), off(25, "160,00", "72,50"), off(25, null, "76,00"), pay(25, "10,00", "orateur"), pay(25, "40,00", "salle"),
        dep(26, "782,00"), off(29, "120,00", "95,75"), dep(30, "215,75"),
        Op("20XX-03-31", FILIALE, listOf(Ligne("", "Œuvre mondiale (boîtes)", m("1392,97"), "boites"),
            Ligne("E", "Résolution", m("200"), "resolution"), Ligne("E", "Fonds excédentaires", m("205"), "excedent"))),
        Op("20XX-03-31", CONFIER, listOf(Ligne("", "Fonds confiés", m("300"))))
    )
    val depart = Soldes(0, m("1300,65"), m("1260"))

    val t = totauxS26(ops, "20XX-03")
    eq("enc entrées", m("2389,55"), t.encE); eq("enc sorties", m("2389,55"), t.encS)
    eq("caisse entrées", m("2389,55"), t.cpE); eq("caisse sorties", m("2398,17"), t.cpS)
    eq("confiés entrées", m("300"), t.auE); eq("confiés sorties", 0L, t.auS)
    val fin = soldesFin(depart, ops, "20XX-03")
    eq("enc final", 0L, fin.enc); eq("caisse finale", m("1292,03"), fin.caisse); eq("confiés final", m("1560"), fin.confies); eq("total", m("2852,03"), fin.total)
    eq("mois sans opération : report", fin, soldesFin(depart, ops, "20XX-04"))
    eq("avant le mois", depart, soldesDebut(depart, ops, "20XX-03"))

    val r = s30(depart, ops, "20XX-03", m("1700"))
    eq("a", m("2560,65"), r.a); eq("b", m("996,58"), r.b); eq("c", m("1392,97"), r.c); eq("d", m("2389,55"), r.d)
    eq("e", m("705,20"), r.e); eq("f", m("1392,97"), r.f); eq("g", m("2098,17"), r.g); eq("h", m("291,38"), r.h)
    eq("i", m("2852,03"), r.i); eq("i = S-26", fin.total, r.i); eq("k", m("1152,03"), r.k)
    eq("salle", m("254"), r.depenses["salle"]); eq("résolution", m("200"), r.depenses["resolution"]); eq("excédent", m("205"), r.depenses["excedent"])
    eq("k jamais négatif", 0L, s30(depart, ops, "20XX-03", m("9999")).k)

    val to = to62(ops, "20XX-03")
    eq("boîtes", m("1392,97"), to.boites); eq("résolution TO", m("405"), to.resolution); eq("total dons", m("1797,97"), to.total)
    eq("confiés TO", m("300"), to.confies); eq("total envoyé", m("2097,97"), to.envoye)

    eq("rapprochement", 0L, ecartCaisse(fin.caisse, m("1242,03"), m("20"), m("30")))
    eq("manque", m("-10"), ecartCaisse(fin.caisse, m("1232,03"), m("20"), m("30")))

    val av = Op("20XX-03-07", AVANCE, listOf(Ligne("", "Avance", m("30"))))
    eq("avance hors S-26", totauxS26(ops, "20XX-03"), totauxS26(ops + av, "20XX-03"))
    eq("avance non soldée", m("30"), avancesNonSoldees(ops + av, "20XX-03"))
    eq("avance soldée", 0L, avancesNonSoldees(ops + av.copy(soldee = true), "20XX-03"))

    eq("W à envoyer", 0L, resteBoites(ops, "20XX-03"))
    eq("W non envoyé", m("10"), resteBoites(ops + off(31, "10", null), "20XX-03"))

    eq("semaine sans versement", listOf("20XX-03-10"), semainesSansVersement(listOf(
        Op("2026-03-03", OFFRANDE, listOf(Ligne("C", "", 100))).copy(date = "2026-03-03"),
        Op("2026-03-10", OFFRANDE, listOf(Ligne("C", "", 100))), Op("2026-03-04", VERSEMENT, listOf(Ligne("D", "", 100))))).map { "20XX" + it.substring(4) })

    eq("trimestre", "2026-09" to "2026-11", trimestreDe("2026-10"))
    eq("trimestre déc.", "2026-12" to "2027-02", trimestreDe("2027-01"))
    eq("trimestre juin", "2027-06" to "2027-08", trimestreDe("2027-08"))

    eq("rôles ok", null, erreurRoles("p", "d", "s", "a", "sec", null))
    eq("préposé détenteur", true, erreurRoles("p", "p", "", "", "sec", null) != null)
    eq("préposé suppléant", true, erreurRoles("p", "d", "p", "", "sec", null) != null)
    eq("auditeur secrétaire", true, erreurRoles("p", "d", "", "sec", "sec", null) != null)
    eq("auditeur préposé", true, erreurRoles("p", "d", "", "p", "sec", null) != null)
    eq("auditeur deux fois", true, erreurRoles("p", "d", "", "a", "sec", "a") != null)

    // Solde maximal (S-27c, paragraphe 10) : entre 2 et 3 fois la dépense mensuelle moyenne.
    eq("max 12 mois", m("200000") to m("300000"), soldeMaximal(List(12) { m("100000") }, 0))
    eq("max 6 mois + hausse", m("220000") to m("330000"), soldeMaximal(List(6) { m("100000") }, m("120000")))
    eq("max 13 mois : les 12 derniers", m("200000") to m("300000"), soldeMaximal(listOf(m("900000")) + List(12) { m("100000") }, 0))
    eq("max sans historique", 0L to 0L, soldeMaximal(emptyList(), 0))
    eq("dépenses courantes sans excédent", m("500.20"), depensesCourantes(depart, ops, "20XX-03"))

    println(if (echecs == 0) "OK : tous les calculs sont justes" else "$echecs échec(s)")
    if (echecs > 0) kotlin.system.exitProcess(1)
}
