package fr.rc4st.assistant.cerveau

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val MAGIE = "NSTR".toByteArray()
private const val VERSION: Byte = 1
private const val IV = 12
private const val TAG = 16
private const val SCEAU = 8
private const val TETE = 4 + SCEAU

class FichierCorrompu(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * Stock sur un seul fichier, chiffré en entier : aucune métadonnée n'y est lisible.
 *
 * En-tête : magie, version, témoin de clé (16 octets). Puis, par enregistrement :
 * [longueur][sceau de la longueur][iv][chiffré], la position de l'enregistrement étant authentifiée.
 * Déplacer, insérer ou retirer un enregistrement est donc détecté, SAUF une suppression en fin de fichier
 * (ou le retour à une ancienne copie) : rien dans le fichier seul ne permet de le voir.
 * Le sceau distingue une longueur abîmée (erreur) d'une écriture coupée (réparée).
 */
class StockFichier(fichier: File, cle: ByteArray) : Stock {
    private val fichier = fichier.absoluteFile
    private val temporaire = File(this.fichier.path + ".tmp")
    private val secret: SecretKeySpec
    private val alea = SecureRandom()
    private val lignes = LinkedHashMap<String, Ligne>()
    private val chemin: String
    private val verrouFichier: FileChannel
    private val verrou: FileLock
    private var canal: FileChannel? = null

    /** Vrai si une écriture coupée a été retirée de la fin du fichier à l'ouverture. */
    var reparation: Boolean = false
        private set

    init {
        require(cle.size == 32) { "La clé doit faire 32 octets" }
        secret = SecretKeySpec(hmac(SecretKeySpec(cle.copyOf(), "HmacSHA256"), "assistant:stock-fichier:v1".toByteArray()), "AES")
        chemin = this.fichier.canonicalPath
        // Fermer un second canal sur le même fichier lâcherait le verrou du premier : on refuse avant d'ouvrir.
        synchronized(ouverts) { check(ouverts.add(chemin)) { "Fichier déjà ouvert : $chemin" } }
        var canalVerrou: FileChannel? = null
        try {
            canalVerrou = RandomAccessFile(File(this.fichier.path + ".verrou"), "rw").channel
            verrou = checkNotNull(canalVerrou.tryLock()) { "Fichier déjà ouvert ailleurs : $chemin" }
            verrouFichier = canalVerrou
            charger()
        } catch (e: Throwable) {
            canal?.close()
            canalVerrou?.close()
            synchronized(ouverts) { ouverts.remove(chemin) }
            throw e
        }
    }

    private fun enTete() = MAGIE + VERSION + hmac(secret, "temoin".toByteArray()).copyOf(16)

    private fun charger() {
        val octets = if (fichier.exists()) fichier.readBytes() else ByteArray(0)
        val tete = enTete()
        // Fichier neuf, ou coupé pendant sa création : il ne contient encore aucune donnée.
        val neuf = octets.size < tete.size && octets.indices.all { octets[it] == tete[it] }
        if (!neuf) {
            if (octets.size < tete.size || !octets.copyOf(MAGIE.size).contentEquals(MAGIE)) {
                throw FichierCorrompu("Ce n'est pas un stock : $chemin")
            }
            if (octets[MAGIE.size] != VERSION) throw FichierCorrompu("Version de stock inconnue")
            if (!MessageDigest.isEqual(octets.copyOf(tete.size), tete)) throw FichierCorrompu("Mauvaise clé, ou en-tête abîmé")
        }
        var fin = if (neuf) 0 else tete.size
        var position = 0L
        while (!neuf && fin < octets.size) {
            val reste = octets.size - fin
            // Certains systèmes allongent le fichier avant d'écrire : une queue de zéros est une écriture coupée.
            if (reste < TETE || (fin until octets.size).all { octets[it] == 0.toByte() }) break
            val longueur = ByteBuffer.wrap(octets, fin, 4).int
            if (!MessageDigest.isEqual(sceau(position, longueur), octets.copyOfRange(fin + 4, fin + TETE)) ||
                longueur < IV + TAG
            ) {
                throw FichierCorrompu("Enregistrement $position abîmé ou déplacé")
            }
            if (longueur > reste - TETE) break
            val ligne = ouvrir(position, octets.copyOfRange(fin + TETE, fin + TETE + longueur))
            if (lignes.put(ligne.enveloppe.id, ligne) != null) throw FichierCorrompu("Identifiant répété")
            fin += TETE + longueur
            position++
        }
        // La clé et le contenu sont bons : on peut maintenant toucher aux fichiers.
        Files.deleteIfExists(temporaire.toPath())
        val c = RandomAccessFile(fichier, "rw").channel
        canal = c
        if (neuf) {
            c.truncate(0)
            ecrire(c, tete, 0)
        } else if (fin < octets.size) {
            c.truncate(fin.toLong())
            c.force(true)
            reparation = true
        }
    }

    private fun ecrire(c: FileChannel, octets: ByteArray, position: Long) {
        val tampon = ByteBuffer.wrap(octets)
        var ou = position
        while (tampon.hasRemaining()) ou += c.write(tampon, ou)
        c.force(true)
    }

    private fun ouvert() = checkNotNull(canal) { "Stock fermé" }

    @Synchronized
    override fun ajouter(enveloppe: Enveloppe, chiffre: ByteArray?) {
        val c = ouvert()
        require(enveloppe.id !in lignes) { "Identifiant déjà pris : ${enveloppe.id}" }
        val ligne = Ligne(enveloppe.copy(entites = enveloppe.entites.toList()), chiffre?.copyOf())
        val avant = c.size()
        try {
            ecrire(c, sceller(lignes.size.toLong(), ligne), avant)
        } catch (e: IOException) {
            // Si même le retour en arrière échoue, plus rien ne doit être écrit derrière le morceau.
            try {
                c.truncate(avant)
            } catch (autre: IOException) {
                e.addSuppressed(autre)
                fermer()
            }
            throw e
        }
        lignes[enveloppe.id] = ligne
    }

    @Synchronized
    override fun lireTout(): List<Ligne> {
        ouvert()
        return lignes.values.map { Ligne(it.enveloppe, it.chiffre?.copyOf()) }
    }

    override fun effacerContenu(id: String) = effacerContenus(listOf(id))

    @Synchronized
    override fun effacerContenus(ids: Collection<String>) {
        ouvert()
        val cibles = ids.filter { it in lignes }.toSet()
        if (cibles.isEmpty()) return
        val nouvelles = lignes.values.map {
            if (it.enveloppe.id in cibles) Ligne(it.enveloppe.copy(entites = emptyList()), null) else it
        }
        val octets = ByteArrayOutputStream()
        octets.write(enTete())
        nouvelles.forEachIndexed { i, l -> octets.write(sceller(i.toLong(), l)) }
        try {
            RandomAccessFile(temporaire, "rw").use {
                it.channel.truncate(0)
                ecrire(it.channel, octets.toByteArray(), 0)
            }
            Files.move(
                temporaire.toPath(), fichier.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: IOException) {
            temporaire.delete()
            throw e
        }
        // L'ancien canal vise encore l'ancien fichier.
        canal?.close()
        canal = null
        for (l in nouvelles) lignes[l.enveloppe.id] = l
        canal = RandomAccessFile(fichier, "rw").channel
        try {
            FileChannel.open(fichier.parentFile.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (_: IOException) {
            // Tous les systèmes ne permettent pas de forcer un dossier.
        }
    }

    @Synchronized
    override fun fermer() {
        if (!verrouFichier.isOpen) return
        canal?.close()
        canal = null
        lignes.clear()
        verrou.release()
        verrouFichier.close()
        synchronized(ouverts) { ouverts.remove(chemin) }
    }

    private fun sceau(position: Long, longueur: Int) =
        hmac(secret, ByteBuffer.allocate(13).put(1.toByte()).putLong(position).putInt(longueur).array()).copyOf(SCEAU)

    private fun chiffreur(mode: Int, position: Long, iv: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, secret, GCMParameterSpec(TAG * 8, iv))
        updateAAD(ByteBuffer.allocate(8).putLong(position).array())
    }

    private fun sceller(position: Long, ligne: Ligne): ByteArray {
        val clair = ByteArrayOutputStream()
        DataOutputStream(clair).use { s ->
            fun octets(b: ByteArray) {
                s.writeInt(b.size)
                s.write(b)
            }
            fun texte(t: String) = octets(t.toByteArray(Charsets.UTF_8))
            val e = ligne.enveloppe
            texte(e.id)
            s.writeLong(e.rang)
            s.writeLong(e.survenu)
            s.writeLong(e.recu)
            texte(e.source.connecteur)
            s.writeBoolean(e.source.ref != null)
            e.source.ref?.let(::texte)
            texte(e.type)
            s.writeInt(e.entites.size)
            e.entites.forEach(::texte)
            texte(e.sensibilite.name)
            s.writeDouble(e.confiance)
            s.writeBoolean(ligne.chiffre != null)
            ligne.chiffre?.let(::octets)
        }
        val iv = ByteArray(IV).also(alea::nextBytes)
        val corps = iv + chiffreur(Cipher.ENCRYPT_MODE, position, iv).doFinal(clair.toByteArray())
        return ByteBuffer.allocate(TETE + corps.size).putInt(corps.size).put(sceau(position, corps.size)).put(corps).array()
    }

    private fun ouvrir(position: Long, corps: ByteArray): Ligne = try {
        val clair = chiffreur(Cipher.DECRYPT_MODE, position, corps.copyOf(IV)).doFinal(corps, IV, corps.size - IV)
        val s = DataInputStream(clair.inputStream())
        fun octets() = ByteArray(s.readInt()).also(s::readFully)
        fun texte() = String(octets(), Charsets.UTF_8)
        val id = texte()
        val rang = s.readLong()
        val survenu = s.readLong()
        val recu = s.readLong()
        val connecteur = texte()
        val ref = if (s.readBoolean()) texte() else null
        val type = texte()
        val entites = List(s.readInt()) { texte() }
        val sensibilite = Sensibilite.valueOf(texte())
        val env = Enveloppe(id, rang, survenu, recu, Source(connecteur, ref), type, entites, sensibilite, s.readDouble())
        Ligne(env, if (s.readBoolean()) octets() else null)
    } catch (e: Exception) {
        throw FichierCorrompu("Enregistrement $position illisible", e)
    }

    private companion object {
        val ouverts = HashSet<String>()

        fun hmac(cle: SecretKeySpec, donnees: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(cle.encoded, "HmacSHA256")) }.doFinal(donnees)
    }
}
