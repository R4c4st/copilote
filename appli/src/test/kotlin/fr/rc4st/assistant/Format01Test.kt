package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauReel
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** `journal-0.1.bin` a été écrit par le code de la version 0.1, clé faite de 32 octets « 7 ». */
class Format01Test {
    @get:Rule
    val dossier = TemporaryFolder()

    @Test
    fun `un journal de la version 0,1 reste lisible`() = runBlocking {
        val origine = javaClass.getResourceAsStream("/journal-0.1.bin")!!.use { it.readBytes() }
        val fichier = File(dossier.root, "journal").apply { writeBytes(origine) }
        val depart = 1_800_000_000_000L
        val c = CerveauReel(fichier, { ByteArray(32) { 7 } }, { ZoneId.of("Europe/Paris") }, { depart + 120_000 })
        assertEquals(1 to 2, c.compter())
        val rappel = c.rappelsAVenir(depart).single()
        assertEquals("Appeler le garage", rappel.titre)
        assertEquals(depart + 60_000 + 7_200_000, rappel.prevue)
        c.fermer()
        println("MESURE journal 0.1 relu : ${origine.size} octets")
    }
}
