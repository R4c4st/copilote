package fr.rc4st.assistant

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.observation.ConnecteurObservation
import fr.rc4st.assistant.observation.SmsBrut
import fr.rc4st.assistant.observation.Telephone
import fr.rc4st.assistant.observation.TelephoneAndroid
import fr.rc4st.assistant.observation.clePersonne
import fr.rc4st.assistant.observation.lireNotification
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val WA = "com.whatsapp"
private val ZOE = clePersonne("Zoé Exemple")

private class FauxTelephone : Telephone {
    val messages = ArrayList<SmsBrut>()

    override fun sms(curseur: Long, depuis: Long): Pair<List<SmsBrut>, Long> {
        val lus = messages.filter { it.id > curseur && it.at >= depuis }
        return lus to maxOf(curseur, lus.maxOfOrNull { it.id } ?: 0)
    }

    override fun contact(nom: String) = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ObservationTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val contexte: Context = ApplicationProvider.getApplicationContext()
    private var heure = LocalDateTime.of(2027, 1, 5, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val telephone = FauxTelephone()
    private val fichier by lazy { File(dossier.root, "journal") }
    private var cerveau: CerveauReel? = null

    private fun cerveau() = cerveau ?: CerveauReel(fichier, { ByteArray(32) { 7 } }, horloge = { heure }).also { cerveau = it }

    private fun connecteur() = ConnecteurObservation(contexte, ::cerveau, telephone) { heure }

    /** Comme après un redémarrage du téléphone. */
    private fun redemarrer() = runBlocking {
        cerveau?.fermer()
        cerveau = null
        connecteur()
    }

    @Before
    fun permissions() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).grantPermissions(
            android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS,
        )
    }

    @Test
    fun `le résumé dit ce qui est branché, et un proche qui écrit est proposé`() = runBlocking {
        val c = connecteur()
        assertEquals("Rien n'est branché", c.reglage(avecApplis = false).resume)
        c.activerSms(true)
        assertEquals("SMS · rien reçu encore", c.reglage(avecApplis = false).resume)
        heure += 1_000
        telephone.messages += SmsBrut(1, "06 39 98 00 01", "tu viens samedi ?", false, heure, "Zoé Exemple")
        c.lireSms()
        assertTrue(c.reglage(avecApplis = false).resume.startsWith("SMS · dernier reçu à 12 h 00"))
        val nouveau = c.vue().nouveaux.single()
        c.repondreNouveau(nouveau.personne, true)
        assertEquals("tu viens samedi ?", c.vue().attentes.single().extrait)
        assertTrue(c.vue().nouveaux.isEmpty())
    }

    private fun prete(): ConnecteurObservation {
        val c = connecteur()
        c.activerNotifications(true)
        c.cocher(WA, true)
        runBlocking { c.importante(ZOE, true) }
        heure += 1_000
        return c
    }

    @Suppress("DEPRECATION")
    private fun sbn(n: Notification, paquet: String = WA, id: Int = 1) =
        StatusBarNotification(paquet, paquet, id, null, 10_000, 1, 0, n, Process.myUserHandle(), heure)

    private fun base() = Notification.Builder(contexte, "c").setSmallIcon(R.drawable.visage)

    private fun conversation(vararg messages: Pair<String?, String>, groupe: Boolean = false, titre: String = "Zoé Exemple"): Notification {
        val moi = Person.Builder().setName("Moi").build()
        val style = Notification.MessagingStyle(moi).setGroupConversation(groupe)
        if (groupe) style.conversationTitle = titre
        messages.forEachIndexed { i, (auteur, texte) ->
            style.addMessage(texte, heure + i, auteur?.let { Person.Builder().setName(it).build() })
        }
        return base().setContentTitle(titre).setStyle(style)
            .setContentIntent(PendingIntent.getActivity(contexte, 0, Intent(), PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    @Test
    fun `conversation lue, reponse propre reconnue, groupe marque`() {
        val lues = lireNotification(sbn(conversation("Zoé Exemple" to "tu viens ?", null to "oui")), "WhatsApp")
        assertEquals(listOf(false, true), lues.map { it.envoye })
        assertEquals(listOf("Zoé Exemple", "Zoé Exemple"), lues.map { it.qui })
        assertTrue(lireNotification(sbn(conversation("Max Essai" to "x", groupe = true, titre = "Voisins")), "WhatsApp").single().groupe)
    }

    @Test
    fun `persistante et resume ignores`() {
        val enCours = base().setContentTitle("a").setContentText("b").setOngoing(true).build()
        val resume = base().setContentTitle("a").setContentText("b").setGroup("g").setGroupSummary(true).build()
        assertTrue(lireNotification(sbn(enCours), "x").isEmpty())
        assertTrue(lireNotification(sbn(resume), "x").isEmpty())
    }

    @Test
    fun `sources coupees par defaut et applis non cochees ignorees`() = runBlocking {
        val c = connecteur()
        assertFalse(c.reglage().notifications)
        assertFalse(c.reglage().sms)
        assertFalse(c.notifications(listOf(sbn(conversation("Zoé Exemple" to "a")))))
        telephone.messages += SmsBrut(1, "0639980001", "a", false, heure)
        assertFalse(c.lireSms())
        c.activerNotifications(true)
        assertFalse(c.notifications(listOf(sbn(conversation("Zoé Exemple" to "a")))))
        assertTrue(c.vue().personnes.isEmpty())
    }

    @Test
    fun `reconnexion et redemarrage sans doublon, reponse retire l'attente`() = runBlocking {
        var c = prete()
        val n = sbn(conversation("Zoé Exemple" to "tu viens ?"))
        assertTrue(c.notifications(listOf(n)))
        c = redemarrer()
        assertFalse(c.notifications(listOf(n)))
        assertEquals("tu viens ?", c.vue().attentes.single().extrait)
        heure += 60_000
        // Après une réponse, la notification garde le message reçu et ajoute le nôtre.
        c.notifications(listOf(sbn(conversation("Zoé Exemple" to "tu viens ?", null to "oui"))))
        assertTrue(c.vue().attentes.isEmpty())
    }

    @Test
    fun `une reponse seule ne cree personne a notre nom`() {
        val seule = lireNotification(sbn(conversation(null to "oui")), "WhatsApp")
        assertTrue(seule.none { it.qui == "Moi" })
    }

    @Test
    fun `rien d'avant l'activation`() = runBlocking {
        val ancienne = sbn(conversation("Zoé Exemple" to "vieux"))
        heure += 60_000
        val c = prete()
        assertFalse(c.notifications(listOf(ancienne)))
        telephone.messages += SmsBrut(1, "0639980001", "vieux sms", false, heure - 3_600_000, "Zoé Exemple")
        c.activerSms(true)
        assertFalse(c.lireSms())
    }

    @Test
    fun `sms et sa notification une seule fois, curseur garde`() = runBlocking {
        var c = prete()
        c.activerSms(true)
        heure += 1_000
        telephone.messages += SmsBrut(1, "0639980001", "à midi ?", false, heure, "Zoé Exemple")
        assertTrue(c.lireSms())
        val app = android.provider.Telephony.Sms.getDefaultSmsPackage(contexte) ?: "sms"
        c.cocher(app, true)
        c.notifications(listOf(sbn(base().setContentTitle("Zoé Exemple").setContentText("à midi ?").build(), app)))
        c = redemarrer()
        assertFalse(c.lireSms())
        assertEquals(1, c.vue().attentes.size)
    }

    @Test
    fun `texte efface apres la duree, qui et quand restent`() = runBlocking {
        val c = prete()
        c.notifications(listOf(sbn(conversation("Zoé Exemple" to "sous le paillasson"))))
        heure += 8 * 86_400_000L
        c.entretenir()
        assertNull(redemarrer().vue().attentes.single().extrait)
    }

    @Test
    fun `un colis donne un rappel, plus rien une fois retire`() = runBlocking {
        val c = connecteur()
        c.activerSms(true)
        heure += 1_000
        telephone.messages += SmsBrut(
            1, "38000", "Mondial Relay : colis disponible au point relais. Code de retrait : 482913. À retirer avant le 12/01.",
            false, heure,
        )
        assertTrue(c.lireSms())
        val rappel = c.rappels(heure).single()
        assertTrue(rappel.id.startsWith("colis:"))
        assertFalse("482913" in rappel.titre)
        c.cloreColis(rappel.id)
        assertTrue(c.rappels(heure).isEmpty())
    }

    @Test
    fun `un telephone qui refuse la lecture ne casse rien`() = runBlocking {
        val refus = object : Telephone {
            override fun sms(curseur: Long, depuis: Long): Pair<List<SmsBrut>, Long> = throw SecurityException()
            override fun contact(nom: String) = false
        }
        val c = ConnecteurObservation(contexte, ::cerveau, refus) { heure }
        c.activerSms(true)
        assertFalse(c.entretenir())
        assertTrue(c.vue().personnes.isEmpty())
    }

    @Test
    fun `le texte expire s'efface aussi a l'arrivee d'une notification`() = runBlocking {
        prete().notifications(listOf(sbn(conversation("Zoé Exemple" to "sous le paillasson"))))
        heure += 8 * 86_400_000L
        val c = redemarrer()
        c.notifications(listOf(sbn(conversation("Max Essai" to "bonjour"))))
        assertNull(c.vue().attentes.single().extrait)
    }

    @Test
    fun `source muette ou acces perdu, dit une fois`() = runBlocking {
        val c = connecteur()
        c.activerSms(true)
        assertNull(c.alerte(c.reglage().copy(accesNotifications = true)))
        heure += 8 * 86_400_000L
        assertTrue(c.alerte(c.reglage().copy(accesNotifications = true))!!.startsWith("Plus rien reçu des SMS"))
        c.alerteDite()
        assertNull(c.alerte(c.reglage().copy(accesNotifications = true)))
    }

    @Test
    fun `lecture des SMS du telephone, en cours d'envoi relu ensuite`() {
        val faux = Robolectric.setupContentProvider(FauxSms::class.java, "sms")
        faux.lignes += arrayOf(1L, "0639980001", "reçu", 1, heure)
        faux.lignes += arrayOf(2L, "0639980001", "part", 4, heure)
        faux.lignes += arrayOf(3L, "0639980001", "brouillon", 3, heure)
        val t = TelephoneAndroid(contexte)
        val (lus, curseur) = t.sms(0, 0)
        assertEquals(listOf("reçu"), lus.map { it.texte })
        assertEquals(1L, curseur)
        faux.lignes[1] = arrayOf(2L, "0639980001", "part", 2, heure)
        assertEquals(listOf(true), t.sms(curseur, 0).first.map { it.envoye })
    }

    /** Le pire cas : 5 000 messages gardés. */
    @Test
    fun `mesures avec 5 000 messages`() = runBlocking {
        var c = connecteur()
        c.activerSms(true)
        val noms = List(20) { "Personne $it" }
        noms.forEach { c.importante(clePersonne(it), true) }
        heure += 1_000
        repeat(5_000) {
            telephone.messages += SmsBrut(
                it + 1L, "06399800%02d".format(it % 20), "Message inventé numéro $it pour mesurer", false, heure + it,
                noms[it % 20],
            )
        }
        heure += 10_000
        fun ms(depuis: Long) = (System.nanoTime() - depuis) / 1_000_000
        var t = System.nanoTime()
        c.lireSms()
        println("MESURE import de 5000 SMS : ${ms(t)} ms, journal ${fichier.length() / 1024} Ko")
        val ouvertures = List(3) {
            c = redemarrer()
            t = System.nanoTime()
            cerveau().flux(heure)
            assertEquals(20, c.vue().attentes.size)
            ms(t)
        }
        println("MESURE ouverture (flux et messages), trois fois : $ouvertures ms")
        val ecrans = List(5) {
            t = System.nanoTime()
            cerveau().flux(heure)
            c.vue()
            ms(t)
        }
        println("MESURE écran à chaud : $ecrans ms")
        t = System.nanoTime()
        cerveau().noter("Chose témoin", null)
        println("MESURE noter : ${ms(t)} ms")
        heure += 9 * 86_400_000L
        t = System.nanoTime()
        c.entretenir()
        println("MESURE effacement des 5000 textes : ${ms(t)} ms, journal ${fichier.length() / 1024} Ko")
        c = redemarrer()
        t = System.nanoTime()
        cerveau().flux(heure)
        c.vue()
        println("MESURE ouverture après effacement : ${ms(t)} ms")
        assertTrue(ouvertures.min() < 3_000)
    }
}

/** La table des SMS, réduite à ce que l'appli lit. */
class FauxSms : ContentProvider() {
    val lignes = ArrayList<Array<Any>>()

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, ordre: String?): Cursor {
        val curseur = args!![0].toLong()
        val depuis = args[1].toLong()
        return MatrixCursor(arrayOf("_id", "address", "body", "type", "date")).apply {
            lignes.filter { it[0] as Long > curseur && it[4] as Long >= depuis }.forEach(::addRow)
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
