package fr.rc4st.assistant.modeles

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal fun cout(t: Tarif, entree: Long, cache: Long, sortie: Long, ecrits: Long = 0): Long =
    (entree * t.entree + cache * t.cache + sortie * t.sortie + ecrits * t.ecriture + 999_999) / 1_000_000

/** Majorant : un jeton couvre au moins un octet, plus l'habillage du message. */
internal fun coutMaximal(t: Tarif, d: Demande): Long {
    val tout = d.systeme + d.memoire + d.texte + d.schema + d.echanges.joinToString("") { it.dit + it.reponse } +
        d.outils.joinToString("") { it.nom + it.description + it.schema } +
        d.tours.joinToString("") { t -> Json.ecrire(t.suite) + t.retours.joinToString("") { it.second.texte } }
    // L'habillage des outils, ajouté par le fournisseur, compte aussi.
    val habillage = if (d.outils.isEmpty()) 0L else 800L + 100L * d.outils.size
    val entree = tout.toByteArray().size + 64L * (1 + d.echanges.size + 2 * d.tours.size) + habillage
    return cout(t.copy(entree = maxOf(t.entree, t.cache, t.ecriture)), entree, 0, d.maxJetonsSortie.toLong())
}

/**
 * Ce qu'une recherche peut lire : les résultats et jusqu'à trois pages de 12 000 jetons, relus à chaque
 * étape. Un majorant large.
 */
private const val LECTURE_RECHERCHE = 350_000L
private const val SORTIE_RECHERCHE = 4_500L
const val RECHERCHES_MAX = 4L

internal fun coutMaximalRecherche(t: Tarif): Long =
    cout(t, LECTURE_RECHERCHE, 0, SORTIE_RECHERCHE) + RECHERCHES_MAX * t.recherche

class Budget(
    private val config: Configuration,
    private val signaler: (Signal) -> Unit,
    private val registre: Registre? = null,
) {
    private class Mois {
        var global = 0L
        var reserve = 0L
        var alerte = false
        val roles = HashMap<Role, Long>()
    }

    inner class Reservation internal constructor(
        internal val mois: YearMonth, internal val role: Role, internal val montant: Long, internal val surReserve: Boolean,
    )

    private val parMois = HashMap<YearMonth, Mois>()
    private fun moisDe(at: Long, fuseau: ZoneId = config.fuseau) = YearMonth.from(Instant.ofEpochMilli(at).atZone(fuseau))

    init {
        registre?.lire("budget")?.lines()?.forEach { ligne ->
            val c = ligne.split(' ')
            runCatching {
                val m = Mois()
                m.global = c[1].toLong()
                m.reserve = c[2].toLong()
                m.alerte = c[3] == "1"
                c.drop(4).forEach { p -> m.roles[Role.valueOf(p.substringBefore(':'))] = p.substringAfter(':').toLong() }
                parMois[YearMonth.parse(c[0])] = m
            }
        }
    }

    /** Les trois derniers mois suffisent. */
    private fun garder() {
        registre?.ecrire(
            "budget",
            parMois.entries.sortedByDescending { it.key }.take(3).joinToString("\n") { (mois, m) ->
                "$mois ${m.global} ${m.reserve} ${if (m.alerte) 1 else 0}" +
                    m.roles.entries.joinToString("") { " ${it.key}:${it.value}" }
            },
        )
    }

    /** Vérifie et débite d'un seul tenant : deux appels ne peuvent pas dépasser ensemble. */
    @Synchronized
    fun reserver(role: Role, montant: Long, at: Long): Reservation? {
        val mois = moisDe(at)
        val m = parMois.getOrPut(mois) { Mois() }
        if ((m.roles[role] ?: 0) + montant > (config.roles[role]?.plafondMensuel ?: 0)) return null
        val surReserve = m.global + montant > config.plafondGlobal
        if (surReserve && (role != Role.RAPIDE || m.reserve + montant > config.reserveRapide)) return null
        if (surReserve) m.reserve += montant else m.global += montant
        m.roles.merge(role, montant, Long::plus)
        garder()
        return Reservation(mois, role, montant, surReserve)
    }

    fun regulariser(r: Reservation, reel: Long) {
        val alerter = synchronized(this) {
            val m = parMois.getValue(r.mois)
            val ecart = reel - r.montant
            if (r.surReserve) m.reserve += ecart else m.global += ecart
            m.roles.merge(r.role, ecart, Long::plus)
            val franchi = !m.alerte && reel > 0 && m.global * 5 >= config.plafondGlobal * 4
            if (franchi) m.alerte = true
            garder()
            franchi
        }
        if (alerter) signaler(Signal.BudgetA80(r.mois.toString()))
    }

    /** Dépense du mois, réserve comprise, réservations en cours incluses. */
    @Synchronized
    fun depense(at: Long): Long = parMois[moisDe(at)]?.let { it.global + it.reserve } ?: 0
}
