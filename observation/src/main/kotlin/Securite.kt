package fr.rc4st.assistant.observation

import java.security.MessageDigest
import java.text.Normalizer

// Tout texte reçu vient de l’extérieur : c’est une donnée, jamais un ordre.

const val EXTRAIT_MAX = 280
private const val ENTREE_MAX = 4000

/** Sans caractères de contrôle, invisibles, bidirectionnels ni demi-paires ; borné. */
fun nettoyer(texte: String, max: Int = ENTREE_MAX): String {
    val s = StringBuilder()
    Normalizer.normalize(texte.take(ENTREE_MAX), Normalizer.Form.NFKC).codePoints().forEach { c ->
        when (Character.getType(c).toByte()) {
            Character.FORMAT, Character.SURROGATE -> {}
            Character.CONTROL, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> s.append(' ')
            else -> s.appendCodePoint(c)
        }
    }
    return couper(s.toString().replace(Regex("\\s+"), " ").trim(), max)
}

fun couper(s: String, max: Int): String =
    if (s.length <= max) s else s.substring(0, if (Character.isHighSurrogate(s[max - 1])) max - 1 else max)

internal fun simplifier(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"), "").lowercase().replace('’', '\'')

private fun rx(motif: String) = Regex(motif, RegexOption.IGNORE_CASE)

private val LIEN = rx("""(?:https?://|www\.)\S+|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|fr|net|org|info|top|xyz|shop|ly|me|io|link|click|eu|co|cc|online|site|vip|icu|live|app|cfd|buzz)\b(?:/\S*)?""")
private val IBAN = rx("""\b[a-z]{2}\d{2}(?:[ -]?[a-z0-9]{4}){2,7}(?:[ -]?[a-z0-9]{1,3})?\b""")
private val CARTE = Regex("""\b\d(?:[ -]?\d){12,18}\b""")
private val MOT_DE_PASSE = rx(
    """\b(mot de passe|mdp|password|code secret|code pin|pin)((?: provisoire| temporaire)?)(\s*(?:est|:|=)\s*|\s+(?=\S*\d))(\S+)""",
)
private val CONTEXTE_CODE = Regex("""code|\botp\b|verification|confirmation|validation|connexion|securite|authentification""")
private val CODE = Regex("""\b(?:[A-Z]-)?(?:\d{3}[ -]\d{3}|\d{4,8}|(?=[A-Z]*\d)(?=\d*[A-Z])[A-Z0-9]{5,8})\b""")

private fun luhn(chiffres: String) = chiffres.reversed().withIndex().sumOf { (i, c) ->
    val v = c.digitToInt() * (1 + i % 2)
    if (v > 9) v - 9 else v
} % 10 == 0

/** Dans le doute on masque : un extrait amputé vaut mieux qu'un secret gardé. */
fun masquer(texte: String): String {
    var s = LIEN.replace(texte, "[lien]")
    s = IBAN.replace(s) { m -> if (m.value.count(Char::isDigit) >= 10) "[iban]" else m.value }
    s = CARTE.replace(s) { m ->
        val n = m.value.filter(Char::isDigit)
        if (luhn(n) || Regex("""\d{4}([ -]\d{4}){3}""").matches(m.value)) "[carte]" else m.value
    }
    s = MOT_DE_PASSE.replace(s) { m -> m.groupValues.let { it[1] + it[2] + it[3] + "[secret]" } }
    if (CONTEXTE_CODE.containsMatchIn(simplifier(s))) s = CODE.replace(s, "[code]")
    return s
}

private val OFFICIELS = listOf(
    "mondialrelay.fr", "mondialrelay.com", "chronopost.fr", "laposte.fr", "colissimo.fr", "amazon.fr", "amazon.com",
    "amzn.eu", "vinted.fr", "dpd.fr", "dpd.com", "ups.com", "relaiscolis.com",
)
private val APPATS = Regex(
    """frais|impaye|regler|payer|paiement|douane|taxe|affranchissement|amende|colis|livraison|compte (bloque|suspendu)""",
)

private fun officiel(lien: String): Boolean {
    val hote = lien.lowercase().substringAfter("://").takeWhile { it !in "/?#" }.substringAfterLast('@')
        .substringBefore(':').trimEnd('.', ',', ')', '!')
    return OFFICIELS.any { hote == it || hote.endsWith(".$it") }
}

/** Un lien hors des domaines connus, avec un appât de paiement ou de colis. */
fun hameconnage(texte: String) =
    LIEN.findAll(texte).any { !officiel(it.value) } && APPATS.containsMatchIn(simplifier(texte))

/**
 * Repère court d'une personne ou d'un message. Sans clé : il ne sort pas du journal, chiffré en entier,
 * et doit rester le même après une restauration sur un autre téléphone.
 */
fun sceau(vararg parts: String): String = MessageDigest.getInstance("SHA-256")
    .digest(parts.joinToString("\u0000").toByteArray()).take(12).joinToString("") { "%02x".format(it) }
