package fr.rc4st.assistant.sauvegarde

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/** Ce qu'on garde du couple remplacé. */
enum class Garde {
    RIEN,

    /** De quoi revenir en arrière. */
    AVANT,

    /** Des fichiers illisibles, mis de côté pour de bon. */
    ABIMES,

    /** On revient en arrière : « avant » a servi. */
    CONSOMMER,
}

private val COUPLE = listOf("cle.bin", "journal")

/**
 * Remplace ensemble cle.bin et journal. Le nouveau couple est préparé à part ; tant que le marqueur
 * « pret » n'est pas écrit, une coupure laisse l'ancien ; après, [reprendre] termine le remplacement.
 */
class Remplacement(private val dossier: File, private val etape: (String) -> Unit = {}) {
    private val preparation = File(dossier, "preparation")
    private val attente = File(dossier, "restauration")
    private val avant = File(dossier, "avant")
    private val drapeau = File(dossier, "restaure")

    fun preparer(): File {
        preparation.deleteRecursively()
        if (!preparation.mkdirs()) throw IOException("Préparation impossible")
        return preparation
    }

    val retourPossible get() = COUPLE.all { File(avant, it).exists() }

    val dateAvant: Long? get() = runCatching { File(avant, "date").readText().toLong() }.getOrNull()

    /** Copie le couple gardé dans la préparation. */
    fun preparerAvant(): File {
        val p = preparer()
        COUPLE.forEach { copier(File(avant, it), File(p, it)) }
        return p
    }

    fun oublierAvant() {
        avant.deleteRecursively()
    }

    /** Vrai tant que les suites d'un remplacement (rappels, réglages) restent à faire. */
    val aTerminer get() = drapeau.exists()

    fun termine() {
        drapeau.delete()
    }

    val enCours get() = attente.exists()

    fun valider(garde: Garde, date: Long) {
        reprendre()
        COUPLE.forEach { forcer(File(preparation, it)) }
        etape("préparé")
        renommer(preparation, attente)
        etape("en attente")
        when (garde) {
            Garde.AVANT, Garde.ABIMES -> {
                val copie = File(attente, if (garde == Garde.AVANT) "avant" else "abimes")
                if (!copie.mkdirs()) throw IOException("Copie impossible")
                for (nom in COUPLE) {
                    val source = File(dossier, nom)
                    if (source.exists()) copier(source, File(copie, nom))
                    etape("copie de $nom")
                }
                if (garde == Garde.AVANT) ecrire(File(copie, "date"), date.toString().toByteArray())
                forcerDossier(copie)
            }
            Garde.CONSOMMER -> ecrire(File(attente, "consommer"), ByteArray(0))
            Garde.RIEN -> {}
        }
        etape("copié")
        val temporaire = File(attente, "pret.tmp")
        ecrire(temporaire, ByteArray(0))
        renommer(temporaire, File(attente, "pret"))
        forcerDossier(attente)
        forcerDossier(dossier)
        etape("marqué")
        reprendre()
    }

    /** Termine ou annule un remplacement interrompu. Sans effet s'il n'y en a pas. */
    fun reprendre() {
        if (!attente.exists()) return
        val pret = File(attente, "pret")
        if (!pret.exists()) {
            attente.deleteRecursively()
            return
        }
        val copie = File(attente, "avant")
        if (copie.exists()) {
            avant.deleteRecursively()
            etape("ancien retour effacé")
            renommer(copie, avant)
            etape("retour gardé")
        }
        val abimes = File(attente, "abimes")
        if (abimes.exists()) {
            val libre = generateSequence(1) { it + 1 }.map { File(dossier, "abimes-$it") }.first { !it.exists() }
            renommer(abimes, libre)
            etape("abîmés gardés")
        }
        for (nom in COUPLE) {
            val source = File(attente, nom)
            if (source.exists()) renommer(source, File(dossier, nom))
            etape("$nom remplacé")
        }
        File(dossier, "journal.tmp").delete()
        if (File(attente, "consommer").exists()) avant.deleteRecursively()
        etape("retour consommé")
        drapeau.createNewFile()
        forcerDossier(dossier)
        etape("drapeau")
        if (!pret.delete()) throw IOException("Marqueur impossible à retirer")
        etape("marqueur retiré")
        attente.deleteRecursively()
    }

    private fun renommer(de: File, vers: File) {
        Files.move(de.toPath(), vers.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    private fun copier(de: File, vers: File) = ecrire(vers, de.readBytes())

    private fun ecrire(fichier: File, octets: ByteArray) {
        FileOutputStream(fichier).use {
            it.write(octets)
            it.fd.sync()
        }
    }

    private fun forcer(fichier: File) {
        RandomAccessFile(fichier, "rw").use { it.fd.sync() }
    }

    private fun forcerDossier(d: File) {
        try {
            FileChannel.open(d.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (_: IOException) {
            // Tous les systèmes ne permettent pas de forcer un dossier.
        }
    }
}
