package fr.rc4st.assistant.cle

import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom

class CleIllisible(message: String, cause: Throwable? = null) : Exception(message, cause)

interface Emballeur {
    fun emballer(clair: ByteArray): ByteArray

    fun deballer(emballe: ByteArray): ByteArray
}

/**
 * La clé des données : 32 octets tirés une seule fois, rangés emballés dans filesDir.
 * Une clé illisible ou disparue n'est jamais remplacée : les données seraient perdues.
 */
class CleLocale(dossier: File, private val emballeur: Emballeur) {
    private val fichier = File(dossier, "cle.bin")

    fun obtenir(donneesPresentes: Boolean = false): ByteArray = synchronized(VERROU) {
        when {
            fichier.exists() -> lire()
            donneesPresentes -> throw CleIllisible("La clé de tes données a disparu.")
            else -> creer()
        }
    }

    private fun lire(): ByteArray {
        val cle = try {
            emballeur.deballer(fichier.readBytes())
        } catch (e: Exception) {
            throw CleIllisible("La clé de ce téléphone ne peut plus être lue.", e)
        }
        if (cle.size != TAILLE) throw CleIllisible("La clé enregistrée est abîmée.")
        return cle
    }

    private fun creer(): ByteArray {
        val cle = ByteArray(TAILLE).also { SecureRandom().nextBytes(it) }
        val temporaire = File(fichier.path + ".tmp")
        FileOutputStream(temporaire).use {
            it.write(emballeur.emballer(cle))
            it.fd.sync()
        }
        if (!temporaire.renameTo(fichier)) throw CleIllisible("La clé n'a pas pu être enregistrée.")
        return cle
    }

    private companion object {
        const val TAILLE = 32
        val VERROU = Any()
    }
}
