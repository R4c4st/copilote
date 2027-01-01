package fr.rc4st.assistant.prise

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Ce que l'analyseur a dû supposer, à montrer à l'utilisateur. */
enum class Supposition {
    /** Aucune heure précise n'était dite. */
    HEURE_SUPPOSEE,

    /** L'heure était passée et aucun jour n'était dit : placée demain. */
    REPORTEE_AU_LENDEMAIN,

    /** Le jour était dit et l'instant est déjà passé. */
    DEJA_PASSEE,
}

data class Analyse(
    val titre: String,
    val prevue: Long?,
    val suppositions: Set<Supposition> = emptySet(),
)

/**
 * Lit une phrase française, sans IA ni réseau.
 * Au moindre doute, la phrase entière reste le titre.
 */
fun analyser(phrase: String, maintenant: Long, zone: ZoneId): Analyse {
    val entiere = phrase.trim().replace(Regex("\\s+"), " ")
    val ici = Instant.ofEpochMilli(maintenant).atZone(zone)
    val bas0 = minuscules(entiere)
    val amorce = AMORCE.find(bas0) ?: ORDRE_DE_NOTER.find(bas0)
    val apres = if (amorce != null) entiere.substring(amorce.range.last + 1).trim() else entiere
    // « Note » tout seul reste ce qu'on a dit.
    val corps = apres.ifEmpty { entiere }
    val sansDate = Analyse(titreDe(corps, emptyList(), amorce != null) ?: majuscule(corps), null)

    val bas = minuscules(corps)
    if (NON_COMPRIS.containsMatchIn(bas)) return sansDate
    val lecture = Lecture(bas, ici.toLocalDate())
    if (!lecture.lire()) return sansDate
    val resultat = resoudre(lecture, ici) ?: return sansDate

    return Analyse(
        titre = titreDe(corps, lecture.aRetirer, amorce != null) ?: majuscule(entiere),
        prevue = resultat.first.toInstant().toEpochMilli(),
        suppositions = resultat.second,
    )
}

private enum class Moment(val heure: LocalTime) {
    MATIN(LocalTime.of(9, 0)),
    APRES_MIDI(LocalTime.of(15, 0)),
    SOIR(LocalTime.of(19, 0)),
}

private class Heure(val valeur: LocalTime, val finDeJournee: Boolean = false)

private enum class Mode { RETIRER, GARDER, IGNORER }

// Mêmes positions que le texte d'origine : caractère par caractère.
private fun minuscules(s: String): String =
    String(CharArray(s.length) { s[it].lowercaseChar().let { c -> if (c == '’') '\'' else c } })

private const val AVANT = "(?<![\\p{L}\\p{N}'’/-])"
private const val APRES = "(?![\\p{L}\\p{N}/-])"

private fun motif(corps: String) = Regex("$AVANT(?:$corps)$APRES")

private val AMORCE = Regex(
    "^(?:rappelle[ -]moi|rappelez[ -]moi|fais[ -]moi penser(?: à)?|pense à me rappeler)(?![\\p{L}-])\\s*",
)

/** « Note que… », « il faut que je pense à… » : l'ordre de noter n'a rien à faire dans le titre. */
private val ORDRE_DE_NOTER = Regex(
    "^(?:(?:euh|alors|ok|bon|dis|alma|stp)[ ,]+)*(?:tu (?:peux|veux) )?(?:" +
        // « Note de frais » et « note de Paul » sont des choses, pas des ordres.
        "(?:note|notez|noter)(?:[ -]moi)?(?: bien)?(?:(?: ?:| que| qu'| de (?=\\p{L}+(?:er|ir|re)(?!\\p{L})))|(?<!noter)(?! de | d'))|" +
        "ajoute(?:[ -]moi)?(?: ?:| que)?|" +
        "mets[ -]moi|" +
        "mets(?= que | un rendez-vous| un rappel| dans (?:l'agenda|mon agenda|ma liste)| (?!de |du |d'|la |le |les |l'|des |un |une |au |aux |à |en |sur |\\d))|" +
        "(?:il )?(?:faut|faudrait|faudra) (?:pas oublier (?:de |d')|que je pense (?:à |au |aux )?)|" +
        "(?:n'|ne )?oublie pas (?:de |d'|que |qu')|" +
        "(?:pense|penser|pensez) (?:à |au |aux )" +
        ")(?: (?:dans|à) (?:l'agenda|mon agenda|ma liste))?" +
        "(?: (?:un )?(?:rendez-vous|rappel)(?: pour| de| :)(?![\\p{L}]))?" +
        "(?: j'ai(?: un| une|(?= rendez-vous)))?(?:(?<![\\p{L}-])|(?![\\p{L}-]))[ :,]*",
)

