package fr.rc4st.assistant.voix

import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.rendu.COLONNES
import fr.rc4st.assistant.rendu.MOT
import fr.rc4st.assistant.rendu.mettre
import fr.rc4st.assistant.ui.precision
import fr.rc4st.assistant.ui.quandLisible
import java.time.ZoneId
import kotlin.math.max

/*
 * La voix d'Alma, sans rien d'Android. Une seule règle : si le son est actif, elle parle et rien ne s'écrit ;
 * s'il est coupé, elle se tait et ses mots s'affichent un à un.
 */

/** Ce que le téléphone permet au moment de parler. */
data class Son(val sonnerie: Boolean, val volume: Int, val lecteurEcran: Boolean)

/** [LECTEUR] : le texte entier, que le lecteur d'écran annonce. */
enum class Sortie { VOIX, TEXTE, LECTEUR }

fun sortie(almaParle: Boolean, son: Son): Sortie = when {
    son.lecteurEcran -> Sortie.LECTEUR
    !almaParle || !son.sonnerie || son.volume == 0 -> Sortie.TEXTE
    else -> Sortie.VOIX
}

/** Ce que l'écran montre. [ecrit] : les [vus] premiers mots sont visibles. [enCours] : elle parle. */
data class VueVoix(val texte: String, val ecrit: Boolean, val vus: Int = 0, val enCours: Boolean = true)

interface Suivi {
    fun commence()

    fun mot()

    /** Le niveau réel du son à cet instant, de 0 à 1, quand la voix sait le donner. */
    fun niveau(valeur: Float) {}

    fun fini()

    /** Aucune voix n'a pu parler, ou une panne. */
    fun echec()
}

interface Synthese {
    fun dire(texte: String, suivi: Suivi)

    fun taire()
}

const val PAR_MOT = 210L
const val APRES_LE_DERNIER = 3_200L
/** Écrits en points, trois lignes à la fois : le temps que toutes les pages passent. */
private fun affichage(phrase: String, mots: Int) =
    max(mots * PAR_MOT + APRES_LE_DERNIER, mettre(phrase, COLONNES).duree * (MOT * 1000).toLong() + 1_000)

private const val AVANT_LE_PREMIER = 60L
private const val ATTENTE_DU_DEPART = 5_000L
private const val DUREE_MAX = 60_000L

class Voix(
    private val synthese: Synthese,
    /** Fait quelque chose plus tard ; rend de quoi y renoncer. */
    private val plusTard: (Long, () -> Unit) -> () -> Unit,
    private val change: (VueVoix?) -> Unit,
    private val impulsion: () -> Unit = {},
    /** Le niveau réel de la parole ; négatif quand il n'y en a pas. */
    private val niveau: (Float) -> Unit = {},
) {
    private var tour = 0
    private var vue: VueVoix? = null
    private val attentes = mutableListOf<() -> Unit>()

    private fun montrer(v: VueVoix?) {
        vue = v
        change(v)
    }

    private fun attendre(ms: Long, acte: () -> Unit) {
        val ici = tour
        attentes += plusTard(ms) { if (ici == tour) acte() }
    }

    private fun oublier() {
        tour++
        niveau(-1f)
        attentes.forEach { it() }
        attentes.clear()
    }

    /** [repli] : la voix n'a pas pu commencer, le texte prend sa place. */
    fun dire(texte: String, sortie: Sortie, repli: () -> Unit = {}, commence: () -> Unit = {}, fin: () -> Unit = {}) {
        taire()
        val phrase = texte.replace(Regex("\\s+"), " ").trim()
        if (phrase.isEmpty()) return
        when (sortie) {
            Sortie.VOIX -> parler(phrase, repli, commence, fin)
            Sortie.TEXTE -> ecrire(phrase)
            Sortie.LECTEUR -> {
                val n = phrase.split(' ').size
                montrer(VueVoix(phrase, ecrit = true, vus = n, enCours = false))
                attendre(affichage(phrase, n)) { montrer(null) }
            }
        }
    }

    fun taire() {
        oublier()
        if (vue == null) return
        synthese.taire()
        montrer(null)
    }

    private fun ecrire(phrase: String) {
        val n = phrase.split(' ').size
        montrer(VueVoix(phrase, ecrit = true))
        for (i in 1..n) {
            attendre(AVANT_LE_PREMIER + (i - 1) * PAR_MOT) { montrer(vue?.copy(vus = i)) }
        }
        // Sa bouche bouge le temps que les mots paraissent en points.
        attendre(n * (MOT * 1000).toLong() + 300) { montrer(vue?.copy(enCours = false)) }
        attendre(affichage(phrase, n) + AVANT_LE_PREMIER - PAR_MOT) { montrer(null) }
    }

    private fun parler(phrase: String, repli: () -> Unit, commence: () -> Unit, fin: () -> Unit) {
        montrer(VueVoix(phrase, ecrit = false))
        val ici = tour
        var partie = false
        // La bouche reste close tant qu'aucun son n'est sorti.
        niveau(0f)
        fun renoncer() {
            oublier()
            synthese.taire()
            repli()
            ecrire(phrase)
        }
        fun finir() {
            oublier()
            synthese.taire()
            montrer(null)
            // Elle est allée au bout : rien d'autre ne l'a fait taire.
            fin()
        }
        attendre(ATTENTE_DU_DEPART) { if (!partie) renoncer() }
        attendre(DUREE_MAX) { finir() }
        synthese.dire(
            phrase,
            object : Suivi {
                override fun commence() {
                    if (ici != tour) return
                    partie = true
                    commence()
                }

                override fun mot() {
                    if (ici == tour) impulsion()
                }

                override fun niveau(valeur: Float) {
                    if (ici == tour) this@Voix.niveau(valeur)
                }

                override fun fini() {
                    if (ici == tour) finir()
                }

                override fun echec() {
                    if (ici != tour) return
                    if (partie) finir() else renoncer()
                }
            },
        )
    }
}

private fun phrase(texte: String) = texte.trim().trimEnd('.', ' ', ',', ';', ':').let { "$it." }

/** « C'est noté. Appeler le garage, demain à 14 h. » */
fun phraseNotee(
    titre: String,
    prevue: Long?,
    maintenant: Long,
    zone: ZoneId,
    suppositions: Set<Supposition> = emptySet(),
    remarque: String? = null,
): String {
    val quand = prevue?.let { ", " + quandLisible(it, maintenant, zone).replaceFirstChar(Char::lowercaseChar) }.orEmpty()
    return listOfNotNull("C'est noté.", phrase(titre.trim().trimEnd('.') + quand), precision(suppositions), remarque)
        .joinToString(" ")
}

/**
 * Ce qu'elle dit d'une chose qui arrive. [recue] : la chose vient d'un message ; son contenu ne se dit pas.
 */
fun phraseArrivee(titre: String, recue: Boolean): String {
    val reponse = titre.startsWith("Répondre à ") && " : " in titre
    return when {
        reponse -> phrase(titre.substringBefore(" : "))
        recue -> "Une chose notée depuis un message est prévue maintenant."
        else -> phrase(titre)
    }
}
