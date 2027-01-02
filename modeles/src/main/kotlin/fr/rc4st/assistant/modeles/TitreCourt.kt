package fr.rc4st.assistant.modeles

import java.text.Normalizer

/*
 * Un titre venu d'un fichier d'agenda peut contenir toute une réservation : plusieurs lignes, des noms, un
 * numéro. Ce qu'on montre et ce qui part tient en une ligne courte, sans numéro de téléphone.
 */

const val TITRE_COURT = 60

private val TELEPHONE = Regex("(?<![\\p{L}\\d])(\\+|00)?\\d([ .\\-/()]{0,2}\\d){8,13}(?![\\p{L}\\d])")
private const val MOIS =
    "janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre"
private val DATE = Regex(
    "(?i)(\\b(le )?((lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche),? )?\\d{1,2}(er)? ($MOIS)( \\d{4})?" +
        "|\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}/\\d{1,2}(/\\d{2,4})?(?![/\\d]))",
)
private val SEPARATEUR = Regex("\\s+[-–—|/]\\s+|\\s*[|;]\\s*")

fun sansTelephone(s: String): String = TELEPHONE.replace(s, "")

private fun cle(s: String) =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("[^a-z0-9]+"), "")

fun titreCourt(titre: String): String {
    val ligne = titre.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
    // La date d'abord : écrite en chiffres, elle ressemblerait à un numéro.
    val morceaux = ligne.split(SEPARATEUR)
        .map { sansTelephone(DATE.replace(it, "")).replace(Regex("\\s+"), " ").trim(' ', ',', ':', '-', '–', '.') }
        .filter { cle(it).isNotEmpty() }
        .distinctBy(::cle)
    val court = morceaux.joinToString(" - ").ifEmpty { "Rendez-vous" }
    return if (court.length <= TITRE_COURT) court else court.take(TITRE_COURT - 1).trimEnd(' ', '-', ',') + "…"
}