// Répétitions et tournures non comprises : on ne date rien.
private val NON_COMPRIS =
    motif("tous les|toutes les|chaque|en huit|en quinze|sur deux|semaine prochaine|mois prochain")

internal val NOMBRES = mapOf(
    "un" to 1, "une" to 1, "deux" to 2, "trois" to 3, "quatre" to 4, "cinq" to 5, "six" to 6,
    "sept" to 7, "huit" to 8, "neuf" to 9, "dix" to 10, "onze" to 11, "douze" to 12,
    "treize" to 13, "quatorze" to 14, "quinze" to 15, "vingt" to 20, "trente" to 30,
    "quarante" to 40, "quarante-cinq" to 45,
)
private val NOMBRE = "\\d{1,3}|" + NOMBRES.keys.sortedByDescending { it.length }.joinToString("|")
private fun nombre(s: String): Int = s.toIntOrNull() ?: NOMBRES.getValue(s)

private val MOIS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)
private val JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
private val JOUR_SEMAINE = JOURS.joinToString("|")

private const val PARTIE = "matin|après[- ]midi|soir"

private val DANS = motif(
    "dans (?:(une demi[- ]heure)|(un quart d'heure)|(trois quarts d'heure)|" +
        "($NOMBRE) ?(minutes?|mins?|mn|heures?|h|jours?|semaines?)(?: ?(et demie?|\\d{2}))?)",
)
private val CE_MOMENT = motif("(ce matin|cet après[- ]midi|ce soir)")
private val RELATIF = motif("(aujourd'hui|après[- ]demain|demain)(?: ($PARTIE))?")
private val SEMAINE = motif(
    "($JOUR_SEMAINE)(?: (prochain|dernier))?(?: (\\d{1,2}|1er)(?: (${MOIS.joinToString("|")})(?: (\\d{4}))?)?)?" +
        "(?: ($PARTIE))?",
)
private val DATE_MOIS = motif(
    "(?:le |au )(\\d{1,2}|1er|premier) (${MOIS.joinToString("|")})(?: (\\d{4}))?(?: ($PARTIE))?",
)
private val DATE_CHIFFRES = motif("(?:le |au )(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?")
private val QUANTIEME = motif("le (\\d{1,2}|1er)(?: ($PARTIE))?")

private const val H = "(?:(\\d{1,2}) ?(?:heures?|h)(?![\\p{L}]) ?(\\d{2})?|(\\d{1,2}):(\\d{2})|(midi|minuit))" +
    "(?: (et demie?|et quart|moins le quart))?(?: (du matin|du soir|de l'après[- ]midi))?"
private val PLAGE = motif(
    "(?:de |entre )(\\d{1,2})(?: ?(?:heures?|h) ?(\\d{2})?)? (?:à|et) (\\d{1,2}) ?(?:heures?|h) ?(\\d{2})?",
)
private val PLAGE_TIRET = motif("(\\d{1,2}) ?h ?(\\d{2})? ?- ?(\\d{1,2}) ?h ?(\\d{2})?")
private val HEURE = motif("(?:(à|vers|pour|dès|ce) )?$H")

private val NOM_AVANT = Regex("(?:^|[ '])(?:de|du|d')$")
private val BORNE_AVANT = Regex("(?:^| )(?:avant|après|jusqu'à|jusqu'au|d'ici(?: à)?|à partir (?:de|du)|pour|dès)$")
private val PASSE_AVANT = Regex("(?:^| )depuis(?: le)?$")
private val DUREE_AVANT = Regex("(?:^| )(?:pendant|durant|durée(?: de)?|en)$")
private val SUITE_DATE = Regex(
    "^(?:$|[,.;!?]| à (?:\\d|midi|minuit)| (?:à|vers) \\d| (?:matin|soir)| \\d{1,2} ?(?:h(?![\\p{L}])|heures|:))",
)
private val INFINITIF = Regex("^,? (?!hier)[\\p{L}]{2,}(?:er|ir|re)(?![\\p{L}])")
private val ARTICLE_AVANT = Regex("(?:^| )(?:le|la|les|un|une|du|au)$")
private val NUMERO_AVANT = Regex("(?:^| )(?:appeler|rappeler|composer|contacter|faire|au|numéro)$")

