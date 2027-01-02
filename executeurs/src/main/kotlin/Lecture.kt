package fr.rc4st.assistant.executeurs

import java.text.Normalizer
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
    /** Le champ « lieu », jamais la description. */
    val lieu: String = "",
)

/** En deçà de cet écart, deux débuts peuvent désigner le même moment. */
const val PROCHE = 20 * 60_000L

/** Les mots qui ne disent pas de quoi il s'agit. */
private val VIDES = setOf(
    "avec", "chez", "pour", "dans", "sur", "sous", "vers", "des", "les", "une", "aux", "mon", "ton", "son", "mes", "ses",
    "faire", "aller", "rendre", "partie", "rendez", "vous", "rdv", "reservation", "heure", "heures",
)

private fun sansAccents(s: String) =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

private fun mots(titre: String) = sansAccents(titre).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

fun estUnDepart(titre: String) = mots(titre).firstOrNull() == "depart"

/** Le même moment écrit autrement ? Un mot qui compte en commun. Un départ n'est pas le rendez-vous qu'il précède. */
fun memeSujet(notre: String, recu: String): Boolean {
    if (estUnDepart(notre) != estUnDepart(recu)) return false
    val utiles = mots(recu).filter { it.length >= 3 && it !in VIDES }.toSet()
    return mots(notre).any { it in utiles }
}

/** Un rendez-vous d'un agenda lu : jamais une chose, on ne le « fait » pas. */
data class RendezVous(
    val entree: String,
    val titre: String,
    val debut: Long,
    val fin: Long,
    val journee: Boolean,
    val lieu: String = "",
)

/**
 * Les rendez-vous à montrer entre le début d'aujourd'hui et [jours] plus tard, sans les nôtres :
 * [notres] sont nos identifiants d'entrées, [doubles] les couples « empreinte du titre + début » déjà montrés
 * comme choses, [rattaches] les couples « entrée + début » qu'une de nos choses représente déjà.
 * Les bornes d'une journée entière sont ramenées à minuit d'ici.
 */
fun rendezVous(
    occurrences: List<Occurrence>,
    notres: Set<String>,
    doubles: Set<Pair<String, Long>>,
    maintenant: Long,
    zone: ZoneId,
    jours: Long = 8,
    rattaches: Set<Pair<String, Long>> = emptySet(),
): List<RendezVous> {
    val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val debut = aujourdhui.atStartOfDay(zone).toInstant().toEpochMilli()
    val fin = aujourdhui.plusDays(jours).atStartOfDay(zone).toInstant().toEpochMilli()
    fun ici(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    return occurrences
        .filter { !it.refusee && !it.annulee && it.entree !in notres && it.entree to it.debut !in rattaches }
        .map {
            val d = if (it.journee) ici(it.debut) else it.debut
            val f = if (it.journee) ici(it.fin) else it.fin
            RendezVous(it.entree, it.titre, d, f, it.journee, it.lieu)
        }
        // Un rendez-vous commencé la veille et encore en cours compte ; un rendez-vous d'un instant aussi.
        .filter { it.debut < fin && (it.fin > debut || it.debut >= debut) }
        .filter { empreinte(it.titre) to it.debut !in doubles }
        .distinct()
        .sortedWith(compareBy({ it.debut }, { !it.journee }, { it.titre }))
}
