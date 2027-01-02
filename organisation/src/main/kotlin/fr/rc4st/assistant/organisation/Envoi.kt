package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.modeles.Json
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * Ce qui part à l'IA (accord du 02/01) : les messages des personnes et groupes cochés, les mails qui ne sont ni
 * publicité ni envoi automatique. Nettoyé ici, jamais deux fois. Aucun appel réseau : l'appli envoie ce que ce
 * fichier lui rend, et rien d'autre.
 */

/** [actif] : le geste de coupure. [plafondAtteint] : le budget du mois. */
data class ReglageEnvoi(val actif: Boolean = false, val plafondAtteint: Boolean = false, val groupes: Set<String> = emptySet()) {
    val ouvert get() = actif && !plafondAtteint
}

/** Une ligne prête à partir, déjà nettoyée. */
data class Ligne(val cle: String, val at: Long, val moi: Boolean, val texte: String)

data class Fil(val id: String, val nom: String, val appli: String, val groupe: Boolean, val lignes: List<Ligne>)

private val IBAN = Regex("""\b[a-z]{2}\d{2}(?:[ \-]?[a-z0-9]{4}){2,7}(?:[ \-]?[a-z0-9]{1,3})?\b""", RegexOption.IGNORE_CASE)
private val CARTE = Regex("""\b\d(?:[ \-]?\d){12,18}\b""")
private val LIEN = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val SECRET = Regex(
    """\b(mot de passe|mdp|password|cle wifi|code wifi|wifi|wi-fi)((?:\s+(?:du wifi|de la box|wifi|provisoire|temporaire))?\s*(?:est|:|=|c'est)\s*)(\S+)""",
)
/** Une clé quelque part : toute la phrase est un accès. */
private val CLE_CACHEE = Regex("""\b(cles?|clefs?|boite a cles?|double des cles)\b.{0,40}\b(sous|dans|derriere|chez|sur|pot|paillasson|compteur)\b""")
private val CONTEXTE_CODE = Regex(
    """code|\botp\b|verif|confirm|valid|identifi|paiement|badge|cadenas|coffre|\btape[rz]?\b|connexion|securite|authentif|retrait|locker|consigne|digicode|portail|portillon|porte\b|alarme|interphone|immeuble|garage|\bcles?\b|\bclefs?\b|\bpin\b""",
)
/** Chiffres seuls, groupés, ou mêlés de lettres (« 12A45 », « #4521* », « 45 87 »). */
private val CODE = Regex(
    """(?<![a-z0-9])(?:[a-z]-)?(?:[#*]?\d{2}(?:[ .\-]\d{2}){1,3}|\d{3}[ \-]\d{3}|[#*]?\d{3,10}[#*]?|(?=[a-z0-9]*\d)(?=[a-z0-9]*[a-z])[a-z0-9]{4,10})(?![a-z0-9])""",
)
/** « quatre cinq deux un » : quatre chiffres et plus dits à la suite. */
private const val UN_CHIFFRE = "(?:zero|un|deux|trois|quatre|cinq|six|sept|huit|neuf|(?<!\\d)\\d(?!\\d))"
private val EN_LETTRES = Regex("""(?<![a-z0-9])$UN_CHIFFRE(?:[ ,.;\-]{1,3}$UN_CHIFFRE){3,}(?![a-z0-9])""")
private val PAS_UN_CODE = Regex("""\d{1,2}h\d{0,2}|\d+(er|e|eme|euros?|km|min|h|m2)""")

