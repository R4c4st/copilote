package fr.rc4st.assistant.modeles

const val PAUSE_ANTICIPATION = 900L
const val ANTICIPATIONS_MAX = 2

/** La même phrase, aux blancs, majuscules et ponctuation près. */
fun memePhrase(a: String, b: String): Boolean {
    fun net(s: String) = s.lowercase().replace('’', '\'').replace(Regex("[.,;!?…\\s]+"), " ").trim()
    return net(a) == net(b)
}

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
        if (!memePhrase(entendu, mots)) {
            mots = entendu
            depuis = at
            // La personne reparle : la réponse demandée ne vaut plus.
            enCours?.let { abandonner(it.second) }
            enCours = null
            return
        }
        if (enCours != null || parties >= ANTICIPATIONS_MAX || mots.isBlank() || at - depuis < PAUSE_ANTICIPATION) return
        val t = partir(mots) ?: return
        parties++
        enCours = mots to t
    }

    /** L'écoute est finie : la demande anticipée si la phrase est la même, sinon nul (et elle est coupée). */
    fun conclure(phrase: String): T? {
        val c = enCours
        enCours = null
        if (c != null && memePhrase(c.first, phrase)) return c.second
        c?.let { abandonner(it.second) }
        return null
    }

    /** La demande en route pour cette phrase, sans y toucher. */
    fun pour(phrase: String): T? = enCours?.takeIf { memePhrase(it.first, phrase) }?.second

    fun annuler() {
        enCours?.let { abandonner(it.second) }
        enCours = null
    }
}
