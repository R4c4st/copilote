package fr.rc4st.assistant.rendu

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * La constellation mêlée de poussière du prototype, sans rien d'Android : ses tirages, sa forme et ses cinq états.
 * L'écran ne connaît que l'état, les étoiles et le niveau sonore.
 */

/** A houle, O ouverture, L largeur, P impulsions, V allure, Z or, S sens des impulsions, E lumière. */
enum class EtatVisuel(
    val a: Float, val o: Float, val l: Float, val p: Float, val v: Float, val z: Float, val s: Float, val e: Float,
) {
    VEILLE(.045f, 0f, 1f, .18f, .55f, 0f, 1f, 1.3f),
    ECOUTE(.060f, .34f, 1.35f, .5f, 1f, 0f, -1f, 1.1f),
    ANALYSE(.085f, -.09f, .62f, 1.3f, 1.9f, 0f, -1f, 1f),
    REPONSE(.055f, .12f, 1.1f, 1.1f, 1f, .75f, 1f, 1.12f),
    QUESTION(.045f, .06f, .95f, .45f, .7f, .2f, 1f, 1f),
}

/** Le dosage : 0 la constellation seule, 1 la poussière seule. Le seul endroit où le régler, état par état s'il faut. */
fun dose(etat: EtatVisuel): Float = .5f

/** Ce que l'écran demande au visuel : un état, les étoiles (leurs clés, la plus importante d'abord), celle choisie. */
data class Entree(
    val etat: EtatVisuel = EtatVisuel.VEILLE,
    val etoiles: List<String> = emptyList(),
    val choisie: String? = null,
)

/** Le même générateur que le prototype, à graine fixe. */
class Hasard(private var g: Long = 7) {
    fun suivant(): Double {
        g = (g * 1664525 + 1013904223) % 4294967296L
        return g / 4294967296.0
    }

    fun gauss(): Double = (suivant() + suivant() + suivant() + suivant() - 2) * .9

    fun entre(a: Double, b: Double): Double = a + (b - a) * suivant()
}

const val NEURONES = 84
const val GRAINS = 36_000

/** Les huit premiers neurones, plus gros : les étoiles s'y posent. */
private const val PRINCIPAUX = 8

class Neurone(
    val x: Double, val y: Double, val u: Double, val ox: Double, val oy: Double,
    val angle: Double, val r: Double, val s: Double,
)

class Lien(val a: Int, val b: Int, val courbe: Double)

/** [segments] : six valeurs par lien ou dendrite. [grains] : huit valeurs par grain. */
class Corps(val neurones: List<Neurone>, val liens: List<Lien>, val segments: FloatArray, val grains: FloatArray)

/** Les mêmes tirages, dans le même ordre, que `ALMA()` du prototype. */
fun tirerCorps(): Corps {
    val h = Hasard()
    class Ebauche(val x: Double, val y: Double, val u: Double, val ox: Double, val oy: Double)
    val hauteurs = doubleArrayOf(.06, .90, .24, .45, .60, .78, .14, .97)
    val premiers = listOf(-.62 to .98, .66 to -.78, -.16 to .60, .56 to .22, -.52 to -.12, .14 to -.56, .44 to .92, -.50 to -.92)
    val k = premiers.mapIndexed { i, (x, y) -> Ebauche(x, y, hauteurs[i], 0.0, 0.0) }.toMutableList()
    var essai = 0
    while (k.size < NEURONES && essai < 9000) {
        essai++
        val a = h.suivant() * 6.283
        val l = sqrt(h.suivant())
        val x = cos(a) * l * .93 + h.gauss() * .05
        val y = .05 + sin(a) * l * 1.16 + h.gauss() * .05
        val mini = if (h.suivant() < .3) .075 else .135
        if (hypot(x - .08, y - .02) < .20 || k.any { hypot(it.x - x, it.y - y) < mini }) continue
        val u = min(.985, max(.015, (1.25 - y) / 2.45 + h.gauss() * .03))
        k += Ebauche(x, y, u, h.gauss() * .24, h.gauss() * .07)
    }
    while (k.size < NEURONES) {
        val x = h.entre(-.9, .9)
        val y = h.entre(-1.0, 1.1)
        val u = h.suivant()
        k += Ebauche(x, y, u, h.gauss() * .24, h.gauss() * .07)
    }
    val neurones = k.mapIndexed { i, n ->
        val r = h.suivant()
        Neurone(n.x, n.y, n.u, n.ox, n.oy, atan2(n.y - .1, n.x), r, if (i < PRINCIPAUX) 1.0 else h.suivant())
    }
    val liens = mutableListOf<Lien>()
    val vus = HashSet<Int>()
    neurones.forEachIndexed { i, n ->
        val proches = neurones.mapIndexed { j, q -> hypot(q.x - n.x, q.y - n.y) to j }.sortedBy { it.first }
        val fin = 2 + if (i < PRINCIPAUX) 6 else 2 + (h.suivant() * 3).toInt()
        for ((l, j) in proches.subList(1, fin)) {
            val cle = min(i, j) * 100 + max(i, j)
            if (cle in vus || l > .62) continue
            vus += cle
            liens += Lien(i, j, h.entre(-.26, .26))
        }
    }
    val segments = ArrayList<Float>()
    fun segment(vararg v: Double) = v.forEach { segments.add(it.toFloat()) }
    val forces = doubleArrayOf(1.0, .5, .3)
    for (l in liens) {
        for (t in 0 until 3) {
            val courbe = l.courbe + h.entre(-.05, .05)
            segment(l.a.toDouble(), l.b.toDouble(), courbe, 0.0, h.suivant(), forces[t])
        }
    }
    neurones.indices.forEach { i ->
        val n = if (i < PRINCIPAUX) 9 else 5 + (h.suivant() * 3).toInt()
        val depart = h.suivant() * 6
        for (q in 0 until n) {
            val a = depart + q.toDouble() / n * 6.283 + h.entre(-.3, .3)
            val l = (if (i < PRINCIPAUX) .10 else .055) * h.entre(.7, 1.5)
            segment(i.toDouble(), a, l, 1.0, h.suivant(), 1.0)
            segment(i.toDouble(), a, l, 2.0, h.suivant(), .75)
            segment(i.toDouble(), a, l, 3.0, h.suivant(), .75)
        }
    }
    val grains = FloatArray(GRAINS * 8)
    for (i in 0 until GRAINS) {
        val l = liens[(h.suivant() * liens.size).toInt()]
        val o = i * 8
        grains[o] = h.suivant().toFloat()
        grains[o + 1] = h.gauss().toFloat()
        grains[o + 2] = h.gauss().toFloat()
        grains[o + 3] = h.suivant().toFloat()
        grains[o + 4] = l.a.toFloat()
        grains[o + 5] = l.b.toFloat()
        grains[o + 6] = l.courbe.toFloat()
        grains[o + 7] = h.suivant().toFloat()
    }
    return Corps(neurones, liens, segments.toFloatArray(), grains)
}

