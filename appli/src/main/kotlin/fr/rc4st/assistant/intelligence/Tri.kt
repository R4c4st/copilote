package fr.rc4st.assistant.intelligence

import fr.rc4st.assistant.prise.Candidat
import fr.rc4st.assistant.prise.Commande
import fr.rc4st.assistant.prise.Comprise
import fr.rc4st.assistant.prise.commandeHorloge
import fr.rc4st.assistant.prise.comprendreMaison
import fr.rc4st.assistant.prise.heureSeule
import java.time.LocalTime
import java.time.ZoneId

/** Où va une phrase. */
sealed interface Tri {
    /** La réponse à « À quelle heure ? ». */
    data class Heure(val heure: LocalTime) : Tri
    data class Horloge(val commande: Commande) : Tri
    /** La grammaire de la maison en est sûre. */
    data class Maison(val comprise: Comprise) : Tri
    /** Tout le reste : à l'intelligence si elle est là, sinon aux règles. */
    data class AComprendre(val maison: Comprise?) : Tri
}

/** Ce qui est certain s'exécute tout de suite, sans IA. [permis] nul : pas de maison branchée. */
fun trier(phrase: String, attendUneHeure: Boolean, permis: List<Candidat>?, maintenant: Long, zone: ZoneId): Tri {
    if (attendUneHeure) heureSeule(phrase)?.let { return Tri.Heure(it) }
    commandeHorloge(phrase, maintenant, zone)?.let { return Tri.Horloge(it) }
    val comprise = permis?.let { comprendreMaison(phrase, it, maintenant, zone) }
    return if (comprise is Comprise.Faire || comprise is Comprise.Choisir) Tri.Maison(comprise) else Tri.AComprendre(comprise)
}

private val OUVRE = Regex(
    "(alma )?((oui|ok|d'accord|vas y|alors) )*(ouvre|ouvrir|montre)( (le|la|les|ca|moi|donc|la page|le site|cette page|ce site))*" +
        "( s'il te plait| stp| merci)?",
)

/** « ouvre », « montre-moi » : rien d'autre dans la phrase. */
fun demandeAOuvrir(phrase: String): Boolean = OUVRE.matches(
    java.text.Normalizer.normalize(phrase.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        .replace('\u2019', '\'').replace(Regex("[^a-z']+"), " ").trim(),
)
