package fr.rc4st.assistant.organisation

import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

enum class Statut(internal val rang: Int) { ROUTE(1), DISPO(2), RETIRE(3), LIVRE(3), EXPIRE(3) }

/** Une ligne de la boîte à colis. Son code ne sort jamais dans un journal. */
data class Colis(
    val id: String,
    val statut: Statut,
    val boutique: String = "",
    val transporteur: String = "",
    val code: String = "",
    val reference: String = "",
    val lieu: String = "",
    val limite: LocalDate? = null,
    val article: String = "",
    val urgent: Boolean = false,
    val premier: Long = 0,
    val dernier: Long = 0,
    val clos: Long? = null,
    val messages: Int = 1,
    val sources: List<String> = emptyList(),
) {
    val ouvert get() = statut == Statut.ROUTE || statut == Statut.DISPO
    val nom
        get() = listOf(boutique, transporteur.takeIf { it != boutique }.orEmpty()).filter { it.isNotEmpty() }
            .joinToString(" · ").ifEmpty { "Colis" }

    override fun toString() =
        "Colis($id, $statut, $nom, code=${if (code.isEmpty()) "" else "•••"}, lieu=$lieu, limite=$limite)"
}

/** Ce qu'un message dit d'un colis ; [statut] nul : il en parle sans rien annoncer. */
data class ColisLu(
    val statut: Statut?,
    val boutique: String = "",
    val transporteur: String = "",
    val code: String = "",
    val reference: String = "",
    val lieu: String = "",
    val limite: LocalDate? = null,
    val article: String = "",
    val urgent: Boolean = false,
) {
    override fun toString() = "ColisLu($statut, $boutique, $transporteur, code=${if (code.isEmpty()) "" else "•••"})"
}

// Les motifs s'appliquent au texte sans accents ni majuscules ([plat]).
private fun noms(vararg p: Pair<String, String>) = p.map { it.first to Regex(it.second) }

private val TRANSPORTEURS = noms(
    "Vinted Go" to """vinted\s*go\b""", "Mondial Relay" to """mondial\s*relay|mondialrly|point\s+relais\s*®""",
    "InPost" to """\binpost\b""", "Relais Colis" to """relais\s*colis""", "Chronopost" to """chronopost|shop\s*2\s*shop""",
    "DPD" to """\bdpd\b""", "Pickup" to """\bpickup\b""", "Colissimo" to """colissimo""", "La Poste" to """la\s*poste|laposte""",
    "Amazon Locker" to """amazon\s*(?:hub|locker|counter)|locker\s+amazon""", "GLS" to """\bgls\b""", "UPS" to """\bups\b""",
    "DHL" to """\bdhl\b""", "FedEx" to """fedex""", "Colis Privé" to """colis\s*prive""", "Cainiao" to """cainiao""",
)
private val BOUTIQUES = noms(
    "Vinted" to "vinted", "Amazon" to "amazon", "Leboncoin" to """leboncoin|le\s*bon\s*coin""", "Temu" to """\btemu\b""",
    "Shein" to """\bshein\b""", "AliExpress" to "aliexpress", "Cdiscount" to "cdiscount", "Fnac" to """\bfnac\b""",
    "Zalando" to "zalando", "Decathlon" to "decathlon", "Back Market" to """back\s*market""", "Darty" to """\bdarty\b""",
    "Boulanger" to """\bboulanger\b""", "Leroy Merlin" to """leroy\s*merlin""",
)
private val PROMO = Regex(
    """(?:^|\s)-\s?\d{1,2}\s?%|\bpromo|\breduction|\bsoldes\b|black\s*friday|\boffres?\b|parrain|bon\s+d'achat|\d{1,2}\s?%\s+(?:de\s+)?reduc|\bgagne[rz]?\b|jeu[- ]concours|newsletter|decouvre[sz]?\s+nos""",
)
private val MOTS_COLIS = Regex(
    """\bcolis\b|\bparcel\b|\bpackage\b|\blocker\b|\bconsigne\b|point\s+relais|\brelais\b|code\s+(?:de\s+)?retrait|\bretrait\b|\blivre|\blivraison\b|expedie|\bpickup\b|en\s+cours\s+d'acheminement""",
)
private val PROMO_FAUSSE = Regex("""code\s+(?:de\s+)?retrait|disponible|vous\s+attend|t'attend|expedi|livre""")
private val RETIRE = Regex(
    """(?:a|ont)\s+(?:bien\s+)?ete\s+(?:recupere|retire)s?|recupere\s+avec\s+succes|colis\s+recupere|merci\s+d'avoir\s+recupere|picked\s+up|collected""",
)
private val DISPO = Regex(
    """disponible|vous\s+attend|t'attend|est\s+arrive|arrivee?\s+(?:au|dans|a|chez|en)\b|pret\s+a\s+etre\s+retir|peut\s+etre\s+retir|a\s+retirer|en\s+attente\s+de\s+retrait|depose\s+(?:dans|au|en|chez)\s+(?:le\s+|la\s+|votre\s+|ton\s+)?(?:locker|consigne|point|relais|casier)|code\s+(?:de\s+)?retrait|(?:recuperer|retirer)\s+(?:ton|votre|le|vos|tes|les)\s+colis|ready\s+for\s+pick""",
)
private val LIVRE = Regex(
    """(?:a|ont)\s+(?:bien\s+)?ete\s+livre|\blivree?s?\s+(?:aujourd|ce\s+|dans\s+(?:votre|ta)\s+boite|en\s+boite|chez\s+vous|a\s+(?:votre|ton)\s+domicile|devant|au\s+gardien)|\bdelivered\b|depose\s+dans\s+(?:votre|ta)\s+boite""",
)
private val ROUTE = Regex(
    """expedie|en\s+route|en\s+cours\s+de\s+livraison|en\s+cours\s+d'acheminement|pris\s+en\s+charge|en\s+transit|sera\s+livre|arrive(?:ra)?\s+(?:demain|aujourd|bientot|le\s)|livraison\s+prevue|\bshipped\b|on\s+its\s+way|out\s+for\s+delivery|vient\s+de\s+partir""",
)
private val AU_RELAIS =
    Regex("""point\s+relais|\brelais\b|\blocker\b|\bconsigne\b|\bpickup\b|bureau\s+de\s+poste|point\s+(?:de\s+)?retrait|casier|vinted\s*go""")
