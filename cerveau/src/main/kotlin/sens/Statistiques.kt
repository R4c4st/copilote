package fr.rc4st.assistant.cerveau.sens

import fr.rc4st.assistant.cerveau.Chose
import fr.rc4st.assistant.cerveau.EtatChose
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Hypothese
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import kotlin.math.abs
import kotlin.math.sqrt

internal const val MINIMUM = 8
internal const val SEMAINES = 3
internal const val DEMI_VIE = 30.0
private const val Z = 1.96 // 95 %
private const val ECART_UTILE = 0.15

/** On ne regarde que les douze dernières semaines : une habitude change. */
private const val FENETRE = 84 * 86_400_000L

/** Un constat doit déjà avoir été vrai une et deux semaines plus tôt : relire chaque jour finit sinon par trouver du hasard. */
private val RECULS = listOf(7, 14).map { it * 86_400_000L }

internal fun stables(evts: List<Evenement>, at: Long, calcul: (List<Evenement>, Long) -> List<Hypothese>): List<Hypothese> {
    var tenues = lesPlusFortes(calcul(connus(evts, at), at))
    for (recul in RECULS) {
        if (tenues.isEmpty()) return tenues
        val avant = calcul(connus(evts, at - recul), at - recul).map { it.cle }.toSet()
        tenues = tenues.filter { it.cle in avant }
    }
    return tenues
}

/** Toujours ouverte alors que son premier jour prévu est passé : elle compte, sinon le tableau serait trop beau. */
internal fun enRetard(c: Chose, at: Long, zone: ZoneId) =
    c.etat == EtatChose.OUVERTE && c.premierePrevue != null && jour(c.premierePrevue, zone).isBefore(jour(at, zone))

internal fun jour(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

private fun semaine(ms: Long, zone: ZoneId) =
    jour(ms, zone).let { it.get(IsoFields.WEEK_BASED_YEAR) * 100 + it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }

internal fun recente(c: Chose, at: Long) = at - (c.premierePrevue ?: c.notee) < FENETRE

internal fun connus(evts: List<Evenement>, at: Long) = evts.filter { it.survenu <= at && it.contenu != null }

/** Faite au plus tard le jour d'abord prévu, sans report. */
internal fun aLheure(c: Chose, zone: ZoneId): Boolean =
    c.etat == EtatChose.FAITE && c.reports == 0 && c.premierePrevue != null &&
        !jour(c.finie!!, zone).isAfter(jour(c.premierePrevue, zone))

/** Chose datée récente dont on connaît la suite : faite, abandonnée, reportée ou en retard. La nuit (0 h à 5 h) est ignorée. */
internal fun observations(choses: Collection<Chose>, at: Long, zone: ZoneId) = choses.filter {
    it.premierePrevue != null && at - it.premierePrevue < FENETRE &&
        (it.finie != null || it.reports > 0 || enRetard(it, at, zone)) &&
        Instant.ofEpochMilli(it.premierePrevue).atZone(zone).hour >= 5
}

private fun wilson(k: Int, n: Int): Pair<Double, Double> {
    val p = k.toDouble() / n
    val d = 1 + Z * Z / n
    val centre = p + Z * Z / (2 * n)
    val marge = Z * sqrt(p * (1 - p) / n + Z * Z / (4.0 * n * n))
    return (centre - marge) / d to (centre + marge) / d
}

internal class Ecart(val k: Int, val n: Int, val kAutres: Int, val nAutres: Int) {
    val sens = k.toDouble() / n - kAutres.toDouble() / nAutres

    /** 0,3 plus l'écart des deux parts, amorti quand le petit groupe est maigre (n / (n + 8)), au plus 0,9. */
    val confiance: Double
        get() = minOf(n, nAutres).let { m -> (0.3 + abs(sens) * m / (m + 8)).coerceIn(0.3, 0.9) }
}

/**
 * Compare la part de [oui] dans [groupe] et dans [reste]. Null sous les seuils, ou tant que les deux
 * intervalles de Wilson se recouvrent. [dateDe] sert à exiger un groupe étalé sur plusieurs semaines.
 */
internal fun comparer(
    groupe: List<Chose>,
    reste: List<Chose>,
    zone: ZoneId,
    dateDe: (Chose) -> Long,
    oui: (Chose) -> Boolean,
): Ecart? {
    if (groupe.size < MINIMUM || reste.size < MINIMUM) return null
    if (groupe.map { semaine(dateDe(it), zone) }.distinct().size < SEMAINES) return null
    val k = groupe.count(oui)
    val autres = reste.count(oui)
    val (bas, haut) = wilson(k, groupe.size)
    val (basAutres, hautAutres) = wilson(autres, reste.size)
    if (bas <= hautAutres && haut >= basAutres) return null
    return Ecart(k, groupe.size, autres, reste.size).takeIf { abs(it.sens) >= ECART_UTILE }
}

// Comparaisons multiples : plus on teste de groupes, plus un écart dû au hasard passe ; on ne garde que 3 par sens.
internal fun lesPlusFortes(hypotheses: List<Hypothese>) =
    hypotheses.sortedWith(compareByDescending<Hypothese> { it.confiance }.thenBy { it.cle }).take(3)
