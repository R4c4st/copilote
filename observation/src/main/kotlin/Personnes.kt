package fr.rc4st.assistant.observation

/** Forme +33… pour un numéro français ; null si ce n'est pas un numéro. */
fun normaliserNumero(brut: String): String? {
    val n = brut.trim().replace("(0)", "").replace(Regex("[\\s.()\\-]"), "")
    if (!Regex("\\+?\\d{3,15}").matches(n)) return null
    return when {
        n.startsWith("0033") -> "+33" + n.drop(4).removePrefix("0")
        n.startsWith("00") -> "+" + n.drop(2)
        n.length == 10 && n.startsWith("0") -> "+33" + n.drop(1)
        else -> n
    }
}

/** Le nom à montrer, sans invisibles ni compteur « (2 messages) ». */
fun nomPropre(brut: String): String =
    nettoyer(brut, 60).replace(Regex("\\s*\\(\\d+ (nouveaux )?messages?\\)$"), "")

/** La clé d'une personne : son numéro, sinon son nom. La même d'une appli à l'autre. */
fun clePersonne(nom: String): String = normaliserNumero(nom) ?: simplifier(nomPropre(nom)).trim()
