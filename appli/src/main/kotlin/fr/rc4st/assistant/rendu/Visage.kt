package fr.rc4st.assistant.rendu

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Deux ronds et une bouche : UNE seule personne. Les émotions ne sont pas des dessins, ce sont des positions
 * de ces muscles, et elle glisse toujours de l'une à l'autre avec des ressorts.
 * Portage de la référence validée : BASE, MIMES, ALLURE, RETARD, mimer, oeil, levres, visage.
 */

enum class Humeur { REPOS, ECOUTE, PENSE, PARLE, NOTE, CONTENTE, CURIEUSE, SURPRISE, COMPLICE, DESOLEE, DORT }

// haut : ouverture de l'œil · paup : paupière du haut · pente : paupière inclinée (+ triste) · joue : la joue qui remonte
// arc : courbe de l'œil fermé (+ sourire, - sommeil) · dy : l'œil monte ou descend · y : le visage se redresse ou s'affaisse
// bl, bc, bo : bouche large, courbée, ouverte · coin : sourire en coin · bx : bouche décalée · vif : éclat. g, d : les côtés
internal const val HAUT_G = 0
internal const val HAUT_D = 1
internal const val PAUP_G = 2
internal const val PAUP_D = 3
internal const val PENTE = 4
internal const val JOUE = 5
internal const val ARC_G = 6
internal const val ARC_D = 7
internal const val DY_G = 8
internal const val DY_D = 9
internal const val Y = 10
internal const val VIF = 11
internal const val BL = 12
internal const val BC = 13
internal const val BO = 14
internal const val COIN = 15
internal const val BX = 16
internal const val MUSCLES = 17

private val NOMS = listOf(
    "haut_g", "haut_d", "paup_g", "paup_d", "pente", "joue", "arc_g", "arc_d", "dy_g", "dy_d", "y", "vif",
    "bl", "bc", "bo", "coin", "bx",
)

private const val BASE = "haut_g=3.1 haut_d=3.1 vif=1 bl=4.6 bc=1.7"

private val MIMES = mapOf(
    Humeur.REPOS to "",
    Humeur.ECOUTE to "paup_g=.2 paup_d=.15 joue=.07 dy_g=.3 dy_d=-.15 y=.3 bl=2.3 bc=.4",
    Humeur.PENSE to "paup_g=.34 paup_d=.1 dy_g=.3 dy_d=-.8 y=-.3 bl=2.3 bc=.2 bx=1.6 coin=.3",
    Humeur.PARLE to "bl=4.4",
    Humeur.NOTE to "joue=.48 y=-.4 bl=5.8 bc=2.9",
    Humeur.CONTENTE to "joue=.52 y=-.6 bl=6.4 bc=3.3",
    Humeur.CURIEUSE to "paup_g=.12 haut_d=3.3 dy_g=.55 dy_d=-.75 bl=2.8 bc=.8 coin=.5 bx=.5",
    Humeur.SURPRISE to "haut_g=3.6 haut_d=3.6 dy_g=-.5 dy_d=-.5 y=-.8 bl=2.3 bc=0 bo=3.2",
    Humeur.COMPLICE to "haut_g=0 arc_g=1.2 joue=.12 bl=5 bc=2 coin=1.3 bx=.7",
    Humeur.DESOLEE to "paup_g=.24 paup_d=.24 pente=1.5 dy_g=.3 dy_d=.3 y=1.1 bl=3.5 bc=-1.5",
    Humeur.DORT to "haut_g=0 haut_d=0 arc_g=-1 arc_d=-1 y=1 bl=2.8 bc=.7 vif=.42",
)

private fun poses(base: FloatArray, regles: String): FloatArray {
    val r = base.copyOf()
    for (regle in regles.split(' ').filter { it.isNotEmpty() }) {
        val (nom, valeur) = regle.split('=')
        r[NOMS.indexOf(nom)] = valeur.toFloat()
    }
    return r
}

private val REPOS_COMPLET = poses(FloatArray(MUSCLES), BASE)

/** Les positions de chaque humeur, dans l'ordre de [Humeur]. */
internal val POSES: Array<FloatArray> = Array(Humeur.entries.size) { poses(REPOS_COMPLET, MIMES.getValue(Humeur.entries[it])) }

