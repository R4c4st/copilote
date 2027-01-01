package fr.rc4st.assistant.voix

/*
 * Estelle, la voix calculée sur le téléphone, avec la voix du téléphone en secours. Rien d'Android ici.
 * Estelle ne fait jamais attendre : pas prête, trop lente ou en panne, la voix du téléphone prend la phrase.
 */

/** [IMPOSSIBLE] : le chargement a échoué ; on n'insiste pas avant d'avoir rendu la mémoire. */
enum class EtatMoteur { DECHARGE, CHARGEMENT, PRET, IMPOSSIBLE }

interface Estelle {
    /** Les poids sont sur le téléphone. */
    val disponible: Boolean
    val etat: EtatMoteur

    /** Prépare le moteur hors du fil d'écran ; ne fait rien s'il est prêt, en route ou impossible. */
    fun charger()

    fun dire(texte: String, suivi: Suivi)

    /** Coupe le son tout de suite. */
    fun taire()
}

/** Sans aucun son au bout de ce temps, la phrase passe à la voix du téléphone. */
const val RELAIS_MS = 3_000L

/** Un premier son plus long que cela : la phrase suivante passe à la voix du téléphone. */
const val LENT_MS = 1_500L

class VoixEstelle(
    private val estelle: Estelle,
    private val secours: Synthese,
    private val choisie: () -> Boolean,
    private val plusTard: (Long, () -> Unit) -> () -> Unit,
    private val horloge: () -> Long,
) : Synthese {
    private var tour = 0
    private var lente = false
    private var renoncer: (() -> Unit)? = null

    override fun dire(texte: String, suivi: Suivi) {
        taire()
        val voulue = choisie() && estelle.disponible
        if (!voulue || estelle.etat != EtatMoteur.PRET || lente) {
            if (voulue) estelle.charger()
            lente = false
            return secours.dire(texte, suivi)
        }
        val ici = tour
        val debut = horloge()
        var partie = false
        fun relayer() {
            taire()
            secours.dire(texte, suivi)
        }
        renoncer = plusTard(RELAIS_MS) {
            if (ici == tour && !partie) {
                relayer()
                lente = true
            }
        }
        estelle.dire(
            texte,
            object : Suivi {
                override fun commence() {
                    if (ici != tour) return
                    partie = true
                    renoncer?.invoke()
                    if (horloge() - debut > LENT_MS) lente = true
                    suivi.commence()
                }

                override fun mot() {
                    if (ici == tour) suivi.mot()
                }

                override fun niveau(valeur: Float) {
                    if (ici == tour) suivi.niveau(valeur)
                }

                override fun fini() {
                    if (ici != tour) return
                    renoncer?.invoke()
                    suivi.fini()
                }

                override fun echec() {
                    if (ici != tour) return
                    if (partie) suivi.echec() else relayer()
                }
            },
        )
    }

    override fun taire() {
        tour++
        renoncer?.invoke()
        renoncer = null
        estelle.taire()
        secours.taire()
    }
}
