package fr.rc4st.assistant.carnet

import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Brouillon
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.Source

/*
 * Le carnet d'Alma : des notes libres qu'elle écrit pour plus tard. Elles vivent dans le journal chiffré,
 * sans rien changer au moteur : la sauvegarde les emporte, et les oublier les efface pour de bon.
 */

private const val NATURE = "alma.note"
const val NOTES_MAX = 400
const val CARNET_MAX = 40_000
const val DE_NESTOR = "nestor"

/** [origine] : [DE_NESTOR] pour ce qui est venu de l'import. */
data class Note(val id: String, val texte: String, val quand: Long, val origine: String = "")

class Notes(private val cerveau: () -> CerveauReel, private val horloge: () -> Long = System::currentTimeMillis) {
    suspend fun toutes(): List<Note> = cerveau().avecCoeur { c ->
        c.extraire(Sensibilite.entries.toSet(), Long.MAX_VALUE).filter { it.type == NATURE }
            .sortedBy { it.rang }
            .map { Note(it.id, it.contenu?.get("texte").orEmpty(), it.survenu, it.contenu?.get("origine").orEmpty()) }
    }

    private fun brouillon(texte: String, origine: String = "") = horloge().let {
        Brouillon(it, it, Source("alma"), NATURE, mapOf("texte" to texte, "origine" to origine))
    }

    /** Faux : le carnet est plein, ou la note y est déjà. */
    suspend fun retenir(texte: String, origine: String = ""): Boolean {
        val notes = toutes()
        if (notes.size >= NOTES_MAX || notes.sumOf { it.texte.length } + texte.length > CARNET_MAX) return false
        if (notes.any { it.texte == texte }) return false
        cerveau().avecCoeur { it.recevoir(brouillon(texte, origine)) }
        return true
    }

    /** Plusieurs notes d'un coup, le carnet lu une fois. Vrai : entrée ; faux : déjà là ou plein ; nul : ratée. */
    suspend fun retenirTout(textes: List<String>, origine: String): List<Boolean?> {
        val notes = toutes()
        val connues = notes.map { it.texte }.toHashSet()
        var nombre = notes.size
        var taille = notes.sumOf { it.texte.length }
        return cerveau().avecCoeur { c ->
            textes.map { texte ->
                if (nombre >= NOTES_MAX || taille + texte.length > CARNET_MAX || texte in connues) {
                    false
                } else {
                    runCatching { c.recevoir(brouillon(texte, origine)) }.getOrNull()?.let {
                        connues += texte
                        nombre++
                        taille += texte.length
                        true
                    }
                }
            }
        }
    }

    suspend fun corriger(id: String, texte: String): Boolean {
        val avant = toutes().firstOrNull { it.id == id } ?: return false
        if (toutes().sumOf { it.texte.length } - avant.texte.length + texte.length > CARNET_MAX) return false
        cerveau().avecCoeur { c ->
            c.recevoir(brouillon(texte, avant.origine))
            c.oublier(id, horloge())
        }
        return true
    }

    suspend fun effacer(id: String) {
        if (toutes().none { it.id == id }) return
        cerveau().avecCoeur { it.oublier(id, horloge()) }
    }

    suspend fun toutEffacer(origine: String? = null) =
        toutes().filter { origine == null || it.origine == origine }.forEach { effacer(it.id) }
}
