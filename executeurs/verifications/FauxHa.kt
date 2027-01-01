package fr.rc4st.assistant.executeurs

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** Une maison inventée, en mémoire : la même pour le faux service et le faux serveur. */
class MaisonInventee {
    val etats = LinkedHashMap<String, MutableMap<String, Any?>>()

    fun poser(id: String, etat: String, vararg attributs: Pair<String, Any?>) {
        etats[id] = mutableMapOf("entity_id" to id, "state" to etat, "attributes" to mutableMapOf(*attributs))
    }

    init {
        poser("light.salon", "off", "friendly_name" to "Lampe du salon", "supported_color_modes" to listOf("brightness"))
        poser("light.cuisine", "on", "friendly_name" to "Plafonnier", "supported_color_modes" to listOf("onoff"))
        poser("light.bureau", "off", "friendly_name" to "Bureau")
        poser("switch.bouilloire", "on", "friendly_name" to "Bouilloire")
        poser("switch.porte", "off", "friendly_name" to "Porte d'entrée")
        poser("input_boolean.invite", "on", "friendly_name" to "Mode invité")
        poser("lock.entree", "locked", "friendly_name" to "Serrure")
        poser("cover.volet", "open", "friendly_name" to "Volet")
        poser("scene.lecture", "2027-01-01T20:00:00", "friendly_name" to "Lecture", "entity_id" to listOf("light.salon"))
        poser("scene.depart", "unknown", "friendly_name" to "Départ", "entity_id" to listOf("light.salon", "lock.entree"))
        poser(
            "climate.salon", "auto", "friendly_name" to "Thermostat salon", "current_temperature" to 18.5,
            "temperature" to 19.0, "hvac_modes" to listOf("auto", "heat", "off"),
            "preset_modes" to listOf("away", "boost", "frost_guard", "schedule"), "preset_mode" to "schedule",
        )
        poser(
            "climate.atelier", "heat", "friendly_name" to "Atelier", "current_temperature" to 15.0,
            "temperature" to 18.0, "hvac_modes" to listOf("auto", "heat", "off"),
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun attributs(id: String) = etats.getValue(id)["attributes"] as MutableMap<String, Any?>

    fun etat(id: String) = etats.getValue(id)["state"] as String

    private var lancements = 0

    fun appliquer(domaine: String, service: String, d: Map<*, *>) {
        val ids = d["entity_id"].let { if (it is List<*>) it.map { x -> x as String } else listOf(it as String) }
        for (id in ids) {
            val e = etats.getValue(id)
            when ("$domaine.$service") {
                "light.turn_on", "switch.turn_on" -> {
                    e["state"] = "on"
                    (d["brightness_pct"] as? Number)?.let { attributs(id)["brightness"] = Math.round(it.toDouble() * 2.55).toDouble() }
                }
                "light.turn_off", "switch.turn_off" -> e["state"] = "off"
                "scene.turn_on" -> e["state"] = "2027-01-02T00:00:0${++lancements}"
                "climate.set_temperature" -> attributs(id)["temperature"] = (d["temperature"] as Number).toDouble()
                "netatmo.set_temperature_with_time_period" ->
                    attributs(id)["temperature"] = (d["target_temperature"] as Number).toDouble()
                "climate.set_hvac_mode" -> e["state"] = d["hvac_mode"] as String
                "climate.set_preset_mode" -> attributs(id)["preset_mode"] = d["preset_mode"]
                else -> error("service inattendu $domaine.$service")
            }
        }
    }

    fun json() = Json.ecrire(etats.values.toList())
}

/** Comment le faux service ou le faux serveur se comporte à la prochaine demande qui agit. */
enum class Coup { NET, REPONSE_PERDUE, COUPE_AVANT, REFUS, SOURD }

class FauxService(val maison: MaisonInventee = MaisonInventee()) : ServiceMaison {
    val appels = ArrayList<String>()
    val coups = ArrayDeque<Coup>()
    var panne: Souci? = null

    override fun etats(): List<Appareil> {
        panne?.let { throw PanneMaison(it) }
        return maison.etats.values.mapNotNull { e ->
            val a = maison.attributs(e["entity_id"] as String)
            val id = e["entity_id"] as String
            if (Sorte.de(id) == null) return@mapNotNull null
            @Suppress("UNCHECKED_CAST")
            fun liste(c: String) = (a[c] as? List<String>).orEmpty()
            val nom = a["friendly_name"] as String
            if (interdit(id, nom, liste("entity_id"))) return@mapNotNull null
            val presets = liste("preset_modes")
            Appareil(
                id, nom, e["state"] as String,
                intensite = (a["brightness"] as? Double)?.let { Math.round(it * 100 / 255).toInt() },
                reglable = liste("supported_color_modes").any { it != "onoff" },
                temperature = a["current_temperature"] as? Double, consigne = a["temperature"] as? Double,
                modes = liste("hvac_modes"), prereglages = presets, prereglage = a["preset_mode"] as? String,
                netatmo = "frost_guard" in presets && "schedule" in presets,
            )
        }
    }

    override fun appeler(domaine: String, service: String, donnees: Map<String, Any>) {
        panne?.let { throw PanneMaison(it) }
        appels += "$domaine.$service " + donnees["entity_id"].let { if (it is List<*>) it.joinToString(",") else "$it" }
        when (coups.removeFirstOrNull()) {
            null, Coup.NET -> maison.appliquer(domaine, service, donnees)
            Coup.REPONSE_PERDUE -> {
                maison.appliquer(domaine, service, donnees)
                throw PanneMaison(Souci.DOUTE)
            }
            Coup.COUPE_AVANT -> throw PanneMaison(Souci.DOUTE)
            Coup.REFUS -> throw PanneMaison(Souci.REFUS)
            Coup.SOURD -> {}
        }
    }
}

/** Des certificats d'essai, fabriqués à chaque passage : une autorité, et des serveurs signés par elle. */
object Certificats {
    private val dossier: File = Files.createTempDirectory("certificats").toFile().apply { deleteOnExit() }
    private const val PHRASE = "essai-essai"

    private fun keytool(vararg a: String) {
        val p = ProcessBuilder(listOf(File(System.getProperty("java.home"), "bin/keytool").path) + a)
            .redirectErrorStream(true).start()
        val sortie = p.inputStream.readBytes().toString(Charsets.UTF_8)
        check(p.waitFor() == 0) { sortie }
    }

    private fun chemin(n: String) = File(dossier, n).path

    private fun magasin(n: String) = arrayOf("-keystore", chemin(n), "-storetype", "PKCS12", "-storepass", PHRASE)

    private val autorite: String by lazy {
        keytool(
            "-genkeypair", *magasin("ca.p12"), "-alias", "ca", "-keyalg", "RSA", "-keysize", "2048",
            "-dname", "CN=Autorite d'essai", "-ext", "bc:c=ca:true", "-startdate", "-1000d", "-validity", "2000",
        )
        keytool("-exportcert", *magasin("ca.p12"), "-alias", "ca", "-rfc", "-file", chemin("ca.pem"))
        keytool("-importcert", *magasin("confiance.p12"), "-alias", "ca", "-file", chemin("ca.pem"), "-noprompt")
        chemin("ca.pem")
    }

    /** À appeler avant la première connexion : le système de la machine d'essai fait confiance à l'autorité. */
    fun faireConfiance() {
        autorite
        System.setProperty("javax.net.ssl.trustStore", chemin("confiance.p12"))
        System.setProperty("javax.net.ssl.trustStorePassword", PHRASE)
        System.setProperty("javax.net.ssl.trustStoreType", "PKCS12")
    }

    private fun serveur(nom: String, noms: String, debut: String, jours: String): SSLContext {
        val ca = autorite
        val p12 = "$nom.p12"
        keytool("-genkeypair", *magasin(p12), "-alias", "s", "-keyalg", "RSA", "-keysize", "2048", "-dname", "CN=$nom")
        keytool("-certreq", *magasin(p12), "-alias", "s", "-file", chemin("$nom.csr"))
        keytool(
            "-gencert", *magasin("ca.p12"), "-alias", "ca", "-infile", chemin("$nom.csr"), "-outfile", chemin("$nom.pem"),
            "-rfc", "-ext", "san=$noms", "-startdate", debut, "-validity", jours,
        )
        keytool("-importcert", *magasin(p12), "-alias", "ca", "-file", ca, "-noprompt")
        keytool("-importcert", *magasin(p12), "-alias", "s", "-file", chemin("$nom.pem"), "-noprompt")
        val cles = KeyStore.getInstance("PKCS12")
        File(chemin(p12)).inputStream().use { cles.load(it, PHRASE.toCharArray()) }
        val gestion = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        gestion.init(cles, PHRASE.toCharArray())
        return SSLContext.getInstance("TLS").apply { init(gestion.keyManagers, null, null) }
    }

    val bon by lazy { serveur("bon", "ip:127.0.0.1,dns:localhost", "-1d", "30") }
    val expire by lazy { serveur("expire", "ip:127.0.0.1,dns:localhost", "-100d", "30") }
    val autreNom by lazy { serveur("autre", "dns:autre.exemple.test", "-1d", "30") }
}

/** Un faux Home Assistant en HTTPS. */
class FauxServeur(
    certificat: SSLContext = Certificats.bon,
    val maison: MaisonInventee = MaisonInventee(),
    private val hote: String = "127.0.0.1",
) : AutoCloseable {
    val jeton = "jeton-d-essai-tres-long-0123456789"
    val recues = ArrayList<String>()
    val autorisations = ArrayList<String>()
    val coups = ArrayDeque<Coup>()
    var nom = "Home Assistant"
    var redirige: String? = null
    var geante = false
    var lenteur = 0L
    var refuseJeton = false
    /** Appelé après chaque réponse donnée. */
    var apres: (String) -> Unit = {}

    private val serveur = HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0).also { s ->
        s.httpsConfigurator = HttpsConfigurator(certificat)
        s.createContext("/") { traiter(it) }
        s.start()
    }
    val adresse get() = "https://$hote:${serveur.address.port}"

    val agissantes get() = synchronized(recues) { recues.filter { it.startsWith("POST /api/services/") } }

    private fun repondre(x: HttpExchange, code: Int, corps: String) {
        val o = corps.toByteArray()
        x.sendResponseHeaders(code, o.size.toLong())
        x.responseBody.write(o)
        x.close()
    }

    private fun traiter(x: HttpExchange) {
        val chemin = x.requestURI.path
        val corps = x.requestBody.readBytes().toString(Charsets.UTF_8)
        val autorisation = x.requestHeaders.getFirst("Authorization")
        synchronized(recues) {
            recues += "${x.requestMethod} $chemin"
            autorisation?.let { autorisations += it }
        }
        try {
            if (lenteur > 0) Thread.sleep(lenteur)
            redirige?.let {
                x.responseHeaders.add("Location", it + chemin)
                x.sendResponseHeaders(302, -1)
                x.close()
                return
            }
            if (chemin == "/manifest.json") return repondre(x, 200, Json.ecrire(mapOf("name" to nom)))
            if (refuseJeton || autorisation != "Bearer $jeton") return repondre(x, 401, "401: Unauthorized")
            when {
                chemin == "/api/" -> repondre(x, 200, """{"message":"API running."}""")
                chemin == "/api/states" && geante -> {
                    x.sendResponseHeaders(200, 0)
                    val bloc = ByteArray(64 * 1024) { ' '.code.toByte() }
                    repeat(1000) { x.responseBody.write(bloc) }
                    x.close()
                }
                chemin == "/api/states" -> repondre(x, 200, maison.json())
                chemin == "/api/template" -> repondre(x, 200, "light.salon\tSalon\nlight.cuisine\tCuisine\n")
                chemin.startsWith("/api/services/") -> {
                    val (domaine, service) = chemin.removePrefix("/api/services/").split('/')
                    val donnees = Json.lire(corps) as Map<*, *>
                    when (coups.removeFirstOrNull()) {
                        null, Coup.NET -> maison.appliquer(domaine, service, donnees)
                        Coup.REPONSE_PERDUE -> {
                            maison.appliquer(domaine, service, donnees)
                            x.close()
                            return
                        }
                        Coup.COUPE_AVANT -> return x.close()
                        Coup.REFUS -> return repondre(x, 400, "{}")
                        Coup.SOURD -> {}
                    }
                    repondre(x, 200, "[]")
                }
                else -> repondre(x, 404, "404: Not Found")
            }
            apres(chemin)
        } catch (e: Exception) {
            x.close()
        }
    }

    override fun close() = serveur.stop(0)
}
