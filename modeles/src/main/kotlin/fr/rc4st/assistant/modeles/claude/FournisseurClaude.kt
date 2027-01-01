package fr.rc4st.assistant.modeles.claude

/*
 * TOUT CE QUI EST PROPRE À CLAUDE est ici, et nulle part ailleurs : adresse, en-têtes, format des
 * messages, noms de modèles, tarifs. C'est aussi le seul code réseau de l'IA (vérifié par la fabrication).
 *
 * Format : https://platform.claude.com/docs/en/api/overview, .../build-with-claude/structured-outputs,
 * .../build-with-claude/prompt-caching, .../build-with-claude/effort, .../api/errors.
 */
import fr.rc4st.assistant.modeles.Accord
import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.Cle
import fr.rc4st.assistant.modeles.ConfigRole
import fr.rc4st.assistant.modeles.Configuration
import fr.rc4st.assistant.modeles.DELAI_TOTAL
import fr.rc4st.assistant.modeles.Demande
import fr.rc4st.assistant.modeles.ErreurFournisseur
import fr.rc4st.assistant.modeles.Fournisseur
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.modeles.Reponse
import fr.rc4st.assistant.modeles.Role
import fr.rc4st.assistant.modeles.Sensibilite
import fr.rc4st.assistant.modeles.Tarif
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.ZoneId
import java.util.Timer
import kotlin.concurrent.schedule

const val NOM = "Claude"
const val EDITEUR = "Anthropic"

/** Où la personne obtient sa clé, à lire et non à ouvrir. */
const val OU_LA_CLE = "platform.claude.com"

private const val ADRESSE = "https://api.anthropic.com/v1"
private const val VERSION = "2026-10-21"
private const val RAPIDE = "claude-haiku-5-5"
private const val PROFOND = "claude-sonnet-5-6"

/** Dix dollars par mois, en micro-dollars. */
private const val PLAFOND = 10_000_000L
private const val REPONSE_MAX = 200_000

/** Nul si ce n'est visiblement pas une clé. */
fun lireCle(saisie: String): Cle? =
    saisie.trim().takeIf { Regex("sk-ant-[A-Za-z0-9_-]{20,300}").matches(it) }?.let(::Cle)

class ReponseHttp(val code: Int, val corps: String)

/** Le transport, remplaçable par un faux dans les tests. */
fun interface Transport {
    /** [corps] nul : une lecture. */
    @Throws(IOException::class)
    fun envoyer(adresse: String, entetes: Map<String, String>, corps: String?, delaiMs: Long, annulation: Annulation): ReponseHttp
}

/** HTTPS, certificats vérifiés par le système, aucune redirection, réponse bornée, connexion réutilisée. */
class TransportHttps : Transport {
    override fun envoyer(
        adresse: String,
        entetes: Map<String, String>,
        corps: String?,
        delaiMs: Long,
        annulation: Annulation,
    ): ReponseHttp {
        require(adresse.startsWith("$ADRESSE/"))
        val c = URL(adresse).openConnection() as HttpURLConnection
        var tropLong = false
        // Les délais de la connexion bornent chaque attente, pas le total.
        val garde = Timer(true)
        garde.schedule(delaiMs) {
            tropLong = true
            c.disconnect()
        }
        var entier = false
        try {
            annulation.surAnnulation { Thread { c.disconnect() }.start() }
            c.instanceFollowRedirects = false
            c.connectTimeout = delaiMs.toInt()
            c.readTimeout = delaiMs.toInt()
            entetes.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (corps != null) {
                val octets = corps.toByteArray()
                c.requestMethod = "POST"
                c.doOutput = true
                c.setFixedLengthStreamingMode(octets.size)
                c.outputStream.use { it.write(octets) }
            }
            val code = c.responseCode
            val flux = if (code < 400) c.inputStream else c.errorStream
            val lu = flux?.use(::borne).orEmpty()
            entier = true
            return ReponseHttp(code, lu)
        } catch (e: IOException) {
            if (tropLong) throw SocketTimeoutException()
            throw e
        } finally {
            garde.cancel()
            annulation.surAnnulation(null)
            // Lue en entier, la connexion reste ouverte pour la suivante.
            if (!entier) c.disconnect()
        }
    }

    private fun borne(flux: InputStream): String {
        val sortie = ByteArrayOutputStream()
        val tampon = ByteArray(8_192)
        while (true) {
            val n = flux.read(tampon)
            if (n < 0) break
            sortie.write(tampon, 0, n)
            if (sortie.size() > REPONSE_MAX) throw IOException("trop long")
        }
        return sortie.toString("UTF-8")
    }
}

