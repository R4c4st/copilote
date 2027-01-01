package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.Brouillon
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.NATURE_INCONNUE
import fr.rc4st.assistant.cerveau.Source
import fr.rc4st.assistant.cerveau.choseNotee
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** DEMANDE : parti vers l'Horloge. Android ne permet pas d'aller au-delà, il n'y a donc pas de « confirmé » ici. */
enum class EtatSonnerie { DEMANDE, SANS_HORLOGE, ECHEC }

data class Sonnerie(val etat: EtatSonnerie, val resultat: Resultat)

private val SOIR = LocalTime.of(20, 0)

/** Prochaine fois que la pendule marquera cette heure ; une heure sautée au printemps glisse d'autant. */
fun prochaineFois(heure: Int, minute: Int, at: Long, zone: ZoneId): ZonedDateTime {
    val maintenant = Instant.ofEpochMilli(at).atZone(zone)
    var jour = maintenant.toLocalDate()
    while (true) {
        val t = jour.atTime(heure, minute).atZone(zone)
        if (t.isAfter(maintenant)) return t
        jour = jour.plusDays(1)
    }
}

/**
 * L'Horloge ne prend qu'une heure. Si [cible] n'est pas la prochaine fois que cette heure revient, la demander
 * maintenant ferait sonner trop tôt : on rend l'instant où rappeler de poser le réveil (la veille à 20 h,
 * ou juste après l'heure de la veille si elle est plus tardive). Nul : on peut demander tout de suite.
 */
fun rappelDeReveil(cible: Long, at: Long, zone: ZoneId): Long? {
    val t = Instant.ofEpochMilli(cible).atZone(zone)
    if (prochaineFois(t.hour, t.minute, at, zone).toInstant().toEpochMilli() >= cible) return null
    val veille = t.toLocalDate().minusDays(1)
    val soir = veille.atTime(SOIR).atZone(zone)
    val apres = veille.atTime(t.toLocalTime()).atZone(zone).plusMinutes(5)
    return maxOf(soir, apres).toInstant().toEpochMilli()
}

private fun dire(h: Int, m: Int) = "$h h" + if (m == 0) "" else " %02d".format(m)

fun dureeLisible(secondes: Int): String {
    val h = secondes / 3600
    val m = secondes % 3600 / 60
    val s = secondes % 60
    return listOfNotNull("$h h".takeIf { h > 0 }, "$m min".takeIf { m > 0 }, "$s s".takeIf { s > 0 }).joinToString(" ")
}

class Horloge(private val coeur: Coeur, private val service: ServiceHorloge, private val zone: ZoneId) {
    fun executer(ordre: Ordre, at: Long): Sonnerie {
        fun non(r: Resultat) = Sonnerie(EtatSonnerie.ECHEC, r)
        val quoi: String
        val geste: () -> Unit
        when (val a = ordre.action) {
            is Action.PoserReveil -> {
                if (a.heure !in 0..23 || a.minute !in 0..59) return non(Resultat(Issue.REFUSEE, "Heure invalide."))
                val t = prochaineFois(a.heure, a.minute, at, zone)
                val jour = if (t.toLocalDate() == Instant.ofEpochMilli(at).atZone(zone).toLocalDate()) "aujourd'hui" else "demain"
                quoi = "Réveil à ${dire(t.hour, t.minute)} $jour"
                geste = { service.reveil(a.heure, a.minute, a.libelle) }
            }
            is Action.LancerMinuteur -> {
                if (a.secondes !in 1..86_400) return non(Resultat(Issue.REFUSEE, "Durée invalide."))
                quoi = "Minuteur de ${dureeLisible(a.secondes)}"
                geste = { service.minuteur(a.secondes, a.libelle) }
            }
            else -> return non(REFUS_ORDRE)
        }
        if (!ordre.prendre(at)) return non(REFUS_ORDRE)
        return try {
            geste()
            Sonnerie(EtatSonnerie.DEMANDE, rendre(coeur, ordre, Issue.INCERTAINE, at, "horloge", "$quoi, demandé à l'Horloge."))
        } catch (p: Panne) {
            if (p.genre == Genre.INTROUVABLE) {
                Sonnerie(
                    EtatSonnerie.SANS_HORLOGE,
                    rendre(coeur, ordre, Issue.ECHOUEE, at, "horloge", "$quoi : aucune application d'horloge."),
                )
            } else {
                non(rendre(coeur, ordre, Issue.ECHOUEE, at, "horloge", "$quoi : la demande n'est pas partie."))
            }
        }
    }
}

/** Un réveil trop lointain devient une chose à faire la veille, avec de quoi répondre à « Pourquoi ? ». */
fun noterReveilDiffere(coeur: Coeur, id: String, demande: String, reveil: Long, rappel: Long, at: Long, zone: ZoneId) {
    val t = Instant.ofEpochMilli(reveil).atZone(zone)
    coeur.recevoir(choseNotee(id, "Pose ton réveil de ${dire(t.hour, t.minute)}", NATURE_INCONNUE, at, prevue = rappel))
    val jour = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE).format(t)
    coeur.recevoir(
        Brouillon(
            at, at, Source("executeur"), FAITE,
            mapOf(
                "action" to "reveil.differer", "origine" to demande, "chose" to id,
                "detail" to "Tu as demandé un réveil pour $jour. L'Horloge ne prend pas de date : je te le rappelle la veille.",
            ),
        ),
    )
}
