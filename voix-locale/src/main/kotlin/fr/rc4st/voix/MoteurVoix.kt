package fr.rc4st.voix

import java.io.File

/** Pour renoncer à une phrase, depuis n'importe quel fil. Un exemplaire par phrase. */
class Annulation {
    @Volatile
    var annulee = false
        private set
    private var suite: (() -> Unit)? = null

    fun annuler() {
        val acte = synchronized(this) {
            annulee = true
            suite
        }
        acte?.invoke()
    }

    internal fun suivre(acte: (() -> Unit)?) = synchronized(this) { suite = acte }
}

/**
 * Pocket TTS de Kyutai, voix « estelle », en français, calculé sur le téléphone.
 * [charger] et [dire] sont longs : jamais sur le fil principal.
 */
class MoteurVoix private constructor(private var poignee: Long) : AutoCloseable {
    /** Une seule phrase à la fois ; [fermer] attend la fin de celle en cours. */
    private val phrase = Any()

    /** Protège [poignee] pour l'arrêt, qui n'attend pas [phrase]. */
    private val vie = Any()

    @Volatile
    private var enCours: Annulation? = null

    val ouvert: Boolean get() = synchronized(vie) { poignee != 0L }

    /**
     * Dit [texte] : les morceaux de son (24 kHz, mono, entre -1 et 1) arrivent au fil du calcul,
     * sur le fil appelant. Rend la main à la fin, ou dès que possible après [Annulation.annuler].
     * Une exception levée par [surMorceau] arrête le calcul et ressort telle quelle.
     */
    fun dire(texte: String, surMorceau: (FloatArray) -> Unit, annulation: Annulation = Annulation()) {
        horsDuFilPrincipal()
        val mots = enMots(texte)
        if (mots.isBlank()) return
        synchronized(phrase) {
            val p = synchronized(vie) {
                check(poignee != 0L) { "la voix est fermée" }
                Natif.arret(poignee, false)
                poignee
            }
            enCours = annulation
            annulation.suivre { synchronized(vie) { if (poignee != 0L && enCours === annulation) Natif.arret(poignee, true) } }
            try {
                if (annulation.annulee) return
                Natif.dire(p, mots) { pcm ->
                    if (!annulation.annulee) surMorceau(pcm)
                    !annulation.annulee
                }
            } finally {
                annulation.suivre(null)
                enCours = null
            }
        }
    }

    /** Arrête la phrase en cours et libère la mémoire du modèle. */
    fun fermer() {
        enCours?.annuler()
        synchronized(phrase) {
            synchronized(vie) {
                if (poignee != 0L) Natif.fermer(poignee)
                poignee = 0L
            }
        }
    }

    override fun close() = fermer()

    companion object {
        /** La température de la configuration française de Kyutai. */
        const val TEMPERATURE = 0.3f

        /**
         * Charge le modèle téléchargé dans [dossier] (voir [Modele]).
         *
         * @param int8 poids du réseau de texte en entiers 8 bits : environ 150 Mo de mémoire en
         * moins, mais le son n'est plus celui de la référence à l'échantillon près.
         * @param fils fils de calcul ; fixé par le premier chargement du processus.
         */
        fun charger(
            dossier: File,
            int8: Boolean = INT8_PAR_DEFAUT,
            fils: Int = 2,
            temperature: Float = TEMPERATURE,
        ): MoteurVoix {
            horsDuFilPrincipal()
            check(Modele.present(dossier)) { "modèle de voix incomplet dans $dossier" }
            val (poids, jetons, voix) = Modele.FICHIERS.map { File(dossier, it.nom).absolutePath }
            return MoteurVoix(Natif.charger(poids, jetons, voix, int8, fils, temperature))
        }

        const val INT8_PAR_DEFAUT = false
    }
}

/**
 * Par réflexion : hors d'Android (tests JVM), il n'y a pas de fil principal à protéger, et ce
 * fichier se compile sans le SDK.
 */
internal fun horsDuFilPrincipal() {
    val principal = runCatching {
        val looper = Class.forName("android.os.Looper")
        val boucle = looper.getMethod("getMainLooper").invoke(null)
        looper.getMethod("getThread").invoke(boucle) === Thread.currentThread()
    }.getOrDefault(false)
    check(!principal) { "à appeler hors du fil principal" }
}
