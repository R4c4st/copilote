package fr.rc4st.assistant

import fr.rc4st.assistant.rendu.CORPS
import fr.rc4st.assistant.rendu.Conduite
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.rendu.GRAINS
import fr.rc4st.assistant.rendu.IMAGES_ACTIF
import fr.rc4st.assistant.rendu.IMAGES_REPOS
import fr.rc4st.assistant.rendu.Image
import fr.rc4st.assistant.rendu.NEURONES
import fr.rc4st.assistant.rendu.Resolution
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.rendu.Toile
import fr.rc4st.assistant.rendu.cadence
import fr.rc4st.assistant.rendu.dose
import fr.rc4st.assistant.rendu.place
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le visuel sans OpenGL. Les nombres de référence sortent du prototype, exécuté avec Node. */
class RenduTest {
    @Test
    fun memesTiragesQueLePrototype() {
        assertEquals(NEURONES, CORPS.neurones.size)
        assertEquals(2256, CORPS.segments.size / 6)
        assertEquals(GRAINS * 8, CORPS.grains.size)
        val n = CORPS.neurones[83]
        assertEquals(0.07184998056782166, n.x, 1e-9)
        assertEquals(0.6080662299232499, n.y, 1e-9)
        assertEquals(0.28354299461732535, n.u, 1e-9)
        assertEquals(0.7596702892333269, n.s, 1e-9)
        assertArrayEquals(
            floatArrayOf(.40032625f, -.33334264f, -.03128046f, .32532883f, 8f, 17f, -.17613706f, .22221112f),
            CORPS.grains.copyOfRange(0, 8), 1e-6f,
        )
        assertArrayEquals(
            floatArrayOf(.29406163f, -1.2198184f, .2605712f, .13868076f, 6f, 47f, .21245892f, .8374918f),
            CORPS.grains.copyOfRange(CORPS.grains.size - 8, CORPS.grains.size), 1e-6f,
        )
    }

    @Test
    fun memesPlacesQueLePrototype() {
        fun verifier(i: Int, o: Double, x: Double, y: Double) {
            val (a, b) = place(CORPS.neurones[i], 24.0, o, .5)
            assertEquals(x, a, 1e-9)
            assertEquals(y, b, 1e-9)
        }
        verifier(0, 0.0, -0.23076586384134312, 1.0992760485828783)
        verifier(5, .34, 0.200279169202868, 0.3531026630677374)
        verifier(40, -.09, -0.03181970077034696, 0.4128670302322851)
    }

    @Test
    fun leDosageEstLeMelange() = EtatVisuel.entries.forEach { assertEquals(.5f, dose(it)) }

    private fun image(scene: Scene, entree: Entree, dt: Float = 0f, calme: Boolean = true) =
        scene.avancer(dt, entree, 0f, 1080f, 2340f, calme)

    @Test
    fun uneChoseAUneEtoileDoreeQuElleGarde() {
        val scene = Scene()
        val avant = image(scene, Entree(etoiles = listOf("a", "b")))
        assertEquals(setOf("a", "b"), avant.places.keys)
        // Les halos dorés ont une force positive, les autres sont bleus.
        assertEquals(2, (0 until NEURONES).count { avant.halos[it * 4 + 3] > 0 })
        val apres = image(scene, Entree(etoiles = listOf("b")))
        assertEquals(avant.places.getValue("b"), apres.places.getValue("b"))
        assertEquals(1, (0 until NEURONES).count { apres.halos[it * 4 + 3] > 0 })
    }

    @Test
    fun auPlusSixEtoiles() =
        assertEquals(6, image(Scene(), Entree(etoiles = (1..9).map { "$it" })).places.size)

    @Test
    fun lEtoileFaiteSEteintEnDouceur() {
        val scene = Scene()
        image(scene, Entree(etoiles = listOf("a")))
        val force = { i: Image -> (0 until NEURONES).maxOf { i.halos[it * 4 + 3] } }
        val un = image(scene, Entree(), 1 / 60f, calme = false)
        assertTrue(force(un) > .5f)
        var i = un
        repeat(300) { i = image(scene, Entree(), 1 / 60f, calme = false) }
        assertTrue(force(i) < 0f)
    }

    @Test
    fun lEtatSApprocheSansSauter() {
        val scene = Scene()
        image(scene, Entree())
        val un = image(scene, Entree(EtatVisuel.ECOUTE), 1 / 60f, calme = false)
        assertTrue(un.o > 0f && un.o < EtatVisuel.ECOUTE.o / 4)
    }

    @Test
    fun cadences() {
        val v = EtatVisuel.VEILLE
        assertEquals(IMAGES_REPOS, cadence(true, false, true, v, false, 60_000))
        assertEquals(IMAGES_ACTIF, cadence(true, false, true, v, false, 100))
        assertEquals(IMAGES_ACTIF, cadence(true, false, true, EtatVisuel.ECOUTE, false, 60_000))
        assertEquals(0, cadence(true, true, true, v, false, 100))
        assertEquals(0, cadence(true, false, false, v, false, 100))
        assertEquals(0, cadence(false, false, true, v, false, 100))
    }

    @Test
    fun laResolutionEstPlafonneePuisBaisse() {
        val r = Resolution(3.5f)
        assertEquals(2.25f, r.valeur)
        assertFalse(r.mesurer(25f))
        assertFalse(r.mesurer(12f))
        assertFalse(r.mesurer(25f))
        assertFalse(r.mesurer(25f))
        assertTrue(r.mesurer(25f))
        assertTrue(r.valeur < 2.25f)
        repeat(60) { r.mesurer(40f) }
        assertEquals(1f, r.valeur)
    }

    private class Fausse(val journal: MutableList<String>, val perdue: () -> Boolean, val casse: Boolean) : Toile {
        override fun ouvrir() {
            if (casse) error("pas d'OpenGL")
            journal += "ouvrir"
        }

        override fun dessiner(image: Image): Boolean = !perdue().also { journal += if (it) "perte" else "image" }

        override fun fermer() {
            journal += "fermer"
        }
    }

    @Test
    fun contextePerduPuisRepris() {
        val journal = mutableListOf<String>()
        var pertes = 1
        var repli = 0
        val conduite = Conduite({ Fausse(journal, { pertes-- > 0 }, false) }) { repli++ }
        conduite.dessiner(image(Scene(), Entree()))
        assertEquals(listOf("ouvrir", "perte", "fermer", "ouvrir", "image"), journal)
        assertEquals(0, repli)
    }

    @Test
    fun sansOpenGlOnSeReplieUneFois() {
        val journal = mutableListOf<String>()
        val replis = mutableListOf<Throwable?>()
        val conduite = Conduite({ Fausse(journal, { false }, true) }) { replis += it }
        val i = image(Scene(), Entree())
        conduite.dessiner(i)
        conduite.dessiner(i)
        assertTrue(conduite.renoncee)
        assertEquals(1, replis.size)
        assertNotNull(replis[0])
    }

    @Test
    fun desPertesSansFinFinissentEnRepli() {
        var repli = 0
        val conduite = Conduite({ Fausse(mutableListOf(), { true }, false) }) { repli++ }
        conduite.dessiner(image(Scene(), Entree()))
        assertEquals(1, repli)
    }
}
