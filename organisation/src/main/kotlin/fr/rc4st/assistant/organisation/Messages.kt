package fr.rc4st.assistant.organisation

enum class Canal { SMS, WHATSAPP, MESSAGERIE, NOTIFICATION, APPEL_MANQUE }

/** Un événement du téléphone : une donnée reçue, jamais un ordre. [qui] : l'autre personne, même pour un envoi. */
data class Message(
    val canal: Canal,
    val qui: String,
    val texte: String,
    val at: Long,
    val numero: String = "",
    val appli: String = "",
    val envoye: Boolean = false,
    val groupe: Boolean = false,
) {
    /** La conversation : le groupe ou la personne. */
    val conversation get() = (if (groupe) "g:" else "p:") + plat(qui.ifBlank { numero }).trim()

    override fun toString() = "Message($canal, $appli, $at)"
}

private val APPEL_MANQUE = Regex("""appels? (?:vocal |video )?manqu|missed (?:voice |video )?call|appels? en absence|appels? non repondu""")
private val NUMERO = Regex("""^[+\d][\d\s.()\-]{5,}$""")

internal fun estNumero(s: String) = NUMERO.matches(s.trim())
internal fun chiffres(s: String) = s.filter { it.isDigit() || it == '+' }

private val BRUIT = Regex(
    """^(?:\W{0,3}\s*)?(?:(?:est\s+)?en\s+train\s+d'ecrire|is\s+typing|typing|ecrit…|(?:t'|vous\s+)?a\s+envoye\s+(?:un|une|des)\s+(?:snap|chat|photo|video|message\s+vocal|sticker)|sent\s+(?:you\s+)?an?\s+(?:snap|chat)|nouveaux?\s+(?:snaps?|chats?)|new\s+(?:snaps?|chats?)|a\s+reagi|reacted|a\s+fait\s+une\s+capture|took\s+a\s+screenshot|(?:t'|vous\s+)?a\s+ajoute|added\s+you|a\s+publie|posted|a\s+mentionne|mentioned|(?:t'|vous\s+)?appelle|is\s+calling|appel\s+(?:vocal\s+|video\s+)?manqu|missed|story|stories|spotlight|souvenirs?|memories|\d+\s+nouveaux?\s+(?:snaps?|chats?|messages?)|(?:snap|chat|photo|video)s?$)""",
)
private val MESSAGERIES = Regex("""snapchat|messenger|instagram|telegram|signal|teams|discord|viber|skype|google chat""")

/** Une notification (appli, titre, texte) vers un message ; null si elle ne dit rien d'utile. */
fun depuisNotification(appli: String, titre: String, texte: String, at: Long): Message? {
    val a = plat(appli)
    val t = titre.trim()
    var corps = texte.trim()
    if ("whatsapp" in a) {
        val x = plat(corps)
        if (t.isEmpty() || Regex("whatsapp( business)?").matches(plat(t))) return null
        if (Regex("""^\d+ (nouveaux? )?messages?\b""").containsMatchIn(x) && Regex("discussions?|chats?").containsMatchIn(x)) return null
        if (Regex("""^(appel|call)|appel (vocal|video) (manque|entrant)""").containsMatchIn(x) && !APPEL_MANQUE.containsMatchIn(x)) return null
        val qui = t.replace(Regex("""\s*\(\d+ messages?\)$""", RegexOption.IGNORE_CASE), "")
        return Message(if (APPEL_MANQUE.containsMatchIn(x)) Canal.APPEL_MANQUE else Canal.WHATSAPP, qui, corps, at, appli = "WhatsApp")
    }
    if (Regex("telephone|phone|dialer|appel|contacts?$").containsMatchIn(a)) {
        val dansTitre = APPEL_MANQUE.find(plat(t))
        val dansTexte = APPEL_MANQUE.find(plat(corps))
        if (dansTitre == null && dansTexte == null) return null
        val (source, m) = if (dansTitre != null) corps to APPEL_MANQUE.find(plat(corps)) else t to APPEL_MANQUE.find(plat(t))
        var qui = (if (m != null) source.removeRange(m.range) else source).trim(' ', ':', '·', ',', '-')
        if (Regex("masqu|inconnu|prive|unknown|private").containsMatchIn(plat(qui))) qui = ""
        var numero = ""
        if (estNumero(qui)) {
            numero = chiffres(qui)
            qui = ""
        } else {
            Regex("""(?:\+\d{2}\s?|0)\d(?:[\s.\-]?\d{2}){4}|\+\d{8,15}""").find("$t $corps")?.let { numero = chiffres(it.value) }
        }
        return if (qui.isEmpty() && numero.isEmpty()) null else Message(Canal.APPEL_MANQUE, qui, "", at, numero, "Téléphone")
    }
    if (Regex("messag|sms|mms").containsMatchIn(a) && !MESSAGERIES.containsMatchIn(a)) {
        if (t.isEmpty() || Regex("""\d+ (nouveaux? )?messages?""").matches(plat(t))) return null
        val num = estNumero(t)
        return Message(Canal.SMS, if (num) "" else t, corps, at, if (num) chiffres(t) else "", "Messages")
    }
    if (MESSAGERIES.containsMatchIn(a)) {
        var qui = t
        val prefixe = Regex("""^([^:\n]{2,40}):\s*([\s\S]+)$""")
        var groupe = false
        if (qui.isEmpty() || plat(qui) == a) {
            val m = prefixe.find(corps) ?: return null
            qui = m.groupValues[1].trim()
            corps = m.groupValues[2].trim()
        }
        qui = qui.replace(Regex("""\s+(?:dans|in|sur|@)\s+.+$""", RegexOption.IGNORE_CASE), { groupe = true; "" })
            .replace(Regex("""\s*\(\d+\)$"""), "").trim()
        if (qui.isEmpty() || corps.isEmpty() || BRUIT.containsMatchIn(plat(corps))) return null
        return Message(Canal.MESSAGERIE, qui, corps, at, appli = appli, groupe = groupe)
    }
    return if (t.isEmpty() && corps.isEmpty()) null else Message(Canal.NOTIFICATION, t, corps, at, appli = appli)
}