private val A_LA_MAISON = Regex("""boite\s+aux\s+lettres|domicile""")
private val URGENT = Regex("""dernier\s+jour|derniere\s+chance|sera\s+retourne|retour\s+a\s+l'expediteur|dernier\s+rappel""")

private fun statut(s: String) = when {
    RETIRE.containsMatchIn(s) -> Statut.RETIRE
    // « Livré au point relais » : à retirer.
    LIVRE.containsMatchIn(s) && AU_RELAIS.containsMatchIn(s) && !A_LA_MAISON.containsMatchIn(s) -> Statut.DISPO
    DISPO.containsMatchIn(s) -> Statut.DISPO
    LIVRE.containsMatchIn(s) -> Statut.LIVRE
    ROUTE.containsMatchIn(s) -> Statut.ROUTE
    else -> null
}

internal val CODE_RETRAIT = Regex(
    """\b(?:code|pin)(?:\s+(?:de\s+|d'\s*)?(?:retrait|recuperation|collecte|ouverture|deverrouillage|secret|confidentiel|acces|securite|livraison))?\s*(?:est|sera)?\s*(?:le|:|=|n°)?\s*[:\-–]?\s*((?:\d{2,4}[ \-]){1,3}\d{2,4}\b|[a-z0-9]{4,10}\b)""",
)

private fun code(s: String): String {
    var meilleur = ""
    var note = -1
    for (m in CODE_RETRAIT.findAll(s)) {
        val avant = s.substring(maxOf(0, m.range.first - 12), m.range.first)
        val tete = m.value
        if (Regex("promo|postal|reduc").containsMatchIn(avant + tete)) continue
        val c = m.groupValues[1].replace(Regex("[ \\-]"), "").uppercase()
        if (c.length !in 4..10 || c.none { it.isDigit() }) continue
        val retrait = Regex("retrait|recup|collecte|ouverture|deverrou")
        if (Regex("(19|20)\\d\\d").matches(c) && !tete.contains("retrait")) continue
        val n = (if (retrait.containsMatchIn(tete)) 3 else 0) + (if (c.all { it.isDigit() }) 1 else 0)
        if (n > note) {
            meilleur = c
            note = n
        }
    }
    return meilleur
}

