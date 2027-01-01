package fr.rc4st.assistant.cerveau

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// L'ordre compte : la plus forte sensibilité est la dernière.
enum class Sensibilite { NORMAL, PRIVE, SANTE }

data class Source(val connecteur: String, val ref: String? = null)

/** Sous ce degré de confiance, un événement ne nourrit aucun sens. */
const val SEUIL_CONFIANCE = 0.7

data class Brouillon(
    val survenu: Long,
    val recu: Long,
    val source: Source,
    val type: String,
    val contenu: Map<String, String>,
    val entites: List<String> = emptyList(),
    val sensibilite: Sensibilite = Sensibilite.NORMAL,
    val confiance: Double = 1.0,
) {
    init {
        require(confiance in 0.0..1.0) { "Confiance hors de [0, 1]" }
    }
}

/** Métadonnées d'un événement, lisibles par le stock. */
data class Enveloppe(
    val id: String,
    val rang: Long,
    val survenu: Long,
    val recu: Long,
    val source: Source,
    val type: String,
    val entites: List<String>,
    val sensibilite: Sensibilite,
    val confiance: Double = 1.0,
)

private fun Enveloppe.enTexte() = mapOf(
    "id" to id, "rang" to "$rang", "survenu" to "$survenu", "recu" to "$recu", "connecteur" to source.connecteur,
    "ref" to source.ref.orEmpty(), "type" to type, "sensibilite" to sensibilite.name,
    "confiance" to "$confiance",
) + entites.withIndex().associate { "entite.${it.index}" to it.value }

/** [contenu] null : l'événement a été oublié. */
data class Evenement(
    val id: String,
    val rang: Long,
    val survenu: Long,
    val recu: Long,
    val source: Source,
    val type: String,
    val entites: List<String>,
    val sensibilite: Sensibilite,
    val contenu: Map<String, String>?,
    val confiance: Double = 1.0,
)

class Ligne(val enveloppe: Enveloppe, val chiffre: ByteArray?)

interface Stock {
    fun ajouter(enveloppe: Enveloppe, chiffre: ByteArray?)

    /** Dans l'ordre d'ajout. */
    fun lireTout(): List<Ligne>

    /** Détruit le contenu chiffré et vide les entités de l'enveloppe. */
    fun effacerContenu(id: String)

    /** Idem pour plusieurs ; un stock sur disque le fait en une seule réécriture. */
    fun effacerContenus(ids: Collection<String>) = ids.forEach(::effacerContenu)

    fun fermer() {}
}

class StockMemoire : Stock {
    private val enveloppes = LinkedHashMap<String, Enveloppe>()
    private val contenus = HashMap<String, ByteArray>()

    override fun ajouter(enveloppe: Enveloppe, chiffre: ByteArray?) {
        require(enveloppe.id !in enveloppes) { "Identifiant déjà pris : ${enveloppe.id}" }
        enveloppes[enveloppe.id] = enveloppe.copy(entites = enveloppe.entites.toList())
        if (chiffre != null) contenus[enveloppe.id] = chiffre.copyOf()
    }

    override fun lireTout() = enveloppes.values.map { Ligne(it, contenus[it.id]?.copyOf()) }

    override fun effacerContenu(id: String) {
        val e = enveloppes[id] ?: return
        contenus.remove(id)?.fill(0)
        enveloppes[id] = e.copy(entites = emptyList())
    }
}

class ContenuIllisible(val id: String, cause: Throwable) :
    RuntimeException("Contenu illisible pour l'événement $id", cause)

class Coffre(cle: ByteArray) {
    private val cleSecrete: SecretKeySpec
    private val alea = SecureRandom()

    init {
        require(cle.size == 32) { "La clé doit faire 32 octets" }
        cleSecrete = SecretKeySpec(cle.copyOf(), "AES")
    }

