package fr.rc4st.assistant

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Espace
import fr.rc4st.assistant.organisation.Filtre
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.Moment
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.ui.Bandeau
import fr.rc4st.assistant.ui.Bouton
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Tout se touche avec un doigt qui tremble : les clics immobiles des autres essais ne voient pas ce défaut. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w390dp-h844dp-xhdpi", application = android.app.Application::class)
class DoigtTest {
    @get:Rule
    val regle = createComposeRule()

    private val faits = mutableListOf<String>()
    private var etat by mutableStateOf(panneau())

    private val gestes = object : Gestes {
        override fun ouvrirTiroir(oui: Boolean) {
            etat = etat.copy(tiroirOuvert = oui)
        }

        override fun filtrer(filtre: Filtre) {
            faits += "filtre ${filtre.libelle}"
        }

        override fun organiser(geste: Geste, message: String) {
            faits += when (geste) {
                is Geste.Fait -> "fait ${geste.id}"
                is Geste.Reporter -> "reporter ${geste.id} ${geste.report}"
                is Geste.Modifier -> "modifier ${geste.tache.id} ${geste.tache.titre}"
                is Geste.Confier -> "confier ${geste.id} ${geste.qui}"
                is Geste.Supprimer -> "supprimer ${geste.id}"
                is Geste.Ajouter -> "ajouter ${geste.tache.titre} ${geste.tache.heure}"
                is Geste.Rouvrir -> "remettre ${geste.id}"
                is Geste.ColisRetire -> "retiré ${geste.id}"
                is Geste.Trancher -> "trancher ${geste.oui}"
                else -> message
            }
        }

        override fun supprimerRendezVous(evenement: String) {
            faits += "retirer $evenement"
        }

        override fun ouvrirRendezVous(rdv: RendezVous) {
            faits += "agenda ${rdv.entree}"
        }

        override fun nePlusLire(proposition: AVerifier) {
            faits += "ne plus lire"
        }

        override fun annulerOrganisation() {
            faits += "annuler"
        }

        override fun ouvrirOrganisation() {
            faits += "organisation"
        }

        override fun brancherAgenda() {
            faits += "agenda à choisir"
        }

        override fun parler() {
            faits += "parler"
        }

        override fun validerEcoute() {
            faits += "valider"
        }

        override fun ecrire() {
            faits += "écrire"
        }

        override fun ouvrirFlux() {
            faits += "ma journée"
        }

        override fun fait() {
            faits += "carte faite"
        }

        override fun fermerPanneau() {
            faits += "fermer la carte"
        }
    }

    private val agenda = AgendaDuTelephone("1", "Perso", "camille@exemple.test", true)

    private fun montrer(depart: EtatUi) {
        etat = depart
        regle.setContent { Theme { Racine(etat, gestes, anime = false) } }
        regle.waitForIdle()
    }

    private fun ouvert(avec: EtatUi = panneau(agenda)) = montrer(avec.copy(tiroirOuvert = true))

    private fun texte(t: String) = regle.onNodeWithText(t)

    private fun toucher(t: String) {
        texte(t).performScrollTo().toucherCommeUnDoigt()
        regle.waitForIdle()
    }

    /** Pour ce qui ne défile pas. */
    private fun appuyer(t: String) {
        texte(t).toucherCommeUnDoigt()
        regle.waitForIdle()
    }

    private fun attendre(vararg attendus: String) = assertEquals(attendus.toList(), faits)

    @Test
    fun leTiroirFermeSOuvreSousUnDoigtQuiTremble() {
        montrer(panneau())
        appuyer("tout voir · 2 de plus")
        assertTrue(etat.tiroirOuvert)
        attendre()
    }

    @Test
    fun lesFiltresEtFermer() {
        ouvert()
        appuyer("pro")
        appuyer("perso")
        appuyer("jour")
        appuyer("Fermer")
        assertFalse(etat.tiroirOuvert)
        attendre("filtre pro", "filtre perso", "filtre jour")
    }

    @Test
    fun uneLigneSOuvreEtSesGestesRepondent() {
        ouvert()
        regle.onNodeWithContentDescription("Cocher Envoyer le devis").toucherCommeUnDoigt()
        toucher("Rappeler ma sœur")
        toucher("Fait")
        toucher("Reporter")
        toucher("Demain matin")
        toucher("Supprimer")
        toucher("Confier")
        regle.onNode(hasSetTextAction() and hasText("À qui ?")).performScrollTo().performTextInput("Alex")
        toucher("Confier à Alex")
        attendre("fait devis", "fait soeur", "reporter soeur DEMAIN_MATIN", "supprimer soeur", "confier soeur Alex")
    }

    @Test
    fun uneLigneGlisseeSeCocheOuSeReporte() {
        ouvert()
        fun tirer(dx: Float, ms: Long) {
            texte("Rappeler ma sœur").performTouchInput {
                down(center)
                repeat(6) {
                    advanceEventTime(ms)
                    moveBy(Offset(dx / 6, 2f))
                }
                up()
            }
            regle.waitForIdle()
        }
        // Un mouvement hésitant ne fait rien ; loin, ou vif, oui.
        tirer(60f, 60)
        attendre()
        tirer(400f, 60)
        tirer(-400f, 60)
        tirer(160f, 8)
        attendre("fait soeur", "reporter soeur DEMAIN_MATIN", "fait soeur")
    }