val CORPS: Corps by lazy { tirerCorps() }

/** Un point du cours de poussière au temps [t], ouvert en anneau ou ramassé selon [o]. */
fun colonne(u: Double, t: Double, o: Double): Pair<Double, Double> {
    val w = .05 + .2 * sin(u * 9 + 1) * sin(u * 9 + 1)
    var x = .56 * sin(u * 7.4 + .5 + .25 * sin(t * .2)) * (.7 + .45 * u) + cos(u * 14 + t * .4) * w * .3
    var y = 1.42 - 2.7 * u
    val m = min(1.0, max(0.0, o * 2.3))
    val n = min(1.0, max(0.0, -o * 8))
    val a = u * 12.566 + t * .2
    val b = u * 19 + t * .9
    val q = .85 * sqrt(u)
    x += (.66 * cos(a) - x) * m
    y += (.12 + .66 * sin(a) - y) * m
    x += (q * cos(b) - x) * n
    y += (.12 + q * sin(b) - y) * n
    return x to y
}

/** La place d'un neurone : [dose] 0 constellation, 1 poussière ; [o] l'état. */
fun place(k: Neurone, t: Double, o: Double, dose: Double): Pair<Double, Double> {
    val c = colonne(k.u, t, 0.0)
    val w = dose * .92
    var x = k.x + .022 * sin(t * .5 + k.r * 40)
    var y = k.y + .022 * cos(t * .43 + k.r * 70)
    x += (c.first + k.ox * (1 - dose * .5) - x) * w
    y += (c.second + k.oy - y) * w
    val m = min(1.0, max(0.0, o * 2.5))
    val n = min(1.0, max(0.0, -o * 9))
    val a = k.angle + t * .10
    val grand = .60 + .17 * (k.r - .5) * 2 + .02 * sin(t * 1.4 + k.r * 30)
    val b = k.angle + k.r * 2.4 + t * .55
    val petit = .12 + .50 * k.r
    x += (grand * cos(a) - x) * m
    y += (.12 + grand * sin(a) - y) * m
    x += (petit * cos(b) - x) * n
    y += (.12 + petit * sin(b) - y) * n
    val v = if (dose > .5) (dose - .5) * 2 else 0.0
    if (v == 0.0) return x to y
    val p = colonne(k.u, t, o)
    return (x + (p.first - x) * v) to (y + (p.second - y) * v)
}

/** Les neurones qui reçoivent les choses, dans cet ordre. */
private val PLACES = intArrayOf(2, 3, 4, 5, 1, 6)

/**
 * Une image à dessiner. [neurones] : x, y de chacun. [halos] : x, y, taille, force (négative : bleu).
 */
class Image(
    val t: Float, val h: Float, val a: Float, val o: Float, val l: Float, val p: Float, val z: Float, val s: Float,
    val e: Float, val dose: Float, val cx: Float, val cy: Float, val focX: Float, val focY: Float, val focZ: Float,
    val neurones: FloatArray,
    val halos: FloatArray,
    /** Place de chaque chose à l'écran : 0..1 depuis le coin haut gauche. */
    val places: Map<String, Pair<Float, Float>>,
)

