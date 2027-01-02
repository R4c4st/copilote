package fr.rc4st.assistant

import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.agenda.cheminsRendezVous
import fr.rc4st.assistant.agenda.OUTLOOK
import fr.rc4st.assistant.agenda.AGENDA_SAMSUNG
import fr.rc4st.assistant.agenda.AGENDA_GOOGLE
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.AlarmClock
import fr.rc4st.assistant.agenda.ConnecteurAgenda
import fr.rc4st.assistant.agenda.NULLE_PART
import fr.rc4st.assistant.agenda.PERMISSIONS_AGENDA
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.horloge.ConnecteurHorloge
import fr.rc4st.assistant.horloge.Demande
import fr.rc4st.assistant.prise.commandeHorloge
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgendaAndroidTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private fun a(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    private var heure = a("2027-01-15T10:00")
    private val visite = a("2027-01-16T14:00")
    private val apres = a("2027-01-18T09:00")

    private val contexte: Application = RuntimeEnvironment.getApplication()
    private lateinit var faux: FauxCalendrier
    private lateinit var perso: String
    private lateinit var cerveau: CerveauReel

    private fun connecteur() = ConnecteurAgenda(contexte, { cerveau }, { heure }, { zone })

    @Before
    fun preparer() {
        faux = Robolectric.buildContentProvider(FauxCalendrier::class.java).create("com.android.calendar").get()
        perso = faux.agenda("Perso")
        shadowOf(contexte).grantPermissions(*PERMISSIONS_AGENDA)
        cerveau = CerveauReel(java.io.File(dossier.root, "journal"), { ByteArray(32) { 7 } }, { zone }, { heure })
    }

    private fun lignes() = faux.texte("SELECT _id, title, dtstart FROM events ORDER BY _id")

    private suspend fun posee(): Pair<ConnecteurAgenda, String> {
        val c = connecteur()
        c.brancher(perso, setOf(perso))
        val id = cerveau.noter("Visite", visite)
        c.synchroniser()
        return c to id
    }

    private suspend fun questions() = cerveau.flux(heure).aTrancher

    @Test
    fun `tous les agendas sont listés, et un nouveau est proposé une fois`() = runBlocking {
        val c = connecteur()
        c.brancher(perso, setOf(perso))
        assertTrue(c.etat().nouveaux.isEmpty())
        val travail = faux.agenda("Travail", type = "com.google")
        val etat = c.etat()
        assertEquals(listOf("Perso", "Travail"), etat.tous.map { it.nom }.sorted())
        assertEquals(listOf(travail), etat.nouveaux.map { it.id })
        c.adopter(setOf(travail), true)
        assertTrue(travail in c.etat().lus && c.etat().nouveaux.isEmpty())
    }

    @Test
    fun `un rendez-vous ne s'ouvre dans Outlook que s'il est d'un compte Outlook`() {
        val rdv = RendezVous("12", "Réunion", visite, visite + 3_600_000, false)
        val google = cheminsRendezVous(rdv, "com.google").map { it.`package` }
        assertFalse(OUTLOOK in google)
        assertEquals(AGENDA_GOOGLE, google.first())
        assertEquals(AGENDA_SAMSUNG, cheminsRendezVous(rdv, "").first().`package`)
        val outlook = cheminsRendezVous(rdv, "com.microsoft.office.outlook.USER_ACCOUNT")
        assertTrue(outlook.all { it.`package` == OUTLOOK })
        // Le dernier chemin montre la journée.
        assertEquals("content://com.android.calendar/time/$visite", outlook.last().data.toString())
    }

    @Test
    fun `une entrée de 30 minutes, marquée, sans aucun rappel`() = runBlocking {
        val (_, id) = posee()
        assertEquals(
            listOf("$perso|Visite|$visite|${visite + 1_800_000}|0|${contexte.packageName}|assistant://chose/$id|Europe/Paris"),
            faux.texte(
                "SELECT calendar_id, title, dtstart, dtend, hasAlarm, customAppPackage, customAppUri, eventTimezone FROM events",
            ),
        )
        assertTrue(faux.texte("SELECT * FROM reminders").isEmpty())
    }

    @Test
    fun `nulle part, les rendez-vous sont montrés et rien n'est écrit`() = runBlocking {
        cerveau.noter("Visite", visite)
        faux.base.execSQL("INSERT INTO instances VALUES(99, 'Cours', $visite, ${visite + 3_600_000}, 0, 0, 1, $perso, '')")
        val c = connecteur()
        c.brancher(NULLE_PART, setOf(perso))
        c.synchroniser()
        assertTrue(lignes().isEmpty())
        assertTrue(c.etat().lectureSeule)
        assertEquals(listOf("Cours"), c.rendezVous(heure).map { it.titre })
    }

    @Test
    fun `un réglage d'avant, sans « nulle part », écrit toujours`() = runBlocking {
        contexte.getSharedPreferences("agenda", Context.MODE_PRIVATE).edit()
            .putBoolean("actif", true).putString("cible", perso).putLong("depuis", heure)
            .putStringSet("lus", setOf(perso)).commit()
        cerveau.noter("Visite", visite)
        val c = connecteur()
        c.synchroniser()
        assertFalse(c.etat().lectureSeule)
        assertEquals(1, lignes().size)
    }

    @Test
    fun `passer d'un agenda à « nulle part » n'écrit plus`() = runBlocking {
        val (c, _) = posee()
        c.brancher(NULLE_PART, setOf(perso))
        cerveau.noter("Autre", apres)
        c.synchroniser()
        assertEquals(1, lignes().size)
        assertTrue(c.etat().entrees)
    }

    @Test
    fun `débranché par défaut, rien n'est écrit, et le réglage survit au redémarrage`() = runBlocking {
        assertFalse(connecteur().actif)
        cerveau.noter("Visite", visite)
        connecteur().synchroniser()
        assertTrue(lignes().isEmpty())
        connecteur().brancher(perso, emptySet())
        cerveau.noter("Autre", apres)
        // Un connecteur neuf, comme après un redémarrage : il écrit sans qu'on lui redise rien.
        connecteur().synchroniser()
        assertEquals(2, lignes().size)
    }

    @Test
    fun `ce qui était passé avant l'activation n'est pas envoyé`() = runBlocking {
        cerveau.noter("Vieux", a("2027-01-10T09:00"))
        connecteur().brancher(perso, emptySet())
        assertTrue(lignes().isEmpty())
    }

    @Test
    fun `reportée déplacée, faite effacée, oubliée effacée`() = runBlocking {
        val (c, id) = posee()
        val ligne = lignes().single().substringBefore('|')
        cerveau.reporter(id, apres, null)
        c.synchroniser()
        assertEquals(listOf("$ligne|Visite|$apres"), lignes())
        cerveau.faire(id)
        c.synchroniser()
        assertTrue(lignes().isEmpty())
        cerveau.rouvrir(id)
        c.synchroniser()
        assertEquals(1, lignes().size)
        cerveau.oublier(id)
        c.synchroniser()
        assertTrue(lignes().isEmpty())
    }

    @Test
    fun `ligne remplacée par la synchro, avec ou sans la marque, sans doublon`() = runBlocking {
        val (c, _) = posee()
        faux.base.execSQL("UPDATE events SET _id=50")
        c.synchroniser()
        faux.base.execSQL("UPDATE events SET _id=90, customAppPackage=NULL, customAppUri=NULL")
        c.synchroniser()
        c.synchroniser()
        assertEquals(listOf("90|Visite|$visite"), lignes())
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `marque perdue, la ligne reste la nôtre et se déplace`() = runBlocking {
        val (c, id) = posee()
        faux.base.execSQL("UPDATE events SET customAppPackage=NULL, customAppUri=NULL")
        cerveau.reporter(id, apres, null)
        c.synchroniser()
        assertEquals("$apres", lignes().single().substringAfterLast('|'))
    }

    @Test
    fun `déplacée à la main, on demande, et suivre déplace la chose`() = runBlocking {
        val (c, id) = posee()
        val quinze = a("2027-01-16T15:00")
        faux.base.execSQL("UPDATE events SET dtstart=$quinze, dtend=${quinze + 1_800_000}")
        assertTrue(c.synchroniser())
        val q = questions().single()
        assertEquals("« Visite » est passée à 15 h dans ton agenda : je suis ?", q.enonce)
        cerveau.repondre(q.id, "Oui")
        assertTrue(c.synchroniser())
        assertEquals(quinze, cerveau.rappelsAVenir(heure).single { it.id == id }.prevue)
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `supprimée à la main, jamais recréée, on demande`() = runBlocking {
        val (c, _) = posee()
        // Comme un agenda synchronisé : la ligne reste, marquée effacée.
        faux.base.execSQL("UPDATE events SET deleted=1")
        c.synchroniser()
        c.synchroniser()
        assertTrue(faux.texte("SELECT _id FROM events WHERE deleted=0").isEmpty())
        assertEquals("« Visite » n'est plus dans ton agenda : tu l'abandonnes ?", questions().single().enonce)
    }

    @Test
    fun `permission retirée en cours de route`() = runBlocking {
        val (c, id) = posee()
        cerveau.reporter(id, apres, null)
        faux.refuse = true
        c.synchroniser()
        assertTrue(c.rendezVous(heure).isEmpty())
        shadowOf(contexte).denyPermissions(*PERMISSIONS_AGENDA)
        faux.refuse = false
        c.synchroniser()
        assertFalse(c.etat().autorise)
        assertFalse(c.debrancher(true))
        assertTrue(c.actif)
        shadowOf(contexte).grantPermissions(*PERMISSIONS_AGENDA)
        c.synchroniser()
        assertEquals("$apres", lignes().single().substringAfterLast('|'))
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `agenda supprimé ou en lecture seule, rien n'est conclu`() = runBlocking {
        val (c, _) = posee()
        faux.base.execSQL("UPDATE calendars SET calendar_access_level=200")
        c.synchroniser()
        assertEquals(null, c.etat().cible)
        faux.base.execSQL("DELETE FROM calendars")
        faux.base.execSQL("DELETE FROM events")
        c.synchroniser()
        assertTrue(lignes().isEmpty())
        assertTrue(questions().isEmpty())
    }

    @Test
    fun `réponse perdue puis redémarrage, pas de doublon`() = runBlocking {
        val c = connecteur()
        c.brancher(perso, emptySet())
        cerveau.noter("Visite", visite)
        faux.reponsePerdue = true
        c.synchroniser()
        connecteur().synchroniser()
        connecteur().synchroniser()
        assertEquals(1, lignes().size)
        assertEquals(1, faux.ecritures)
    }

    @Test
    fun `débrancher retire les nôtres ou les laisse, jamais celles des autres`() = runBlocking {
        val (c, _) = posee()
        val autre = faux.entree(perso, "À moi", apres)
        assertTrue(c.debrancher(false))
        assertEquals(2, lignes().size)
        c.brancher(perso, emptySet())
        assertEquals(2, lignes().size)
        assertTrue(c.debrancher(true))
        assertEquals(listOf("$autre|À moi|$apres"), lignes())
        assertFalse(c.actif)
    }

    @Test
    fun `après une restauration on débranche sans toucher à l'agenda`() = runBlocking {
        val (c, _) = posee()
        c.oublier()
        assertFalse(connecteur().actif)
        assertEquals(1, lignes().size)
        connecteur().brancher(perso, emptySet())
        assertEquals(1, lignes().size)
    }

    @Test
    fun `pourquoi raconte ce qui a été fait dans l'agenda`() = runBlocking {
        val (c, id) = posee()
        cerveau.reporter(id, apres, null)
        c.synchroniser()
        val lignes = cerveau.pourquoi(id)!!.preuves.map { it.libelle }
        assertTrue("Ajoutée à ton agenda (réglage « Mon agenda »)" in lignes)
        assertTrue("Déplacée dans ton agenda (réglage « Mon agenda »)" in lignes)
    }

    @Test
    fun `les rendez-vous lus, sans les nôtres`() = runBlocking {
        val (c, _) = posee()
        val notre = lignes().single().substringBefore('|')
        val ailleurs = faux.agenda("Ailleurs")
        val aujourdhui = LocalDate.of(2027, 1, 15).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        faux.occurrence(notre, perso, "Visite", visite, visite + 1_800_000)
        faux.occurrence("100", perso, "Réunion", a("2027-01-15T11:00"), a("2027-01-15T12:00"))
        faux.occurrence("101", perso, "Cours", a("2027-01-15T18:00"), a("2027-01-15T19:00"))
        faux.occurrence("101", perso, "Cours", a("2027-01-22T18:00"), a("2027-01-22T19:00"))
        faux.occurrence("102", perso, "Férié", aujourdhui, aujourdhui + 86_400_000, journee = true)
        faux.occurrence("103", perso, "Refusé", visite, visite, moi = 2)
        faux.occurrence("104", perso, "Annulé", visite, visite, etat = 2)
        faux.occurrence("105", ailleurs, "Agenda non lu", visite, visite)
        assertEquals(listOf("Férié", "Réunion", "Cours", "Cours"), c.rendezVous(heure).map { it.titre })
        c.brancher(perso, emptySet())
        assertTrue(c.rendezVous(heure).isEmpty())
    }

    private fun recu(titre: String): String {
        val id = faux.entree(perso, titre, visite)
        faux.occurrence(id, perso, titre, visite, visite + 3_600_000)
        return id
    }

    @Test
    fun `déjà reçu par mail, rien n'est écrit, et il n'est montré qu'une fois, par la chose`() = runBlocking {
        val autre = recu("Golf de Pont-Vert - réservation")
        cerveau.noter("Golf avec Camille", visite)
        val c = connecteur()
        c.brancher(perso, setOf(perso))
        c.synchroniser()
        assertEquals(listOf("$autre|Golf de Pont-Vert - réservation|$visite"), lignes())
        assertTrue(c.rendezVous(heure).isEmpty())
        assertTrue(c.debrancher(true))
        assertEquals(1, lignes().size)
    }

    @Test
    fun `reçu après la note, notre entrée est retirée à la passe suivante`() = runBlocking {
        cerveau.noter("Golf avec Camille", visite)
        val c = connecteur()
        c.brancher(perso, setOf(perso))
        c.synchroniser()
        val autre = recu("Golf de Pont-Vert")
        c.synchroniser()
        c.synchroniser()
        assertEquals(listOf("$autre|Golf de Pont-Vert|$visite"), lignes())
        assertTrue(questions().isEmpty())
    }

    private fun horlogePresente() {
        val composant = ComponentName("horloge.factice", "horloge.factice.Ecran")
        val paquets = shadowOf(contexte.packageManager)
        paquets.addActivityIfNotPresent(composant)
        for (action in listOf(AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SET_TIMER)) {
            paquets.addIntentFilterForActivity(composant, IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    private suspend fun demander(phrase: String) =
        ConnecteurHorloge(contexte as Context, { cerveau }, { heure }, { zone })
            .demander(commandeHorloge(phrase, heure, zone)!!, phrase)

    @Test
    fun `réveil et minuteur demandés sans écran`() = runBlocking {
        horlogePresente()
        val r = demander("réveille-moi à 6h45") as Demande.Envoyee
        assertEquals("Réveil à 6 h 45 demain, demandé à l'Horloge.", r.message)
        val i = shadowOf(contexte).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, i.action)
        assertEquals(6, i.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(45, i.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertTrue(i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
        assertEquals("Tu me l'as demandé : « réveille-moi à 6h45 ».", cerveau.pourquoi(r.explication!!)!!.preuves.single().libelle)

        demander("minuteur 1h30")
        val m = shadowOf(contexte).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_TIMER, m.action)
        assertEquals(5400, m.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
    }

    @Test
    fun `réveil lointain, rien à l'Horloge mais un rappel la veille`() = runBlocking {
        horlogePresente()
        val r = demander("réveil lundi à 7h") as Demande.Differee
        assertEquals(a("2027-01-17T20:00"), r.rappel)
        assertEquals(null, shadowOf(contexte).nextStartedActivity)
        val rappel = cerveau.rappelsAVenir(heure).single()
        assertEquals("Pose ton réveil de 7 h", rappel.titre)
        assertTrue(cerveau.pourquoi(r.chose)!!.preuves.any { "ne prend pas de date" in it.libelle })
    }

    @Test
    fun `aucune application d'horloge`() = runBlocking {
        assertTrue(demander("minuteur 10 minutes") is Demande.SansHorloge)
    }
}
