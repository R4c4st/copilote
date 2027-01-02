package fr.rc4st.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.voix.VueVoix

@Composable
fun Racine(
    etat: EtatUi,
    gestes: Gestes,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    parole: () -> Float = { -1f },
) {
    // La même d'un écran à l'autre : elle ne recommence pas à chaque retour.
    val scene = remember { Scene() }
    Box(Modifier.fillMaxSize()) {
        val restaure = etat.ecran !== etat.ecran.origine()
        when {
            etat.erreur != null && !restaure -> Erreur(etat.erreur, gestes)
            etat.verrouille -> Verrouille(gestes)
            restaure -> EcranSauvegarde(etat, gestes)
            !etat.pret -> Fond()
            else -> {
                when (val e = etat.ecran) {
                    Ecran.Accueil -> Accueil(etat, gestes, anime, niveau, scene = scene, parole = parole)
                    Ecran.LesFlux -> FluxEcran(etat, gestes)
                    Ecran.Reglages -> Reglages(etat, gestes)
                    Ecran.Cerveau -> ReglagesCerveau(etat, gestes)
                    Ecran.CePart -> CePart(etat, gestes)
                    Ecran.Nouveautes -> EcranNouveautes(etat, gestes)
                    Ecran.Connecteurs -> ReglagesConnecteurs(etat, gestes)
                    Ecran.Carnet -> EcranCarnet(etat, gestes)
                    Ecran.Import -> EcranImport(etat, gestes)
                    Ecran.Observation -> ReglagesObservation(etat, gestes)
                    Ecran.Maison -> PanneauMaison(etat, gestes)
                    Ecran.Organisation -> ReglagesOrganisation(etat, gestes)
                    is Ecran.ReglagesMaison -> ReglagesMaison(etat, e, gestes)
                    is Ecran.Explication -> PourquoiEcran(etat, e, gestes)
                    is Ecran.Agendas -> ChoixAgendas(e, gestes)
                    // Traités plus haut.
                    is Ecran.Phrase, is Ecran.Resume, is Ecran.Refus -> {}
                }
                if (etat.ecran == Ecran.Accueil && etat.tiroirOuvert && etat.tiroir.branche) TiroirOuvert(etat, gestes)
                if (!etat.poseEnBas()) etat.panneau?.let { Feuille(etat, it, gestes) }
                // Sur l'accueil, le bandeau prend place au-dessus de la barre du bas.
                if (etat.ecran != Ecran.Accueil) {
                    etat.bandeau?.let { Barre(it, gestes, Modifier.align(Alignment.BottomCenter).safeDrawingPadding()) }
                }
            }
        }
    }
}

@Composable
fun Barre(bandeau: Bandeau, gestes: Gestes, modifier: Modifier = Modifier, voix: VueVoix? = null) {
    val t = LocalTeintes.current
    // Ce qu'Alma dit ne s'écrit pas une seconde fois.
    val message = bandeau.message.takeUnless { tu(bandeau.tue, bandeau.dit, voix) }
    val forme = RoundedCornerShape(24.dp)
    val boutons = bandeau.pourquoi != null || bandeau.defaire != null
    if (message == null && !boutons && bandeau.annuler == null) return
    if (boutons) {
        // Le message au-dessus, les boutons dessous : rien ne s'écrase en grand texte.
        Column(
            modifier
                .padding(16.dp)
                .fillMaxWidth()
                .background(t.carte, forme)
                .border(1.dp, t.bord, forme)
                .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            message?.let { Text(it, Modifier.padding(top = 12.dp, end = 12.dp), style = style(15)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                bandeau.pourquoi?.let { cle -> BoutonTexte("Pourquoi ?") { gestes.pourquoiAction(cle) } }
                bandeau.defaire?.let { cle -> BoutonTexte("Annuler", couleur = t.accent) { gestes.defaireMaison(cle) } }
            }
        }
    } else Row(
        modifier
            .padding(16.dp)
            .fillMaxWidth()
            .background(t.carte, forme)
            .border(1.dp, t.bord, forme)
            .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message.orEmpty(), Modifier.weight(1f).padding(vertical = 12.dp), style = style(15))
        bandeau.annuler?.let { id ->
            BoutonTexte("Annuler", couleur = t.accent) { gestes.annuler(id) }
        }
        if (bandeau.organisation) BoutonTexte("Annuler", couleur = t.accent, action = gestes::annulerOrganisation)
    }
}
