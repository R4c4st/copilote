package fr.rc4st.assistant.rappels

import fr.rc4st.assistant.prise.Rappel
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Ce qu'on garde hors du cerveau : des identifiants et des heures, rien d'autre. */
data class Inscription(val quand: Long, val alarme: Long, val montre: Boolean = false)

interface Alarmes {
    fun poser(alarme: Long)

    fun annuler(alarme: Long)
}

interface Registre {
    fun lire(): Map<String, Inscription>

    fun ecrire(inscriptions: Map<String, Inscription>)
}

interface Afficheur {
    fun montrer(rappels: List<Rappel>)
}

const val ECART_DE_GROUPE = 5 * 60_000L

/** Jusqu'où l'on remonte pour retrouver un rappel manqué. */
const val FENETRE_DES_MANQUES = 12 * 3_600_000L

class Planificateur(
    private val alarmes: Alarmes,
    private val registre: Registre,
    private val afficheur: Afficheur,
) {
    /** Reconstruit toutes les alarmes et montre les rappels manqués. Sans effet s'il est répété. */
    fun replanifier(maintenant: Long, rappels: List<Rappel>) {
        val avant = registre.lire()
        val manques = rappels.filter {
            val i = avant[it.id]
            i != null && !i.montre && i.quand == it.prevue && i.alarme <= maintenant
        }
        val idsManques = manques.map { it.id }.toSet()

        val apres = mutableMapOf<String, Inscription>()
        // Montré avec son groupe avant son heure : on s'en souvient pour ne pas resonner.
        for (r in manques) if (r.prevue > maintenant) apres[r.id] = avant.getValue(r.id).copy(montre = true)
        val aPoser = mutableListOf<Rappel>()
        for (r in rappels) {
            if (r.prevue <= maintenant || r.id in idsManques) continue
            val i = avant[r.id]
            // Déjà montré avec son groupe, un peu en avance : ne pas resonner.
            if (i != null && i.montre && i.quand == r.prevue) apres[r.id] = i else aPoser += r
        }
        for (groupe in grouper(aPoser)) {
            val heure = groupe.first().prevue
            for (r in groupe) apres[r.id] = Inscription(r.prevue, heure)
        }

        val voulues = apres.values.filter { !it.montre }.map { it.alarme }.toSet()
        avant.values.map { it.alarme }.toSet().minus(voulues).forEach(alarmes::annuler)
        // Reposer une alarme existante la remplace : pas de doublon, et elle revient après un redémarrage.
        voulues.sorted().forEach(alarmes::poser)
        registre.ecrire(apres)
        if (manques.isNotEmpty()) afficheur.montrer(manques)
    }

    /** Une alarme vient de se déclencher. */
    fun sonner(alarme: Long, rappels: List<Rappel>) {
        val avant = registre.lire()
        val dus = rappels.filter {
            val i = avant[it.id]
            i != null && !i.montre && i.alarme == alarme && i.quand == it.prevue
        }
        registre.ecrire(
            avant.mapValues { (_, i) -> if (i.alarme == alarme) i.copy(montre = true) else i },
        )
        if (dus.isNotEmpty()) afficheur.montrer(dus)
    }

    private fun grouper(rappels: List<Rappel>): List<List<Rappel>> {
        val groupes = mutableListOf<MutableList<Rappel>>()
        for (r in rappels.sortedBy { it.prevue }) {
            val dernier = groupes.lastOrNull()
            if (dernier != null && r.prevue - dernier.first().prevue < ECART_DE_GROUPE) {
                dernier += r
            } else {
                groupes += mutableListOf(r)
            }
        }
        return groupes
    }
}

/** « Demain » : le lendemain d'aujourd'hui, à l'heure qui était prévue. */
fun demainMemeHeure(prevue: Long, maintenant: Long, zone: ZoneId): Long {
    val heure = Instant.ofEpochMilli(prevue).atZone(zone).toLocalTime()
    val demain = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().plusDays(1)
    return ZonedDateTime.of(demain, heure, zone).toInstant().toEpochMilli()
}
