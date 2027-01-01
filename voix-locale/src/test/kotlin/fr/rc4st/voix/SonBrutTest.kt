package fr.rc4st.voix

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Le son du moteur tel que l'application le reçoit (f32, réglages par défaut), écrit en flottant 32 bits sans aucune
 * conversion : VOIX_BRUT est le dossier de sortie. Les phrases sont dites dans l'ordre, après un seul chargement.
 */
class SonBrutTest {
    @Test
    fun brut() {
        val sortie = System.getenv("VOIX_BRUT").orEmpty()
        val modele = System.getenv("VOIX_MODELE").orEmpty()
        assumeTrue(sortie.isNotEmpty() && modele.isNotEmpty())
        val phrases = File(System.getenv("VOIX_PHRASES")!!).readLines().filter { it.isNotEmpty() }
        MoteurVoix.charger(File(modele)).use { moteur ->
            phrases.forEachIndexed { i, phrase ->
                val son = mutableListOf<Float>()
                moteur.dire(phrase, { pcm -> for (v in pcm) son += v })
                val octets = ByteBuffer.allocate(son.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                for (v in son) octets.putFloat(v)
                File(sortie, "${i + 1}.f32").writeBytes(octets.array())
                println("MESURE brut phrase=${i + 1} echantillons=${son.size} crete=${son.maxOf { kotlin.math.abs(it) }}")
            }
        }
    }
}
