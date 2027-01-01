package fr.rc4st.assistant.cerveau

import java.text.Normalizer

data class Entite(
    val id: String,
    val nom: String,
    val alias: Set<String> = emptySet(),
    val spheres: Set<String> = emptySet(),
    val canaux: Set<String> = emptySet(),
)

data class Contexte(val canal: String? = null, val sphere: String? = null, val entitesActives: Set<String> = emptySet())

/** L'utilisateur a indiqué que [mention], dans ce contexte, désignait [entite]. */
data class Correction(val mention: String, val entite: String, val canal: String?, val sphere: String?)

sealed interface Resolution {
    data class Certaine(val entite: Entite, val raisons: List<String>) : Resolution
    data class Probable(val entite: Entite, val autres: List<Entite>, val raisons: List<String>) : Resolution
    data class Conflit(val candidats: List<Entite>) : Resolution
    data object Inconnue : Resolution
}

/** Une sphère « mixte » compte à la fois pour le pro et pour le perso. */
private fun Entite.dansSphere(sphere: String) =
    sphere in spheres || ("mixte" in spheres && (sphere == "pro" || sphere == "perso"))

internal fun normaliser(texte: String): String =
    Normalizer.normalize(texte, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[\\s\\-]+"), " ")
        .trim()

fun resoudre(
    mention: String,
    contexte: Contexte,
    entites: Collection<Entite>,
    corrections: List<Correction>,
): Resolution {
    val cherche = normaliser(mention)
    if (cherche.isEmpty()) return Resolution.Inconnue
    fun noms(e: Entite) = (e.alias + e.nom).map(::normaliser)

    val exacts = entites.filter { cherche in noms(it) }
    val mots = cherche.split(" ")
    val proches = exacts.ifEmpty { entites.filter { e -> noms(e).any { it.split(" ").containsAll(mots) } } }

    // La dernière correction faite dans le même contexte prime, sinon la dernière tout court.
    val passees = corrections.filter { normaliser(it.mention) == cherche }
    val correction = passees.lastOrNull { it.canal == contexte.canal && it.sphere == contexte.sphere }
        ?: passees.lastOrNull()
    val corrigee = entites.firstOrNull { it.id == correction?.entite }
    val candidats = (proches + listOfNotNull(corrigee)).distinct()

    if (candidats.isEmpty()) return Resolution.Inconnue
    val seul = candidats.singleOrNull()
    if (seul != null) {
        return when {
            seul in exacts -> Resolution.Certaine(seul, listOf("nom exact"))
            seul == corrigee -> Resolution.Probable(seul, emptyList(), listOf("correction passée"))
            else -> Resolution.Probable(seul, emptyList(), listOf("correspondance partielle"))
        }
    }

    fun raisons(e: Entite) = buildList {
        if (contexte.canal != null && contexte.canal in e.canaux) add("canal")
        if (contexte.sphere != null && e.dansSphere(contexte.sphere)) add("sphère")
        if (e.id in contexte.entitesActives) add("contexte actif")
        if (e == corrigee) add("correction passée")
    }

    // Une correction pèse double dans le classement, mais ne compte que pour une raison.
    fun score(e: Entite) = raisons(e).size + if (e == corrigee) 1 else 0

    val classes = candidats.sortedByDescending(::score)
    val premier = classes[0]
    val ecart = score(premier) - score(classes[1])
    val motifs = raisons(premier)
    return when {
        ecart == 0 -> Resolution.Conflit(classes)
        ecart >= 2 && motifs.size >= 2 && premier in exacts -> Resolution.Certaine(premier, motifs)
        else -> Resolution.Probable(premier, classes.drop(1), motifs)
    }
}
