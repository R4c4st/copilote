package fr.rc4st.voix

/*
 * Met en mots ce que le modèle lirait mal : heures, dates, nombres, unités, abréviations, sigles.
 * S'applique avant la préparation du texte de la référence, qui remplace entre autres « : » par une virgule.
 */

private val UNITES = listOf(
    "zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze", "douze",
    "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf",
)
private val DIZAINES = listOf("", "", "vingt", "trente", "quarante", "cinquante", "soixante")

private val MOIS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre",
    "novembre", "décembre",
)

private fun sousCent(n: Int, final: Boolean): String = when {
    n < 20 -> UNITES[n]
    n < 70 -> DIZAINES[n / 10] + when (n % 10) {
        0 -> ""
        1 -> " et un"
        else -> "-" + UNITES[n % 10]
    }
    n < 80 -> if (n == 71) "soixante et onze" else "soixante-" + UNITES[n - 60]
    n == 80 -> if (final) "quatre-vingts" else "quatre-vingt"
    else -> "quatre-vingt-" + UNITES[n - 80]
}

private fun sousMille(n: Int, final: Boolean): String {
    val c = n / 100
    val r = n % 100
    val cent = when {
        c == 0 -> ""
        c == 1 -> "cent"
        else -> UNITES[c] + if (r == 0 && final) " cents" else " cent"
    }
    return when {
        c == 0 -> sousCent(r, final)
        r == 0 -> cent
        else -> "$cent ${sousCent(r, final)}"
    }
}

/** Le nombre en toutes lettres. [feminin] : « une », « vingt et une ». */
fun enLettres(n: Long, feminin: Boolean = false): String {
    if (n < 0) return "moins " + enLettres(-n, feminin)
    if (n == 0L) return "zéro"
    if (n >= 1_000_000_000_000L) return n.toString().map { UNITES[it - '0'] }.joinToString(" ")
    val mots = mutableListOf<String>()
    var reste = n
    for ((valeur, nom) in listOf(1_000_000_000L to "milliard", 1_000_000L to "million")) {
        val q = (reste / valeur).toInt()
        if (q > 0) mots += sousMille(q, true) + " " + nom + if (q > 1) "s" else ""
        reste %= valeur
    }
    val milliers = (reste / 1000).toInt()
    if (milliers > 0) mots += if (milliers == 1) "mille" else sousMille(milliers, false) + " mille"
    reste %= 1000
    if (reste > 0) mots += sousMille(reste.toInt(), true)
    val texte = mots.joinToString(" ")
    return if (feminin && (texte == "un" || texte.endsWith(" un") || texte.endsWith("-un"))) texte + "e" else texte
}

private fun ordinal(n: Long, feminin: Boolean): String {
    if (n == 1L) return if (feminin) "première" else "premier"
    var base = enLettres(n).removeSuffix("s").let { if (it.endsWith("troi")) it + "s" else it }
    base = when {
        base.endsWith("cinq") -> base + "u"
        base.endsWith("neuf") -> base.dropLast(1) + "v"
        base.endsWith("e") -> base.dropLast(1)
        else -> base
    }
    return base + "ième"
}

/** « 0612 » garde ses zéros : « zéro six cent douze ». */
private fun chiffres(s: String): String {
    val zeros = s.takeWhile { it == '0' }.length
    if (zeros == 0 || s.length == 1) return enLettres(s.toLongOrNull() ?: return s.map { UNITES[it - '0'] }.joinToString(" "))
    val suite = s.drop(zeros)
    return (List(zeros) { "zéro" } + listOfNotNull(suite.takeIf { it.isNotEmpty() }?.let(::chiffres))).joinToString(" ")
}

private fun decimal(entier: String, fraction: String?): String =
    chiffres(entier) + if (fraction == null) "" else " virgule " + chiffres(fraction)

private const val AVANT = """(?<![\p{L}\p{N}])"""
private const val APRES = """(?![\p{L}\p{N}])"""

// Un nombre, avec ou sans séparateurs de milliers (« 1 250 »), et sa partie décimale.
private const val ENTIER = """(?:\d{1,3}(?:[ \u00a0]\d{3})+(?![ \u00a0]?\d)|\d+)"""
private const val NOMBRE = """($ENTIER)(?:[.,](\d+))?"""

private fun net(s: String) = s.filter(Char::isDigit)

