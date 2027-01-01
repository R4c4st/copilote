package fr.rc4st.assistant

import fr.rc4st.assistant.rendu.ETOILES_AU_PLUS
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.rendu.IMAGES_ACTIF
import fr.rc4st.assistant.rendu.IMAGES_REPOS
import fr.rc4st.assistant.rendu.IMAGES_SOMMEIL
import fr.rc4st.assistant.rendu.Inclinaison
import fr.rc4st.assistant.rendu.NEURONES
import fr.rc4st.assistant.rendu.Point
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.rendu.cadence
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La scène seule. Les nombres de référence sortent du prototype, exécuté avec Node. */
class RenduTest {
    private fun scene() = Scene().apply { taille(412f, 892f) }

    private fun Scene.vivre(secondes: Float, entree: Entree, son: Float = 0f) =
        repeat((secondes * 60).toInt()) { avancer(1 / 60f, entree, son) }

    private fun Scene.etendue() = neurones.map { hypot(it.x, it.y) }.average()

    @Test
    fun memeEchelleEtMemesPlacesQueLePrototype() {
        val scene = scene()
        assertEquals(1.14444f, scene.echelle, 1e-4f)
        assertEquals(396.94f, scene.centre, 1e-2f)
        fun verifier(i: Int, lacet: Double, x: Float, y: Float) {
            val n = scene.neurones[i]
            val p = Point()
            scene.placer(p, n.u, i * 2.39996, n.r, lacet, .22f)
            assertEquals(x, p.x, 1e-3f)
            assertEquals(y, p.y, 1e-3f)
        }
        assertEquals(80.087925f, scene.neurones[0].r, 1e-4f)
        assertEquals(.898f, scene.neurones[5].u, 1e-5f)
        // Déployée.
        verifier(0, 0.0, 64.94295f, -103.89189f)
        verifier(40, 0.0, -12.65616f, 125.90514f)
        // Resserrée.
        scene.avancer(0f, Entree(EtatVisuel.ECOUTE), 0f, calme = true)
        assertEquals(0f, scene.ouverture, 0f)
        verifier(5, .4, 59.45417f, 117.89776f)
        verifier(83, .4, 14.46908f, -59.05338f)
    }

    @Test
    fun aucunNombrePerduDansAucunEtat() {
        val scene = scene()
        EtatVisuel.entries.forEachIndexed { i, etat ->
            val faites = List(i * 12) { "f$it" }
            scene.vivre(2.5f, Entree(etat, faites, "n$i", if (i % 2 == 0) 300f else 0f), son = .8f)
            for (p in scene.neurones.toList<Point>() + scene.etoiles) {
                assertTrue("$etat", p.x.isFinite() && p.y.isFinite() && p.k.isFinite() && p.p.isFinite())
            }
            assertTrue(scene.niveau in 0f..1f)
            assertTrue(scene.centre.isFinite() && scene.serre in .5f..1f)
        }
    }

    @Test
    fun elleSeResserreQuandElleEcoute() {
        val scene = scene()
        scene.vivre(1f, Entree())
        val deployee = scene.etendue()
        val premiere = scene().apply { avancer(1 / 60f, Entree(EtatVisuel.ECOUTE), 0f) }
        // Sans sauter.
        assertTrue(premiere.ouverture > .8f)
        scene.vivre(2f, Entree(EtatVisuel.ECOUTE))
        assertTrue(scene.etendue() < deployee * .6)
        assertTrue(scene.ouverture < .01f)
    }

    @Test
    fun chaqueMotEntenduLaContracte() {
        val scene = scene()
        scene.vivre(1f, Entree(EtatVisuel.ECOUTE), son = 0f)
        assertEquals(0f, scene.secousse, 0f)
        scene.avancer(1 / 60f, Entree(EtatVisuel.ECOUTE), .9f)
        assertTrue(scene.secousse > .9f)
    }

    @Test
    fun lesChosesDejaFaitesSontLaSansNaitre() {
        val scene = scene()
        scene.avancer(0f, Entree(faites = listOf("a", "b")), 0f)
        assertEquals(listOf("a", "b"), scene.etoiles.map { it.cle })
        assertTrue(scene.etoiles.all { it.age > 90 })
        assertEquals(EtatVisuel.REPOS, scene.etat)
    }

