package fr.rc4st.assistant

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import fr.rc4st.assistant.executeurs.Appareil
import fr.rc4st.assistant.executeurs.Sorte
import fr.rc4st.assistant.maison.ReglageMaison
import fr.rc4st.assistant.maison.VueMaison
import fr.rc4st.assistant.prise.Candidat
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-rFR-w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ThermostatTest {
    @get:Rule
    val regle = createComposeRule()

    @Test
    fun `quitter juste apres + envoie quand meme le reglage`() {
        val salon = Appareil("climate.salon", "Thermostat salon", "heat", temperature = 18.5, consigne = 20.0)
        val etat = mutableStateOf(
            EtatUi(
                0, ZoneId.of("Europe/Paris"), ecran = Ecran.Maison, pret = true,
                maison = ReglageMaison(true, "https://maison.exemple.test", "", listOf(Candidat(salon.id, salon.nom, ""))),
                vueMaison = VueMaison(appareils = listOf(salon)),
            ),
        )
        val recus = ArrayList<GesteMaison>()
        val gestes = object : Gestes {
            override fun agirMaison(geste: GesteMaison, libelle: String) {
                recus += geste
            }
        }
        regle.setContent { Theme { Racine(etat.value, gestes, anime = false) } }
        regle.mainClock.autoAdvance = false
        regle.onNodeWithContentDescription("Monter Thermostat salon").performClick()
        regle.mainClock.advanceTimeBy(100)
        etat.value = etat.value.copy(ecran = Ecran.Accueil)
        regle.mainClock.autoAdvance = true
        regle.waitForIdle()
        assertEquals(listOf(GesteMaison.Regler(listOf(salon.id), 20.5, null)), recus)
    }
}