private class Regle(motif: String, val remplace: (MatchResult) -> String) {
    val regex = Regex(motif)
}

private fun unite(motif: String, singulier: String, pluriel: String, feminin: Boolean = false) = Regle(
    """$AVANT(-)?$NOMBRE\s?(?:$motif)$APRES""",
    { m ->
        val (signe, entier, fraction) = m.destructured
        val f = fraction.ifEmpty { null }
        val valeur = if (f == null) enLettres(net(entier).toLong(), feminin) else decimal(net(entier), f)
        val moins = if (signe.isEmpty()) "" else "moins "
        moins + valeur + " " + if (net(entier).toLong() < 2) singulier else pluriel
    },
)

private val ABREVIATIONS = listOf(
    """M\.(?=\s+\p{Lu})""" to "monsieur",
    """MM\.""" to "messieurs",
    """Mme\.?""" to "madame",
    """Mlle\.?""" to "mademoiselle",
    """Dr\.?(?=\s+\p{Lu})""" to "docteur",
    """Pr\.?(?=\s+\p{Lu})""" to "professeur",
    """[Ss]te?(?=[-\s]\p{Lu})""" to "",
    """[Bb]d\.?""" to "boulevard",
    """[Aa]v\.""" to "avenue",
    """(?:RDV|[Rr]dv)""" to "rendez-vous",
    """[Ee]tc\.(?=\s*(?:$|\p{Lu}))""" to "et cetera.",
    """[Ee]tc\.""" to "et cetera",
    """[Tt]él\.""" to "téléphone",
    """[Nn]°\s?""" to "numéro ",
    """[Ee]nv\.""" to "environ",
    """p\.\s?ex\.""" to "par exemple",
    """c\.-à-d\.""" to "c'est-à-dire",
    """[Jj]anv\.""" to "janvier",
    """[Ff]évr\.""" to "février",
    """[Jj]uil\.""" to "juillet",
    """[Ss]ept\.(?=\s*\d)""" to "septembre",
    """[Oo]ct\.""" to "octobre",
    """[Nn]ov\.""" to "novembre",
    """[Dd]éc\.""" to "décembre",
)

private val LETTRES = mapOf(
    'A' to "a", 'B' to "bé", 'C' to "cé", 'D' to "dé", 'E' to "e", 'F' to "effe", 'G' to "gé", 'H' to "ache",
    'I' to "i", 'J' to "ji", 'K' to "ka", 'L' to "elle", 'M' to "emme", 'N' to "enne", 'O' to "o",
    'P' to "pé", 'Q' to "ku", 'R' to "erre", 'S' to "esse", 'T' to "té", 'U' to "u", 'V' to "vé",
    'W' to "double vé", 'X' to "ixe", 'Y' to "i grec", 'Z' to "zède",
)

/** Les sigles à voyelles qui s'épellent ; ceux sans voyelle s'épellent tous. */
private val EPELES = setOf("SMS", "MMS", "SNCF", "EDF", "TVA", "URL", "IA", "TV", "USB", "GPS", "PDF", "SAV", "RER", "UE")

