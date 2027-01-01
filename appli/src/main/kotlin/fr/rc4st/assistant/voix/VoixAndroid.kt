package fr.rc4st.assistant.voix

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.accessibility.AccessibilityManager
import java.util.Locale
import kotlin.math.sqrt

private const val TRANCHE = 33L

fun son(contexte: Context): Son {
    val audio = contexte.getSystemService(AudioManager::class.java)
    return Son(
        sonnerie = audio.ringerMode == AudioManager.RINGER_MODE_NORMAL,
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC),
        lecteurEcran = contexte.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled,
    )
}

/** La synthèse du téléphone, en français et sans réseau. Préparée au premier mot. */
class VoixAndroid(private val contexte: Context) : Synthese {
    private val principal = Handler(Looper.getMainLooper())
    private val audio = contexte.getSystemService(AudioManager::class.java)
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Les autres sons baissent le temps de la phrase. */
    private val priorite = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributs)
        .build()
    private var moteur: TextToSpeech? = null
    private var pret = false
    private var attente: String? = null
    private var suivi: Suivi? = null
    private var numero = 0

    /** Le volume du son fabriqué, par tranches de 33 ms, lu au rythme de la lecture. */
    private val volumes = ArrayList<Float>()
    private var departLecture = 0L
    private val suivre = object : Runnable {
        override fun run() {
            val s = suivi ?: return
            val ms = SystemClock.elapsedRealtime() - departLecture
            // Un moteur qui ne livre pas son son : la bouche garde un rythme simulé.
            s.niveau(if (volumes.isEmpty()) -1f else volumes.getOrElse((ms / TRANCHE).toInt()) { 0f })
            principal.postDelayed(this, TRANCHE)
        }
    }

    override fun dire(texte: String, suivi: Suivi) {
        this.suivi = suivi
        numero++
        volumes.clear()
        principal.removeCallbacks(suivre)
        when {
            pret -> prononcer(texte)
            moteur != null -> attente = texte
            else -> {
                attente = texte
                moteur = TextToSpeech(contexte) { statut -> principal.post { prepare(statut) } }
            }
        }
    }

    override fun taire() {
        suivi = null
        attente = null
        principal.removeCallbacks(suivre)
        runCatching { moteur?.stop() }
        audio.abandonAudioFocusRequest(priorite)
    }

    fun fermer() {
        taire()
        runCatching { moteur?.shutdown() }
        moteur = null
        pret = false
    }

    private fun echouer() {
        val s = suivi
        taire()
        s?.echec()
    }

    private fun prepare(statut: Int) {
        val m = moteur ?: return
        if (statut != TextToSpeech.SUCCESS) {
            // On réessaiera à la prochaine phrase.
            moteur = null
            return echouer()
        }
        m.setAudioAttributes(attributs)
        m.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            private fun pour(id: String?, acte: (Suivi) -> Unit) {
                principal.post { if (id == "$numero") suivi?.let(acte) }
            }

            override fun onStart(utteranceId: String?) = pour(utteranceId) {
                it.commence()
                departLecture = SystemClock.elapsedRealtime()
                suivre.run()
            }

            private var frequence = 0
            private var format = 0
            private var somme = 0.0
            private var pris = 0

            override fun onBeginSynthesis(utteranceId: String?, sampleRateInHz: Int, audioFormat: Int, channelCount: Int) {
                frequence = sampleRateInHz * channelCount
                format = audioFormat
                somme = 0.0
                pris = 0
            }

            override fun onAudioAvailable(utteranceId: String?, audio: ByteArray?) {
                if (audio == null || format != AudioFormat.ENCODING_PCM_16BIT || frequence <= 0) return
                val tranche = (frequence * TRANCHE / 1000).toInt()
                val nouveaux = ArrayList<Float>()
                for (i in 0 until audio.size / 2) {
                    val v = ((audio[2 * i].toInt() and 0xFF) or (audio[2 * i + 1].toInt() shl 8)) / 32768.0
                    somme += v * v
                    if (++pris == tranche) {
                        // La même échelle que la voix Estelle.
                        nouveaux.add((sqrt(somme / pris) * 3).toFloat().coerceIn(0f, 1f))
                        somme = 0.0
                        pris = 0
                    }
                }
                principal.post { if (utteranceId == "$numero") volumes.addAll(nouveaux) }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) =
                pour(utteranceId) { it.mot() }

            override fun onDone(utteranceId: String?) = pour(utteranceId) { it.fini() }

            @Deprecated("Ancienne signature, encore exigée.")
            override fun onError(utteranceId: String?) = pour(utteranceId) { it.echec() }

            override fun onError(utteranceId: String?, errorCode: Int) = pour(utteranceId) { it.echec() }
        })
        pret = true
        attente?.let(::prononcer)
        attente = null
    }

    /** Une voix française installée sur le téléphone, de France de préférence. */
    private fun voixLocale(m: TextToSpeech): Voice? = runCatching {
        m.voices.orEmpty()
            .filter {
                it.locale.language == Locale.FRENCH.language && !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
            }
            .sortedWith(compareBy<Voice> { it.locale.country != "FR" }.thenByDescending { it.quality }.thenBy { it.name })
            .firstOrNull()
    }.getOrNull()

    private fun prononcer(texte: String) {
        val m = moteur ?: return
        val voix = voixLocale(m) ?: return echouer()
        if (m.setVoice(voix) != TextToSpeech.SUCCESS) return echouer()
        if (audio.requestAudioFocus(priorite) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return echouer()
        if (m.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "$numero") != TextToSpeech.SUCCESS) echouer()
    }
}
