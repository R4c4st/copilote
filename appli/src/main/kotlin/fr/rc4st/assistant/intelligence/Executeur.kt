package fr.rc4st.assistant.intelligence

import fr.rc4st.assistant.modeles.Action
import fr.rc4st.assistant.modeles.permisApresLecture
import fr.rc4st.assistant.modeles.Element
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Commande
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.ui.quandLisible
import java.time.ZoneId

/** De quoi revenir en arrière. */
sealed interface Defaire {
    data class Oublier(val id: String) : Defaire
    data class Rouvrir(val id: String) : Defaire
    data class Planifier(val id: String, val avant: Long) : Defaire
    /** Titre ou date qu'on ne peut pas remettre en place : on note à nouveau. */
    data class Renoter(val id: String, val titre: String, val avant: Long?) : Defaire
}

data class Creee(val id: String, val titre: String, val prevue: Long?, val suppositions: Set<Supposition>)

/** Ce qui a VRAIMENT été fait, et ce qu'on peut en dire. */
data class Bilan(
    val message: String,
    val defaire: List<Defaire> = emptyList(),
    /** Renseigné quand la seule chose faite est une création. */
    val seule: Creee? = null,
    /** La chose dont on demande l'heure. */
    val attente: String? = null,
    /** La question posée, s'il y en a une. */
    val question: String? = null,
    /** À confirmer avant d'oublier. */
    val oubli: Element? = null,
    /** Les phrases pour la maison, à faire résoudre par sa grammaire. */
    val maison: List<String> = emptyList(),
    val datee: Boolean = false,
    /** Le message est sa phrase à elle. */
    val sienne: Boolean = false,
)

/** Ce qui se fait tout de suite, ce qui attend un oui, et ce qui va au carnet. */
class Partage(val faire: List<Action>, val retenues: List<Action>, val carnet: List<Action>)

private fun duCarnet(a: Action) = a is Action.Retenir || a is Action.Corriger || a is Action.EffacerNote

/** [lectureLibre] : après un texte que n'importe qui a pu écrire, rien ne s'écrit au carnet ni ne change sans accord. */
fun partager(actions: List<Action>, lectureLibre: Boolean): Partage {
    if (!lectureLibre) return Partage(actions, emptyList(), actions.filter(::duCarnet))
    val (faire, autres) = actions.partition(::permisApresLecture)
    return Partage(faire, autres.filterNot(::duCarnet), emptyList())
}

private fun phrase(s: String) = s.trim().trimEnd('.', ' ', ',', ';', ':').let { "$it." }

/**
 * Exécute des actes déjà validés, par les chemins de toujours. Les confirmations sont composées ici,
 * à partir de ce qui a été écrit, jamais par le modèle.
 */
