package fr.rc4st.assistant

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.Reglages
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.ui.TiroirFerme
import fr.rc4st.assistant.ui.TiroirOuvert
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w390dp-h844dp-xhdpi", application = android.app.Application::class)
class PanneauTest {
    @get:Rule
    val regle = createComposeRule()

    private val faits = mutableListOf<String>()
    private val gestes = object : Gestes {
        override fun ouvrirTiroir(oui: Boolean) {
            faits += "tiroir $oui"
        }

        override fun organiser(geste: Geste, message: String) {
            faits += when (geste) {
                is Geste.Fait -> "fait ${geste.id}"
                is Geste.ColisRetire -> "retiré ${geste.id}"
                else -> message
            }
        }

        override fun supprimerRendezVous(evenement: String) {
            faits += "supprimer $evenement"
        }

        override fun annulerRecherche() {
            faits += "arrêter"
        }

        override fun activerAppels(oui: Boolean) {
            faits += "appels $oui"
        }

        override fun reglerOrganisation(reglages: Reglages) {
            faits += "accepte ${reglages.accepte}"
        }
    }

    private fun montrer(vue: @Composable () -> Unit) {
        regle.setContent { Theme { vue() } }
        regle.waitForIdle()
    }

    @Test
    fun fermeIlMontreTroisChosesEtJamaisLeCode() {
        montrer { TiroirFerme(panneau(), gestes) }
        regle.onNodeWithText("482913").assertDoesNotExist()
        regle.onNodeWithText("Commander les badges").assertDoesNotExist()
        regle.onNodeWithText("tout voir", substring = true).performClick()
        assertEquals(listOf("tiroir true"), faits)
    }

    @Test
    fun ouvertOnGlisseOuOnTouchePourDireFait() {
        montrer { TiroirOuvert(panneau(), gestes) }
        regle.onNodeWithText("Envoyer le devis").performTouchInput { swipeRight() }
        regle.onNodeWithText("Rappeler ma sœur").performClick()
        regle.onNodeWithText("Fait").performClick()
        regle.onNodeWithText("482913").assertExists()
        regle.onNodeWithText("Retiré").performScrollTo().performClick()
        assertEquals(listOf("fait devis", "fait soeur", "retiré c1"), faits)
    }

    @Test
    fun retirerUnRendezVousDemandeUnOui() {
        val perso = AgendaDuTelephone("1", "Perso", "camille@exemple.test", true)
        montrer { TiroirOuvert(panneau(perso), gestes) }
        regle.onNodeWithText("Réunion d'agence").performClick()
        regle.onNodeWithText("Retirer de l'agenda").performScrollTo().performClick()
        regle.onNodeWithText("Oui, le retirer de l'agenda").performScrollTo().performClick()
        assertEquals(listOf("supprimer e1"), faits)
    }

    @Test
    fun lesAppelsManquesSontCoupesDOrigine() {
        montrer { Racine(panneau().copy(ecran = Ecran.Organisation), gestes, anime = false) }
        regle.onNodeWithText("Appels manqués").assertIsOff().performClick()
        assertEquals(listOf("appels true"), faits)
    }

    @Test
    fun uneSuiteDeRechercheSArreteDUnToucher() {
        montrer { Racine(panneau().copy(recherche = true), gestes, anime = false) }
        regle.onNodeWithText("La recherche continue · arrêter").performClick()
        assertEquals(listOf("arrêter"), faits)
    }

    @Test
    fun rienNEstLuAvantLAccord() {
        montrer { Racine(panneau().copy(ecran = Ecran.Organisation, maintenant = CerveauDemo.maintenant), gestes, anime = false) }
        regle.onNodeWithText("Lire les personnes cochées").assertDoesNotExist()
        regle.onNodeWithText("J'accepte").performScrollTo().performClick()
        assertEquals(listOf("accepte true"), faits)
    }
}
