package fr.rc4st.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.ui.Boite
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Teintes
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.ui.court
import fr.rc4st.assistant.ui.entreeVisuel
import fr.rc4st.assistant.ui.etoilesDuJour
import fr.rc4st.assistant.ui.placer
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w360dp-h740dp-xhdpi", application = android.app.Application::class)
class AccueilTest {
    @get:Rule
    val regle = createComposeRule()

    private val faits = mutableListOf<String>()
    private val gestes = object : Gestes {
        override fun parler() {
            faits += "parler"
        }

        override fun ecrire() {
            faits += "ecrire"
        }

        override fun ouvrirFlux() {
            faits += "flux"
        }

        override fun ouvrirReglages() {
            faits += "reglages"
        }

        override fun choisir(chose: Chose) {
            faits += "choisir ${chose.id}"
        }

        override fun validerEcoute() {
            faits += "valider"
        }

        override fun annulerEcoute() {
            faits += "annuler"
        }

        override fun glisser(chose: Chose, fait: Boolean) {
            faits += "${if (fait) "fait" else "demain"} ${chose.id}"
        }
    }

    private val midi = CerveauDemo.maintenant
    private fun chose(i: Int, titre: String, dans: Long = i * 3_600_000L) = Chose("c$i", titre, midi + dans)

    private fun etat(choses: List<Chose>) = EtatUi(
        maintenant = midi,
        zone = CerveauDemo.zone,
        flux = Flux(avance = CerveauDemo.flux.avance.copy(enRetard = emptyList(), aujourdhui = choses, sansDate = emptyList())),
        pret = true,
    )

    private fun montrer(etat: EtatUi, police: Float = 1f) {
        regle.setContent { Grand(police) { Racine(etat, gestes, anime = false) } }
        regle.waitForIdle()
    }

