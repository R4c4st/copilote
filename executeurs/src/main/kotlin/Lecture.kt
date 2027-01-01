package fr.rc4st.assistant.executeurs

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Une occurrence telle que l'agenda la donne. Une journée entière va de minuit à minuit en temps universel. */
data class Occurrence(
    val entree: String,
    val titre: String,
    val debut: Long,
    val fin: Long,
    val journee: Boolean,
    val refusee: Boolean = false,
    val annulee: Boolean = false,
)

/** Un rendez-vous d'un agenda lu : jamais une chose, on ne le « fait » pas. */
data class RendezVous(val entree: String, val titre: String, val debut: Long, val fin: Long, val journee: Boolean)

/**
 * Les rendez-vous à montrer entre le début d'aujourd'hui et [jours] plus tard, sans les nôtres :
 * [notres] sont nos identifiants d'entrées, [doubles] les couples « empreinte du titre + début » déjà montrés
 * comme choses. Les bornes d'une journée entière sont ramenées à minuit d'ici.
 */
fun rendezVous(
    occurrences: List<Occurrence>,
    notres: Set<String>,
    doubles: Set<Pair<String, Long>>,
    maintenant: Long,
    zone: ZoneId,
    jours: Long = 8,
): List<RendezVous> {
    val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val debut = aujourdhui.atStartOfDay(zone).toInstant().toEpochMilli()
    val fin = aujourdhui.plusDays(jours).atStartOfDay(zone).toInstant().toEpochMilli()
    fun ici(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    return occurrences
        .filter { !it.refusee && !it.annulee && it.entree !in notres }
        .map {
            val d = if (it.journee) ici(it.debut) else it.debut
            val f = if (it.journee) ici(it.fin) else it.fin
            RendezVous(it.entree, it.titre, d, f, it.journee)
        }
        // Un rendez-vous commencé la veille et encore en cours compte ; un rendez-vous d'un instant aussi.
        .filter { it.debut < fin && (it.fin > debut || it.debut >= debut) }
        .filter { empreinte(it.titre) to it.debut !in doubles }
        .distinct()
        .sortedWith(compareBy({ it.debut }, { !it.journee }, { it.titre }))
}
