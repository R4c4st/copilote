package fr.rc4st.assistant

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
import fr.rc4st.assistant.cle.TrousseauAndroid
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
    val rappels by lazy { ServiceRappels(this, { observation.rappels(it) }) { cerveau } }
    val observation by lazy { ConnecteurObservation(this, { cerveau }) }
    val agenda by lazy { ConnecteurAgenda(this, { cerveau }) }
    val horloge by lazy { ConnecteurHorloge(this, { cerveau }) }
    val maison by lazy { ConnecteurMaison(this, { cerveau }) }
    val intelligence by lazy {
        ConnecteurIntelligence(
            this, { cerveau }, { agenda.rendezVous(it) },
            { getSharedPreferences("reglages", Context.MODE_PRIVATE).getStringSet("recues", emptySet()).orEmpty() },
            consultations = consultations,
            notes = notes,
            messages = { observation.branches() },
        )
    }
    val consultations by lazy { Consultations(this) }
    val notes by lazy { Notes({ cerveau }) }
    val importNestor by lazy {
        ImportNestor(
            notes, { titre, quand -> cerveau.noter(titre, quand) },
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
        )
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
            rappels.replanifier()
        }
        if (faite) planifierSauvegarde(this, false)
    }
}
