package fr.rc4st.assistant

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.executeurs.Appareil
import fr.rc4st.assistant.executeurs.Issue
import fr.rc4st.assistant.executeurs.Jeton
import fr.rc4st.assistant.executeurs.PanneMaison
import fr.rc4st.assistant.executeurs.ServiceMaison
import fr.rc4st.assistant.executeurs.Souci
import fr.rc4st.assistant.maison.Branchement
import fr.rc4st.assistant.maison.ConnecteurMaison
import fr.rc4st.assistant.prise.Comprise
import fr.rc4st.assistant.prise.comprendreMaison
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Une maison inventée, sans réseau. */
private class Maison(var jeton: String) : ServiceMaison {
    var panne: Souci? = null
    val appels = ArrayList<String>()
    var presente: Jeton? = null
    val etats = linkedMapOf("light.salon" to "off", "light.cuisine" to "on", "climate.atelier" to "heat")
    var consigne = 18.0

    private fun passer() {
        panne?.let { throw PanneMaison(it) }
    }

    override fun verifier() = passer()

    override fun etats(): List<Appareil> {
        passer()
        return etats.map { (id, etat) ->
            val thermostat = id.startsWith("climate.")
            Appareil(
                id, if (thermostat) "Atelier" else if (id == "light.salon") "Lampe du salon" else "Plafonnier", etat,
                consigne = consigne.takeIf { thermostat }, modes = if (thermostat) listOf("auto", "heat") else emptyList(),
            )
        }
    }

    override fun appeler(domaine: String, service: String, donnees: Map<String, Any>) {
        passer()
        appels += "$domaine.$service"
        val ids = donnees["entity_id"].let { if (it is List<*>) it.map { x -> x.toString() } else listOf(it.toString()) }
        for (id in ids) {
            when (service) {
                "turn_on" -> etats[id] = "on"
                "turn_off" -> etats[id] = "off"
                "set_temperature" -> consigne = donnees["temperature"] as Double
                "set_hvac_mode" -> etats[id] = donnees["hvac_mode"] as String
            }
        }
    }
}

/** Remplace le coffre du téléphone, absent ici. */
private object Masque : Emballeur {
    override fun emballer(clair: ByteArray) = ByteArray(clair.size) { (clair[it].toInt() xor 0x5a).toByte() }
    override fun deballer(emballe: ByteArray) = emballer(emballe)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MaisonTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private var heure = LocalDateTime.parse("2027-01-15T10:00").atZone(zone).toInstant().toEpochMilli()
    private val contexte: Application = RuntimeEnvironment.getApplication()
    private val secret = "jeton-secret-d-essai-qui-ne-doit-jamais-sortir-0123"
    private val maison = Maison(secret)
    private val adresse = "maison.exemple.test:8123"
    private lateinit var cerveau: CerveauReel

    private fun connecteur() = ConnecteurMaison(
        contexte, { cerveau }, Masque, { _, j -> maison.presente = j; maison }, { heure }, { zone }, {},
    )

    @Before
    fun preparer() {
        cerveau = CerveauReel(File(contexte.filesDir, "journal"), { ByteArray(32) { 7 } }, { zone }, { heure })
    }

    private suspend fun branchee(): ConnecteurMaison {
        val c = connecteur()
        assertEquals(Branchement.Fait(null), c.brancher(adresse, "", secret))
        return c
    }

    private suspend fun permise(): ConnecteurMaison {
        val c = branchee()
        c.permettre(maison.etats.keys, true, c.voir())
        return c
    }

    private suspend fun dire(c: ConnecteurMaison, phrase: String) = c.executer(
        (comprendreMaison(phrase, c.reglage().permis, heure, zone) as Comprise.Faire).geste, phrase,
    )

    private fun fichiers() = contexte.dataDir.walk().filter { it.isFile }.toList()

    @Test
    fun `rien n'est permis par défaut`() = runBlocking {
        val c = branchee()
        c.voir()
        assertTrue(c.reglage().permis.isEmpty())
        assertFalse(c.reglage().baisser)
        assertEquals(Issue.FAITE, dire(c, "je pars").issue)
        assertTrue(maison.appels.isEmpty())
    }

