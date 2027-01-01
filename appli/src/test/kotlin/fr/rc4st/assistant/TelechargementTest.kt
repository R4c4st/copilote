package fr.rc4st.assistant

import fr.rc4st.assistant.voix.Reseau
import fr.rc4st.assistant.voix.Telechargement
import fr.rc4st.voix.Annule
import fr.rc4st.voix.Fichier
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Le téléchargement de la voix, sans réseau : réseau coupé, annulation, reprise, suppression. */
class TelechargementTest {
    @get:Rule
    val temporaire = TemporaryFolder()

    private val fichiers = listOf(Fichier("poids", "https://exemple.invalide/poids", 100, ""))
    private val dossier by lazy { temporaire.newFolder("voix") }
    private var reseau = Reseau.WIFI
    private var reussites = 0
    private val taches = mutableListOf<() -> Unit>()
    private var recevoir: ((Long, Long) -> Unit, () -> Boolean) -> Unit = { _, _ -> ecrire("poids", 100) }
    private val telechargement by lazy {
        Telechargement(dossier, { reseau }, { taches += it }, { reussites++ }, fichiers) { avancement, annule ->
            recevoir(avancement, annule)
        }
    }
    private val etat get() = telechargement.etat.value

    private fun ecrire(nom: String, taille: Int) = File(dossier, nom).writeBytes(ByteArray(taille))

    private fun executer() {
        while (taches.isNotEmpty()) taches.removeAt(0)()
    }

    /** Reçoit 40 octets, laisse faire [pendant], puis s'arrête si on le lui demande. */
    private fun partiel(pendant: () -> Unit = {}, suite: () -> Unit = {}) {
        recevoir = { avancement, annule ->
            ecrire("poids.part", 40)
            avancement(40, 100)
            pendant()
            if (annule()) throw Annule()
            suite()
        }
    }

    @Test
    fun reussiLaVoixEstLa() {
        telechargement.lancer(true)
        assertTrue(etat.enCours)
        executer()
        assertTrue(etat.installee)
        assertFalse(etat.enCours)
        assertEquals(1, reussites)
    }

    @Test
    fun interrompuPuisRepris() {
        partiel(suite = { throw IOException("coupure") })
        telechargement.lancer(true)
        executer()
        assertFalse(etat.installee)
        assertFalse(etat.enCours)
        assertEquals(40, etat.recu)
        assertEquals("Téléchargement interrompu. Ce qui est reçu est gardé.", etat.message)
        recevoir = { _, _ ->
            File(dossier, "poids.part").delete()
            ecrire("poids", 100)
        }
        telechargement.lancer(true)
        executer()
        assertTrue(etat.installee)
        assertEquals(null, etat.message)
    }

    @Test
    fun annuleGardeCeQuiEstRecu() {
        partiel(pendant = { telechargement.annuler() }, suite = { error("il fallait s'arrêter") })
        telechargement.lancer(true)
        executer()
        assertFalse(etat.enCours)
        assertEquals(40, etat.recu)
        assertEquals(null, etat.message)
        assertEquals(0, reussites)
    }

    @Test
    fun annuleAvantDeCommencer() {
        recevoir = { _, _ -> error("rien à recevoir") }
        telechargement.lancer(true)
        telechargement.annuler()
        executer()
        assertFalse(etat.enCours)
        assertEquals(null, etat.message)
    }

    @Test
    fun leWifiPartEnRoute() {
        partiel(pendant = { reseau = Reseau.MOBILE }, suite = { error("pas sur le forfait") })
        telechargement.lancer(true)
        executer()
        assertEquals("Pas de Wi-Fi. Ce qui est reçu est gardé.", etat.message)
        assertEquals(40, etat.recu)
    }

    @Test
    fun sansWifiRienNePartSaufSiOnLeVeut() {
        reseau = Reseau.MOBILE
        telechargement.lancer(true)
        assertTrue(taches.isEmpty())
        assertEquals("Pas de Wi-Fi. Ce qui est reçu est gardé.", etat.message)
        telechargement.lancer(false)
        executer()
        assertTrue(etat.installee)
    }

    @Test
    fun unSeulALaFois() {
        telechargement.lancer(true)
        telechargement.lancer(true)
        assertEquals(1, taches.size)
    }

    @Test
    fun supprimerRetireTout() {
        telechargement.lancer(true)
        executer()
        telechargement.supprimer()
        executer()
        assertFalse(etat.installee)
        assertEquals(0, etat.recu)
        assertTrue(dossier.list().orEmpty().isEmpty())
    }
}