/** Le visuel occupe au plus cette part de la hauteur : un écran trapu le rétrécit au lieu de le couper. */
const val ELANCEMENT = 2.1f

class Scene {
    private var temps = 40f
    private var cours = 24f
    private var a = EtatVisuel.VEILLE.a
    private var o = EtatVisuel.VEILLE.o
    private var l = EtatVisuel.VEILLE.l
    private var p = EtatVisuel.VEILLE.p
    private var v = EtatVisuel.VEILLE.v
    private var z = EtatVisuel.VEILLE.z
    private var s = EtatVisuel.VEILLE.s
    private var e = EtatVisuel.VEILLE.e
    private var dosee = dose(EtatVisuel.VEILLE)
    private var cx = 0f
    private var cy = -.10f
    private var focX = 0f
    private var focY = 0f
    private var focZ = 0f
    private var voile = 0f
    private val vie = FloatArray(NEURONES)
    private val noeud = LinkedHashMap<String, Int>()

    /** Une chose garde son neurone tant qu'elle reste affichée. */
    private fun ranger(cles: List<String>) {
        val montrees = cles.take(PLACES.size)
        noeud.keys.retainAll(montrees.toSet())
        for (cle in montrees) {
            if (cle !in noeud) noeud[cle] = PLACES.first { it !in noeud.values }
        }
    }

    /** [calme] : rien ne bouge, l'image est tout de suite celle de l'état demandé. */
    fun avancer(dt: Float, entree: Entree, niveau: Float, largeur: Float, hauteur: Float, calme: Boolean = false): Image {
        ranger(entree.etoiles)
        val pas = if (calme) 0f else dt.coerceIn(0f, .1f)
        val k = if (calme) 1f else 1 - exp(-pas * 3.2f)
        val but = entree.etat
        a += (but.a - a) * k
        o += (but.o - o) * k
        l += (but.l - l) * k
        p += (but.p - p) * k
        v += (but.v - v) * k
        z += (but.z - z) * k
        s += (but.s - s) * k
        e += (but.e - e) * k
        dosee += (dose(but) - dosee) * (if (calme) 1f else 1 - exp(-pas * 1.7f))
        temps += pas
        cours += pas * v
        voile = if (calme) 1f else min(1f, voile + pas * 1.2f)

        val voix = if (but == EtatVisuel.ECOUTE && !calme) niveau.coerceIn(0f, 1f) else 0f
        val ouverture = o + voix * .08f
        val neurones = FloatArray(NEURONES * 2)
        CORPS.neurones.forEachIndexed { i, n ->
            val (x, y) = place(n, cours.toDouble(), ouverture.toDouble(), dosee.toDouble())
            neurones[i * 2] = x.toFloat()
            neurones[i * 2 + 1] = y.toFloat()
        }

        val choisi = entree.choisie?.let(noeud::get)
        focZ += ((if (choisi != null) 1f else 0f) - focZ) * k
        if (choisi != null) {
            focX = neurones[choisi * 2]
            focY = neurones[choisi * 2 + 1]
        }
        val haut = when {
            choisi != null -> .28f - focY
            but == EtatVisuel.QUESTION -> .3f
            but != EtatVisuel.VEILLE -> .02f
            else -> -.10f
        }
        cx += ((if (choisi != null) -focX * .8f else 0f) - cx) * k
        cy += (haut - cy) * k

        val occupes = noeud.values.toSet()
        val halos = FloatArray(NEURONES * 4)
        for (i in 0 until NEURONES) {
            vie[i] += ((if (i in occupes) 1f else 0f) - vie[i]) * k
            val b = .5f + .5f * sin(temps * 1.1f + i * 2)
            val fort = if (choisi == null) 1f else if (i == choisi) 1.25f else .2f
            val j = i * 4
            halos[j] = neurones[i * 2]
            halos[j + 1] = neurones[i * 2 + 1]
            if (vie[i] > .02f) {
                halos[j + 2] = 64 + vie[i] * (80 + 12 * b)
                halos[j + 3] = (.3f + vie[i] * (.55f + .16f * b)) * fort * voile
            } else {
                halos[j + 2] = if (i < PRINCIPAUX) 44f else 18 + 24 * CORPS.neurones[i].s.toFloat()
                halos[j + 3] = -(.30f + .30f * b) * (1 - dosee * .75f) * fort * voile
            }
        }

        val large = min(largeur, hauteur / ELANCEMENT)
        val h = if (large > 0) hauteur / large else ELANCEMENT
        val bord = (largeur - large) / 2
        val places = noeud.mapValues { (_, i) ->
            val x = bord + (neurones[i * 2] + cx + 1) / 2 * large
            val y = (1 - (neurones[i * 2 + 1] + cy) / h) / 2 * hauteur
            (if (largeur > 0) x / largeur else .5f) to (if (hauteur > 0) y / hauteur else .5f)
        }
        return Image(
            cours, h, a, ouverture, l + voix * .35f, p + voix * .9f, z, s, e * voile, dosee, cx, cy, focX, focY, focZ,
            neurones, halos, places,
        )
    }
}
