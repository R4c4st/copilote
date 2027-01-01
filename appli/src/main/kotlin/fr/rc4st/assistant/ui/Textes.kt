package fr.rc4st.assistant.ui

import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.prise.Supposition
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private fun formateur(motif: String) = DateTimeFormatter.ofPattern(motif, Locale.FRANCE)

private fun ici(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone)

private fun ecart(ms: Long, maintenant: Long, zone: ZoneId) =
    ChronoUnit.DAYS.between(ici(maintenant, zone).toLocalDate(), ici(ms, zone).toLocalDate())

fun heureLisible(ms: Long, zone: ZoneId): String {
    val t = ici(ms, zone)
    return if (t.minute == 0) "${t.hour} h" else "%d h %02d".format(t.hour, t.minute)
}

private fun jourLisible(ms: Long, maintenant: Long, zone: ZoneId): String {
    val date = ici(ms, zone)
    val n = ecart(ms, maintenant, zone)
    return when {
        n == 0L -> "aujourd'hui"
        n == 1L -> "demain"
        n == -1L -> "hier"
        n in 2..6 -> formateur("EEEE d").format(date)
        date.year == ici(maintenant, zone).year -> formateur("d MMMM").format(date)
        else -> formateur("d MMMM yyyy").format(date)
    }
}

/** « Demain à 14 h 30 ». */
fun quandLisible(ms: Long, maintenant: Long, zone: ZoneId): String =
    "${jourLisible(ms, maintenant, zone)} à ${heureLisible(ms, zone)}".replaceFirstChar { it.titlecase() }

/** Dans une liste : l'heure pour aujourd'hui, le jour sinon. */
fun quandCourt(ms: Long, maintenant: Long, zone: ZoneId): String {
    val date = ici(ms, zone)
    val n = ecart(ms, maintenant, zone)
    return when {
        n == 0L -> heureLisible(ms, zone)
        n == 1L -> "demain"
        n == -1L -> "hier"
        n in 2..6 -> formateur("EEE d").format(date)
        else -> formateur("d MMM").format(date)
    }
}

/** Lundi à zéro heure. */
fun debutSemaine(maintenant: Long, zone: ZoneId): Long =
    ici(maintenant, zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(zone).toInstant().toEpochMilli()

/** Ce que la lecture d'une date a supposé. */
fun precision(suppositions: Set<Supposition>): String? = when {
    Supposition.DEJA_PASSEE in suppositions -> "C'est déjà passé : rien ne sonnera."
    Supposition.REPORTEE_AU_LENDEMAIN in suppositions -> "L'heure était passée : placé demain."
    Supposition.HEURE_SUPPOSEE in suppositions -> "Heure supposée."
    else -> null
}

/** Sans geste, elle s'endort ; la nuit, beaucoup plus vite. */
fun delaiSommeil(heure: LocalTime): Long =
    if (heure >= LocalTime.of(23, 0) || heure < LocalTime.of(6, 30)) 20_000L else 120_000L

data class Resume(
    /** Nul quand il n'y a rien à dire : c'est l'écran du silence. */
    val titre: String? = null,
    val sousTitre: String? = null,
    val silence: String? = null,
    val pilule: String? = null,
)

/** Les rendez-vous du jour, y compris ceux commencés avant et qui durent encore. */
fun duJour(rdv: List<RendezVous>, maintenant: Long, zone: ZoneId): List<RendezVous> {
    val demain = ici(maintenant, zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return rdv.filter { it.debut < demain }
}

fun resumer(
    flux: Flux,
    rappels: List<Rappel>,
    maintenant: Long,
    zone: ZoneId,
    rdv: List<RendezVous> = emptyList(),
): Resume {
    val duJour = duJour(rdv, maintenant, zone)
    val avance = flux.avance
    val questions = flux.aTrancher.size + flux.autresATrancher.size
    val pilule = when {
        questions == 1 -> "1 chose à trancher"
        questions > 1 -> "$questions choses à trancher"
        !avance.vide || flux.reste.isNotEmpty() || duJour.isNotEmpty() -> "Ma journée"
        flux.plusTard.isNotEmpty() -> "Plus tard"
        flux.remarque != null -> "J'ai remarqué quelque chose"
        else -> null
    }
    val retard = avance.enRetard.size + flux.reste.count { it.prevue != null && it.prevue!! < maintenant }
    // Le prochain, chose ou rendez-vous : l'heure et le titre.
    val prochain = (
        avance.aujourdhui.filter { !it.faite && it.prevue != null && it.prevue!! >= maintenant }
            .map { it.prevue!! to it.titre } +
            duJour.filter { !it.journee && it.debut >= maintenant }.map { it.debut to it.titre }
        ).minByOrNull { it.first }
    val journee = duJour.firstOrNull { it.journee }
    val ouvert = avance.sansDate.isNotEmpty() || questions > 0
    return when {
        retard > 0 -> Resume(
            titre = if (retard == 1) "Une chose\nattend encore." else "$retard choses\nattendent encore.",
            sousTitre = prochain?.let { "Ensuite, à ${heureLisible(it.first, zone)} : ${it.second}." },
            pilule = pilule,
        )
        prochain != null -> Resume(
            titre = "Jusqu'à ${heureLisible(prochain.first, zone)},\nrien ne presse.",
            sousTitre = "Après : ${prochain.second}.",
            pilule = pilule,
        )
        ouvert || journee != null -> Resume(
            titre = "Rien ne presse\naujourd'hui.",
            sousTitre = journee?.let { "Toute la journée : ${it.titre}." },
            pilule = pilule,
        )
        else -> {
            val suivant = (
                rappels.filter { it.prevue >= maintenant }.map { it.prevue to true } +
                    rdv.filter { it.debut >= maintenant }.map { it.debut to !it.journee }
                ).minByOrNull { it.first }
            Resume(
                silence = suivant?.let { (quand, aUneHeure) ->
                    val jour = jourLisible(quand, maintenant, zone)
                    val lien = if (jour.first().isDigit()) "au " else ""
                    val heure = if (aUneHeure) ", ${heureLisible(quand, zone)}" else ""
                    "Rien d'ici $lien$jour$heure."
                } ?: "Rien de prévu.",
                pilule = pilule,
            )
        }
    }
}

enum class ChoixDate(val libelle: String) {
    CE_SOIR("Ce soir"),
    DEMAIN("Demain"),
    LUNDI("Lundi"),
    CHOISIR("Choisir"),
    SANS_DATE("Sans date"),
}

/** Nul pour les choix qui n'ont pas d'instant, ou « ce soir » déjà passé. */
fun instantDe(choix: ChoixDate, maintenant: Long, zone: ZoneId): Long? {
    val aujourdhui: LocalDate = ici(maintenant, zone).toLocalDate()
    fun a(jour: LocalDate, heure: Int) =
        ZonedDateTime.of(jour, LocalTime.of(heure, 0), zone).toInstant().toEpochMilli()
    return when (choix) {
        ChoixDate.CE_SOIR -> a(aujourdhui, 19).takeIf { it > maintenant }
        ChoixDate.DEMAIN -> a(aujourdhui.plusDays(1), 9)
        ChoixDate.LUNDI -> a(aujourdhui.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), 9)
        ChoixDate.CHOISIR, ChoixDate.SANS_DATE -> null
    }
}
