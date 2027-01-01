package fr.rc4st.assistant.prise

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Ce qui va à l'Horloge du téléphone au lieu d'être noté. */
sealed interface Commande {
    data class Reveil(val quand: Long) : Commande
    data class Minuteur(val secondes: Int, val libelle: String = "") : Commande
}

private const val METS = "(?:(?:mets|met|mettez|mettre|programme|programmez|règle|réglez|crée|lance|lancez|démarre|ajoute)" +
    "(?:[ -]moi)? (?:un |une |le |l')?)?"
private val REVEIL = Regex("^(?:réveille[ -]moi|réveillez[ -]moi|$METS(?:réveil|alarme))(?![\\p{L}-]) ?(.*)$")
private val MINUTEUR = Regex("^$METS(?:minuteur|minuterie|timer|compte à rebours)(?![\\p{L}-]) ?(?:de |d'|pour |sur )?(.*)$")
private val POLITESSE = Regex(",? (?:s'il (?:te|vous) pla[iî]t|stp|svp|merci)$")

private val LETTRES = NOMBRES.keys.sortedByDescending { it.length }.joinToString("|")
private val N = "\\d{1,3}|" + NOMBRES.keys.sortedByDescending { it.length }.joinToString("|")
private fun n(s: String) = s.toIntOrNull() ?: NOMBRES.getValue(s)

private val DUREE = Regex(
    "^(?:(une demi[- ]heure)|(un quart d'heure)|(trois quarts d'heure)|" +
        "(?:($N) ?(?:heures?|h)(?: ?(?:et )?(demie?|quart|(?:$N)(?: ?(?:minutes?|mins?|mn))?))?)|" +
        "(?:($N) ?(?:minutes?|mins?|mn)(?: ?(?:et )?(demie?|(?:$N)(?: ?(?:secondes?|sec|s))?))?)|" +
        "(?:($N) ?(?:secondes?|sec|s)))(?![\\p{L}\\p{N}])(?: pour (.+))?$",
)

private val MOIS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)
private val JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

private val JOUR = "(?:(aujourd'hui|après[- ]demain|demain|ce soir|ce matin|cet après[- ]midi)|(${JOURS.joinToString("|")})(?: prochain)?|" +
    "le (\\d{1,2}|1er) (${MOIS.joinToString("|")}))(?: (matin|soir|après[- ]midi))?"
private val HEURE = "(?:(\\d{1,2}) ?(?:heures?|h|:) ?(\\d{2})?|(midi|minuit)|(?<=à )(\\d{1,2}))(?![\\p{L}\\p{N}])" +
    "(?: (et demie?|et quart|moins le quart))?(?: (du matin|du soir|de l'après[- ]midi))?"
private val JOUR_PUIS_HEURE = Regex("^(?:(?:pour |à )?$JOUR ?)?(?:(?:à|pour|vers) )?$HEURE$")
private val HEURE_PUIS_JOUR = Regex("^(?:(?:à|pour|vers) )?$HEURE(?: (?:pour )?$JOUR)?$")
private val DANS = Regex("^dans (.+)$")

/**
 * Une demande de réveil ou de minuteur, seulement si la phrase entière en est une.
 * Au moindre mot en trop, nul : c'est une chose à noter.
 */
fun commandeHorloge(phrase: String, maintenant: Long, zone: ZoneId): Commande? {
    val bas = phrase.lowercase().replace('’', '\'').replace(Regex("\\s+"), " ").trim()
        .trimEnd('.', '!', ' ').replace(POLITESSE, "")
    MINUTEUR.find(bas)?.let { m ->
        val (secondes, libelle) = duree(m.groupValues[1]) ?: return null
        return Commande.Minuteur(secondes, libelle)
    }
    val reste = REVEIL.find(bas)?.groupValues?.get(1) ?: return null
    val ici = Instant.ofEpochMilli(maintenant).atZone(zone)
    DANS.find(reste)?.let { m ->
        val (secondes, libelle) = duree(m.groupValues[1]) ?: return null
        if (libelle.isNotEmpty()) return null
        return Commande.Reveil(ici.plusSeconds(secondes.toLong()).withSecond(0).withNano(0).toInstant().toEpochMilli())
    }
    return instant(reste, ici)?.let(Commande::Reveil)
}

private val SEULE = Regex(
    "^(?:(?:euh|alors|ah|oh|disons|bah)[ ,]+)*(?:(?:à|vers|pour|plutôt) )?(?:(?:à|vers) )?" +
        "(?:(\\d{1,2}|$LETTRES) ?(?:heures?|h|:) ?(\\d{2})?|(midi|minuit))" +
        "(?: (et demie?|et quart|moins le quart))?(?: (du matin|du soir|de l'après[- ]midi))?$",
)

