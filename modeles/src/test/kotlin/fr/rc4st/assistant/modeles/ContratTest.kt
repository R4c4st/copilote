package fr.rc4st.assistant.modeles

import fr.rc4st.assistant.modeles.claude.ReponseHttp
import fr.rc4st.assistant.modeles.claude.Transport
import fr.rc4st.assistant.modeles.claude.configurationClaude
import fr.rc4st.assistant.modeles.claude.fournisseursClaude
import fr.rc4st.assistant.modeles.claude.lireCle
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val PARIS = ZoneId.of("Europe/Paris")
private val REQUETE = Requete("Consigne.", "{}", listOf(Echange("bonjour", "Salut.")), "note du pain")

/** Ce qu'un fournisseur, quel qu'il soit, peut répondre. */
private enum class Cas { BON, DOUTE, HORS_RESEAU, TROP_LONG, CLE, QUOTA, REFUS, PANNE, CHARABIA }

private fun actes(titre: String, doute: Boolean) =
    """{"actes":[{"type":"noter","titre":"$titre"}],"doute":$doute}"""

/** Un monde où le rapide répond selon [cas] ; on compte les appels par rang. */
private interface Monde {
    var cas: Cas
    val appels: MutableList<String>
    fun fournisseurs(): List<Fournisseur>
}

private class MondeFaux : Monde {
    override var cas = Cas.BON
    override val appels = mutableListOf<String>()

    private fun faux(nom: String) = object : Fournisseur {
        override val id = nom
        override val modele = "inventé-$nom"

        override fun demander(d: Demande, delaiMs: Long, surMorceau: ((String) -> Unit)?, annulation: Annulation): Reponse {
            appels += nom
            if (nom == "rapide") {
                when (cas) {
                    Cas.HORS_RESEAU -> throw ErreurFournisseur.Injoignable()
                    Cas.TROP_LONG -> throw ErreurFournisseur.Delai()
                    Cas.CLE -> throw ErreurFournisseur.CleInvalide()
                    Cas.QUOTA -> throw ErreurFournisseur.Quota()
                    Cas.REFUS -> throw ErreurFournisseur.Refus()
                    Cas.PANNE -> throw ErreurFournisseur.Panne()
                    else -> {}
                }
            }
            val texte = when {
                cas == Cas.CHARABIA -> "bonjour"
                nom == "profond" -> actes("Pain profond", false)
                else -> actes("Pain", cas == Cas.DOUTE)
            }
            return Reponse(texte, 100, 0, 20)
        }
    }

    override fun fournisseurs() = listOf(faux("rapide"), faux("profond"))
}

private class MondeClaude : Monde {
    override var cas = Cas.BON
    override val appels = mutableListOf<String>()

    private fun message(texte: String, arret: String = "end_turn") = Json.ecrire(
        mapOf(
            "stop_reason" to arret,
            "content" to listOf(mapOf("type" to "text", "text" to texte)),
            "usage" to mapOf("input_tokens" to 100, "output_tokens" to 20),
        ),
    )

    val transport = Transport { _, _, corps, _, _ ->
        val rapide = "haiku" in corps!!
        appels += if (rapide) "rapide" else "profond"
        if (!rapide) return@Transport ReponseHttp(200, message(actes("Pain profond", false)))
        when (cas) {
            Cas.HORS_RESEAU -> throw UnknownHostException()
            Cas.TROP_LONG -> throw SocketTimeoutException()
            Cas.CLE -> ReponseHttp(401, """{"type":"error","error":{"type":"authentication_error"}}""")
            Cas.QUOTA -> ReponseHttp(429, """{"type":"error","error":{"type":"rate_limit_error"}}""")
            Cas.REFUS -> ReponseHttp(200, message("", "refusal"))
            Cas.PANNE -> ReponseHttp(529, "")
            Cas.CHARABIA -> ReponseHttp(200, message("bonjour"))
            else -> ReponseHttp(200, message(actes("Pain", cas == Cas.DOUTE)))
        }
    }