/* Ce qui peut garder ses chiffres : dates, heures, montants. Tout le reste de quatre chiffres et plus part masqué. */
private const val MOIS_ECRITS = "janv(?:ier|\\.)?|fevr(?:ier|\\.)?|mars|avril|mai|juin|juil(?:let|\\.)?|aout|sept(?:embre|\\.)?|octobre|novembre|decembre"
private val GARDES = listOf(
    // 15/01, 15/01/2027, 15.01.2027, 2027-01-15, « janvier 2027 »
    """(?<!\d)(?:0?[1-9]|[12]\d|3[01])/(?:0?[1-9]|1[0-2])(?:/(?:19|20)?\d\d)?(?![\d/])""",
    """(?<!\d)(?:0?[1-9]|[12]\d|3[01])([.\-])(?:0?[1-9]|1[0-2])\1(?:19|20)\d\d(?!\d)""",
    """(?<!\d)(?:19|20)\d\d-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\d|3[01])(?!\d)""",
    """\b(?:$MOIS_ECRITS) (?:19|20)\d\d(?!\d)""",
    // 14h, 14 h 30, 09:15
    """(?<![a-z0-9])(?:[01]?\d|2[0-3]) ?(?:h(?: ?[0-5]\d)?|:[0-5]\d)(?![a-z0-9])""",
    // 1 250,50 €, 4500 euros
    """(?<![a-z0-9])(?:\d{1,3}(?:[ .]\d{3})+|\d+)(?:[,.]\d{1,2})? ?(?:€|euros?\b|eur\b)""",
).map(::Regex)
private val SUITE = Regex("""(?<![a-z0-9])[#*]?\d+(?:[ .\-_/]{0,2}[#*]?\d+)*[#*]?(?![a-z0-9])""")
/** Des chiffres collés à des lettres : « B4521 », « 12B45 », « 4521abc ». */
private val MELE = Regex("""(?<![a-z0-9])[#*]?(?=[a-z0-9]*\d[a-z0-9]*\d)(?=[a-z0-9]*[a-z])[a-z0-9]{3,14}[#*]?(?![a-z0-9])""")
private val PAS_MELE = Regex("""\d{1,3}(?:er|ere|e|eme|km|kg|cm|mm|min|h|m2|go|mo)""")

private fun masquerSuites(texte: String): String {
    val net = StringBuilder(plat(texte))
    for (garde in GARDES) {
        for (m in garde.findAll(net.toString())) for (i in m.range) net.setCharAt(i, '~')
    }
    val vu = net.toString()
    val trouves = mutableListOf<IntRange>()
    for (m in SUITE.findAll(vu)) {
        if (m.value.count(Char::isDigit) < 4) continue
        var debut = m.range.first
        var fin = m.range.last
        // « 45 21 B », « B 45 21 » : la lettre isolée fait partie du code. Majuscule seulement, « a » reste « à ».
        if (fin + 2 < texte.length && texte[fin + 1] == ' ' && texte[fin + 2] in 'A'..'Z' && texte.getOrNull(fin + 3)?.isLetterOrDigit() != true) fin += 2
        if (debut >= 2 && texte[debut - 1] == ' ' && texte[debut - 2] in 'A'..'Z' && texte.getOrNull(debut - 3)?.isLetterOrDigit() != true) debut -= 2
        trouves += debut..fin
    }
    for (m in MELE.findAll(vu)) if (!PAS_MELE.matches(m.value)) trouves += m.range
    // De la fin vers le début ; ce qui se chevauche ne fait qu'un masque.
    val fondus = mutableListOf<IntRange>()
    for (r in trouves.sortedBy { it.first }) {
        val avant = fondus.lastOrNull()
        if (avant != null && r.first <= avant.last + 1) fondus[fondus.lastIndex] = avant.first..maxOf(avant.last, r.last)
        else fondus += r
    }
    return fondus.asReversed().fold(texte) { s, r -> s.replaceRange(r, "[code]") }
}

private fun masquer(texte: String, motif: Regex, remplace: String, groupe: Int = 0): String {
    val trouves = motif.findAll(plat(texte)).mapNotNull { it.groups[groupe]?.range }.toList()
    return trouves.asReversed().fold(texte) { s, r -> s.replaceRange(r, remplace) }
}

/**
 * Retire codes de colis et de retrait, codes reçus par SMS, accès de la maison, banque et liens.
 * [codes] : les codes de colis connus. Dans le doute on masque.
 */
