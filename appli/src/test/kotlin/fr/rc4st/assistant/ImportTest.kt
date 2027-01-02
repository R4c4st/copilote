package fr.rc4st.assistant

import android.content.Context
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.carnet.BrouillonImport
import fr.rc4st.assistant.carnet.ImportNestor
import fr.rc4st.assistant.carnet.Notes
import fr.rc4st.assistant.carnet.Relecture
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.intelligence.ConnecteurIntelligence
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Proposee
import fr.rc4st.assistant.ui.VueImport
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private object Miroir : Emballeur {
    override fun emballer(clair: ByteArray) = clair.reversedArray()

    override fun deballer(emballe: ByteArray) = emballe.reversedArray()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ImportTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private val heure = LocalDateTime.parse("2027-01-15T10:30").atZone(zone).toInstant().toEpochMilli()
    private val contexte get() = RuntimeEnvironment.getApplication()
    private var ouvert: CerveauReel? = null

    private fun cerveau() = ouvert
        ?: CerveauReel(File(dossier.root, "journal"), { ByteArray(32) { 7 } }, { zone }, { heure }).also { ouvert = it }

    private val preferences get() = contexte.getSharedPreferences("nestor", Context.MODE_PRIVATE)
    private val notes = Notes({ cerveau() }, { heure })

    private fun importeur(noter: suspend (String, Long) -> String = { titre, quand -> cerveau().noter(titre, quand) }) =
        ImportNestor(notes, noter, preferences, { heure }, { zone })

    private fun brouillon() = BrouillonImport(File(dossier.root, "import.brouillon"), Miroir)

    @Test
    fun `300 notes triées survivent au retour et à l'arrêt, puis partent avec la demande`() = runBlocking {
        val triees = List(300) { Proposee("personnes", "Note inventée $it sur Noé.", gardee = it % 10 != 0) }
        brouillon().ecrire(Relecture(listOf("une ligne"), triees))
        assertTrue("Note inventée" !in File(dossier.root, "import.brouillon").readText())

        // Le retour ne jette rien : il demande.
        val etat = EtatUi(heure, zone, ecran = Ecran.Import, import = VueImport(propositions = triees))
        val apres = retourImport(etat)
        assertTrue(apres.import.quitter && apres.ecran == Ecran.Import)
        assertEquals(triees, apres.import.propositions)

        // L'appli tuée : le brouillon se relit tel quel.
        val relu = brouillon().lire()!!
        assertEquals(triees, relu.propositions)

        val bilan = importeur().garder(relu.propositions)
        assertEquals(270, bilan.entrees)
        assertTrue(bilan.restent.isEmpty())
        brouillon().effacer()
        assertNull(brouillon().lire())

        cerveau().fermer()
        ouvert = null
        assertEquals(270, notes.toutes().size)
        assertEquals("270 notes de Nestor sont entrées.", importeur().bilan)
        val ia = ConnecteurIntelligence(
            contexte, { cerveau() }, { emptyList<RendezVous>() }, { emptySet() }, Miroir,
            horloge = { heure }, fuseau = { zone }, notes = notes,
        )
        ia.accepter()
        assertTrue("Note inventée 299 sur Noé." in ia.preparer("qui est Noé ?").requete.carnet)
    }

    @Test
    fun `daté d'aujourd'hui après 9 h, un rappel le soir ; une note qui échoue reste`() = runBlocking {
        val quand = mutableListOf<Long>()
        val bilan = importeur { titre, moment ->
            if (titre == "Raté.") error("disque") else "id".also { quand += moment }
        }.garder(
            listOf(
                Proposee("projets", "Raté.", "2027-01-15"),
                Proposee("projets", "Appeler Camille.", "2027-01-15"),
                Proposee("personnes", "Noé a un chat."),
            ),
        )
        assertEquals(listOf(LocalDateTime.parse("2027-01-15T19:00").atZone(zone).toInstant().toEpochMilli()), quand)
        assertEquals(listOf("Raté."), bilan.restent.map { it.texte })
        assertEquals(1, bilan.entrees)
        assertEquals(1, bilan.rappels)
    }
}