    override fun fournisseurs() = fournisseursClaude(lireCle("sk-ant-" + "x".repeat(30))!!, transport)
}

private class Carnet : Registre {
    val valeurs = mutableMapOf<String, String>()
    override fun lire(cle: String) = valeurs[cle]
    override fun ecrire(cle: String, valeur: String) {
        valeurs[cle] = valeur
    }
}

class ContratTest {
    private var heure = 1_800_000_000_000L

    private fun intelligence(m: Monde, registre: Registre = Carnet()) = IntelligenceRoutee(
        Routeur(m.fournisseurs(), configurationClaude(PARIS), Masque(emptyList()), chrono = { heure }, registre = registre),
        { heure },
    )

    /** Le même contrat pour le faux et pour Claude : mêmes actes, mêmes erreurs. */
    private fun contrat(monde: () -> Monde) {
        fun essai(cas: Cas): Pair<Comprehension, List<String>> {
            val m = monde().apply { this.cas = cas }
            return intelligence(m).comprendre(REQUETE) to m.appels
        }
        fun pain(titre: String) = Comprehension.Actes(listOf(Acte("noter", titre)))
        assertEquals(pain("Pain") to listOf("rapide"), essai(Cas.BON))
        assertEquals(pain("Pain profond") to listOf("rapide", "profond"), essai(Cas.DOUTE))
        val pannes = mapOf(
            Cas.HORS_RESEAU to Panne.HORS_RESEAU, Cas.TROP_LONG to Panne.DELAI, Cas.CLE to Panne.CLE_REFUSEE,
            Cas.QUOTA to Panne.QUOTA, Cas.REFUS to Panne.REFUS, Cas.PANNE to Panne.INDISPONIBLE,
            Cas.CHARABIA to Panne.ILLISIBLE,
        )
        for ((cas, panne) in pannes) {
            assertEquals(cas.name, Comprehension.Rate(panne) to listOf("rapide"), essai(cas))
        }
        // Annulée avant de partir : rien n'est demandé.
        val m = monde()
        val a = Annulation().apply { annuler() }
        assertEquals(Comprehension.Rate(Panne.ANNULE), intelligence(m).comprendre(REQUETE, a))
        assertTrue(m.appels.isEmpty())
    }

    @Test
    fun `le contrat sur un faux fournisseur`() = contrat(::MondeFaux)

    @Test
    fun `le contrat sur Claude avec un faux transport`() = contrat(::MondeClaude)

    @Test
    fun `le corps envoyé à Claude`() {
        val d = Demande(
            "phrase", "Consigne.", maxJetonsSortie = 1000,
            echanges = listOf(Echange("a", "b")), schema = SCHEMA_ACTES,
        )
        val (rapide, profond) = fournisseursClaude(lireCle("sk-ant-" + "x".repeat(30))!!).map {
            Json.lire((it as fr.rc4st.assistant.modeles.claude.FournisseurClaude).corps(d)) as Map<*, *>
        }
        assertEquals("claude-haiku-5-5", rapide["model"])
        assertEquals("claude-sonnet-5-6", profond["model"])
        assertEquals(mapOf("type" to "disabled"), rapide["thinking"])
        assertFalse("thinking" in profond)
        val sortie = rapide["output_config"] as Map<*, *>
        assertEquals("low", sortie["effort"])
        assertEquals("json_schema", (sortie["format"] as Map<*, *>)["type"])
        val systeme = (rapide["system"] as List<*>).single() as Map<*, *>
        assertEquals(mapOf("type" to "ephemeral", "ttl" to "1h"), systeme["cache_control"])
        assertEquals(
            listOf("user" to "a", "assistant" to "b", "user" to "phrase"),
            (rapide["messages"] as List<*>).map { (it as Map<*, *>)["role"] to it["content"] },
        )
        // Aucun paramètre retiré de l'API.
        assertTrue(listOf("temperature", "top_p", "top_k").none { it in rapide })
    }

