package fr.rc4st.assistant

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import fr.rc4st.assistant.agenda.ConnecteurAgenda
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.branchement.ouvrirCerveau
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.horloge.ConnecteurHorloge
import fr.rc4st.assistant.intelligence.ConnecteurIntelligence
import fr.rc4st.assistant.maison.ConnecteurMaison
import fr.rc4st.assistant.observation.ConnecteurObservation
import fr.rc4st.assistant.rappels.ServiceRappels
import fr.rc4st.assistant.sauvegarde.DocumentAndroid
import fr.rc4st.assistant.sauvegarde.Sauvegardes
import fr.rc4st.assistant.sauvegarde.planifierSauvegarde
import java.io.File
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
        )
    }
    val sauvegardes by lazy {
        Sauvegardes(
            filesDir,
            getSharedPreferences("sauvegarde", Context.MODE_PRIVATE),
            cerveau,
            TrousseauAndroid(),
            { DocumentAndroid(contentResolver, Uri.parse(it)) },
        )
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
