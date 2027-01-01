package fr.rc4st.voix

import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModeleTest {
    @get:Rule
    val temporaire = TemporaryFolder()

    private val contenu = ByteArray(3_000_000) { (it * 31 % 251).toByte() }
    private val demandes = mutableListOf<String>()
    private var reprises = true
    private var coupure = Int.MAX_VALUE
    private val serveur = ServerSocket(0)
    private val fil = thread {
        while (!serveur.isClosed) {
            val client = runCatching { serveur.accept() }.getOrNull() ?: break
            runCatching {
                client.use { c ->
                    val lignes = c.getInputStream().bufferedReader().let { l -> generateSequence { l.readLine() }.takeWhile { it.isNotEmpty() }.toList() }
                    val chemin = lignes.first().split(" ")[1]
                    val debut = lignes.firstOrNull { it.startsWith("Range:", true) }?.substringAfter("bytes=")?.substringBefore("-")?.toInt()
                    demandes += "$chemin ${debut ?: 0}"
                    val sortie = c.getOutputStream()
                    if (chemin == "/depart") {
                        sortie.write("HTTP/1.1 302 Found\r\nLocation: /fichier\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    } else {
                        val de = if (reprises) debut ?: 0 else 0
                        val statut = if (de > 0) "206 Partial Content\r\nContent-Range: bytes $de-${contenu.size - 1}/${contenu.size}" else "200 OK"
                        sortie.write("HTTP/1.1 $statut\r\nContent-Length: ${contenu.size - de}\r\nConnection: close\r\n\r\n".toByteArray())
                        sortie.write(contenu, de, minOf(contenu.size - de, coupure))
                    }
                    sortie.flush()
                }
            }
        }
    }

    @After
    fun fermer() {
        serveur.close()
        fil.join(2_000)
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun fichiers(somme: String = sha(contenu)) =
        listOf(Fichier("essai.bin", "http://127.0.0.1:${serveur.localPort}/depart", contenu.size.toLong(), somme))

    private fun telecharger(dossier: File, fichiers: List<Fichier> = fichiers(), annule: () -> Boolean = { false }, avancement: (Long, Long) -> Unit = { _, _ -> }) =
        Modele.telecharger(dossier, fichiers, avancement, annule, https = false)

    @Test
    fun telechargeVerifieEtSupprime() {
        val dossier = temporaire.newFolder()
        val etapes = mutableListOf<Long>()
        telecharger(dossier) { fait, total -> etapes += fait; assertEquals(contenu.size.toLong(), total) }
        assertArrayEquals(contenu, File(dossier, "essai.bin").readBytes())
        assertTrue(etapes.size > 2 && etapes == etapes.sorted() && etapes.last() == contenu.size.toLong())
        assertTrue(Modele.present(dossier, fichiers()) && Modele.verifier(dossier, fichiers()))
        // Déjà là : plus aucune demande.
        val avant = demandes.size
        telecharger(dossier)
        assertEquals(avant, demandes.size)
        Modele.supprimer(dossier, fichiers())
        assertFalse(Modele.present(dossier, fichiers()))
    }

    @Test
    fun reprendApresAnnulationEtApresCoupure() {
        val dossier = temporaire.newFolder()
        var stop = false
        assertThrows(Annule::class.java) { telecharger(dossier, annule = { stop }) { _, _ -> stop = true } }
        val partiel = File(dossier, "essai.bin.part")
        val garde = partiel.length()
        assertTrue(garde > 0 && garde < contenu.size)
        coupure = 100_000
        assertThrows(IOException::class.java) { telecharger(dossier) }
        coupure = Int.MAX_VALUE
        demandes.clear()
        telecharger(dossier)
        // La reprise est redemandée après la redirection.
        assertTrue(demandes.last().startsWith("/fichier ") && demandes.last().substringAfter(" ").toLong() >= garde)
        assertArrayEquals(contenu, File(dossier, "essai.bin").readBytes())
    }

    @Test
    fun repartDeZeroSiLeServeurIgnoreLaReprise() {
        val dossier = temporaire.newFolder()
        File(dossier, "essai.bin.part").writeBytes(ByteArray(1_000))
        reprises = false
        telecharger(dossier)
        assertArrayEquals(contenu, File(dossier, "essai.bin").readBytes())
    }

    @Test
    fun refuseUnContenuInattendu() {
        val dossier = temporaire.newFolder()
        assertThrows(IOException::class.java) { telecharger(dossier, fichiers(somme = "0".repeat(64))) }
        assertFalse(File(dossier, "essai.bin").exists() || File(dossier, "essai.bin.part").exists())
    }

    @Test
    fun refuseLeHttpSimple() {
        assertThrows(IOException::class.java) {
            Modele.telecharger(temporaire.newFolder(), fichiers(), { _, _ -> }, { false }, https = true)
        }
        assertTrue(demandes.isEmpty())
    }

    @Test
    fun neSortPasDeHuggingFace() {
        for (h in listOf("huggingface.co", "us.aws.cdn.hf.co", "cdn-lfs.huggingface.co")) assertTrue(h, Modele.hoteAdmis(h))
        for (h in listOf("exemple.org", "huggingface.co.exemple.org", "faux-hf.co", "hf.co.exemple.org")) {
            assertFalse(h, Modele.hoteAdmis(h))
        }
    }

    @Test
    fun lesVraisFichiersSontEpingles() {
        for (f in Modele.FICHIERS) {
            assertTrue(f.url.startsWith("https://huggingface.co/kyutai/pocket-tts-without-voice-cloning/resolve/"))
            assertTrue(Regex("/resolve/[0-9a-f]{40}/languages/french/").containsMatchIn(f.url))
            assertEquals(64, f.sha256.length)
        }
        assertEquals(226_846_855L, Modele.FICHIERS.sumOf { it.taille })
    }
}
