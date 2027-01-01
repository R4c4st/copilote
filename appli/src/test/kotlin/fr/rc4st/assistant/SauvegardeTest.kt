package fr.rc4st.assistant

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Coffre
import fr.rc4st.assistant.cerveau.Journal
import fr.rc4st.assistant.cerveau.StockFichier
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.rappels.Notifications
import fr.rc4st.assistant.rappels.ServiceRappels
import fr.rc4st.assistant.sauvegarde.Document
import fr.rc4st.assistant.sauvegarde.ITERATIONS
import fr.rc4st.assistant.sauvegarde.Paquet
import fr.rc4st.assistant.sauvegarde.Remplacement
import fr.rc4st.assistant.sauvegarde.Resultat
import fr.rc4st.assistant.sauvegarde.SauvegardeRefusee
import fr.rc4st.assistant.sauvegarde.Sauvegardes
import fr.rc4st.assistant.sauvegarde.phraseAssezLongue
import fr.rc4st.assistant.sauvegarde.planifierSauvegarde
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.text.Normalizer
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val PHRASE = "une phrase assez longue"
private const val RAPIDE = 1_000
private const val JOUR = 86_400_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SauvegardeTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val contexte: Context get() = RuntimeEnvironment.getApplication()
    private var heure = 1_800_000_000_000L
    private val ouverts = mutableListOf<CerveauReel>()
    private var numero = 0

    private class Trousseau(private val k: Byte) : Emballeur {
        private fun melanger(o: ByteArray) = ByteArray(o.size) { (o[it].toInt() xor k.toInt()).toByte() }

        override fun emballer(clair: ByteArray) = byteArrayOf(k) + melanger(clair)

        override fun deballer(emballe: ByteArray): ByteArray {
            check(emballe[0] == k) { "autre téléphone" }
            return melanger(emballe.copyOfRange(1, emballe.size))
        }
    }

    private class Faux : Document {
        var contenu: ByteArray? = null
        private var ancien = ByteArray(0)
        var ecritures = 0
        var panne: Exception? = null
        var disquePlein = false
        var lecturesPerimees = 0
        var pendantEcriture: () -> Unit = {}

        override fun ecrire(octets: ByteArray) {
            panne?.let { throw it }
            ecritures++
            pendantEcriture()
            ancien = contenu ?: ByteArray(0)
            if (disquePlein) {
                contenu = octets.copyOf(octets.size / 2)
                throw IOException("ENOSPC")
            }
            contenu = octets.copyOf()
        }

        override fun lire(): ByteArray {
            panne?.let { throw it }
            if (lecturesPerimees > 0) {
                lecturesPerimees--
                return ancien
            }
            return contenu ?: throw FileNotFoundException()
        }
    }

    private inner class Telephone(
        val dir: File = dossier.newFolder("tel${numero++}"),
        val trousseau: Trousseau = Trousseau(numero.toByte()),
        etape: (String) -> Unit = {},
    ) {
        val journal = File(dir, "journal")
        val doc = Faux()
        val memoire = contexte.getSharedPreferences("s-${dir.path.hashCode()}", Context.MODE_PRIVATE)
        val cerveau = CerveauReel(
            journal,
            {
                Remplacement(dir).reprendre()
                CleLocale(dir, trousseau).obtenir(donneesPresentes = journal.length() > 0)
            },
            { ZoneId.of("Europe/Paris") },
            { heure },
        ).also { ouverts += it }
        val sauvegardes = Sauvegardes(
            dir, memoire, cerveau, trousseau, { doc }, { heure }, {}, RAPIDE, Remplacement(dir, etape),
        )

        suspend fun configurer() {
            sauvegardes.choisirPhrase(PHRASE)
            sauvegardes.adopter("document")
        }

        suspend fun sauver(forcer: Boolean = false) = sauvegardes.sauvegarder(forcer)

        suspend fun titres(): List<String> {
            val f = cerveau.flux(heure)
            return (f.avance.aujourdhui + f.avance.enRetard + f.avance.sansDate + f.reste + f.plusTard)
                .map { it.titre }.sorted()
        }

        suspend fun restaurer(octets: ByteArray) {
            sauvegardes.ouvrirSauvegarde(octets, PHRASE)
            sauvegardes.restaurer()
        }

        /** Comme après un arrêt du processus. */
        suspend fun redemarrer(): Telephone {
            cerveau.fermer()
            return Telephone(dir, trousseau)
        }
    }

    @After
    fun fermer() = runBlocking { ouverts.forEach { it.fermer() } }

    private suspend fun sauvegardeDe(vararg titres: String): ByteArray {
        val t = Telephone()
        titres.forEach { t.cerveau.noter(it, null) }
        t.configurer()
        assertEquals(Resultat.REUSSIE, t.sauver())
        return t.doc.contenu!!
    }

    private fun refus(travail: () -> Unit): SauvegardeRefusee? =
        try {
            travail()
            null
        } catch (e: SauvegardeRefusee) {
            e
        }

    private fun petitPaquet(): ByteArray {
        val cle = ByteArray(32) { 3 }
        val entete = Paquet.emballer(PHRASE, cle, RAPIDE)
        return Paquet.composer(entete, cle, 42L, ByteArray(60) { it.toByte() })
    }

    private fun ouvrir(octets: ByteArray, phrase: String = PHRASE) = Paquet.ouvrir(octets, phrase, RAPIDE)

    // Format

    @Test
    fun `chaque octet altéré est refusé`() {
        val bon = petitPaquet()
        assertEquals(42L, ouvrir(bon).date)
        for (i in bon.indices) for (bit in intArrayOf(0x01, 0x80)) {
            val abime = bon.copyOf().also { it[i] = (it[i].toInt() xor bit).toByte() }
            assertNotNull("octet $i accepté", refus { ouvrir(abime) })
        }
        println("MESURE octets altérés refusés : ${bon.size} positions")
    }

    @Test
    fun `toute troncature est refusée comme incomplète, un ajout comme abîmé`() {
        val bon = petitPaquet()
        for (n in bon.indices) {
            assertTrue("longueur $n", refus { ouvrir(bon.copyOf(n)) } is SauvegardeRefusee.Incomplete)
        }
        assertTrue(refus { ouvrir(bon + 0) } is SauvegardeRefusee.Abimee)
    }

    @Test
    fun `des messages distincts`() {
        val bon = petitPaquet()
        val refus = listOf(
            refus { ouvrir(bon, "une autre phrase longue") },
            refus { ouvrir(bon.copyOf(bon.size - 1)) },
            refus { ouvrir("Liste de courses : du pain".toByteArray()) },
            refus { ouvrir(bon.copyOf().also { it[4] = 9 }) },
        )
        assertTrue(refus[0] is SauvegardeRefusee.PhraseFausse)
        assertTrue(refus[1] is SauvegardeRefusee.Incomplete)
        assertTrue(refus[2] is SauvegardeRefusee.AutreFichier)
        assertTrue(refus[3] is SauvegardeRefusee.VersionInconnue)
        assertEquals(4, refus.map { it!!.message }.toSet().size)
    }

    @Test
    fun `les itérations hors bornes sont refusées avant tout calcul`() {
        // En dessous du minimum de l'application.
        assertTrue(refus { Paquet.ouvrir(petitPaquet(), PHRASE) } is SauvegardeRefusee.Abimee)
        val enorme = petitPaquet().also { it[21] = 0x7f }
        assertTrue(refus { Paquet.examiner(enorme, RAPIDE) } is SauvegardeRefusee.Abimee)
    }

    @Test
    fun `accents composés ou décomposés, même phrase`() {
        val composee = "été à la forêt, déjà"
        val decomposee = Normalizer.normalize(composee, Normalizer.Form.NFD)
        assertFalse(composee == decomposee)
        val cle = ByteArray(32) { 5 }
        val paquet = Paquet.composer(Paquet.emballer(decomposee, cle, RAPIDE), cle, 1L, ByteArray(30))
        assertArrayEquals(cle, ouvrir(paquet, composee).cle)
        assertTrue(phraseAssezLongue("ééééééééééée"))
        assertFalse(phraseAssezLongue(Normalizer.normalize("éééééé", Normalizer.Form.NFD)))
    }

    @Test
    fun `600 000 itérations, durée mesurée`() {
        val cle = ByteArray(32) { 9 }
        val debut = System.nanoTime()
        val entete = Paquet.emballer(PHRASE, cle)
        val ms = (System.nanoTime() - debut) / 1_000_000
        println("MESURE PBKDF2 $ITERATIONS itérations : $ms ms (machine de construction, pas un téléphone)")
        assertArrayEquals(cle, Paquet.ouvrir(Paquet.composer(entete, cle, 1L, ByteArray(30)), PHRASE).cle)
    }

    // Aller-retour

    @Test
    fun `aller-retour complet sur un autre téléphone`() = runBlocking {
        val a = Telephone()
        val id = a.cerveau.noter("Appeler le garage", heure + 3_600_000)
        a.cerveau.noter("Acheter du pain", null)
        a.cerveau.noter("Poster la lettre", null).also { a.cerveau.faire(it) }
        a.cerveau.reporter(id, heure + 7_200_000, "temps")
        a.configurer()
        assertEquals(Resultat.REUSSIE, a.sauver())

        val b = Telephone()
        assertTrue(b.sauvegardes.info().vierge)
        val apercu = b.sauvegardes.ouvrirSauvegarde(a.doc.contenu!!, PHRASE)
        assertEquals(listOf(2, 3), listOf(apercu.ouvertes, apercu.total))
        assertEquals(heure, apercu.date)
        assertFalse(apercu.donneesPresentes)
        b.sauvegardes.restaurer()
        assertEquals(a.titres(), b.titres())
        assertArrayEquals(a.journal.readBytes(), b.journal.readBytes())
        assertFalse(File(a.dir, "cle.bin").readBytes().contentEquals(File(b.dir, "cle.bin").readBytes()))
        assertEquals(a.cerveau.pourquoi(id), b.cerveau.pourquoi(id))
        var rappels = 0
        assertTrue(b.sauvegardes.apresRestauration { rappels++ })
        assertFalse(b.sauvegardes.apresRestauration { rappels++ })
        assertEquals(1, rappels)
        assertTrue(b.sauvegardes.info().aReconfigurer)
        assertFalse(b.sauvegardes.info().retourPossible)
    }

    @Test
    fun `la phrase n'est conservée nulle part, le fichier ne montre rien`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("Rendre les clés", null)
        t.configurer()
        t.sauver()
        assertTrue(t.memoire.all.values.none { PHRASE in it.toString() })
        val clair = String(t.doc.contenu!!, Charsets.ISO_8859_1)
        assertFalse("Rendre" in clair)
        assertTrue(t.dir.walk().filter { it.isFile }.none { PHRASE in it.readText(Charsets.ISO_8859_1) })
    }

    @Test
    fun `changer de phrase réécrit le fichier`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("Une chose", null)
        t.configurer()
        t.sauver()
        t.sauvegardes.choisirPhrase("la nouvelle phrase secrète")
        assertEquals(Resultat.REUSSIE, t.sauver())
        assertTrue(refus { ouvrir(t.doc.contenu!!) } is SauvegardeRefusee.PhraseFausse)
        assertNotNull(ouvrir(t.doc.contenu!!, "la nouvelle phrase secrète"))
        Unit
    }

    @Test
    fun `une chose oubliée est absente de la sauvegarde suivante`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("À garder", null)
        val id = t.cerveau.noter("SECRET", null)
        t.configurer()
        t.sauver()
        t.cerveau.oublier(id)
        t.sauver()
        val contenu = ouvrir(t.doc.contenu!!)
        val copie = dossier.newFile("copie").apply { writeBytes(contenu.journal) }
        val journal = Journal(StockFichier(copie, contenu.cle), Coffre(contenu.cle))
        val valeurs = journal.lireTout().flatMap { it.contenu?.values.orEmpty() }
        journal.fermer()
        assertTrue("À garder" in valeurs)
        assertFalse("SECRET" in valeurs)
    }

    @Test
    fun `journal modifié pendant la copie`() = runBlocking {
        val t = Telephone()
        t.configurer()
        val ecrivain = launch(Dispatchers.Default) { repeat(80) { t.cerveau.noter("chose $it", null) } }
        val totaux = (1..8).map {
            assertEquals(Resultat.REUSSIE, t.sauver(forcer = true))
            val b = Telephone()
            b.sauvegardes.ouvrirSauvegarde(t.doc.contenu!!, PHRASE).total
        }
        ecrivain.join()
        assertEquals(totaux.sorted(), totaux)
        // Même une écriture demandée pendant celle du document reste en dehors de la copie.
        t.doc.pendantEcriture = { runBlocking { t.cerveau.noter("en retard", null) } }
        assertEquals(Resultat.REUSSIE, t.sauver(forcer = true))
        assertEquals(80, Telephone().sauvegardes.ouvrirSauvegarde(t.doc.contenu!!, PHRASE).total)
    }

    // Fournisseur de document

    @Test
    fun `échec, disque plein, document disparu, accès retiré`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("Une chose", null)
        t.configurer()
        t.doc.panne = IOException("réseau")
        assertEquals(Resultat.ECHEC, t.sauver())
        assertTrue(t.sauvegardes.info().alerte)
        t.doc.panne = null
        t.doc.disquePlein = true
        assertEquals(Resultat.ECHEC, t.sauver())
        assertNull(t.sauvegardes.info().derniere)
        t.doc.disquePlein = false
        assertEquals(Resultat.REUSSIE, t.sauver())
        assertFalse(t.sauvegardes.info().alerte)
        t.doc.panne = FileNotFoundException()
        assertEquals(Resultat.DISPARUE, t.sauver(forcer = true))
        t.doc.panne = SecurityException()
        assertEquals(Resultat.DISPARUE, t.sauver(forcer = true))
        assertEquals(heure, t.sauvegardes.info().derniere)
    }

    @Test
    fun `cache périmé, non confirmée puis confirmée`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("Une chose", null)
        t.configurer()
        t.doc.lecturesPerimees = 3
        assertEquals(Resultat.NON_CONFIRMEE, t.sauver())
        assertNull(t.sauvegardes.info().derniere)
        assertTrue(t.sauvegardes.info().alerte)
        t.doc.lecturesPerimees = 2
        assertEquals(Resultat.REUSSIE, t.sauver())
    }

    @Test
    fun `rien n'est réécrit sans changement depuis moins de sept jours`() = runBlocking {
        val t = Telephone()
        t.cerveau.noter("Une chose", null)
        t.configurer()
        t.sauver()
        heure += 6 * JOUR
        assertEquals(Resultat.REUSSIE, t.sauver())
        assertEquals(1, t.doc.ecritures)
        assertEquals(heure, t.sauvegardes.info().derniere)
        heure += 2 * JOUR
        t.sauver()
        assertEquals(2, t.doc.ecritures)
        t.cerveau.noter("Une autre", null)
        t.sauver()
        assertEquals(3, t.doc.ecritures)
        // Le fichier abîmé ailleurs est réécrit, même sans changement.
        t.doc.contenu = ByteArray(3)
        t.sauver()
        assertEquals(4, t.doc.ecritures)
        heure += 4 * JOUR
        assertTrue(t.sauvegardes.info().alerte)
    }

    @Test
    fun `un journal abîmé n'écrase pas la sauvegarde`() = runBlocking {
        var t = Telephone()
        t.cerveau.noter("Une chose", null)
        t.configurer()
        t.sauver()
        val bonne = t.doc.contenu!!.copyOf()
        t.cerveau.fermer()
        t.journal.writeBytes(t.journal.readBytes().also { it[40] = (it[40] + 1).toByte() })
        val doc = t.doc
        t = Telephone(t.dir, t.trousseau)
        t.doc.contenu = doc.contenu
        assertEquals(Resultat.ECHEC, t.sauver(forcer = true))
        assertArrayEquals(bonne, t.doc.contenu)
        assertEquals(0, t.doc.ecritures)
    }

    @Test
    fun `invitation après la première chose notée, écartée pour de bon`() = runBlocking {
        val t = Telephone()
        t.titres()
        assertFalse(t.sauvegardes.info().invitation)
        t.cerveau.noter("Une chose", null)
        assertTrue(t.sauvegardes.info().invitation)
        t.sauvegardes.ecarterInvitation()
        assertFalse(t.sauvegardes.info().invitation)
        assertFalse(t.redemarrer().sauvegardes.info().invitation)
    }

    // Restauration

    @Test
    fun `phrase fausse ou fichier refusé, rien n'est modifié`() = runBlocking {
        val paquet = sauvegardeDe("La nouvelle")
        val t = Telephone()
        t.cerveau.noter("L'ancienne", null)
        val avant = t.journal.readBytes() to File(t.dir, "cle.bin").readBytes()
        for (essai in listOf(
            suspend { t.sauvegardes.ouvrirSauvegarde(paquet, "une mauvaise phrase") },
            suspend { t.sauvegardes.ouvrirSauvegarde(paquet.copyOf(100), PHRASE) },
        )) {
            assertTrue(runCatching { essai() }.exceptionOrNull() is SauvegardeRefusee)
        }
        assertArrayEquals(avant.first, t.journal.readBytes())
        assertArrayEquals(avant.second, File(t.dir, "cle.bin").readBytes())
        assertEquals(listOf("L'ancienne"), t.titres())
    }

    @Test
    fun `revenir en arrière, puis l'état d'avant disparaît après une réussite tardive`() = runBlocking {
        val paquet = sauvegardeDe("La nouvelle")
        var t = Telephone()
        t.cerveau.noter("L'ancienne", null)
        assertTrue(t.sauvegardes.ouvrirSauvegarde(paquet, PHRASE).donneesPresentes)
        t.sauvegardes.restaurer()
        t.sauvegardes.apresRestauration {}
        assertTrue(t.sauvegardes.info().retourPossible)
        t.sauvegardes.ouvrirAvant()
        t.sauvegardes.restaurer()
        t.sauvegardes.apresRestauration {}
        assertEquals(listOf("L'ancienne"), t.titres())
        assertFalse(t.sauvegardes.info().retourPossible)

        t.restaurer(paquet)
        t.sauvegardes.apresRestauration {}
        t = t.redemarrer()
        t.configurer()
        heure += JOUR - 1
        t.sauver()
        assertTrue(t.sauvegardes.info().retourPossible)
        heure += 1
        t.sauver()
        assertFalse(t.sauvegardes.info().retourPossible)
    }

    @Test
    fun `des données illisibles sont mises de côté`() = runBlocking {
        val paquet = sauvegardeDe("La nouvelle")
        for (casse in listOf("journal", "cle.bin")) {
            var t = Telephone()
            t.cerveau.noter("L'ancienne", null)
            t.cerveau.fermer()
            val fichier = File(t.dir, casse)
            fichier.writeBytes(fichier.readBytes().also { it[0] = (it[0] + 1).toByte() })
            val abime = fichier.readBytes()
            t = Telephone(t.dir, t.trousseau)
            assertTrue(t.sauvegardes.ouvrirSauvegarde(paquet, PHRASE).abimees)
            t.sauvegardes.restaurer()
            assertEquals(listOf("La nouvelle"), t.titres())
            assertArrayEquals(abime, File(t.dir, "abimes-1/$casse").readBytes())
            assertFalse(t.sauvegardes.info().retourPossible)
        }
    }

    private class Coupure : Error()

    /** Prépare, coupe à l'étape [n] (et éventuellement pendant la reprise), puis vérifie le couple. */
    private fun coupures(scenario: String) = runBlocking {
        val paquet = sauvegardeDe("La nouvelle")

        suspend fun essai(n: Int, pendantReprise: Int): List<String> {
            var compte = 0
            var armee = false
            val etapes = mutableListOf<String>()
            val t = Telephone(etape = {
                if (armee) {
                    etapes += it
                    if (++compte == n) throw Coupure()
                }
            })
            t.cerveau.noter("L'ancienne", null)
            when (scenario) {
                "retour" -> {
                    t.restaurer(paquet)
                    t.sauvegardes.apresRestauration {}
                    t.sauvegardes.ouvrirAvant()
                }
                "abîmés" -> {
                    t.cerveau.fermer()
                    File(t.dir, "cle.bin").writeBytes(byteArrayOf(0, 1, 2))
                    t.sauvegardes.ouvrirSauvegarde(paquet, PHRASE)
                }
                else -> t.sauvegardes.ouvrirSauvegarde(paquet, PHRASE)
            }
            armee = true
            val coupe = runCatching { t.sauvegardes.restaurer() }.exceptionOrNull() is Coupure
            assertEquals(n <= compte, coupe)
            t.cerveau.fermer()
            if (pendantReprise > 0) {
                var k = 0
                runCatching { Remplacement(t.dir) { if (++k == pendantReprise) throw Coupure() }.reprendre() }
            }
            val apres = Telephone(t.dir, t.trousseau)
            val ancien = if (scenario == "retour") "La nouvelle" else "L'ancienne"
            val nouveau = if (scenario == "retour") "L'ancienne" else "La nouvelle"
            val marque = "marqué" in etapes.take(if (coupe) n else etapes.size)
            if (!marque && scenario == "abîmés") {
                // L'ancien couple, tel quel : toujours illisible, et intact.
                assertTrue(runCatching { apres.titres() }.isFailure)
                assertArrayEquals(byteArrayOf(0, 1, 2), File(t.dir, "cle.bin").readBytes())
            } else {
                assertEquals("coupure $n puis $pendantReprise", listOf(if (marque) nouveau else ancien), apres.titres())
            }
            assertFalse(File(t.dir, "restauration").exists())
            if (marque && scenario == "restauration") assertTrue(apres.sauvegardes.info().retourPossible)
            if (marque && scenario == "retour") assertFalse(apres.sauvegardes.info().retourPossible)
            if (marque && scenario == "abîmés") assertTrue(File(t.dir, "abimes-1/journal").exists())
            if (marque) assertTrue(apres.sauvegardes.apresRestauration {})
            apres.cerveau.fermer()
            return etapes
        }

        val toutes = essai(Int.MAX_VALUE, 0)
        assertTrue(toutes.toString(), toutes.size >= 8 && "marqué" in toutes)
        for (n in 1..toutes.size) {
            essai(n, 0)
            for (j in 1..7) essai(n, j)
        }
        println("MESURE coupures $scenario : ${toutes.size} étapes, chacune recoupée pendant la reprise")
    }

    @Test
    fun `coupure à chaque étape d'une restauration`() = coupures("restauration")

    @Test
    fun `coupure à chaque étape, données illisibles`() = coupures("abîmés")

    @Test
    fun `coupure à chaque étape d'un retour en arrière`() = coupures("retour")

    @Test
    fun `après restauration, alarmes refaites et notifications retirées`() = runBlocking {
        heure = System.currentTimeMillis()
        val a = Telephone()
        a.cerveau.noter("Nouveau rappel", heure + JOUR)
        a.configurer()
        a.sauver()
        val b = Telephone()
        b.cerveau.noter("Ancien rappel", heure + 2 * JOUR)
        b.cerveau.noter("Autre ancien", heure + 3 * JOUR)
        val service = ServiceRappels(contexte) { b.cerveau }
        service.replanifier()
        val alarmes = shadowOf(contexte.getSystemService(AlarmManager::class.java))
        val notifications = shadowOf(contexte.getSystemService(NotificationManager::class.java))
        assertEquals(2, alarmes.scheduledAlarms.size)
        Notifications(contexte).montrer(listOf(Rappel("vieux", "Vieux", heure)))
        assertEquals(1, notifications.allNotifications.size)
        b.restaurer(a.doc.contenu!!)
        b.sauvegardes.apresRestauration {
            service.toutOublier()
            service.replanifier()
        }
        assertEquals(listOf(heure + JOUR), alarmes.scheduledAlarms.map { it.triggerAtMs })
        assertEquals(0, notifications.allNotifications.size)
    }

    @Test
    fun `la tâche quotidienne, persistée et sans réseau`() {
        val planificateur = contexte.getSystemService(JobScheduler::class.java)
        planifierSauvegarde(contexte, true)
        planifierSauvegarde(contexte, true)
        val tache = planificateur.allPendingJobs.single()
        assertTrue(tache.isPersisted)
        assertTrue(tache.isPeriodic)
        assertEquals(JOUR, tache.intervalMillis)
        assertEquals(JobInfo.NETWORK_TYPE_NONE, tache.networkType)
        assertEquals(JobInfo.BACKOFF_POLICY_EXPONENTIAL, tache.backoffPolicy)
        planifierSauvegarde(contexte, false)
        assertTrue(planificateur.allPendingJobs.isEmpty())
    }
}
