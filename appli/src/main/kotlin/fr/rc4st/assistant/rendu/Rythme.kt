package fr.rc4st.assistant.rendu

const val IMAGES_ACTIF = 60
const val IMAGES_REPOS = 24

/** Après un toucher, le temps pendant lequel l'image reste fluide. */
const val ELAN_APRES_GESTE = 2_500L

/** Images par seconde. Zéro : une image fixe, redessinée seulement quand l'entrée change. */
fun cadence(anime: Boolean, economie: Boolean, animations: Boolean, etat: EtatVisuel, choix: Boolean, depuisGeste: Long): Int = when {
    !anime || economie || !animations -> 0
    etat != EtatVisuel.VEILLE || choix || depuisGeste < ELAN_APRES_GESTE -> IMAGES_ACTIF
    else -> IMAGES_REPOS
}

const val IMAGE_TROP_LENTE = 20f
const val DENSITE_MAX = 2.25f
private const val DENSITE_MIN = 1f

/** La résolution interne, en pixels par dp : plafonnée, puis baissée tant que les images sont lentes. */
class Resolution(densite: Float) {
    var valeur = densite.coerceIn(DENSITE_MIN, DENSITE_MAX)
        private set
    private var lentes = 0

    /** Vrai si la résolution vient de baisser. */
    fun mesurer(ms: Float): Boolean {
        if (ms <= IMAGE_TROP_LENTE) {
            lentes = 0
            return false
        }
        if (++lentes < 3 || valeur <= DENSITE_MIN) return false
        valeur = maxOf(DENSITE_MIN, valeur - .35f)
        lentes = 0
        return true
    }
}

/** Ce qui dessine vraiment. Tout est appelé sur le même fil. */
interface Toile {
    fun ouvrir()

    /** Faux : le contexte est perdu, il faut rouvrir. */
    fun dessiner(image: Image): Boolean

    fun fermer()
}

private const val PERTES_TOLEREES = 3

/** Ouvre, dessine, reprend après une perte de contexte, et renonce proprement : [repli] une seule fois. */
class Conduite(private val fabrique: () -> Toile, private val repli: (Throwable?) -> Unit) {
    private var toile: Toile? = null
    private var pertes = 0
    var renoncee = false
        private set

    fun dessiner(image: Image) {
        if (renoncee) return
        try {
            val t = toile ?: fabrique().also {
                toile = it
                it.ouvrir()
            }
            if (t.dessiner(image)) {
                pertes = 0
                return
            }
            fermer()
            if (++pertes > PERTES_TOLEREES) renoncer(null) else dessiner(image)
        } catch (e: Throwable) {
            renoncer(e)
        }
    }

    private fun renoncer(e: Throwable?) {
        fermer()
        renoncee = true
        repli(e)
    }

    fun fermer() {
        val t = toile ?: return
        toile = null
        runCatching { t.fermer() }
    }
}