private val REFERENCE =
    Regex("""\b(?:n[°o]|numero|suivi|colis|tracking|envoi)\s*(?:de\s+suivi\s*)?[:\s]*([a-z]{0,2}\d[a-z0-9]{7,21})\b""")

private val MOIS = listOf("janv", "fevr", "mars", "avr", "mai", "juin", "juil", "aout", "sept", "oct", "nov", "dec")
private const val JOUR_SEMAINE = """(?:(?:lun|mar|mer|jeu|ven|sam|dim)[a-z]*\.?\s+)?"""
private val LIMITE_CHIFFRES = Regex(
    """(?:jusqu'?\s?(?:au|a)|avant\s+le|au\s+plus\s+tard\s+le|d'ici\s+(?:au|le)|date\s+limite\s*:?\s*(?:le)?|limite\s*:\s*|until)\s+""" +
        JOUR_SEMAINE + """(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{2,4}))?""",
)
private val LIMITE_MOIS = Regex(
    """(?:jusqu'?\s?(?:au|a)|avant\s+le|au\s+plus\s+tard\s+le|d'ici\s+(?:au|le)|date\s+limite\s*:?\s*(?:le)?|until)\s+""" +
        JOUR_SEMAINE + """(\d{1,2})(?:er)?\s+(${MOIS.joinToString("|")})[a-z]*\.?(?:\s+(\d{4}))?""",
)
private val LIMITE_JOURS = Regex(
    """(?:pendant|sous|durant|dans\s+les|encore|reste\s+disponible|avez|as|disposez\s+de|dispose\s+de|delai\s+de)\s+(\d{1,2})\s+jours?""",
)

private fun limite(s: String, jour: LocalDate): LocalDate? {
    fun date(j: Int, mois: Int, an: String): LocalDate? = try {
        val a = an.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        val d = LocalDate.of(a ?: jour.year, mois, j)
        if (a == null && d.isBefore(jour.minusDays(30))) d.plusYears(1) else d
    } catch (_: DateTimeException) {
        null
    }
    LIMITE_CHIFFRES.find(s)?.groupValues?.let { return date(it[1].toInt(), it[2].toInt(), it[3]) }
    LIMITE_MOIS.find(s)?.groupValues?.let { return date(it[1].toInt(), MOIS.indexOf(it[2]) + 1, it[3]) }
    return LIMITE_JOURS.find(s)?.let { jour.plusDays(it.groupValues[1].toLong()) }
}

private const val MOT_LIEU =
    "(?:point\\s+relais\\s*®?|relais\\s+(?:colis|pickup)\\s*®?|relais|locker(?:\\s+(?:inpost|amazon(?:\\s+hub)?|vinted\\s*go))?|amazon\\s+hub(?:\\s+locker|\\s+counter)?|consigne(?:\\s+(?:pickup|inpost))?|point\\s+(?:vinted\\s*go|pickup|de\\s+retrait|retrait|de\\s+collecte)|pickup(?:\\s+station)?|bureau\\s+de\\s+poste|casier)"
private const val SUITE = "\\s*(?:®|:|-|–)?\\s*([^\\n.;!—|]{3,90})"
private val LIEUX = listOf(
    "(?:dans|au|aux|à|a|en|vers|sur)\\s+(?:votre\\s+|ton\\s+|le\\s+|la\\s+|l['’]\\s*|ce\\s+)?$MOT_LIEU$SUITE",
    "chez\\s+(?:votre\\s+|ton\\s+)?(?:commer[çc]ant\\s+|$MOT_LIEU\\s*)?$SUITE",
    "$MOT_LIEU$SUITE",
).map { Regex(it, RegexOption.IGNORE_CASE) }
private val APRES_LIEU = Regex(
    "\\s+(?:jusqu|avant\\s+le|(?:à|a)\\s+retirer|(?:à|a)\\s+r[ée]cup[ée]rer|à\\s+partir|a\\s+partir|avec\\s+|muni|munie|pr[ée]sente|code|pour\\s+|d[èe]s\\s+(?=\\d|demain|aujourd|ce\\s)|ouvert|horaires|https?:|www\\.|il\\s+t|elle\\s+t|il\\s+sera|disponible|qui\\s+|pendant|sous\\s+\\d|retire|r[ée]cup[ée]re|n['’]oublie|infos?\\b|plus\\s+d)[\\s\\S]*$",
    RegexOption.IGNORE_CASE,
)
private val PAS_UN_LIEU = Regex("""chang|mis\s+a\s+jour|statut|expedi|en\s+route|en\s+cours|livre""")