class Executeur(
    private val cerveau: Cerveau,
    /** Demande à l'Horloge et rend ce qu'on en dit. */
    private val reveil: suspend (Commande, String) -> String,
    /** La date d'une chose change ou disparaît : son rappel aussi. */
    private val retirer: (String) -> Unit,
    /** Les choses nées d'un message gardent leur marque quand on les note à nouveau. */
    private val recues: () -> Set<String>,
    private val marquer: (String) -> Unit,
) {
    private suspend fun renoter(id: String, titre: String, prevue: Long?): String {
        val recue = id in recues()
        cerveau.oublier(id)
        retirer(id)
        return cerveau.noter(titre, prevue).also { if (recue) marquer(it) }
    }

    /** [rate] : quelque chose n'a pas marché en dehors d'ici ; sa phrase ne se dit alors pas. */
    /** [informe] : sa réponse porte une information consultée, elle se dit même si le reste a raté. */
    suspend fun executer(
        actions: List<Action>,
        dit: String,
        maintenant: Long,
        zone: ZoneId,
        informe: Boolean = false,
        rate: () -> Boolean = { false },
    ): Bilan {
        fun quand(ms: Long?, heure: Boolean = true) = ms?.let {
            val q = quandLisible(it, maintenant, zone).replaceFirstChar(Char::lowercaseChar)
            ", " + if (heure) q else q.substringBeforeLast(" à ")
        }.orEmpty()

        val creees = mutableListOf<Creee>()
        val lignes = mutableListOf<String>()
        val notees = mutableListOf<String>()
        val defaire = mutableListOf<Defaire>()
        val maison = mutableListOf<String>()
        val paroles = mutableListOf<String>()
        val siennes = mutableListOf<String>()
        var attente: String? = null
        var oubli: Element? = null
        var supposee = false
        var datee = false

        for (a in actions) {
            when (a) {
                is Action.Creer -> {
                    val id = cerveau.noter(a.titre, a.prevue)
                    val demander = a.type == "rendez_vous" && a.prevue != null && !a.heureDite && attente == null
                    if (demander) attente = id
                    if (a.prevue != null) datee = true
                    val supposition = a.prevue != null && !a.heureDite
                    if (supposition && !demander) supposee = true
                    creees += Creee(id, a.titre, a.prevue, if (supposition) setOf(Supposition.HEURE_SUPPOSEE) else emptySet())
                    notees += phrase(a.titre + quand(a.prevue, !demander))
                    defaire += Defaire.Oublier(id)
                }
                is Action.Modifier -> {
                    val c = a.chose
                    val avant = c.prevue
                    val vers = a.prevue
                    val id = if (a.titre == c.titre && vers != null) {
                        cerveau.planifier(c.id, vers)
                        retirer(c.id)
                        defaire += if (avant != null) Defaire.Planifier(c.id, avant) else Defaire.Renoter(c.id, c.titre, null)
                        c.id
                    } else {
                        renoter(c.id, a.titre, vers).also { defaire += Defaire.Renoter(it, c.titre, avant) }
                    }
                    if (vers != null) datee = true
                    lignes += "C'est changé. " + phrase(a.titre + quand(vers))
                    if (id != c.id && attente == c.id) attente = id
                }
                is Action.Fait -> {
                    cerveau.faire(a.chose.id)
                    retirer(a.chose.id)
                    defaire += Defaire.Rouvrir(a.chose.id)
                    lignes += "C'est fait : " + phrase(a.chose.titre)
                }
                is Action.Reporter -> {
                    val avant = a.chose.prevue
                    cerveau.reporter(a.chose.id, a.vers, null)
                    retirer(a.chose.id)
                    defaire += if (avant != null) {
                        Defaire.Planifier(a.chose.id, avant)
                    } else {
                        Defaire.Renoter(a.chose.id, a.chose.titre, null)
                    }
                    datee = true
                    lignes += "Reporté. " + phrase(a.chose.titre + quand(a.vers))
                }
                // Rien ne s'efface sans un oui.
                is Action.Oublier -> if (oubli == null) oubli = a.chose
                is Action.Minuteur -> lignes += phrase(reveil(Commande.Minuteur(a.secondes, a.libelle), dit))
                is Action.Reveil -> lignes += phrase(reveil(Commande.Reveil(a.quand), dit))
                is Action.Maison -> maison += a.phrase
                is Action.Demander -> paroles += a.question
                is Action.Repondre -> siennes += a.texte
                // La page se propose à l'écran, sans rien écrire.
                is Action.Montrer -> {}
                // Le carnet s'écrit à part, sans rien dire.
                is Action.Retenir, is Action.Corriger, is Action.EffacerNote -> {}
            }
        }
        val agi = actions.any {
            it !is Action.Repondre && it !is Action.Demander && it !is Action.Montrer && it !is Action.Retenir && it !is Action.Corriger &&
                it !is Action.EffacerNote
        }
        // Avec des actes, sa phrase remplace « C'est noté », si tout a réussi.
        val sienne = siennes.joinToString(" ").takeIf { agi && it.isNotBlank() && oubli == null && !rate() }
        var question = if (attente != null) "À quelle heure ?" else null
        if (sienne != null && '?' in sienne) {
            // Une seule question : la sienne. Si ce n'est pas l'heure qu'elle demande, on n'attend pas d'heure.
            if ("heure" !in sienne.lowercase()) attente = null
            question = sienne
        } else if (!agi) {
            paroles.addAll(0, siennes)
        }
        // La question de l'heure est la nôtre : pas deux fois.
        if (question != null && sienne == null) paroles.removeAll { "heure" in it.lowercase() && it.trim().endsWith("?") }
        val notes = if (notees.isEmpty()) emptyList() else listOf("C'est noté.") + notees
        var message = sienne ?: (
            notes + lignes + listOfNotNull(
                "Heure supposée.".takeIf { supposee },
                question,
                oubli?.let { "Tu veux que j'oublie « ${it.titre} » ?" },
            ) + paroles
            ).joinToString(" ")
        // L'information d'abord, même quand sa phrase ne peut pas remplacer la confirmation.
        if (informe && agi && sienne == null) message = (siennes + message).filter { it.isNotBlank() }.joinToString(" ")
        // Rien à dire pour le carnet seul : un mot quand même.
        if (message.isBlank() && maison.isEmpty()) {
            if (actions.any { it is Action.EffacerNote }) message = "C'est oublié."
            else if (actions.any { it is Action.Retenir || it is Action.Corriger }) message = "D'accord."
        }
        val seule = creees.singleOrNull()?.takeIf {
            lignes.isEmpty() && oubli == null && paroles.isEmpty() && maison.isEmpty()
        }
        return Bilan(message, defaire, seule, attente, question, oubli, maison, datee, sienne != null)
    }

    suspend fun defaire(gestes: List<Defaire>) {
        for (g in gestes.asReversed()) {
            when (g) {
                is Defaire.Oublier -> {
                    cerveau.oublier(g.id)
                    retirer(g.id)
                }
                is Defaire.Rouvrir -> cerveau.rouvrir(g.id)
                is Defaire.Planifier -> {
                    cerveau.planifier(g.id, g.avant)
                    retirer(g.id)
                }
                is Defaire.Renoter -> renoter(g.id, g.titre, g.avant)
            }
        }
    }
}
