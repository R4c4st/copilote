package fr.rc4st.assistant.cerveau.sens

import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Fait
import fr.rc4st.assistant.cerveau.Hypothese
import fr.rc4st.assistant.cerveau.NATURE_INCONNUE
import fr.rc4st.assistant.cerveau.Sens
import fr.rc4st.assistant.cerveau.choses
import java.time.ZoneId

/** Ce qui se fait le jour prévu plus souvent que le reste. */
class Aisance(private val zone: ZoneId) : Sens {
    override val id = "aisance"

    override fun faits(evts: List<Evenement>): List<Fait> = emptyList()

    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese> {
        return stables(evts, at, ::parNature)
    }

    private fun parNature(vus: List<Evenement>, at: Long): List<Hypothese> {
        val obs = observations(choses(vus).values, at, zone)
        return obs.groupBy { it.nature }.mapNotNull { (nature, groupe) ->
            if (nature == NATURE_INCONNUE) return@mapNotNull null
            val reste = obs.filter { it.nature != nature }
            val e = comparer(groupe, reste, zone, { it.premierePrevue!! }) { aLheure(it, zone) }
                ?: return@mapNotNull null
            if (e.sens <= 0) return@mapNotNull null
            Hypothese(
                "aisance:nature:$nature",
                "Les choses « $nature » se font plus souvent le jour prévu que le reste : " +
                    "${e.k} sur ${e.n}, contre ${e.kAutres} sur ${e.nAutres}.",
                e.confiance, obs.flatMap { it.evenements }.toSet(),
                obs.maxOf { it.finie ?: it.premierePrevue!! }, DEMI_VIE,
            )
        }
    }
}
