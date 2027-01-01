package fr.rc4st.assistant.executeurs

/*
 * LE SEUL CODE RÉSEAU DE L'APPLICATION (vérifié par un test et par la fabrication).
 * Il ne joint que les adresses de maison saisies, en HTTPS, avec la validation du système.
 */
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import java.security.cert.CertificateExpiredException
import java.security.cert.CertificateNotYetValidException
import java.util.Timer
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.concurrent.schedule

/** DOUTE : la demande est partie et la réponse s'est perdue. Les autres : rien n'a eu lieu. */
enum class Souci(val message: String) {
    ADRESSE("Il faut une adresse qui commence par https://."),
    INJOIGNABLE("Maison injoignable."),
    CERTIFICAT_EXPIRE("Le certificat de la maison a expiré."),
    CERTIFICAT("Le certificat de la maison n'est pas reconnu."),
    PAS_HA("Cette adresse n'est pas Home Assistant."),
    JETON("La maison refuse le jeton."),
    REFUS("La maison a refusé la demande."),
    DOUTE("La maison n'a pas répondu."),
}

/** Sans message libre ni cause : rien ne peut y glisser un jeton. */
class PanneMaison(val souci: Souci) : RuntimeException(souci.name)

class Jeton(private val secret: String) {
    internal fun pourEnvoi() = secret

    override fun toString() = "***"

    companion object {
        private val FORME = Regex("[A-Za-z0-9._~+/=-]{20,2000}")

        /** Nul si ce n'est visiblement pas un jeton. */
        fun lire(saisie: String): Jeton? = saisie.trim().takeIf { FORME.matches(it) }?.let(::Jeton)
    }
}

/** « https://hôte[:port] », ou nul. Sans « https:// » saisi, on l'ajoute ; « http:// » est refusé. */
fun adresseMaison(saisie: String): String? {
    val s = saisie.trim()
    if (s.isEmpty() || s.any { it.isWhitespace() || it == '\\' }) return null
    val u = try {
        URI(if ("://" in s) s else "https://$s")
    } catch (e: Exception) {
        return null
    }
    val hote = u.host ?: return null
    if (!u.scheme.equals("https", true) || u.userInfo != null || u.query != null || u.port !in -1..65535) return null
    return "https://" + hote.lowercase() + if (u.port == -1 || u.port == 443) "" else ":${u.port}"
}

interface ServiceMaison {
    /** Vérifie que c'est bien Home Assistant et que le jeton est accepté. */
    fun verifier() {}

    /** Les pièces ; nul si la maison les refuse à ce jeton. */
    fun pieces(): Map<String, String>? = emptyMap()

    /** Le certificat d'une adresse a expiré, même si une autre a répondu. */
    val certificatExpire: Boolean get() = false

    /** Lumières, prises, scènes et thermostats, sans ce qui est interdit. */
    fun etats(): List<Appareil>

    fun appeler(domaine: String, service: String, donnees: Map<String, Any>)
}

private val ID = Regex("(light|switch|scene|climate)\\.[a-z0-9_]{1,120}")

