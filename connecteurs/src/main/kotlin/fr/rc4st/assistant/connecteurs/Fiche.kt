package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Json

/*
 * Un connecteur est une fiche JSON, lue par ce code-ci sans rien savoir de son sujet.
 * Un connecteur de plus : une fiche de plus, aucune ligne de code.
 */

/** Comment on lit : une adresse publique écrite dans la fiche, la recherche sur internet, une appli du téléphone. */
enum class Facon { ADRESSE, RECHERCHE, APPLICATION }

/** [essais] : les variables à essayer tour à tour, de la plus précise à la plus large. [garder] : nom vers chemin. */
class Lecture(
    val adresse: String,
    val essais: List<Map<String, String>>,
    val garder: Map<String, String>,
    val echec: String,
)

/** [colonnes] : « champ », « champ|heure » ou « champ:table ». [champs] : nom vers chemin, ligne à ligne. */
class Sortie(val titre: String, val champs: Map<String, String>, val dans: String, val colonnes: List<String>)

class Fiche(
    val nom: String,
    val titre: String,
    val description: String,
    /** Schéma JSON des paramètres. */
    val parametres: Map<*, *>,
    val facon: Facon,
    val gardeMs: Long,
    /** Ce qui sort du téléphone, dit à la personne. */
    val sort: String,
    val actif: Boolean,
    val libre: Boolean,
    val lectures: List<Lecture> = emptyList(),
    val sortie: Sortie? = null,
    val tables: Map<String, Map<String, String>> = emptyMap(),
    /** Le temps propre à ce connecteur, s'il est plus long que le temps commun. */
    val delaiMs: Long = 0,
) {
    val schema: String get() = Json.ecrire(parametres)
}

private val NOM = Regex("[a-z][a-z0-9_]{0,40}")

/** Hôte fixe, écrit en toutes lettres : les trous ne viennent qu'après. */
private val ADRESSE = Regex("https://[a-z0-9-]+(\\.[a-z0-9-]+)+/[^\\s@\\\\#]*")

private fun textes(v: Any?): Map<String, String> =
    (v as? Map<*, *>).orEmpty().entries.associate { it.key as String to it.value as String }

/** Lève une exception si la fiche est mal faite : elle n'est alors pas proposée. */
fun lireFiche(json: String): Fiche {
    val f = Json.lire(json) as Map<*, *>
    fun t(cle: String) = f[cle] as String
    val nom = t("nom")
    require(NOM.matches(nom)) { "nom" }
    val parametres = LinkedHashMap<Any?, Any?>(f["parametres"] as Map<*, *>)
    require(parametres["type"] == "object")
    parametres["additionalProperties"] = false
    val facon = Facon.valueOf(t("facon").uppercase())
    val lectures = (f["lectures"] as List<*>?).orEmpty().map { l ->
        val m = l as Map<*, *>
        val adresse = m["adresse"] as String
        require(ADRESSE.matches(adresse) && '{' !in adresse.removePrefix("https://").substringBefore('/')) { "adresse" }
        Lecture(
            adresse, (m["essais"] as List<*>?)?.map(::textes) ?: listOf(emptyMap()), textes(m["garder"]),
            m["echec"] as? String ?: "Rien trouvé.",
        )
    }
    val sortie = (f["sortie"] as Map<*, *>?)?.let { s ->
        val tableau = s["tableau"] as Map<*, *>?
        Sortie(
            s["titre"] as? String ?: "", textes(s["champs"]), tableau?.get("dans") as? String ?: "",
            (tableau?.get("colonnes") as List<*>?).orEmpty().map { it as String },
        )
    }
    require(facon != Facon.ADRESSE || lectures.isNotEmpty() && sortie != null)
    return Fiche(
        nom, t("titre"), t("description"), parametres, facon,
        ((f["garde_minutes"] as? Double ?: 0.0) * 60_000).toLong(), t("sort"), f["actif"] == true,
        // Dans le doute, ce qui revient est un texte que n'importe qui a pu écrire.
        f["texte_libre"] != false, lectures, sortie,
        (f["tables"] as? Map<*, *>).orEmpty().entries.associate { it.key as String to textes(it.value) },
        ((f["delai_secondes"] as? Double ?: 0.0).coerceIn(0.0, 20.0) * 1_000).toLong(),
    )
}
