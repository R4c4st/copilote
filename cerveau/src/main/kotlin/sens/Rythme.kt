package fr.rc4st.assistant.cerveau.sens

import fr.rc4st.assistant.cerveau.Chose
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Fait
import fr.rc4st.assistant.cerveau.Hypothese
import fr.rc4st.assistant.cerveau.SOMMEIL_NUIT
import fr.rc4st.assistant.cerveau.Sens
import fr.rc4st.assistant.cerveau.choses
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

private const val NUITS_CONNUES = 14
private const val NUITS_COURTES = 5
private const val MANQUE_MINUTES = 60

/** À quels moments, et après quelles nuits, les choses datées se font le jour prévu. */
class Rythme(private val zone: ZoneId) : Sens {
    override val id = "rythme"

    override fun faits(evts: List<Evenement>): List<Fait> = emptyList()

    private class Creneau(val cle: String, val nom: String)

    private fun creneau(ms: Long): Creneau {
        val date = Instant.ofEpochMilli(ms).atZone(zone)
        val (cle, nom) = when (date.hour) {
            in 5..11 -> "matin" to "Le matin"
            in 12..17 -> "apres-midi" to "L'après-midi"
            else -> "soir" to "Le soir"
        }
        return if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) {
            Creneau("$cle-weekend", "$nom le week-end")
        } else {
            Creneau("$cle-semaine", "$nom en semaine")
        }
    }

    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese> {
        return stables(evts, at) { vus, quand ->
            val obs = observations(choses(vus).values, quand, zone)
            parCreneau(obs) + listOfNotNull(apresNuitCourte(vus, obs))
        }
    }

    private fun hypothese(cle: String, enonce: String, ecart: Ecart, preuves: Set<String>, concernes: List<Chose>) =
        Hypothese(
            cle, enonce, ecart.confiance, preuves,
            concernes.maxOf { it.finie ?: it.premierePrevue!! }, DEMI_VIE,
        )

    private fun parCreneau(obs: List<Chose>): List<Hypothese> {
        val groupes = obs.groupBy { creneau(it.premierePrevue!!).cle }
        return groupes.mapNotNull { (cle, groupe) ->
            val reste = obs.filter { creneau(it.premierePrevue!!).cle != cle }
            val e = comparer(groupe, reste, zone, { it.premierePrevue!! }) { aLheure(it, zone) }
                ?: return@mapNotNull null
            val tendance = if (e.sens > 0) "mieux" else "moins"
            val nom = creneau(groupe.first().premierePrevue!!).nom
            hypothese(
                "rythme:$cle:$tendance",
                "$nom, ce qui est prévu se fait ${if (e.sens > 0) "plus" else "moins"} souvent le jour même : " +
                    "${e.k} sur ${e.n}, contre ${e.kAutres} sur ${e.nAutres} le reste du temps.",
                e, obs.flatMap { it.evenements }.toSet(), obs,
            )
        }
    }

    /** « Courte » : au moins une heure sous la médiane des nuits connues. Le jour concerné est celui du réveil. */
    private fun apresNuitCourte(vus: List<Evenement>, obs: List<Chose>): Hypothese? {
        val nuits = vus.filter { it.type == SOMMEIL_NUIT }
            .mapNotNull { e -> e.contenu!!["minutes"]?.toIntOrNull()?.let { Triple(jour(e.survenu, zone), it, e) } }
            .groupBy { it.first }
            // Plusieurs relevés le même jour : on garde le plus long, une sieste n'est pas une nuit.
            .mapValues { (_, l) -> l.maxBy { it.second } }
        if (nuits.size < NUITS_CONNUES) return null
        val durees = nuits.values.map { it.second }.sorted()
        val mediane = (durees[(durees.size - 1) / 2] + durees[durees.size / 2]) / 2.0
        val courtes = nuits.filterValues { it.second <= mediane - MANQUE_MINUTES }.keys
        if (courtes.size < NUITS_COURTES) return null
        val suivies = obs.filter { jour(it.premierePrevue!!, zone) in nuits.keys }
        val (apres, autres) = suivies.partition { jour(it.premierePrevue!!, zone) in courtes }
        val e = comparer(apres, autres, zone, { it.premierePrevue!! }) { aLheure(it, zone) } ?: return null
        val preuves = suivies.flatMap { it.evenements }.toSet() + nuits.values.map { it.third.id }
        return hypothese(
            "rythme:nuit-courte",
            "Après une nuit courte, ce qui est prévu se fait le jour même ${e.k} fois sur ${e.n}, " +
                "contre ${e.kAutres} sur ${e.nAutres} après les autres nuits.",
            e, preuves, suivies,
        )
    }
}
