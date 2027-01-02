package fr.rc4st.assistant.modeles

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Tout ce qui accompagne la phrase. La liste est fermée : la date et l'heure, les choses en cours,
 * les rendez-vous de la semaine. Rien d'autre n'a de place ici.
 */

/** [lieu] : le champ « lieu » du rendez-vous, jamais sa description. */
data class RendezVousVu(val titre: String, val debut: Long, val journee: Boolean = false, val lieu: String = "")

const val CHOSES_MAX = 30
const val RDV_MAX = 30
private const val SEMAINE = 7 * 86_400_000L
private const val TITRE_MAX = 120
const val LIEU_MAX = 80

/** [choses] : ce que le modèle peut désigner, par un repère court. */
class Contexte(val texte: String, val choses: Map<String, Element>)

private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val HEURE = DateTimeFormatter.ofPattern("HH:mm")
private val JOUR = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.FRANCE)

private fun titre(s: String, max: Int = TITRE_MAX) = s.replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").trim().take(max)

/** [attente] : la chose dont on vient de demander l'heure. */
fun contexte(
    choses: List<Element>,
    rdv: List<RendezVousVu>,
    maintenant: Long,
    zone: ZoneId,
    attente: String? = null,
    /** Le lieu habituel, si elle l'a dit dans les réglages. */
    ville: String = "",
): Contexte {
    val ici = Instant.ofEpochMilli(maintenant).atZone(zone)
    fun a(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    // La chose attendue passe toujours, puis les plus proches ; les sans date à la fin.
    val gardees = choses.sortedWith(
        compareBy<Element> { it.id != attente }.thenBy { it.prevue == null }.thenBy { it.prevue },
    ).take(CHOSES_MAX)
    val reperes = gardees.mapIndexed { i, c -> "c${i + 1}" to c }.toMap()
    val donnees = linkedMapOf<String, Any>(
        "maintenant" to "${JOUR.format(ici)} ${HEURE.format(ici)}",
        "jours_suivants" to (1L..7L).map { JOUR.format(ici.plusDays(it)) },
        "choses" to reperes.map { (repere, c) ->
            linkedMapOf<String, Any>("id" to repere, "titre" to titre(c.titre)).apply {
                c.prevue?.let { put("date", DATE.format(a(it))); put("heure", HEURE.format(a(it))) }
            }
        },
        "rendez_vous" to rdv.filter { it.debut < maintenant + SEMAINE }.sortedBy { it.debut }.take(RDV_MAX).map { r ->
            linkedMapOf<String, Any>("titre" to titre(r.titre), "date" to DATE.format(a(r.debut))).apply {
                if (!r.journee) put("heure", HEURE.format(a(r.debut)))
                titre(r.lieu, LIEU_MAX).takeIf { it.isNotEmpty() }?.let { put("lieu", it) }
            }
        },
    )
    titre(ville, LIEU_MAX).takeIf { it.isNotEmpty() }?.let { donnees["lieu_habituel"] = it }
    reperes.entries.firstOrNull { it.value.id == attente }?.let { donnees["heure_attendue_pour"] = it.key }
    return Contexte(Json.ecrire(donnees), reperes)
}

/** Les échanges du jour (au moins ceux des dix dernières minutes), gardés en mémoire seulement. */
class Memoire(
    private val duree: Long = 10 * 60_000L,
    private val max: Int = 12,
    private val debutDuJour: (Long) -> Long = { it },
) {
    private val tours = ArrayDeque<Pair<Long, Echange>>()

    @Synchronized
    fun retenir(dit: String, reponse: String, at: Long) {
        tours.addLast(at to Echange(dit, reponse))
        while (tours.size > max) tours.removeFirst()
    }

    @Synchronized
    /** [jour] faux : les dernières minutes seulement. */
    fun recents(at: Long, jour: Boolean = true): List<Echange> {
        tours.removeAll { it.first < minOf(debutDuJour(at), at - duree) }
        return tours.filter { jour || it.first >= at - duree }.map { it.second }
    }

    @Synchronized
    fun vider() = tours.clear()
}