/** [sansRaisonnement] : le modèle accepte qu'on coupe son raisonnement. */
class FournisseurClaude(
    override val id: String,
    override val modele: String,
    private val cle: Cle,
    private val transport: Transport,
    private val sansRaisonnement: Boolean,
) : Fournisseur {
    private fun entetes() = mapOf(
        "authorization" to "Bearer ${cle.reveler()}",
        "anthropic-version" to VERSION,
        "content-type" to "application/json",
    )

    /** Le corps exact d'une demande, sans la clé. */
    fun corps(d: Demande): String {
        val messages = d.echanges.flatMap {
            listOf(mapOf("role" to "user", "content" to it.dit), mapOf("role" to "assistant", "content" to it.reponse))
        } + mapOf("role" to "user", "content" to d.texte)
        val sortie = linkedMapOf<String, Any>("effort" to "low")
        if (d.schema.isNotEmpty()) sortie["format"] = mapOf("type" to "json_schema", "schema" to Json.lire(d.schema))
        val corps = linkedMapOf<String, Any>("model" to modele, "max_tokens" to d.maxJetonsSortie)
        // Sonnet 5.6 refuse « disabled » : on ne lui envoie rien, l'effort bas suffit.
        if (sansRaisonnement) corps["thinking"] = mapOf("type" to "disabled")
        corps["output_config"] = sortie
        // La consigne ne change pas d'une demande à l'autre : elle reste en cache une heure.
        corps["system"] = listOf(
            mapOf("type" to "text", "text" to d.systeme, "cache_control" to mapOf("type" to "ephemeral", "ttl" to "1h")),
        )
        corps["messages"] = messages
        return Json.ecrire(corps)
    }

    private fun appeler(adresse: String, corps: String?, delaiMs: Long, annulation: Annulation): String {
        val r = try {
            transport.envoyer(adresse, entetes(), corps, delaiMs, annulation)
        } catch (e: SocketTimeoutException) {
            throw ErreurFournisseur.Delai()
        } catch (e: UnknownHostException) {
            throw ErreurFournisseur.Injoignable()
        } catch (e: ConnectException) {
            throw ErreurFournisseur.Injoignable()
        } catch (e: NoRouteToHostException) {
            throw ErreurFournisseur.Injoignable()
        } catch (e: IOException) {
            throw ErreurFournisseur.Panne()
        }
        return when (r.code) {
            200 -> r.corps
            401, 403 -> throw ErreurFournisseur.CleInvalide()
            402, 429 -> throw ErreurFournisseur.Quota()
            else -> throw ErreurFournisseur.Panne()
        }
    }

    override fun demander(d: Demande, delaiMs: Long, surMorceau: ((String) -> Unit)?, annulation: Annulation): Reponse {
        val recu = appeler("$ADRESSE/messages", corps(d), delaiMs, annulation)
        try {
            val r = Json.lire(recu) as Map<*, *>
            when (r["stop_reason"]) {
                "end_turn" -> {}
                "refusal" -> throw ErreurFournisseur.Refus()
                // Coupée ou hors du format : inutilisable.
                else -> throw ErreurFournisseur.Panne()
            }
            val texte = (r["content"] as List<*>).map { it as Map<*, *> }.filter { it["type"] == "text" }
                .joinToString("") { it["text"] as String }
            val usage = r["usage"] as Map<*, *>
            fun n(k: String) = (usage[k] as? Double)?.toLong() ?: 0L
            return Reponse(
                texte, n("input_tokens"), n("cache_read_input_tokens"), n("output_tokens"), n("cache_creation_input_tokens"),
            )
        } catch (e: ErreurFournisseur) {
            throw e
        } catch (e: Exception) {
            throw ErreurFournisseur.Panne()
        }
    }

    override fun prechauffer() {
        runCatching { essayer() }
    }

    /** La liste des modèles : gratuite, et elle refuse une mauvaise clé. */
    override fun essayer() {
        appeler("$ADRESSE/models?limit=1", null, DELAI_TOTAL, Annulation())
    }
}

/** Le rapide puis le profond, dans cet ordre. */
fun fournisseursClaude(cle: Cle, transport: Transport = TransportHttps()): List<Fournisseur> = listOf(
    FournisseurClaude("rapide", RAPIDE, cle, transport, sansRaisonnement = true),
    FournisseurClaude("profond", PROFOND, cle, transport, sansRaisonnement = false),
)

/** Les rôles, les tarifs (micro-dollars par million de jetons, cache d'une heure) et le plafond du mois. */
fun configurationClaude(fuseau: ZoneId) = Configuration(
    roles = mapOf(
        Role.RAPIDE to ConfigRole(listOf("rapide"), DELAI_TOTAL, PLAFOND),
        Role.PROFOND to ConfigRole(listOf("profond"), DELAI_TOTAL, PLAFOND),
    ),
    accords = mapOf(
        "rapide" to Accord(EDITEUR, Sensibilite.PRIVE, Tarif(100_000, 10_000, 500_000, 200_000)),
        "profond" to Accord(EDITEUR, Sensibilite.PRIVE, Tarif(2_000_000, 100_000, 10_000_000, 4_000_000)),
    ),
    plafondGlobal = PLAFOND,
    reserveRapide = 0,
    fuseau = fuseau,
)