fun nettoyerAvantEnvoi(texte: String, codes: Collection<String> = emptyList()): String {
    var s = LIEN.replace(texte, "[lien]")
    s = IBAN.replace(s) { if (it.value.count(Char::isDigit) >= 10) "[iban]" else it.value }
    s = CARTE.replace(s, "[carte]")
    for (c in codes.filter { it.length >= 4 }) {
        s = Regex(c.map { Regex.escape(it.toString()) }.joinToString("[ \\-]?"), RegexOption.IGNORE_CASE).replace(s, "[code]")
    }
    s = masquer(s, SECRET, "[secret]", 3)
    // Phrase par phrase pour la clé cachée.
    s = s.split(Regex("(?<=[.!?\n])")).joinToString("") {
        if (CLE_CACHEE.containsMatchIn(plat(it))) " [accès retiré]" else it
    }.trim()
    if (CONTEXTE_CODE.containsMatchIn(plat(s))) {
        val trouves = CODE.findAll(plat(s)).filter { !PAS_UN_CODE.matches(it.value) }.map { it.range }.toList()
        s = trouves.asReversed().fold(s) { acc, r -> acc.replaceRange(r, "[code]") }
    }
    return masquerSuites(masquer(s, EN_LETTRES, "[code]"))
}

private fun cle(vararg parts: String) = MessageDigest.getInstance("SHA-256")
    .digest(parts.joinToString("\u0000").toByteArray()).take(12).joinToString("") { "%02x".format(it) }

private fun chiffresSeuls(s: String) = chiffres(s).filter { it != '+' }.takeLast(9)

/** Cochée : par son numéro, sinon par son nom entier. Un prénom commun ne suffit pas pour laisser partir. */
private fun cochee(personnes: List<Personne>, m: Message) = personnes.firstOrNull { p ->
    p.cochee && (
        (m.numero.isNotEmpty() && p.numero.isNotEmpty() && chiffresSeuls(p.numero) == chiffresSeuls(m.numero)) ||
            plat(p.nom).trim() == plat(m.qui).trim()
        )
}

/** Les conversations qui peuvent partir : seulement des lignes jamais envoyées ([dejaPartis]). */
fun quiPeutPartir(
    messages: List<Message>, personnes: List<Personne>, reglage: ReglageEnvoi, dejaPartis: Set<String>,
    codes: Collection<String>, zone: ZoneId,
): List<Fil> {
    if (!reglage.ouvert) return emptyList()
    val vues = dejaPartis.toMutableSet()
    val fils = LinkedHashMap<String, Fil>()
    for (m in messages.sortedBy { it.at }) {
        if (m.canal == Canal.APPEL_MANQUE || m.canal == Canal.NOTIFICATION || m.texte.isBlank()) continue
        val nom = if (m.groupe) {
            m.qui.takeIf { plat(it) in reglage.groupes.map(::plat) } ?: continue
        } else {
            cochee(personnes, m)?.nom ?: continue
        }
        if (!m.envoye && estPiege(m.texte)) continue
        val id = (if (m.groupe) "g:" else "p:") + cle(plat(nom))
        // Le même message vu par sa notification et par la lecture des SMS.
        val k = cle(id, plat(m.texte).filter(Char::isLetterOrDigit), m.at.jour(zone).toString(), "${m.envoye}")
        if (!vues.add(k)) continue
        val fil = fils.getOrPut(id) { Fil(id, nettoyerAvantEnvoi(nom, codes), m.appli, m.groupe, emptyList()) }
        fils[id] = fil.copy(lignes = fil.lignes + Ligne(k, m.at, m.envoye, nettoyerAvantEnvoi(m.texte, codes)))
    }
    return fils.values.map { it.copy(lignes = it.lignes.takeLast(10).map { l -> l.copy(texte = l.texte.take(300)) }) }
}

