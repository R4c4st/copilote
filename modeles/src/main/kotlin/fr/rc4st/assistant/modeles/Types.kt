package fr.rc4st.assistant.modeles

import java.time.ZoneId

enum class Role { RAPIDE, PROFOND, DICTEE, PAROLE, RELECTURE }

/** Du moins au plus sensible : l'ordre sert aux comparaisons. */
enum class Sensibilite { NORMAL, PRIVE, SANTE }

data class Demande(
    val texte: String,
    val systeme: String = "",
    val sensibilite: Sensibilite = Sensibilite.NORMAL,
    val maxJetonsSortie: Int = 1000,
    /** Les tours d'avant : ce qui a été dit, ce qui a été répondu. */
    val echanges: List<Echange> = emptyList(),
    /** Schéma JSON que la réponse doit suivre ; vide : texte libre. */
    val schema: String = "",
    /** Temps restant pour cet appel, s'il est plus court que celui du rôle. */
    val delaiMs: Long? = null,
    /** Ce que le modèle peut consulter, toujours dans le même ordre. */
    val outils: List<Outil> = emptyList(),
    /** Les allers-retours déjà faits pour cette phrase. */
    val tours: List<AllerRetour> = emptyList(),
    /** Plus de consultation : il doit répondre maintenant. */
    val sansAppel: Boolean = false,
    /** Son carnet, envoyé en entier à la suite de la consigne. */
    val memoire: String = "",
)

data class Echange(val dit: String, val reponse: String)

/** [jetonsEntree] ne compte ni les jetons lus en cache ni ceux qui y sont écrits. */
data class Reponse(
    val texte: String,
    val jetonsEntree: Long,
    val jetonsCache: Long,
    val jetonsSortie: Long,
    val jetonsEcrits: Long = 0,
    /** Des consultations demandées : le texte n'est pas encore la réponse. */
    val appels: List<Appel> = emptyList(),
    val suite: Any? = null,
    /** Recherches sur internet facturées. */
    val recherches: Long = 0,
    /** Les pages que la recherche a lues ou trouvées. */
    val pages: List<Page> = emptyList(),
    /** Coupée en route : ses jetons ne sont pas connus. */
    val partielle: Boolean = false,
)

/** Ni message ni cause : rien d'un prestataire (clé, contenu) ne peut remonter par une erreur. */
sealed class ErreurFournisseur : Exception() {
    class Delai : ErreurFournisseur()
    class Quota : ErreurFournisseur()
    class Refus : ErreurFournisseur()
    class Panne : ErreurFournisseur()
    class CleInvalide : ErreurFournisseur()
    /** La recherche sur internet n'est pas ouverte pour ce compte. */
    class RechercheFermee : ErreurFournisseur()
    /** Rien n'est parti : pas de réseau. */
    class Injoignable : ErreurFournisseur()
}

interface Fournisseur {
    val id: String
    val modele: String

    /** Bloquant. Doit respecter [delaiMs] et `d.maxJetonsSortie`, et laisser passer les exceptions de [surMorceau]. */
    fun demander(d: Demande, delaiMs: Long, surMorceau: ((String) -> Unit)?, annulation: Annulation): Reponse

    /** Ouvre la connexion d'avance, sans rien demander qui coûte. */
    fun prechauffer() {}

    /** Vérifie la clé sans rien dépenser. Lève [ErreurFournisseur]. */
    fun essayer() {}

    /** Cherche sur internet. La question seule part : ni contexte ni échanges. */
    fun chercher(question: String, jour: String, delaiMs: Long, annulation: Annulation): Reponse = throw ErreurFournisseur.Panne()

    /** La même, en allant plus loin : plus de sites, plus de temps. */
    fun approfondir(question: String, jour: String, delaiMs: Long, annulation: Annulation): Reponse =
        chercher(question, jour, delaiMs, annulation)
}

/** À utiliser par les vrais adaptateurs pour que la clé ne s'affiche jamais. */
class Cle(private val valeur: String) {
    fun reveler() = valeur
    override fun toString() = "Cle(***)"
}

/** Micro-unités de monnaie par million de jetons. [ecriture] : mise en cache. */
data class Tarif(
    val entree: Long,
    val cache: Long,
    val sortie: Long,
    val ecriture: Long = entree,
    /** Pour une recherche sur internet. */
    val recherche: Long = 0,
)

/** Ce que l'utilisateur accorde à un fournisseur. [editeur] : la société derrière le modèle. */
data class Accord(val editeur: String, val sensibiliteMax: Sensibilite, val tarif: Tarif)

data class ConfigRole(val fournisseurs: List<String>, val delaiMs: Long, val plafondMensuel: Long)

/** Où les dépenses et le coupe-circuit survivent au redémarrage. */
interface Registre {
    fun lire(cle: String): String?
    fun ecrire(cle: String, valeur: String)
}

/** Liste blanche : il faut figurer dans la liste du rôle ET avoir un accord. Montants en micro-unités. */
data class Configuration(
    val roles: Map<Role, ConfigRole>,
    val accords: Map<String, Accord>,
    val plafondGlobal: Long,
    val reserveRapide: Long,
    val fuseau: ZoneId,
)

class Annulation {
    @Volatile var annulee = false
        private set
    private var couper: (() -> Unit)? = null

    fun annuler() {
        val c = synchronized(this) { annulee = true; couper.also { couper = null } }
        c?.invoke()
    }

    /** [acte] coupe l'appel en cours ; exécuté tout de suite si l'annulation est déjà là. */
    fun surAnnulation(acte: (() -> Unit)?) {
        val maintenant = synchronized(this) { if (annulee) true else false.also { couper = acte } }
        if (maintenant) acte?.invoke()
    }
}

enum class Etat { COMPLETE, INTERROMPUE, ANNULEE }

enum class Motif { AUCUN_AUTORISE, SENSIBILITE, PLAFOND, NOM_INCONNU, REFUS_DU_MODELE, INDISPONIBLE, ANNULE }

sealed interface Resultat

/** Du texte à examiner, jamais un ordre : rien ici n'écrit en mémoire ni n'agit. */
data class Proposition(
    val texte: String,
    val auteur: String,
    val etat: Etat,
    val appels: List<Appel> = emptyList(),
    val suite: Any? = null,
    val pages: List<Page> = emptyList(),
) : Resultat

/** [issue] : ce qu'a donné le dernier appel parti, s'il y en a eu un. */
data class Echec(val motif: Motif, val issue: Issue? = null) : Resultat

sealed interface Relecture {
    data class Remarques(val texte: String, val relecteur: String) : Relecture
    data class NonRelue(val motif: Motif) : Relecture {
        val mention = "non relue"
    }
}

enum class Issue { REUSSIE, DELAI, QUOTA, REFUS, PANNE, CLE_INVALIDE, ANNULEE, INJOIGNABLE, RECHERCHE_FERMEE }

/** Un appel, sans contenu ni clé. [repliDe] : le fournisseur écarté juste avant. */
data class Trace(
    val role: Role,
    val fournisseur: String,
    val dureeMs: Long,
    val cout: Long,
    val issue: Issue,
    val repliDe: String?,
)

sealed interface Signal {
    data class CleRefusee(val fournisseur: String) : Signal
    data class BudgetA80(val mois: String) : Signal
}
