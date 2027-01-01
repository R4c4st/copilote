package fr.rc4st.assistant

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Teintes
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.ui.debutSemaine
import fr.rc4st.assistant.ui.delaiSommeil
import fr.rc4st.assistant.ui.etatVisuel
import fr.rc4st.assistant.voix.VueVoix
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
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
    private var silences = false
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

        override fun taire() {
            if (silences) faits += "taire"
        }

        override fun basculerVoix() {
            faits += "voix"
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

    private fun montrer(etat: EtatUi) {
        regle.setContent { Theme { Racine(etat, gestes, anime = false) } }
        regle.waitForIdle()
    }

    // L'accueil

    @Test
    fun laConstellationEtLesDeuxMots() {
        montrer(etat(listOf(chose(1, "Pharmacie"))))
        regle.onNodeWithContentDescription("Parler à Alma").performClick()
        regle.onNodeWithText("écrire").performClick()
        regle.onNodeWithText("ma journée").performClick()
        // Aucune inscription autour de la constellation.
        regle.onAllNodesWithText("Pharmacie", substring = true, useUnmergedTree = true).assertCountEquals(0)
        assertEquals(listOf("parler", "ecrire", "flux"), faits)
    }

    @Test
    fun pendantLEcouteRienNEstEcrit() {
        montrer(etat(emptyList()).copy(ecoute = VueEcoute("rappeler Paul", 4)))
        regle.onNodeWithText("rappeler Paul").assertDoesNotExist()
        regle.onNodeWithText("écoute", substring = true).assertDoesNotExist()
        regle.onNodeWithText("écrire").assertDoesNotExist()
        regle.onNodeWithContentDescription("Terminer l'écoute").performClick()
        regle.onNodeWithText("c'est noté").performClick()
        regle.onNodeWithText("annuler").performClick()
        assertEquals(listOf("valider", "valider", "annuler"), faits)
    }

    @Test
    fun laToucherQuandElleParleLaFaitTaire() {
        silences = true
        montrer(etat(emptyList()).copy(voix = VueVoix("Bonjour.", ecrit = false)))
        regle.onNodeWithText("Bonjour.").assertDoesNotExist()
        regle.onNodeWithContentDescription("Faire taire Alma").performClick()
        assertEquals(listOf("taire"), faits)
    }

    @Test
    fun sonCoupeSesMotsSAffichent() {
        montrer(etat(emptyList()).copy(voix = VueVoix("C'est noté. Arroser.", ecrit = true, vus = 4)))
        regle.onNodeWithText("C'est noté. Arroser.").assertExists()
    }

    private val notee = Panneau.Notee("x", "Arroser", null)

    @Test
    fun ditAVoixHauteLaCarteNeGardeQueLesActions() {
        montrer(etat(emptyList()).copy(panneau = notee.copy(tue = true)))
        regle.onNodeWithText("Arroser").assertDoesNotExist()
        regle.onNodeWithText("Sans date").assertDoesNotExist()
        regle.onNodeWithText("Changer la date").assertExists()
        regle.onNodeWithText("Annuler").assertExists()
        regle.onNodeWithText("C'est bon").assertExists()
    }

    @Test
    fun sonCoupeLaCarteGardeLeTitre() {
        montrer(etat(emptyList()).copy(panneau = notee))
        regle.onNodeWithText("Arroser").assertExists()
        regle.onNodeWithText("Sans date").assertExists()
    }

    @Test
    fun uneQuestionDiteNeLaisseQueLesChoix() {
        val demande = Panneau.Demande("allume", "Lequel ?", emptyList(), micro = true, dit = "Lequel ?", tue = true)
        montrer(etat(emptyList()).copy(panneau = demande))
        regle.onNodeWithText("Lequel ?").assertDoesNotExist()
        regle.onNodeWithText("« allume »").assertDoesNotExist()
        regle.onNodeWithText("Noter").assertExists()
        regle.onNodeWithText("Ne rien faire").assertExists()
    }

    @Test
    fun chaqueMomentASonVisuel() {
        val e = etat(emptyList())
        assertEquals(EtatVisuel.REPOS, etatVisuel(e))
        assertEquals(EtatVisuel.ECOUTE, etatVisuel(e.copy(ecoute = VueEcoute())))
        assertEquals(EtatVisuel.PENSE, etatVisuel(e.copy(ecoute = VueEcoute(analyse = true))))
        assertEquals(EtatVisuel.PENSE, etatVisuel(e.copy(occupe = true)))
        assertEquals(EtatVisuel.PARLE, etatVisuel(e.copy(voix = VueVoix("a", ecrit = false))))
        assertEquals(EtatVisuel.REPOS, etatVisuel(e.copy(voix = VueVoix("a", ecrit = true, enCours = false))))
        assertEquals(EtatVisuel.PREVIENT, etatVisuel(e.copy(previent = true)))
        assertEquals(EtatVisuel.DORT, etatVisuel(e.copy(dort = true)))
        assertEquals(EtatVisuel.ECOUTE, etatVisuel(e.copy(dort = true, ecoute = VueEcoute())))
    }

    @Test
    fun leSommeilVientPlusViteLaNuit() {
        assertEquals(120_000L, delaiSommeil(LocalTime.of(12, 0)))
        assertEquals(120_000L, delaiSommeil(LocalTime.of(22, 59)))
        assertEquals(20_000L, delaiSommeil(LocalTime.of(23, 0)))
        assertEquals(20_000L, delaiSommeil(LocalTime.of(6, 29)))
        assertEquals(120_000L, delaiSommeil(LocalTime.of(6, 30)))
    }

    @Test
    fun laSemaineCommenceLundi() {
        val lundi = LocalDateTime.of(2027, 1, 11, 0, 0).atZone(CerveauDemo.zone).toInstant().toEpochMilli()
        assertEquals(lundi, debutSemaine(midi, CerveauDemo.zone))
        assertEquals(lundi, debutSemaine(lundi, CerveauDemo.zone))
    }

    @Test
    fun almaParleSeCoupeDansLesReglages() {
        montrer(etat(emptyList()).copy(ecran = Ecran.Reglages, groupesOuverts = setOf("voix")))
        regle.onNodeWithText("Alma parle").performScrollTo().performClick()
        assertEquals(listOf("voix"), faits)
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

    // Contraste : le texte sur ses fonds.

    private fun contraste(a: Color, b: Color): Float {
        val (haut, bas) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (haut + .05f) / (bas + .05f)
    }

    @Test
    fun contrasteSuffisant() {
        val t = Teintes()
        for (fond in listOf(Color(0xFF02040D), Color(0xFF050A24), t.creux, t.carte)) {
            for (texte in listOf(t.texte, t.discret, t.accent, t.ambre)) assertTrue(contraste(texte, fond) >= 4.5f)
        }
    }
}