private fun lieuVrai(l: String) = l.trim().length >= 5 && !PAS_UN_LIEU.containsMatchIn(plat(l))

private fun lieu(t: String): String {
    for (r in LIEUX) for (m in r.findAll(t)) {
        var p = m.groupValues[1].replace(APRES_LIEU, "")
            .replace(Regex("^(?:votre|ton|le|la|du|de\\s+la|:|-|–|®)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(?:votre|ton|le|la)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[,\\s\\-–:]+$"), "").trim()
        if (p.length < 3 || Regex("votre|ton|le|la|les|vos|tes|de|du", RegexOption.IGNORE_CASE).matches(p)) continue
        if (p.length > 60) p = p.take(60).replace(Regex("\\s+\\S*$"), "") + "…"
        return if (lieuVrai(p)) p else ""
    }
    return ""
}

private val ARTICLE = Regex("""[«"“]\s*([^»"”]{3,60}?)\s*[»"”]""")

private fun parleDeColis(s: String): Boolean {
    if (!MOTS_COLIS.containsMatchIn(s)) return false
    if (PROMO.containsMatchIn(s) && !PROMO_FAUSSE.containsMatchIn(s)) return false
    return TRANSPORTEURS.any { it.second.containsMatchIn(s) } || BOUTIQUES.any { it.second.containsMatchIn(s) } ||
        Regex("""\bcolis\b|\bparcel\b|\bpackage\b""").containsMatchIn(s)
}

private val APPLIS_COLIS = Regex(
    """vinted|amazon|mondial|relay|inpost|relais|colis|chronopost|poste|dpd|\bgls\b|\bups\b|dhl|fedex|pickup|cainiao|temu|shein|aliexpress|cdiscount|17track|parcel""",
)
private val A_CHANGE = Regex("""(?:statut|etat)[^.]{0,40}chang|\ba\s+change\b|mis\s+a\s+jour""")

fun appliDeColis(nom: String) = APPLIS_COLIS.containsMatchIn(plat(nom))

private fun enseignes(s: String): Pair<String, String> = (BOUTIQUES.firstOrNull { it.second.containsMatchIn(s) }?.first.orEmpty()) to
    (TRANSPORTEURS.firstOrNull { it.second.containsMatchIn(s) }?.first.orEmpty())

/** Un message vers ce qu'il dit d'un colis ; null s'il n'en parle pas. */
fun lireColis(texte: String, qui: String, appli: String, at: Long, zone: ZoneId): ColisLu? {
    val tout = plat(listOf(appli, qui, texte).filter { it.isNotEmpty() }.joinToString(" "))
    val s = plat(texte)
    var (boutique, transporteur) = enseignes(tout)
    val parle = parleDeColis(tout)
    val st = if (parle) statut(plat("$texte $qui")) else null
    if (st == null) {
        // « Le statut de ta commande a changé » : jamais une fiche à elle seule, ni une tâche.
        if ((parle || appliDeColis("$appli $qui")) && A_CHANGE.containsMatchIn(s)) {
            return ColisLu(Statut.ROUTE, boutique, transporteur)
        }
        return if (parle) ColisLu(null) else null
    }
    if (boutique.isEmpty() && transporteur == "Vinted Go") boutique = "Vinted"
    if (boutique.isEmpty() && transporteur == "Amazon Locker") boutique = "Amazon"
    if (transporteur == "Amazon Locker" && boutique == "Amazon") transporteur = "Locker"
    return ColisLu(
        st, boutique, transporteur,
        code = if (st == Statut.DISPO || st == Statut.RETIRE) code(s) else "",
        reference = REFERENCE.find(s)?.groupValues?.get(1)?.uppercase().orEmpty(),
        lieu = if (st == Statut.DISPO) lieu(texte) else "",
        limite = if (st == Statut.DISPO) limite(s, at.jour(zone)) else null,
        article = ARTICLE.find(texte)?.groupValues?.get(1)?.trim().orEmpty(),
        urgent = URGENT.containsMatchIn(s),
    )
}

