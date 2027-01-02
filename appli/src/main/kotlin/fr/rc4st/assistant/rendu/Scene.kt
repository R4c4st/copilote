package fr.rc4st.assistant.rendu

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * Ce que la grille montre à chaque instant, sans rien d'Android : le visage, une icône, le texte.
 * Aucune allocation d'une image à l'autre.
 */

/** Une icône : 25 × 25 cases, 0 éteinte, 1 à 10 blanche, 11 à 20 ambre ; [geste] : comment elle entre et vit. */
class Dessin(val cases: ByteArray, val geste: String)

/**
 * Quelque chose vient d'arriver : l'icône d'abord s'il y en a une, puis [humeur]. Un [numero] neuf la déclenche.
 */
data class Reaction(val numero: Int, val humeur: Humeur = Humeur.NOTE, val dessin: Dessin? = null, val instant: Long = 0)

/** [texte] : ce qu'elle dit quand le son est coupé. [bas] : la hauteur prise en bas de l'écran, en pixels. */
data class Entree(
    val humeur: Humeur = Humeur.REPOS,
    val reaction: Reaction? = null,
    val texte: String? = null,
    val bas: Float = 0f,
)

const val COLONNES = 39
const val DUREE_ICONE = 1.8f

/** Le temps d'un mot écrit, en secondes. */
internal const val MOT = .3f

private const val ETEINT = .1f
private const val HAUT = .41f
private const val ONDE = .022f
private val NOYAU = floatArrayOf(.02f, .22f, .52f, .22f, .02f)

/**
 * Là où un appui bref s'adresse à elle : son visage et une marge, en pixels (gauche, haut, largeur, hauteur).
 * Mêmes calculs que [Scene] : [bas] est la hauteur prise en bas de l'écran.
 */
fun zoneDuVisage(l: Float, h: Float, bas: Float, densite: Float): FloatArray {
    val pas = min(l / COLONNES, h / (COLONNES * 1.5f))
    val y0 = (h - kotlin.math.ceil(h / pas - 1e-3f) * pas) / 2
    val cy = y0 + ((floor((h - bas + 22 * densite) / pas) * HAUT).roundToInt() + .5f) * pas
    val demi = 13 * pas
    return floatArrayOf(l / 2 - demi, cy - 10 * pas, 2 * demi, 22 * pas)
}

class Scene(private val hasard: () -> Float = { Random.nextFloat() }) {
    var colonnes = 0
        private set
    var lignes = 0
        private set
    var pas = 1f
        private set
    var x0 = 0f
        private set
    var y0 = 0f
        private set

    /** Pour chaque point : sa couleur et sa lumière, qui donne son rayon. Le halo : une image colonnes × lignes. */
    var couleurs = IntArray(0)
        private set
    var lumieres = FloatArray(0)
        private set
    var halo = IntArray(0)
        private set
    private var ambres = FloatArray(0)
    private var flouA = FloatArray(0)
    private var flouB = FloatArray(0)

    private var b = Tampon(1, 1)
    private var a = Tampon(1, 1)
    private var p = b
    private var garde = Tampon(1, 1)
    private var gonfle = Tampon(1, 1)

    private val visage = Visage()
    private var largeur = 0f
    private var hauteur = 0f
    private var densite = 1f
    private var cx = 0f
    private var cy = 0f
    private var z = COLONNES / 23f * .95f
    private var u = 1.15f
    private var vue = 0
    private var vus = 0
    private var bas = 0f

    var temps = 0.0
        private set
    private var debut = 0.0
    private var change = -9.0

    private var commencee = false

    /** L'humeur montrée ; nulle pendant une icône. */
    var humeur: Humeur? = Humeur.REPOS
        private set
    var dessin: Dessin? = null
        private set
    private var humeurAvant: Humeur? = Humeur.REPOS
    private var dessinAvant: Dessin? = null
    private var debutAvant = 0.0

    private var reaction: Reaction? = null
    private var reactionVue = 0
    private var reactionDebut = 0.0

    private var texte: String? = null
    private var pages: Texte? = null
    private var texteDebut = 0.0

    var niveau = 0f
        private set
    private var clin = 2.0
    private var regardX = 0f
    private var regardY = 0f
    private var regardT = 0.0
    private var calme = false

