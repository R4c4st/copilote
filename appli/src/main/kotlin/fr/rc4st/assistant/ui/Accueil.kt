package fr.rc4st.assistant.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.observation.Vue
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.EtatVisuel
import fr.rc4st.assistant.rendu.Visuel

/** Ce que le visuel doit montrer pour cet état de l'écran. */
fun entreeVisuel(etat: EtatUi, etoiles: List<EtoileJour>): Entree {
    val ecoute = etat.ecoute
    val panneau = etat.panneau
    val visuel = when {
        ecoute != null -> if (ecoute.analyse) EtatVisuel.ANALYSE else EtatVisuel.ECOUTE
        etat.occupe -> EtatVisuel.ANALYSE
        panneau is Panneau.Notee -> EtatVisuel.REPONSE
        panneau is Panneau.Demande -> EtatVisuel.QUESTION
        else -> EtatVisuel.VEILLE
    }
    val choisie = (panneau as? Panneau.UneChose)?.chose?.id?.takeIf { etat.poseEnBas() }
    return Entree(visuel, etoiles.map { it.cle }, choisie)
}

@Composable
fun Accueil(etat: EtatUi, gestes: Gestes, anime: Boolean = true, niveau: () -> Float = { 0f }) {
    val etoiles = remember(etat.flux, etat.rdv, etat.maintenant, etat.zone) {
        etoilesDuJour(etat.flux, etat.rdv, etat.maintenant, etat.zone)
    }
    var places by remember { mutableStateOf(emptyMap<String, Pair<Float, Float>>()) }
    var dernierGeste by remember { mutableLongStateOf(0L) }
    var hautPris by remember { mutableIntStateOf(0) }
    var basPris by remember { mutableIntStateOf(0) }
    val actuel by rememberUpdatedState(etat)
    val calme = etat.ecoute == null && !etat.occupe && etat.panneau == null

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        dernierGeste = SystemClock.elapsedRealtime()
                    }
                }
            },
    ) {
        val hauteur = maxHeight
        Visuel(
            entreeVisuel(etat, etoiles),
            anime = anime,
            niveau = niveau,
            dernierGeste = { dernierGeste },
            places = { places = it },
        )
        // Toucher la poussière, c'est parler ; sur une carte, c'est la fermer.
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures {
                    when {
                        actuel.ecoute != null || actuel.occupe -> {}
                        actuel.panneau != null -> gestes.fermerPanneau()
                        else -> gestes.parler()
                    }
                }
            },
        )
        if (calme) {
            Etoiles(
                etoiles, { places }, { hautPris }, { basPris },
                { e -> e.chose?.let(gestes::choisir) ?: e.rdv?.let(gestes::ouvrirRendezVous) },
            )
        }
        if (calme) {
            EnHaut(etat, gestes, Modifier.align(Alignment.TopCenter).onSizeChanged { hautPris = it.height })
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { basPris = it.height }
                .background(Brush.verticalGradient(0f to Color.Transparent, .32f to Color.Black.copy(alpha = .72f), 1f to Color.Black))
                // Entre les boutons, un toucher raté n'ouvre pas le micro.
                .pointerInput(Unit) { detectTapGestures {} }
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val ecoute = etat.ecoute
            when {
                ecoute != null -> EnEcoute(ecoute)
                etat.poseEnBas() -> CarteEnBas(etat, gestes, Modifier.heightIn(max = hauteur * .55f))
                else -> {
                    etat.bandeau?.let { Barre(it, gestes, Modifier.padding(bottom = 12.dp)) }
                    val resume = resumer(etat.flux, etat.rappels, etat.maintenant, etat.zone, etat.rdv)
                    (resume.pilule?.takeIf { it != "Ma journée" } ?: ligneDiscrete(etat.vue))?.let {
                        BoutonTexte(it, couleur = LocalTeintes.current.ambre, action = gestes::ouvrirFlux)
                    }
                }
            }
            when {
                ecoute != null && !ecoute.analyse -> BarreDuBas(
                    "annuler", gestes::annulerEcoute, "c'est noté", gestes::validerEcoute, gestes::validerEcoute, true,
                )
                ecoute == null && !etat.poseEnBas() -> BarreDuBas(
                    "Écrire", gestes::ecrire, "Ma journée", gestes::ouvrirFlux, gestes::parler, false,
                )
            }
        }
    }
}

