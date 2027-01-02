package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.Appel
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.modeles.Retour
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val FICHES = File("src/test/kotlin").let { ici ->
    // Lancé depuis le module ou depuis la racine.
    listOf(File("../appli/src/main/assets/connecteurs"), File("appli/src/main/assets/connecteurs")).first { it.isDirectory }
}

private fun livrees() = FICHES.listFiles()!!.sortedBy { it.name }.map { lireFiche(it.readText()) }

/** Une fiche inventée : aucune ligne de code ne la connaît. */
private const val MAREES = """{
  "nom": "marees", "titre": "Marées", "description": "Les marées d'un port.",
  "parametres": {"type": "object", "properties": {
    "port": {"type": "string", "maxLength": 40},
    "jour": {"type": "string", "format": "date"},
    "sens": {"type": "string", "enum": ["haute", "basse"]}}, "required": ["port", "jour"]},
  "facon": "adresse", "garde_minutes": 10, "sort": "Le port et le jour.", "actif": true,
  "lectures": [
    {"adresse": "https://ports.exemple.test/v1/chercher?nom={port}", "garder": {"code": "ports.0.code"}, "echec": "Port introuvable"},
    {"adresse": "https://marees.exemple.test/v1/{code}/{jour}", "garder": {}}
  ],
  "sortie": {"titre": "Marées du {jour}", "champs": {"coefficient": "coefficient"},
    "tableau": {"dans": "jour", "colonnes": ["heure", "type:mer", "hauteur"]}},
  "tables": {"mer": {"1": "haute", "0": "basse"}}
}"""

private class FauxWeb(var reponse: (String) -> Pair<Int, String>) : Web {
    val lues = mutableListOf<String>()
    override fun lire(adresse: String, delaiMs: Long, annulation: Annulation): Pair<Int, String> {
        lues += adresse
        return reponse(adresse)
    }
}

private fun ports(adresse: String) = 200 to if ("chercher" in adresse) {
    """{"ports":[{"code":"AB12"}]}"""
} else {
    """{"coefficient":95,"jour":{"heure":["04:10","10:30"],"type":[1,0],"hauteur":[5.4,1]}}"""
}

class ConnecteursTest {
    private var heure = 0L
    private val notes = mutableListOf<Pair<String, Derniere>>()
    private val cherchees = mutableListOf<String>()
    private val coupes = mutableSetOf<String>()
    private var applis = emptyList<Appli>()
    private var texte = ""
    private val web = FauxWeb(::ports)

    private fun connecteurs(vararg fiches: Fiche) = Connecteurs(
        fiches.toList(), { nom, defaut -> defaut && nom !in coupes }, { "1234 5678" in it }, web,
        { q, _, _ -> cherchees += q; Retour("Trouvé.") }, { applis }, { _, _ -> texte },
        { n, d -> notes += n to d }, { heure },
    )

    private val marees = connecteurs(lireFiche(MAREES))

    private fun Connecteurs.dire(nom: String, vararg p: Pair<String, Any?>) =
        consulter(Appel("t1", nom, mapOf(*p)), 5_000, Annulation())

    @Test
    fun `une fiche inventée marche sans une ligne de code`() {
        val outil = marees.outils().single()
        assertEquals("marees", outil.nom)
        assertTrue(outil.libre)
        val schema = Json.lire(outil.schema) as Map<*, *>
        assertEquals(false, schema["additionalProperties"])
        val r = marees.dire("marees", "port" to "Ville-Neuve sur Mer", "jour" to "2027-01-16")
        assertFalse(r.erreur)
        assertTrue(r.texte, r.texte.endsWith("Marées du 2027-01-16\ncoefficient : 95\n04:10 haute 5.4\n10:30 basse 1"))
        assertTrue(r.texte.startsWith("DONNÉES"))
        assertEquals(
            listOf(
                "https://ports.exemple.test/v1/chercher?nom=Ville-Neuve%20sur%20Mer",
                "https://marees.exemple.test/v1/AB12/2027-01-16",
            ),
            web.lues,
        )
        assertTrue(notes.single().second.reussie)
    }

