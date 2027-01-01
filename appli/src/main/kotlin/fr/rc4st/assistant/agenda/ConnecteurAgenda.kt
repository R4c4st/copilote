package fr.rc4st.assistant.agenda

import android.Manifest
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.util.Log
import fr.rc4st.assistant.Appli
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.Effet
import fr.rc4st.assistant.cerveau.Origine
import fr.rc4st.assistant.executeurs.Action
import fr.rc4st.assistant.executeurs.Agenda
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.Interrupteur
import fr.rc4st.assistant.executeurs.Ordre
import fr.rc4st.assistant.executeurs.Panne
import fr.rc4st.assistant.executeurs.Passe
import fr.rc4st.assistant.executeurs.RegistreAgenda
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.executeurs.Reponse
import fr.rc4st.assistant.executeurs.Trace
import fr.rc4st.assistant.executeurs.rendezVous
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REGLE = "agenda"

/** « Nulle part, montrer seulement » dans « Où écrire ? ». */
const val NULLE_PART = ""
private const val JOUR = 86_400_000L

val PERMISSIONS_AGENDA = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

data class EtatAgenda(
    /** Le réglage « Écrire dans mon agenda ». */
    val actif: Boolean = false,
    /** Les deux permissions sont là. */
    val autorise: Boolean = false,
    /** L'agenda où écrire ; nul s'il n'est plus là ou plus modifiable. */
    val cible: AgendaDuTelephone? = null,
    val lus: Set<String> = emptySet(),
    /** Branché pour montrer les rendez-vous, sans rien écrire. */
    val lectureSeule: Boolean = false,
    /** Des entrées créées par l'application sont encore suivies. */
    val entrees: Boolean = false,
)

/** Ce qu'on a créé dans l'agenda : des identifiants, des heures et une empreinte, hors du journal. */
class RegistrePreferences(private val preferences: SharedPreferences) : RegistreAgenda {
    override fun lire(): Map<String, Trace> = preferences.all.mapNotNull { (chose, valeur) ->
        // Neuf champs : les traces d'avant le rattachement.
        val p = (valeur as? String)?.split('\t')?.takeIf { it.size in 9..10 } ?: return@mapNotNull null
        chose to Trace(
            p[0], p[1], p[2].ifEmpty { null }, p[3].toLong(), p[4], p[5].toInt(), p[6] == "1",
            p[7].toLongOrNull(), p[8] == "1", p.getOrNull(9) == "1",
        )
    }.toMap()

    override fun ecrire(chose: String, trace: Trace?) {
        val e = preferences.edit()
        if (trace == null) {
            e.remove(chose)
        } else {
            val t = trace
            val champs = listOf(
                t.entree, t.agenda, t.synchro.orEmpty(), t.debut, t.titre, t.tour, if (t.supprimee) 1 else 0,
                t.vise ?: "", if (t.efface) 1 else 0, if (t.rattachee) 1 else 0,
            )
            e.putString(chose, champs.joinToString("\t"))
        }
        e.commit()
    }

    fun vider() {
        preferences.edit().clear().commit()
    }
}

