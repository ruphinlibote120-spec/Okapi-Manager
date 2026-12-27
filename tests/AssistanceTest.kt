// Saisies obligatoires de l'assistance : semaines dues, exceptions, motifs permis.
import com.okapi.manager.Assistance
import com.okapi.manager.Changement
import java.time.LocalDate

var echecs = 0
fun <T> eq(nom: String, attendu: T, obtenu: T) {
    if (attendu != obtenu) { echecs++; println("ÉCHEC $nom : attendu $attendu, obtenu $obtenu") }
}
fun d(s: String) = LocalDate.parse(s)

fun main() {
    val deux = listOf("semaine", "weekend")
    eq("avant le début", 0, Assistance.semaines(d("2026-12-20"), emptyList(), emptyMap()).size)
    fun dus(jour: String, saisies: List<Pair<String, String>> = emptyList(), part: Map<String, Changement> = emptyMap()) =
        Assistance.enRetard(d(jour), saisies, part).map { it.lundi.toString() to it.manque }
    eq("vendredi : rien encore", emptyList<Pair<String, List<String>>>(), dus("2026-12-25"))
    eq("samedi : réunion de semaine", listOf("2026-12-21" to listOf("semaine")), dus("2026-12-26"))
    eq("dimanche : les deux", listOf("2026-12-21" to deux), dus("2026-12-27"))
    eq("complet", emptyList<Pair<String, List<String>>>(), dus("2026-12-27", listOf("2026-12-23" to "semaine", "2026-12-27" to "weekend")))
    eq("deux fois le même type ne suffit pas", listOf("2026-12-21" to listOf("weekend")), dus("2026-12-28", listOf("2026-12-22" to "semaine", "2026-12-23" to "semaine")))
    eq("une saisie, semaine suivante", listOf("2026-12-21" to listOf("weekend")), dus("2026-12-29", listOf("2026-12-23" to "semaine")))
    eq("exception : plus de rappel", emptyList<Pair<String, List<String>>>(), dus("2027-01-01", part = mapOf("2026-12-21" to Changement("assemblee_regionale"))))
    eq("les semaines en retard s'ajoutent", listOf("2026-12-28", "2026-12-21"), Assistance.enRetard(d("2027-01-04"), emptyList(), emptyMap()).map { it.lundi.toString() })
    eq("motif inconnu ignoré", 1, dus("2026-12-27", part = mapOf("2026-12-21" to Changement("vacances"))).size)
    eq("motifs proposés toute l'année", listOf("memorial", "assemblee_regionale", "assemblee_circonscription", "semaine_speciale", "semaine_speciale_autre"),
        Assistance.MOTIFS.keys.toList())

    // Changement réunion par réunion
    fun ch(sem: String, we: String, motif: String = "semaine_speciale") = mapOf("2026-12-21" to Changement(motif, "", sem, we))
    eq("annulée : plus demandée", listOf("2026-12-21" to listOf("weekend")), dus("2026-12-27", part = ch("annulee", "inchange")))
    eq("les deux annulées", emptyList<Pair<String, List<String>>>(), dus("2026-12-27", part = ch("annulee", "annulee")))
    eq("inchangée : toujours demandée", listOf("2026-12-21" to deux), dus("2026-12-27", part = ch("inchange", "inchange")))
    eq("reportée au dimanche : pas due le samedi", emptyList<Pair<String, List<String>>>(), dus("2026-12-26", part = ch("2026-12-27", "inchange")))
    eq("reportée au dimanche : due le dimanche", listOf("2026-12-21" to deux), dus("2026-12-27", part = ch("2026-12-27", "inchange")))
    eq("avancée : échéance habituelle", listOf("2026-12-21" to listOf("semaine")), dus("2026-12-26", part = ch("2026-12-22", "inchange")))

    // Choix du jour
    val l = d("2026-12-21")
    eq("choix : habituel, annulée, puis les 7 jours", listOf("inchange", "annulee", "2026-12-21", "2026-12-22", "2026-12-23", "2026-12-24", "2026-12-25", "2026-12-26", "2026-12-27"),
        Assistance.choixJour(l))

    // Contrôle de la saisie
    eq("sans motif", "Choisissez le motif.", Assistance.erreur("", "", "inchange", "inchange"))
    eq("autre assemblée sans nom", "Indiquez le nom de l'autre assemblée.", Assistance.erreur("semaine_speciale_autre", "  ", "annulee", "inchange"))
    eq("rien ne change", "Indiquez ce qui change : un nouveau jour, ou « N'a pas lieu ».", Assistance.erreur("memorial", "", "inchange", "inchange"))
    eq("saisie correcte", null, Assistance.erreur("semaine_speciale_autre", "Tshopo", "inchange", "2026-12-26"))
    // Rappel de 18 h : le mardi et le samedi pour la semaine en cours, les autres jours pour les retards
    fun note(jour: String, saisies: List<Pair<String, String>> = emptyList(), part: Map<String, Changement> = emptyMap()) =
        Assistance.aNotifier(d(jour), saisies, part).map { it.lundi.toString() to it.manque }
    val fait = listOf("2026-12-22" to "semaine", "2026-12-26" to "weekend")
    eq("mardi : la semaine en cours, et les retards", listOf("2026-12-28" to deux, "2026-12-21" to deux), note("2026-12-29"))
    eq("samedi : la semaine en cours", listOf("2027-01-04" to deux), note("2027-01-09", listOf("2026-12-22" to "semaine", "2026-12-26" to "weekend", "2026-12-29" to "semaine", "2027-01-02" to "weekend")))
    eq("samedi : la semaine déjà saisie n'est pas redemandée", listOf("2026-12-28" to listOf("weekend")), note("2027-01-02", fait + ("2026-12-29" to "semaine")))
    eq("mardi : tout est saisi, pas de rappel", emptyList<Pair<String, List<String>>>(), note("2026-12-22", listOf("2026-12-21" to "semaine", "2026-12-21" to "weekend")))
    eq("mardi : réunion annulée non citée", listOf("2026-12-21" to listOf("weekend")), note("2026-12-22", part = ch("annulee", "inchange")))
    eq("lundi : rien sans retard", emptyList<Pair<String, List<String>>>(), note("2026-12-28", fait))
    eq("lundi : les retards restent", listOf("2026-12-21" to deux), note("2026-12-28"))
    eq("avant le début", emptyList<Pair<String, List<String>>>(), note("2026-12-15"))
    eq("jours de rappel", listOf(true, false, true), listOf("2026-12-29", "2026-12-30", "2027-01-02").map { Assistance.jourDeRappel(d(it)) })

    if (echecs == 0) println("AssistanceTest : tout est bon") else { println("$echecs échec(s)"); kotlin.system.exitProcess(1) }
}
