package fr.rc4st.assistant.voix

import android.app.ActivityManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import fr.rc4st.voix.Annulation
import fr.rc4st.voix.LecteurFlux
import fr.rc4st.voix.Modele
import fr.rc4st.voix.MoteurVoix
import fr.rc4st.voix.SuiviLecture
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow

/** Mémoire libre demandée avant de charger : le moteur en prend jusqu'à 640 Mo en parlant. */
private const val MEMOIRE_MINIMALE = 900L * 1024 * 1024

/** Après autant de chargements qui ont emporté l'application, on n'essaie plus sans qu'on le demande. */
private const val ESSAIS_MAX = 2

private const val JOURNAL = "voix"

/** Le moteur de `voix-locale`, un seul par processus. S'appelle du fil d'écran, calcule ailleurs. */
class EstelleLocale(private val contexte: Context) : Estelle {
    /** Hors des sauvegardes d'Android : cela se retélécharge. */
    val dossier = File(contexte.noBackupFilesDir, "voix")

    /** Millisecondes entre la demande et le premier son de la dernière phrase. */
    val premierSon = MutableStateFlow<Long?>(null)

    private val fil = Executors.newSingleThreadExecutor { Thread(it, "voix-estelle") }
    private val principal = Handler(Looper.getMainLooper())
    private val audio = contexte.getSystemService(AudioManager::class.java)
    private val preferences get() = contexte.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    /** Ne se touche que sur [fil]. */
    private var moteur: MoteurVoix? = null

    @Volatile
    override var etat = EtatMoteur.DECHARGE
        private set

    /** Avance quand la mémoire est rendue : un chargement d'avant ne compte plus. */
    @Volatile
    private var generation = 0

    private var annulation: Annulation? = null
    private var lecteur: LecteurFlux? = null
    private var courant: Suivi? = null

    /** Les autres sons baissent le temps de la phrase ; un appel ou une autre voix la coupe. */
    private val priorite = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(
            { changement ->
                if (changement == AudioManager.AUDIOFOCUS_LOSS || changement == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    val suivi = courant
                    taire()
                    suivi?.fini()
                }
            },
            principal,
        )
        .build()

    override val disponible get() = Modele.present(dossier)

    override fun charger() {
        if (etat != EtatMoteur.DECHARGE || !disponible) return
        val essais = preferences.getInt("voixEssais", 0)
        if (essais >= ESSAIS_MAX) {
            etat = EtatMoteur.IMPOSSIBLE
            return
        }
        // Pas assez de mémoire maintenant : on redemandera à la prochaine phrase.
        if (!assezDeMemoire()) {
            Log.w(JOURNAL, "mémoire insuffisante")
            return
        }
        val ici = generation
        etat = EtatMoteur.CHARGEMENT
        fil.execute {
            if (ici != generation) return@execute
            // Écrit avant : si le chargement emporte le processus, il en reste la trace.
            preferences.edit().putInt("voixEssais", essais + 1).commit()
            try {
                val debut = SystemClock.elapsedRealtime()
                moteur = MoteurVoix.charger(dossier)
                Log.i(JOURNAL, "chargée en ${SystemClock.elapsedRealtime() - debut} ms")
                if (ici == generation) etat = EtatMoteur.PRET
            } catch (e: Throwable) {
                Log.e(JOURNAL, "chargement : ${e.javaClass.simpleName}")
                if (ici == generation) etat = EtatMoteur.IMPOSSIBLE
            }
            preferences.edit().remove("voixEssais").apply()
        }
    }

    private fun assezDeMemoire(): Boolean {
        val m = ActivityManager.MemoryInfo()
        contexte.getSystemService(ActivityManager::class.java).getMemoryInfo(m)
        return !m.lowMemory && m.availMem >= MEMOIRE_MINIMALE
    }

    /** Demandé à la main dans les réglages : on retente tout, et on attend le chargement. */
    fun essayer(texte: String, suivi: Suivi) {
        preferences.edit().remove("voixEssais").apply()
        if (etat == EtatMoteur.IMPOSSIBLE) etat = EtatMoteur.DECHARGE
        charger()
        if (etat == EtatMoteur.DECHARGE) {
            taire()
            suivi.echec()
        } else {
            dire(texte, suivi)
        }
    }

    override fun dire(texte: String, suivi: Suivi) {
        taire()
        val cette = Annulation()
        annulation = cette
        courant = suivi
        /** Sur le fil d'écran, et seulement tant que la phrase est la bonne. */
        fun rendre(acte: () -> Unit) {
            principal.post { if (annulation === cette) acte() }
        }
        fun echouer() = rendre {
            taire()
            suivi.echec()
        }
        if (audio.requestAudioFocus(priorite) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return echouer()
        val depart = SystemClock.elapsedRealtime()
        val lu = LecteurFlux(
            object : SuiviLecture {
                override fun debut() {
                    val mis = SystemClock.elapsedRealtime() - depart
                    rendre {
                        premierSon.value = mis
                        Log.i(JOURNAL, "premier son en $mis ms")
                        suivi.commence()
                    }
                }

                override fun niveau(valeur: Float) = rendre { suivi.niveau(valeur) }

                override fun fin() = rendre {
                    taire()
                    suivi.fini()
                }

                override fun echec(cause: Throwable) {
                    Log.e(JOURNAL, "lecture : ${cause.javaClass.simpleName}")
                    echouer()
                }
            },
        )
        lecteur = lu
        fil.execute {
            if (cette.annulee) return@execute
            try {
                val m = moteur ?: return@execute echouer()
                m.dire(texte, lu::ajouter, cette)
                lu.terminer()
            } catch (e: Throwable) {
                Log.e(JOURNAL, "calcul : ${e.javaClass.simpleName}")
                echouer()
            }
        }
    }

    override fun taire() {
        annulation?.annuler()
        annulation = null
        courant = null
        lecteur?.arreter()
        lecteur = null
        audio.abandonAudioFocusRequest(priorite)
    }

    /** Rend la mémoire du modèle ; le prochain [charger] le reprendra. */
    fun liberer() {
        taire()
        generation++
        etat = EtatMoteur.DECHARGE
        fil.execute {
            if (moteur != null) Log.i(JOURNAL, "mémoire rendue")
            moteur?.fermer()
            moteur = null
        }
    }
}
