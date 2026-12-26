// Saisies obligatoires de l'assistance : semaines dues, exceptions, motifs permis.
import com.okapi.manager.Assistance
import java.time.LocalDate

var echecs = 0
fun <T> eq(nom: String, attendu: T, obtenu: T) {
    if (attendu != obtenu) { echecs++; println("ÉCHEC $nom : attendu $attendu, obtenu $obtenu") }
}
fun d(s: String) = LocalDate.parse(s)

fun main() {
    val deux = listOf("semaine", "weekend")
    eq("avant le début", 0, Assistance.semaines(d("2026-12-20"), emptyList(), emptyMap()).size)
    fun dus(jour: String, saisies: List<Pair<String, String>> = emptyList(), part: Map<String, String> = emptyMap()) =
        Assistance.enRetard(d(jour), saisies, part).map { it.lundi.toString() to it.manque }
    eq("vendredi : rien encore", emptyList<Pair<String, List<String>>>(), dus("2026-12-25"))
    eq("samedi : réunion de semaine", listOf("2026-12-21" to listOf("semaine")), dus("2026-12-26"))
    eq("dimanche : les deux", listOf("2026-12-21" to deux), dus("2026-12-27"))
    eq("complet", emptyList<Pair<String, List<String>>>(), dus("2026-12-27", listOf("2026-12-23" to "semaine", "2026-12-27" to "weekend")))
    eq("deux fois le même type ne suffit pas", listOf("2026-12-21" to listOf("weekend")), dus("2026-12-28", listOf("2026-12-22" to "semaine", "2026-12-23" to "semaine")))
    eq("une saisie, semaine suivante", listOf("2026-12-21" to listOf("weekend")), dus("2026-12-29", listOf("2026-12-23" to "semaine")))
    eq("exception : plus de rappel", emptyList<Pair<String, List<String>>>(), dus("2027-01-01", part = mapOf("2026-12-21" to "assemblee_regionale")))
    eq("les semaines en retard s'ajoutent", listOf("2026-12-28", "2026-12-21"), Assistance.enRetard(d("2027-01-04"), emptyList(), emptyMap()).map { it.lundi.toString() })
    eq("motif inconnu ignoré", 1, dus("2026-12-27", part = mapOf("2026-12-21" to "vacances")).size)
    eq("décembre : pas de Mémorial", listOf("assemblee_regionale", "assemblee_circonscription"), Assistance.motifsPermis(d("2026-12-21")))
    eq("mars : Mémorial permis", true, "memorial" in Assistance.motifsPermis(d("2027-03-22")))
    eq("semaine à cheval sur mars", true, "memorial" in Assistance.motifsPermis(d("2027-02-22").plusWeeks(1)))
    if (echecs == 0) println("AssistanceTest : tout est bon") else { println("$echecs échec(s)"); kotlin.system.exitProcess(1) }
}