private class Lecture(val bas: String, val aujourdhui: LocalDate) {
    val jours = mutableListOf<LocalDate>()
    val heures = mutableListOf<Heure>()
    var moment: Moment? = null
    var delaiMinutes: Long? = null
    val aRetirer = mutableListOf<IntRange>()
    private val pris = mutableListOf<IntRange>()
    private var doute = false

    fun lire(): Boolean {
        plages()
        delais()
        chercher(CE_MOMENT) { m, mode ->
            val t = m.groupValues[1]
            jour(aujourdhui, mode)
            poserMoment(if (t.endsWith("matin")) "matin" else if (t.endsWith("soir")) "soir" else "après-midi")
        }
        chercher(RELATIF) { m, mode ->
            val ecart = when {
                m.groupValues[1] == "aujourd'hui" -> 0L
                m.groupValues[1] == "demain" -> 1L
                else -> 2L
            }
            jour(aujourdhui.plusDays(ecart), mode)
            poserMoment(m.groupValues[2])
        }
        dates()
        heuresSimples()
        if (jours.distinct().size > 1 || heures.size > 1) doute = true
        if (delaiMinutes != null && (jours.isNotEmpty() || heures.isNotEmpty())) doute = true
        return !doute && (delaiMinutes != null || jours.isNotEmpty() || heures.isNotEmpty())
    }

    private fun libre(r: IntRange) = pris.none { it.first <= r.last && r.first <= it.last }

    private fun avant(m: MatchResult) = bas.substring(0, m.range.first).trimEnd()
    private fun apres(m: MatchResult) = bas.substring(m.range.last + 1)

    private fun modeDe(m: MatchResult): Mode {
        val a = avant(m)
        return when {
            PASSE_AVANT.containsMatchIn(a) -> Mode.IGNORER
            BORNE_AVANT.containsMatchIn(a) -> Mode.GARDER
            NOM_AVANT.containsMatchIn(a) -> Mode.IGNORER
            else -> Mode.RETIRER
        }
    }

    private fun chercher(re: Regex, action: (MatchResult, Mode) -> Unit) {
        for (m in re.findAll(bas)) {
            if (!libre(m.range)) continue
            pris += m.range
            val mode = modeDe(m)
            if (mode == Mode.IGNORER) {
                doute = true
                continue
            }
            if (mode == Mode.RETIRER) aRetirer += m.range
            action(m, mode)
        }
    }

    private fun jour(d: LocalDate, mode: Mode) {
        if (mode != Mode.IGNORER) jours += d
    }

    private fun poserMoment(t: String) {
        val nouveau = when {
            t.isEmpty() -> return
            t == "matin" -> Moment.MATIN
            t == "soir" -> Moment.SOIR
            else -> Moment.APRES_MIDI
        }
        if (moment != null && moment != nouveau) doute = true
        moment = nouveau
    }

    private fun plages() {
        for (m in PLAGE.findAll(bas) + PLAGE_TIRET.findAll(bas)) {
            if (!libre(m.range)) continue
            val h = m.groupValues[1].toInt()
            val mn = m.groupValues[2].ifEmpty { "0" }.toInt()
            if (h > 23 || mn > 59 || m.groupValues[3].toInt() > 23) continue
            pris += m.range
            // La plage reste dans le titre : elle dit aussi quand cela finit.
            heures += Heure(LocalTime.of(h, mn))
        }
    }

    private fun delais() {
        for (m in DANS.findAll(bas)) {
            if (!libre(m.range)) continue
            pris += m.range
            val g = m.groupValues
            val unite = g[5]
            if (unite.startsWith("jour") || unite.startsWith("semaine")) {
                val n = nombre(g[4]).toLong()
                jours += aujourdhui.plusDays(if (unite.startsWith("jour")) n else 7 * n)
            } else {
                val minutes = when {
                    g[1].isNotEmpty() -> 30L
                    g[2].isNotEmpty() -> 15L
                    g[3].isNotEmpty() -> 45L
                    unite.startsWith("h") -> nombre(g[4]) * 60L +
                        if (g[6].startsWith("et")) 30 else g[6].ifEmpty { "0" }.toInt()
                    else -> nombre(g[4]).toLong()
                }
                if (delaiMinutes != null) doute = true
                delaiMinutes = minutes
            }
            aRetirer += m.range
        }
    }