/** Le connecteur de l'agenda : les réglages, les passes en série, la lecture des rendez-vous. */
class ConnecteurAgenda(
    private val contexte: Context,
    private val cerveau: () -> CerveauReel,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) {
    private val reglages = contexte.getSharedPreferences("agenda", Context.MODE_PRIVATE)
    private val registre = RegistrePreferences(contexte.getSharedPreferences("agenda-entrees", Context.MODE_PRIVATE))
    private val service = AgendaAndroid(contexte.contentResolver, contexte.packageName, fuseau)
    private val tour = Mutex()

    val actif get() = reglages.getBoolean("actif", false)

    val autorise get() = PERMISSIONS_AGENDA.all { contexte.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private val cible get() = reglages.getString("cible", null)

    private val lectureSeule get() = reglages.getBoolean("nullePart", false)

    private val lus get() = reglages.getStringSet("lus", emptySet()).orEmpty().toSet()

    private suspend fun <T> seul(travail: suspend () -> T): T = withContext(Dispatchers.IO) {
        tour.withLock { travail() }
    }

    /** Les agendas du téléphone ; vide sans permission. */
    suspend fun agendas(): List<AgendaDuTelephone> = seul {
        if (!autorise) emptyList() else sinon(emptyList()) { service.agendas() }
    }

    suspend fun etat(): EtatAgenda = seul {
        val presents = if (actif && autorise) sinon(emptyList()) { service.agendas() } else emptyList()
        EtatAgenda(
            actif, autorise, presents.firstOrNull { it.id == cible && it.modifiable }, lus,
            lectureSeule, registre.lire().isNotEmpty(),
        )
    }

    private inline fun <T> sinon(repli: T, geste: () -> T): T = try {
        geste()
    } catch (e: Panne) {
        Log.e("agenda", e.genre.name)
        repli
    }

    suspend fun brancher(cible: String, lus: Set<String>) {
        seul {
            val e = reglages.edit().putStringSet("lus", lus).putBoolean("nullePart", cible == NULLE_PART)
            if (cible == NULLE_PART) {
                e.remove("cible")
                if (!actif) e.remove("depuis")
                cerveau().avecCoeur { c -> if (REGLE in c.etat(horloge()).regles) c.retirerRegle(REGLE, horloge()) }
            } else {
                e.putString("cible", cible)
                if (!actif || !reglages.contains("depuis")) e.putLong("depuis", horloge())
            }
            e.putBoolean("actif", true).commit()
        }
        planifier()
        synchroniser()
    }

    /** Faux si les entrées devaient partir et n'ont pas pu. */
    suspend fun debrancher(retirer: Boolean): Boolean {
        val fait = seul {
            if (retirer) {
                if (!autorise) return@seul false
                val parti = sinon(false) {
                    cerveau().avecCoeur { agenda(it).retirerTout(horloge()) }
                    true
                }
                if (!parti) return@seul false
            }
            reglages.edit().putBoolean("actif", false).commit()
            cerveau().avecCoeur { c ->
                if (REGLE in c.etat(horloge()).regles) c.retirerRegle(REGLE, horloge())
            }
            true
        }
        planifier()
        return fait
    }

    private fun agenda(c: Coeur) = Agenda(c, service, registre, Interrupteur { actif }, fuseau(), lus)

    /** Remet l'agenda d'accord. Vrai si une chose ou une question a changé. Sans effet s'il est répété. */
    suspend fun synchroniser(): Boolean = seul {
        val cible = cible
        if (!actif || !autorise || lectureSeule || cible == null) return@seul false
        sinon(false) {
            cerveau().avecCoeur { c ->
                val maintenant = horloge()
                // La règle découle du réglage, même après une restauration ou une coupure.
                if (c.etat(maintenant).regles[REGLE]?.effet != Effet.Autoriser(Action.ProjeterAgenda.type)) {
                    c.poserRegle(REGLE, "Écrire dans mon agenda", Effet.Autoriser(Action.ProjeterAgenda.type), maintenant)
                }
                val reponse = Ordre.Autorisation(c, fuseau())
                    .demander(Action.ProjeterAgenda, Origine.ParRegle(REGLE), maintenant)
                val passe = if (reponse is Reponse.Accordee) {
                    agenda(c).synchroniser(reponse.ordre, cible, reglages.getLong("depuis", maintenant), maintenant)
                } else {
                    Passe()
                }
                passe.cerveau
            }
        }
    }

    /** Lus à la volée, jamais recopiés dans le journal. */
    suspend fun rendezVous(maintenant: Long): List<RendezVous> = seul {
        if (!actif || !autorise || lus.isEmpty()) return@seul emptyList()
        sinon(emptyList()) {
            val (rattachees, traces) = registre.lire().let { tout ->
                tout.values.filter { it.rattachee } to tout.filterValues { !it.rattachee }
            }
            val notres = traces.values.map { it.entree }.toSet() +
                service.marquees().filter { it.chose in traces }.map { it.id }
            rendezVous(
                // Un jour de marge de chaque côté : les journées entières sont en temps universel.
                service.occurrences(maintenant - 2 * JOUR, maintenant + 9 * JOUR, lus),
                notres,
                traces.values.map { it.titre to it.debut }.toSet(),
                maintenant,
                fuseau(),
                rattaches = rattachees.map { it.entree to it.debut }.toSet(),
            )
        }
    }

    /** Les données ont été remplacées : on débranche sans toucher à l'agenda. */
    suspend fun oublier() {
        seul {
            reglages.edit().clear().commit()
            registre.vider()
        }
        planifier()
    }

    /** La passe quotidienne, tant que l'agenda est branché. */
    fun planifier() {
        val planificateur = contexte.getSystemService(JobScheduler::class.java)
        if (!actif || lectureSeule) {
            planificateur.cancel(TACHE)
        } else if (planificateur.getPendingJob(TACHE) == null) {
            planificateur.schedule(
                JobInfo.Builder(TACHE, ComponentName(contexte, TacheAgenda::class.java))
                    .setPeriodic(JOUR)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    private companion object {
        const val TACHE = 2
    }
}

class TacheAgenda : JobService() {
    private var travail: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val appli = applicationContext as Appli
        travail = CoroutineScope(Dispatchers.Default).launch {
            runCatching {
                appli.apresRestauration()
                if (appli.agenda.synchroniser()) appli.rappels.replanifier()
            }.onFailure { Log.e("agenda", it.javaClass.simpleName) }
            appli.changements.value++
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        travail?.cancel()
        return true
    }
}
