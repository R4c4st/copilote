package fr.rc4st.assistant.modeles

/*
 * La suite d'une recherche restée inachevée : une seule à la fois, en arrière-plan, et elle se conclut toujours.
 * Ici aussi ce qui l'empêche de promettre quand rien ne tourne.
 */

const val DELAI_SUITE = 90_000L
const val ANNONCE = "Ça prend plus longtemps, je continue et je te réponds ici."
const val DEJA_EN_RECHERCHE = "Je cherche déjà autre chose : redemande-moi après."
const val SUITE_ARRETEE = "Le téléphone m'a arrêtée avant la fin : je n'ai pas trouvé. Redemande-moi."

/** Ce qui promet une suite. */
private val PROMESSE = Regex(
    "\\bje (?:te |vous )?(?:reviens|reviendrai|recontacte|recontacterai)\\b" +
        "|\\bje (?:te |vous )?(?:tiens|tiendrai) (?:au courant|informée?\\b)" +
        "|\\bje (?:te |vous )?(?:redis|redirai|dis|dirai|donne|donnerai) (?:ça |cela )?(?:plus tard|dès que|tout à l'heure|dans un)" +
        "|\\bje (?:vais )?(?:continuer?|poursuis|poursuivre)(?: à| de)? (?:chercher|regarder|vérifier|mes recherches|la recherche)" +
        "|\\bje continue et\\b" +
        "|\\bje (?:cherche|regarde|vérifie) (?:encore|toujours)\\b" +
        "|\\blaisse[- ]moi (?:un instant|un moment|un peu|quelques|encore)",
    RegexOption.IGNORE_CASE,
)

fun promet(texte: String) = texte.split(Regex("(?<=[.!?…])\\s+"))
    // Proposer de continuer n'est pas le promettre.
    .any { !it.trimEnd().endsWith("?") && PROMESSE.containsMatchIn(it.replace('’', '\'')) }

/** Le texte sans ses promesses : les propositions qui en portent une s'en vont. */
fun sansPromesse(texte: String): String {
    if (!promet(texte)) return texte
    return texte.split(Regex("(?<=[.!?…])\\s+")).mapNotNull { phrase ->
        if (!promet(phrase)) return@mapNotNull phrase
        val gardees = phrase.trimEnd('.', '!', '…', ' ').split(Regex("\\s*(?:[,;:]| mais | et (?=je |j'))\\s*"))
            .filter { it.isNotBlank() && !promet(it) }
        if (gardees.isEmpty()) null else gardees.joinToString(", ").replaceFirstChar { it.uppercase() } + "."
    }.joinToString(" ")
}

/** [reponse] nulle : la recherche tourne, ou attend de partir. */
data class SuiteEnCours(val question: String, val page: Page? = null, val reponse: String? = null)

/** Gardée sur le disque : l'application peut mourir entre la question et la réponse. */
interface MemoDeSuite {
    fun lire(): SuiteEnCours?

    fun ecrire(suite: SuiteEnCours?)
}

/** [chercher] : bloquant ; nul si la recherche n'a pas pu partir. */
class Suite(private val memo: MemoDeSuite, private val chercher: (String, Long, Annulation) -> Resultat?) {
    private var annulation: Annulation? = null

    @Synchronized
    fun enAttente() = memo.lire()?.let { it.reponse == null } == true

    /** Faux : une autre est déjà en route. */
    @Synchronized
    fun demander(question: String, page: Page? = null): Boolean {
        if (enAttente()) return false
        memo.ecrire(SuiteEnCours(question, page))
        return true
    }

    /** Rend ce qu'il y a à dire ; nul si rien à faire, déjà en route, ou annulée entre-temps. */
    fun executer(): SuiteEnCours? {
        val (suite, mienne) = synchronized(this) {
            val s = memo.lire()?.takeIf { it.reponse == null }
            if (s == null || annulation != null) return null
            s to Annulation().also { annulation = it }
        }
        val r = try {
            chercher(suite.question, DELAI_SUITE, mienne)
        } catch (e: Exception) {
            null
        }
        synchronized(this) {
            // Annulée ou arrêtée pendant l'appel : sa réponse ne compte plus.
            if (annulation !== mienne) return null
            annulation = null
            val fini = suite.copy(reponse = dire(r), page = (r as? Proposition)?.pages?.firstOrNull() ?: suite.page)
            memo.ecrire(fini)
            return fini
        }
    }

    private fun dire(r: Resultat?): String = when {
        // Un début de page brute peut être d'un autre jour : il ne se donne pas.
        r is Proposition && r.texte.startsWith("Recherche inachevée") -> "Je n'ai pas trouvé : la recherche n'est pas allée au bout."
        r is Proposition -> sansPromesse(r.texte).ifBlank { "Je n'ai pas trouvé." }
        r is Echec && r.motif == Motif.PLAFOND -> "Je n'ai pas pu finir : le plafond du mois est atteint."
        r is Echec && r.issue == Issue.DELAI -> "Je n'ai pas trouvé en une minute et demie."
        r is Echec && r.issue == Issue.INJOIGNABLE -> "Je n'ai pas trouvé : le réseau a coupé."
        else -> "Je n'ai pas trouvé : la recherche a échoué."
    }

    private fun couper() {
        annulation?.annuler()
        annulation = null
    }

    @Synchronized
    fun annuler() {
        couper()
        memo.ecrire(null)
    }

    /** Arrêtée par le système : elle le dira. */
    @Synchronized
    fun interrompre(): SuiteEnCours? {
        val s = memo.lire()?.takeIf { it.reponse == null } ?: return null
        couper()
        return s.copy(reponse = SUITE_ARRETEE).also(memo::ecrire)
    }

    @Synchronized
    fun aDire(): SuiteEnCours? = memo.lire()?.takeIf { it.reponse != null }

    @Synchronized
    fun dite() {
        if (aDire() != null) memo.ecrire(null)
    }
}
