package fr.rc4st.assistant.sauvegarde

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import fr.rc4st.assistant.Appli
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

fun lireBorne(entree: InputStream, max: Int = Paquet.TAILLE_MAX): ByteArray {
    val sortie = ByteArrayOutputStream()
    val tampon = ByteArray(64 * 1024)
    while (true) {
        val n = entree.read(tampon)
        if (n < 0) return sortie.toByteArray()
        if (sortie.size() + n > max) throw SauvegardeRefusee.AutreFichier()
        sortie.write(tampon, 0, n)
    }
}

class DocumentAndroid(private val resolveur: ContentResolver, private val adresse: Uri) : Document {
    override fun ecrire(octets: ByteArray) {
        val sortie = resolveur.openOutputStream(adresse, "wt") ?: throw IOException("Écriture impossible")
        sortie.use {
            it.write(octets)
            it.flush()
        }
    }

    override fun lire(): ByteArray =
        (resolveur.openInputStream(adresse) ?: throw FileNotFoundException()).use { lireBorne(it) }
}

private const val TACHE = 1
private const val JOUR = 86_400_000L

/** La sauvegarde quotidienne. Sans réseau exigé : le fournisseur du document s'en charge. */
fun planifierSauvegarde(contexte: Context, active: Boolean) {
    val planificateur = contexte.getSystemService(JobScheduler::class.java)
    if (!active) {
        planificateur.cancel(TACHE)
    } else if (planificateur.getPendingJob(TACHE) == null) {
        planificateur.schedule(
            JobInfo.Builder(TACHE, ComponentName(contexte, TacheSauvegarde::class.java))
                .setPeriodic(JOUR)
                .setPersisted(true)
                .setBackoffCriteria(30 * 60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build(),
        )
    }
}

class TacheSauvegarde : JobService() {
    private var travail: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val appli = applicationContext as Appli
        travail = CoroutineScope(Dispatchers.Default).launch {
            val resultat = runCatching {
                appli.apresRestauration()
                appli.sauvegardes.sauvegarder(forcer = false)
            }
            appli.changements.value++
            val rate = resultat.isFailure ||
                resultat.getOrNull().let { it == Resultat.ECHEC || it == Resultat.NON_CONFIRMEE }
            jobFinished(params, rate)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        travail?.cancel()
        return true
    }
}