private val MOTS_VIDES_LIEU = setOf(
    "locker", "point", "relais", "consigne", "pickup", "24", "7", "rue", "avenue", "de", "du", "la", "le", "les", "des",
    "au", "aux", "a", "et", "bd", "boulevard", "place", "chemin",
)

private fun motsLieu(l: String) =
    plat(l).replace(Regex("[^a-z0-9 ]+"), " ").split(Regex("\\s+")).filter { it.isNotEmpty() && it !in MOTS_VIDES_LIEU }.toSet()

fun memeLieu(a: String, b: String): Boolean {
    if (!lieuVrai(a) || !lieuVrai(b)) return false
    val x = motsLieu(a)
    val y = motsLieu(b)
    val petit = if (x.size <= y.size) x else y
    val grand = if (petit === x) y else x
    if (petit.size >= 2 && grand.containsAll(petit)) return true
    val n = (x intersect y).size
    return n >= 3 && n.toDouble() / petit.size >= .75
}

private const val HEURE = 3_600_000L
private const val JOUR = 24 * HEURE
private const val QUART = 15 * 60_000L

private val ColisLu.nu get() = code.isEmpty() && reference.isEmpty() && !lieuVrai(lieu) && article.isEmpty()
private val Colis.nu get() = code.isEmpty() && reference.isEmpty() && !lieuVrai(lieu) && article.isEmpty()

private fun articlesOk(a: String, b: String) = a.isEmpty() || b.isEmpty() || plat(a) == plat(b)

/** [quoi] : « arrive », « code », « nouveau », « suivi », « vieux » ou « rien ». */
data class Integration(val boite: List<Colis>, val colis: Colis?, val quoi: String)

private fun completer(ex: Colis, p: ColisLu, source: String, at: Long): Pair<Colis, String> {
    val monte = p.statut!!.rang > ex.statut.rang
    val gagneCode = p.code.isNotEmpty() && ex.code.isEmpty()
    val st = if (monte) p.statut else ex.statut
    val neuf = ex.copy(
        statut = st,
        clos = if (monte && st != Statut.DISPO && st != Statut.ROUTE) at else ex.clos,
        code = ex.code.ifEmpty { p.code }, reference = ex.reference.ifEmpty { p.reference }, lieu = ex.lieu.ifEmpty { p.lieu },
        article = ex.article.ifEmpty { p.article }, boutique = ex.boutique.ifEmpty { p.boutique },
        transporteur = ex.transporteur.ifEmpty { p.transporteur },
        limite = if (p.limite != null && (ex.limite == null || p.statut == Statut.DISPO)) p.limite else ex.limite,
        urgent = ex.urgent || p.urgent, messages = ex.messages + 1, dernier = at,
        sources = (ex.sources + source).distinct(),
    )
    val quoi = when {
        monte -> if (st == Statut.DISPO) "arrive" else "suivi"
        gagneCode -> "code"
        else -> "suivi"
    }
    return neuf to quoi
}

