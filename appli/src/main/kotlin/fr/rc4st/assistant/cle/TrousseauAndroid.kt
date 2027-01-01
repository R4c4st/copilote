package fr.rc4st.assistant.cle

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM dont la clé ne quitte pas l'Android Keystore. Sans authentification : les rappels sonnent verrouillé. */
class TrousseauAndroid(private val alias: String = "emballage") : Emballeur {
    private fun trousseau() = KeyStore.getInstance(FOURNISSEUR).apply { load(null) }

    private fun existante(): SecretKey? = trousseau().getKey(alias, null) as SecretKey?

    private fun nouvelle(): SecretKey {
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, FOURNISSEUR)
        g.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return g.generateKey()
    }

    override fun emballer(clair: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, existante() ?: nouvelle())
        return byteArrayOf(c.iv.size.toByte()) + c.iv + c.doFinal(clair)
    }

    override fun deballer(emballe: ByteArray): ByteArray {
        val cle = existante() ?: throw CleIllisible("La clé d'emballage a disparu.")
        val n = emballe[0].toInt()
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.DECRYPT_MODE, cle, GCMParameterSpec(128, emballe, 1, n))
        return c.doFinal(emballe, 1 + n, emballe.size - 1 - n)
    }

    fun detruire() = trousseau().deleteEntry(alias)

    private companion object {
        const val FOURNISSEUR = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
