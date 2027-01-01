package fr.rc4st.assistant

import fr.rc4st.assistant.rendu.Bibliotheque
import fr.rc4st.assistant.rendu.COLONNES
import fr.rc4st.assistant.rendu.ChoixIcone
import fr.rc4st.assistant.rendu.DUREE_ICONE
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.IMAGES_ACTIF
import fr.rc4st.assistant.rendu.IMAGES_FIXES
import fr.rc4st.assistant.rendu.IMAGES_REPOS
import fr.rc4st.assistant.rendu.IMAGES_SOMMEIL
import fr.rc4st.assistant.rendu.MUSCLES
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.rendu.cadence
import fr.rc4st.assistant.rendu.lettres
import fr.rc4st.assistant.rendu.mettre
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PHRASE_REFERENCE =
    "Bonsoir, c’est Alma. C’est noté : golf avec Camille, demain à quatorze heures. " +
        "Tu veux que je te prévienne avant de partir ?"

/** Le visage, les lettres et les icônes, sans rien d'Android. */
class RenduTest {
    private val bibliotheque = Bibliotheque(File("src/main/assets/icones.bin").readBytes())

    private fun scene() = Scene { .99f }.apply { taille(360f, 780f) }

    private fun Scene.vivre(secondes: Float, entree: Entree, son: Float = 0f, images: Int = 60) =
        repeat((secondes * images).toInt()) { avancer(1f / images, entree, son) }

    @Test
    fun memesPointsQueLaReference() {
        var scene = scene()
        var humeur = Humeur.REPOS
        var reaction: Reaction? = null
        var parole = -1f
        var muet = false
        var bas = 0f
        var vues = 0
        val lignes = javaClass.classLoader!!.getResource("reference-visage.txt")!!.readText().lines()
        for (ligne in lignes.filter { it.isNotEmpty() && !it.startsWith("#") }) {
            val mots = ligne.split(' ')
            when (mots[0]) {
                "bas" -> bas = mots[1].toFloat()
                "scene" -> {
                    scene = scene()
                    humeur = Humeur.REPOS
                    reaction = null
                    parole = -1f
                    muet = false
                }
                // « f9 » : la fiche du golf.
                "aller" -> {
                    parole = -1f
                    if (mots[1] == "f9") {
                        reaction = Reaction(1, Humeur.REPOS, bibliotheque.dessin("Golf"))
                    } else {
                        humeur = Humeur.valueOf(mots[1].uppercase())
                    }
                }
                "parole" -> parole = mots[1].toInt() / 9f
                "muet" -> muet = true
                "avance" -> repeat(ceil(mots[1].toDouble() * 60 - 1e-9).toInt()) {
                    val t = scene.temps + 1.0 / 60
                    val son = if (humeur != Humeur.ECOUTE) 0f else {
                        ((.25 + .75 * abs(sin(t * 7.3) * sin(t * 2.6 + 1))) * (if (sin(t * 1.3) > -.55) 1.0 else .05)).toFloat()
                    }
                    val texte = PHRASE_REFERENCE.takeIf { muet }
                    scene.avancer(1f / 60, Entree(humeur, reaction, texte, bas), son, parole)
                }
                "vue" -> {
                    val attendus = FloatArray(scene.lumieres.size)
                    mots.drop(2).forEach {
                        val (rang, lumiere) = it.split(':')
                        attendus[rang.toInt()] = lumiere.toInt() / 100f
                    }
                    for (i in attendus.indices) {
                        if (attendus[i] > .1f || scene.lumieres[i] > .16f) {
                            assertEquals("${mots[1]} point $i", attendus[i], scene.lumieres[i], .06f)
                        }
                    }
                    vues++
                }
            }
        }
        assertEquals(21, vues)
    }