/** La phrase du haut, sur un voile noir pour rester lisible devant la poussière. */
@Composable
private fun EnHaut(etat: EtatUi, gestes: Gestes, modifier: Modifier) {
    val t = LocalTeintes.current
    val resume = resumer(etat.flux, etat.rappels, etat.maintenant, etat.zone, etat.rdv)
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .92f), .7f to Color.Black.copy(alpha = .72f), 1f to Color.Transparent))
            .statusBarsPadding()
            .padding(start = 26.dp, end = 26.dp, top = 48.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            resume.titre ?: resume.silence.orEmpty(),
            Modifier.semantics { heading() },
            style = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light, color = t.texte),
        )
        resume.sousTitre?.let { Text(it, style = style(16, couleur = t.discret)) }
        if (etat.notificationsCoupees) {
            BoutonTexte("Notifications coupées : autoriser", couleur = t.accent, marge = 0.dp, action = gestes::reglagesNotifications)
        }
        LigneSauvegarde(etat, gestes)
        etat.alerteSource?.let {
            BoutonTexte("$it Voir", couleur = t.accent, marge = 0.dp, action = gestes::ouvrirObservation)
        }
    }
}

/** Les mots au fil de la voix. */
@Composable
private fun EnEcoute(ecoute: VueEcoute) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (ecoute.mots.isNotBlank()) {
            // Une longue dictée défile : on montre toujours la fin.
            val defilement = rememberScrollState()
            Box(Modifier.heightIn(max = 180.dp).verticalScroll(defilement, reverseScrolling = true)) {
                Text(
                    ecoute.mots,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = style(25, FontWeight.Medium),
                    textAlign = TextAlign.Center,
                )
            }
        }
        Discret(
            if (ecoute.analyse) "Je regarde…"
            else "Je t'écoute · %d:%02d".format(ecoute.secondes / 60, ecoute.secondes % 60),
        )
    }
}

/** Écrire, le micro, Ma journée ; pendant l'écoute : annuler, le micro, c'est noté. */
@Composable
private fun BarreDuBas(
    gauche: String,
    aGauche: () -> Unit,
    droite: String,
    aDroite: () -> Unit,
    micro: () -> Unit,
    ecoute: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val couleur = Color(0xFFC9D0E4)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            BoutonTexte(gauche, couleur = couleur, action = aGauche)
        }
        Micro(ecoute, micro)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            BoutonTexte(droite, couleur = if (ecoute) LocalTeintes.current.accent else couleur, action = aDroite)
        }
    }
}

@Composable
private fun Micro(ecoute: Boolean, action: () -> Unit) {
    val t = LocalTeintes.current
    Box(
        Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(0f to Color(0x478CBEFF), 1f to Color(0x295A46BE)))
            .border(1.dp, if (ecoute) t.accent else Color(0x73BED7FF), CircleShape)
            .clickable(role = Role.Button, onClick = action)
            .semantics { contentDescription = if (ecoute) "Terminer l'écoute" else "Parler" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val u = size.width / 24f
            val trait = Stroke(1.7f * u, cap = StrokeCap.Round)
            drawRoundRect(Color.White, Offset(9 * u, 3 * u), Size(6 * u, 11 * u), CornerRadius(3 * u), trait)
            drawArc(Color.White, 0f, 180f, false, Offset(5.5f * u, 5 * u), Size(13 * u, 13 * u), style = trait)
            drawLine(Color.White, Offset(12 * u, 18 * u), Offset(12 * u, 21 * u), trait.width, StrokeCap.Round)
        }
    }
}

/** Quand seuls des colis ou des messages attendent. */
private fun ligneDiscrete(vue: Vue) = when {
    vue.colis.size == 1 -> "1 colis à retirer"
    vue.colis.isNotEmpty() -> "${vue.colis.size} colis à retirer"
    vue.attentes.isNotEmpty() -> "Sans réponse"
    else -> null
}
