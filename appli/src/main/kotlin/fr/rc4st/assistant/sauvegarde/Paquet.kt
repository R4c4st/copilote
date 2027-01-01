package fr.rc4st.assistant.sauvegarde

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

const val ITERATIONS = 600_000
private const val ITERATIONS_MAX = 5_000_000
const val JOURNAL_MAX = 32 * 1024 * 1024
const val PHRASE_MIN = 12

sealed class SauvegardeRefusee(message: String) : Exception(message) {
    class AutreFichier : SauvegardeRefusee("Ce fichier n'est pas une sauvegarde.")

    class VersionInconnue : SauvegardeRefusee("Cette sauvegarde vient d'une version plus récente. Mets l'application à jour.")

    class Incomplete : SauvegardeRefusee("Ce fichier est incomplet : il a été coupé.")

    class PhraseFausse : SauvegardeRefusee("Phrase incorrecte.")

    class Abimee : SauvegardeRefusee("Cette sauvegarde est abîmée.")
}

class Contenu(val cle: ByteArray, val date: Long, val journal: ByteArray)

fun phraseAssezLongue(phrase: String): Boolean {
    val n = normaliser(phrase)
    return n.codePointCount(0, n.length) >= PHRASE_MIN
}

fun normaliser(phrase: String): String = Normalizer.normalize(phrase, Normalizer.Form.NFC)

/**
 * Le fichier de sauvegarde :
 * en-tête : magie « ASSV », version, sel (16), itérations (4), iv (12), clé des données chiffrée (32 + 16) ;
 * puis date (8), longueur (4), journal tel quel (déjà chiffré), et HMAC-SHA256 (32) de tout ce qui précède.
 */
object Paquet {
    private val MAGIE = "ASSV".toByteArray()
    private const val VERSION: Byte = 1
    private const val SEL = 16
    private const val IV = 12
    private const val CLE = 32
    private const val CLAIR = 4 + 1 + SEL + 4
    const val ENTETE = CLAIR + IV + CLE + 16
    private const val AVANT_JOURNAL = ENTETE + 8 + 4
    private const val SCEAU = 32
    const val TAILLE_MAX = AVANT_JOURNAL + JOURNAL_MAX + SCEAU

    /** L'en-tête : la clé des données emballée par la phrase. Se garde et se réutilise sans la phrase. */
    fun emballer(phrase: String, cle: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        require(cle.size == CLE)
        val alea = SecureRandom()
        val sel = ByteArray(SEL).also(alea::nextBytes)
        val iv = ByteArray(IV).also(alea::nextBytes)
        val clair = ByteBuffer.allocate(CLAIR).put(MAGIE).put(VERSION).put(sel).putInt(iterations).array()
        return clair + iv + chiffreur(Cipher.ENCRYPT_MODE, deriver(phrase, sel, iterations), iv, clair).doFinal(cle)
    }

    fun composer(entete: ByteArray, cle: ByteArray, date: Long, journal: ByteArray): ByteArray {
        require(entete.size == ENTETE)
        require(journal.size <= JOURNAL_MAX) { "Journal trop gros" }
        val corps = ByteBuffer.allocate(AVANT_JOURNAL + journal.size)
            .put(entete).putLong(date).putInt(journal.size).put(journal).array()
        return corps + sceau(cle, corps, corps.size)
    }

    /** Ce qui se vérifie sans la phrase. */
    fun examiner(octets: ByteArray, iterationsMin: Int = ITERATIONS) {
        val debut = minOf(octets.size, MAGIE.size)
        if ((0 until debut).any { octets[it] != MAGIE[it] }) throw SauvegardeRefusee.AutreFichier()
        if (octets.size <= MAGIE.size) throw SauvegardeRefusee.Incomplete()
        if (octets[MAGIE.size] != VERSION) throw SauvegardeRefusee.VersionInconnue()
        if (octets.size < AVANT_JOURNAL + SCEAU) throw SauvegardeRefusee.Incomplete()
        val iterations = ByteBuffer.wrap(octets, CLAIR - 4, 4).int
        if (iterations < iterationsMin || iterations > ITERATIONS_MAX) throw SauvegardeRefusee.Abimee()
        val longueur = ByteBuffer.wrap(octets, ENTETE + 8, 4).int
        if (longueur < 0 || longueur > JOURNAL_MAX) throw SauvegardeRefusee.Abimee()
        val attendue = AVANT_JOURNAL + longueur + SCEAU
        if (octets.size < attendue) throw SauvegardeRefusee.Incomplete()
        if (octets.size > attendue) throw SauvegardeRefusee.Abimee()
    }

    fun ouvrir(octets: ByteArray, phrase: String, iterationsMin: Int = ITERATIONS): Contenu {
        examiner(octets, iterationsMin)
        val lecture = ByteBuffer.wrap(octets)
        val sel = octets.copyOfRange(MAGIE.size + 1, MAGIE.size + 1 + SEL)
        val iterations = lecture.getInt(CLAIR - 4)
        val iv = octets.copyOfRange(CLAIR, CLAIR + IV)
        val cle = try {
            chiffreur(Cipher.DECRYPT_MODE, deriver(phrase, sel, iterations), iv, octets.copyOf(CLAIR))
                .doFinal(octets, CLAIR + IV, CLE + 16)
        } catch (e: AEADBadTagException) {
            throw SauvegardeRefusee.PhraseFausse()
        }
        val fin = octets.size - SCEAU
        if (!MessageDigest.isEqual(sceau(cle, octets, fin), octets.copyOfRange(fin, octets.size))) {
            throw SauvegardeRefusee.Abimee()
        }
        return Contenu(cle, lecture.getLong(ENTETE), octets.copyOfRange(AVANT_JOURNAL, fin))
    }

    /** Reconnaît la clé des données sans la garder. */
    fun empreinte(cle: ByteArray): ByteArray = hmac(cle, "assistant:sauvegarde:empreinte:v1".toByteArray())

    private fun deriver(phrase: String, sel: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(normaliser(phrase).toCharArray(), sel, iterations, CLE * 8)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun chiffreur(mode: Int, cle: ByteArray, iv: ByteArray, aad: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(cle, "AES"), GCMParameterSpec(128, iv))
            updateAAD(aad)
        }

    private fun hmac(cle: ByteArray, donnees: ByteArray, longueur: Int = donnees.size): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(cle, "HmacSHA256"))
            update(donnees, 0, longueur)
            doFinal()
        }

    private fun sceau(cle: ByteArray, donnees: ByteArray, longueur: Int) =
        hmac(hmac(cle, "assistant:sauvegarde:authentification:v1".toByteArray()), donnees, longueur)
}