// Chaque émotion a son allure : la surprise saute, la tristesse descend, le sommeil gagne lentement.
private fun raideur(h: Humeur?) = when (h) {
    Humeur.SURPRISE -> 300f
    Humeur.CONTENTE -> 150f
    Humeur.COMPLICE -> 170f
    Humeur.DESOLEE -> 55f
    Humeur.DORT -> 22f
    Humeur.PARLE -> 150f
    Humeur.REPOS -> 80f
    else -> 110f
}

private fun frein(h: Humeur?) = when (h) {
    Humeur.SURPRISE -> .68f
    Humeur.CONTENTE -> .78f
    Humeur.COMPLICE -> .8f
    Humeur.DESOLEE -> 1f
    Humeur.DORT -> 1.05f
    Humeur.PARLE -> .85f
    Humeur.REPOS -> .95f
    else -> .9f
}

private const val RETARD = .09f
internal const val SOUFFLE = 3.8f
private const val TOUR = (2 * PI).toFloat()

internal class Visage {
    val m = REPOS_COMPLET.copyOf()
    private val vitesse = FloatArray(MUSCLES)
    private val but = FloatArray(MUSCLES)
    private var raide = 110f
    private var amorti = .9f
    var hoche = 0f
        private set
    private var tu = 0f
    private var voulu = -9.0

    /** Le regard. */
    var gx = 0f
    var gy = 0f

    /** Le dernier clignement. */
    var clinT = -9.0

    /**
     * [h] : l'humeur, nulle pendant une icône ; [avant] : la précédente ; [change] : quand elle a changé.
     * [calme] : les muscles sont tout de suite à leur place.
     */
    fun mimer(dt: Float, t: Double, h: Humeur?, avant: Humeur?, change: Double, niv: Float, calme: Boolean) {
        if (h == Humeur.ECOUTE) {
            if (niv > .3f) tu = 0f else {
                val a = tu
                tu += dt
                if (a < .18f && tu >= .18f) voulu = t
            }
        }
        if (h == Humeur.NOTE && t - change >= .25 && voulu < change) voulu = t
        val qh = (t - voulu).toFloat()
        hoche = if (!calme && qh >= 0 && qh < .6f) .9f * sin(qh / .6f * PI.toFloat()).pow(2) else 0f
        val a = if (h == null) REPOS_COMPLET else POSES[h.ordinal]
        a.copyInto(but)
        if (h == Humeur.ECOUTE) {
            but[PAUP_G] -= niv * .13f
            but[PAUP_D] -= niv * .13f
            but[HAUT_G] += niv * .15f
            but[HAUT_D] += niv * .15f
        }
        val parle = h == Humeur.PARLE
        if (parle && !calme) {
            but[BO] = niv * (4.4f + 1.2f * sin(t * 7.1).toFloat())
            but[BL] = 4.5f - niv * (.5f + sin(t * 5.3).toFloat())
            but[BC] = 1.7f * (1 - niv * .8f)
            but[HAUT_G] = 3.1f + niv * .25f
            but[HAUT_D] = but[HAUT_G]
            but[Y] = -niv * .35f
        }
        if (calme) {
            but.copyInto(m)
            vitesse.fill(0f)
            return
        }
        // L'allure change en douceur elle aussi.
        raide += (raideur(h) - raide) * kotlin.math.min(1f, dt * 14)
        amorti += (frein(h) - amorti) * kotlin.math.min(1f, dt * 14)
        // La bouche suit un instant après les yeux.
        val tard = t - change < RETARD
        val precedente = if (avant == null) a else POSES[avant.ordinal]
        val vive = parle && t - change > .35
        val n = max(1, ceil(dt / .008f).toInt())
        for (q in 0 until n) {
            for (k in 0 until MUSCLES) {
                val bouche = k == BL || k == BC || k == BO || k == BX
                val cible = if (bouche && tard) precedente[k] else but[k]
                val rapide = bouche && vive
                val vite = if (rapide) 900f else raide * (if (bouche) .85f else 1f)
                val freinage = 2 * sqrt(vite) * (if (rapide) .72f else amorti)
                vitesse[k] += ((cible - m[k]) * vite - vitesse[k] * freinage) * dt / n
                m[k] += vitesse[k] * dt / n
            }
        }
    }

