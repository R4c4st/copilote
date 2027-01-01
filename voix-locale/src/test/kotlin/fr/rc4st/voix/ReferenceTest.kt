package fr.rc4st.voix

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Jetons et préparation du texte contre la référence, sur 30 phrases. Demande la bibliothèque
 * locale, VOIX_MODELE (dossier avec `tokenizer.json`) et VOIX_SORTIE (avec `jetons.tsv`, écrit
 * par `outils/jetons_reference.py`).
 */
class ReferenceTest {
    @Test
    fun memeDecoupageQueLaReference() {
        val modele = System.getenv("VOIX_MODELE").orEmpty()
        val attendu = File(System.getenv("VOIX_SORTIE").orEmpty(), "jetons.tsv")
        assumeTrue(modele.isNotEmpty() && attendu.isFile)
        val jetons = File(modele, "tokenizer.json").path
        val lignes = attendu.readLines().filter { it.isNotEmpty() }
        assertEquals(30, lignes.size)
        for (ligne in lignes) {
            val (phrase, ids, morceaux) = ligne.split("\t")
            assertArrayEquals(phrase, ids.split(",").map { it.toInt() }.toIntArray(), Natif.jetons(jetons, phrase))
            assertEquals(phrase, morceaux.split("¦"), Natif.morceaux(jetons, phrase).toList())
        }
        println("MESURE jetons et morceaux identiques sur ${lignes.size} phrases")
    }
}
