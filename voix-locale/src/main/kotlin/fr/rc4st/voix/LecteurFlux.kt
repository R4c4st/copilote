package fr.rc4st.voix

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Ce qui arrive à une lecture. Appelé sur le fil du lecteur, jamais après [LecteurFlux.arreter]. */
interface SuiviLecture {
    /** Le son sort. */
    fun debut() {}

    /** Niveau du son entendu à cet instant, de 0 à 1 ; environ trente fois par seconde. */
    fun niveau(valeur: Float) {}

    fun fin() {}

    fun echec(cause: Throwable) {}
}

private const val FREQUENCE = 24_000
private const val BLOC = FREQUENCE / 50
private const val NIVEAU_TOUTES_LES_MS = 33L
private const val BLOCAGE_MS = 3_000L

/** Lit en flux les morceaux d'une phrase (24 kHz, mono). Un exemplaire par phrase. */
class LecteurFlux(private val suivi: SuiviLecture) {
    private val file = LinkedBlockingQueue<FloatArray>()

    @Volatile
    private var termine = false

    @Volatile
    private var arrete = false
    private var piste: AudioTrack? = null
    private val verrou = Any()
    private val fil = Thread(::lire, "lecteur-voix").apply { start() }

    fun ajouter(morceau: FloatArray) {
        if (!arrete && morceau.isNotEmpty()) file.put(morceau)
    }

    /** Plus rien ne viendra : [SuiviLecture.fin] suivra le dernier son. */
    fun terminer() {
        termine = true
    }

    /** Coupe le son tout de suite, depuis n'importe quel fil. */
    fun arreter() {
        arrete = true
        synchronized(verrou) {
            piste?.let {
                runCatching {
                    it.pause()
                    it.flush()
                }
            }
        }
        file.clear()
    }

    private fun ouvrir(): AudioTrack {
        val format = AudioFormat.Builder()
            .setSampleRate(FREQUENCE)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val minimum = AudioTrack.getMinBufferSize(FREQUENCE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val piste = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, FREQUENCE / 5 * Float.SIZE_BYTES))
            .build()
        check(piste.state == AudioTrack.STATE_INITIALIZED) { "lecteur audio indisponible" }
        // Sans cela, Android attend un tampon plein : une phrase courte ne partirait jamais.
        piste.setStartThresholdInFrames(BLOC)
        return piste
    }

    private fun lire() {
        try {
            val p = ouvrir()
            synchronized(verrou) {
                piste = p
                if (!arrete) p.play()
            }
            jouer(p)
        } catch (e: Throwable) {
            if (!arrete) {
                arrete = true
                suivi.echec(e)
            }
        } finally {
            synchronized(verrou) {
                piste?.release()
                piste = null
            }
            file.clear()
        }
    }

    private fun jouer(p: AudioTrack) {
        // Niveau de chaque bloc écrit, avec la position où il finit.
        val niveaux = ArrayDeque<Pair<Long, Float>>()
        var morceau: FloatArray? = null
        var place = 0
        var ecrit = 0L
        var tete = 0L
        var commence = false
        var annonce = 0L
        var bouge = System.nanoTime()
        while (!arrete) {
            // La fin est lue avant la file : un dernier morceau ajouté entre les deux n'est pas perdu.
            val fini = termine
            if (morceau == null) {
                morceau = file.poll()
                place = 0
                if (morceau == null && fini && tete >= ecrit) break
            }
            var pris = 0
            morceau?.let { m ->
                val n = minOf(BLOC, m.size - place)
                pris = p.write(m, place, n, AudioTrack.WRITE_NON_BLOCKING)
                check(pris >= 0) { "écriture audio refusée ($pris)" }
                if (pris > 0) {
                    var somme = 0.0
                    for (i in place until place + pris) somme += m[i] * m[i]
                    ecrit += pris
                    niveaux.addLast(ecrit to niveauDe(somme / pris))
                    place += pris
                }
                if (place >= m.size) morceau = null
            }
            val maintenant = System.nanoTime()
            val position = p.playbackHeadPosition.toLong() and 0xffffffffL
            if (position != tete || ecrit == position) bouge = maintenant
            tete = position
            check(arrete || TimeUnit.NANOSECONDS.toMillis(maintenant - bouge) < BLOCAGE_MS) { "le son n'avance plus" }
            if (tete > 0 && !commence && !arrete) {
                commence = true
                suivi.debut()
            }
            while (niveaux.size > 1 && niveaux.first().first <= tete) niveaux.removeFirst()
            if (commence && !arrete && TimeUnit.NANOSECONDS.toMillis(maintenant - annonce) >= NIVEAU_TOUTES_LES_MS) {
                annonce = maintenant
                suivi.niveau(if (tete < ecrit) niveaux.first().second else 0f)
            }
            if (pris == 0) Thread.sleep(5)
        }
        if (!arrete) {
            if (commence) suivi.niveau(0f)
            suivi.fin()
        }
    }
}

/** Le haut de l'échelle est à un tiers de valeur efficace, ce que la parole atteint rarement. */
internal fun niveauDe(moyenneDesCarres: Double): Float = (kotlin.math.sqrt(moyenneDesCarres) * 3).toFloat().coerceIn(0f, 1f)
