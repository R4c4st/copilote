package fr.rc4st.assistant.modeles

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Un acte proposé, tel que rendu : rien n'est encore vérifié. */
data class Acte(
    val type: String,
    val titre: String = "",
    val date: String = "",
    val heure: String = "",
    val id: String = "",
    val texte: String = "",
    val secondes: Int = 0,
    /** Facultatif : 1 à 3 mots anglais pour choisir une icône sur le téléphone. Jamais exécuté. */
    val icone: String = "",
)

val TYPES = listOf(
    "noter", "rendez_vous", "rappel", "modifier", "fait", "reporter", "oublier",
    "minuteur", "reveil", "maison", "demander", "repondre",
)

/** Le format des actes, le même pour tous les fournisseurs. */
val SCHEMA_ACTES: String = run {
    val texte = mapOf("type" to "string")
    Json.ecrire(
        mapOf(
            "type" to "object",
            "properties" to mapOf(
                "actes" to mapOf(
                    "type" to "array",
                    "items" to mapOf(
                        "type" to "object",
                        "properties" to mapOf(
                            "type" to mapOf("type" to "string", "enum" to TYPES),
                            "titre" to texte,
                            "date" to texte,
                            "heure" to texte,
                            "id" to texte,
                            "texte" to texte,
                            "secondes" to mapOf("type" to "integer"),
                            "icone" to texte,
                        ),
                        "required" to listOf("type"),
                        "additionalProperties" to false,
                    ),
                ),
                "doute" to mapOf("type" to "boolean"),
            ),
            "required" to listOf("actes", "doute"),
            "additionalProperties" to false,
        ),
    )
}

internal class Lu(val actes: List<Acte>, val doute: Boolean)

/** Nul si la réponse n'a pas la forme attendue. */
internal fun lire(texte: String): Lu? = try {
    val racine = Json.lire(texte) as Map<*, *>
    val actes = (racine["actes"] as List<*>).map { e ->
        val m = e as Map<*, *>
        fun t(cle: String) = (m[cle] as? String).orEmpty().trim()
        Acte(
            t("type"), t("titre"), t("date"), t("heure"), t("id"), t("texte"),
            (m["secondes"] as? Double)?.takeIf { it in 0.0..1e7 }?.toInt() ?: 0,
            // Absent ou étrange : pas d'icône, et la compréhension n'en souffre pas.
            (m["icone"] as? String).orEmpty().trim().take(40),
        )
    }
    Lu(actes, racine["doute"] == true)
} catch (e: Exception) {
    null
}

// La validation : ce que le code accepte d'exécuter, et rien d'autre.

/** Une chose en cours, telle qu'elle a été montrée au modèle. */
data class Element(val id: String, val titre: String, val prevue: Long?)

sealed interface Action {
    /** [heureDite] faux : l'heure est supposée. */
    data class Creer(val type: String, val titre: String, val prevue: Long?, val heureDite: Boolean) : Action
    data class Modifier(val chose: Element, val titre: String, val prevue: Long?) : Action
    data class Fait(val chose: Element) : Action
    data class Reporter(val chose: Element, val vers: Long) : Action
    data class Oublier(val chose: Element) : Action
    data class Minuteur(val secondes: Int, val libelle: String) : Action
    data class Reveil(val quand: Long) : Action
    data class Maison(val phrase: String) : Action
    data class Demander(val question: String) : Action
    data class Repondre(val texte: String) : Action
}

/**
 * Après la lecture d'un texte que n'importe qui a pu écrire, seuls répondre, demander et ajouter passent
 * sans confirmation : rien de ce qui change, efface, sonne ou agit sur la maison.
 */
fun permisApresLecture(a: Action) = a is Action.Repondre || a is Action.Demander || a is Action.Creer

const val ACTES_MAX = 6
private const val TITRE_MAX = 120
private const val DIT_MAX = 300
private const val HEURE_SUPPOSEE = 9
private const val DEUX_ANS = 732 * 86_400_000L

private fun propre(s: String, max: Int) = s.replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").trim().take(max)

