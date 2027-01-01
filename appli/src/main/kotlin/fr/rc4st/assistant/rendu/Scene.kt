package fr.rc4st.assistant.rendu

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * La constellation du prototype, sans rien d'Android : les neurones bleus, les étoiles d'or et leurs mouvements.
 * Les longueurs sont celles du prototype, des pixels CSS : des dp ici, multipliés par [Scene.echelle].
 */

/** [ouvert] : déployée · [vite] : dérive · [portee] et [force] : les liens. */
enum class EtatVisuel(
    val ouvert: Float,
    val vite: Float,
    val suit: Float,
    val portee: Float,
    val force: Float,
    val br: Float,
    val halo: Float,
    val lum: Float,
) {
    REPOS(1f, 1f, .03f, 28f, .36f, .36f, .10f, 1f),
    ECOUTE(0f, 2.2f, .12f, 32f, .48f, .48f, .20f, 1f),
    PENSE(0f, 7f, .09f, 42f, .60f, .48f, .20f, 1f),
    PARLE(0f, 1.8f, .12f, 34f, .40f, .48f, .20f, 1f),
    NOTE(0f, 1f, .18f, 28f, .36f, .36f, .20f, 1f),
    PREVIENT(0f, 1.5f, .14f, 36f, .50f, .48f, .22f, 1f),
    DORT(1f, .3f, .02f, 20f, .22f, .22f, .05f, .42f),
}

/**
 * Ce que l'écran demande au visuel. [faites] : les choses faites cette semaine, la plus ancienne d'abord.
 * [notee] : la chose qui vient d'être notée. [bas] : la hauteur prise par une carte posée en bas, en dp.
 */
data class Entree(
    val etat: EtatVisuel = EtatVisuel.REPOS,
    val faites: List<String> = emptyList(),
    val notee: String? = null,
    val bas: Float = 0f,
)

const val NEURONES = 84
const val ETOILES_AU_PLUS = 70
const val CLASSES_DE_LIENS = 8
private const val LIENS_AU_PLUS = NEURONES * (NEURONES - 1) / 2
private const val TOUR = 2.39996
private const val D2 = 2 * PI
private const val TRACE = 16

/** Une étoile notée mais pas faite s'éteint après ce temps. */
private const val PASSAGE = 4.0
private const val EXTINCTION = 1.5

private fun frac(x: Double) = x - floor(x)

private fun borne(x: Float, a: Float, b: Float) = min(b, max(a, x))

/** Un point de la sphère, puis sa place à l'écran. */
open class Point {
    var x = 0f
    var y = 0f
    var z = 0f
    var k = 1f
    var p = 1f
}

class Neurone(
    val u: Float,
    var a: Double,
    val r: Float,
    val t: Float,
    val ph: Float,
    val v: Float,
    val o: Int,
    /** Les fines ramifications : six valeurs par courbe, depuis le centre du neurone. */
    val ramifications: FloatArray,
) : Point() {
    var rr = r
    var uu = u
}

private fun ramifications(i: Int, t: Float): FloatArray {
    fun h(k: Int) = frac(sin(i * 91.7 + k * 47.3) * 43758.5)
    val n = if (t > 1.6f) 6 else if (t > 1.1f) 4 else 2
    val br = ArrayList<Float>()
    fun courbe(vararg v: Double) = v.forEach { br.add(it.toFloat()) }
    for (j in 0 until n) {
        val a = h(1) * D2 + j * D2 / n + (h(j * 7 + 2) - .5) * 1.1
        val l = (3.5 + h(j * 7 + 3) * 6) * (.7 + t * .25)
        val c = (h(j * 7 + 4) - .5) * 1.3
        val mx = cos(a) * l * .55
        val my = sin(a) * l * .55
        val ex = cos(a + c * .6) * l
        val ey = sin(a + c * .6) * l
        courbe(0.0, 0.0, cos(a - c * .35) * l * .32, sin(a - c * .35) * l * .32, mx, my)
        courbe(mx, my, (mx + ex) / 2, (my + ey) / 2, ex, ey)
        if (h(j * 7 + 5) > .4) {
            val f = a - if (c < 0) -.8 else .8
            courbe(mx, my, mx + cos(f) * l * .2, my + sin(f) * l * .2, mx + cos(f - c * .5) * l * .42, my + sin(f - c * .5) * l * .42)
        }
    }
    return br.toFloatArray()
}