/** « 14 h », « vers deux heures et demie » : la réponse à « À quelle heure ? ». Nul si la phrase dit autre chose. */
fun heureSeule(phrase: String): LocalTime? {
    val bas = phrase.lowercase().replace('’', '\'').replace(Regex("\\s+"), " ").trim()
        .trimEnd('.', '!', ' ').replace(POLITESSE, "")
    val g = SEULE.find(bas)?.groupValues ?: return null
    var h = when (g[3]) {
        "midi" -> 12
        "minuit" -> 0
        else -> g[1].toIntOrNull() ?: NOMBRES[g[1]] ?: return null
    }
    val mn = g[2].ifEmpty { "0" }.toInt()
    if (h > 23 || mn > 59) return null
    // Un rendez-vous « à deux heures » est l'après-midi ; le matin se dit.
    if (("soir" in g[5] || "midi" in g[5]) && h in 1..11 || g[5].isEmpty() && h in 1..6) h += 12
    val t = LocalTime.of(h, mn)
    return when {
        g[4].startsWith("et demi") -> t.plusMinutes(30)
        g[4] == "et quart" -> t.plusMinutes(15)
        g[4].startsWith("moins") -> t.minusMinutes(15)
        else -> t
    }
}

private fun duree(texte: String): Pair<Int, String>? {
    val g = DUREE.find(texte)?.groupValues ?: return null
    fun suite(s: String, demi: Int): Int = when {
        s.isEmpty() -> 0
        s.startsWith("demi") -> demi
        s == "quart" -> demi / 2
        else -> n(s.takeWhile { it != ' ' }.let { m -> if (m.first().isDigit()) m.takeWhile(Char::isDigit) else m })
    }
    val secondes = when {
        g[1].isNotEmpty() -> 1800
        g[2].isNotEmpty() -> 900
        g[3].isNotEmpty() -> 2700
        g[4].isNotEmpty() -> n(g[4]) * 3600 + suite(g[5], 30) * 60
        g[6].isNotEmpty() -> n(g[6]) * 60 + suite(g[7], 30)
        else -> n(g[8])
    }
    return (secondes to g[9]).takeIf { secondes in 1..86_400 }
}

private fun instant(texte: String, ici: ZonedDateTime): Long? {
    val avant = JOUR_PUIS_HEURE.find(texte)
    val g = (avant ?: HEURE_PUIS_JOUR.find(texte))?.groupValues?.drop(1) ?: return null
    val jour = if (avant != null) g.subList(0, 5) else g.subList(6, 11)
    val heure = if (avant != null) g.subList(5, 11) else g.subList(0, 6)
    val (mot, semaine, quantieme, mois, moment) = jour

    val h = when {
        heure[2] == "midi" -> 12
        heure[2] == "minuit" -> 0
        else -> heure[0].ifEmpty { heure[3] }.toInt()
    }
    val mn = heure[1].ifEmpty { "0" }.toInt()
    if (h > 23 || mn > 59) return null
    var t = LocalTime.of(h, mn)
    t = when {
        heure[4].startsWith("et demi") -> t.plusMinutes(30)
        heure[4] == "et quart" -> t.plusMinutes(15)
        heure[4].startsWith("moins") -> t.minusMinutes(15)
        else -> t
    }
    val partie = "$mot $moment ${heure[5]}"
    if (("soir" in partie || "midi" in partie.replace("après-midi", "midi").replace("après midi", "midi")) && t.hour in 1..11) {
        t = t.plusHours(12)
    }

    val aujourdhui = ici.toLocalDate()
    var date: LocalDate? = when {
        mot == "demain" -> aujourdhui.plusDays(1)
        mot.startsWith("après") -> aujourdhui.plusDays(2)
        mot.isNotEmpty() -> aujourdhui
        semaine.isNotEmpty() -> aujourdhui.with(TemporalAdjusters.next(DayOfWeek.of(JOURS.indexOf(semaine) + 1)))
        quantieme.isNotEmpty() -> runCatching {
            val j = if (quantieme == "1er") 1 else quantieme.toInt()
            val d = LocalDate.of(aujourdhui.year, MOIS.indexOf(mois) + 1, j)
            if (d.isBefore(aujourdhui)) d.plusYears(1) else d
        }.getOrNull() ?: return null
        else -> null
    }
    // Minuit, c'est la fin du jour dit.
    if (heure[2] == "minuit") date = date?.plusDays(1)
    var quand = ZonedDateTime.of(date ?: aujourdhui, t, ici.zone)
    if (!quand.isAfter(ici)) {
        // Un jour nommé et déjà passé : ce n'est pas un réveil à demander.
        if (date != null) return null
        quand = ZonedDateTime.of(aujourdhui.plusDays(1), t, ici.zone)
    }
    return quand.toInstant().toEpochMilli()
}