    /** Repère stable d'une référence externe : reconnaît un doublon sans garder la référence, même après un oubli. */
    fun empreinte(s: Source): Source = s.ref?.let { ref ->
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(cleSecrete.encoded, "HmacSHA256")) }
        val octets = mac.doFinal(encoder(mapOf("reference" to s.connecteur, "valeur" to ref)))
        s.copy(ref = octets.joinToString("") { "%02x".format(it) })
    } ?: s

    fun sceller(env: Enveloppe, contenu: Map<String, String>): ByteArray {
        val iv = ByteArray(IV).also(alea::nextBytes)
        return iv + chiffreur(Cipher.ENCRYPT_MODE, env, iv).doFinal(encoder(contenu))
    }

    fun ouvrir(env: Enveloppe, scelle: ByteArray): Map<String, String> = try {
        val iv = scelle.copyOfRange(0, IV)
        decoder(chiffreur(Cipher.DECRYPT_MODE, env, iv).doFinal(scelle, IV, scelle.size - IV))
    } catch (e: Exception) {
        throw ContenuIllisible(env.id, e)
    }

    /** L'enveloppe est liée au contenu : modifier un type, une date ou une source rend l'événement illisible. */
    private fun chiffreur(mode: Int, env: Enveloppe, iv: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, cleSecrete, GCMParameterSpec(128, iv))
        updateAAD(encoder(env.enTexte()))
    }

    private fun encoder(contenu: Map<String, String>): ByteArray {
        val octets = ByteArrayOutputStream()
        DataOutputStream(octets).use { s ->
            s.writeInt(contenu.size)
            for (texte in contenu.flatMap { listOf(it.key, it.value) }) {
                // L'encodeur strict refuse un texte mal formé au lieu de l'altérer.
                val tampon = try {
                    Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(texte))
                } catch (e: CharacterCodingException) {
                    throw IllegalArgumentException("Texte mal formé", e)
                }
                s.writeInt(tampon.remaining())
                s.write(tampon.array(), 0, tampon.remaining())
            }
        }
        return octets.toByteArray()
    }

    private fun decoder(clair: ByteArray): Map<String, String> {
        val s = DataInputStream(clair.inputStream())
        fun texte() = String(ByteArray(s.readInt()).also(s::readFully), Charsets.UTF_8)
        val contenu = LinkedHashMap<String, String>()
        repeat(s.readInt()) {
            val cle = texte()
            contenu[cle] = texte()
        }
        check(s.read() == -1) { "Octets en trop" }
        return contenu
    }

    private companion object {
        const val IV = 12
    }
}

const val TYPE_OUBLI = "oubli"

/**
 * Garde en mémoire les événements déchiffrés : il doit être le seul à écrire dans son stock.
 * [fermer] vide cette mémoire ; le journal ne sert plus ensuite.
 */
class Journal(private val stock: Stock, private val coffre: Coffre) {
    private class Cache {
        val evenements = ArrayList<Evenement>()
        val positions = HashMap<String, Int>()
        val sources = HashMap<Source, Int>()

        fun ajouter(e: Evenement) {
            positions[e.id] = evenements.size
            if (e.source.ref != null) sources.putIfAbsent(e.source, evenements.size)
            evenements.add(e)
        }
    }

    private var cache: Cache? = null
    private var ferme = false

    private fun charge(): Cache {
        check(!ferme) { "Journal fermé" }
        return cache ?: Cache().also { c ->
            stock.lireTout().forEach { c.ajouter(ouvrir(it)) }
            cache = c
        }
    }

    @Synchronized
    fun lireTout(): List<Evenement> = charge().evenements.toList()

    /** Réservé à [Coeur]. Idempotent sur (connecteur, ref) quand ref est renseignée. */
    @Synchronized
    internal fun ajouter(b: Brouillon): Evenement {
        val c = charge()
        val source = coffre.empreinte(b.source)
        if (source.ref != null) c.sources[source]?.let { return c.evenements[it] }
        val rang = c.evenements.size + 1L
        val env = Enveloppe("e$rang", rang, b.survenu, b.recu, source, b.type, b.entites.toList(), b.sensibilite, b.confiance)
        val chiffre = coffre.sceller(env, b.contenu)
        stock.ajouter(env, chiffre)
        return ouvrir(Ligne(env, chiffre)).also(c::ajouter)
    }

    /** Réservé à [Coeur]. Sans effet sur un événement déjà oublié. */
    @Synchronized
    internal fun oublier(ids: Collection<String>, at: Long) {
        val c = charge()
        val cibles = ids.distinct().map { id ->
            val position = requireNotNull(c.positions[id]) { "Événement inconnu : $id" }
            require(c.evenements[position].type != TYPE_OUBLI) { "Un oubli ne s'oublie pas" }
            position
        }.filter { c.evenements[it].contenu != null }
        if (cibles.isEmpty()) return
        val effaces = cibles.map { c.evenements[it].id }
        try {
            stock.effacerContenus(effaces)
        } catch (e: Throwable) {
            cache = null // On ne sait plus ce qui a été effacé : on relira.
            throw e
        }
        for (i in cibles) c.evenements[i] = c.evenements[i].copy(contenu = null, entites = emptyList())
        for (id in effaces) ajouter(Brouillon(at, at, Source("coeur"), TYPE_OUBLI, mapOf("id" to id)))
    }

    @Synchronized
    fun fermer() {
        if (ferme) return
        ferme = true
        cache = null
        stock.fermer()
    }

    private fun ouvrir(l: Ligne): Evenement = with(l.enveloppe) {
        val contenu = l.chiffre?.let { java.util.Collections.unmodifiableMap(coffre.ouvrir(l.enveloppe, it)) }
        val liees = java.util.Collections.unmodifiableList(entites.toList())
        Evenement(id, rang, survenu, recu, source, type, liees, sensibilite, contenu, confiance)
    }
}