    @Test
    fun modifierLeTitreLaDateEtLHeure() {
        ouvert()
        toucher("Rappeler ma sœur")
        toucher("Modifier")
        toucher("Sans date")
        assertTrue(ShadowDialog.getLatestDialog() is DatePickerDialog)
        ShadowDialog.getLatestDialog().dismiss()
        toucher("Sans heure")
        assertNotNull(ShadowDialog.getLatestDialog() as? TimePickerDialog)
        ShadowDialog.getLatestDialog().dismiss()
        regle.onNode(hasSetTextAction() and hasText("Rappeler ma sœur")).performTextReplacement("Rappeler Dominique")
        toucher("Enregistrer")
        attendre("modifier soeur Rappeler Dominique")
    }

    @Test
    fun unRendezVousSOuvreOuSeRetireAvecUnOui() {
        val rdv = RendezVous("e1", "Réunion d'agence", etat.maintenant, etat.maintenant, false)
        ouvert(panneau(agenda).copy(rdv = listOf(rdv)))
        toucher("Réunion d'agence")
        toucher("Ouvrir dans l'agenda")
        toucher("Retirer de l'agenda")
        toucher("Oui, le retirer de l'agenda")
        attendre("agenda e1", "retirer e1")
    }

    @Test
    fun leColisMontreSonCodeEtSeRetire() {
        ouvert()
        toucher("Colis Chronopost")
        texte("482913").performScrollTo()
        toucher("Retiré")
        attendre("retiré c1")
    }

    @Test
    fun lesPropositionsLesRegleesEtLeBasDuPanneau() {
        val v = panneau().tiroir
        val pile = listOf(AVerifier("p", "p:zoe", "Apporter les plans", Espace.PRO, 0, false))
        ouvert(panneau().copy(tiroir = v.copy(aVerifier = pile), bandeau = Bandeau("Fait", organisation = true)))
        toucher("Oui")
        toucher("Non")
        toucher("Ne plus lire cette conversation")
        toucher("3 réglées aujourd'hui")
        regle.onAllNodes(hasText("Remettre"))[0].performScrollTo().toucherCommeUnDoigt()
        regle.waitForIdle()
        toucher("Choisir l'agenda")
        toucher("Régler l'organisation")
        appuyer("Annuler")
        attendre("trancher true", "trancher false", "ne plus lire", "remettre f1", "agenda à choisir", "organisation", "annuler")
    }

    @Test
    fun ajouterUneChoseEnUnToucher() {
        ouvert()
        regle.onNode(hasSetTextAction() and hasText("Ajouter une chose")).performTextInput("Acheter du pain")
        toucher("Demain matin")
        attendre("ajouter Acheter du pain 09:00")
    }

    @Test
    fun plusLoinEstDeplieQuandIlYAPeuDeChosesAvantEtSeReplie() {
        val v = panneau().tiroir
        val loin = ligne("loin", "Changer les pneus", "", Moment.PLUS_LOIN, Espace.PERSO)
        ouvert(panneau().copy(tiroir = v.copy(lignes = listOf(v.lignes[1], loin))))
        texte("Changer les pneus").assertExists()
        toucher("PLUS LOIN · 1")
        texte("Changer les pneus").assertDoesNotExist()
        toucher("PLUS LOIN · 1")
        texte("Changer les pneus").assertExists()
    }

    // ---- Glisser le panneau ----

    /** Depuis (x, y) en pixels d'un écran de 780 × 1688, en [pas] mouvements espacés de [ms]. */
    private fun glisser(x: Float, y: Float, dx: Float, dy: Float, pas: Int, ms: Long) {
        regle.onRoot().performTouchInput {
            down(Offset(x, y))
            repeat(pas) {
                advanceEventTime(ms)
                moveBy(Offset(dx / pas, dy / pas))
            }
            up()
        }
        regle.waitForIdle()
    }

    @Test
    fun unPetitCoupVifSuffit() {
        montrer(panneau())
        glisser(390f, 1000f, 0f, -110f, 4, 10)
        assertTrue(etat.tiroirOuvert)
        texte("Fermer").assertExists()
    }

    @Test
    fun longEtLentIlSOuvreAussi() {
        montrer(panneau())
        glisser(390f, 1500f, 0f, -800f, 20, 60)
        assertTrue(etat.tiroirOuvert)
    }

    @Test
    fun abandonneEnCheminIlRevient() {
        montrer(panneau())
        glisser(390f, 1500f, 0f, -120f, 12, 80)
        assertFalse(etat.tiroirOuvert)
        texte("Fermer").assertDoesNotExist()
    }

    @Test
    fun enDiagonaleIlSOuvre() {
        montrer(panneau())
        glisser(200f, 1400f, 250f, -600f, 10, 20)
        assertTrue(etat.tiroirOuvert)
    }