    @Test
    fun uneEtoileNaitPuisRejointSaPlace() {
        val scene = scene()
        scene.vivre(1f, Entree(faites = listOf("a")))
        val avec = Entree(faites = listOf("a", "b"))
        scene.avancer(1 / 60f, avec, 0f)
        assertEquals(EtatVisuel.NOTE, scene.etat)
        assertTrue(scene.enCours)
        scene.vivre(1f, avec)
        assertEquals(EtatVisuel.REPOS, scene.etat)
        scene.vivre(8f, avec)
        assertEquals(listOf("a", "b"), scene.etoiles.map { it.cle })
        assertTrue(!scene.enCours)
        assertEquals(1f, scene.etoiles[1].presence, 0f)
    }

    @Test
    fun uneChoseSeulementNoteeSEteint() {
        val scene = scene()
        scene.avancer(0f, Entree(), 0f)
        val notee = Entree(notee = "n")
        scene.avancer(1 / 60f, notee, 0f)
        assertEquals(EtatVisuel.NOTE, scene.etat)
        scene.vivre(3.5f, notee)
        assertEquals(1f, scene.etoiles.single().presence, 0f)
        scene.vivre(3f, notee)
        assertTrue(scene.etoiles.isEmpty())
        // Faite ensuite, elle renaît et reste.
        scene.vivre(8f, Entree(faites = listOf("n"), notee = "n"))
        assertEquals(1f, scene.etoiles.single().presence, 0f)
    }

    @Test
    fun uneEtoileGardeSaPlace() {
        val scene = scene()
        scene.avancer(0f, Entree(faites = listOf("a", "b", "c")), 0f)
        scene.avancer(0f, Entree(faites = listOf("b", "c")), 0f)
        assertEquals(listOf(1, 2), scene.etoiles.map { it.place })
        scene.avancer(0f, Entree(faites = listOf("b", "c", "d")), 0f)
        assertEquals(listOf("d", "b", "c"), scene.etoiles.map { it.cle })
    }

    @Test
    fun soixanteDixEtoilesAuPlus() {
        val scene = scene()
        scene.avancer(0f, Entree(faites = List(100) { "f$it" }), 0f)
        assertEquals(ETOILES_AU_PLUS, scene.etoiles.size)
        assertEquals("f30", scene.etoiles.first().cle)
        assertEquals(NEURONES, scene.neurones.size)
    }

    @Test
    fun imageFixeToutDeSuiteEnPlace() {
        val scene = scene()
        scene.avancer(0f, Entree(EtatVisuel.DORT, listOf("a")), 0f, calme = true)
        assertEquals(EtatVisuel.DORT.lum, scene.lumiere, 1e-6f)
        scene.avancer(0f, Entree(faites = listOf("a", "b")), 0f, calme = true)
        assertEquals(EtatVisuel.REPOS, scene.etat)
        assertEquals(0f, scene.force, 0f)
    }

    @Test
    fun lInclinaisonResteDansSesBornes() {
        val i = Inclinaison()
        i.mesurer(0f, 6.9f, 6.9f)
        assertEquals(0f, i.x, 1e-6f)
        i.mesurer(-6f, 5.5f, 5.5f)
        assertEquals(1.1f, i.x, 0f)
        i.mesurer(3f, 6.9f, 6.9f)
        assertTrue(i.x < 0 && i.x >= -1.1f)
        i.mesurer(0f, 0f, 0f)
        assertTrue(i.x.isFinite() && i.y.isFinite())
    }

    @Test
    fun cadences() {
        val r = EtatVisuel.REPOS
        assertEquals(IMAGES_REPOS, cadence(true, false, true, r, false, 60_000))
        assertEquals(IMAGES_ACTIF, cadence(true, false, true, r, false, 100))
        assertEquals(IMAGES_ACTIF, cadence(true, false, true, r, true, 60_000))
        assertEquals(IMAGES_ACTIF, cadence(true, false, true, EtatVisuel.ECOUTE, false, 60_000))
        assertEquals(IMAGES_SOMMEIL, cadence(true, false, true, EtatVisuel.DORT, false, 60_000))
        assertEquals(0, cadence(true, true, true, r, false, 100))
        assertEquals(0, cadence(true, false, false, r, false, 100))
        assertEquals(0, cadence(false, false, true, r, false, 100))
    }
}
