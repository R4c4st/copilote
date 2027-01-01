package fr.rc4st.assistant.voix

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.accessibility.AccessibilityManager
import java.util.Locale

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
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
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

    override fun dire(texte: String, suivi: Suivi) {
        this.suivi = suivi
        numero++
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

            override fun onStart(utteranceId: String?) = pour(utteranceId) { it.commence() }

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