    /** Une icône, une réaction, un texte ou un changement sont en cours : l'image doit rester fluide. */
    val enCours: Boolean
        get() = reaction != null || pages != null || temps - change < 1.0

    val muscles: FloatArray get() = visage.m

    fun taille(l: Float, h: Float, d: Float = 1f) {
        if (l <= 0 || h <= 0 || (l == largeur && h == hauteur && d == densite)) return
        largeur = l
        hauteur = h
        densite = d
        pas = min(l / COLONNES, h / (COLONNES * 1.5f))
        var c = floor(l / pas + 1e-3f).toInt()
        if (c % 2 == 0) c--
        val n = kotlin.math.ceil(h / pas - 1e-3f).toInt()
        colonnes = c
        lignes = n
        x0 = (l - c * pas) / 2
        y0 = (h - n * pas) / 2
        cx = (c - 1) / 2f
        a = Tampon(c, n)
        b = Tampon(c, n)
        garde = Tampon(c, n)
        gonfle = Tampon(c, n)
        couleurs = IntArray(c * n)
        halo = IntArray(c * n)
        lumieres = FloatArray(c * n)
        ambres = FloatArray(c * n)
        flouA = FloatArray(c * n * 3)
        flouB = FloatArray(c * n * 3)
        pages = texte?.let { mettre(it, c) }
        vue = 0
        placer()
    }

    /** La hauteur du bas bouge d'une ligne ? Le dessin, lui, ne bouge pas. */
    private fun placer() {
        val v = floor((hauteur - bas + 22 * densite) / pas).toInt()
        if (abs(v - vue) > 3 * z || vue == 0) {
            vue = v
            cadrer()
        }
    }

    /** Quand elle écrit, le visage laisse le bas au texte. */
    private fun cadrer() {
        val ecrit = pages != null
        vus = if (ecrit) max(24, vue - 28) else vue
        z = COLONNES / 23f * (if (ecrit) .78f else .95f)
        u = if (ecrit) .85f else 1.15f
        cy = (vus * (if (ecrit) .45f else HAUT)).roundToInt().toFloat()
    }

    private fun ecouterEntree(entree: Entree) {
        bas = entree.bas
        if (entree.texte != texte) {
            texte = entree.texte
            texteDebut = temps
            pages = entree.texte?.let { mettre(it, colonnes) }
            cadrer()
        }
        placer()
        val r = entree.reaction
        if (r != null && r.numero != reactionVue) {
            reactionVue = r.numero
            reaction = r
            reactionDebut = temps
        }
    }

    /** Ce qu'il faut montrer maintenant : la réaction en cours passe devant, sauf devant l'écoute. */
    private fun choisir(base: Humeur) {
        val r = reaction
        // Pendant qu'elle réfléchit, la réaction attend son tour ; l'écoute, elle, l'efface.
        if (r != null && base == Humeur.PENSE) {
            reactionDebut = temps
            return passer(base, null)
        }
        if (r != null && base != Humeur.ECOUTE) {
            var e = (temps - reactionDebut).toFloat()
            if (r.dessin != null) {
                if (e < DUREE_ICONE) return passer(null, r.dessin)
                e -= DUREE_ICONE
            }
            val duree = when (r.humeur) {
                // Si elle parle, le sourire ne retient pas la bouche longtemps.
                Humeur.NOTE -> if (base == Humeur.PARLE) (if (r.dessin == null) 1.2f else 0f) else if (r.dessin == null) 2.4f else 1.4f
                Humeur.SURPRISE -> 1.2f
                Humeur.COMPLICE -> 1.7f
                // Une icône en tête de réponse : après elle, la bouche ne suit que la voix.
                Humeur.PARLE -> 0f
                else -> 2.4f
            }
            if (e < duree) return passer(r.humeur, null)
        }
        reaction = null
        passer(base, null)
    }

    private fun passer(h: Humeur?, d: Dessin?) {
        if (h == humeur && d === dessin) return
        humeurAvant = humeur
        dessinAvant = dessin
        debutAvant = debut
        humeur = h
        dessin = d
        change = temps
        debut = temps
        // On cligne en changeant d'humeur, comme tout le monde.
        val avant = humeurAvant
        if (h != null && avant != null && h != Humeur.SURPRISE && h != Humeur.COMPLICE && h != Humeur.DORT &&
            avant != Humeur.COMPLICE && avant != Humeur.DORT && temps - visage.clinT > .6
        ) {
            visage.clinT = temps + .02
            clin = temps + 2.5
        }
    }

