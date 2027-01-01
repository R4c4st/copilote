package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauReel
import java.io.File
import java.time.ZoneId
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Format01Test {
    @get:Rule
    val dossier = TemporaryFolder()

    @Test
    fun `écrire un journal témoin`() = runBlocking {
        val fichier = File(dossier.root, "journal")
        var heure = 1_800_000_000_000L
        val c = CerveauReel(fichier, { ByteArray(32) { 7 } }, { ZoneId.of("Europe/Paris") }, { heure })
        val a = c.noter("Appeler le garage", heure + 3_600_000)
        val b = c.noter("Acheter du pain", null)
        val d = c.noter("Chose à oublier", null)
        heure += 60_000
        c.reporter(a, heure + 7_200_000, "temps")
        c.faire(b)
        c.oublier(d)
        c.fermer()
        println("MESURE temoin " + Base64.getEncoder().encodeToString(fichier.readBytes()))
    }
}
