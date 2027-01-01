package fr.rc4st.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.SensCoupe
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.sauvegarde.Apercu
import fr.rc4st.assistant.sauvegarde.InfoSauvegarde
import fr.rc4st.assistant.sauvegarde.Resultat
import fr.rc4st.assistant.ui.Bandeau
import fr.rc4st.assistant.ui.But
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.FluxEcran
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w390dp-h844dp-xhdpi", application = android.app.Application::class)
class CapturesTest {
    @get:Rule
    val regle = createComposeRule()

    private val rien = object : Gestes {}

    private val plein = EtatUi(
        maintenant = CerveauDemo.maintenant,
        zone = CerveauDemo.zone,
        flux = CerveauDemo.flux,
        rappels = CerveauDemo.rappels,
        pret = true,
        dicteePossible = true,
    )

    private fun capturer(nom: String, police: Float = 1f, themes: List<Boolean> = listOf(false, true), vue: @Composable () -> Unit) {
        var sombre = androidx.compose.runtime.mutableStateOf(themes.first())
        regle.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, police)) {
                Theme(sombre.value) { vue() }
            }
        }
        for (s in themes) {
            sombre.value = s
            regle.waitForIdle()
            regle.onRoot().captureRoboImage("build/captures/$nom-${if (s) "sombre" else "clair"}.png")
        }
    }

    private fun ecran(nom: String, etat: EtatUi, police: Float = 1f) =
        capturer(nom, police) { Racine(etat, rien, anime = false) }

    @Test
    fun accueilPlein() = ecran("accueil-plein", plein)

    @Test
    fun accueilPleinGrand() = ecran("accueil-plein-police13", plein, 1.3f)

    @Test
    fun accueilVide() = ecran("accueil-vide", plein.copy(flux = Flux(), rappels = CerveauDemo.soirVide))

    @Test
    fun flux() = ecran("flux", plein.copy(ecran = Ecran.LesFlux))

    @Test
    fun fluxGrand() = ecran("flux-police13", plein.copy(ecran = Ecran.LesFlux), 1.3f)

    @Test
    fun fluxPlusTard() = capturer("flux-plus-tard") {
        FluxEcran(plein.copy(flux = Flux(avance = CerveauDemo.flux.avance, plusTard = CerveauDemo.flux.plusTard)), rien, true)
    }

    @Test
    fun pourquoi() = ecran(
        "pourquoi",
        plein.copy(ecran = Ecran.Explication("rythme:x", true, CerveauDemo.pourquoi, Ecran.LesFlux)),
    )

    @Test
    fun saisie() = ecran("saisie", plein.copy(panneau = Panneau.Saisie("Appeler le garage demain à 14h30")))

    @Test
    fun carteApresSaisie() = ecran(
        "carte-notee",
        plein.copy(
            panneau = Panneau.Notee(
                "x", "Appeler le garage", CerveauDemo.maintenant + 81_000_000L, setOf(Supposition.HEURE_SUPPOSEE), true,
            ),
        ),
    )

    @Test
    fun uneChose() = ecran("une-chose", plein.copy(ecran = Ecran.LesFlux, panneau = Panneau.UneChose(CerveauDemo.colis)))

    @Test
    fun report() = ecran(
        "report",
        plein.copy(ecran = Ecran.LesFlux, panneau = Panneau.UneChose(CerveauDemo.colis, report = true)),
    )

    @Test
    fun reglages() = ecran(
        "reglages",
        plein.copy(ecran = Ecran.Reglages, version = "0.2", sensCoupes = listOf(SensCoupe("rythme", "Ton rythme"))),
    )

    @Test
    fun annulation() = ecran("annulation", plein.copy(ecran = Ecran.LesFlux, bandeau = Bandeau("Fait", "d3")))

    @Test
    fun erreur() = ecran("erreur", plein.copy(erreur = "Le journal est abîmé ou ne correspond pas à la clé."))

    private val reglee = InfoSauvegarde(configuree = true, derniere = CerveauDemo.maintenant - 3_600_000L)
    private val apercu = Apercu(CerveauDemo.maintenant - 86_400_000L, 7, 31, donneesPresentes = true, abimees = false)
    private val reglages = plein.copy(ecran = Ecran.Reglages, version = "0.2")

    @Test
    fun accueilInvitation() = ecran("accueil-invitation", plein.copy(sauvegarde = InfoSauvegarde(invitation = true)))

    @Test
    fun accueilInvitationGrand() =
        ecran("accueil-invitation-police13", plein.copy(sauvegarde = InfoSauvegarde(invitation = true)), 1.3f)

    @Test
    fun accueilAlerte() = ecran("accueil-alerte", plein.copy(sauvegarde = reglee.copy(alerte = true)))

    @Test
    fun accueilVierge() = ecran(
        "accueil-vierge",
        plein.copy(flux = Flux(), rappels = emptyList(), sauvegarde = InfoSauvegarde(vierge = true)),
    )

    @Test
    fun reglagesSauvegarde() = ecran("reglages-sauvegarde", reglages.copy(sauvegarde = reglee))

    @Test
    fun reglagesProbleme() = ecran(
        "reglages-probleme-police13",
        reglages.copy(sauvegarde = reglee.copy(resultat = Resultat.DISPARUE, retourPossible = true)),
        1.3f,
    )

    @Test
    fun phraseNouvelle() = ecran("phrase-nouvelle", plein.copy(ecran = Ecran.Phrase(But.CONFIGURER, Ecran.Reglages)))

    @Test
    fun phraseNouvelleGrand() =
        ecran("phrase-nouvelle-police13", plein.copy(ecran = Ecran.Phrase(But.CONFIGURER, Ecran.Reglages)), 1.3f)

    @Test
    fun phraseFausse() = ecran(
        "phrase-fausse",
        plein.copy(ecran = Ecran.Phrase(But.OUVRIR, Ecran.Accueil, "Phrase incorrecte.")),
    )

    @Test
    fun resume() = ecran("resume", plein.copy(ecran = Ecran.Resume(apercu, Ecran.Reglages)))

    @Test
    fun resumeGrand() = ecran("resume-police13", plein.copy(ecran = Ecran.Resume(apercu, Ecran.Reglages)), 1.3f)

    @Test
    fun refus() = ecran(
        "refus",
        plein.copy(ecran = Ecran.Refus("Ce fichier est incomplet : il a été coupé.", Ecran.Reglages)),
    )
}