/** Un colis = une ligne : les relances ne font que la mettre à jour. */
fun integrer(boite: List<Colis>, p: ColisLu, source: String, at: Long, id: String): Integration {
    val st = p.statut ?: return Integration(boite, null, "rien")
    fun maj(ex: Colis, neuf: Pair<Colis, String>) =
        Integration(boite.map { if (it.id == ex.id) neuf.first else it }, neuf.first, neuf.second)
    val recents = boite.filter { it.ouvert }.sortedByDescending { it.dernier }
    // Un simple statut ne crée jamais de fiche « en route ».
    if ((st == Statut.ROUTE || st == Statut.DISPO) && p.nu) {
        val ex = recents.firstOrNull { p.boutique.isNotEmpty() && it.boutique == p.boutique }
            ?: recents.firstOrNull { p.transporteur.isNotEmpty() && it.transporteur == p.transporteur }
        if (ex != null) {
            val (neuf, quoi) = completer(ex, p, source, at)
            return maj(ex, neuf.copy(messages = ex.messages) to quoi)
        }
        if (st == Statut.ROUTE) return Integration(boite, null, "rien")
    }
    val ouverts = boite.filter { it.ouvert }.sortedBy { it.premier }
    fun meme(c: Colis) =
        (p.boutique.isNotEmpty() && c.boutique == p.boutique) || (p.transporteur.isNotEmpty() && c.transporteur == p.transporteur)
    val connu = boite.any { p.code.isNotEmpty() && it.code == p.code } || boite.any { p.reference.isNotEmpty() && it.reference == p.reference }
    if ((st == Statut.DISPO || st == Statut.ROUTE) && !connu) {
        var ex = if (st == Statut.DISPO && p.code.isEmpty() && p.lieu.isNotEmpty()) {
            ouverts.firstOrNull {
                memeLieu(it.lieu, p.lieu) && articlesOk(it.article, p.article) &&
                    (it.boutique.isEmpty() || p.boutique.isEmpty() || it.boutique == p.boutique)
            }
        } else null
        if (ex == null && p.boutique.isNotEmpty() && p.transporteur.isNotEmpty()) {
            ex = ouverts.firstOrNull {
                it.boutique == p.boutique && it.transporteur == p.transporteur && at - it.premier < 10 * JOUR &&
                    memeColis(it, Colis("", st, p.boutique, p.transporteur, p.code, p.reference, p.lieu, article = p.article, premier = at))
            }
        }
        if (ex != null) return maj(ex, completer(ex, p, source, at))
    }

    fun memePlace(c: Colis) = memeLieu(c.lieu, p.lieu)
    fun proche(c: Colis) = abs(at - c.premier) <= QUART
    val nue = st == Statut.DISPO && p.code.isEmpty() && p.reference.isEmpty() && p.transporteur.isEmpty()
    var doute = false
    var ex: Colis? = null
    if (p.code.isNotEmpty()) ex = boite.firstOrNull { it.code == p.code && at - it.premier < 45 * JOUR }
    if (ex == null && p.reference.isNotEmpty()) ex = boite.firstOrNull { it.reference == p.reference }
    if (ex == null && st == Statut.DISPO && p.code.isNotEmpty()) {
        // Le code arrive : il prend la fiche sans code du même lieu.
        val cand = ouverts.filter {
            it.statut == Statut.DISPO && it.code.isEmpty() && it.reference.isEmpty() && articlesOk(it.article, p.article) &&
                at - it.premier < 48 * HEURE && (memePlace(it) || (meme(it) && (it.lieu.isEmpty() || p.lieu.isEmpty())))
        }
        ex = cand.firstOrNull(::proche) ?: cand.firstOrNull()
        doute = ex != null && cand.size > 1 && !proche(ex) && p.boutique.isEmpty()
    }
    if (ex == null && st == Statut.DISPO && nue) {
        ex = ouverts.firstOrNull {
            it.statut == Statut.DISPO && articlesOk(it.article, p.article) && memePlace(it) && proche(it) &&
                (it.boutique.isEmpty() || it.boutique == p.boutique)
        }
    } else if (ex == null && st == Statut.DISPO && p.code.isEmpty()) {
        ex = ouverts.firstOrNull { it.statut == Statut.DISPO && (memePlace(it) || (meme(it) && p.lieu.isEmpty())) }
    }
    if (ex == null && (st == Statut.RETIRE || st == Statut.LIVRE) && p.code.isEmpty() && p.reference.isEmpty()) {
        val cand = ouverts.filter {
            (st != Statut.RETIRE || it.statut == Statut.DISPO) && (meme(it) || memePlace(it)) && articlesOk(it.article, p.article)
        }
        ex = cand.firstOrNull() ?: ouverts.filter { it.statut == if (st == Statut.RETIRE) Statut.DISPO else Statut.ROUTE }
            .singleOrNull()?.takeIf { p.boutique.isEmpty() && p.transporteur.isEmpty() }
    }
    if (ex == null && st == Statut.ROUTE && p.reference.isEmpty() && p.article.isNotEmpty()) {
        ex = ouverts.firstOrNull { it.statut == Statut.ROUTE && meme(it) && articlesOk(it.article, p.article) && it.article.isNotEmpty() }
    }
    if (ex != null) {
        if (!ex.ouvert) return Integration(boite, ex, "vieux")
        val (neuf, quoi) = completer(ex, p, source, at)
        return maj(ex, (if (doute) neuf.copy(boutique = "") else neuf) to quoi)
    }
    // « Livré » ou « retiré » d'un colis qu'on ne suivait pas : rien.
    if (st != Statut.DISPO && st != Statut.ROUTE) return Integration(boite, null, "rien")
    val c = Colis(
        id, st, p.boutique, p.transporteur, p.code, p.reference, p.lieu, p.limite, p.article, p.urgent, at, at,
        sources = listOf(source),
    )
    return Integration(listOf(c) + boite, c, if (st == Statut.DISPO) "arrive" else "nouveau")
}