fun tirerNeurones(graine: Int = 7): Array<Neurone> {
    val hasard = Random(graine)
    return Array(NEURONES) { i ->
        val r = (30 + sqrt(frac(i * .7549 + .2)) * 112).toFloat()
        val u = (frac(i * .5698 + .1) * 2 - 1).toFloat()
        val t = .6f + hasard.nextFloat() * 1.6f
        Neurone(
            u, i * TOUR, r, t, (hasard.nextDouble() * D2).toFloat(), (hasard.nextFloat() - .5f) * .0022f, i % 3,
            ramifications(i, t),
        )
    }
}

/** Une chose faite (ou tout juste notée : [passagere]). Sa [place] fixe son orbite. */
class Etoile(val cle: String, val place: Int) : Point() {
    val r = (46 + sqrt(frac(place * .7549 + .55)) * 94).toFloat()
    val a = place * TOUR + 1.2
    val u = (frac(place * .5698 + .35) * 1.8 - .9).toFloat()
    val ph = (frac(sin(place * 12.9 + 4) * 43758.5) * D2).toFloat()
    val grosse = place % 9 == 4

    /** L'instant de sa naissance, et son âge. */
    var ne = -99.0
    var age = 99f
    var passagere = false

    /** Ce qui reste d'elle : 1, puis 0 quand une étoile passagère s'éteint. */
    var presence = 1f

    /** Les dernières positions pendant la naissance : des couples, le plus ancien d'abord. */
    val trace = FloatArray(TRACE * 2)
    var traces = 0

    fun tracer() {
        if (traces == TRACE) {
            trace.copyInto(trace, 0, 2, TRACE * 2)
            traces--
        }
        trace[traces * 2] = x
        trace[traces * 2 + 1] = y
        traces++
    }
}

/** Le téléphone penché : le zéro suit doucement la façon de le tenir, comme dans le prototype. */
class Inclinaison {
    private var zeroX = 0f
    private var zeroY = 0f
    private var neuf = true
    var x = 0f
        private set
    var y = 0f
        private set

    /** La pesanteur dans le repère du téléphone. */
    fun mesurer(gx: Float, gy: Float, gz: Float) {
        val n = sqrt(gx * gx + gy * gy + gz * gz)
        if (n < 1f) return
        val gamma = Math.toDegrees(kotlin.math.asin(borne(-gx / n, -1f, 1f).toDouble())).toFloat()
        val beta = Math.toDegrees(kotlin.math.atan2(gy.toDouble(), gz.toDouble())).toFloat()
        if (neuf || abs(gamma - zeroX) > 60 || abs(beta - zeroY) > 60) {
            zeroX = gamma
            zeroY = beta
            neuf = false
        }
        zeroX += (gamma - zeroX) * .008f
        zeroY += (beta - zeroY) * .008f
        x = borne((gamma - zeroX) / 22, -1.1f, 1.1f)
        y = borne((beta - zeroY) / 22, -1.1f, 1.1f)
    }
}

class Scene(graine: Int = 7) {
    val neurones = tirerNeurones(graine)

    /** Rangées par place : les influx courent de l'une à la suivante. */
    val etoiles = ArrayList<Etoile>()

    var temps = 0.0
        private set
    var etat = EtatVisuel.REPOS
        private set
    private var depuis = 0.0
    private var noteJusqua = -9.0
    var ouverture = 1f
        private set
    var niveau = 0f
        private set
    private var coup = -9.0
    var secousse = 0f
        private set
    private var vague = -9.0

    /** La vague dorée : sa force et son rayon. */
    var force = 0f
        private set
    var rayon = 0f
        private set
    var lumiere = 1f
        private set
    var halo = .1f
        private set
    var branches = .36f
        private set
    private var portee = 28f
    var liaison = .36f
        private set