private val REGLES: List<Regle> = buildList {
    // Dates : 2027-03-05, 05/03/2027, 05/03.
    add(Regle("""$AVANT(\d{4})-(\d{2})-(\d{2})$APRES""", { m ->
        val (a, mo, j) = m.destructured
        date(j, mo, a) ?: m.value
    }))
    add(Regle("""$AVANT(\d{1,2})/(\d{1,2})/(\d{4}|\d{2})$APRES""", { m ->
        val (j, mo, a) = m.destructured
        date(j, mo, if (a.length == 2) "20$a" else a) ?: m.value
    }))
    add(Regle("""$AVANT(\d{2})/(\d{2})(?![\p{L}\p{N}/])""", { m ->
        val (j, mo) = m.destructured
        date(j, mo, null) ?: m.value
    }))
    // Heures : 14 h 30, 14h, 14:30.
    add(Regle("""$AVANT([01]?\d|2[0-3])(?:\s?h\s?([0-5]\d)?|:([0-5]\d))(?![\p{L}\p{N}:/])""", { m ->
        val h = m.groupValues[1].toInt()
        val min = (m.groupValues[2] + m.groupValues[3]).toIntOrNull() ?: 0
        enLettres(h.toLong(), true) + (if (h < 2) " heure" else " heures") +
            if (min > 0) " " + enLettres(min.toLong(), true) else ""
    }))
    // Téléphone : cinq paires.
    add(Regle("""$AVANT(0\d(?:[ .]?\d\d){4})$APRES""", { m ->
        m.value.filter(Char::isDigit).chunked(2).joinToString(", ") { chiffres(it) }
    }))
    // Euros, avec leurs centimes.
    add(Regle("""$AVANT(-)?($ENTIER)(?:[.,](\d{2}))?\s?(?:€|euros?$APRES)""", { m ->
        val (signe, entier, centimes) = m.destructured
        val n = net(entier).toLong()
        (if (signe.isEmpty()) "" else "moins ") + enLettres(n) + (if (n < 2) " euro" else " euros") +
            if (centimes.isEmpty() || centimes == "00") "" else " " + enLettres(centimes.toLong())
    }))
    add(unite("""%""", "pour cent", "pour cent"))
    add(unite("""°\s?C|°""", "degré", "degrés"))
    add(unite("""km/h""", "kilomètre heure", "kilomètres heure"))
    add(unite("""km""", "kilomètre", "kilomètres"))
    add(unite("""cm""", "centimètre", "centimètres"))
    add(unite("""mm""", "millimètre", "millimètres"))
    add(unite("""m""", "mètre", "mètres"))
    add(unite("""kg""", "kilo", "kilos"))
    add(unite("""min""", "minute", "minutes", feminin = true))
    // Ordinaux : 1er, 1re, 2e, 3ème.
    add(Regle("""$AVANT(\d{1,6})\s?(er|ère|re|ème|e|nd|nde)$APRES""", { m ->
        val (n, suffixe) = m.destructured
        val feminin = suffixe == "re" || suffixe == "ère" || suffixe == "nde"
        if (suffixe.startsWith("nd")) (if (feminin) "seconde" else "second") else ordinal(n.toLong(), feminin)
    }))
    for ((motif, mots) in ABREVIATIONS) {
        add(Regle("""$AVANT(?:$motif)""", { m -> mots.ifEmpty { if (m.value.length == 3) "sainte" else "saint" } }))
    }
    // Sigles.
    add(Regle("""$AVANT([A-Z]{2,5})$APRES""", { m ->
        val s = m.value
        if (s in EPELES || s.none { it in "AEIOUY" }) s.map { LETTRES.getValue(it) }.joinToString(" ") else s
    }))
    // Les nombres restants ; devant un nom féminin courant, « une ».
    add(Regle("""(?<![\p{N}])(?:(?<![\p{L}\p{N}])-)?$NOMBRE(\s+(?:heure|minute|seconde|fois|chose|semaine|journée|page|tâche|personne|année|réunion|course|alerte)s?$APRES)?""", { m ->
        val (entier, fraction, nom) = m.destructured
        val propre = net(entier)
        val mots = if (fraction.isEmpty() && nom.isNotEmpty() && !propre.startsWith("0") && propre.length < 13) {
            enLettres(propre.toLong(), true)
        } else {
            decimal(propre, fraction.ifEmpty { null })
        }
        val moins = if (m.value.startsWith("-")) "moins " else ""
        // Un chiffre collé à des lettres (« A4 », « 2CV ») reste séparé d'elles.
        moins + mots + nom
    }))
}

private fun date(jour: String, mois: String, annee: String?): String? {
    val j = jour.toInt()
    val m = mois.toInt()
    if (j !in 1..31 || m !in 1..12) return null
    val debut = (if (j == 1) "premier" else enLettres(j.toLong())) + " " + MOIS[m - 1]
    return if (annee == null) debut else debut + " " + enLettres(annee.toLong())
}

fun enMots(texte: String): String {
    var t = texte.replace('\u00a0', ' ').replace('\u202f', ' ')
    for (regle in REGLES) {
        val source = t
        t = regle.regex.replace(source) { m ->
            val dit = regle.remplace(m)
            if (dit == m.value) return@replace dit
            // « A4 » devient « A quatre », pas « Aquatre ».
            val avant = if (source.getOrNull(m.range.first - 1)?.isLetterOrDigit() == true) " " else ""
            val apres = if (source.getOrNull(m.range.last + 1)?.isLetterOrDigit() == true) " " else ""
            avant + dit + apres
        }
    }
    return t.replace(Regex(" {2,}"), " ").replace("..", ".").trim()
}
