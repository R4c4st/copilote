package fr.rc4st.assistant.recherche

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import fr.rc4st.assistant.Appli
import fr.rc4st.assistant.modeles.MemoDeSuite
import fr.rc4st.assistant.modeles.Page
import fr.rc4st.assistant.modeles.SuiteEnCours
import kotlin.concurrent.thread

/*
 * La suite d'une recherche, hors de l'écran : une tâche du système, qui garde le processus en vie pendant
 * l'appel. Aucune permission de plus.
 */

private const val TACHE = 3

class MemoPreferences(contexte: Context) : MemoDeSuite {
    private val preferences = contexte.getSharedPreferences("recherche", Context.MODE_PRIVATE)

    override fun lire(): SuiteEnCours? = preferences.getString("question", null)?.let { question ->
        val page = preferences.getString("adresse", null)?.let { Page(it, preferences.getString("titre", "").orEmpty()) }
        SuiteEnCours(question, page, preferences.getString("reponse", null))
    }

    override fun ecrire(suite: SuiteEnCours?) {
        val e = preferences.edit().clear()
        if (suite != null) {
            e.putString("question", suite.question).putString("reponse", suite.reponse)
            suite.page?.let { e.putString("adresse", it.adresse).putString("titre", it.titre) }
        }
        e.commit()
    }
}

/** Faux si le système la refuse. Urgente quand son quota le permet, sinon ordinaire. */
fun planifierRecherche(contexte: Context): Boolean {
    val planificateur = contexte.getSystemService(JobScheduler::class.java)
    fun tache() = JobInfo.Builder(TACHE, ComponentName(contexte, TacheRecherche::class.java))
    return planificateur.schedule(tache().setExpedited(true).build()) == JobScheduler.RESULT_SUCCESS ||
        planificateur.schedule(tache().setOverrideDeadline(0).build()) == JobScheduler.RESULT_SUCCESS
}

fun rechercheProgrammee(contexte: Context) =
    contexte.getSystemService(JobScheduler::class.java).getPendingJob(TACHE) != null

fun retirerRecherche(contexte: Context) = contexte.getSystemService(JobScheduler::class.java).cancel(TACHE)

class TacheRecherche : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val appli = applicationContext as Appli
        thread {
            runCatching { appli.suite.executer()?.let(appli::rechercheFinie) }
                .onFailure { Log.e("recherche", it.javaClass.simpleName) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val appli = applicationContext as Appli
        appli.suite.interrompre()?.let(appli::rechercheFinie)
        return false
    }
}
