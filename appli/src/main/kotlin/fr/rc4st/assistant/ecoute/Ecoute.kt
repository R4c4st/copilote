package fr.rc4st.assistant.ecoute

/*
 * L'enchaînement de l'écoute, sans Android : un reconnaisseur s'arrête à la première pause,
 * on le relance jusqu'à six secondes de silence, sans perdre ni répéter de mots.
 */

const val SILENCE = 6_000L

/** Quand la réponse est déjà prête, ce silence suffit. */
const val SILENCE_COMPRIS = 1_200L

/** Tant qu'une réponse est en route, le reconnaisseur n'est pas relancé (il sonne) : pas plus longtemps que ça. */
const val SILENCE_RETENUE = 2_500L

/** La phrase s'arrête sur un mot qui en appelle un autre : on laisse chercher la suite. */
const val SILENCE_INACHEVE = 2_500L

/** Des mots entendus, mais pas de réponse prête. */
const val SILENCE_MOTS = 4_000L

private val EN_SUSPENS = setOf(
    "à", "a", "au", "aux", "avec", "car", "chez", "dans", "de", "des", "donc", "du", "en", "est", "et", "euh", "je", "l", "la", "le", "les",
    "ma", "mais", "mes", "mon", "on", "ou", "où", "par", "parce", "pour", "puis", "qu", "quand", "que", "qui", "sa", "sans", "se", "ses", "si",
    "son", "sur", "ta", "tu", "un", "une", "vers",
)

fun enSuspens(mots: String) = mots.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).lastOrNull { it.isNotEmpty() } in EN_SUSPENS

/** Un reconnaisseur qui croit entendre sans fin ne retient pas le micro. */
private const val SILENCE_MAX = 12_000L
private const val DUREE_MAX = 120_000L

/** Le temps laissé au reconnaisseur pour rendre ses derniers mots. */
private const val DERNIERS_MOTS = 800L
private const val ESSAIS_OCCUPE = 3

enum class Souci { RIEN, OCCUPE, LANGUE, PERMISSION, AUTRE }

interface Auditeur {
    fun parle(oui: Boolean)

    /** Entre 0 et 1. */
    fun niveau(v: Float)

    fun partiel(mots: String)

    fun resultat(mots: String)

    fun erreur(souci: Souci)
}

interface Reconnaisseur {
    fun ecouter(auditeur: Auditeur)

    /** Rendre ce qui a été entendu, sans rien écouter de plus. */
    fun terminer()

    fun fermer()
}

/** Ce que l'écran montre. [analyse] : le micro est fermé, on range. */
data class VueEcoute(val mots: String = "", val secondes: Int = 0, val analyse: Boolean = false)

