package fr.rc4st.assistant.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.rendu.Visuel
import fr.rc4st.assistant.voix.VueVoix

/** Ce que le visuel doit montrer pour cet état de l'écran. La naissance d'une étoile est l'affaire de la scène. */
fun etatVisuel(etat: EtatUi): EtatVisuel {
    val ecoute = etat.ecoute
    return when {
        ecoute != null -> if (ecoute.analyse) EtatVisuel.PENSE else EtatVisuel.ECOUTE
        etat.previent -> EtatVisuel.PREVIENT
        etat.voix?.enCours == true -> EtatVisuel.PARLE
        etat.occupe -> EtatVisuel.PENSE
        etat.dort -> EtatVisuel.DORT
        else -> EtatVisuel.REPOS
    }
}

/** Le fond du prototype. */
val Ciel = Brush.verticalGradient(0f to Color(0xFF02040D), .55f to Color(0xFF030717), 1f to Color(0xFF050A24))

@Composable
fun Accueil(
    etat: EtatUi,
    gestes: Gestes,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    mots: () -> Int = { 0 },
    parole: () -> Float = { -1f },
    scene: Scene = remember { Scene() },
) {
    var dernierGeste by remember { mutableLongStateOf(0L) }
    var basPris by remember { mutableIntStateOf(0) }
    val actuel by rememberUpdatedState(etat)
    val densite = LocalDensity.current.density

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Ciel)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        dernierGeste = SystemClock.elapsedRealtime()
                        gestes.geste()
                    }
                }
            },
    ) {
        val hauteur = maxHeight
        val carte = etat.poseEnBas()
        Visuel(
            Entree(
                etatVisuel(etat), etat.faites, (etat.panneau as? Panneau.Notee)?.id,
                if (carte) basPris / densite else 0f,
            ),
            scene,
            anime = anime,
            niveau = niveau,
            mots = mots,
            parole = parole,
            dernierGeste = { dernierGeste },
        )
        // Toucher la constellation, c'est parler ; le reste dépend de ce qu'elle fait.
        val libelle = when {
            etat.ecoute != null -> "Terminer l'écoute"
            etat.voix?.enCours == true || etat.previent -> "Faire taire Alma"
            etat.panneau != null && !etat.panneau.attendUneReponse -> "Fermer"
            else -> "Parler à Alma"
        }
        Box(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    val e = actuel
                    val ecoute = e.ecoute
                    when {
                        ecoute != null -> if (!ecoute.analyse) gestes.validerEcoute()
                        e.occupe -> {}
                        e.voix?.enCours == true || e.previent -> gestes.taire()
                        e.panneau != null && !e.panneau.attendUneReponse -> {
                            gestes.taire()
                            gestes.fermerPanneau()
                        }
                        else -> {
                            gestes.taire()
                            gestes.parler()
                        }
                    }
                }
                .semantics { contentDescription = libelle },
        )
        if (etat.ecoute == null && etat.panneau == null) EnHaut(etat, gestes, Modifier.align(Alignment.TopCenter))
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { basPris = it.height }
                .then(
                    if (carte) {
                        Modifier
                            .background(Brush.verticalGradient(0f to Color.Transparent, .25f to Color(0xC0030717), 1f to Color(0xFF050A24)))
                            // Entre les boutons, un toucher raté n'ouvre pas le micro.
                            .pointerInput(Unit) { detectTapGestures {} }
                    } else Modifier,
                )
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val ecoute = etat.ecoute
            etat.voix?.takeIf { it.ecrit && ecoute == null }?.let { Paroles(it) }
            when {
                ecoute != null -> {}
                carte -> CarteEnBas(etat, gestes, Modifier.heightIn(max = hauteur * .55f))
                else -> etat.bandeau?.let { Barre(it, gestes, Modifier.padding(bottom = 12.dp), etat.voix) }
            }
            when {
                ecoute != null && !ecoute.analyse ->
                    BarreDuBas("annuler", gestes::annulerEcoute, "c'est noté", gestes::validerEcoute, true)
                ecoute == null && !carte -> BarreDuBas("écrire", gestes::ecrire, "ma journée", gestes::ouvrirFlux, false)
            }
        }
    }
}

/** La phrase du moment, fine et discrète. Les alertes ne paraissent que s'il y a un souci. */
@Composable
private fun EnHaut(etat: EtatUi, gestes: Gestes, modifier: Modifier) {
    val t = LocalTeintes.current
    val resume = resumer(etat.flux, etat.rappels, etat.maintenant, etat.zone, etat.rdv)
    Column(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 30.dp, end = 30.dp, top = 40.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            (resume.titre ?: resume.silence.orEmpty()).replace('\n', ' '),
            Modifier.semantics { heading() },
            style = style(20, couleur = t.discret),
            textAlign = TextAlign.Center,
        )
        if (etat.notificationsCoupees) {
            BoutonTexte("Notifications coupées : autoriser", couleur = t.accent, marge = 0.dp, action = gestes::reglagesNotifications)
        }
        LigneSauvegarde(etat, gestes)
        etat.alerteSource?.let {
            BoutonTexte("$it Voir", couleur = t.accent, marge = 0.dp, action = gestes::ouvrirObservation)
        }
    }
}

/** Son coupé : ses mots un à un, sans que la phrase bouge. */
@Composable
private fun Paroles(voix: VueVoix) {
    val couleur = LocalTeintes.current.texte
    val phrase = buildAnnotatedString {
        voix.texte.split(' ').forEachIndexed { i, mot ->
            if (i > 0) append(' ')
            withStyle(SpanStyle(color = if (i < voix.vus) couleur else Color.Transparent)) { append(mot) }
        }
    }
    Text(
        phrase,
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = style(21),
        textAlign = TextAlign.Center,
    )
}

/** Deux mots discrets : écrire et ma journée ; pendant l'écoute, annuler et c'est noté. */
@Composable
private fun BarreDuBas(gauche: String, aGauche: () -> Unit, droite: String, aDroite: () -> Unit, ecoute: Boolean) {
    val t = LocalTeintes.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        BoutonTexte(gauche, couleur = t.discret, action = aGauche)
        BoutonTexte(droite, couleur = if (ecoute) t.accent else t.discret, action = aDroite)
    }
}
