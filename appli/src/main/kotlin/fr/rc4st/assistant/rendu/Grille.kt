package fr.rc4st.assistant.rendu

import java.text.Normalizer
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * La grille de points et les lettres écrites en points, sans rien d'Android.
 * Portage de la référence validée : mêmes constantes, mêmes formules.
 */

internal fun born(x: Float, a: Float = 0f, b: Float = 1f) = min(b, max(a, x))

internal fun mel(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun lis(a: Float, b: Float, x: Float): Float {
    val t = born((x - a) / (b - a))
    return t * t * (3 - 2 * t)
}

/** Pour chaque point : sa lumière, et sa part d'ambre. */
internal class Tampon(val c: Int, val l: Int) {
    val lum = FloatArray(c * l)
    val amb = FloatArray(c * l)

    fun vider() {
        lum.fill(0f)
        amb.fill(0f)
    }

    fun copier(de: Tampon) {
        de.lum.copyInto(lum)
        de.amb.copyInto(amb)
    }

    /** Les couches s'ajoutent : le plus lumineux gagne. */
    fun point(x: Int, y: Int, v: Float, a: Float = 0f) {
        if (x < 0 || y < 0 || x >= c || y >= l || v <= 0f) return
        val i = y * c + x
        if (v > lum[i]) {
            lum[i] = min(1f, v)
            amb[i] = a
        } else if (a > 0f && v > .3f) amb[i] = max(amb[i], a)
    }

    /** Remplace le point au lieu de l'additionner : les couches se recouvrent. */
    fun poser(x: Int, y: Int, v: Float, a: Float) {
        if (x < 0 || y < 0 || x >= c || y >= l) return
        val i = y * c + x
        lum[i] = max(lum[i] * (1 - min(1f, v * 3)), v)
        amb[i] = a
    }

    /** Appelle [f] pour chaque point du rectangle, dans la grille. */
    inline fun dans(x0: Float, y0: Float, x1: Float, y1: Float, f: (Int, Int) -> Unit) {
        var y = max(0, floor(y0).toInt())
        val finY = min(l - 1, kotlin.math.ceil(y1).toInt())
        val debutX = max(0, floor(x0).toInt())
        val finX = min(c - 1, kotlin.math.ceil(x1).toInt())
        while (y <= finY) {
            var x = debutX
            while (x <= finX) {
                f(x, y)
                x++
            }
            y++
        }
    }
}

// Les lettres : 3 points sur 5, donc 10 par ligne.

private val LETTRES: Map<Char, Array<String>> = (
    "A .#. #.# ### #.# #.#|B ##. #.# ##. #.# ##.|C ### #.. #.. #.. ###|D ##. #.# #.# #.# ##.|E ### #.. ##. #.. ###|" +
        "F ### #.. ##. #.. #..|G ### #.. #.# #.# ###|H #.# #.# ### #.# #.#|I # # # # #|J ..# ..# ..# #.# ###|" +
        "K #.# #.# ##. #.# #.#|L #.. #.. #.. #.. ###|M #...# ##.## #.#.# #...# #...#|N #..# ##.# #.## #..# #..#|" +
        "O ### #.# #.# #.# ###|P ### #.# ### #.. #..|Q ### #.# #.# ### ..#|R ### #.# ##. #.# #.#|S ### #.. ### ..# ###|" +
        "T ### .#. .#. .#. .#.|U #.# #.# #.# #.# ###|V #.# #.# #.# #.# .#.|W #...# #...# #.#.# ##.## #...#|" +
        "X #.# #.# .#. #.# #.#|Y #.# #.# .#. .#. .#.|Z ### ..# .#. #.. ###|. . . . . #|, . . . # #|? ### ..# .## ... .#.|" +
        "! # # # . #|' # # . . .|: . # . # .|- ... ... ### ... ...|" +
        "0 ### #.# #.# #.# ###|1 .#. ##. .#. .#. ###|2 ### ..# ### #.. ###|3 ### ..# .## ..# ###|4 #.# #.# ### ..# ..#|" +
        "5 ### #.. ### ..# ###|6 ### #.. ### #.# ###|7 ### ..# ..# .#. .#.|8 ### #.# ### #.# ###|9 ### #.# ### ..# ###|" +
        // Ajoutés : ce que ses phrases contiennent aussi, et que la référence n'avait pas.
        "% #.# ..# .#. #.. #.#|/ ..# ..# .#. #.. #..|+ ... .#. ### .#. ...|€ .## #.. ##. #.. .##|° ## ## .. .. .."
    ).split('|').associate { f ->
    val morceaux = f.split(' ')
    morceaux[0][0] to morceaux.drop(1).toTypedArray()
}

/** Sur deux rangs, pour qu'un É, un È et un Ë ne se confondent pas : des paires (colonne, hauteur au-dessus de la lettre). */
private val ACCENTS = mapOf(
    '\u0301' to intArrayOf(1, 2, 2, 3), '\u0300' to intArrayOf(1, 2, 0, 3),
    '\u0302' to intArrayOf(0, 2, 1, 3, 2, 2), '\u0308' to intArrayOf(0, 2, 2, 2),
)

internal class Lettre(val g: Array<String>) {
    var accent: IntArray? = null
    var cedille = false
    val large get() = g[0].length
}

internal fun lettres(mot: String): List<Lettre> {
    val r = ArrayList<Lettre>()
    val propre = Normalizer.normalize(
        mot.replace('’', '\'').replace("œ", "oe").replace("Œ", "OE").uppercase(), Normalizer.Form.NFD,
    )
    for (c in propre) {
        val accent = ACCENTS[c]
        when {
            c == '\u0327' -> r.lastOrNull()?.cedille = true
            accent != null -> r.lastOrNull()?.accent = accent
            else -> LETTRES[c]?.let { r.add(Lettre(it)) }
        }
    }
    return r
}

private fun large(r: List<Lettre>) = r.sumOf { it.large + 1 } - 1

/** Un mot placé dans sa ligne ; [n] : son rang dans le temps. */
internal class Mot(val r: List<Lettre>, val n: Int, val x: Int, val large: Int)

/** [pages] : des pages de lignes de mots. [duree] : le nombre de temps pour tout dire, silences compris. */
internal class Texte(val pages: List<List<List<Mot>>>, val duree: Int)

/** Des pages de trois lignes, sans jamais couper un mot, sauf un mot plus large que la grille. */
internal fun mettre(texte: String, colonnes: Int): Texte {
    // Un point de marge de chaque côté.
    val place = colonnes - 2
    val pages = ArrayList<List<List<Mot>>>()
    var page = ArrayList<List<Mot>>()
    var ligne = ArrayList<Mot>()
    var x = 0
    var n = 0
    fun tourner() {
        if (page.isEmpty()) return
        pages.add(page)
        page = ArrayList()
        n += 2
    }
    fun finir() {
        if (ligne.isEmpty()) return
        page.add(ligne)
        ligne = ArrayList()
        x = 0
        if (page.size == 3) tourner()
    }
    // Les signes doubles restent collés à leur mot.
    val mots = texte.replace(Regex("\\s+"), " ").replace(Regex(" ([:?!;»])"), "\u00a0$1").split(' ')
    for (mot in mots) {
        val tout = lettres(mot)
        if (tout.isEmpty()) continue
        var reste = tout
        while (reste.isNotEmpty()) {
            var pris = reste.size
            while (pris > 1 && large(reste.subList(0, pris)) > place) pris--
            val r = reste.subList(0, pris)
            reste = reste.subList(pris, reste.size)
            val w = large(r)
            if (x > 0 && x + 3 + w > place) finir()
            val debut = if (x > 0) x + 3 else 0
            ligne.add(Mot(r, n++, debut, w))
            x = debut + w
        }
        if (mot.last() in ".?!") {
            finir()
            tourner()
        }
    }
    finir()
    tourner()
    return Texte(pages, n)
}

/** Écrit la page du moment à partir de la ligne [y0]. [q] : le temps en mots ; le mot en cours est ambre. */
internal fun Tampon.ecrire(texte: Texte, q: Float, y0: Int) {
    val pages = texte.pages
    if (pages.isEmpty()) return
    var k = 0
    while (k < pages.size - 1 && pages[k].last().last().n + 3 < q) k++
    val page = pages[k]
    for (j in page.indices) {
        val ligne = page[j]
        val dernier = ligne[ligne.size - 1]
        val x0 = ((c - dernier.x - dernier.large) / 2f).roundToInt()
        for (m in ligne.indices) {
            val mot = ligne[m]
            val v = born((q - mot.n) * 2)
            if (v <= 0f) continue
            var x = x0 + mot.x
            val or = if (q - mot.n < 1) 1f else 0f
            val y = y0 + j * 9
            for (i in mot.r.indices) {
                val lettre = mot.r[i]
                for (b in lettre.g.indices) {
                    val rang = lettre.g[b]
                    for (a in rang.indices) if (rang[a] == '#') point(x + a, y + b, v, or)
                }
                lettre.accent?.let { for (a in it.indices step 2) point(x + it[a], y - it[a + 1], v * .8f, or) }
                if (lettre.cedille) point(x + 1, y + 6, v * .8f, or)
                x += lettre.large + 1
            }
        }
    }
}
