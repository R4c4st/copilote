package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.modeles.Appel
import fr.rc4st.assistant.modeles.Demande
import fr.rc4st.assistant.modeles.Echec
import fr.rc4st.assistant.modeles.Etat
import fr.rc4st.assistant.modeles.Issue
import fr.rc4st.assistant.modeles.Motif
import fr.rc4st.assistant.modeles.Proposition
import fr.rc4st.assistant.organisation.Canal
import fr.rc4st.assistant.organisation.CerveauOrganise
import fr.rc4st.assistant.organisation.Coffret
import fr.rc4st.assistant.organisation.Question
import fr.rc4st.assistant.organisation.ConnecteurOrganisation
import fr.rc4st.assistant.organisation.Message
import fr.rc4st.assistant.organisation.OUTIL_ORGANISATION
import fr.rc4st.assistant.organisation.PorteIa
import fr.rc4st.assistant.organisation.SansOrganiseur
import fr.rc4st.assistant.organisation.anciennes
import fr.rc4st.assistant.organisation.consulter
import fr.rc4st.assistant.organisation.copieDuJournal
import fr.rc4st.assistant.organisation.copierDansLeJournal
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganiseurTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val at = LocalDateTime.parse("2027-03-10T14:00").atZone(zone).toInstant().toEpochMilli()
    private var maintenant = at
    private val dossier = File.createTempFile("org", "").apply { delete(); mkdirs() }
    private val cle = ByteArray(32) { 7 }
    private val reel = CerveauReel(File(dossier, "journal"), { cle }, { zone }, { maintenant })
    private val organisation = ConnecteurOrganisation(
        Coffret(File(dossier, "organisation.bin"), { cle }),
        secours = { reel.avecCoeur(::copieDuJournal) },
        anciennes = { reel.avecCoeur { anciennes(it, maintenant, zone, emptySet()) } to emptyList() },
        horloge = { maintenant }, fuseau = { zone },
    )
    private val alma = CerveauOrganise(reel, organisation, { maintenant }, { zone })

    @After
    fun ranger() {
        runBlocking { reel.fermer() }
        dossier.deleteRecursively()
    }

    private fun ouvertes() = runBlocking {
        val f = alma.flux(maintenant)
        (f.avance.aujourdhui + f.avance.enRetard + f.avance.sansDate + f.plusTard).filter { !it.faite }.map { it.titre }
    }

    @Test
    fun `les choses déjà notées passent une fois, puis Alma écrit dans le connecteur`() = runBlocking {
        val avant = reel.noter("Appeler le garage", at + 3_600_000)
        assertEquals(listOf("Appeler le garage"), ouvertes())
        val neuve = alma.noter("Acheter du pain", null)
        assertEquals(2, ouvertes().size)
        alma.faire(avant)
        assertEquals(listOf("Acheter du pain"), ouvertes())
        assertEquals(listOf("Appeler le garage"), alma.faites(at - 1).map { it.titre })
        alma.rouvrir(avant)
        alma.abandonner(neuve)
        assertEquals(listOf("Appeler le garage"), ouvertes())
        assertTrue(alma.faites(at - 1).isEmpty())
        // L'original est toujours dans le journal, et « oublier » l'en efface aussi.
        assertEquals(1, reel.compter().first)
        alma.oublier(avant)
        assertEquals(0, reel.compter().second)
    }

    @Test
    fun `la copie du journal rend les tâches après une restauration`() = runBlocking {
        alma.noter("Acheter du pain", null)
        reel.avecCoeur { copierDansLeJournal(it, runBlocking { "x" }, at) }
        val copie = organisation.instantane()
        reel.avecCoeur { copierDansLeJournal(it, copie, at) }
        organisation.oublier()
        assertEquals(listOf("Acheter du pain"), ouvertes())
    }

    @Test
    fun `débranché, elle n'a plus d'organiseur et rien ne se perd`() = runBlocking {
        alma.noter("Acheter du pain", null)
        organisation.reglages { it.copy(branche = false) }
        assertTrue(ouvertes().isEmpty())
        assertTrue(runCatching { alma.noter("Autre", null) }.exceptionOrNull() is SansOrganiseur)
        organisation.reglages { it.copy(branche = true) }
        assertEquals(listOf("Acheter du pain"), ouvertes())
    }

    private val envois = mutableListOf<Demande>()

    private fun porte(reponse: (Demande) -> fr.rc4st.assistant.modeles.Resultat) = PorteIa { d, _, _, _ ->
        envois += d
        reponse(d)
    }

    private fun sms(qui: String, texte: String, numero: String) = Message(Canal.SMS, qui, texte, maintenant, numero, "Messages")

    private val avis = porte { d ->
        val id = Regex("\"id\":\"([^\"]+)\"").find(d.texte)!!.groupValues[1]
        Proposition(
            """{"c":[{"id":"$id","attend":true,"repondu":false,"confiance":0.9,"raison":"question","faire":[{"titre":"Dîner avec Zoé","date":"2027-03-12","heure":"20:00","lieu":"","sur":0.95}],"espace":"perso","info":"","piege":false}]}""",
            "rapide", Etat.COMPLETE,
        )
    }

    @Test
    fun `seuls les cochés partent, nettoyés, une seule fois`() = runBlocking {
        organisation.reglages { it.copy(accepte = true, lecture = true) }
        organisation.recevoir(listOf(sms("Zoé Perrin", "salut", "0611223344"), sms("Marc Petit", "secret de Marc", "0699887766")))
        assertFalse(organisation.lireParClaude(avis, 0, forcer = true))
        assertTrue(envois.isEmpty())
        organisation.cocher("p:zoe perrin", true)
        maintenant += 60_000
        organisation.recevoir(listOf(sms("Zoé Perrin", "dîner vendredi à 20h ? digicode 4521", "0611223344"), sms("Marc Petit", "autre", "0699887766")))
        assertTrue(organisation.lireParClaude(avis, 0, forcer = true))
        val parti = envois.single().texte
        assertTrue("[code]" in parti)
        assertFalse("4521" in parti || "Marc" in parti)
        assertTrue("Dîner avec Zoé" in ouvertes())
        assertFalse(organisation.lireParClaude(avis, 0, forcer = true))
        assertEquals(1, envois.size)
    }

    @Test
    fun `sans réseau le message attend, au plafond rien ne part`() = runBlocking {
        organisation.reglages { it.copy(accepte = true, lecture = true) }
        organisation.recevoir(listOf(sms("Zoé Perrin", "salut", "0611223344")))
        organisation.cocher("p:zoe perrin", true)
        maintenant += 60_000
        organisation.recevoir(listOf(sms("Zoé Perrin", "tu viens ?", "0611223344")))
        organisation.lireParClaude(porte { Echec(Motif.INDISPONIBLE, Issue.INJOIGNABLE) }, 0, forcer = true)
        organisation.lireParClaude(avis, 20_000_000, forcer = true)
        assertEquals(1, envois.size)
        assertTrue(organisation.vueLecture(20_000_000).plafondAtteint)
        assertTrue(organisation.lireParClaude(avis, 0, forcer = true))
        organisation.reglages { it.copy(lecture = false) }
        assertTrue(organisation.dossier().attente.isEmpty())
    }

    @Test
    fun `ce qu'Alma consulte ne porte jamais un code de colis`() = runBlocking {
        organisation.recevoir(listOf(sms("MondialR", "Colis disponible au relais TABAC DES TILLEULS. Code retrait 482913", "36000")))
        val r = consulter(organisation, Appel("1", OUTIL_ORGANISATION, mapOf("sujet" to "colis")))
        assertTrue(r.texte, "TILLEULS" in r.texte)
        assertFalse(r.texte, "482913" in r.texte)
        val n = consulter(organisation, Appel("2", OUTIL_ORGANISATION, mapOf("sujet" to "nouveautes")))
        assertFalse(n.texte, "482913" in n.texte)
    }

    @Test
    fun `demander à quelqu'un de faire confie la tâche`() = runBlocking {
        val id = alma.noter("Demande à Camille de commander les badges", null)
        val mairie = alma.noter("Demander à la mairie de répondre", null)
        val taches = organisation.dossier().etat.taches
        assertEquals("Commander les badges", taches.getValue(id).titre)
        assertEquals("Camille", taches.getValue(id).pour)
        assertEquals(null, taches.getValue(mairie).pour)
        assertEquals(
            listOf("Commander les badges"),
            organisation.lire(Question.Confiees()).liste.map { it.titre },
        )
    }
}
