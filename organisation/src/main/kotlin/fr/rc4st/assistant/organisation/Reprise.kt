package fr.rc4st.assistant.organisation

import java.time.ZoneId

/*
 * Le passage unique des choses qu'Alma avait déjà notées. Les originaux restent dans son journal : ici on n'en
 * fait qu'une copie, sous le même identifiant, pour que les événements d'agenda déjà créés restent reconnus.
 */

data class Ancienne(
    val id: String, val titre: String, val prevue: Long?, val notee: Long, val faiteLe: Long? = null,
    val reports: Int = 0, val recue: Boolean = false,
)

/** Un événement déjà créé par Alma pour une chose. [disparu] : retiré à la main, il ne revient pas. */
data class AncienneTrace(val chose: String, val evenement: String, val disparu: Boolean = false)

fun reprendre(etat: Etat, choses: List<Ancienne>, traces: List<AncienneTrace>, zone: ZoneId): Etat {
    val taches = choses.filter { it.id !in etat.taches }.associate { c ->
        c.id to Tache(
            id = c.id, titre = c.titre,
            categorie = if (Regex("^(r?appeler|telephoner)\\b").containsMatchIn(plat(c.titre))) Categorie.APPEL else Categorie.TACHE,
            cree = c.notee, jour = c.prevue?.jour(zone), heure = c.prevue?.heure(zone)?.withSecond(0)?.withNano(0),
            faiteLe = c.faiteLe, reports = c.reports, recue = c.recue,
        )
    }
    val toutes = etat.taches + taches
    // La fiche est celle qu'on poserait aujourd'hui : rien à réécrire tant que la tâche ne change pas.
    val reprises = traces.filter { it.evenement.isNotEmpty() && it.chose !in etat.traces }.mapNotNull { t ->
        val tache = toutes[t.chose]?.takeIf { it.jour != null } ?: return@mapNotNull null
        t.chose to Trace(t.evenement, fiche(tache, zone))
    }
    return etat.copy(taches = toutes, traces = etat.traces + reprises)
}
