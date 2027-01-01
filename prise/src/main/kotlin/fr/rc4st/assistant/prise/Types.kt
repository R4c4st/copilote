package fr.rc4st.assistant.prise

data class Chose(
    val id: String,
    val titre: String,
    val prevue: Long?,
    val faite: Boolean = false,
)

data class Question(
    val id: String,
    val enonce: String,
    val choix: List<String>,
)

/** Ce qui avance, déjà groupé par le cerveau. */
data class Avance(
    val aujourdhui: List<Chose> = emptyList(),
    val enRetard: List<Chose> = emptyList(),
    val sansDate: List<Chose> = emptyList(),
) {
    val vide: Boolean get() = aujourdhui.isEmpty() && enRetard.isEmpty() && sansDate.isEmpty()
}

data class Constat(
    val cle: String,
    val enonce: String,
)

class Flux(
    questions: List<Question> = emptyList(),
    /** Ce que le cerveau met en avant. */
    val avance: Avance = Avance(),
    val remarque: Constat? = null,
    /** Dû aujourd'hui ou avant, mais pas mis en avant. */
    val reste: List<Chose> = emptyList(),
    /** Prévu après aujourd'hui. */
    val plusTard: List<Chose> = emptyList(),
) {
    /** Trois questions au plus en avant. */
    val aTrancher: List<Question> = questions.take(MAX_A_TRANCHER)
    val autresATrancher: List<Question> = questions.drop(MAX_A_TRANCHER)

    companion object {
        const val MAX_A_TRANCHER = 3
    }
}

data class SensCoupe(val id: String, val libelle: String)

/** Raisons de report proposées : clé transmise au cerveau et libellé. */
val RAISONS_DE_REPORT = listOf(
    "temps" to "Le temps",
    "attente" to "J'attends",
    "priorite" to "Pas prioritaire",
    "envie" to "Pas envie",
    "flou" to "Pas clair",
)

data class Preuve(
    val libelle: String,
    val quand: Long? = null,
    /** Vrai : tenue à l'heure. Faux : reportée. Nul : sans objet. */
    val tenue: Boolean? = null,
    /** Nom du paquet auquel la preuve appartient, pour le dessin. */
    val groupe: String? = null,
)

data class Pourquoi(
    val enonce: String,
    val preuves: List<Preuve>,
    /** Nombre total de preuves, qui peut dépasser la liste fournie. */
    val total: Int,
)

data class Rappel(
    val id: String,
    val titre: String,
    val prevue: Long,
)

enum class Jugement { JUSTE, FAUX, NE_REGARDE_PAS }
