package com.okapi.manager

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Saisies obligatoires de l'assistance : chaque semaine (lundi à dimanche), la réunion de semaine
 * et la réunion de week-end. Exception : une seule saisie, ou aucune, pendant la période du
 * Mémorial, de l'assemblée régionale ou de l'assemblée de circonscription.
 */
object Assistance {
    /** Première semaine pour laquelle les deux saisies sont exigées. */
    val DEBUT: LocalDate = LocalDate.of(2026, 12, 21)

    val MOTIFS = linkedMapOf(
        "memorial" to "Mémorial (commémoration)",
        "assemblee_regionale" to "Assemblée régionale",
        "assemblee_circonscription" to "Assemblée de circonscription"
    )

    class Semaine(val lundi: LocalDate, val manque: List<String>, val motif: String?)

    fun lundi(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Le Mémorial tombe toujours en mars ou en avril : il n'est pas proposé le reste de l'année. */
    fun motifsPermis(lundi: LocalDate): List<String> =
        MOTIFS.keys.filter { m -> m != "memorial" || (0L..6L).any { lundi.plusDays(it).monthValue in 3..4 } }

    /**
     * Semaines depuis DEBUT, de la plus récente à la plus ancienne.
     * saisies : (date AAAA-MM-JJ, type) ; particulieres : lundi AAAA-MM-JJ vers motif.
     */
    fun semaines(today: LocalDate, saisies: List<Pair<String, String>>, particulieres: Map<String, String>): List<Semaine> {
        val faites = saisies.mapNotNull { (date, type) ->
            try { lundi(LocalDate.parse(date.take(10))) to type } catch (e: Exception) { null }
        }.toHashSet()
        val out = ArrayList<Semaine>()
        var l = lundi(today)
        while (!l.isBefore(DEBUT)) {
            val manque = listOf("semaine", "weekend").filter { (l to it) !in faites }
            out.add(Semaine(l, manque, particulieres[l.toString()]?.takeIf { it in MOTIFS }))
            l = l.minusWeeks(1)
        }
        return out
    }

    /**
     * Semaines avec une saisie attendue aujourd'hui : la réunion de semaine à partir du samedi,
     * celle du week-end à partir du dimanche. « manque » ne garde que les saisies déjà dues.
     */
    fun enRetard(today: LocalDate, saisies: List<Pair<String, String>>, particulieres: Map<String, String>): List<Semaine> =
        semaines(today, saisies, particulieres).filter { it.motif == null }.map { s ->
            Semaine(s.lundi, s.manque.filter { !today.isBefore(s.lundi.plusDays(if (it == "semaine") 5L else 6L)) }, null)
        }.filter { it.manque.isNotEmpty() }
}