    /** Un œil : la même forme de grand ouvert à fermé, sans jamais changer de dessin. */
    private fun oeil(p: Tampon, u: Float, ex: Float, ey0: Float, cote: Float, haut: Float, paup: Float, arc: Float, l: Float) {
        val rx = 2.75f * u
        val ry = max(.62f, haut) * u
        val ferme = 1 - lis(.3f, 1.7f, haut)
        val ey = ey0 + ferme * .5f * u
        p.dans(ex - rx - 2, ey - ry - 3 * u, ex + rx + 2, ey + ry + 3 * u) { x, y ->
            val dx = (x - ex) / rx
            val yc = ey - arc * 1.25f * u * ferme * (1 - dx * dx * 1.05f)
            val q = (y - yc) / ry
            val f = hypot(dx, q)
            val g = hypot(dx / rx, q / ry).takeIf { it != 0f } ?: 1f
            val d = if (f < .05f) -ry else f * (f - 1) / g
            val incline = hypot(1f, 2.5f * arc * ferme * dx * u / rx)
            var k = born(.5f - d / incline)
            val ouvert = 1 - ferme
            val ht = ey - ry + 2 * ry * paup + m[PENTE] * u * dx * cote * ouvert
            val bt = ey + ry - 2 * ry * m[JOUE] * (1 - .42f * dx * dx)
            k *= mel(1f, born(y - ht + .5f), ouvert * lis(0f, .03f, paup + abs(m[PENTE]) * .1f)) *
                mel(1f, born(bt - y + .5f), ouvert * lis(0f, .03f, m[JOUE]))
            // Le volume : pleine lumière en haut, un peu moins en bas.
            if (k > .04f) p.poser(x, y, k * l * (1 - .34f * ouvert * lis(-.1f, 1f, q * .8f + .25f * dx * cote)), 0f)
        }
    }

    /** La bouche : la même ligne, qui se courbe, s'étire et s'ouvre. */
    private fun levres(p: Tampon, u: Float, cx: Float, ym: Float, l: Float) {
        val w = max(1f, m[BL]) * u
        val o = max(0f, m[BO]) * u
        val x0 = cx + (gx * .45f + m[BX]) * u
        val s = m[BC] * u
        val ouvert = lis(.2f * u, 2.2f * u, o)
        p.dans(x0 - w - 2, ym - 6 * u, x0 + w + 2, ym + 7 * u) { x, y ->
            val n = (x - x0) / w
            if (abs(n) <= 1 + 1 / w) {
                val t = born(1 - n * n)
                val a = sqrt(t)
                val c = ym + s * (t - .5f) - m[COIN] * n * u * .9f
                val pente = abs(2 * n * s / w)
                val fin = .62f * u * (.55f + .45f * a)
                val bord = born((1 + .5f / w - abs(n)) * w + .2f)
                val dh = y - (c - fin - o * .4f * a)
                val db = c + fin + o * .68f * a - y
                val k = born(kotlin.math.min(dh, db) / mel(hypot(1f, pente), 1f, ouvert) + .5f) * bord
                if (k > .04f) {
                    val profond = kotlin.math.min(kotlin.math.min(dh, db), (1 - abs(n)) * w + .3f)
                    p.poser(x, y, k * l * mel(1f, .2f, ouvert * lis(1.1f * u, 2 * u, profond)), 0f)
                }
            }
        }
    }

    /** Elle respire, toujours au même rythme, quelle que soit l'émotion. */
    fun dessiner(p: Tampon, u: Float, cx: Float, cy: Float, t: Double, calme: Boolean) {
        val c0 = ((t - clinT) / .22).toFloat()
        val cl = if (!calme && c0 < 1) .5f + .5f * cos(c0 * TOUR) else 1f
        val dx = gx * .85f * u
        val profil = born(gx / 3, -1f, 1f) * .07f
        val souffle = if (calme) 0f else .22f * sin(t / SOUFFLE * 2 * PI).toFloat()
        val y = cy + (m[Y] + hoche + souffle) * u
        val l = m[VIF]
        val regard = gy * .8f * u
        for (i in 0..1) {
            val c = if (i == 0) -1f else 1f
            val h = m[HAUT_G + i]
            oeil(
                p, u, cx + c * 6.6f * u + dx, y + (-3.2f + m[DY_G + i]) * u + regard, c,
                max(0f, h) * cl * (1 + c * profil), m[PAUP_G + i], m[ARC_G + i] - (1 - cl) * .35f * (if (h > 1) 1 else 0), l,
            )
        }
        levres(p, u, cx, y + 6.4f * u + regard * .5f, l)
    }
}
