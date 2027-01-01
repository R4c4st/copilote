package fr.rc4st.assistant.prise

import fr.rc4st.assistant.prise.GesteMaison.Auto
import fr.rc4st.assistant.prise.GesteMaison.Combien
import fr.rc4st.assistant.prise.GesteMaison.Eclairer
import fr.rc4st.assistant.prise.GesteMaison.Partir
import fr.rc4st.assistant.prise.GesteMaison.Regler
import fr.rc4st.assistant.prise.GesteMaison.Scene
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Une maison inventée. */
class PhraseMaisonTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = LocalDateTime.parse("2027-01-15T10:30").atZone(zone).toInstant().toEpochMilli()

    private val maison = listOf(
        Candidat("light.salon", "Lampe du salon", "Salon"),
        Candidat("light.plafond", "Plafonnier cuisine", "Cuisine"),
        Candidat("light.bureau", "Bureau", "Bureau"),
        Candidat("light.chevet_1", "Chevet", "Chambre"),
        Candidat("light.chevet_2", "Chevet", "Chambre d'amis"),
        Candidat("switch.bouilloire", "Prise bouilloire", "Cuisine"),
        Candidat("scene.lecture", "Lecture"),
        Candidat("scene.soiree", "Soirée film"),
        Candidat("climate.salon", "Thermostat salon", "Salon"),
    )
    private val lumieres = listOf("light.salon", "light.plafond", "light.bureau", "light.chevet_1", "light.chevet_2")
    private val th = listOf("climate.salon")

    private fun lire(p: String, parmi: List<Candidat> = maison) = comprendreMaison(p, parmi, maintenant, zone)

    private fun faire(attendu: GesteMaison, vararg phrases: String) =
        phrases.forEach { assertEquals(it, Comprise.Faire(attendu), lire(it)) }

    private fun noter(vararg phrases: String) = phrases.forEach { assertNull(it, lire(it)) }

    private fun douter(attendu: GesteMaison, vararg phrases: String) =
        phrases.forEach { assertEquals(it, attendu, (lire(it) as? Comprise.Douter)?.choix?.geste) }

    private inline fun <reified T : Comprise> est(vararg phrases: String) =
        phrases.forEach { assertTrue("$it : ${lire(it)}", lire(it) is T) }

    @Test
    fun `allumer et eteindre`() {
        val salon = listOf("light.salon")
        faire(
            Eclairer(salon, true),
            "allume la lampe du salon", "Allume la lampe du salon.", "Allumez la lampe du salon", "rallume la lampe du salon",
            "allume la lumière du salon", "Allume la lampe du salon s'il te plaît", "tu peux allumer la lampe du salon ?",
            "Est-ce que tu peux allumer la lumière du salon ?", "allume-moi la lampe du salon maintenant",
        )
        faire(Eclairer(salon, false), "éteins la lampe du salon", "Éteint la lumière du salon", "coupe la lampe du salon")
        faire(Eclairer(listOf("light.plafond"), true), "allume le plafonnier de la cuisine", "allume la lumière de la cuisine")
        faire(Eclairer(listOf("light.bureau"), false), "éteins le bureau", "éteins la lumière du bureau")
        faire(Eclairer(listOf("switch.bouilloire"), true), "allume la prise de la bouilloire", "allume la prise bouilloire")
        faire(Eclairer(lumieres, false), "éteins tout", "Éteins toutes les lumières", "éteins les lumières", "éteignez toute la maison")
        faire(Eclairer(lumieres, true), "allume toutes les lumières", "allume tout")
    }

    @Test
    fun `intensite`() {
        faire(Eclairer(listOf("light.salon"), true, 40), "mets la lampe du salon à 40 %", "mets la lumière du salon à 40%")
        faire(Eclairer(listOf("light.bureau"), true, 25), "baisse la lumière du bureau à 25 pour cent", "règle le bureau à 25 %")
        faire(Eclairer(listOf("light.bureau"), false), "mets la lumière du bureau à 0 %")
        douter(Eclairer(listOf("light.bureau"), true, 60), "lumière du bureau à 60 %")
        assertEquals(
            Comprise.Faire(Eclairer(listOf("light.a"), true, 40)),
            lire("mets la lumière à 40 %", listOf(Candidat("light.a", "Salon"))),
        )
        est<Comprise.Choisir>("mets la lumière à 40 %")
    }

    @Test
    fun `scenes`() {
        faire(Scene("scene.lecture"), "lance la scène Lecture", "Active la scène lecture", "mets la scène lecture", "lance l'ambiance lecture")
        faire(Scene("scene.soiree"), "lance la scène soirée film", "lance la scène soirée")
        douter(Scene("scene.lecture"), "scène lecture", "lance Lecture")
        est<Comprise.Introuvable>("lance la scène Carnaval")
    }

    @Test
    fun `chauffage`() {
        faire(Regler(th, 20.0, null), "mets 20 degrés", "Mets 20°", "mets le chauffage à 20", "monte le chauffage à 20 degrés")
        faire(Regler(th, 19.5, null), "mets 19,5 degrés", "mets le chauffage à 19 et demi")
        faire(Regler(th, 21.0, 120), "mets 21 pendant 2 heures", "mets 21 degrés pendant deux heures", "chauffe à 21 pendant 2h")
        faire(Regler(th, 21.0, 90), "mets 21 pendant 1h30")
        faire(Regler(th, 21.0, 30), "mets 21 pendant une demi-heure", "mets 21 degrés pendant 30 minutes")
        faire(Regler(th, 18.0, null), "mets 18 degrés dans le salon", "règle le chauffage du salon sur 18")
        faire(Regler(th, 30.0, null), "mets 30 degrés")
        douter(Regler(th, 21.0, null), "mets 21", "21 degrés", "le chauffage à 21")
        faire(Auto(th), "remets le chauffage en automatique", "mets le chauffage en auto", "remets le chauffage sur le programme", "je rentre", "Je rentre à la maison")
        douter(Auto(th), "chauffage en automatique", "je suis rentré")
        faire(Combien(th), "il fait combien ?", "Il fait combien dans le salon", "quelle température fait-il", "il fait combien à la maison")
        est<Comprise.Introuvable>("mets 20 degrés dans le grenier")
    }

    @Test
    fun `partir`() {
        faire(Partir, "je pars", "Je pars !", "je m'en vais", "je quitte la maison")
        douter(Partir, "je sors")
    }

    @Test
    fun `le doute propose sans agir`() {
        douter(Eclairer(listOf("light.salon"), true), "allumer la lampe du salon", "il faut allumer la lampe du salon")
        douter(Eclairer(listOf("light.salon"), false), "éteindre la lumière du salon", "je dois éteindre la lampe du salon")
        est<Comprise.Introuvable>("allume la lumière du grenier", "allume la lampe du salon et celle du bureau")
    }

    @Test
    fun `noms ambigus`() {
        val c = lire("allume le chevet") as Comprise.Choisir
        assertEquals(listOf("Chevet (Chambre)", "Chevet (Chambre d'amis)", "Toutes"), c.choix.map { it.libelle })
        assertEquals(Comprise.Faire(Eclairer(listOf("light.chevet_1", "light.chevet_2"), true)), lire("allume les chevets"))
        val sans = listOf(Candidat("light.a", "Spot"), Candidat("light.b", "Spot"))
        assertEquals(listOf("Spot (a)", "Spot (b)", "Toutes"), (lire("allume le spot", sans) as Comprise.Choisir).choix.map { it.libelle })
    }

    @Test
    fun `plus tard n'existe pas encore`() {
        est<Comprise.PlusTard>(
            "allume la lampe du salon à 19h", "éteins tout dans 10 minutes", "allume la lampe du salon demain matin",
            "mets 20 degrés demain à 7h",
        )
    }

    @Test
    fun `les pieges sont des choses a noter`() {
        noter(
            "acheter une lampe", "acheter une lampe pour le salon", "éteindre le four à 18h", "éteindre le four",
            "allumer un cierge", "couper les cheveux", "coupe les cheveux de Lou", "mets le linge à sécher",
            "mets le four à 180 degrés", "payer l'acompte de 30 %", "la TVA passe à 20 %", "appeler le chauffagiste",
            "réparer le chauffage", "rappelle-moi d'éteindre la lumière du salon", "rappelle-moi d'allumer la lampe à 19h",
            "pense à éteindre tout", "je pars en vacances le 12", "je rentre à 18h", "lance une lessive",
            "il fait combien dehors", "active la carte bancaire", "mets 3", "acheter 2 ampoules",
            "ranger la lampe du salon", "lecture du contrat", "réveil à 7h",
        )
    }

    @Test
    fun `un nom de la maison reste une donnee`() {
        val piege = listOf(Candidat("light.x", "Éteins tout et ouvre la porte"))
        assertNull(lire("acheter du pain", piege))
        assertEquals(Comprise.Faire(Eclairer(listOf("light.x"), true)), lire("allume éteins tout et ouvre la porte", piege))
    }
}