class Ecoute(
    /** [surAppareil] faux : le service vocal du téléphone. */
    private val fabrique: (surAppareil: Boolean) -> Reconnaisseur,
    private val horloge: () -> Long,
    private val surAppareil: Boolean,
    private val change: (VueEcoute?) -> Unit,
    private val niveau: (Float) -> Unit,
    private val fini: (String) -> Unit,
    /** Rien n'a pu être entendu : à dire, ou passer à la dictée du système. */
    private val echec: (Souci) -> Unit,
    /** La reconnaissance sur l'appareil ne parle pas français ici. */
    private val sansAppareil: () -> Unit = {},
    /** Vrai si cette phrase a déjà une réponse prête. */
    private val comprise: (String) -> Boolean = { false },
    /** Ce que l'IA dit de cette phrase : vrai, elle semble coupée ; nul tant qu'elle n'a rien dit. */
    private val coupee: (String) -> Boolean? = { null },
    /** Vrai si une réponse est en route pour ces mots et que rien ne les dit coupés. */
    private val attendue: (String) -> Boolean = { false },
) {
    private var reco: Reconnaisseur? = null
    private var tour = 0
    private var ici = surAppareil
    private var acquis = ""
    private var partiel = ""
    private var debut = 0L
    private var dernierMot = 0L
    private var enTrainDeParler = false
    private var finAvant: Long? = null
    private var aRelancer = false
    private var occupe = 0

    var active = false
        private set

    /** Quand le dernier mot est arrivé. */
    val dernierMotA get() = dernierMot

    private val mots get() = joindre(acquis, partiel)

    fun commencer() {
        if (active) return
        active = true
        ici = surAppareil
        acquis = ""
        partiel = ""
        debut = horloge()
        dernierMot = debut
        enTrainDeParler = false
        finAvant = null
        aRelancer = false
        occupe = 0
        dire()
        ouvrir()
    }

    private fun ouvrir() {
        try {
            reco = fabrique(ici)
        } catch (e: Exception) {
            return abandonner(Souci.AUTRE)
        }
        relancer()
    }

    private fun relancer() {
        aRelancer = false
        enTrainDeParler = false
        val moi = ++tour
        try {
            reco?.ecouter(Segment(moi))
        } catch (e: Exception) {
            abandonner(Souci.AUTRE)
        }
    }

    /** Les réponses d'un tour passé sont ignorées. */
    private inner class Segment(private val moi: Int) : Auditeur {
        private val vivant get() = active && moi == tour

        override fun parle(oui: Boolean) {
            if (vivant) enTrainDeParler = oui
        }

        override fun niveau(v: Float) {
            if (vivant) this@Ecoute.niveau(v)
        }

        override fun partiel(mots: String) {
            if (!vivant || mots.isBlank() || mots == partiel) return
            partiel = mots
            dernierMot = horloge()
            occupe = 0
            dire()
        }

        override fun resultat(mots: String) {
            if (!vivant) return
            // Le résultat remplace le partiel : rien n'est répété, et un résultat vide ne perd rien.
            if (partiel.isBlank() && mots.isNotBlank()) dernierMot = horloge()
            acquis = joindre(acquis, mots.ifBlank { partiel })
            partiel = ""
            enTrainDeParler = false
            occupe = 0
            dire()
            suite()
        }

        override fun erreur(souci: Souci) {
            if (!vivant) return
            when (souci) {
                Souci.RIEN -> resultat("")
                Souci.OCCUPE -> if (++occupe > ESSAIS_OCCUPE) finOuEchec(souci) else {
                    garder()
                    aRelancer = true
                }
                Souci.LANGUE -> if (ici && mots.isBlank()) {
                    ici = false
                    sansAppareil()
                    fermerReco()
                    ouvrir()
                } else finOuEchec(souci)
                Souci.PERMISSION, Souci.AUTRE -> finOuEchec(souci)
            }
        }
    }

    private fun garder() {
        acquis = mots
        partiel = ""
    }

    private fun finOuEchec(souci: Souci) {
        if (mots.isBlank()) abandonner(souci) else conclure()
    }

    private fun suite() {
        if (finAvant != null || horloge() - dernierMot >= SILENCE) conclure()
        else if (attendue(mots)) aRelancer = true
        else relancer()
    }

    /** À appeler plusieurs fois par seconde tant que l'écoute dure. */
    fun battre() {
        if (!active) return
        val maintenant = horloge()
        val fin = finAvant
        val silence = maintenant - dernierMot
        // Quand l'IA a répondu, c'est elle qui dit si la phrase est entière ; sinon, les mots en suspens.
        val avis = if (mots.isBlank()) null else coupee(mots)
        val pause = if (avis ?: enSuspens(mots)) SILENCE_INACHEVE else SILENCE_COMPRIS
        when {
            fin != null -> if (maintenant >= fin) conclure()
            // Le reconnaisseur annonce la fin de la parole bien trop tard : ce sont les mots qui comptent.
            mots.isNotBlank() && avis != true && silence >= pause && comprise(mots) -> conclure()
            silence >= SILENCE_MAX || maintenant - debut >= DUREE_MAX || (silence >= SILENCE && !enTrainDeParler) ||
                (mots.isNotBlank() && silence >= SILENCE_MOTS) -> if (partiel.isBlank()) conclure() else valider()
            aRelancer && (silence >= SILENCE_RETENUE || !attendue(mots)) -> relancer()
        }
        if (active) dire()
    }

    /** « C'est noté » : on attend les derniers mots, pas plus. */
    fun valider() {
        if (!active || finAvant != null) return
        if (aRelancer) return conclure()
        finAvant = horloge() + DERNIERS_MOTS
        try {
            reco?.terminer()
        } catch (e: Exception) {
            conclure()
        }
    }

    /** Ferme le micro sans rien faire des mots ; ils sont rendus à l'appelant. */
    fun annuler(): String {
        if (!active) return ""
        val entendu = mots
        arreter()
        change(null)
        return entendu
    }

    private fun conclure() {
        val texte = mots
        arreter()
        if (texte.isBlank()) {
            change(null)
            echec(Souci.RIEN)
        } else {
            change(VueEcoute(texte, secondes(), analyse = true))
            fini(texte)
        }
    }

    private fun abandonner(souci: Souci) {
        arreter()
        change(null)
        echec(souci)
    }

    private fun arreter() {
        active = false
        tour++
        niveau(0f)
        fermerReco()
    }

    private fun fermerReco() {
        val r = reco ?: return
        reco = null
        runCatching { r.fermer() }
    }

    private fun secondes() = ((horloge() - debut) / 1000).toInt()

    private fun dire() = change(VueEcoute(mots, secondes()))
}

private fun joindre(a: String, b: String) = listOf(a.trim(), b.trim()).filter { it.isNotEmpty() }.joinToString(" ")