/** Les mails qui peuvent partir : adressés à lui, ni pub ni automatiques, jamais deux fois. */
fun mailsAEnvoyer(
    mails: List<Mail>, moi: String, reglage: ReglageEnvoi, dejaPartis: Set<String>, codes: Collection<String>,
): List<Fil> {
    if (!reglage.ouvert) return emptyList()
    return mails.distinctBy { it.id }.filter {
        cle("mail", it.id) !in dejaPartis && it.ics.isEmpty() && pourMoi(it, moi) && !estAutomatique(it) &&
            !estPiege("${it.sujet} ${it.texte}")
    }.map {
        val texte = nettoyerAvantEnvoi("${it.sujet}\n${sansCitations(it.texte)}", codes).take(600)
        Fil("m:" + cle(it.id), nettoyerAvantEnvoi(nomDe(it.de), codes), "Mail", false, listOf(Ligne(cle("mail", it.id), it.at, false, texte)))
    }
}

/** Cinq conversations par appel, comme le lecteur. Les clés des lignes sont à retenir après une réponse lue. */
fun paquets(fils: List<Fil>) = fils.chunked(5)

data class AFaire(
    val titre: String, val jour: LocalDate?, val heure: LocalTime?, val lieu: String, val sur: Double,
) {
    val rendezVous get() = heure != null || Regex("rendez|rdv").containsMatchIn(plat(titre))
}

data class Avis(
    val id: String, val attend: Boolean, val repondu: Boolean, val confiance: Double, val raison: String,
    val faire: List<AFaire>, val espace: Espace?, val info: String, val piege: Boolean,
)

private fun texteCourt(v: Any?, max: Int) =
    (v as? String).orEmpty().replace(Regex("[\\p{Cntrl}\\p{Cf}\\s]+"), " ").replace(LIEN, "").trim().take(max)

private fun proportion(v: Any?) = (v as? Double)?.takeIf { it in 0.0..1.0 } ?: 0.0

/**
 * La réponse du modèle. Null : illisible, on réessaiera. Un avis sur une conversation non envoyée, ou sans les
 * deux booléens, est jeté ; une date ou une heure mal formée est ignorée.
 */
fun lireAvis(reponse: String, envoyes: Set<String>): List<Avis>? {
    val debut = reponse.indexOf('{')
    val fin = reponse.lastIndexOf('}')
    if (debut < 0 || fin < debut) return null
    val racine = runCatching { Json.lire(reponse.substring(debut, fin + 1)) }.getOrNull() as? Map<*, *> ?: return null
    val liste = racine["c"] as? List<*> ?: return null
    return liste.mapNotNull { e ->
        val o = e as? Map<*, *> ?: return@mapNotNull null
        val id = (o["id"] as? String)?.takeIf { it in envoyes } ?: return@mapNotNull null
        val attend = o["attend"] as? Boolean ?: return@mapNotNull null
        val repondu = o["repondu"] as? Boolean ?: return@mapNotNull null
        val faire = (o["faire"] as? List<*>).orEmpty().take(2).mapNotNull { f ->
            val x = f as? Map<*, *> ?: return@mapNotNull null
            val titre = texteCourt(x["titre"], 120)
            if (titre.isEmpty() || estPiege(titre)) return@mapNotNull null
            val jour = (x["date"] as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val heure = (x["heure"] as? String)?.takeIf { Regex("\\d\\d:\\d\\d").matches(it) }
                ?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            AFaire(titre, jour, heure.takeIf { jour != null }, texteCourt(x["lieu"], 80), proportion(x["sur"]))
        }
        val espace = when (o["espace"]) {
            "pro" -> Espace.PRO
            "perso" -> Espace.PERSO
            else -> null
        }
        Avis(
            id, attend, repondu, proportion(o["confiance"]), texteCourt(o["raison"], 60), faire, espace,
            texteCourt(o["info"], 160), o["piege"] == true,
        )
    }.distinctBy { it.id }
}
