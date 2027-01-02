package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Json
import java.io.File
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une mémoire inventée, chiffrée au même format. */
class NestorTest {
    private val cle = deriver("une phrase inventée".toCharArray(), ByteArray(16) { it.toByte() })

    private fun ligne(id: String, objet: Map<String, Any>, maj: String = "2026-01-01T00:00:00Z"): Map<String, Any> {
        val iv = ByteArray(12) { (id.hashCode() + it).toByte() }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(cle.aes, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(id.toByteArray())
        val b64 = Base64.getEncoder()
        return mapOf(
            "id" to id, "iv" to b64.encodeToString(iv),
            "ct" to b64.encodeToString(c.doFinal(Json.ecrire(objet).toByteArray())), "maj" to maj,
        )
    }

    @Test
    fun `les souvenirs et le profil seulement, page après page, sans jamais écrire`() {
        val envois = mutableListOf<Map<*, *>>()
        val pages = ArrayDeque(
            listOf(
                mapOf(
                    "ok" to true, "plus" to true,
                    "rows" to listOf(
                        ligne("a", mapOf("t" to "Camille est ma sœur", "d" to "perso")),
                        ligne("b", mapOf("k" to "jrn", "e" to listOf("rien"))),
                        ligne("c", mapOf("k" to "maison", "t" to "lampe")),
                    ),
                ),
                mapOf(
                    "ok" to true, "plus" to false,
                    "rows" to listOf(
                        ligne("d", mapOf("k" to "profil", "metier" to "menuisier", "apiKey" to "abc123", "id" to "d")),
                        ligne("e", mapOf("t" to "ancien"), "2026-02-01T00:00:00Z"),
                        mapOf("id" to "e", "supprime" to true, "maj" to "2026-03-01T00:00:00Z"),
                    ),
                ),
                mapOf("ok" to true, "plus" to false, "rows" to emptyList<Any>()),
            ),
        )
        val lu = lireMemoire(cle) {
            envois += Json.lire(it) as Map<*, *>
            Json.ecrire(pages.removeFirst())
        }
        assertEquals(listOf("Camille est ma sœur", "metier : menuisier"), lu)
        assertEquals(listOf("liste", "liste", "liste"), envois.map { it["action"] })
        assertEquals("2026-01-01T00:00:00Z", envois[1]["depuis"])
        assertEquals(cle.jeton, envois[0]["jeton"])
    }

    @Test
    fun `la phrase se vérifie avec le sel du serveur, puis elle est effacée`() {
        val actions = mutableListOf<Any?>()
        val phrase = "une phrase inventée".toCharArray()
        val ouverte = ouvrirMemoire(phrase) {
            val envoi = Json.lire(it) as Map<*, *>
            actions += envoi["action"]
            if (envoi["action"] == "etat") """{"ok":true,"init":true,"sel":"AAECAwQFBgcICQoLDA0ODw=="}""" else """{"ok":true}"""
        }
        assertEquals(cle.jeton, ouverte.jeton)
        assertEquals(listOf("etat", "ouvrir"), actions)
        assertTrue(phrase.all { it == ' ' })
    }

    @Test
    fun `mauvaise phrase et trop d'essais se reconnaissent`() {
        assertThrows(MauvaisePhrase::class.java) { lireMemoire(cle) { """{"ok":false,"error":"phrase"}""" } }
        assertThrows(TropDEssais::class.java) { lireMemoire(cle) { """{"ok":false,"error":"rate"}""" } }
    }

    @Test
    fun `rien d'autre que lire ne peut partir`() {
        val source = File("connecteurs/src/main/kotlin/fr/rc4st/assistant/connecteurs/Nestor.kt")
            .let { if (it.exists()) it else File("src/main/kotlin/fr/rc4st/assistant/connecteurs/Nestor.kt") }.readText()
        val demandees = Regex("demander\\(appel, \"(\\w+)\"").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("etat", "ouvrir", "liste"), demandees)
        assertTrue(listOf("\"ecrire\"", "\"oublier\"", "\"init\"").none { it in source })
    }

    @Test
    fun `la sauvegarde donne les choses en cours et la fiche, sans coordonnées ni clés`() {
        val lu = lireSauvegardeNestor(
            """{"S":{"items":[{"id":"x1","title":"Appeler Noé","done":false,"due":"2027-03-02","time":"09:00","avec":"Camille","msId":"abc"},
                {"title":"Payé","done":true}]},
                "CFG":{"key":"sk-inventee","mkey":"m-inventee","tkey":"t-inventee","profile":"J'habite Pont-Vert",
                "sp":{"perso":{"team":"Noé, Camille","contacts":"Sacha : sacha@exemple.fr : 06 12 34 56 78 : voisin",
                "learn":[{"id":"l1","t":"portail à repeindre","ch":"Maison"}]},"pro":{"profile":"J'habite Pont-Vert"}}}}""",
        )
        assertEquals(
            listOf(
                "Qui je suis : J'habite Pont-Vert", "Mon équipe : Noé, Camille", "Contact : Sacha (voisin)",
                "Rangement appris : « portail à repeindre » concerne Maison",
                "En cours : Appeler Noé (pour le 2027-03-02 09:00) ; avec Camille",
            ),
            lu,
        )
        assertNull(lireSauvegardeNestor("bonjour"))
    }
}
