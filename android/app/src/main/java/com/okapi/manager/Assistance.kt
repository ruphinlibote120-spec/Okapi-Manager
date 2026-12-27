package com.okapi.manager

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Changement de réunion d'une semaine : le motif, l'autre assemblée s'il y a lieu et, pour chaque
 * réunion, « inchange », « annulee » ou la nouvelle date AAAA-MM-JJ. Une valeur vide vient d'une
 * version précédente : la réunion n'est alors pas exigée.
 */
class Changement(val motif: String, val autre: String = "", val jourSemaine: String = "", val jourWeekend: String = "") {
    fun jour(type: String) = if (type == "weekend") jourWeekend else jourSemaine
}

/**
 * Saisies obligatoires de l'assistance : chaque semaine (lundi à dimanche), la réunion de semaine
 * et la réunion de week-end. Exception : une réunion qui n'a pas lieu, à cause d'un des motifs de
 * changement, n'est pas demandée.
 */
object Assistance {
    /** Première semaine pour laquelle les deux saisies sont exigées. */
    val DEBUT: LocalDate = LocalDate.of(2026, 12, 21)

    const val INCHANGE = "inchange"
    const val ANNULEE = "annulee"
    const val AUTRE_ASSEMBLEE = "semaine_speciale_autre"

    val MOTIFS = linkedMapOf(
        "memorial" to "Mémorial (commémoration)",
        "assemblee_regionale" to "Assemblée régionale",
        "assemblee_circonscription" to "Assemblée de circonscription",
        "semaine_speciale" to "Notre semaine spéciale",
        AUTRE_ASSEMBLEE to "Semaine spéciale d'une autre assemblée"
    )

    class Semaine(val lundi: LocalDate, val manque: List<String>, val changement: Changement?) {
        val motif: String? get() = changement?.motif
        /** Faux si la réunion n'a pas lieu cette semaine-là. */
        fun exige(type: String): Boolean = changement?.jour(type)?.let { it.isNotBlank() && it != ANNULEE } ?: true
        /** Saisies encore attendues. */
        val aSaisir: List<String> get() = manque.filter { exige(it) }
    }

    fun lundi(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Valeurs possibles pour une réunion : jour habituel, pas de réunion, ou un jour de la semaine. */
    fun choixJour(lundi: LocalDate): List<String> =
        listOf(INCHANGE, ANNULEE) + (0L..6L).map { lundi.plusDays(it).toString() }

    /** Ce qui manque pour enregistrer un changement, ou null. */
    fun erreur(motif: String, autre: String, jourSemaine: String, jourWeekend: String): String? = when {
        motif !in MOTIFS -> "Choisissez le motif."
        motif == AUTRE_ASSEMBLEE && autre.isBlank() -> "Indiquez le nom de l'autre assemblée."
        jourSemaine == INCHANGE && jourWeekend == INCHANGE -> "Indiquez ce qui change : un nouveau jour, ou « N'a pas lieu »."
        else -> null
    }

    /**
     * Semaines depuis DEBUT, de la plus récente à la plus ancienne.
     * saisies : (date AAAA-MM-JJ, type) ; particulieres : lundi AAAA-MM-JJ vers changement.
     */
    fun semaines(today: LocalDate, saisies: List<Pair<String, String>>, particulieres: Map<String, Changement>): List<Semaine> {
        val faites = saisies.mapNotNull { (date, type) ->
            try { lundi(LocalDate.parse(date.take(10))) to type } catch (e: Exception) { null }
        }.toHashSet()
        val out = ArrayList<Semaine>()
        var l = lundi(today)
        while (!l.isBefore(DEBUT)) {
            val manque = listOf("semaine", "weekend").filter { (l to it) !in faites }
            out.add(Semaine(l, manque, particulieres[l.toString()]?.takeIf { it.motif in MOTIFS }))
            l = l.minusWeeks(1)
        }
        return out
    }

    /** La réunion de semaine est due le samedi, celle du week-end le dimanche, ou le nouveau jour s'il est plus tard. */
    private fun echeance(s: Semaine, type: String): LocalDate {
        val habituelle = s.lundi.plusDays(if (type == "semaine") 5L else 6L)
        val nouveau = try { LocalDate.parse(s.changement?.jour(type).orEmpty()) } catch (e: Exception) { null }
        return if (nouveau != null && nouveau.isAfter(habituelle)) nouveau else habituelle
    }

    /** Semaines avec une saisie attendue aujourd'hui. « manque » ne garde que les saisies déjà dues. */
    fun enRetard(today: LocalDate, saisies: List<Pair<String, String>>, particulieres: Map<String, Changement>): List<Semaine> =
        semaines(today, saisies, particulieres).map { s ->
            Semaine(s.lundi, s.aSaisir.filter { !today.isBefore(echeance(s, it)) }, s.changement)
        }.filter { it.manque.isNotEmpty() }

    /** Le rappel demandé : le mardi et le samedi. */
    fun jourDeRappel(d: LocalDate) = d.dayOfWeek == DayOfWeek.TUESDAY || d.dayOfWeek == DayOfWeek.SATURDAY

    /**
     * Ce que la notification de 18 h annonce. Le mardi et le samedi : tout ce qui reste à saisir de la semaine
     * en cours, puis les retards. Les autres jours : les retards seulement. Vide : pas de notification.
     */
    fun aNotifier(today: LocalDate, saisies: List<Pair<String, String>>, particulieres: Map<String, Changement>): List<Semaine> {
        val retard = enRetard(today, saisies, particulieres)
        if (!jourDeRappel(today)) return retard
        val courante = semaines(today, saisies, particulieres).firstOrNull() ?: return retard
        return (listOf(Semaine(courante.lundi, courante.aSaisir, courante.changement)) + retard.filter { it.lundi != courante.lundi })
            .filter { it.manque.isNotEmpty() }
    }
}
