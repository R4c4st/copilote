package fr.rc4st.assistant.executeurs

/*
 * Ce que l'on sait de la maison. Tout texte venu d'elle (les noms) est une donnée :
 * il est montré et comparé, jamais interprété.
 */

enum class Sorte(val domaine: String) {
    LUMIERE("light"), PRISE("switch"), SCENE("scene"), THERMOSTAT("climate");

    companion object {
        fun de(id: String) = entries.firstOrNull { id.startsWith(it.domaine + ".") }
    }
}

data class Appareil(
    val id: String,
    val nom: String,
    val etat: String,
    /** De 1 à 100, pour une lumière allumée qui se règle. */
    val intensite: Int? = null,
    val reglable: Boolean = false,
    /** Les membres d'un groupe ou d'une scène, quand la maison les dit. */
    val membres: List<String> = emptyList(),
    val temperature: Double? = null,
    val consigne: Double? = null,
    val modes: List<String> = emptyList(),
    val prereglages: List<String> = emptyList(),
    val prereglage: String? = null,
    /** Thermostat Netatmo : une durée peut être tenue par lui. */
    val netatmo: Boolean = false,
) {
    val sorte: Sorte get() = Sorte.de(id)!!
    val disponible get() = etat != "unavailable"

    /** Le préréglage tel que l'appareil l'écrit, s'il l'offre. */
    fun offre(nom: String) = prereglages.firstOrNull { normalise(it) == nom }

    val surPrereglage get() = prereglage?.let(::normalise)

    private fun normalise(s: String) = s.lowercase().replace(' ', '_')
}

// Jamais de serrure, alarme, portail, volet, script ou automatisation : ni en direct, ni au travers d'une scène.
private val MEMBRES_SURS = setOf("light", "switch", "fan", "media_player", "climate", "humidifier", "input_number", "input_select")
private val NOM_SENSIBLE = Regex(
    "(?<![a-z])(portail|portillon|porte|garage|serrure|verrou|alarme|sirene|volet|store|gache|barriere|gate|door|lock|alarm|siren)(?![a-z])",
)

private fun sansAccent(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
    .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

/** Vrai si cet appareil ne doit jamais être proposé ni commandé. */
fun interdit(id: String, nom: String, membres: List<String>): Boolean {
    val sorte = Sorte.de(id) ?: return true
    val sensible = { s: String -> NOM_SENSIBLE.containsMatchIn(sansAccent(s).replace('_', ' ')) }
    if (sorte == Sorte.PRISE && (sensible(nom) || sensible(id))) return true
    return membres.any { it.substringBefore('.') !in MEMBRES_SURS || (it.startsWith("switch.") && sensible(it)) }
}
