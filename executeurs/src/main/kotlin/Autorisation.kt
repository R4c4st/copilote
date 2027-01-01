package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.Brouillon
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.Effet
import fr.rc4st.assistant.cerveau.Intention
import fr.rc4st.assistant.cerveau.Niveau
import fr.rc4st.assistant.cerveau.Origine
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.Source
import fr.rc4st.assistant.cerveau.UTILISATEUR
import fr.rc4st.assistant.cerveau.Verdict
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

const val FAITE = "action.faite"
const val ECHOUEE = "action.echouee"
const val INCERTAINE = "action.incertaine"
private const val AUTORISEE = "action.autorisee"
const val VALIDITE_ORDRE = 2 * 60_000L
private const val FRAICHEUR_DEMANDE = 5 * 60_000L

/** Ce qu'on peut faire. Les risques sont fixés ici : l'appelant ne les déclare pas. */
sealed class Action(val type: String, val reversible: Boolean) {
    data object ProjeterAgenda : Action("agenda.projeter", true)
    data class PoserReveil(val heure: Int, val minute: Int, val libelle: String) : Action("reveil.poser", false)
    data class LancerMinuteur(val secondes: Int, val libelle: String) : Action("minuteur.lancer", false)
    data class Eclairer(val cibles: List<String>, val allumer: Boolean, val intensite: Int? = null) :
        Action("maison.commander", true)
    data class LancerScene(val scene: String) : Action("maison.scene", false)
    /** N'éteint que des lumières ; [baisser] : et baisse le chauffage. */
    data class JePars(val baisser: Boolean) : Action("maison.partir", true)
    data class ReglerChauffage(val cibles: List<String>, val temperature: Double, val minutes: Int?) :
        Action("chauffage.regler", true)
    data class ChauffageAuto(val cibles: List<String>) : Action("chauffage.auto", true)
    /** La fin d'une durée demandée : seulement si la consigne est encore la nôtre. */
    data class FinDeDuree(val cibles: List<String>, val consigne: Double, val avant: String) : Action("chauffage.retour", true)
    data class AnnulerChauffage(val avant: String) : Action("chauffage.annuler", true)
}

/**
 * Interrupteur général. Il n'a pas d'état à lui : [ouvert] lit le réglage de l'utilisateur, gardé sur disque,
 * donc rien ne reste « à blanc » après un redémarrage.
 */
class Interrupteur(private val ouvert: (cible: String) -> Boolean) {
    fun laisse(cible: String) = ouvert(cible)
}

private fun evenements(coeur: Coeur, at: Long) = coeur.extraire(setOf(Sensibilite.PRIVE, Sensibilite.SANTE), at)

private fun texteDemande(coeur: Coeur, id: String, at: Long) = evenements(coeur, at)
    .firstOrNull { it.id == id && it.type == "soi.demander" && it.source.connecteur == UTILISATEUR }?.contenu?.get("texte")

sealed interface Reponse {
    class Accordee(val ordre: Ordre) : Reponse
    data class Refusee(val raisons: List<String>) : Reponse
}

/** Un droit d'agir : à usage unique, périssable, et que seul [Autorisation] sait fabriquer. */
class Ordre private constructor(
    val action: Action,
    /** Identifiant de la demande ou de la règle. */
    val origine: String,
    private val expire: Long,
) {
    private val pris = AtomicBoolean()

    internal fun prendre(at: Long) = at <= expire && pris.compareAndSet(false, true)

    class Autorisation(private val coeur: Coeur, private val zone: ZoneId) {
        private fun verdict(action: Action, origine: Origine, at: Long): Verdict {
            val heure = Instant.ofEpochMilli(at).atZone(zone)
            val intention = Intention(
                action.type, action.type, origine, externe = false, sensible = false, reversible = action.reversible,
            )
            return coeur.decider(intention, at, heure.hour * 60 + heure.minute)
        }

        fun demander(action: Action, origine: Origine, at: Long): Reponse {
            val cle = when (origine) {
                is Origine.Demande -> origine.evenement
                is Origine.ParRegle -> origine.cleRegle
                is Origine.ParInference -> origine.cleInference
            }
            if (origine is Origine.Demande) {
                val d = evenements(coeur, at).firstOrNull { it.id == cle && it.type == "soi.demander" }
                    ?: return Reponse.Refusee(listOf("demande introuvable"))
                if (at - d.survenu > FRAICHEUR_DEMANDE) return Reponse.Refusee(listOf("demande trop ancienne"))
            }
            val v = verdict(action, origine, at)
            if (v.niveau != Niveau.FAIRE) return Reponse.Refusee(v.raisons)
            if (origine is Origine.ParRegle && coeur.etat(at).regles[cle]?.effet != Effet.Autoriser(action.type)) {
                return Reponse.Refusee(listOf("ce n'est pas la règle qui autorise"))
            }
            // Une demande ne vaut qu'une fois pour la même action, même après redémarrage.
            if (origine is Origine.Demande) {
                val deja = evenements(coeur, at).any {
                    it.type == AUTORISEE && it.contenu?.get("origine") == cle && it.contenu?.get("signature") == "$action"
                }
                if (deja) return Reponse.Refusee(listOf("déjà autorisé pour cette demande"))
                noter(coeur, AUTORISEE, at, "origine" to cle, "signature" to "$action", "action" to action.type)
            }
            return Reponse.Accordee(Ordre(action, cle, at + VALIDITE_ORDRE))
        }
    }
}

enum class Issue { FAITE, INCERTAINE, ECHOUEE, REFUSEE }

data class Resultat(val issue: Issue, val message: String, val evenement: String? = null)

internal val REFUS_ORDRE = Resultat(Issue.REFUSEE, "Ordre périmé, déjà utilisé, ou prévu pour autre chose.")

private fun noter(coeur: Coeur, type: String, at: Long, vararg contenu: Pair<String, String?>) = coeur.recevoir(
    Brouillon(at, at, Source("executeur"), type, contenu.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()),
)

/** Écrit le compte rendu dans le journal. Avec « chose », il s'oublie avec elle. */
internal fun rendre(
    coeur: Coeur, ordre: Ordre, issue: Issue, at: Long, cible: String, message: String,
    vararg extra: Pair<String, String?>,
): Resultat {
    val type = when (issue) {
        Issue.FAITE -> FAITE
        Issue.INCERTAINE -> INCERTAINE
        else -> ECHOUEE
    }
    val e = noter(coeur, type, at, "action" to ordre.action.type, "cible" to cible, "origine" to ordre.origine, "detail" to message, *extra)
    return Resultat(issue, message, e.id)
}

/** Ce qui a été fait, et la réponse à « Pourquoi ? », pour un compte rendu d'action ; nul sinon. */
fun pourquoiAction(coeur: Coeur, compteRendu: String, at: Long): Pair<String, String>? {
    val c = evenements(coeur, at).firstOrNull { it.id == compteRendu && it.type.startsWith("action.") }?.contenu ?: return null
    val origine = c["origine"] ?: return null
    val detail = c["detail"] ?: return null
    texteDemande(coeur, origine, at)?.let { return detail to "Tu me l'as demandé : « $it »." }
    return coeur.pourquoi(origine, at)?.let { detail to "Ta règle : « ${it.enonce} »." }
}
