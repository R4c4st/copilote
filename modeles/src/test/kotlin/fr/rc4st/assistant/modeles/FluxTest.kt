package fr.rc4st.assistant.modeles

import fr.rc4st.assistant.modeles.claude.ReponseHttp
import fr.rc4st.assistant.modeles.claude.Transport
import fr.rc4st.assistant.modeles.claude.configurationClaude
import fr.rc4st.assistant.modeles.claude.fournisseursClaude
import fr.rc4st.assistant.modeles.claude.lireCle
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val PARIS = ZoneId.of("Europe/Paris")

private const val DEBUT = """{"complete":true,"doute":false,"actes":[{"type":"repondre","icone":"golf","texte":""""

private class EnMorceaux(val texte: String, val morceau: Int = 7) : Transport {
    val corps = mutableListOf<String>()
    var emis = ""

    override fun envoyer(adresse: String, entetes: Map<String, String>, corps: String?, delaiMs: Long, annulation: Annulation) =
        error("le flux est attendu")

    override fun suivre(
        adresse: String, entetes: Map<String, String>, corps: String, delaiMs: Long, annulation: Annulation,
        surLigne: (String) -> Unit,
    ): ReponseHttp {
        this.corps += corps
        fun e(m: Map<String, Any?>) {
            surLigne("event: ${m["type"]}")
            surLigne("data: ${Json.ecrire(m)}")
            surLigne("")
        }
        e(mapOf("type" to "message_start", "message" to mapOf("usage" to mapOf("input_tokens" to 10, "output_tokens" to 1))))
        e(mapOf("type" to "content_block_start", "index" to 0, "content_block" to mapOf("type" to "text", "text" to "")))
        texte.chunked(morceau).forEach {
            emis += it
            e(mapOf("type" to "content_block_delta", "index" to 0, "delta" to mapOf("type" to "text_delta", "text" to it)))
        }
        e(mapOf("type" to "content_block_stop", "index" to 0))
        e(mapOf("type" to "message_delta", "delta" to mapOf("stop_reason" to "end_turn"), "usage" to mapOf("output_tokens" to 30)))
        e(mapOf("type" to "message_stop"))
        return ReponseHttp(200, "")
    }
}

class FluxTest {
    @Test
    fun `la première phrase part avant la fin de la réponse`() {
        val t = EnMorceaux("""${DEBUT}Une partie de golf à 11 h 30. Pense à tes gants."}]}""")
        val ia = IntelligenceRoutee(
            Routeur(fournisseursClaude(lireCle("sk-ant-" + "x".repeat(30))!!, t), configurationClaude(PARIS), Masque(emptyList())),
        )
        val dites = mutableListOf<Pair<String, String>>()
        var alors = ""
        val r = ia.comprendre(
            Requete("Consigne.", "{}", emptyList(), "quoi aujourd'hui", carnet = "CARNET"),
            suivi = object : Suivi() {
                override fun dit(phrase: String, icone: String) {
                    dites += phrase to icone
                    alors = t.emis
                }
            },
        ) as Comprehension.Actes
        assertEquals(listOf("Une partie de golf à 11 h 30." to "golf"), dites)
        assertTrue(alors, "gants" !in alors)
        assertEquals("Une partie de golf à 11 h 30. Pense à tes gants.", r.actes.single().texte)
        assertTrue(""""stream":true""" in t.corps[0] && "CARNET" in t.corps[0])
    }

    @Test
    fun `rien ne part tant qu'un acte, le doute ou une phrase coupée peuvent le démentir`() {
        val rien = listOf(
            """{"complete":false,"doute":false,"actes":[{"type":"repondre","texte":"Oui. """,
            """{"complete":true,"doute":true,"actes":[{"type":"repondre","texte":"Oui. """,
            """{"complete":true,"doute":false,"actes":[{"type":"noter","titre":"Pain"},{"type":"repondre","texte":"Oui. """,
            """{"complete":true,"doute":false,"actes":[{"type":"demander","texte":"Où ? """,
            """${DEBUT}À 11 h""", """${DEBUT}Version 1.2""", "Je regarde.",
        )
        for (r in rien) assertNull(r, premierePhrase(r))
        assertEquals("Il a dit \"oui\"." to "golf", premierePhrase("""${DEBUT}Il a dit \"oui\". Et"""))
        assertEquals("Oui" to "golf", premierePhrase("""${DEBUT}Oui""""))
    }

    @Test
    fun `le carnet se note, se corrige et s'efface par des actes vérifiés`() {
        val actes = listOf(
            Acte("retenir", texte = "Camille part de Pont-Vert."), Acte("corriger", id = "n1", texte = "Mieux."),
            Acte("effacer_note", id = "n1"), Acte("effacer_note", id = "n9"), Acte("retenir", texte = " "),
        )
        val v = valider(actes, emptyMap(), 0, PARIS, mapOf("n1" to "id-1"))
        assertEquals(
            listOf(Action.Retenir("Camille part de Pont-Vert."), Action.Corriger("id-1", "Mieux."), Action.EffacerNote("id-1")), v,
        )
        assertTrue(v.none(::permisApresLecture))
    }

    @Test
    fun `les échanges de la journée restent, douze au plus`() {
        val m = Memoire(debutDuJour = { 1_000_000 })
        repeat(14) { m.retenir("$it", "ok", 1_000_000L + it) }
        assertEquals(12, m.recents(50_000_000).size)
        assertEquals("2", m.recents(50_000_000).first().dit)
    }
}
