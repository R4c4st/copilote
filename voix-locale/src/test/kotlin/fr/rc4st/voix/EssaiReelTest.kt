package fr.rc4st.voix

import java.io.DataOutputStream
import java.io.File
import kotlin.concurrent.thread
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Le vrai modèle, de bout en bout : écrit des WAV, mesure le premier son, la vitesse, la mémoire
 * et l'arrêt. Demande la bibliothèque locale, VOIX_MODELE et VOIX_SORTIE ; VOIX_INT8=0 pour f32.
 */
class EssaiReelTest {
    private val sortie = File(System.getenv("VOIX_SORTIE").orEmpty())
    private val int8 = System.getenv("VOIX_INT8") != "0"
    private val nom = System.getenv("VOIX_NOM") ?: if (int8) "moteur-int8" else "moteur-f32"

    private fun memoire(cle: String) = File("/proc/self/status").readLines()
        .first { it.startsWith(cle) }.filter(Char::isDigit).toLong() / 1024

    private fun dire(moteur: MoteurVoix, phrase: String, fichier: String): Triple<Double, Double, Double> {
        val son = mutableListOf<Float>()
        var premier = 0.0
        val depart = System.nanoTime()
        moteur.dire(phrase, { pcm ->
            if (son.isEmpty()) premier = (System.nanoTime() - depart) / 1e6
            for (v in pcm) son += v
        })
        val calcul = (System.nanoTime() - depart) / 1e9
        assertTrue("rien n'a été dit", son.size > 12_000 && son.any { kotlin.math.abs(it) > 0.05f })
        ecrireWav(File(sortie, fichier), son)
        return Triple(premier, son.size / 24_000.0, calcul)
    }

    @Test
    fun boutEnBout() {
        val modele = System.getenv("VOIX_MODELE").orEmpty()
        assumeTrue(modele.isNotEmpty() && System.getenv("VOIX_SORTIE") != null)
        val phrases = File(System.getenv("VOIX_PHRASES")!!).readLines().filter { it.isNotEmpty() }
        val avant = memoire("VmRSS")
        var depart = System.nanoTime()
        val moteur = MoteurVoix.charger(File(modele), int8 = int8)
        println("MESURE $nom charge=${(System.nanoTime() - depart) / 1_000_000}ms memoire=+${memoire("VmRSS") - avant}Mo")
        phrases.forEachIndexed { i, phrase ->
            val (premier, duree, calcul) = dire(moteur, phrase, "$nom-${i + 1}.wav")
            println("MESURE $nom phrase=${i + 1} premier=%.0fms duree=%.2fs calcul=%.2fs vitesse=%.2fx".format(premier, duree, calcul, duree / calcul))
        }
        println("MESURE $nom memoire=+${memoire("VmRSS") - avant}Mo crete=+${memoire("VmHWM") - avant}Mo (JVM comprise avant: ${avant}Mo)")

        // Arrêt demandé d'un autre fil, en pleine phrase.
        val longue = phrases.joinToString(" ")
        val annulation = Annulation()
        var demande = 0L
        var morceaux = 0
        moteur.dire(longue, {
            if (++morceaux == 1) thread {
                Thread.sleep(50)
                demande = System.nanoTime()
                annulation.annuler()
            }
        }, annulation)
        val arret = (System.nanoTime() - demande) / 1e6
        assertTrue("arrêt trop lent : $arret ms", demande > 0 && arret < 1_000)
        println("MESURE $nom arret_du_calcul=%.0fms".format(arret))
        // Le moteur sert encore après un arrêt.
        dire(moteur, phrases[0], "$nom-apres-arret.wav")
        File(sortie, "$nom-apres-arret.wav").delete()

        depart = System.nanoTime()
        moteur.fermer()
        println("MESURE $nom ferme=${(System.nanoTime() - depart) / 1_000_000}ms memoire=+${memoire("VmRSS") - avant}Mo")

        // Sans bruit (température 0), à comparer échantillon par échantillon à la référence.
        MoteurVoix.charger(File(modele), int8 = int8, temperature = 0f).use { froid ->
            phrases.forEachIndexed { i, phrase -> dire(froid, phrase, "$nom-t0-${i + 1}.wav") }
        }
    }

    private fun ecrireWav(fichier: File, son: List<Float>) {
        DataOutputStream(fichier.outputStream().buffered()).use { s ->
            fun entier(v: Int) = s.writeInt(Integer.reverseBytes(v))
            fun court(v: Int) = s.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            s.writeBytes("RIFF"); entier(36 + son.size * 2); s.writeBytes("WAVEfmt ")
            entier(16); court(1); court(1); entier(24_000); entier(48_000); court(2); court(16)
            s.writeBytes("data"); entier(son.size * 2)
            for (v in son) court((v.coerceIn(-1f, 1f) * 32767).toInt())
        }
    }
}