    @Test
    fun `le jeton n'est en clair dans aucun fichier, message ni journal`() = runBlocking {
        val c = permise()
        val messages = mutableListOf(dire(c, "allume la lampe du salon").toString(), c.reglage().toString(), c.voir().toString())
        maison.panne = Souci.JETON
        messages += dire(c, "éteins tout").toString()
        messages += c.voir().toString()
        messages += c.brancher(adresse, "", secret).toString()
        messages += maison.presente.toString()
        messages += cerveau.avecCoeur { it.extraire(fr.rc4st.assistant.cerveau.Sensibilite.entries.toSet(), heure).toString() }
        assertTrue(messages.none { secret in it })
        assertTrue(fichiers().any { "shared_prefs" in it.path })
        for (f in fichiers()) assertFalse(f.path, secret in f.readBytes().toString(Charsets.ISO_8859_1))
    }

    @Test
    fun `une action permise se fait, s'explique, et rien d'autre n'est touché`() = runBlocking {
        val c = permise()
        val r = dire(c, "allume la lampe du salon")
        assertEquals("Allumé : Lampe du salon.", r.message)
        val pourquoi = cerveau.pourquoi(r.evenement!!)!!
        assertEquals("Tu me l'as demandé : « allume la lampe du salon ».", pourquoi.preuves.single().libelle)
        assertNull(r.annulable)
    }

    @Test
    fun `maison injoignable, rien fait et rien gardé`() = runBlocking {
        val c = permise()
        maison.panne = Souci.INJOIGNABLE
        assertEquals("Maison injoignable. Rien n'a été fait.", dire(c, "allume la lampe du salon").message)
        maison.panne = null
        c.voir()
        assertTrue(maison.appels.isEmpty())
    }

    @Test
    fun `une durée tenue par l'application revient par une alarme`() = runBlocking {
        val c = permise()
        val r = dire(c, "mets 21 pendant 2 heures")
        assertEquals("Consigne à 21 °C : Atelier. Je remettrai en automatique à 12 h.", r.message)
        assertNotNull(r.annulable)
        val alarmes = shadowOf(contexte.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        assertEquals(heure + 7_200_000, alarmes.scheduledAlarms.single().triggerAtTime)
        // Avant l'heure, rien.
        assertNull(connecteur().finirDurees())
        assertEquals("heat", maison.etats["climate.atelier"])
        heure += 7_200_000
        assertNull(connecteur().finirDurees())
        assertEquals("auto", maison.etats["climate.atelier"])
        // Une seule fois.
        val avant = maison.appels.size
        assertNull(connecteur().finirDurees())
        assertEquals(avant, maison.appels.size)
    }

    @Test
    fun `à la fin d'une durée, maison injoignable, c'est dit et pas rejoué`() = runBlocking {
        val c = permise()
        dire(c, "mets 21 pendant 2 heures")
        heure += 7_200_000
        maison.panne = Souci.INJOIGNABLE
        assertNotNull(c.finirDurees())
        maison.panne = null
        val avant = maison.appels.size
        assertNull(c.finirDurees())
        assertEquals(avant, maison.appels.size)
    }

    @Test
    fun `annuler le chauffage retire aussi le retour prévu`() = runBlocking {
        val c = permise()
        val r = dire(c, "mets 21 pendant 2 heures")
        assertEquals(Issue.FAITE, c.annuler(r.annulable!!).issue)
        assertEquals(18.0, maison.consigne, 0.0)
        val alarmes = shadowOf(contexte.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        assertTrue(alarmes.scheduledAlarms.isEmpty())
    }

    @Test
    fun `adresse en clair refusée, autre chose qu'une maison refusée`() = runBlocking {
        val c = connecteur()
        assertTrue(c.brancher("http://maison.exemple.test", "", secret) is Branchement.Refuse)
        maison.panne = Souci.PAS_HA
        assertEquals(Branchement.Refuse("À la maison : ${Souci.PAS_HA.message}"), c.brancher(adresse, "", secret))
        assertFalse(c.reglage().branchee)
    }

    @Test
    fun `oublier la maison efface tout`() = runBlocking {
        val c = permise()
        c.oublier()
        assertFalse(c.reglage().branchee)
        assertTrue(c.reglage().permis.isEmpty())
        assertEquals("", c.reglage().locale)
        assertTrue(contexte.getSharedPreferences("maison", Context.MODE_PRIVATE).all.isEmpty())
    }
}
