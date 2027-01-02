package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.executeurs.Entree
import fr.rc4st.assistant.executeurs.Genre
import fr.rc4st.assistant.executeurs.PROCHE
import fr.rc4st.assistant.executeurs.Panne
import fr.rc4st.assistant.executeurs.ServiceAgenda
import fr.rc4st.assistant.executeurs.memeSujet
import java.time.ZoneOffset

/*
 * Le bras du connecteur dans l'agenda : il exécute le plan du moteur, et lui seul écrit. Il ne touche qu'aux
 * événements portant la marque de l'appli ou dont il a gardé la trace.
 */
class BrasAgenda(private val service: ServiceAgenda) {
    private fun Fiche.debutReel() = debut ?: jour.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** L'événement d'une trace, s'il est encore là et qu'il est bien le nôtre. */
    private fun retrouver(tache: String, trace: Trace, marquees: Map<String?, List<Entree>>): Entree? {
        val copies = marquees[tache].orEmpty()
        copies.firstOrNull { it.id == trace.evenement }?.let { return it }
        copies.firstOrNull()?.let { return it }
        // Un agenda synchronisé peut perdre la marque : on exige alors le même titre à la même heure.
        return service.lire(trace.evenement)?.takeIf {
            it.chose == null && it.titre == trace.fiche.titre && it.debut == trace.fiche.debutReel()
        }
    }

    private fun effacer(id: String) {
        try {
            service.effacer(id)
        } catch (p: Panne) {
            if (p.genre != Genre.INTROUVABLE) throw p
        }
    }

    private fun creer(cible: String, tache: String, f: Fiche): String {
        val id = if (f.debut == null) {
            service.creerJournee(cible, f.titre, f.debutReel(), tache)
        } else {
            service.creer(cible, f.titre, f.debut!!, f.fin!!, tache)
        }
        if (f.lieu.isNotEmpty()) service.decrire(id, f.titre, f.lieu)
        return id
    }

    /** Met une entrée existante en accord avec la fiche ; rend son identifiant, neuf si elle a été refaite. */
    private fun mettre(cible: String, tache: String, e: Entree, f: Fiche): String {
        if (e.recurrente) return e.id
        if (f.debut == null || e.journee) {
            if (e.journee && f.debut == null && e.debut == f.debutReel()) {
                service.decrire(e.id, f.titre, f.lieu)
                return e.id
            }
            effacer(e.id)
            return creer(cible, tache, f)
        }
        if (e.debut != f.debut || e.fin != f.fin) service.deplacer(e.id, f.debut!!, f.fin!!)
        service.decrire(e.id, f.titre, f.lieu)
        return e.id
    }

    /** Un événement qu'on n'a pas créé dit déjà la même chose au même moment. */
    private fun dejaLa(f: Fiche, notres: Set<String>): Boolean {
        val debut = f.debut ?: return false
        return service.entre(debut - PROCHE + 1, debut + PROCHE - 1)
            .any { it.chose == null && it.id !in notres && memeSujet(f.titre, it.titre) }
    }

    /**
     * [depuis] : le branchement de l'agenda ; ce qui était déjà passé n'y est pas envoyé. [enregistrer] : appelé
     * après chaque écriture, pour qu'un plantage ne fasse pas créer deux fois. Rend le nombre d'écritures.
     */
    fun synchroniser(org: Organisation, cible: String, depuis: Long, at: Long, tout: Boolean, enregistrer: () -> Unit): Int {
        // Agenda disparu ou en lecture seule : rien n'est conclu de ce qui manque.
        if (service.agendas().none { it.id == cible && it.modifiable }) return 0
        var ecritures = 0
        val marquees = service.marquees().groupBy { it.chose }
        val presents = mutableSetOf<String>()
        for ((tache, trace) in org.etat.traces) {
            val e = retrouver(tache, trace, marquees) ?: continue
            if (e.id != trace.evenement) {
                org.execute(Operation.Deplacer(tache, e.id, trace.fiche))
                enregistrer()
            }
            presents += e.id
            // Les copies en trop du même événement.
            marquees[tache].orEmpty()
                .filter { it.id != e.id && it.titre == e.titre && it.debut == e.debut && !it.recurrente }
                .forEach { effacer(it.id); ecritures++ }
        }
        for (op in org.planAgenda(presents, at, tout)) {
            when (op) {
                is Operation.Creer -> {
                    // Après un plantage : retrouver par la marque avant de créer.
                    val e = marquees[op.tache]?.firstOrNull()
                    val id = when {
                        e != null -> mettre(cible, op.tache, e, op.fiche)
                        op.fiche.debutReel() < depuis - depuis % 60_000 -> continue
                        dejaLa(op.fiche, org.etat.traces.values.map { it.evenement }.toSet()) -> continue
                        else -> creer(cible, op.tache, op.fiche)
                    }
                    org.execute(op, id)
                }
                is Operation.Deplacer -> {
                    val e = service.lire(op.evenement) ?: continue
                    val id = mettre(cible, op.tache, e, op.fiche)
                    org.execute(op.copy(evenement = id))
                }
                is Operation.Supprimer -> {
                    // Un étranger qui se répète partirait avec toute sa série : jamais.
                    if (op.tache != null || service.lire(op.evenement)?.recurrente == false) effacer(op.evenement)
                    org.execute(op)
                }
                is Operation.Oublier -> org.execute(op)
            }
            ecritures++
            enregistrer()
        }
        // Une entrée à nous restée sans trace, pour une tâche qui n'a plus rien à faire là.
        for ((tache, copies) in marquees) {
            val t = org.etat.taches[tache] ?: continue
            if (tache in org.etat.traces || !(t.faite || !vaDansLAgenda(t, tout))) continue
            copies.filter { !it.recurrente && service.lire(it.id) != null }.forEach { effacer(it.id); ecritures++ }
        }
        return ecritures
    }

    /** Retire tout ce qu'on a créé. Les tâches ne changent pas. */
    fun retirerTout(org: Organisation, enregistrer: () -> Unit) {
        val marquees = service.marquees().groupBy { it.chose }
        val nos = org.etat.traces.mapNotNull { (tache, trace) -> retrouver(tache, trace, marquees) } +
            marquees.filterKeys { it in org.etat.taches }.values.flatten()
        nos.filter { !it.recurrente }.map { it.id }.toSet().forEach(::effacer)
        org.etat.traces.keys.toList().forEach { org.execute(Operation.Oublier(it)) }
        enregistrer()
    }
}
