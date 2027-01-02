package fr.rc4st.assistant.connecteurs

import java.time.LocalDate

/*
 * Ce que le cerveau propose est vérifié ici avant de partir : type, format, longueur, et jamais d'adresse
 * ni de secret.
 */

private const val LONGUEUR = 80
private val INTERDIT = Regex("[\\p{Cc}\\p{Cf}]|://|\\bwww\\.", RegexOption.IGNORE_CASE)

class Refuse(message: String) : Exception(message)

/** Les paramètres sûrs, en texte. [secret] : vrai si le masque y reconnaît une valeur secrète. */
fun verifier(schema: Map<*, *>, recus: Map<String, Any?>, secret: (String) -> Boolean): Map<String, String> {
    val attendus = schema["properties"] as? Map<*, *> ?: emptyMap<Any, Any>()
    val requis = (schema["required"] as? List<*>).orEmpty()
    recus.keys.firstOrNull { it !in attendus }?.let { throw Refuse("Paramètre inconnu.") }
    val sortie = LinkedHashMap<String, String>()
    for ((cle, definition) in attendus) {
        val nom = cle as String
        val d = definition as Map<*, *>
        val v = recus[nom]?.takeUnless { it == "" }
        if (v == null) {
            if (nom in requis) throw Refuse("Il manque « $nom ».")
            continue
        }
        val texte = when (d["type"]) {
            "string" -> v as? String
            "integer" -> (v as? Double)?.takeIf { it % 1.0 == 0.0 && it in -1e12..1e12 }?.toLong()?.toString()
            "number" -> (v as? Double)?.takeIf { it.isFinite() }?.toString()
            "boolean" -> (v as? Boolean)?.toString()
            else -> null
        }?.trim() ?: throw Refuse("« $nom » n'a pas le bon type.")
        val max = (d["maxLength"] as? Double)?.toInt() ?: LONGUEUR
        if (texte.isEmpty() || texte.length > max) throw Refuse("« $nom » est vide ou trop long.")
        if (INTERDIT.containsMatchIn(texte) || texte == "." || texte == "..") throw Refuse("« $nom » est refusé.")
        if (secret(texte)) throw Refuse("« $nom » contient une valeur secrète : elle ne sort pas du téléphone.")
        val enumeration = d["enum"] as? List<*>
        val bon = (enumeration == null || texte in enumeration) &&
            (d["format"] != "date" || runCatching { LocalDate.parse(texte) }.isSuccess) &&
            ((d["pattern"] as? String)?.let { Regex(it).matches(texte) } != false)
        if (!bon) throw Refuse("« $nom » n'a pas le bon format.")
        sortie[nom] = texte
    }
    return sortie
}
