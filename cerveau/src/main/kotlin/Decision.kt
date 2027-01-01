package fr.rc4st.assistant.cerveau

sealed interface Origine {
    /** [evenement] : l'acte écrit par [Coeur.demander]. */
    data class Demande(val evenement: String) : Origine
    data class ParRegle(val cleRegle: String) : Origine
    data class ParInference(val cleInference: String) : Origine
}

data class Intention(
    val id: String,
    val type: String,
    val origine: Origine,
    val externe: Boolean,
    val sensible: Boolean,
    val reversible: Boolean,
    val sphere: String? = null,
    val entiteDouteuse: Boolean = false,
)

enum class Niveau { FAIRE, PROPOSER, DEMANDER, SE_TAIRE }

data class Verdict(val niveau: Niveau, val raisons: List<String>, val sources: List<String>)

internal fun decider(intention: Intention, regles: Collection<Regle>, minuteDuJour: Int): Verdict {
    require(minuteDuJour in 0..1439) { "Minute du jour invalide" }
    val origine = intention.origine
    val sourceOrigine = when (origine) {
        is Origine.Demande -> origine.evenement
        is Origine.ParRegle -> origine.cleRegle
        is Origine.ParInference -> origine.cleInference
    }
    fun verdict(niveau: Niveau, raison: String, regle: Regle? = null) = Verdict(
        niveau,
        listOf(raison),
        listOfNotNull(sourceOrigine, regle?.cle, regle?.evenement).distinct(),
    )

    fun regle(filtre: (Effet) -> Boolean) = regles.firstOrNull { filtre(it.effet) }
    val demande = origine is Origine.Demande

    regle { it is Effet.Interdire && it.typeAction == intention.type }
        ?.let { return verdict(Niveau.SE_TAIRE, "action interdite", it) }
    if (!demande) {
        regle {
            it is Effet.SeTaire && it.couvre(minuteDuJour) &&
                (it.typeAction == null || it.typeAction == intention.type) &&
                (it.sphere == null || it.sphere == intention.sphere)
        }?.let { return verdict(Niveau.SE_TAIRE, "plage de silence", it) }
    }
    val risques = listOfNotNull(
        "entité douteuse".takeIf { intention.entiteDouteuse },
        "action externe".takeIf { intention.externe },
        "action sensible".takeIf { intention.sensible },
    )
    if (risques.isNotEmpty()) return verdict(Niveau.DEMANDER, risques.joinToString())
    regle { it is Effet.ToujoursDemander && it.typeAction == intention.type }
        ?.let { return verdict(Niveau.DEMANDER, "toujours demander", it) }
    if (demande) return verdict(Niveau.FAIRE, "demande explicite")
    // Une inférence ne fait jamais agir, même pour un type autorisé.
    if (origine is Origine.ParInference) return verdict(Niveau.PROPOSER, "simple inférence")
    if (intention.reversible) {
        regle { it is Effet.Autoriser && it.typeAction == intention.type }
            ?.let { return verdict(Niveau.FAIRE, "autorisé et réversible", it) }
    }
    return verdict(Niveau.PROPOSER, "par défaut")
}