private fun jour(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()

private fun heure(s: String): LocalTime? =
    Regex("(\\d{1,2}):(\\d{2})").matchEntire(s)?.destructured?.let { (h, m) ->
        runCatching { LocalTime.of(h.toInt(), m.toInt()) }.getOrNull()
    }

/** Garde les actes sûrs. [choses] : les identifiants envoyés au modèle, et eux seuls. */
fun valider(actes: List<Acte>, choses: Map<String, Element>, maintenant: Long, zone: ZoneId): List<Action> =
    actes.take(ACTES_MAX).mapNotNull { valider(it, choses, maintenant, zone) }

private fun valider(a: Acte, choses: Map<String, Element>, maintenant: Long, zone: ZoneId): Action? {
    val ici = Instant.ofEpochMilli(maintenant).atZone(zone)
    val j = if (a.date.isEmpty()) null else jour(a.date) ?: return null
    val h = if (a.heure.isEmpty()) null else heure(a.heure) ?: return null
    fun instant(d: LocalDate, t: LocalTime) = ZonedDateTime.of(d, t, zone).toInstant().toEpochMilli()
    fun futur(ms: Long) = ms.takeIf { it > maintenant - 60_000 && it < maintenant + DEUX_ANS }

    /** Une heure sans jour : aujourd'hui, ou demain si elle est passée. */
    fun prochaine(t: LocalTime): Long {
        val d = ici.toLocalDate()
        return instant(if (instant(d, t) > maintenant) d else d.plusDays(1), t)
    }
    val titre = propre(a.titre, TITRE_MAX)
    val chose = choses[a.id]
    return when (a.type) {
        "noter", "rendez_vous", "rappel" -> {
            if (titre.isEmpty()) return null
            val prevue = when {
                j != null && h != null -> futur(instant(j, h)) ?: return null
                h != null -> prochaine(h)
                j != null -> {
                    if (j.isBefore(ici.toLocalDate())) return null
                    // Sans heure : le matin, sinon plus tard dans le même jour.
                    listOf(LocalTime.of(HEURE_SUPPOSEE, 0), LocalTime.of(19, 0), LocalTime.of(23, 59))
                        .map { instant(j, it) }.firstOrNull { it > maintenant }
                        ?.takeIf { it < maintenant + DEUX_ANS } ?: return null
                }
                else -> null
            }
            Action.Creer(a.type, titre.replaceFirstChar { it.titlecase() }, prevue, h != null)
        }
        "modifier" -> {
            if (chose == null) return null
            val avant = chose.prevue?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val prevue = when {
                j == null && h == null -> chose.prevue
                else -> {
                    val d = j ?: avant?.toLocalDate()
                    val t = h ?: avant?.toLocalTime() ?: LocalTime.of(HEURE_SUPPOSEE, 0)
                    futur(if (d == null) prochaine(t) else instant(d, t)) ?: return null
                }
            }
            val nouveau = titre.ifEmpty { chose.titre }
            if (nouveau == chose.titre && prevue == chose.prevue) null else Action.Modifier(chose, nouveau, prevue)
        }
        "fait" -> chose?.let(Action::Fait)
        "reporter" -> {
            if (chose == null || (j == null && h == null)) return null
            val avant = chose.prevue?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val t = h ?: avant?.toLocalTime() ?: LocalTime.of(HEURE_SUPPOSEE, 0)
            val vers = if (j == null) prochaine(t) else instant(j, t)
            futur(vers)?.let { Action.Reporter(chose, it) }
        }
        "oublier" -> chose?.let(Action::Oublier)
        "minuteur" -> if (a.secondes in 1..86_400) Action.Minuteur(a.secondes, titre.take(40)) else null
        "reveil" -> {
            if (h == null) return null
            val quand = if (j == null) prochaine(h) else instant(j, h)
            futur(quand)?.let(Action::Reveil)
        }
        "maison" -> propre(a.texte, 100).takeIf { it.isNotEmpty() }?.let(Action::Maison)
        "demander" -> propre(a.texte, DIT_MAX).takeIf { it.isNotEmpty() }?.let(Action::Demander)
        "repondre" -> propre(a.texte, DIT_MAX).takeIf { it.isNotEmpty() }?.let(Action::Repondre)
        else -> null
    }
}
