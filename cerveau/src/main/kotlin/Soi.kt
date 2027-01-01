package fr.rc4st.assistant.cerveau

import kotlin.math.pow

const val SEUIL_OUBLI = 0.2
private const val JOUR_MS = 86_400_000.0

/** [provenance] : le sens ou la capsule qui l'a remonté, inscrit par le cœur. */
data class Fait(
    val cle: String,
    val valeurs: Map<String, String>,
    val preuves: Set<String>,
    val confiance: Double = 1.0,
    val provenance: String = "",
)

enum class EtatInference { PROPOSEE, CONFIRMEE }

data class Inference(
    val cle: String,
    /** Identifiant du sens ou de la capsule qui l'a déduite. */
    val origine: String,
    val enonce: String,
    val confiance: Double,
    val preuves: Set<String>,
    val renforceeAt: Long,
    val demiVieJours: Double,
    val etat: EtatInference,
    val sensibilite: Sensibilite = Sensibilite.NORMAL,
    val question: String? = null,
    val pistes: Set<Piste> = emptySet(),
) {
    init {
        require(preuves.isNotEmpty()) { "Pas d'inférence sans preuve" }
        require(confiance in 0.0..1.0) { "Confiance hors de [0, 1]" }
        require(demiVieJours > 0) { "Demi-vie nulle ou négative" }
    }

    fun confianceA(at: Long): Double =
        if (etat == EtatInference.CONFIRMEE) confiance
        else confiance * 0.5.pow(maxOf(0L, at - renforceeAt) / JOUR_MS / demiVieJours)

    fun existeA(at: Long) = etat == EtatInference.CONFIRMEE || confianceA(at) >= SEUIL_OUBLI
}

sealed interface Effet {
    /** Plage [deMinute, aMinute[ en minutes du jour ; elle passe minuit si deMinute > aMinute. */
    data class SeTaire(val typeAction: String?, val deMinute: Int, val aMinute: Int, val sphere: String?) : Effet {
        init {
            require(deMinute in 0..1439 && aMinute in 0..1440 && deMinute != aMinute) { "Plage invalide" }
        }

        fun couvre(minute: Int) =
            if (deMinute < aMinute) minute in deMinute until aMinute else minute >= deMinute || minute < aMinute
    }

    data class Interdire(val typeAction: String) : Effet
    data class ToujoursDemander(val typeAction: String) : Effet
    data class Autoriser(val typeAction: String) : Effet
}

data class Regle(val cle: String, val enonce: String, val effet: Effet, val poseeAt: Long, val evenement: String)

internal fun Effet.enContenu(): Map<String, String> = when (this) {
    is Effet.SeTaire -> buildMap {
        put("effet", "taire")
        put("de", "$deMinute")
        put("a", "$aMinute")
        typeAction?.let { put("action", it) }
        sphere?.let { put("sphere", it) }
    }
    is Effet.Interdire -> mapOf("effet" to "interdire", "action" to typeAction)
    is Effet.ToujoursDemander -> mapOf("effet" to "demander", "action" to typeAction)
    is Effet.Autoriser -> mapOf("effet" to "autoriser", "action" to typeAction)
}

internal fun effetDe(c: Map<String, String>): Effet = when (val genre = c.getValue("effet")) {
    "taire" -> Effet.SeTaire(c["action"], c.getValue("de").toInt(), c.getValue("a").toInt(), c["sphere"])
    "interdire" -> Effet.Interdire(c.getValue("action"))
    "demander" -> Effet.ToujoursDemander(c.getValue("action"))
    "autoriser" -> Effet.Autoriser(c.getValue("action"))
    else -> error("Effet inconnu : $genre")
}
