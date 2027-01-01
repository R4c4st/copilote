package fr.rc4st.voix

/** `libvoixlocale.so` (voir `natif/`). Les erreurs du natif arrivent en `IllegalStateException`. */
internal object Natif {
    init {
        System.loadLibrary("voixlocale")
    }

    /** Appelé par le natif, sur le fil de [dire]. Rend `false` pour arrêter. */
    fun interface Rappel {
        fun morceau(pcm: FloatArray): Boolean
    }

    external fun charger(
        poids: String,
        jetons: String,
        voix: String,
        int8: Boolean,
        fils: Int,
        temperature: Float,
    ): Long

    external fun dire(poignee: Long, texte: String, rappel: Rappel)

    external fun arret(poignee: Long, arret: Boolean)

    external fun fermer(poignee: Long)

    external fun jetons(chemin: String, texte: String): IntArray

    external fun morceaux(chemin: String, texte: String): Array<String>
}
