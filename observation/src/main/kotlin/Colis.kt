package fr.rc4st.assistant.observation

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class EtatColis { EXPEDIE, RELAIS, LIVRE }

data class InfoColis(
    val transporteur: String?, val vendeur: String?, val etat: EtatColis?, val numero: String?,
    val code: String?, val limite: LocalDate?, val lieu: String? = null,
)

private val TRANSPORTEURS = listOf(
    "mondial_relay" to "mondial ?relay", "chronopost" to "chronopost", "colissimo" to "colissimo",
    "dpd" to "\\bdpd\\b", "ups" to "\\bups\\b", "relais_colis" to "relais colis", "amazon" to "amazon",
).map { (n, m) -> n to Regex(m) }
private val VENDEURS = listOf("amazon", "vinted", "zalando", "fnac", "leboncoin", "cdiscount", "decathlon")

private val RELAIS = Regex(
    """disponible|vous attend|a retirer|pret a etre retire|(arrive|depose|livre) (au|a votre|en|dans (le|votre|un)) (point|relais|locker|casier|consigne)""",
)
private val LIVRE = Regex("""(a ete|est|bien) (livre|remis|distribue|retire)""")
private val EXPEDIE = Regex("""expedie|en route|en chemin|en cours (d'acheminement|de livraison)|pris en charge|sera livre|livraison prevue""")

private val NUMEROS = listOf(
    """\b\d{3}-\d{7}-\d{7}\b""", """\b1Z[A-Z0-9]{16}\b""", """\bX[A-Z]\d{9}[A-Z]{2}\b""", """\b[5689][A-Z]\d{11}\b""",
    """(?:n°|no\.?|numéro|numero|suivi|colis)\s*(?:de suivi\s*)?:?\s*((?=[A-Z]*(?:\d[A-Z]*){6})[A-Z0-9]{8,20})\b""",
).map { Regex(it, RegexOption.IGNORE_CASE) }

private val CODE_RETRAIT = Regex(
    """code(?: (?:de |d')?(?:retrait|ouverture)| secret| colis| pin)?\s*(?:est|:)?\s*((?=[A-Z]*\d)[A-Z0-9]{4,8})\b""",
    RegexOption.IGNORE_CASE,
)
private val MOIS = listOf(
    "janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout", "septembre", "octobre", "novembre", "decembre",
)
private val LIMITE = Regex(
    """(?:avant le|jusqu'au|jusqu'a|au plus tard le)\s+(?:(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)\s+)?""" +
        """(\d{1,2})(?:er)?(?:/(\d{1,2})(?:/(\d{2,4}))?| (${MOIS.joinToString("|")})(?: (\d{4}))?)""",
)

private fun dateLimite(s: String, at: Long, zone: ZoneId): LocalDate? {
    val m = LIMITE.find(s)?.groupValues ?: return null
    val jour = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val mois = m[2].toIntOrNull() ?: (MOIS.indexOf(m[4]) + 1)
    val annee = (m[3] + m[5]).toIntOrNull()?.let { if (it < 100) 2000 + it else it }
    return try {
        val d = LocalDate.of(annee ?: jour.year, mois, m[1].toInt())
        if (annee == null && d.isBefore(jour.minusDays(30))) d.plusYears(1) else d
    } catch (_: DateTimeException) {
        null
    }
}

private val LIEU_RETRAIT = Regex(
    """(?i:point relais|point de retrait|relais|locker|consigne|casier)\s*:?\s+""" +
        """(\p{Lu}[\p{L}\d'’-]*(?:\s+(?:(?:de|du|des|la|le|les)\s+)?[\p{Lu}\d][\p{L}\d'’-]*){0,4})""",
)

/** Le lieu de retrait, seulement s'il est écrit avec une majuscule après « relais », « locker »… */
private fun lieuDe(texte: String) = LIEU_RETRAIT.findAll(texte).map { it.groupValues[1] }
    .firstOrNull { it !in setOf("Colis", "Relay", "Pickup") }