    @Test
    fun depuisLeHautDeLEcranRienNeBouge() {
        montrer(panneau())
        glisser(390f, 500f, 0f, -300f, 6, 10)
        assertFalse(etat.tiroirOuvert)
        attendre()
    }

    @Test
    fun unCoupVersLeBasSurLaPoigneeLeFerme() {
        ouvert()
        regle.onNodeWithContentDescription("Poignée du panneau").performTouchInput {
            down(center)
            repeat(4) {
                advanceEventTime(10)
                moveBy(Offset(0f, 30f))
            }
            up()
        }
        regle.waitForIdle()
        assertFalse(etat.tiroirOuvert)
    }

    private fun charge(): EtatUi {
        val v = panneau().tiroir
        val lignes = (1..20).map { ligne("t$it", "Chose numéro $it", "", Moment.AUJOURDHUI, Espace.PERSO) }
        return panneau().copy(tiroir = v.copy(lignes = lignes))
    }

    @Test
    fun laListeDefilePuisTireeDepuisLeHautElleDescendLePanneau() {
        ouvert(charge())
        // Vers le haut : la liste défile, le panneau reste.
        glisser(390f, 1400f, 0f, -900f, 20, 40)
        assertTrue(etat.tiroirOuvert)
        // Vers le bas tant qu'elle n'est pas en haut : elle seule bouge.
        glisser(390f, 700f, 0f, 250f, 10, 60)
        assertTrue(etat.tiroirOuvert)
        // Arrivée en haut, elle emporte le panneau.
        glisser(390f, 700f, 0f, 900f, 20, 40)
        glisser(390f, 700f, 0f, 900f, 10, 20)
        assertFalse(etat.tiroirOuvert)
    }

    @Test
    fun toucherAuDessusLeFerme() {
        ouvert()
        regle.onRoot().performTouchInput { appuiTremblant(Offset(390f, 60f)) }
        regle.waitForIdle()
        assertFalse(etat.tiroirOuvert)
        attendre()
    }

    // ---- L'écoute ne part que d'elle ----

    private fun visage() = regle.onNodeWithContentDescription("Parler à Alma")

    @Test
    fun unAppuiBrefSurSonVisageOuvreLEcoute() {
        montrer(panneau())
        visage().toucherCommeUnDoigt()
        attendre("parler")
    }

    @Test
    fun leResteDeLaGrilleNeFaitRien() {
        montrer(panneau())
        regle.onRoot().performTouchInput {
            appuiTremblant(Offset(40f, 1000f))
            advanceEventTime(500)
            appuiTremblant(Offset(740f, 500f))
        }
        regle.waitForIdle()
        attendre()
        assertFalse(etat.tiroirOuvert)
    }

    @Test
    fun unDoigtQuiBougeOuQuiResteNOuvrePasLEcoute() {
        montrer(panneau())
        visage().performTouchInput {
            down(center)
            advanceEventTime(30)
            moveBy(Offset(60f, 0f))
            advanceEventTime(30)
            up()
        }
        visage().performTouchInput {
            down(center)
            advanceEventTime(900)
            up()
        }
        regle.waitForIdle()
        attendre()
    }

    @Test
    fun panneauOuvertSonVisageNEcoutePas() {
        montrer(panneau())
        val ou = visage().fetchSemanticsNode().boundsInRoot.center
        etat = etat.copy(tiroirOuvert = true)
        regle.waitForIdle()
        regle.onRoot().performTouchInput { appuiTremblant(ou) }
        regle.waitForIdle()
        assertFalse("parler" in faits)
        faits.clear()
        regle.onRoot().performTouchInput { appuiTremblant(Offset(ou.x, 60f)) }
        regle.waitForIdle()
        assertFalse(etat.tiroirOuvert)
        attendre()
    }

    @Test
    fun uneEcouteSeValideDePartout() {
        montrer(panneau().copy(ecoute = VueEcoute("Rappeler Camille", 4)))
        regle.onRoot().performTouchInput { appuiTremblant(Offset(40f, 1000f)) }
        regle.waitForIdle()
        attendre("valider")
    }

    // ---- Les boutons principaux des autres écrans ----

    @Test
    fun lAccueilEtSesCartesRepondentAussi() {
        montrer(panneau())
        appuyer("écrire")
        appuyer("ma journée")
        etat = etat.copy(panneau = Panneau.UneChose(Chose("c", "Rendre le livre", null)))
        regle.waitForIdle()
        toucher("Fait")
        attendre("écrire", "ma journée", "carte faite")
    }

    // ---- La preuve : l'ancien panneau consommait tout ----

    @Composable
    private fun AncienPanneau() = Box(
        Modifier.size(300.dp)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) { Bouton("Ancien") { faits += "ancien" } }

    @Test
    fun lAncienPanneauAttrapeParLeClicImmobileEtRateLeDoigt() {
        regle.setContent { Theme { AncienPanneau() } }
        texte("Ancien").toucherCommeUnDoigt()
        regle.waitForIdle()
        attendre()
        texte("Ancien").performClick()
        regle.waitForIdle()
        attendre("ancien")
    }
}
