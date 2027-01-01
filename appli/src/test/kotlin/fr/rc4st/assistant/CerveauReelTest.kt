package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.branchement.natureDe
import fr.rc4st.assistant.cerveau.Coffre
import fr.rc4st.assistant.cerveau.FichierCorrompu
import fr.rc4st.assistant.cerveau.Journal
import fr.rc4st.assistant.cerveau.StockFichier
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.rappels.Afficheur
import fr.rc4st.assistant.rappels.Alarmes
import fr.rc4st.assistant.rappels.FENETRE_DES_MANQUES
import fr.rc4st.assistant.rappels.Inscription
import fr.rc4st.assistant.rappels.Planificateur
import fr.rc4st.assistant.rappels.Registre
import fr.rc4st.assistant.prise.Rappel
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CerveauReelTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private val cle = ByteArray(32) { 7 }
    private var heure = a(LocalDate.of(2027, 1, 15), 10)

    private fun a(jour: LocalDate, h: Int, m: Int = 0) =
        LocalDateTime.of(jour.year, jour.month, jour.dayOfMonth, h, m).atZone(zone).toInstant().toEpochMilli()

    private val fichier by lazy { File(dossier.root, "journal") }

    private fun ouvrir() = CerveauReel(fichier, { cle }, { zone }, { heure })

    private val heureUne = 3_600_000L

    @Test
    fun `les choses faites depuis une date, la plus ancienne d'abord`() = runBlocking {
        val c = ouvrir()
        val ancienne = c.noter("Ancienne", null)
        c.faire(ancienne)
        val depuis = heure + 1
        heure += heureUne
        val deux = c.noter("Deux", null)
        val une = c.noter("Une", null)
        c.noter("Ouverte", null)
        c.faire(une)
        heure += heureUne
        c.faire(deux)
        assertEquals(listOf(une, deux), c.faites(depuis).map { it.id })
        assertEquals(3, c.faites(0).size)
        c.fermer()
    }

    @Test
    fun `noter, faire, rouvrir et relire`() = runBlocking {
        var c = ouvrir()
        val id = c.noter("Appeler le garage", heure + heureUne)
        assertEquals(listOf("Appeler le garage"), c.flux(heure).avance.aujourdhui.map { it.titre })
        c.faire(id)
        assertTrue(c.flux(heure).avance.aujourdhui.single().faite)
        assertTrue(c.rappelsAVenir(heure).isEmpty())
        c.rouvrir(id)
        c.fermer()
        c = ouvrir()
        assertEquals(id, c.rappelsAVenir(heure).single().id)
        c.fermer()
    }

    @Test
    fun `chaque verbe de la prise`() = runBlocking {
        val c = ouvrir()
        val id = c.noter("Acheter du pain", null)
        assertEquals("Acheter du pain", c.flux(heure).avance.sansDate.single().titre)

        val demain = heure + 24 * heureUne
        c.planifier(id, demain)
        assertEquals(demain, c.flux(heure).plusTard.single().prevue)
        // Une correction de date n'est pas un report.
        assertTrue(c.pourquoi(id)!!.enonce.none { it.isDigit() })

        c.reporter(id, demain + heureUne, "temps")
        c.reporter(id, demain + 2 * heureUne, "n'importe quoi")
        val histoire = c.pourquoi(id)!!
        assertTrue(histoire.enonce.contains("2 fois"))
        assertTrue(histoire.preuves.any { it.libelle.contains("(le temps)") })
        assertTrue(histoire.preuves.none { it.libelle.contains("chose.") || it.libelle.contains("importe") })

        c.abandonner(id)
        assertTrue(c.flux(heure).plusTard.isEmpty())
        c.rouvrir(id)
        assertEquals(1, c.flux(heure).plusTard.size)

        c.oublier(id)
        assertNull(c.pourquoi(id))
        // Les actes sur une chose oubliée (notification restée là) ne font rien et ne lèvent rien.
        c.faire(id)
        c.reporter(id, demain, null)
        c.planifier(id, demain)
        c.rouvrir(id)
        c.abandonner(id)
        c.oublier(id)
        c.repondre("e999", "Oui")
        assertNull(c.juger("rien", Jugement.JUSTE))
        c.noterMontre("rien")
        c.reprendreSens("rythme")
        assertTrue(c.sensCoupes().isEmpty())
        c.fermer()
    }

    @Test
    fun `sept choses en avant, le reste reste accessible`() = runBlocking {
        val c = ouvrir()
        repeat(10) { c.noter("Chose $it", heure + heureUne + it) }
        val f = c.flux(heure)
        assertEquals(7, f.avance.aujourdhui.size)
        assertEquals(3, f.reste.size)
        c.fermer()
    }

    @Test
    fun `oublier retire le titre du journal`() = runBlocking {
        val c = ouvrir()
        val id = c.noter("Titre introuvable", null)
        c.noter("Autre", null)
        c.oublier(id)
        c.fermer()
        assertTrue(!String(fichier.readBytes(), Charsets.ISO_8859_1).contains("Titre introuvable"))
        val journal = Journal(StockFichier(fichier, cle), Coffre(cle))
        val textes = journal.lireTout().flatMap { it.contenu?.values.orEmpty() }
        journal.fermer()
        assertTrue("Autre" in textes)
        assertTrue("Titre introuvable" !in textes)
    }

    @Test
    fun `deux appels simultanés`() = runBlocking {
        val c = ouvrir()
        List(40) { i -> launch(Dispatchers.Default) { c.noter("Chose $i", heure + heureUne) } }.joinAll()
        c.fermer()
        val relu = ouvrir()
        assertEquals(40, relu.rappelsAVenir(heure).size)
        relu.fermer()
    }

    private class Faux : Alarmes, Registre, Afficheur {
        val posees = mutableSetOf<Long>()
        var inscriptions = emptyMap<String, Inscription>()
        val montres = mutableListOf<Rappel>()

        override fun poser(alarme: Long) {
            posees += alarme
        }

        override fun annuler(alarme: Long) {
            posees -= alarme
        }

        override fun lire() = inscriptions

        override fun ecrire(inscriptions: Map<String, Inscription>) {
            this.inscriptions = inscriptions
        }

        override fun montrer(rappels: List<Rappel>) {
            montres += rappels
        }
    }

    @Test
    fun `après un redémarrage les alarmes reviennent et le manqué est montré`() = runBlocking {
        val faux = Faux()
        val plan = Planificateur(faux, faux, faux)
        var c = ouvrir()
        c.noter("Bientôt", heure + heureUne)
        c.noter("Plus tard", heure + 5 * heureUne)
        plan.replanifier(heure, c.rappelsAVenir(heure - FENETRE_DES_MANQUES))
        c.fermer()

        faux.posees.clear()
        heure += 2 * heureUne
        c = ouvrir()
        plan.replanifier(heure, c.rappelsAVenir(heure - FENETRE_DES_MANQUES))
        assertEquals(listOf("Bientôt"), faux.montres.map { it.titre })
        assertEquals(setOf(heure + 3 * heureUne), faux.posees)
        plan.replanifier(heure, c.rappelsAVenir(heure - FENETRE_DES_MANQUES))
        assertEquals(1, faux.montres.size)
        c.fermer()
    }

    @Test
    fun `un journal abîmé lève une erreur et reste intact`() = runBlocking {
        val c = ouvrir()
        c.noter("Précieux", null)
        c.noter("Aussi", null)
        c.fermer()
        val octets = fichier.readBytes()
        octets[40] = (octets[40] + 1).toByte()
        fichier.writeBytes(octets)

        val abime = ouvrir()
        repeat(2) {
            val erreur = runCatching { abime.flux(heure) }.exceptionOrNull()
            assertTrue("$erreur", erreur is FichierCorrompu)
        }
        assertNotNull(runCatching { abime.noter("Nouveau", null) }.exceptionOrNull())
        assertArrayEquals(octets, fichier.readBytes())
    }

    @Test
    fun `quelques semaines d'usage font sortir un constat qui s'explique`() = runBlocking {
        val c = ouvrir()
        var jour = LocalDate.of(2027, 1, 4)
        repeat(42) {
            if (jour.dayOfWeek != DayOfWeek.SATURDAY && jour.dayOfWeek != DayOfWeek.SUNDAY) {
                heure = a(jour, 7)
                val matins = listOf(c.noter("Appeler Camille", a(jour, 9)), c.noter("Arroser", a(jour, 10)))
                val soirs = listOf(c.noter("Payer la cantine", a(jour, 19)), c.noter("Ranger", a(jour, 20)))
                heure = a(jour, 11)
                matins.forEach { id -> c.faire(id) }
                heure = a(jour, 21)
                soirs.forEach { id -> c.reporter(id, a(jour.plusDays(1), 19), "temps") }
            }
            jour = jour.plusDays(1)
        }
        heure = a(jour, 8)
        val constat = c.flux(heure).remarque
        assertNotNull(constat)
        val pourquoi = c.pourquoi(constat!!.cle)!!
        assertEquals(constat.enonce, pourquoi.enonce)
        assertTrue(pourquoi.preuves.size >= 16)
        assertTrue(pourquoi.preuves.any { it.tenue == true } && pourquoi.preuves.any { it.tenue == false })
        assertTrue(pourquoi.preuves.mapNotNull { it.groupe }.distinct().size == 2)

        c.noterMontre(constat.cle)
        assertEquals(constat.cle, c.flux(heure).remarque?.cle)
        val message = c.juger(constat.cle, Jugement.NE_REGARDE_PAS)
        assertTrue(message!!.startsWith("Je ne regarde plus"))
        val coupe = c.sensCoupes().single()
        assertTrue(c.flux(heure).remarque?.cle?.startsWith(coupe.id) != true)
        c.reprendreSens(coupe.id)
        assertTrue(c.sensCoupes().isEmpty())

        val autre = c.flux(heure).remarque!!
        c.juger(autre.cle, Jugement.FAUX)
        assertTrue(c.flux(heure).remarque?.cle != autre.cle)
        c.flux(heure).remarque?.let {
            c.juger(it.cle, Jugement.JUSTE)
            assertTrue(c.flux(heure).remarque?.cle != it.cle)
        }
        c.fermer()
    }

    @Test
    fun `la nature vient du premier verbe`() {
        assertEquals("appel", natureDe("Rappeler la banque"))
        assertEquals("achat", natureDe("acheter du pain"))
        assertEquals("message", natureDe("Répondre à Camille"))
        assertEquals("paiement", natureDe("Payer la cantine"))
        assertEquals("inconnue", natureDe("Dîner en famille"))
        assertEquals("inconnue", natureDe(""))
    }

    /** Mesure, sur la machine de test, l'ouverture d'un journal de deux ans. */
    @Test
    fun `ouverture d'un gros journal`() = runBlocking {
        var c = ouvrir()
        repeat(2_000) { i ->
            heure += 8 * heureUne
            val id = c.noter("Chose numéro $i", heure + heureUne)
            heure += 2 * heureUne
            c.faire(id)
        }
        c.fermer()
        var debut = System.nanoTime()
        c = ouvrir()
        c.rappelsAVenir(heure)
        val ouverture = (System.nanoTime() - debut) / 1_000_000
        debut = System.nanoTime()
        c.flux(heure)
        val flux = (System.nanoTime() - debut) / 1_000_000
        println("MESURE gros journal : ${fichier.length() / 1024} Ko, ouverture $ouverture ms, flux $flux ms")
        c.fermer()
    }
}