/** Null tant qu'il n'y a pas à la fois une enseigne, un mot de colis et quelque chose à en dire. */
fun lireColis(expediteur: String, texte: String, at: Long, zone: ZoneId): InfoColis? {
    val s = simplifier("$expediteur : $texte")
    if (!Regex("colis|commande|livraison|paquet|point relais").containsMatchIn(s)) return null
    val transporteur = TRANSPORTEURS.firstOrNull { it.second.containsMatchIn(s) }?.first
    val vendeur = VENDEURS.firstOrNull { Regex("\\b$it\\b").containsMatchIn(s) }
    if (transporteur == null && vendeur == null) return null
    val numero = NUMEROS.firstNotNullOfOrNull { r -> r.find(texte)?.let { it.groups.last()!!.value.uppercase() } }
    val corps = simplifier(texte)
    val etat = when {
        RELAIS.containsMatchIn(corps) -> EtatColis.RELAIS
        LIVRE.containsMatchIn(corps) -> EtatColis.LIVRE
        EXPEDIE.containsMatchIn(corps) -> EtatColis.EXPEDIE
        else -> null
    }
    // Un code de vérification ou de connexion n'est pas un code de retrait.
    val code = CODE_RETRAIT.find(texte)?.groupValues?.get(1)?.uppercase()
        ?.takeIf { !Regex("verification|connexion|confirmation|promo|reduction").containsMatchIn(corps) }
    if (etat == null && code == null) return null
    return InfoColis(transporteur, vendeur, etat, numero, code, dateLimite(corps, at, zone), lieuDe(texte))
}

private const val FENETRE_COLIS = 10 * 86_400_000L

internal class Suivi(val id: String, var info: InfoColis, var vu: Long)

/** Rassemble les messages d'un même colis. Deux candidats possibles : on ne fusionne pas. */
internal class Fusion {
    private val suivis = ArrayList<Suivi>()

    fun vider() = suivis.clear()

    /** Rejoue un état déjà écrit au journal. */
    fun reprendre(id: String, info: InfoColis, vu: Long) {
        val connu = suivis.firstOrNull { it.id == id }
        if (connu == null) {
            suivis.add(Suivi(id, info, vu))
        } else {
            connu.info = info
            connu.vu = maxOf(vu, connu.vu)
        }
    }

    /** Retiré ou écarté : seuls le même numéro ou le même code le reconnaissent encore. */
    fun clore(id: String) {
        suivis.firstOrNull { it.id == id }?.let { it.info = it.info.copy(etat = EtatColis.LIVRE) }
    }

    private fun trouver(n: InfoColis, at: Long): Suivi? {
        fun compatible(a: Any?, b: Any?) = a == null || b == null || a == b
        val proches = suivis.filter {
            compatible(it.info.numero, n.numero) && at - it.vu < 3 * FENETRE_COLIS
        }
        n.numero?.let { num -> proches.firstOrNull { it.info.numero == num }?.let { return it } }
        val libres = proches.filter { compatible(it.info.code, n.code) && compatible(it.info.transporteur, n.transporteur) }
        if (n.code != null) libres.filter { it.info.code == n.code }.singleOrNull()?.let { return it }
        return libres.filter {
            val memeEnseigne = if (n.vendeur != null) it.info.vendeur == n.vendeur
            else n.transporteur != null && it.info.transporteur == n.transporteur && it.info.vendeur == null
            // Un numéro d'un côté seulement et pas de vendeur commun : rien ne les relie.
            val relie = n.vendeur != null || (it.info.numero == null && n.numero == null)
            memeEnseigne && relie && it.info.etat != EtatColis.LIVRE && at - it.vu < FENETRE_COLIS
        }.singleOrNull()
    }

    /** Le colis à jour, ou null si le message n'apporte rien de neuf. */
    fun integrer(n: InfoColis, at: Long): Suivi? {
        val connu = trouver(n, at)
        if (connu == null) {
            val graine = n.numero ?: "${n.transporteur}|${n.vendeur}|${n.code ?: at}"
            return Suivi("colis:" + sceau("colis", graine), n, at).also { suivis.add(it) }
        }
        val avant = connu.info
        connu.info = InfoColis(
            n.transporteur ?: avant.transporteur, n.vendeur ?: avant.vendeur,
            // Un rappel arrivé en retard ne fait pas reculer le colis.
            listOfNotNull(avant.etat, n.etat).maxOrNull(), n.numero ?: avant.numero, n.code ?: avant.code,
            n.limite ?: avant.limite, n.lieu ?: avant.lieu,
        )
        connu.vu = maxOf(at, connu.vu)
        return connu.takeIf { it.info != avant }
    }
}