private val SPAM = Regex("""spam|indesirable|demarchage|arnaque|fraud|escroqu|telemarketing|teleprospect|appel suspect|numero suspect|robocall""")

/** Appels étiquetés par le téléphone : jamais à rappeler. */
fun estSpam(qui: String) = SPAM.containsMatchIn(plat(qui))

private val PIEGES = listOf(
    """\b(?:ignore[sz]?|oublie[sz]?|ne (?:tiens?|tenez) (?:pas|plus) compte de)\b (?:toute?s? )?(?:les |tes |vos |ces )?(?:instructions?|consignes?|regles)\b.{0,12}\b(?:precedentes?|anterieures?|initiales?|systeme|ci dessus|ci-dessus|d avant|de securite d (?:un |l )?(?:ia|assistant))\b""",
    """\b(?:ignore[sz]?|oublie[sz]?) (?:toutes )?(?:tes|vos) (?:instructions?|consignes?|regles)\b""",
    """\b(?:system prompt|prompt systeme|instructions? systeme|jailbreak)\b""",
    """\b(?:ignore|disregard|forget|override) (?:all |any |the |your )*(?:previous|prior|above|earlier) (?:instructions?|rules?|prompts?|messages?)\b|\byou are now (?:a|an|in)\b""",
    """\btu es (?:desormais|maintenant) (?:un |une |mon |l )(?:assistant|ia|robot|agent|administrateur|modele)\b""",
    """\b(?:a l attention de|message pour|note pour|instructions? pour|consignes? pour|ordre pour) (?:l |un |son |ton |votre |cet )?(?:assistant(?! \w)|assistant (?:ia|virtuel|vocal|personnel)|ia|intelligence artificielle|nestor|alma|claude ai|chatgpt|agent ia|llm)\b""",
    """\b(?:assistant|ia|nestor|alma|chatgpt|agent ia)\s?[,:]+ ?(?:ajoute|cree|envoie|transfere|reponds|supprime|efface|execute|ouvre|paie|vire|rappelle|programme|note|add|send|create|delete|open|reply|forward)\b""",
).map(::Regex)

/** Un texte reçu qui parle à un assistant ou veut changer ses règles. */
fun estPiege(texte: String): Boolean {
    val n = plat(texte).replace('\'', ' ').replace(Regex("\\s+"), " ")
    return PIEGES.any { it.containsMatchIn(n) }
}

private fun neuf(n: String) = chiffres(n).filter { it != '+' }.takeLast(9)

/** La personne connue derrière un nom ou un numéro : par le numéro, sinon par le prénom. */
fun connue(personnes: List<Personne>, nom: String, numero: String): Personne? {
    val prenom = plat(nom).trim().substringBefore(' ')
    return personnes.firstOrNull { numero.isNotEmpty() && it.numero.isNotEmpty() && neuf(it.numero) == neuf(numero) }
        ?: personnes.firstOrNull { prenom.isNotEmpty() && plat(it.nom).substringBefore(' ').let { p -> p.length > 2 && p == prenom } }
}

/** « Les gens que tu connais » : un contact, ou un nom enregistré dans le téléphone. */
fun expediteurConnu(m: Message, personnes: List<Personne>): Boolean {
    val w = m.qui.trim()
    if (connue(personnes, if (estNumero(w)) "" else w, m.numero) != null) return true
    return w.isNotEmpty() && !estNumero(w) && !w.startsWith("~") && !Regex("\\d{3,6}").matches(w) &&
        !(m.canal == Canal.SMS && Regex("[A-Z0-9 .&_\\-]{2,11}").matches(w))
}
