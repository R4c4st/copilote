package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Ce qu'on veut voir dans l'agenda pour une tâche. Jamais de rappel côté agenda. */
data class Fiche(
    val titre: String,
    val jour: LocalDate,
    /** Nul : journée entière. */
    val debut: Long?,
    val fin: Long?,
    val lieu: String = "",
    val note: String = "",
)

/** Ce qu'on a créé : la seule preuve qu'un événement est à nous. */
data class Trace(val evenement: String, val fiche: Fiche)

sealed interface Operation {
    /** L'appli crée puis garde une [Trace] avec l'identifiant reçu. */
    data class Creer(val tache: String, val fiche: Fiche) : Operation
    data class Deplacer(val tache: String, val evenement: String, val fiche: Fiche) : Operation
    /** [tache] nul : un événement étranger, supprimé à sa demande confirmée. */
    data class Supprimer(val evenement: String, val tache: String?) : Operation
    /** L'événement n'est déjà plus là : seulement oublier la trace. */
    data class Oublier(val tache: String) : Operation
}

/** Un effacement confirmé d'un événement qui n'est pas à nous, annulable jusqu'à [pasAvant]. */
data class Effacement(val evenement: String, val pasAvant: Long)

fun vaDansLAgenda(t: Tache, tout: Boolean = true) = t.jour != null && (t.reservation == null || t.forceAgenda) &&
    (t.categorie == Categorie.RDV || t.forceAgenda || (tout && t.heure != null))

fun fiche(t: Tache, zone: ZoneId): Fiche {
    val jour = t.jour!!
    val debut = t.heure?.let { instant(jour, it, zone) }
    val minutes = when {
        t.categorie != Categorie.RDV -> 30L
        t.fin != null && t.heure != null && t.fin > t.heure -> java.time.Duration.between(t.heure, t.fin).toMinutes()
        else -> 60L
    }
    return Fiche(
        ((if (t.chantier.isEmpty()) "" else "[${t.chantier}] ") + t.titre).take(900), jour, debut,
        debut?.plus(minutes * 60_000), if (t.categorie == Categorie.RDV) t.lieu else "", t.note,
    )
}

/**
 * La différence entre les tâches et ce qu'on a posé. [presents] : les événements de nos traces encore là.
 * Ne vise que ce qu'on a créé. Une entrée retirée à la main ne revient que si la tâche change.
 */
fun planAgenda(
    taches: Map<String, Tache>, traces: Map<String, Trace>, presents: Set<String>, effacements: List<Effacement>,
    at: Long, zone: ZoneId, tout: Boolean = true,
): List<Operation> {
    val ops = mutableListOf<Operation>()
    for ((id, trace) in traces) {
        val t = taches[id]
        if (t == null || t.faite || !vaDansLAgenda(t, tout)) {
            ops += if (trace.evenement in presents) Operation.Supprimer(trace.evenement, id) else Operation.Oublier(id)
        }
    }
    for ((id, t) in taches) {
        if (t.faite || !vaDansLAgenda(t, tout)) continue
        val voulue = fiche(t, zone)
        val trace = traces[id]
        ops += when {
            trace == null -> Operation.Creer(id, voulue)
            trace.fiche == voulue -> continue
            trace.evenement in presents -> Operation.Deplacer(id, trace.evenement, voulue)
            else -> Operation.Creer(id, voulue)
        }
    }
    return ops + effacements.filter { at >= it.pasAvant }.map { Operation.Supprimer(it.evenement, null) }
}
