package fr.rc4st.assistant.cerveau.sens

import fr.rc4st.assistant.cerveau.Chose
import fr.rc4st.assistant.cerveau.EtatChose
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Fait
import fr.rc4st.assistant.cerveau.Hypothese
import fr.rc4st.assistant.cerveau.NATURE_INCONNUE
import fr.rc4st.assistant.cerveau.Piste
import fr.rc4st.assistant.cerveau.Sens
import fr.rc4st.assistant.cerveau.choses
import java.time.ZoneId

private const val REPORTS_NOTABLES = 3
private const val RAISONS_MINIMUM = 4
private const val QUESTION = "Il te manque du temps, une réponse de quelqu'un, ou c'est autre chose ?"

private val LIBELLES = mapOf(
    "temps" to "le temps",
    "attente" to "une attente",
    "priorite" to "la priorité",
    "envie" to "l'envie",
    "flou" to "un point pas clair",
)

private val PISTES = mapOf(
    "temps" to setOf(Piste.AUTRE_CRENEAU),
    "attente" to setOf(Piste.RELANCER),
    "envie" to setOf(Piste.DECOUPER, Piste.ABANDONNER),
    "flou" to setOf(Piste.DECOUPER),
    "priorite" to setOf(Piste.ABANDONNER),
)

/** La raison qui fait au moins 60 % d'au moins 4 raisons données, avec son effectif. */
private fun majoritaire(raisons: List<String>): Pair<String, Int>? {
    if (raisons.size < RAISONS_MINIMUM) return null
    val (raison, n) = raisons.groupingBy { it }.eachCount().maxBy { it.value }
    return if (n * 5 >= raisons.size * 3) raison to n else null
}

/** Ce qui glisse (reporté ou en retard) par nature, et les choses souvent reportées une à une. */
class Evitements(private val zone: ZoneId) : Sens {
    override val id = "evitement"

    override fun faits(evts: List<Evenement>): List<Fait> = choses(evts).values
        .filter { it.etat == EtatChose.OUVERTE && it.reports >= REPORTS_NOTABLES }
        .map { c ->
            val valeurs = buildMap {
                put("titre", c.titre)
                put("reports", "${c.reports}")
                majoritaire(c.raisons)?.let { put("raison", it.first) }
            }
            Fait("evitement:chose:${c.id}", valeurs, c.evenements)
        }

    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese> {
        return stables(evts, at, ::parNature)
    }

    private fun parNature(vus: List<Evenement>, at: Long): List<Hypothese> {
        val suivies = choses(vus).values
            .filter { recente(it, at) && (it.finie != null || it.reports > 0 || enRetard(it, at, zone)) }
        return suivies.groupBy { it.nature }.mapNotNull { (nature, groupe) ->
            if (nature == NATURE_INCONNUE) return@mapNotNull null
            val reste = suivies.filter { it.nature != nature }
            val e = comparer(groupe, reste, zone, ::date) { it.reports > 0 || enRetard(it, at, zone) }
                ?: return@mapNotNull null
            if (e.sens <= 0) return@mapNotNull null
            val raisons = groupe.flatMap { it.raisons }
            val tete = majoritaire(raisons)
            var enonce = "Les choses « $nature » glissent plus que le reste (reportées ou en retard) : " +
                "${e.k} sur ${e.n}, contre ${e.kAutres} sur ${e.nAutres}."
            if (tete != null) {
                enonce += " Raison que tu donnes le plus : ${LIBELLES.getValue(tete.first)} " +
                    "(${tete.second} sur ${raisons.size})."
            }
            Hypothese(
                "evitement:nature:$nature", enonce, e.confiance, suivies.flatMap { it.evenements }.toSet(),
                suivies.maxOf { it.finie ?: date(it) }, DEMI_VIE,
                question = QUESTION.takeIf { raisons.size < RAISONS_MINIMUM },
                pistes = tete?.let { PISTES.getValue(it.first) }.orEmpty(),
            )
        }
    }

    private fun date(c: Chose) = c.premierePrevue ?: c.notee
}