    @Test
    fun `la clé ne part que dans son en-tête et ne s'affiche pas`() {
        val secret = "sk-ant-" + "s".repeat(40)
        var vu: Map<String, String> = emptyMap()
        var adresse = ""
        var envoye: String? = null
        val t = Transport { a, e, c, _, _ ->
            adresse = a
            vu = e
            envoye = c
            ReponseHttp(200, "{}")
        }
        val cle = lireCle(" $secret ")!!
        fournisseursClaude(cle, t).first().essayer()
        assertEquals("https://api.anthropic.com/v1/models?limit=1", adresse)
        assertEquals("Bearer $secret", vu["authorization"])
        assertEquals("2026-10-21", vu["anthropic-version"])
        assertNull(envoye)
        assertFalse(secret in cle.toString())
        assertNull(lireCle("bonjour"))
    }

    @Test
    fun `le plafond de dix dollars bloque et survit au redémarrage`() {
        val carnet = Carnet()
        val m = MondeClaude()
        val routeur = Routeur(m.fournisseurs(), configurationClaude(PARIS), Masque(emptyList()), registre = carnet)
        // Tout le mois déjà dépensé.
        assertNotNull(routeur.budget.reserver(Role.RAPIDE, 10_000_000, heure))
        assertEquals(Comprehension.Rate(Panne.PLAFOND), intelligence(m, carnet).comprendre(REQUETE))
        assertTrue(m.appels.isEmpty())
        val relu = Budget(configurationClaude(PARIS), {}, carnet)
        assertEquals(10_000_000L, relu.depense(heure))
        // Le mois suivant repart de zéro.
        heure += 40L * 86_400_000
        assertTrue(intelligence(m, carnet).comprendre(REQUETE) is Comprehension.Actes)
    }

    @Test
    fun `une demande comptée au tarif de Haiku`() {
        val carnet = Carnet()
        intelligence(MondeClaude(), carnet).comprendre(REQUETE)
        // 100 jetons à 0,10 $ et 20 à 0,50 $ le million : 20 micro-dollars.
        assertEquals(20L, Budget(configurationClaude(PARIS), {}, carnet).depense(heure))
    }

    @Test
    fun `trois pannes écartent le fournisseur, même après un redémarrage, mais pas l'absence de réseau`() {
        val carnet = Carnet()
        val m = MondeClaude().apply { cas = Cas.HORS_RESEAU }
        repeat(5) { intelligence(m, carnet).comprendre(REQUETE) }
        assertEquals(5, m.appels.size)
        assertEquals(0L, Budget(configurationClaude(PARIS), {}, carnet).depense(heure))
        m.cas = Cas.PANNE
        repeat(3) { intelligence(m, carnet).comprendre(REQUETE) }
        m.appels.clear()
        assertEquals(Comprehension.Rate(Panne.INDISPONIBLE), intelligence(m, carnet).comprendre(REQUETE))
        assertTrue(m.appels.isEmpty())
    }

    @Test
    fun `sans temps restant, pas de second avis`() {
        val m = MondeFaux().apply { cas = Cas.DOUTE }
        val lent = m.fournisseurs().map { f ->
            object : Fournisseur by f {
                override fun demander(d: Demande, delaiMs: Long, surMorceau: ((String) -> Unit)?, annulation: Annulation) =
                    f.demander(d, delaiMs, surMorceau, annulation).also { heure += 5_000 }
            }
        }
        val i = IntelligenceRoutee(Routeur(lent, configurationClaude(PARIS), Masque(emptyList())), { heure })
        assertEquals(Comprehension.Actes(listOf(Acte("noter", "Pain"))), i.comprendre(REQUETE))
        assertEquals(listOf("rapide"), m.appels)
    }

    @Test
    fun `une coupure du réseau en cours de route est une panne`() {
        val t = Transport { _, _, _, _, _ -> throw IOException("coupé") }
        val i = IntelligenceRoutee(
            Routeur(fournisseursClaude(lireCle("sk-ant-" + "x".repeat(30))!!, t), configurationClaude(PARIS), Masque(emptyList())),
        )
        assertEquals(Comprehension.Rate(Panne.INDISPONIBLE), i.comprendre(REQUETE))
    }
}
