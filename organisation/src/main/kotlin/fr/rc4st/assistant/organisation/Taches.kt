package fr.rc4st.assistant.organisation

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private val RECURRENCES = listOf(
    Recurrence.JOUR to Regex("""\b(tous les jours|chaque jour|quotidien\w*|tous les soirs|tous les matins)\b"""),
    Recurrence.OUVRE to Regex("""\b(en semaine|du lundi au vendredi|jours ouvres|chaque jour ouvre)\b"""),
    Recurrence.SEMAINE to Regex(
        """\b(toutes les semaines|chaque semaine|hebdo\w*|tous les (lundis|mardis|mercredis|jeudis|vendredis|samedis|dimanches)|chaque (lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche))\b""",
    ),
    Recurrence.MOIS to Regex("""\b(tous les mois|chaque mois|mensuel\w*|de chaque mois|de tous les mois)\b"""),
    Recurrence.AN to Regex("""\b(tous les ans|chaque annee|annuel\w*)\b"""),
)

fun lireRecurrence(phrase: String): Recurrence? {
    val n = plat(phrase)
    return RECURRENCES.firstOrNull { it.second.containsMatchIn(n) }?.first
}

/** L'occurrence suivante, jamais dans le passé. */
fun prochaine(t: Tache, aujourdhui: LocalDate): LocalDate? {
    val r = t.recurrence ?: return null
    val depart = t.jour ?: aujourdhui
    val quantieme = t.quantieme ?: depart.dayOfMonth
    var d = depart
    var annees = 0L
    do {
        d = when (r) {
            Recurrence.JOUR -> d.plusDays(1)
            Recurrence.OUVRE -> generateSequence(d.plusDays(1)) { it.plusDays(1) }
                .first { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }
            Recurrence.SEMAINE -> d.plusWeeks(1)
            Recurrence.MOIS -> d.withDayOfMonth(1).plusMonths(1).let { it.withDayOfMonth(minOf(quantieme, it.lengthOfMonth())) }
            // Depuis le départ : un 29 février revient les années bissextiles.
            Recurrence.AN -> depart.plusYears(++annees)
        }
    } while (d.isBefore(aujourdhui))
    return d
}

enum class Moment { MAINTENANT, MATIN, APRES_MIDI, SOIR, AUJOURDHUI, DEMAIN, SEMAINE, PLUS_LOIN, CONFIE }

fun moment(t: Tache, at: Long, zone: ZoneId): Moment {
    if (t.confiee) return Moment.CONFIE
    val auj = at.jour(zone)
    val j = t.jour
    return when {
        j == null -> when {
            t.urgence >= 3 -> Moment.MAINTENANT
            t.urgence == 2 -> Moment.SEMAINE
            else -> Moment.PLUS_LOIN
        }
        j.isBefore(auj) -> Moment.MAINTENANT
        j == auj -> {
            val h = t.heure
            when {
                h == null -> if (t.urgence >= 3) Moment.MAINTENANT else Moment.AUJOURDHUI
                !h.isAfter(at.heure(zone).withSecond(0).withNano(0)) -> Moment.MAINTENANT
                h.hour < 12 -> Moment.MATIN
                h.hour < 17 -> Moment.APRES_MIDI
                else -> Moment.SOIR
            }
        }
        j == auj.plusDays(1) -> Moment.DEMAIN
        !j.isAfter(auj.plusDays(6)) -> Moment.SEMAINE
        else -> Moment.PLUS_LOIN
    }
}

enum class Report { DANS_UNE_HEURE, CET_APRES_MIDI, CE_SOIR, DEMAIN_MATIN, DEMAIN_APRES_MIDI, LUNDI, DEUX_SEMAINES, SANS_DATE }

/** Les reports proposés à cette heure. */
fun reports(at: Long, zone: ZoneId): List<Report> {
    val h = at.heure(zone).hour
    return Report.entries.filter { (it != Report.CET_APRES_MIDI || h < 13) && (it != Report.CE_SOIR || h < 17) }
}

fun reporter(t: Tache, r: Report, at: Long, zone: ZoneId): Tache {
    val auj = at.jour(zone)
    fun a(jour: LocalDate?, heure: LocalTime?, urgence: Int = t.urgence) =
        t.copy(jour = jour, heure = heure, urgence = urgence, reports = t.reports + 1, libre = false, glisseDe = null)
    val adoucie = minOf(t.urgence, 2)
    return when (r) {
        Report.DANS_UNE_HEURE -> {
            val d = at + 3_600_000
            val h = d.heure(zone)
            a(d.jour(zone), LocalTime.of(h.hour, if (h.minute < 30) 0 else 30))
        }
        Report.CET_APRES_MIDI -> a(auj, LocalTime.of(14, 0))
        Report.CE_SOIR -> a(auj, LocalTime.of(17, 30))
        Report.DEMAIN_MATIN -> a(auj.plusDays(1), LocalTime.of(9, 0))
        Report.DEMAIN_APRES_MIDI -> a(auj.plusDays(1), LocalTime.of(14, 0))
        Report.LUNDI -> a(auj.plusDays(8L - auj.dayOfWeek.value), LocalTime.of(9, 0), adoucie)
        Report.DEUX_SEMAINES -> a(auj.plusDays(14), null, adoucie)
        Report.SANS_DATE -> a(null, null, 1)
    }
}

private val APPEL_SUIVI = Regex("""\b(appeler|rappeler|joindre|telephoner)\b""")
private val COMPTE_RENDU = Regex("""\b(compte rendu|retour de|faire le point|point avec)\b""")

/** Tâche confiée : le seul rappel, pour avoir le retour du technicien. */
fun rappelDeSuivi(t: Tache, at: Long, zone: ZoneId): Long? {
    val jour = t.jour ?: return null
    if (!t.confiee) return null
    val quand = t.fin?.let { instant(jour, it, zone) } ?: run {
        val titre = plat(t.titre)
        val nom = plat(t.pour!!).substringBefore(' ')
        val dejaLeSuivi = nom in titre && APPEL_SUIVI.containsMatchIn(titre) || COMPTE_RENDU.containsMatchIn(titre)
        t.heure?.let { instant(jour, it, zone) + if (dejaLeSuivi) 0 else 2 * 3_600_000 }
            ?: instant(jour, LocalTime.of(17, 0), zone)
    }
    return quand.takeIf { it > at }
}
