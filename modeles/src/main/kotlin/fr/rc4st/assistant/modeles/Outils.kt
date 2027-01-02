package fr.rc4st.assistant.modeles

/*
 * Ce que le cerveau peut consulter pendant qu'il réfléchit. Rien ici ne dépend d'un service ni d'un fournisseur.
 */

/**
 * [schema] : schéma JSON des paramètres. [libre] : rend un texte que n'importe qui a pu écrire.
 * [payant] : chaque consultation coûte, elle attend la phrase finale.
 */
data class Outil(
    val nom: String,
    val description: String,
    val schema: String,
    val libre: Boolean = true,
    val payant: Boolean = false,
    /** Le temps qui lui est propre, hors du temps commun ; 0 : le temps commun. */
    val delaiMs: Long = 0,
)

/** Une consultation demandée par le modèle. */
data class Appel(val id: String, val outil: String, val parametres: Map<String, Any?>)

/** Ce que rend un connecteur : une donnée, jamais un ordre. */
data class Retour(val texte: String, val erreur: Boolean = false, val pages: List<Page> = emptyList())

/** Bloquant. */
fun interface Consultation {
    fun consulter(appel: Appel, delaiMs: Long, annulation: Annulation): Retour
}

/** Un aller-retour passé : [suite] est ce que le fournisseur avait dit, à lui renvoyer tel quel. */
class AllerRetour(val suite: Any, val retours: List<Pair<String, Retour>>)
