package fr.rc4st.assistant

import fr.rc4st.assistant.modeles.ANNONCE
import fr.rc4st.assistant.modeles.DEJA_EN_RECHERCHE
import fr.rc4st.assistant.modeles.Page
import fr.rc4st.assistant.modeles.Suite
import fr.rc4st.assistant.modeles.SuiteEnCours
import fr.rc4st.assistant.rappels.Notifications
import fr.rc4st.assistant.recherche.MemoPreferences
import fr.rc4st.assistant.recherche.planifierRecherche
import fr.rc4st.assistant.recherche.retirerRecherche
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import fr.rc4st.assistant.agenda.ConnecteurAgenda
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.branchement.ouvrirCerveau
import fr.rc4st.assistant.carnet.BrouillonImport
import fr.rc4st.assistant.carnet.ImportNestor
import fr.rc4st.assistant.carnet.Notes
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.organisation.CerveauOrganise
import fr.rc4st.assistant.organisation.Coffret
import fr.rc4st.assistant.organisation.ConnecteurOrganisation
import fr.rc4st.assistant.organisation.anciennes
import fr.rc4st.assistant.organisation.copieDuJournal
import fr.rc4st.assistant.organisation.copierDansLeJournal
import fr.rc4st.assistant.prise.Cerveau
import java.time.ZoneId
import fr.rc4st.assistant.consultation.Consultations
import fr.rc4st.assistant.horloge.ConnecteurHorloge
import fr.rc4st.assistant.intelligence.ConnecteurIntelligence
import fr.rc4st.assistant.maison.ConnecteurMaison
import fr.rc4st.assistant.observation.ConnecteurObservation
import fr.rc4st.assistant.rappels.ServiceRappels
import fr.rc4st.assistant.sauvegarde.DocumentAndroid
import fr.rc4st.assistant.sauvegarde.Sauvegardes
import fr.rc4st.assistant.sauvegarde.planifierSauvegarde
import fr.rc4st.assistant.voix.EstelleLocale
import fr.rc4st.assistant.voix.Reseau
import fr.rc4st.assistant.voix.Telechargement
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class Appli : Application() {
    /** Un seul exemplaire par processus, pour l'écran comme pour les récepteurs. */
    val cerveau: CerveauReel by lazy { ouvrirCerveau(this) }
    /** La maison des tâches : son fichier, chiffré avec la clé des données. */
    val organisation: ConnecteurOrganisation by lazy {
        val fichier = File(filesDir, "organisation.bin")
        ConnecteurOrganisation(
            Coffret(fichier, {
                CleLocale(filesDir, TrousseauAndroid()).obtenir(
                    donneesPresentes = fichier.exists() || File(filesDir, "journal").length() > 0,
                )
            }),
            secours = { cerveau.avecCoeur(::copieDuJournal) },
            anciennes = {
                val recues = getSharedPreferences("reglages", Context.MODE_PRIVATE).getStringSet("recues", emptySet()).orEmpty()
                cerveau.avecCoeur { anciennes(it, System.currentTimeMillis(), ZoneId.systemDefault(), recues) } to
                    agenda.anciennesTraces()
            },
        )
    }

    /** Le cerveau tel qu'Alma s'en sert : ce qui est à faire passe par le connecteur. */
    val organiseur: Cerveau by lazy { CerveauOrganise(cerveau, organisation) }

    val rappels: ServiceRappels by lazy {
        ServiceRappels(this, {
            if (organisation.branchee()) organisation.rappelsColis(it) else observation.rappels(it)
        }) { organiseur }
    }
    val observation: ConnecteurObservation by lazy {
        ConnecteurObservation(this, { cerveau }).also { it.aussi = { lus -> organisation.recevoir(lus) } }
    }
    val agenda: ConnecteurAgenda by lazy { ConnecteurAgenda(this, { cerveau }).also { it.organisation = organisation } }

    /** Fait lire par Claude les messages cochés qui attendent ; sans effet si c'est coupé. */
    suspend fun lireMessages(forcer: Boolean = false): Boolean = try {
        organisation.lireParClaude(intelligence.porte(), intelligence.depense(), forcer)
    } catch (e: Exception) {
        Log.e("lecture", e.javaClass.simpleName)
        false
    }
    val horloge by lazy { ConnecteurHorloge(this, { cerveau }) }
    val maison by lazy { ConnecteurMaison(this, { cerveau }) }
    val intelligence by lazy {
        ConnecteurIntelligence(
            this, { organiseur }, { agenda.rendezVous(it) },
            {
                getSharedPreferences("reglages", Context.MODE_PRIVATE).getStringSet("recues", emptySet()).orEmpty() +
                    organisation.recues
            },
            consultations = consultations,
            notes = notes,
            messages = { observation.branches() },
            organiseur = organisation,
        )
    }
    val consultations by lazy { Consultations(this) }
    val notes by lazy { Notes({ cerveau }) }
    val importNestor by lazy {
        ImportNestor(
            notes, { titre, quand -> organiseur.noter(titre, quand) },
            getSharedPreferences("nestor", Context.MODE_PRIVATE),
        )
    }
    val brouillonImport by lazy { BrouillonImport(File(filesDir, "import.brouillon"), TrousseauAndroid("brouillon")) }
    val sauvegardes by lazy {
        Sauvegardes(
            filesDir,
            getSharedPreferences("sauvegarde", Context.MODE_PRIVATE),
            cerveau,
            TrousseauAndroid(),
            { DocumentAndroid(contentResolver, Uri.parse(it)) },
        ).also {
            it.avant = {
                val copie = organisation.instantane()
                cerveau.avecCoeur { c -> copierDansLeJournal(c, copie, System.currentTimeMillis()) }
            }
        }
    }

    private val voixLocale = lazy { EstelleLocale(this) }
    val estelle by voixLocale

    /** Tient au processus, pas à l'écran. */
    val telechargement by lazy {
        val fil = Executors.newSingleThreadExecutor()
        Telechargement(
            estelle.dossier, ::reseau, { fil.execute(it) },
            { getSharedPreferences("reglages", Context.MODE_PRIVATE).edit().putString("voix", "estelle").apply() },
        )
    }

    private fun reseau(): Reseau {
        val connexions = getSystemService(ConnectivityManager::class.java)
        val capacites = connexions.getNetworkCapabilities(connexions.activeNetwork)
        return when {
            capacites == null || !capacites.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> Reseau.AUCUN
            capacites.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> Reseau.WIFI
            else -> Reseau.MOBILE
        }
    }

    /** La voix rend sa mémoire dès qu'Android en demande, l'écran caché. */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val presse = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        if (presse && voixLocale.isInitialized()) estelle.liberer()
    }

    /** L'écran est là : une réponse s'y montre au lieu de sonner. */
    @Volatile
    var visible = false

    /** La suite d'une recherche inachevée, une seule à la fois. */
    val suite: Suite by lazy {
        Suite(MemoPreferences(this)) { question, delai, annulation -> intelligence.approfondir(question, delai, annulation) }
    }

    /** La phrase à ajouter à sa réponse ; nul si aucune suite ne peut partir : elle n'annonce alors rien. */
    fun continuerRecherche(question: String, page: Page?): String? {
        if (!intelligence.disponible()) return null
        if (!suite.demander(question, page)) return DEJA_EN_RECHERCHE
        if (!planifierRecherche(this)) {
            suite.annuler()
            return null
        }
        return ANNONCE
    }

    fun annulerRecherche() {
        suite.annuler()
        retirerRecherche(this)
    }

    fun rechercheFinie(fini: SuiteEnCours) {
        changements.value++
        if (!visible) Notifications(this).reponse(fini.reponse.orEmpty())
    }

    /** Avance quand les données changent hors de l'écran. */
    val changements = MutableStateFlow(0)

    /** Vrai tant que le verrou a été levé. */
    var ouvert = false

    /** Quand l'écran a été quitté ; survit à la recréation de l'activité. */
    var quitteA = 0L

    override fun onCreate() {
        super.onCreate()
        // Restauration coupée : ses suites n'attendent pas que l'écran soit ouvert.
        if (File(filesDir, "restaure").exists() || File(filesDir, "restauration").exists()) {
            CoroutineScope(Dispatchers.Default).launch {
                runCatching { apresRestauration() }
                    .onFailure { Log.e("restauration", it.javaClass.simpleName) }
                changements.value++
            }
        }
    }

    suspend fun apresRestauration() {
        val faite = sauvegardes.apresRestauration {
            rappels.toutOublier()
            agenda.oublier()
            organisation.oublier()
            rappels.replanifier()
        }
        if (faite) planifierSauvegarde(this, false)
    }
}
