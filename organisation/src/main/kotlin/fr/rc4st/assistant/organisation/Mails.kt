package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Un mail lu. [de] et [a] tels qu'en en-tête ; [entetes] : ceux que le fournisseur donne. */
data class Mail(
    val id: String,
    val de: String,
    val a: String,
    val sujet: String,
    val texte: String,
    val at: Long,
    val entetes: Map<String, String> = emptyMap(),
    val ics: List<String> = emptyList(),
) {
    override fun toString() = "Mail($id, $at)"
}

fun adresse(v: String) = (Regex("<([^>]+)>").find(v)?.groupValues?.get(1) ?: v).trim().lowercase()

fun nomDe(v: String): String =
    Regex("""^"?([^"<]*?)"?\s*<[^>]+>$""").find(v.trim())?.groupValues?.get(1)?.trim()?.ifEmpty { null }
        ?: adresse(v).substringBefore('@').ifEmpty { "?" }

/** La même boîte, écrite autrement (points et « +x » chez Gmail). */
fun canonique(adresse: String): String {
    val local = adresse.lowercase().substringBefore('@')
    var domaine = adresse.lowercase().substringAfter('@', "")
    if (domaine.isEmpty()) return local
    if (domaine == "googlemail.com") domaine = "gmail.com"
    var l = local.substringBefore('+')
    if (domaine == "gmail.com") l = l.replace(".", "")
    return "$l@$domaine"
}

private val ROBOT = Regex(
    """(^|[._+\-])(no-?reply|ne-?pas-?repondre|nepasrepondre|donotreply|do-not-reply|notifications?|newsletters?|news|marketing|mailer-daemon|bounces?|alertes?|alerts?)([._+\-]|@)""",
    RegexOption.IGNORE_CASE,
)

/** Publicité ou envoi automatique. */
fun estAutomatique(m: Mail): Boolean {
    val h = m.entetes.mapKeys { it.key.lowercase() }
    val auto = h["auto-submitted"].orEmpty()
    return !h["list-unsubscribe"].isNullOrEmpty() || !h["list-id"].isNullOrEmpty() ||
        Regex("bulk|list|junk", RegexOption.IGNORE_CASE).containsMatchIn(h["precedence"].orEmpty()) ||
        (auto.isNotBlank() && auto.trim().lowercase() != "no") ||
        ROBOT.containsMatchIn(adresse(m.de).substringBefore('@') + "@")
}

fun pourMoi(m: Mail, moi: String) = moi.isNotEmpty() && m.a.split(',').any { canonique(adresse(it)) == canonique(moi) }

private val COUPURE = Regex(
    """^\s*(le\s.{4,160}a\s+ecrit\s*:|on\s.{4,160}wrote\s*:|-{2,}\s*(original message|message d'origine|message transf)|_{5,}|de\s*:\s.*@|from\s*:\s.*@|envoye (depuis|de) mon|sent from my)""",
)

/** Sans les citations ni la signature d'appareil. */
fun sansCitations(texte: String): String {
    val lignes = texte.replace("\r", "").split("\n")
    val garde = mutableListOf<String>()
    for ((i, l) in lignes.withIndex()) {
        if (l.trimStart().startsWith(">")) continue
        val x = plat(l)
        val surDeux = plat(l + " " + lignes.getOrElse(i + 1) { "" })
        if (garde.any { it.isNotBlank() } &&
            (COUPURE.containsMatchIn(x) || (COUPURE.containsMatchIn(surDeux) && Regex("^\\s*(le|on)\\s").containsMatchIn(x)))
        ) break
        garde += l
    }
    return garde.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().take(1500)
}

/** Un événement d'un fichier .ics. */
data class Resa(
    val uid: String,
    val jour: LocalDate,
    val heure: LocalTime?,
    val titre: String,
    val lieu: String,
    val detail: String,
    val sequence: Int,
    val annule: Boolean,
)

private val DATE_ICS = Regex("""^(\d{4})(\d\d)(\d\d)(?:T(\d\d)(\d\d)(\d\d)?(Z)?)?$""")

/** Heure « Z » convertie ; sinon prise pour l'heure d'ici (le TZID n'est pas lu). */
fun lireIcs(texte: String, zone: ZoneId): List<Resa> {
    val deplie = texte.replace(Regex("\r?\n[ \t]"), "")
    val methode = Regex("^METHOD:(.+)$", RegexOption.MULTILINE).find(deplie)?.groupValues?.get(1)?.trim()?.uppercase()
    val sortie = mutableListOf<Resa>()
    var cur: MutableMap<String, String>? = null
    for (ligne in deplie.split(Regex("\r?\n"))) {
        if (ligne.startsWith("BEGIN:VEVENT")) cur = mutableMapOf()
        else if (ligne.startsWith("END:VEVENT")) {
            val e = cur ?: continue
            cur = null
            val d = DATE_ICS.find(e["DTSTART"]?.trim() ?: continue)?.groupValues ?: continue
            val quand = runCatching {
                var jour = LocalDate.of(d[1].toInt(), d[2].toInt(), d[3].toInt())
                var heure = if (d[4].isEmpty()) null else LocalTime.of(d[4].toInt(), d[5].toInt())
                if (d[7].isNotEmpty() && heure != null) {
                    val ici = jour.atTime(heure).toInstant(ZoneOffset.UTC).atZone(zone)
                    jour = ici.toLocalDate()
                    heure = ici.toLocalTime()
                }
                jour to heure
            }.getOrNull() ?: continue
            fun t(cle: String) = e[cle].orEmpty().replace("\\n", "\n").replace(Regex("\\\\([,;\\\\])"), "$1").trim()
            sortie += Resa(
                e["UID"]?.trim().orEmpty(), quand.first, quand.second, t("SUMMARY"), t("LOCATION"), t("DESCRIPTION"),
                e["SEQUENCE"]?.trim()?.toIntOrNull() ?: 0,
                methode == "CANCEL" || e["STATUS"].orEmpty().contains("CANCELLED", true),
            )
        } else {
            val c = cur ?: continue
            val m = Regex("^([A-Z\\-]+)((?:;[^:]*)?):(.*)$").find(ligne) ?: continue
            c.putIfAbsent(m.groupValues[1], m.groupValues[3])
        }
    }
    return sortie
}

private val VOCABULAIRE = Regex("""reserv|booking|confirm|depart|tee|annul|modifi|cancel""")

/** [mots] : ce qu'il réserve (« golf » par défaut). */
fun estReservation(m: Mail, mots: List<String>): Boolean {
    val w = mots.map { plat(it).trim() }.filter { it.length > 1 }
    val tout = plat("${m.sujet} ${m.de} ${m.texte}")
    return w.any { it in tout } && VOCABULAIRE.containsMatchIn(plat("${m.sujet} ${m.texte}"))
}
