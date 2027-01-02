package fr.rc4st.assistant.modeles

import java.text.Normalizer

const val PAUSE_ANTICIPATION = 500L

/** Après les premières demandes, il faut un silence plus long pour en relancer une. */
const val PAUSE_TARDIVE = 1_000L
const val ANTICIPATIONS_VIVES = 4
const val ANTICIPATIONS_MAX = 12

/** Des mots qui ne changent pas le sens. La négation tient à « pas », « plus », « jamais », qui restent. */
private val PETITS = setOf(
    "a", "alors", "bah", "ben", "d", "de", "des", "donc", "du", "et", "euh", "hein", "heu", "hum", "l", "la", "le", "les", "n", "ne",
    "un", "une",
)

private fun sens(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"), "")
    // « 11h30 » et « 11 h 30 ».
    .replace(Regex("(?<=\\d)(?=\\p{L})|(?<=\\p{L})(?=\\d)"), " ")
    .split(Regex("[^\\p{L}\\p{N}]+"))
    .filter { it.isNotEmpty() && it !in PETITS }
    .map { if (it == "heure" || it == "heures") "h" else it }

/** La même demande : casse, accents, ponctuation et petits mots mis à part. Un nombre ou un mot qui change la rompt. */
fun memeSens(a: String, b: String): Boolean = sens(a) == sens(b)

/**
 * Pendant l'écoute : après un court silence on demande déjà, sans rien exécuter.
 * [partir] rend de quoi suivre la demande ; [abandonner] la coupe.
 */
class Anticipation<T>(
    private val partir: (String) -> T?,
    private val abandonner: (T) -> Unit,
) {
    private var mots = ""
    private var depuis = 0L
    private var parties = 0
    private var enCours: Pair<String, T>? = null

    /** À appeler à chaque nouvelle et plusieurs fois par seconde. */
    fun entendre(entendu: String, at: Long) {
        val change = !memeSens(entendu, mots)
        mots = entendu
        if (change) {
            depuis = at
            // La personne reparle : la réponse demandée ne vaut plus.
            enCours?.let { abandonner(it.second) }
            enCours = null
            return
        }
        val pause = if (parties < ANTICIPATIONS_VIVES) PAUSE_ANTICIPATION else PAUSE_TARDIVE
        if (enCours != null || parties >= ANTICIPATIONS_MAX || mots.isBlank() || at - depuis < pause) return
        val t = partir(mots) ?: return
        parties++
        enCours = mots to t
    }

    /** L'écoute est finie : la demande anticipée si la phrase est la même, sinon nul (et elle est coupée). */
    fun conclure(phrase: String): T? {
        val c = enCours
        enCours = null
        if (c != null && memeSens(c.first, phrase)) return c.second
        c?.let { abandonner(it.second) }
        return null
    }

    /** La demande en route pour cette phrase, sans y toucher. */
    fun pour(phrase: String): T? = enCours?.takeIf { memeSens(it.first, phrase) }?.second

    fun annuler() {
        enCours?.let { abandonner(it.second) }
        enCours = null
    }
}