class ClientMaison(
    adresses: List<String>,
    private val jeton: Jeton,
    private val delaiLocal: Int = 1_500,
    private val delai: Int = 6_000,
    private val delaiTotal: Long = 12_000,
    private val tailleMax: Int = 8 * 1024 * 1024,
) : ServiceMaison {
    private val adresses = adresses.map { adresseMaison(it) ?: throw PanneMaison(Souci.ADRESSE) }.distinct()
    private var derniere: String? = null

    override var certificatExpire = false
        private set

    /** Le jeton n'est envoyé qu'à ce qui se présente comme Home Assistant. */
    override fun verifier() {
        val manifeste = objet(requete("GET", "/manifest.json", null, avecJeton = false))
        if (manifeste?.get("name") != "Home Assistant") throw PanneMaison(Souci.PAS_HA)
        if (objet(requete("GET", "/api/", null))?.containsKey("message") != true) throw PanneMaison(Souci.PAS_HA)
    }

    private fun json(texte: String): Any? = try {
        Json.lire(texte)
    } catch (e: Exception) {
        throw PanneMaison(Souci.PAS_HA)
    }

    private fun objet(texte: String) = json(texte) as? Map<*, *>

    override fun etats(): List<Appareil> {
        val liste = json(requete("GET", "/api/states", null)) as? List<*> ?: throw PanneMaison(Souci.PAS_HA)
        return liste.mapNotNull { appareil(it as? Map<*, *> ?: return@mapNotNull null) }
    }

    /** Demande l'accès d'un administrateur : sans lui, pas de pièces. */
    override fun pieces(): Map<String, String>? = try {
        val gabarit = "{% for s in states if s.domain in ['light','switch','scene','climate'] %}" +
            "{{ s.entity_id }}\t{{ area_name(s.entity_id) or '' }}\n{% endfor %}"
        requete("POST", "/api/template", Json.ecrire(mapOf("template" to gabarit)), sansRefusJeton = true)
            .lines().mapNotNull { ligne ->
                val c = ligne.trim().split('\t')
                if (c.size == 2 && ID.matches(c[0])) c[0] to propre(c[1]) else null
            }.toMap()
    } catch (e: PanneMaison) {
        if (e.souci == Souci.REFUS) null else emptyMap()
    }

    override fun appeler(domaine: String, service: String, donnees: Map<String, Any>) {
        requete("POST", "/api/services/$domaine/$service", Json.ecrire(donnees))
    }

    private fun propre(s: String) = s.filter { !it.isISOControl() && Character.getType(it) != Character.FORMAT.toInt() }
        .trim().take(80).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }

    private fun appareil(e: Map<*, *>): Appareil? {
        val id = (e["entity_id"] as? String)?.takeIf { ID.matches(it) } ?: return null
        val a = e["attributes"] as? Map<*, *> ?: emptyMap<String, Any>()
        fun textes(cle: String) = (a[cle] as? List<*>).orEmpty().filterIsInstance<String>().take(500)
        fun nombre(cle: String) = (a[cle] as? Double)?.takeIf { it.isFinite() }
        val nom = (a["friendly_name"] as? String)?.let(::propre)?.takeIf { it.isNotEmpty() } ?: id.substringAfter('.')
        val membres = textes("entity_id")
        if (interdit(id, nom, membres)) return null
        val couleurs = textes("supported_color_modes")
        val prereglages = textes("preset_modes")
        val normalises = prereglages.map { it.lowercase().replace(' ', '_') }
        return Appareil(
            id = id,
            nom = nom,
            etat = (e["state"] as? String).orEmpty().take(40),
            intensite = nombre("brightness")?.let { Math.round(it * 100 / 255).toInt().coerceIn(1, 100) },
            reglable = couleurs.any { it != "onoff" && it != "unknown" },
            membres = membres,
            temperature = nombre("current_temperature"),
            consigne = nombre("temperature"),
            modes = textes("hvac_modes"),
            prereglages = prereglages,
            prereglage = a["preset_mode"] as? String,
            netatmo = "schedule" in normalises && "frost_guard" in normalises,
        )
    }

    private fun gravite(s: Souci) = when (s) {
        Souci.CERTIFICAT_EXPIRE -> 3
        Souci.CERTIFICAT -> 2
        Souci.PAS_HA -> 1
        else -> 0
    }

    private fun souciDe(e: Throwable): Souci {
        val chaine = generateSequence(e) { it.cause }.take(10).toList()
        val expire = chaine.any {
            it is CertificateExpiredException || it is CertificateNotYetValidException ||
                (it is CertPathValidatorException && it.reason == CertPathValidatorException.BasicReason.EXPIRED)
        }
        return when {
            expire -> Souci.CERTIFICAT_EXPIRE
            chaine.any {
                it is CertificateException || it is CertPathValidatorException || it is SSLPeerUnverifiedException ||
                    it.message?.contains("hostname", true) == true
            } -> Souci.CERTIFICAT
            else -> Souci.INJOIGNABLE
        }
    }

    /*
     * On essaie l'adresse suivante tant que rien n'est parti. Une demande qui agit (POST) n'est jamais
     * renvoyée ailleurs une fois partie : sans réponse, c'est un doute, et on relit l'état.
     */
    private fun requete(
        methode: String, chemin: String, corps: String?, avecJeton: Boolean = true, sansRefusJeton: Boolean = false,
    ): String {
        val ordre = listOfNotNull(derniere) + adresses.filter { it != derniere }
        var pire = Souci.INJOIGNABLE
        fun noter(s: Souci) {
            if (s == Souci.CERTIFICAT_EXPIRE) certificatExpire = true
            if (gravite(s) > gravite(pire)) pire = s
        }
        val agit = methode == "POST"
        for (base in ordre) {
            val cx = try {
                URL(base + chemin).openConnection() as HttpsURLConnection
            } catch (e: IOException) {
                continue
            }
            val garde = Timer(true)
            try {
                val court = adresses.size > 1 && base == adresses[0]
                cx.instanceFollowRedirects = false
                cx.useCaches = false
                cx.connectTimeout = if (court) delaiLocal else delai
                cx.readTimeout = delai
                cx.requestMethod = methode
                cx.setRequestProperty("Connection", "close")
                if (avecJeton) cx.setRequestProperty("Authorization", "Bearer " + jeton.pourEnvoi())
                val octets = corps?.toByteArray()
                if (octets != null) {
                    cx.doOutput = true
                    cx.setRequestProperty("Content-Type", "application/json")
                    // En flux : la bibliothèque ne peut pas rejouer la demande d'elle-même.
                    cx.setFixedLengthStreamingMode(octets.size)
                }
                try {
                    cx.connect()
                } catch (e: Exception) {
                    noter(souciDe(e))
                    continue
                }
                val fin = System.nanoTime() + delaiTotal * 1_000_000
                garde.schedule(delaiTotal) { runCatching { cx.disconnect() } }
                val code: Int
                val reponse: String
                try {
                    if (octets != null) cx.outputStream.use { it.write(octets) }
                    code = cx.responseCode
                    reponse = if (code in 200..299) lire(cx, fin) else ""
                } catch (e: PanneMaison) {
                    // Réponse trop grosse ou trop lente.
                    if (agit) throw PanneMaison(Souci.DOUTE)
                    throw e
                } catch (e: Exception) {
                    if (agit) throw PanneMaison(Souci.DOUTE)
                    noter(souciDe(e))
                    continue
                }
                derniere = base
                when {
                    code in 200..299 -> return reponse
                    code == 401 || code == 403 -> throw PanneMaison(if (sansRefusJeton) Souci.REFUS else Souci.JETON)
                    code in 300..399 -> if (agit) throw PanneMaison(Souci.PAS_HA) else noter(Souci.PAS_HA)
                    code >= 500 -> if (agit) throw PanneMaison(Souci.DOUTE) else noter(Souci.INJOIGNABLE)
                    agit -> throw PanneMaison(Souci.REFUS)
                    else -> noter(Souci.PAS_HA)
                }
                derniere = null
            } finally {
                garde.cancel()
                cx.disconnect()
            }
        }
        throw PanneMaison(pire)
    }

    private fun lire(cx: HttpURLConnection, fin: Long): String {
        if (cx.contentLengthLong > tailleMax) throw PanneMaison(Souci.PAS_HA)
        val sortie = ByteArrayOutputStream()
        val tampon = ByteArray(32 * 1024)
        cx.inputStream.use { entree ->
            while (true) {
                val n = entree.read(tampon)
                if (System.nanoTime() > fin) throw PanneMaison(Souci.INJOIGNABLE)
                if (n < 0) break
                if (sortie.size() + n > tailleMax) throw PanneMaison(Souci.PAS_HA)
                sortie.write(tampon, 0, n)
            }
        }
        return sortie.toString("UTF-8")
    }
}
