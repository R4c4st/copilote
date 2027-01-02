package fr.rc4st.assistant.organisation

import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val VIDES = (
    "pour avec dans chez sur les des une aux est que qui pas par mais faire fait voir aller prevoir rappel rappeler tache " +
        "rdv rendez vous mon mes son ses ton tes lundi mardi mercredi jeudi vendredi samedi dimanche matin midi soir apres " +
        "demain aujourd repondre reponse envoyer message sms texto appeler appel mail notre votre leur cette ces plus tout " +
        "tous avoir etre sera prendre mettre"
    ).split(" ").toSet()
private val SYNONYMES = mapOf(
    "resto" to "restaurant", "restau" to "restaurant", "anniv" to "anniversaire", "aprem" to "", "dej" to "dejeuner",
    "cine" to "cinema", "docteur" to "medecin", "dr" to "medecin", "tel" to "telephone",
)

private fun mots(s: String) = plat(s).replace(Regex("[^a-z0-9 ]+"), " ").split(Regex("\\s+"))
    .map { SYNONYMES[it] ?: it }.filter { it.length > 2 && it !in VIDES }.toSet()

private fun propres(s: String) = s.split(Regex("\\s+")).drop(1)
    .map { it.trim { c -> !c.isLetterOrDigit() } }
    .filter { it.length > 2 && it.first().isUpperCase() }.map(::plat).toSet()

private val REPONDRE_GROUPE = Regex("""^répondre à\s*[«"“]""", RegexOption.IGNORE_CASE)
private val DEPART = Regex("""^(Départ à|Pars pour)\s""")

private fun exclue(t: Tache) = t.faite || t.categorie == Categorie.MESSAGE || t.recurrence != null || t.titre.isBlank() ||
    REPONDRE_GROUPE.containsMatchIn(t.titre) || DEPART.containsMatchIn(t.titre)

enum class Ressemblance { AUCUNE, PROBABLE, SURE }

fun ressemblance(a: Tache, b: Tache): Ressemblance {
    if (a.id == b.id || a.espace != b.espace || exclue(a) || exclue(b)) return Ressemblance.AUCUNE
    val ecart = if (a.jour != null && b.jour != null) abs(ChronoUnit.DAYS.between(a.jour, b.jour)) else null
    if (a.heure != null && b.heure != null && abs(ChronoUnit.MINUTES.between(a.heure, b.heure)) >= 120) {
        return Ressemblance.AUCUNE
    }
    val x = mots("${a.titre} ${a.lieu}")
    val y = mots("${b.titre} ${b.lieu}")
    val communs = x intersect y
    val nomCommun = propres(a.titre).any { it in y || it in propres(b.titre) } || propres(b.titre).any { it in x }
    val part = communs.size.toDouble() / maxOf(1, minOf(x.size, y.size))
    val fort = communs.size >= 2 && (part >= .5 || nomCommun && part >= .34)
    return when {
        ecart == 0L && fort -> Ressemblance.SURE
        // Deux lignes nées de la même conversation à moins de 48 h.
        a.conversation != null && a.conversation == b.conversation && abs(a.cree - b.cree) < 48 * 3_600_000L &&
            communs.isNotEmpty() && (ecart == null || ecart <= 1) -> Ressemblance.SURE
        ecart == 0L && communs.any { it.length > 3 } || (ecart == null || ecart == 1L) && fort -> Ressemblance.PROBABLE
        else -> Ressemblance.AUCUNE
    }
}

/** [garde] reçoit ce que [autre] avait en plus : rien ne se perd. */
fun absorber(garde: Tache, autre: Tache): Tache {
    val jour = garde.jour ?: autre.jour
    val notes = listOf(garde.note, autre.note).map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
    val deja = mots("${garde.titre} ${notes.joinToString(" ")}")
    if (plat(autre.titre) != plat(garde.titre) && mots(autre.titre).any { it !in deja }) notes += autre.titre
    return garde.copy(
        jour = jour,
        heure = garde.heure ?: autre.heure?.takeIf { autre.jour == null || autre.jour == jour },
        lieu = garde.lieu.ifEmpty { autre.lieu },
        chantier = garde.chantier.ifEmpty { autre.chantier },
        pour = garde.pour ?: autre.pour,
        note = notes.distinct().joinToString(" · ").take(600),
        urgence = maxOf(garde.urgence, autre.urgence),
    )
}