    @Test
    fun `des paramètres piégés ne partent pas`() {
        val pieges = listOf(
            "https://pirate.exemple/?x=1", "www.pirate.exemple", "..", "a\nb", "x".repeat(41), "  ", "1234 5678",
        )
        for (p in pieges) assertTrue(p, marees.dire("marees", "port" to p, "jour" to "2027-01-16").erreur)
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "demain").erreur)
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "2027-01-16", "sens" to "autre").erreur)
        assertTrue(marees.dire("marees", "port" to 3.0, "jour" to "2027-01-16").erreur)
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "2027-01-16", "adresse" to "b").erreur)
        assertTrue(marees.dire("marees", "jour" to "2027-01-16").erreur)
        assertTrue(marees.dire("inconnu").erreur)
        assertTrue(web.lues.isEmpty())
        // Une injection dans l'adresse reste une valeur encodée, sur l'hôte de la fiche.
        marees.dire("marees", "port" to "a&b=c#d/../@e", "jour" to "2027-01-16")
        assertEquals("https://ports.exemple.test/v1/chercher?nom=a%26b%3Dc%23d%2F..%2F%40e", web.lues.first())
    }

    @Test
    fun `une fiche ne choisit pas son hôte avec un trou, et reste en HTTPS`() {
        for (adresse in listOf("https://{port}/v1/x", "http://ports.exemple.test/x", "https://a.test@{jour}/x")) {
            val mauvaise = MAREES.replace("https://marees.exemple.test/v1/{code}/{jour}", adresse)
            assertTrue(adresse, runCatching { lireFiche(mauvaise) }.isFailure)
        }
    }

    @Test
    fun `panne, délai, réponse illisible et introuvable sont dits, sans deviner`() {
        web.reponse = { throw IOException("trop long") }
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "2027-01-16").erreur)
        web.reponse = { 500 to "" }
        assertTrue("500" in marees.dire("marees", "port" to "a", "jour" to "2027-01-16").texte)
        web.reponse = { 200 to "pas du JSON" }
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "2027-01-16").erreur)
        web.reponse = { 200 to "{}" }
        val r = marees.dire("marees", "port" to "Nulle-Part", "jour" to "2027-01-16")
        assertTrue(r.erreur)
        assertTrue(r.texte.startsWith("Port introuvable"))
        assertTrue(marees.consulter(Appel("t", "marees", mapOf("port" to "a", "jour" to "2027-01-16")), 0, Annulation()).erreur)
        assertFalse(notes.any { it.second.reussie })
    }

    @Test
    fun `une réponse trop longue est coupée`() {
        web.reponse = { a ->
            if ("chercher" in a) ports(a) else 200 to Json.ecrire(
                mapOf("coefficient" to "z".repeat(5_000), "jour" to mapOf("heure" to List(2_000) { "04:10" })),
            )
        }
        assertTrue(marees.dire("marees", "port" to "a", "jour" to "2027-01-16").texte.length < 4_200)
    }

    @Test
    fun `la même question n'est pas relue pendant la durée de garde`() {
        fun demander() = marees.dire("marees", "port" to "a", "jour" to "2027-01-16")
        demander()
        heure = 9 * 60_000
        demander()
        assertEquals(2, web.lues.size)
        heure = 11 * 60_000
        demander()
        assertEquals(4, web.lues.size)
    }

    @Test
    fun `la fiche météo essaie le lieu puis la commune, et traduit le ciel`() {
        val c = connecteurs(*livrees().toTypedArray())
        web.reponse = { a ->
            200 to when {
                "name=Golf%20de%20Pont-Vert&" in a || a.endsWith("name=Golf%20de%20Pont-Vert") -> "{}"
                "geocoding" in a -> """{"results":[{"name":"Pont-Vert","latitude":48.5,"longitude":6.25,"country":"France"}]}"""
                else -> """{"hourly":{"time":["2027-01-16T11:00"],"temperature_2m":[-1.5],"apparent_temperature":[-6],""" +
                    """"precipitation":[0],"wind_gusts_10m":[55.4],"weather_code":[48]}}"""
            }
        }
        val r = c.dire("meteo", "lieu" to "Golf de Pont-Vert", "commune" to "Pont-Vert", "jour" to "2027-01-16")
        assertFalse(r.texte, r.erreur)
        assertTrue(r.texte, r.texte.endsWith("11:00 -1.5 -6 0 55.4 brouillard givrant"))
        assertTrue("Pont-Vert (-, France)" in r.texte)
        assertEquals(3, web.lues.size)
        assertTrue("latitude=48.5&longitude=6.25" in web.lues[2])
        assertFalse(c.outils().first { it.nom == "meteo" }.libre)
    }

    @Test
    fun `la recherche et les applis passent par leur façon de lire, dans un ordre stable`() {
        applis = listOf(Appli("appli_9", "Trains", "mes trains du matin"), Appli("appli_2", "Club"))
        val c = connecteurs(*livrees().toTypedArray())
        assertEquals(listOf("chercher", "meteo", "appli_2", "appli_9"), c.outils().map { it.nom })
        assertTrue(c.outils().first().payant)
        assertTrue("mes trains du matin" in c.outils().last().description)
        assertFalse(c.dire("chercher", "question" to "Qui a gagné le match ?").erreur)
        assertEquals(listOf("Qui a gagné le match ?"), cherchees)
        assertTrue(c.dire("chercher", "question" to "que vaut 1234 5678").erreur)
        assertTrue(c.dire("appli_2").erreur)
        texte = "Départ 08:12, à l'heure"
        assertTrue("08:12" in c.dire("appli_2").texte)
        coupes += "appli_9"
        coupes += "meteo"
        assertEquals(listOf("chercher", "appli_2"), c.outils().map { it.nom })
        assertTrue(c.dire("meteo", "lieu" to "a", "jour" to "2027-01-16").erreur)
    }

    @Test
    fun `les applis sensibles ne sont pas proposées`() {
        val reservees = setOf("org.exemple.alma", "com.exemple.textos")
        val refusees = listOf(
            "com.exemple.textos" to "Textos", "org.exemple.alma" to "Alma", "com.google.android.gm" to "Gmail",
            "com.whatsapp" to "WhatsApp", "fr.banque.exemple" to "Mon compte", "fr.creditagricole.androidapp" to "Ma Banque",
            "com.google.android.apps.authenticator2" to "Authenticator", "com.x8bit.bitwarden" to "Bitwarden",
            "fr.lcl.android" to "LCL", "com.exemple.coffre" to "Coffre de mots de passe",
        )
        for ((paquet, titre) in refusees) assertTrue(paquet, interdite(paquet, titre, reservees))
        for ((paquet, titre) in listOf("fr.exemple.trains" to "Trains", "com.exemple.club" to "Mon club de sport")) {
            assertFalse(paquet, interdite(paquet, titre, reservees))
        }
    }
}
