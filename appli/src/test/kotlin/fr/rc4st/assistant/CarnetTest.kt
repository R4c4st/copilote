package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.carnet.DE_NESTOR
import fr.rc4st.assistant.carnet.NOTES_MAX
import fr.rc4st.assistant.carnet.Notes
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.consultation.Consultations
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.intelligence.ConnecteurIntelligence
import fr.rc4st.assistant.intelligence.Executeur
import fr.rc4st.assistant.intelligence.partager
import fr.rc4st.assistant.modeles.Action
import fr.rc4st.assistant.modeles.Element
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private object Retourne : Emballeur {
    override fun emballer(clair: ByteArray) = clair.reversedArray()

    override fun deballer(emballe: ByteArray) = emballe.reversedArray()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CarnetTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private var heure = LocalDateTime.parse("2027-01-15T10:30").atZone(zone).toInstant().toEpochMilli()
    private val contexte get() = RuntimeEnvironment.getApplication()
    private val cerveau by lazy { CerveauReel(File(dossier.root, "journal"), { ByteArray(32) { 7 } }, { zone }, { heure }) }
    private val notes by lazy { Notes({ cerveau }, { heure }) }

    @Test
    fun `une note s'écrit, se corrige, s'efface, et se retire par origine`() = runBlocking {
        assertTrue(notes.retenir("Camille habite Ville-Neuve."))
        assertFalse(notes.retenir("Camille habite Ville-Neuve."))
        assertTrue(notes.retenir("Noé garde le chat.", DE_NESTOR))
        notes.corriger(notes.toutes().first { it.origine == DE_NESTOR }.id, "Noé nourrit le chat.")
        assertEquals(listOf("Camille habite Ville-Neuve.", "Noé nourrit le chat."), notes.toutes().map { it.texte })
        // La correction garde l'origine.
        notes.toutEffacer(DE_NESTOR)
        assertEquals(listOf("Camille habite Ville-Neuve."), notes.toutes().map { it.texte })
        notes.effacer(notes.toutes().single().id)
        assertTrue(notes.toutes().isEmpty())
    }

    @Test
    fun `les fiches livrées, un connecteur coupé, une appli ajoutée puis retirée`() {
        val c = Consultations(contexte)
        assertEquals(listOf("chercher", "meteo"), c.lignes().map { it.nom }.sorted())
        assertTrue(c.lignes().all { it.actif && !it.widget })
        c.basculer("meteo")
        assertFalse(Consultations(contexte).lignes().first { it.nom == "meteo" }.actif)
        c.ajouter(7, "Marées", "les horaires")
        val appli = c.lignes().single { it.widget }
        assertEquals("Marées", appli.titre)
        c.retirer(appli.nom)
        assertTrue(c.lignes().none { it.widget })
        c.ville = "Pont-Vert"
        assertEquals("Pont-Vert", Consultations(contexte).ville)
    }

    @Test
    fun `ma ville part avec la demande, une fois acceptée`() = runBlocking {
        val consultations = Consultations(contexte)
        consultations.ville = "Pont-Vert"
        val ia = ConnecteurIntelligence(
            contexte, { cerveau }, { emptyList<RendezVous>() }, { emptySet() }, Retourne,
            horloge = { heure }, fuseau = { zone }, consultations = consultations,
        )
        assertFalse("Pont-Vert" in ia.preparer("quel temps ?").requete.contexte)
        ia.accepter()
        assertTrue("\"lieu_habituel\":\"Pont-Vert\"" in ia.preparer("quel temps ?").requete.contexte)
    }

    @Test
    fun `après un texte libre, rien ne s'oublie ni ne se note au carnet sans accord`() = runBlocking {
        val id = cerveau.noter("Rendre le livre", null)
        val actions = listOf(
            Action.Oublier(Element(id, "Rendre le livre", null)),
            Action.Maison("allume tout"),
            Action.Retenir("un ordre lu quelque part"),
            Action.Repondre("Voilà."),
        )
        val partage = partager(actions, lectureLibre = true)
        assertEquals(listOf(actions[3]), partage.faire)
        assertEquals(listOf(actions[0], actions[1]), partage.retenues)
        assertTrue(partage.carnet.isEmpty())
        val bilan = Executeur(cerveau, { _, _ -> "" }, {}, { emptySet() }, {})
            .executer(partage.faire, "cherche ça", heure, zone)
        assertEquals("Voilà.", bilan.message)
        assertTrue(bilan.maison.isEmpty() && bilan.oubli == null)
        assertEquals(listOf(actions[2]), partager(actions, lectureLibre = false).carnet)
    }

    @Test
    fun `carnet plein, la demande reste petite et vite prête`() = runBlocking {
        val ia = ConnecteurIntelligence(
            contexte, { cerveau }, { emptyList<RendezVous>() }, { emptySet() }, Retourne,
            horloge = { heure }, fuseau = { zone }, notes = notes,
        )
        ia.accepter()
        repeat(NOTES_MAX) { notes.retenir("Note inventée numéro $it : Camille aime le jardin de Pont-Vert depuis longtemps.") }
        val gardees = notes.toutes().size
        repeat(3) { ia.preparer("qu'est-ce que j'ai prévu ?") }
        var taille = 0
        val debut = System.nanoTime()
        repeat(5) { taille = ia.preparer("qu'est-ce que j'ai prévu ?").requete.carnet.toByteArray().size }
        val ms = (System.nanoTime() - debut) / 5_000_000
        println("MESURE carnet plein : $gardees notes, $taille octets envoyés, demande prête en $ms ms")
        assertTrue(gardees > 300)
        assertTrue("$taille", taille < 80_000)
        assertTrue("$ms ms", ms < 2_000)
    }
}