    private fun dates() {
        chercher(SEMAINE) { m, mode ->
            val g = m.groupValues
            // « le lundi » veut dire chaque lundi.
            val article = avant(m).let { it == "le" || it.endsWith(" le") }
            if (g[2] == "dernier" || (article && g[3].isEmpty())) {
                annuler(m)
                return@chercher
            }
            if (article && mode == Mode.RETIRER) elargir(m, "le ")
            val voulu = DayOfWeek.of(JOURS.indexOf(g[1]) + 1)
            val date = if (g[3].isEmpty()) {
                aujourdhui.with(TemporalAdjusters.next(voulu))
            } else {
                dateDe(g[3], g[4], g[5])?.takeIf { it.dayOfWeek == voulu }
            }
            if (date == null) annuler(m) else jours += date
            poserMoment(g[6])
        }
        chercher(DATE_MOIS) { m, _ ->
            val g = m.groupValues
            val date = dateDe(g[1], g[2], g[3])
            if (date == null) annuler(m) else jours += date
            poserMoment(g[4])
        }
        chercher(DATE_CHIFFRES) { m, _ ->
            val g = m.groupValues
            val mois = g[2].toInt()
            val date = if (mois in 1..12) dateDe(g[1], MOIS[mois - 1], g[3]) else null
            if (date == null) annuler(m) else jours += date
        }
        for (m in QUANTIEME.findAll(bas)) {
            if (!libre(m.range) || !quantiemeSur(m)) continue
            pris += m.range
            val mode = modeDe(m)
            val date = dateDe(m.groupValues[1], "", "")
            if (mode == Mode.IGNORER || date == null) {
                doute = true
                continue
            }
            if (mode == Mode.RETIRER) aRetirer += m.range
            jours += date
            poserMoment(m.groupValues[2])
        }
    }

    // « le 12 » n'est une date que si rien n'en fait un numéro.
    private fun quantiemeSur(m: MatchResult): Boolean {
        val a = avant(m)
        val s = apres(m)
        if (NUMERO_AVANT.containsMatchIn(a)) return false
        if (m.groupValues[2].isNotEmpty() || BORNE_AVANT.containsMatchIn(a)) {
            return SUITE_DATE.containsMatchIn(s) || INFINITIF.containsMatchIn(s)
        }
        if (SUITE_DATE.containsMatchIn(s)) return true
        return a.isEmpty() && INFINITIF.containsMatchIn(s)
    }

    private fun annuler(m: MatchResult) {
        aRetirer.remove(m.range)
        doute = true
    }

    private fun elargir(m: MatchResult, mot: String) {
        val debut = m.range.first - mot.length
        if (debut >= 0 && aRetirer.remove(m.range)) aRetirer += debut..m.range.last
    }

    private fun dateDe(jour: String, mois: String, annee: String): LocalDate? {
        val j = if (jour == "1er" || jour == "premier") 1 else jour.toInt()
        if (j !in 1..31) return null
        return try {
            if (mois.isEmpty()) {
                // Prochain mois qui possède ce quantième.
                generateSequence(YearMonth.from(aujourdhui)) { it.plusMonths(1) }
                    .take(13)
                    .filter { it.isValidDay(j) }
                    .map { it.atDay(j) }
                    .first { !it.isBefore(aujourdhui) }
            } else {
                val m = MOIS.indexOf(mois) + 1
                if (annee.isNotEmpty()) {
                    LocalDate.of(annee.toInt(), m, j)
                } else {
                    val cette = LocalDate.of(aujourdhui.year, m, j)
                    if (cette.isBefore(aujourdhui)) LocalDate.of(aujourdhui.year + 1, m, j) else cette
                }
            }
        } catch (e: DateTimeException) {
            null
        }
    }

