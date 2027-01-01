package fr.rc4st.assistant.modeles

private const val SEUIL = 3
private const val MISE_A_L_ECART_MS = 5 * 60_000L

internal class CoupeCircuit(private val registre: Registre? = null) {
    private class Etat(var echecs: Int = 0, var jusqua: Long = 0, var essai: Boolean = false)
    private val etats = HashMap<String, Etat>()

    init {
        registre?.lire("coupe")?.lines()?.forEach { ligne ->
            val c = ligne.split(' ')
            runCatching { etats[c[0]] = Etat(c[1].toInt(), c[2].toLong()) }
        }
    }

    private fun garder() {
        registre?.ecrire("coupe", etats.entries.joinToString("\n") { "${it.key} ${it.value.echecs} ${it.value.jusqua}" })
    }

    /** Une nouvelle clé repart de zéro. */
    @Synchronized
    fun oublier() {
        etats.clear()
        garder()
    }

    /** Après la mise à l'écart, un seul essai à la fois. */
    @Synchronized
    fun admet(id: String, at: Long): Boolean {
        val e = etats.getOrPut(id) { Etat() }
        if (e.echecs < SEUIL) return true
        if (at < e.jusqua || e.essai) return false
        e.essai = true
        return true
    }

    /** [reussi] nul : appel annulé, qui ne prouve rien. */
    @Synchronized
    fun noter(id: String, reussi: Boolean?, at: Long) {
        val e = etats.getOrPut(id) { Etat() }
        e.essai = false
        if (reussi == true) e.echecs = 0
        if (reussi == false && ++e.echecs >= SEUIL) e.jusqua = at + MISE_A_L_ECART_MS
        garder()
    }
}