    @Composable
    private fun Grand(police: Float, vue: @Composable () -> Unit) {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, police)) { Theme { vue() } }
    }

    // Les étoiles du jour

    @Test
    fun retardsPuisHeuresSixAuPlus() {
        val flux = Flux(
            avance = CerveauDemo.flux.avance.copy(
                enRetard = listOf(chose(0, "Vieux", -86_400_000L)),
                aujourdhui = (1..8).map { chose(it, "Chose $it") },
                sansDate = emptyList(),
            ),
        )
        val rdv = listOf(
            RendezVous("r", "Dentiste", midi + 5_400_000L, midi + 7_000_000L, false),
            RendezVous("j", "Congé", midi - 1000, midi + 90_000_000L, true),
            RendezVous("p", "Passé", midi - 7_200_000L, midi - 3_600_000L, false),
        )
        val e = etoilesDuJour(flux, rdv, midi, CerveauDemo.zone)
        assertEquals(listOf("c0", "c1", "rdv:r:${midi + 5_400_000L}", "c2", "c3", "c4"), e.map { it.cle })
        assertEquals("en retard", e[0].quand)
    }

    @Test
    fun uneEtiquetteNeCoupeJamaisUnMot() {
        assertEquals("Appeler Paul", court("Appeler Paul"))
        val long = "Rappeler le garage pour la révision des trente mille kilomètres avant les vacances"
        val c = court(long)
        assertTrue(c.endsWith(" …"))
        assertTrue(long.startsWith(c.removeSuffix(" …") + " "))
    }

    // Le placement

    private fun verifier(points: List<Pair<Float, Float>>, tailles: List<Pair<Float, Float>>, cadre: Boite) {
        val boites = placer(points, tailles, cadre, 16f)
        boites.forEachIndexed { i, b ->
            assertNotNull("étiquette $i sans place", b)
            assertTrue("étiquette $i hors cadre", b!!.dans(cadre))
            boites.take(i).forEach { assertTrue("étiquettes $i superposées", !b.touche(it!!)) }
        }
    }

    @Test
    fun deUneASixEtoilesMemeSerrees() {
        val cadre = Boite(8f, 180f, 344f, 430f)
        val hasard = Random(3)
        repeat(300) {
            val n = 1 + hasard.nextInt(6)
            val points = List(n) { 40f + hasard.nextFloat() * 280 to 200f + hasard.nextFloat() * 380 }
            verifier(points, List(n) { 90f + hasard.nextFloat() * 80 to 20f + hasard.nextFloat() * 40 }, cadre)
        }
        verifier(List(6) { 180f to 400f }, List(6) { 170f to 50f }, cadre)
    }

    @Test
    fun uneEtiquetteGardeSonCote() {
        val avant = arrayOfNulls<Int>(1)
        val cadre = Boite(0f, 0f, 360f, 600f)
        placer(listOf(180f to 590f), listOf(100f to 20f), cadre, 16f, avant)
        val garde = avant[0]
        placer(listOf(180f to 300f), listOf(100f to 20f), cadre, 16f, avant)
        assertEquals(garde, avant[0])
    }

    private fun etiquettesSeparees(police: Float) {
        val titres = listOf(
            "Sortir les poubelles", "Rappeler le garage pour la révision avant les vacances", "Pharmacie",
            "Envoyer le dossier à la mairie de Bourg-Exemple", "Arroser", "Réserver la table de samedi soir",
        )
        montrer(etat(titres.mapIndexed { i, t -> chose(i + 1, t, (i + 1) * 900_000L) }), police)
        val boites = regle.onAllNodesWithTag("etiquette", useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }
        assertEquals(6, boites.size)
        val ecran = regle.onAllNodesWithTag("etiquette", useUnmergedTree = true).fetchSemanticsNodes()[0].root
        assertNotNull(ecran)
        boites.forEachIndexed { i, b ->
            assertTrue("étiquette $i coupée", b.left >= 0 && b.right <= 720 && b.top >= 0 && b.bottom <= 1480)
            boites.take(i).forEach { assertTrue("étiquettes $i superposées", !b.overlaps(it)) }
        }
    }

    @Test
    fun sixEtiquettesA360() = etiquettesSeparees(1f)

    @Test
    fun sixEtiquettesEnGrandTexte() = etiquettesSeparees(1.3f)

    // L'accueil

    @Test
    fun leMicroLaPoussiereEtLeBasDeLEcran() {
        montrer(etat(listOf(chose(1, "Pharmacie"))))
        regle.onNodeWithContentDescription("Parler").performClick()
        regle.onNodeWithText("Écrire").performClick()
        regle.onNodeWithText("Ma journée").performClick()
        // Entre la phrase et le bas : la poussière.
        regle.onRoot().performTouchInput { down(centerLeft.copy(x = 12f)); up() }
        assertEquals(listOf("parler", "ecrire", "flux", "parler"), faits)
    }

    @Test
    fun uneEtoileSOuvre() {
        montrer(etat(listOf(chose(1, "Pharmacie"))))
        regle.onNodeWithContentDescription("Pharmacie, 11 h 30").performClick()
        assertEquals(listOf("choisir c1"), faits)
    }

    @Test
    fun pendantLEcouteLesMotsAnnulerEtCEstNote() {
        montrer(etat(emptyList()).copy(ecoute = VueEcoute("rappeler Paul", 4)))
        regle.onNodeWithText("rappeler Paul").assertExists()
        regle.onNodeWithText("Je t'écoute · 0:04").assertExists()
        regle.onNodeWithText("c'est noté").performClick()
        regle.onNodeWithText("annuler").performClick()
        assertEquals(listOf("valider", "annuler"), faits)
    }

    @Test
    fun chaqueMomentASonVisuel() {
        val e = etat(emptyList())
        assertEquals(EtatVisuel.VEILLE, entreeVisuel(e, emptyList()).etat)
        assertEquals(EtatVisuel.ECOUTE, entreeVisuel(e.copy(ecoute = VueEcoute()), emptyList()).etat)
        assertEquals(EtatVisuel.ANALYSE, entreeVisuel(e.copy(ecoute = VueEcoute(analyse = true)), emptyList()).etat)
        assertEquals(EtatVisuel.ANALYSE, entreeVisuel(e.copy(occupe = true), emptyList()).etat)
        val notee = Panneau.Notee("x", "Pharmacie", null)
        assertEquals(EtatVisuel.REPONSE, entreeVisuel(e.copy(panneau = notee), emptyList()).etat)
        val demande = Panneau.Demande("x", "Noter, ou faire ?", emptyList())
        assertEquals(EtatVisuel.QUESTION, entreeVisuel(e.copy(panneau = demande), emptyList()).etat)
    }

    // Ma journée

    private val journee get() = etat(listOf(chose(1, "Pharmacie"))).copy(ecran = Ecran.LesFlux)

    @Test
    fun glisserADroiteFaitAGaucheDemain() {
        montrer(journee)
        regle.onNodeWithTag("glisse:c1").performTouchInput { swipeRight() }
        regle.onNodeWithTag("glisse:c1").performTouchInput { swipeLeft() }
        assertEquals(listOf("fait c1", "demain c1"), faits)
    }

    @Test
    fun lesMemesGestesSansGlisser() {
        montrer(journee)
        val actions = regle.onNodeWithText("Pharmacie").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Fait", "Reporter à demain"), actions.map { it.label })
        regle.runOnIdle { actions.forEach { it.action() } }
        assertEquals(listOf("fait c1", "demain c1"), faits)
    }

    @Test
    fun reglagesDepuisMaJournee() {
        montrer(journee)
        regle.onNodeWithText("Réglages").performClick()
        assertEquals(listOf("reglages"), faits)
    }

    // Contraste : le texte sur ses fonds, y compris le voile devant la poussière la plus claire.

    private fun contraste(a: Color, b: Color): Float {
        val (haut, bas) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (haut + .05f) / (bas + .05f)
    }

    @Test
    fun contrasteSuffisant() {
        val t = Teintes()
        for (fond in listOf(Color.Black, t.creux, t.carte)) {
            for (texte in listOf(t.texte, t.discret, t.accent, t.ambre)) assertTrue(contraste(texte, fond) >= 4.5f)
        }
        val voile = Color.Black.copy(alpha = .68f).compositeOver(Color(0xFF9C8CF0))
        for (texte in listOf(t.texte, t.ambre)) assertTrue("$texte", contraste(texte, voile) >= 4.5f)
    }
}