    private fun heuresSimples() {
        for (m in HEURE.findAll(bas)) {
            if (!libre(m.range)) continue
            val g = m.groupValues
            val prep = g[1]
            val mot = g[6]
            val a = avant(m)
            if (DUREE_AVANT.containsMatchIn(a)) continue
            // « regarder le 20h » : un nom, pas une heure.
            if (prep.isEmpty() && ARTICLE_AVANT.containsMatchIn(a)) continue
            val colleAUnJour = pris.any { r ->
                (r.last < m.range.first && bas.substring(r.last + 1, m.range.first).isBlank()) ||
                    (r.first > m.range.last && bas.substring(m.range.last + 1, r.first).isBlank())
            }
            val enContexte = prep.isNotEmpty() || colleAUnJour || BORNE_AVANT.containsMatchIn(a)
            val heure: Heure
            if (mot.isNotEmpty()) {
                // « Minuit à Paris » est un titre : il faut un indice.
                if (!enContexte && a.isNotEmpty() && apres(m).isNotBlank()) continue
                heure = composer(if (mot == "midi") 12 else 0, 0, g[7], mot == "minuit") ?: continue
            } else {
                val deuxPoints = g[4].isNotEmpty()
                val h = (if (deuxPoints) g[4] else g[2]).toInt()
                val mn = (if (deuxPoints) g[5] else g[3]).ifEmpty { "0" }.toInt()
                val enLettres = !deuxPoints && m.value.contains("heure")
                val precise = deuxPoints || g[3].isNotEmpty() || g[7].isNotEmpty()
                // Sans indice, « 2 heures de sport » ou « courir 1h » sont des durées.
                if (!enContexte && !precise && (enLettres || h < 6)) continue
                if (!enContexte && apres(m).startsWith(" de ")) continue
                if (h > 23 || mn > 59) {
                    doute = true
                    continue
                }
                heure = composer(h, mn, g[7], false) ?: continue
            }
            pris += m.range
            if (g[8].isNotEmpty()) poserMoment(g[8].substringAfter(' ').removePrefix("l'"))
            val mode = when {
                PASSE_AVANT.containsMatchIn(a) -> Mode.IGNORER
                prep == "pour" || prep == "dès" -> Mode.GARDER
                BORNE_AVANT.containsMatchIn(a) -> Mode.GARDER
                NOM_AVANT.containsMatchIn(a) -> Mode.IGNORER
                else -> Mode.RETIRER
            }
            if (mode == Mode.IGNORER) {
                doute = true
                continue
            }
            if (mode == Mode.RETIRER) aRetirer += m.range
            if (prep == "ce") jours += aujourdhui
            heures += heure
        }
    }

    private fun composer(h: Int, mn: Int, fraction: String, minuit: Boolean): Heure? {
        var t = LocalTime.of(h, mn)
        t = when {
            fraction.startsWith("et demi") -> t.plusMinutes(30)
            fraction == "et quart" -> t.plusMinutes(15)
            fraction.startsWith("moins") -> t.minusMinutes(15)
            else -> t
        }
        return Heure(t, minuit && fraction.isEmpty())
    }
}

private fun resoudre(l: Lecture, ici: ZonedDateTime): Pair<ZonedDateTime, Set<Supposition>>? {
    l.delaiMinutes?.let { return ici.plusMinutes(it) to emptySet() }

    val dit = l.jours.firstOrNull()
    val moment = l.moment
    var heure = l.heures.firstOrNull()?.valeur
    val minuit = l.heures.firstOrNull()?.finDeJournee == true
    val suppositions = mutableSetOf<Supposition>()

    if (heure == null) {
        heure = moment?.heure ?: Moment.MATIN.heure
        // « demain matin » reste une approximation : on le signale aussi.
        suppositions += Supposition.HEURE_SUPPOSEE
    } else if ((moment == Moment.SOIR || moment == Moment.APRES_MIDI) && heure.hour in 1..11) {
        heure = heure.plusHours(12)
    }

    var date = dit ?: ici.toLocalDate()
    // Minuit, c'est la fin du jour dit, ou de celui-ci.
    if (minuit) date = date.plusDays(1)

    var quand = ZonedDateTime.of(date, heure, ici.zone)
    if (!quand.isAfter(ici)) {
        if (dit == null) {
            quand = ZonedDateTime.of(date.plusDays(1), heure, ici.zone)
            suppositions += Supposition.REPORTEE_AU_LENDEMAIN
        } else {
            suppositions += Supposition.DEJA_PASSEE
        }
    }
    return quand to suppositions
}

private val BORDS = charArrayOf(' ', ',', ';', ':', '-', '.')
private val MOTS_VIDES = setOf("", "à", "le", "au", "de", "du", "d'", "pour", "vers", "et", "que")

private fun titreDe(corps: String, retraits: List<IntRange>, amorce: Boolean): String? {
    val b = StringBuilder(corps)
    for (r in retraits.sortedByDescending { it.first }) b.replace(r.first, r.last + 1, " ")
    var t = b.toString()
        .replace(Regex("\\s+"), " ")
        .replace(Regex(" ([,.])"), "$1")
        .replace(Regex(",(?: ?,)+"), ",")
        .trim(*BORDS)
    if (amorce) t = t.replace(Regex("^(?:de |d'|d’)", RegexOption.IGNORE_CASE), "")
    if (minuscules(t).trim(*BORDS) in MOTS_VIDES) return null
    return majuscule(t)
}

private fun majuscule(s: String) = s.replaceFirstChar { it.titlecase() }