    /** Aucun muscle ne saute d'une image à l'autre, pour toutes les paires d'émotions et d'icône. */
    @Test
    fun aucunSautEntreDeuxEmotions() {
        val golf = bibliotheque.dessin("Golf")
        val etats: List<Humeur?> = Humeur.entries + null
        for (images in listOf(60, 30)) {
            for (de in etats) {
                for (vers in etats) {
                    val scene = scene()
                    var numero = 0
                    fun entree(h: Humeur?) =
                        if (h != null) Entree(h) else Entree(reaction = Reaction(++numero, Humeur.REPOS, golf))
                    val depart = entree(de)
                    scene.vivre(1.5f, depart, .5f, images)
                    val arrivee = entree(vers)
                    var avant = scene.muscles.copyOf()
                    var vitesse = FloatArray(MUSCLES)
                    for (n in 0 until images * 3 / 2) {
                        scene.avancer(1f / images, arrivee, .5f, parole = .8f)
                        val apres = scene.muscles.copyOf()
                        for (k in 0 until MUSCLES) {
                            val pas = apres[k] - avant[k]
                            // Le plus grand trajet dépasse 5 points : jamais plus de la moitié en une image à 60.
                            val borne = if (images == 60) 1.4f else 2.6f
                            assertTrue("$de vers $vers muscle $k image $n : $pas", abs(pas) < borne)
                            // Et le mouvement part de là où elle est : la première image ne bouge presque pas.
                            if (n == 0) assertTrue("$de vers $vers muscle $k départ : $pas", abs(pas - vitesse[k]) < borne)
                            vitesse[k] = pas
                        }
                        avant = apres
                    }
                }
            }
        }
    }

    @Test
    fun textesLongsEtAccentues() {
        val texte = "Éloïse, n'oublie pas : à la boulangerie près de l'hôtel, prends du pain complet et des œufs. " +
            "Ça ferme tôt ! Anticonstitutionnellement, ça coûte 12 € (à côté du façonnier) ; où ça ?"
        val t = mettre(texte, COLONNES)
        assertTrue(t.pages.size > 3)
        var lettresEcrites = 0
        for (page in t.pages) {
            assertTrue(page.size in 1..3)
            for (ligne in page) {
                for (mot in ligne) {
                    assertTrue("trop large", mot.x >= 0 && mot.x + mot.large <= COLONNES)
                    lettresEcrites += mot.r.size
                }
            }
        }
        // Aucune lettre perdue.
        assertEquals(texte.split(' ').sumOf { lettres(it).size }, lettresEcrites)
        assertNotNull(lettres("É")[0].accent)
        assertTrue(lettres("ç")[0].cedille)
        assertEquals(2, lettres("œ").size)
        // Toutes les pages passent à l'écran, jusqu'à la dernière.
        val scene = scene()
        scene.vivre(t.duree * .3f + 1, Entree(Humeur.PARLE, texte = texte))
        assertTrue(scene.lumieres.count { it > .5f } > 60)
    }

    @Test
    fun uneIconePuisElleRedevientElleMeme() {
        val scene = scene()
        scene.vivre(1f, Entree())
        val e = Entree(reaction = Reaction(1, Humeur.NOTE, bibliotheque.dessin("Dentiste")))
        scene.vivre(DUREE_ICONE - .1f, e)
        assertNull(scene.humeur)
        scene.vivre(.2f, e)
        assertEquals(Humeur.NOTE, scene.humeur)
        scene.vivre(2f, e)
        assertEquals(Humeur.REPOS, scene.humeur)
    }

    @Test
    fun lEcouteEffaceLIconeEtLaReflexionLaFaitAttendre() {
        val scene = scene()
        val r = Reaction(1, Humeur.NOTE, bibliotheque.dessin("Golf"))
        scene.vivre(3f, Entree(Humeur.PENSE, r))
        assertEquals(Humeur.PENSE, scene.humeur)
        scene.vivre(.5f, Entree(reaction = r))
        assertNull(scene.humeur)
        scene.vivre(.1f, Entree(Humeur.ECOUTE, r))
        scene.vivre(.1f, Entree(reaction = r))
        assertEquals(Humeur.REPOS, scene.humeur)
    }

    @Test
    fun animationsSupprimeesElleChangeSansBouger() {
        val scene = scene()
        scene.avancer(0f, Entree(), fixe = true)
        val repos = scene.lumieres.copyOf()
        repeat(12) { scene.avancer(.25f, Entree(), fixe = true) }
        assertTrue(repos.contentEquals(scene.lumieres))
        scene.avancer(.25f, Entree(Humeur.DESOLEE), fixe = true)
        val desolee = scene.lumieres.copyOf()
        assertTrue(!repos.contentEquals(desolee))
        repeat(8) { scene.avancer(.25f, Entree(Humeur.DESOLEE), fixe = true) }
        assertTrue(desolee.contentEquals(scene.lumieres))
    }

