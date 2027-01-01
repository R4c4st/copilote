package fr.rc4st.assistant.ecoute

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

fun reconnaissanceSurAppareil(contexte: Context) =
    runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(contexte) }.getOrDefault(false)

fun reconnaissanceDisponible(contexte: Context) =
    reconnaissanceSurAppareil(contexte) || runCatching { SpeechRecognizer.isRecognitionAvailable(contexte) }.getOrDefault(false)

/** À créer et à appeler depuis le fil principal. */
class ReconnaisseurAndroid(contexte: Context, surAppareil: Boolean) : Reconnaisseur {
    private val moteur =
        if (surAppareil && reconnaissanceSurAppareil(contexte)) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(contexte)
        } else {
            SpeechRecognizer.createSpeechRecognizer(contexte)
        }

    private val demande = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE)

    override fun ecouter(auditeur: Auditeur) {
        moteur.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() = auditeur.parle(true)
            override fun onRmsChanged(rmsdB: Float) = auditeur.niveau(((rmsdB + 2) / 12).coerceIn(0f, 1f))
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() = auditeur.parle(false)
            override fun onPartialResults(partialResults: Bundle?) = auditeur.partiel(mots(partialResults))
            override fun onResults(results: Bundle?) = auditeur.resultat(mots(results))
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onError(error: Int) = auditeur.erreur(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Souci.RIEN
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Souci.OCCUPE
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Souci.PERMISSION
                    // Langue absente ou indisponible sur l'appareil (API 31 et suivantes).
                    12, 13 -> Souci.LANGUE
                    else -> Souci.AUTRE
                },
            )
        })
        moteur.startListening(demande)
    }

    private fun mots(b: Bundle?) =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    override fun terminer() = moteur.stopListening()

    override fun fermer() {
        moteur.cancel()
        moteur.destroy()
    }
}