    /** Les étoiles s'effacent quand la constellation est occupée. */
    var eclat = 1f
        private set
    private var inclineX = 0f
    private var inclineY = 0f
    private var viseX = 0f
    private var viseY = 0f

    /** Les liens de l'image, rangés par intensité : six valeurs par courbe. */
    val liens = Array(CLASSES_DE_LIENS) { FloatArray(LIENS_AU_PLUS * 6) }
    val nombres = IntArray(CLASSES_DE_LIENS)

    private var largeur = 0f
    private var hauteur = 0f

    /** L'échelle `S` du prototype. */
    var echelle = 1f
        private set
    private var demiL = 170f
    private var demiH = 190f

    /** Le centre, depuis le haut, en dp ; [serre] : la place prise par une carte la rapetisse. */
    var centre = 0f
        private set
    var serre = 1f
        private set

    private var faites: List<String>? = null
    private var notee: String? = null

    /** Une étoile naît ou s'éteint, ou une vague passe. */
    val enCours: Boolean
        get() = temps - vague < 1.3 || temps < noteJusqua || etoiles.any { it.age < 3.4f || it.passagere }

    fun taille(l: Float, h: Float) {
        largeur = l
        hauteur = h
        echelle = borne(min(l / 360, h / 700), .72f, 1.8f)
        demiL = l / echelle / 2 - 12
        demiH = min(h / echelle * .265f, demiL * 1.3f)
        demiL = min(demiL, demiH * 1.25f)
        if (centre == 0f) centre = h * .445f
    }

    fun viser(x: Float, y: Float) {
        viseX = x
        viseY = y
    }

    /** Un mot prononcé. */
    fun impulsion() {
        niveau = min(1f, niveau + .35f)
    }

    private fun naitre() {
        vague = temps + .5
        noteJusqua = temps + .9
    }

    private fun ajouter(cle: String): Etoile {
        var place = 0
        while (etoiles.any { it.place == place }) place++
        val e = Etoile(cle, place)
        etoiles.add(etoiles.indexOfFirst { it.place > place }.let { if (it < 0) etoiles.size else it }, e)
        return e
    }

    private fun ranger(entree: Entree, calme: Boolean) {
        val premiere = faites == null
        if (entree.faites != faites) {
            faites = entree.faites
            val voulues = entree.faites.takeLast(ETOILES_AU_PLUS)
            val cles = voulues.toHashSet()
            etoiles.removeAll { !it.passagere && it.cle !in cles }
            for (cle in voulues) {
                val connue = etoiles.firstOrNull { it.cle == cle }
                if (connue != null && !connue.passagere) continue
                val e = connue ?: ajouter(cle)
                e.passagere = false
                e.presence = 1f
                if (!premiere && !calme) {
                    e.ne = temps + .25
                    e.traces = 0
                    naitre()
                }
            }
        }
        val n = entree.notee
        if (n != null && n != notee && etoiles.none { it.cle == n }) {
            val e = ajouter(n)
            e.passagere = true
            // Image fixe : elle est là, sans vol.
            e.ne = if (calme) temps - 3.5 else temps + .25
            if (!calme) naitre()
        }
        notee = n
    }

    /** La sphère vue avec un peu de relief ; déployée, le disque s'étire jusqu'aux bords. */
    fun placer(o: Point, u: Float, a: Double, r: Float, lacet: Double, tangage: Float) {
        val q = sqrt(max(0f, 1 - u * u))
        val x0 = q * cos(a + lacet).toFloat()
        val z0 = -q * sin(a + lacet).toFloat()
        val cp = cos(tangage)
        val sp = sin(tangage)
        val y0 = u * cp - z0 * sp
        val z = (u * sp + z0 * cp) * r / 142
        val k = 1 + z * .14f
        var x = x0 * r * .94f * k
        var y = y0 * r * .94f * k
        if (ouverture > .001f) {
            val d = sqrt(x * x + y * y).takeIf { it > 0 } ?: 1f
            val part = (max(abs(x), abs(y)) / d).takeIf { it > 0 } ?: 1f
            val f = part.pow(-.65f) / 134
            x += (borne(x * f, -1f, 1f) * demiL - x) * ouverture
            y += (borne(y * f, -1f, 1f) * demiH - y) * ouverture
        }
        o.x = x
        o.y = y
        o.z = z
        o.k = k
        o.p = borne(.85f + z * .6f, .3f, 1.25f)
    }

