package fr.rc4st.assistant.cerveau

enum class EtatChose { OUVERTE, FAITE, ABANDONNEE }

data class Chose(
    val id: String,
    val titre: String,
    val nature: String,
    val capsule: String?,
    val sphere: String?,
    val notee: Long,
    val prevue: Long?,
    val premierePrevue: Long?,
    /** Date à laquelle elle a été faite ou abandonnée. */
    val finie: Long?,
    val reports: Int,
    val raisons: List<String>,
    val etat: EtatChose,
    val evenements: Set<String>,
)

/**
 * Projection des événements « chose.* », dans l'ordre des faits et non d'arrivée.
 * Un événement incomplet ou qui vise une chose inconnue est ignoré.
 */
fun choses(evts: List<Evenement>): Map<String, Chose> {
    val tries = evts.filter { it.contenu != null && it.type.startsWith("chose.") }
        .sortedWith(compareBy({ it.survenu }, { it.rang }))
    val choses = LinkedHashMap<String, Chose>()
    for (e in tries.filter { it.type == CHOSE_NOTEE }) {
        val c = e.contenu!!
        val id = c["chose"] ?: continue
        val titre = c["titre"] ?: continue
        val nature = c["nature"] ?: continue
        if (id in choses) continue
        val prevue = c["prevue"]?.toLongOrNull()
        choses[id] = Chose(
            id, titre, nature, c["capsule"], c["sphere"], e.survenu, prevue, prevue, null, 0, emptyList(),
            EtatChose.OUVERTE, setOf(e.id),
        )
    }
    for (e in tries) {
        val c = e.contenu!!
        val chose = choses[c["chose"] ?: continue] ?: continue
        val suite = when (e.type) {
            CHOSE_PLANIFIEE -> c["prevue"]?.toLongOrNull()?.let {
                chose.copy(prevue = it, premierePrevue = chose.premierePrevue ?: it)
            }
            CHOSE_REPORTEE -> c["a"]?.toLongOrNull()?.takeIf { chose.etat == EtatChose.OUVERTE }?.let { a ->
                val raison = c["raison"]?.takeIf { it in RAISONS && e.source.connecteur == UTILISATEUR }
                chose.copy(
                    prevue = a,
                    premierePrevue = chose.premierePrevue ?: c["de"]?.toLongOrNull() ?: a,
                    reports = chose.reports + 1,
                    raisons = chose.raisons + listOfNotNull(raison),
                )
            }
            CHOSE_FAITE -> chose.copy(etat = EtatChose.FAITE, finie = e.survenu)
            CHOSE_ROUVERTE -> chose.copy(etat = EtatChose.OUVERTE, finie = null)
            CHOSE_ABANDONNEE -> chose.copy(etat = EtatChose.ABANDONNEE, finie = e.survenu)
            else -> null
        } ?: continue
        choses[chose.id] = suite.copy(evenements = suite.evenements + e.id)
    }
    return choses
}