    /**
     * Avance de [dt] secondes et calcule l'image. [son] : le niveau du micro.
     * [parole] : le niveau réel de sa voix, négatif quand on ne l'a pas.
     * [fixe] : « Supprimer les animations » ; le visage change de position sans bouger.
     */
    fun avancer(dt: Float, entree: Entree, son: Float = 0f, parole: Float = -1f, fixe: Boolean = false) {
        if (colonnes == 0) return
        calme = fixe
        val pasDeTemps = dt.coerceIn(0f, .05f)
        // Le changement date de l'image d'avant, comme dans la référence.
        ecouterEntree(entree)
        choisir(entree.humeur)
        // La toute première image n'est pas un changement.
        if (!commencee) change = -9.0
        commencee = true
        temps += if (fixe) dt.toDouble() else pasDeTemps.toDouble()

        // La voix : le vrai niveau quand on l'a ; sinon un rythme simulé.
        val h = humeur
        val voulu = when {
            fixe -> 0f
            h == Humeur.PARLE -> if (parole >= 0f) min(1f, parole) else (.3 + .6 * abs(sin(temps * 9) * sin(temps * 3.3))).toFloat()
            h == Humeur.ECOUTE -> son
            else -> 0f
        }
        niveau += (voulu - niveau) * min(1f, pasDeTemps * (if (voulu > niveau) 26 else 13))
        visage.mimer(pasDeTemps, temps, h, humeurAvant, change, niveau, fixe)
        regarder(pasDeTemps, h, fixe)
        if (!fixe && temps > clin && h != Humeur.DORT && h != Humeur.SURPRISE && h != Humeur.COMPLICE && h != Humeur.CONTENTE) {
            visage.clinT = temps
            clin = temps + if (hasard() < .2f) .35f else mel(2f, 6f, hasard())
        }

        p = b
        p.vider()
        scene(humeur, dessin, (temps - debut).toFloat())
        ecrire()
        // Entre le visage et une icône, et là seulement, une onde part du centre et redessine les points.
        val w = (temps - change).toFloat()
        val onde = !fixe && w < .75f && (humeur == null || humeurAvant == null)
        if (onde) {
            p = a
            p.vider()
            scene(humeurAvant, dessinAvant, w + (change - debutAvant).toFloat())
            ecrire()
        }
        allumer(pasDeTemps, onde, w, fixe)
        flouter()
    }

    private fun regarder(dt: Float, h: Humeur?, fixe: Boolean) {
        if (temps > regardT) {
            regardT = temps + 1.1 + hasard() * 3
            val ailleurs = hasard() < .55f
            regardX = if (ailleurs) (hasard() * 2 - 1) * 2.6f else 0f
            regardY = if (ailleurs) (hasard() * 2 - 1) * 1.5f else 0f
        }
        val x: Float
        val y: Float
        when (h) {
            Humeur.PENSE -> {
                x = 2.4f + .5f * sin(temps * 1.1).toFloat()
                y = -2.2f + .3f * sin(temps * .7).toFloat()
            }
            Humeur.CURIEUSE -> {
                x = 1.3f * sin(temps * 1.4).toFloat()
                y = 0f
            }
            Humeur.DESOLEE -> {
                x = -.5f
                y = 1f
            }
            Humeur.ECOUTE -> {
                x = regardX * .1f
                y = .1f
            }
            Humeur.PARLE -> {
                x = regardX * .3f
                y = 0f
            }
            Humeur.REPOS, null -> {
                x = regardX
                y = regardY
            }
            else -> {
                x = 0f
                y = 0f
            }
        }
        val part = if (fixe) 1f else min(1f, dt * (if (h == Humeur.DESOLEE || h == Humeur.DORT) 4 else 9))
        visage.gx += ((if (fixe && h == Humeur.REPOS) 0f else x) - visage.gx) * part
        visage.gy += ((if (fixe && h == Humeur.REPOS) 0f else y) - visage.gy) * part
    }