    /**
     * Avance de [dt] secondes et place tout. [son] : le niveau du micro.
     * [calme] : rien ne bouge, l'image est tout de suite celle de l'état demandé.
     * [parole] : le niveau réel de sa voix, négatif quand on ne l'a pas.
     */
    fun avancer(dt: Float, entree: Entree, son: Float, calme: Boolean = false, parole: Float = -1f) {
        val pas = if (calme) 0f else dt.coerceIn(0f, .1f)
        temps += pas
        ranger(entree, calme)
        if (calme) {
            noteJusqua = -9.0
            vague = -9.0
        }
        val voulu = entree.etat
        val actuel = if (temps < noteJusqua && voulu != EtatVisuel.ECOUTE && voulu != EtatVisuel.PREVIENT) {
            EtatVisuel.NOTE
        } else voulu
        if (actuel != etat) {
            etat = actuel
            depuis = temps
        }
        val e = etat
        val s = temps - depuis
        val f = pas * 60
        fun part(k: Float) = if (calme) 1f else 1 - (1 - k).pow(f)
        fun vers(a: Float, b: Float, k: Float) = a + (b - a) * part(k)
        ouverture = vers(ouverture, e.ouvert, .09f)
        lumiere = vers(lumiere, e.lum, if (e == EtatVisuel.DORT) .02f else .06f)
        halo = vers(halo, e.halo, .06f)
        branches = vers(branches, e.br, .06f)
        portee = vers(portee, e.portee, .07f)
        liaison = vers(liaison, e.force, .07f)
        inclineX = vers(inclineX, viseX, .08f)
        inclineY = vers(inclineY, viseY, .08f)

        val place = hauteur - entree.bas
        val but = if (entree.bas > 0) max(hauteur * .2f, place / 2 + 40) else hauteur * .445f
        centre = vers(centre, but, .08f)
        serre = vers(serre, if (entree.bas > 0) borne(place / (hauteur * .62f), .5f, 1f) else 1f, .08f)

        // La voix : le niveau réel quand on l'a ; sinon un rythme simulé, relancé par les mots signalés.
        val t = temps
        val rythme = if (e == EtatVisuel.PARLE && !calme && parole >= 0f) {
            min(1f, parole * 1.25f)
        } else if (e == EtatVisuel.PARLE && !calme) {
            ((.25 + .75 * abs(sin(t * 8.7) * sin(t * 3.3 + 1))) * if (sin(t * 1.7) > -.8) 1.0 else .1).toFloat()
        } else 0f
        niveau = vers(niveau, rythme, .22f)
        // À chaque mot entendu, elle se contracte.
        if (e == EtatVisuel.ECOUTE && !calme && t - coup > .45 && son > .45f) coup = t
        val ms = t * 1000
        secousse = max(0f, 1 - ((t - coup) / .32).toFloat())
        // Le battement d'alerte : deux coups, un silence.
        val b = (s % 1.9).toFloat()
        val bat = if (e == EtatVisuel.PREVIENT) {
            exp(-((b - .16f) * 9).pow(2)) + .75f * exp(-((b - .50f) * 9).pow(2))
        } else 0f
        if (e == EtatVisuel.PREVIENT && !calme && b < pas * 1.5f) vague = t

        val lacet = ms * .00014 + inclineX * .9
        val tangage = .22f - inclineY * .7f
        for (n in neurones) {
            var u = n.u
            n.a += n.v * e.vite * f
            val r = when (e) {
                EtatVisuel.REPOS -> n.r + sin(ms / 1900 + n.ph).toFloat() * 8
                EtatVisuel.ECOUTE -> 42 + (n.r - 34) * .36f - secousse * 16
                EtatVisuel.PARLE ->
                    n.r * .9f + sin(ms / 1500 + n.ph).toFloat() * 6 +
                        niveau * 30 * (.55f + .45f * sin(n.ph * 5 + ms / 160).toFloat())
                EtatVisuel.PENSE -> {
                    u *= if (n.o == 0) .35f else if (n.o == 1) .6f else .85f
                    n.a += (if (n.o % 2 != 0) -1 else 1) * 16.7 / (700 + n.o * 420) * f
                    if (n.o == 0) 44f else if (n.o == 1) 76f else 108f
                }
                EtatVisuel.NOTE -> 5 + n.r * .06f
                EtatVisuel.PREVIENT -> n.r * .60f + bat * 26
                // Le sommeil : un souffle lent.
                EtatVisuel.DORT -> n.r * (.90f + .10f * sin(t * .95).toFloat())
            }
            n.rr = vers(n.rr, r, if (e == EtatVisuel.PREVIENT) .2f else e.suit)
            n.uu = vers(n.uu, u, e.suit)
            placer(n, n.uu, n.a, n.rr, lacet, tangage)
        }

        val it = etoiles.iterator()
        while (it.hasNext()) {
            val etoile = it.next()
            placer(etoile, etoile.u, etoile.a, etoile.r, lacet, tangage)
            val age = (temps - etoile.ne).toFloat()
            etoile.age = age
            if (etoile.passagere) {
                etoile.presence = borne(1 - ((age - PASSAGE) / EXTINCTION).toFloat(), 0f, 1f)
                if (etoile.presence <= 0f) {
                    it.remove()
                    continue
                }
            }
            if (age >= 0 && age < 1.7f) {
                val m = if (age < .55f) 0f else 1 - (1 - (age - .55f) / 1.15f).pow(3)
                val c = sin(PI.toFloat() * m) * 46
                val qx = etoile.x
                val qy = etoile.y
                etoile.x = qx * m - qy / 150 * c
                etoile.y = qy * m + qx / 150 * c
            }
            if (age >= .35f && age < 1.9f && pas > 0) etoile.tracer()
        }

        // La vague dorée de l'alerte, et celle d'une chose réglée.
        val va = (temps - vague).toFloat()
        rayon = va * if (e == EtatVisuel.PREVIENT) 120 else 150
        force = if (va >= 0 && va < 1.3f) sin(PI.toFloat() * va / 1.3f) else 0f

        val eteint = when (e) {
            EtatVisuel.REPOS, EtatVisuel.NOTE -> 1f
            EtatVisuel.DORT -> .5f
            else -> .3f
        }
        eclat = if (calme) eteint else eclat + (eteint - eclat) * .08f
        lier()
    }

    private fun lier() {
        nombres.fill(0)
        val mD = portee * (1 + ouverture * .95f)
        for (i in 0 until NEURONES) {
            val a = neurones[i]
            for (j in i + 1 until NEURONES) {
                val b = neurones[j]
                val dx = a.x - b.x
                val dy = a.y - b.y
                val d = dx * dx + dy * dy
                if (d >= mD * mD || abs(a.z - b.z) >= .7f) continue
                val v = (1 - sqrt(d) / mD).pow(.6f) * borne(1 + (a.z + b.z) * .55f, .45f, 1.2f)
                if (v < .06f) continue
                val c = ((i * 7 + j * 13) % 9 - 4) * .045f
                val classe = min(CLASSES_DE_LIENS - 1, (v * CLASSES_DE_LIENS).toInt())
                val l = liens[classe]
                val o = nombres[classe]++ * 6
                l[o] = a.x
                l[o + 1] = a.y
                l[o + 2] = (a.x + b.x) / 2 - dy * c
                l[o + 3] = (a.y + b.y) / 2 + dx * c
                l[o + 4] = b.x
                l[o + 5] = b.y
            }
        }
    }
}