    // Le choix de l'icône.

    @Test
    fun trentePhrases() {
        val choix = ChoixIcone(bibliotheque, { null }, { _, _ -> })
        val attendus = mapOf(
            "Golf avec Camille" to "Golf",
            "Dentiste jeudi" to "Dentiste",
            "Appeler le garage" to "Téléphone",
            "Acheter du pain" to "Pain",
            "Récupérer le colis" to "Colis",
            "Sortir les poubelles" to "Poubelle",
            "Réveil à 7 h" to "Réveil",
            "Rendez-vous avec Camille" to "Rendez-vous",
            "Rdv chez le dentiste" to "Dentiste",
            "Envoyer un mail à Noé" to "E-mail",
            "Prendre un café" to "Café",
            "Réserver la table au restaurant" to "Restaurant",
            "Faire les courses" to "Courses",
            "Lancer une lessive" to "Lessive",
            "Anniversaire de Noé" to "Anniversaire",
            "Choisir un cadeau" to "Cadeau",
            "Rendre le livre" to "Livre",
            "Séance de cinéma" to "Cinéma",
            "Tennis samedi" to "Tennis",
            "Vétérinaire pour le chat" to "Vétérinaire",
            "Prendre mes médicaments" to "Médicament",
            "Vaccin du chien" to "Vaccin",
            "Tirer le câble réseau" to "Câble",
            "Changer le badge" to "Badge",
            "Train de 8 h" to "Train",
            "minuteur" to "Chrono",
            // Rien de sûr : pas d'icône.
            "Rappeler Camille" to null,
            "Faire le point" to null,
            "Penser à Noé" to null,
            "Voir ça plus tard" to null,
            "Accorder la guitare" to null,
        )
        assertTrue(attendus.size >= 30)
        assertEquals(attendus, attendus.mapValues { choix.nom(it.key) })
    }

    @Test
    fun leChampAnglaisAbsentOuEtrange() {
        val memoire = HashMap<String, String>()
        val choix = ChoixIcone(bibliotheque, memoire::get, memoire::set)
        val etranges = listOf(null, "", "   ", "xyzzy", "une guitare énorme", "a b c d", "<script>", "🎸", "g".repeat(500), "../..")
        for (propose in etranges) assertNull("$propose", choix.nom("Accorder la guitare", propose))
        assertTrue(memoire.isEmpty())
        assertEquals("guitar", choix.nom("Accorder la guitare", "guitar"))
        assertEquals("Café", bibliotheque.anglais("coffee"))
        assertEquals("Lessive", bibliotheque.anglais("washing machine"))
        // La fois suivante, sans l'intelligence ; et le titre n'est pas écrit.
        assertEquals("guitar", choix.nom("Accorder la guitare"))
        assertTrue(memoire.keys.none { "guitare" in it })
        // Les mots français du téléphone passent avant.
        assertEquals("Golf", choix.nom("Golf avec Camille", "guitar"))
    }

    @Test
    fun uneChoseRecueNAPasDIcone() {
        val memoire = HashMap<String, String>()
        val choix = ChoixIcone(bibliotheque, memoire::get, memoire::set)
        assertNull(choix.dessin("Répondre à Camille : golf demain ?", "golf", recue = true))
        assertTrue(memoire.isEmpty())
        assertNotNull(choix.dessin("Golf avec Camille"))
    }

    @Test
    fun touteLaBibliothequeSeLit() {
        assertTrue(bibliotheque.nombre > 1_800)
        for (nom in bibliotheque.noms) assertNotNull(nom, bibliotheque.dessin(nom))
        assertTrue(File("src/main/assets/icones.bin").length() < 600_000)
    }

    @Test
    fun cadences() {
        assertEquals(IMAGES_REPOS, cadence(false, Humeur.REPOS, false, 60_000))
        assertEquals(IMAGES_SOMMEIL, cadence(false, Humeur.DORT, false, 60_000))
        assertEquals(IMAGES_ACTIF, cadence(false, Humeur.REPOS, true, 60_000))
        assertEquals(IMAGES_ACTIF, cadence(false, Humeur.REPOS, false, 100))
        assertEquals(IMAGES_ACTIF, cadence(false, Humeur.ECOUTE, false, 60_000))
        assertEquals(IMAGES_FIXES, cadence(true, Humeur.PARLE, true, 0))
    }
}
