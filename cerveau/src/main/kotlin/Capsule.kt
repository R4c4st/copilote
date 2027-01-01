package fr.rc4st.assistant.cerveau

/** Ce que l'on peut proposer face à une raison de report donnée par l'utilisateur. */
enum class Piste { DECOUPER, AUTRE_CRENEAU, RELANCER, ABANDONNER }

data class Hypothese(
    val cle: String,
    val enonce: String,
    val confiance: Double,
    val preuves: Set<String>,
    val survenueDerniere: Long,
    val demiVieJours: Double,
    val question: String? = null,
    val pistes: Set<Piste> = emptySet(),
)

enum class EtatCapsule { ACTIVE, DORMANTE, ARCHIVEE }

/**
 * Regard permanent du cœur sur la personne : il lit tous les événements, quel que soit leur domaine.
 * Il ne s'archive pas ; l'utilisateur peut seulement le couper puis le reprendre.
 */
interface Sens {
    val id: String
    fun faits(evts: List<Evenement>): List<Fait>
    fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese>
}

/**
 * Un domaine de vie, remplaçable. Lecture seule : il remonte des faits, avec leur confiance, et au plus ses
 * propres hypothèses. Il n'écrit rien, ne pose aucune règle, ne fait rien agir, et ses clés ne peuvent pas
 * commencer par l'identifiant d'un sens.
 */
interface Capsule {
    val id: String
    val nom: String

    /** Son vocabulaire de natures de choses. */
    val natures: Set<String>
    fun faits(evts: List<Evenement>): List<Fait> = emptyList()
    fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese> = emptyList()
}