    private fun scene(h: Humeur?, d: Dessin?, s: Float) {
        fond()
        if (h == null) {
            if (d != null) jouer(d, s)
            return
        }
        visage.dessiner(p, u, cx, cy, temps, calme)
        if (h == Humeur.DORT) dormir(s)
    }

    private fun ecrire() {
        val t = pages ?: return
        p.ecrire(t, ((temps - texteDebut) / MOT).toFloat(), vus + 2)
    }

    /** Le frémissement du fond. */
    private fun fond() {
        val t = if (calme) 0f else temps.toFloat()
        for (y in 0 until p.l) {
            for (x in 0 until p.c) {
                val d = hypot(x - cx, y - cy)
                p.point(x, y, ONDE * (.5f + .5f * sin(d * .45f / z - t * 1.1f)))
            }
        }
    }

    /** Les petits z. */
    private fun dormir(s: Float) {
        val doux = lis(1f, 2.2f, if (calme) 9f else s)
        for (q in 0..2) {
            val k = (((if (calme) .3 else temps * .22) + q / 3.0) % 1).toFloat()
            // Ils montent l'un derrière l'autre, assez écartés pour ne jamais se toucher.
            val n = ((if (k < .5f) 3 else 4) * z).roundToInt()
            val x = (cx + (k * 10 - 1) * z).roundToInt()
            val y = (cy - (7 + k * 5) * z).roundToInt()
            val l = sin(k * PI.toFloat()) * .6f * doux
            for (i in 0 until n) {
                p.point(x + i, y, l)
                p.point(x + i, y + n - 1, l)
                p.point(x + n - 1 - i, y + i, l)
            }
        }
    }

    /** Une icône et son geste : comment l'ensemble entre et vit. */
    private fun jouer(d: Dessin, s: Float) {
        var dx = (cx - 16).roundToInt()
        var dy = (max(0f, (vus - 32) * .42f)).roundToInt()
        val g = if (calme) "" else d.geste
        // La durée d'une fiche de la référence : la sortie de « traverse » n'arrive qu'après.
        val sortie = if (g == "traverse" && s > 3.1f) (s - 3.1f) / .9f else 0f
        val coeur = dy + 17f
        var fort = 0f
        var filtre = 0
        var bord = 0f
        when (g) {
            "traverse" -> {
                val v = 1 - (1 - born(s / 1.1f)).pow(3)
                dx += (-34 * (1 - v) + 36 * sortie * sortie).roundToInt()
                if (v < 1 || sortie > 0) dy += (abs(sin(s * 14)) * -1).roundToInt()
            }
            "tombe" -> {
                val t = s / .42f
                val y = when {
                    t < 1 -> -30 * (1 - t * t)
                    t < 1.9f -> -5 * sin((t - 1) / .9f * PI.toFloat())
                    t < 2.5f -> -2 * sin((t - 1.9f) / .6f * PI.toFloat())
                    else -> 0f
                }
                dy += y.roundToInt()
            }
            "pousse" -> {
                bord = coeur + 10 - 22 * lis(0f, 1.1f, s)
                filtre = 1
            }
            "tremble" -> if (s % 1.3f < .7f) dx += (sin(s * 38) * 1.1f).roundToInt()
            "bat" -> {
                val v = (s + .9f) % 1.15f
                fort = exp(-((v - .15f) * 9).pow(2)) + .7f * exp(-((v - .45f) * 9).pow(2))
            }
            "flotte" -> dy += (1.3f * sin(s * 2.2f)).roundToInt()
            "apparait" -> {
                bord = s * 26
                filtre = 2
                if (s > 1) dy += (.9f * sin((s - 1) * 1.9f)).roundToInt()
            }
        }
        val avant = filtre != 0 || fort > 0f
        if (avant) garde.copier(p)
        val gauche = dx + 16 - 12
        val sommet = dy + 16 - 12
        for (j in 0 until 25) {
            for (i in 0 until 25) {
                val v = d.cases[j * 25 + i].toInt()
                if (v > 0) p.point(gauche + i, sommet + j, ((v - 1) % 10 + 1) / 10f, if (v > 10) 1f else 0f)
            }
        }
        if (filtre != 0) {
            for (y in 0 until p.l) {
                for (x in 0 until p.c) {
                    val i = y * p.c + x
                    if (p.lum[i] == garde.lum[i]) continue
                    // 0 : pas encore là · 1 : là · 2 : le front, en ambre.
                    val k = if (filtre == 1) {
                        if (y >= bord) (if (y < bord + 1.5f && s < 1.1f) 2 else 1) else 0
                    } else {
                        val q = hypot(x - cx, y - coeur)
                        if (q < bord) (if (q > bord - 2.5f && bord < 18) 2 else 1) else 0
                    }
                    if (k == 0) {
                        p.lum[i] = garde.lum[i]
                        p.amb[i] = garde.amb[i]
                    } else if (k == 2) p.amb[i] = 1f
                }
            }
        }
        if (fort > .25f) {
            gonfle.copier(p)
            val c = p.c
            for (y in 1 until p.l - 1) {
                for (x in 1 until c - 1) {
                    val i = y * c + x
                    if (gonfle.lum[i] > .3f) continue
                    voisin(i, i - 1, fort)
                    voisin(i, i + 1, fort)
                    voisin(i, i - c, fort)
                    voisin(i, i + c, fort)
                }
            }
        }
    }