private fun memeColis(a: Colis, b: Colis): Boolean = when {
    a.code.isNotEmpty() && a.code == b.code -> true
    a.reference.isNotEmpty() && a.reference == b.reference -> true
    a.code.isNotEmpty() && b.code.isNotEmpty() -> false
    a.reference.isNotEmpty() && b.reference.isNotEmpty() -> false
    !articlesOk(a.article, b.article) -> false
    lieuVrai(a.lieu) && lieuVrai(b.lieu) -> memeLieu(a.lieu, b.lieu)
    else -> a.boutique.isNotEmpty() && a.boutique == b.boutique && a.transporteur.isNotEmpty() &&
        a.transporteur == b.transporteur && abs(a.premier - b.premier) < 10 * JOUR
}

/** Verse [b] dans [a], qui reste la fiche. */
fun fondre(a: Colis, b: Colis) = a.copy(
    code = a.code.ifEmpty { b.code }, reference = a.reference.ifEmpty { b.reference }, lieu = a.lieu.ifEmpty { b.lieu },
    article = a.article.ifEmpty { b.article }, boutique = a.boutique.ifEmpty { b.boutique },
    transporteur = a.transporteur.ifEmpty { b.transporteur }, limite = a.limite ?: b.limite,
    statut = if (b.statut.rang > a.statut.rang) b.statut else a.statut,
    messages = a.messages + b.messages, premier = minOf(a.premier, b.premier), dernier = maxOf(a.dernier, b.dernier),
    urgent = a.urgent || b.urgent, sources = (a.sources + b.sources).distinct(),
)

private fun dedoublonner(boite: List<Colis>): List<Colis> {
    val out = boite.toMutableList()
    fun verser(a: Colis, b: Colis) {
        out[out.indexOfFirst { it.id == a.id }] = fondre(a, b)
        out.removeAll { it.id == b.id }
    }
    while (true) {
        val ouverts = out.filter { it.ouvert && !it.nu }.sortedBy { it.premier }
        val paire = ouverts.indices.firstNotNullOfOrNull { i ->
            ouverts.drop(i + 1).firstOrNull { memeColis(ouverts[i], it) }?.let { ouverts[i] to it }
        } ?: break
        verser(paire.first, paire.second)
    }
    // Un statut sans rien d'autre rejoint la fiche la plus récente de la même boutique, sinon du même transporteur.
    for (b in out.filter { it.ouvert && it.nu }.sortedBy { it.premier }) {
        val autres = out.filter { it.id != b.id && it.ouvert && !it.nu }.sortedByDescending { it.dernier }
        val t = autres.firstOrNull { b.boutique.isNotEmpty() && it.boutique == b.boutique }
            ?: autres.firstOrNull { b.transporteur.isNotEmpty() && it.transporteur == b.transporteur }
        if (t != null) verser(t, b)
    }
    return out
}

/** Les trop vieux sortent tout seuls. */
fun ranger(boite: List<Colis>, at: Long, zone: ZoneId): List<Colis> {
    val auj = at.jour(zone)
    return dedoublonner(boite).map { c ->
        val fini = when (c.statut) {
            Statut.DISPO ->
                (c.limite != null && c.limite < auj && at - c.dernier > JOUR) ||
                    (c.limite == null && at - c.premier > 16 * JOUR) ||
                    (c.code.isEmpty() && c.reference.isEmpty() && c.transporteur.isEmpty() && at - c.premier > 72 * HEURE)
            Statut.ROUTE -> at - c.dernier > 21 * JOUR
            else -> false
        }
        if (fini) c.copy(statut = Statut.EXPIRE, clos = at) else c
    }.filter { it.ouvert || at - (it.clos ?: it.dernier) < 10 * JOUR }.take(60)
}

fun aRetirer(boite: List<Colis>) =
    boite.filter { it.statut == Statut.DISPO }.sortedWith(compareBy<Colis> { it.limite ?: LocalDate.MAX }.thenBy { it.premier })

fun chaud(c: Colis, aujourdhui: LocalDate) = c.urgent || (c.limite != null && c.limite <= aujourdhui.plusDays(1))
