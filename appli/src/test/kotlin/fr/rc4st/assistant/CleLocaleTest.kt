package fr.rc4st.assistant

import fr.rc4st.assistant.cle.CleIllisible
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.Emballeur
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CleLocaleTest {
    @get:Rule
    val dossier = TemporaryFolder()

    private class Faux(var casse: Boolean = false) : Emballeur {
        override fun emballer(clair: ByteArray) = clair.reversedArray()

        override fun deballer(emballe: ByteArray): ByteArray {
            check(!casse) { "trousseau perdu" }
            return emballe.reversedArray()
        }
    }

    @Test
    fun `la clé est stable`() {
        val premiere = CleLocale(dossier.root, Faux()).obtenir()
        assertArrayEquals(premiere, CleLocale(dossier.root, Faux()).obtenir(donneesPresentes = true))
    }

    @Test
    fun `illisible, elle n'est jamais remplacée`() {
        CleLocale(dossier.root, Faux()).obtenir()
        val fichier = File(dossier.root, "cle.bin")
        val avant = fichier.readBytes()
        assertTrue(runCatching { CleLocale(dossier.root, Faux(casse = true)).obtenir() }.exceptionOrNull() is CleIllisible)
        assertArrayEquals(avant, fichier.readBytes())
    }

    @Test
    fun `disparue avec des données, elle n'est pas recréée`() {
        val erreur = runCatching { CleLocale(dossier.root, Faux()).obtenir(donneesPresentes = true) }.exceptionOrNull()
        assertTrue(erreur is CleIllisible)
        assertTrue(!File(dossier.root, "cle.bin").exists())
    }
}