    private fun voisin(i: Int, j: Int, fort: Float) {
        if (gonfle.lum[j] > .5f && gonfle.lum[j] != garde.lum[j]) {
            p.lum[i] = max(p.lum[i], fort * .75f)
            p.amb[i] = max(p.amb[i], gonfle.amb[j])
        }
    }

    /** La montée et la descente des points, puis leurs couleurs. */
    private fun allumer(dt: Float, onde: Boolean, w: Float, fixe: Boolean) {
        val c = colonnes
        for (y in 0 until lignes) {
            for (x in 0 until c) {
                val i = y * c + x
                var l = b.lum[i]
                var am = b.amb[i]
                if (onde) {
                    val d = hypot(x - cx, y - cy) - w * 62 * z
                    if (d > 0) {
                        l = a.lum[i]
                        am = a.amb[i]
                    } else if (d > -3) l = max(l, .55f)
                }
                if (fixe) {
                    lumieres[i] = l
                    ambres[i] = am
                } else {
                    lumieres[i] += (l - lumieres[i]) * min(1f, dt * (if (l > lumieres[i]) 30 else 11))
                    if (l > .12f) ambres[i] += (am - ambres[i]) * min(1f, dt * 22)
                }
                val v = lumieres[i]
                val f = ETEINT + (1 - ETEINT) * v
                val k = min(1f, ambres[i] * born(v * 3))
                // Blanc chaud vers ambre.
                val r = mel(255f, 245f, k)
                val vert = mel(253f, 176f, k)
                val bleu = mel(248f, 65f, k)
                couleurs[i] = rgb(r * f, vert * f, bleu * f)
                val e = if (v > .3f) v * v else 0f
                val j = i * 3
                flouA[j] = (r * .55f + 245 * .45f) * e
                flouA[j + 1] = (vert * .55f + 176 * .45f) * e
                flouA[j + 2] = (bleu * .55f + 65 * .45f) * e
            }
        }
    }

    private fun rgb(r: Float, v: Float, b: Float) = (0xFF shl 24) or (r.toInt() shl 16) or (v.toInt() shl 8) or b.toInt()

    /** Le halo : l'image des points, floutée en tout petit ; la puce graphique l'étire ensuite. */
    private fun flouter() {
        val c = colonnes
        val n = lignes
        for (y in 0 until n) {
            for (x in 0 until c) {
                for (k in 0 until 3) {
                    var q = 0f
                    for (g in -2..2) {
                        val xx = x + g
                        if (xx >= 0 && xx < c) q += flouA[(y * c + xx) * 3 + k] * NOYAU[g + 2]
                    }
                    flouB[(y * c + x) * 3 + k] = q
                }
            }
        }
        for (y in 0 until n) {
            for (x in 0 until c) {
                var r = 0f
                var v = 0f
                var bleu = 0f
                for (g in -2..2) {
                    val yy = y + g
                    if (yy < 0 || yy >= n) continue
                    val j = (yy * c + x) * 3
                    val poids = NOYAU[g + 2]
                    r += flouB[j] * poids
                    v += flouB[j + 1] * poids
                    bleu += flouB[j + 2] * poids
                }
                halo[y * c + x] = rgb(min(255f, r + .5f), min(255f, v + .5f), min(255f, bleu + .5f))
            }
        }
    }
}
