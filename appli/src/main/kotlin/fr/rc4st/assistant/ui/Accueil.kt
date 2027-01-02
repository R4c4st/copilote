package fr.rc4st.assistant.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.Scene
import fr.rc4st.assistant.rendu.Visuel
import fr.rc4st.assistant.rendu.zoneDuVisage
import fr.rc4st.assistant.voix.VueVoix
import kotlin.math.roundToInt

/** L'humeur qui va avec cet état de l'écran. Ce qui vient d'arriver passe par [EtatUi.reaction]. */
fun humeur(etat: EtatUi): Humeur {
    val ecoute = etat.ecoute
    return when {
        ecoute != null -> if (ecoute.analyse) Humeur.PENSE else Humeur.ECOUTE
        etat.voix?.enCours == true && !etat.patiente -> Humeur.PARLE
        etat.occupe -> Humeur.PENSE
        etat.panneau.pose -> Humeur.CURIEUSE
        etat.dort && !etat.previent -> Humeur.DORT
        else -> Humeur.REPOS
    }
}

/** Au-delà, ce qui est arrivé n'est plus montré. */
private const val REACTION_FRAICHE = 30_000L

@Composable
fun Accueil(
    etat: EtatUi,
    gestes: Gestes,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    parole: () -> Float = { -1f },
    scene: Scene = remember { Scene() },
) {
    var dernierGeste by remember { mutableLongStateOf(0L) }
    var basPris by remember { mutableIntStateOf(0) }
    val actuel by rememberUpdatedState(etat)
    val tiroir = remember { EtatTiroir(etat.tiroirOuvert) }
    val avecTiroir = etat.tiroir.branche && !etat.tiroir.vide && etat.ecoute == null && !etat.poseEnBas()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        dernierGeste = SystemClock.elapsedRealtime()
                        gestes.geste()
                    }
                }
            }
            .tirerLeTiroir(etat, gestes, tiroir, avecTiroir),
    ) {
        val hauteur = maxHeight
        val densite = LocalDensity.current
        val carte = etat.poseEnBas()
        Visuel(
            Entree(
                humeur(etat),
                etat.reaction?.takeIf { SystemClock.elapsedRealtime() - it.instant < REACTION_FRAICHE },
                // Avec le son, aucun texte : ses mots ne s'écrivent que son coupé.
                etat.voix?.takeIf { it.ecrit && etat.ecoute == null }?.texte,
                basPris.toFloat(),
            ),
            scene,
            anime = anime,
            niveau = niveau,
            parole = parole,
            dernierGeste = { dernierGeste },
        )
        // Un appui bref sur son visage, c'est parler ; ailleurs, la grille ne fait rien. Arrêter ce qui est en
        // cours (écoute, voix, réponse) reste possible de partout.
        val libelle = when {
            etat.ecoute != null -> "Terminer l'écoute"
            etat.voix?.enCours == true || etat.previent -> "Faire taire Alma"
            etat.panneau != null && !etat.panneau.attendUneReponse -> "Fermer"
            else -> "Parler à Alma"
        }
        if (libelle == "Parler à Alma" && !etat.occupe) {
            val zone = with(densite) {
                zoneDuVisage(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), basPris.toFloat(), density)
            }
            val parler = {
                if (tiroir.p == 0f && !actuel.tiroirOuvert) {
                    gestes.taire()
                    gestes.parler()
                }
            }
            Box(
                with(densite) {
                    Modifier.offset { IntOffset(zone[0].roundToInt(), zone[1].roundToInt()) }.size(zone[2].toDp(), zone[3].toDp())
                }.appuiBref(libelle, parler),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                        val e = actuel
                        val ecoute = e.ecoute
                        when {
                            ecoute != null -> if (!ecoute.analyse) gestes.validerEcoute()
                            e.occupe -> gestes.interrompre()
                            e.voix?.enCours == true || e.previent -> gestes.taire()
                            else -> {
                                gestes.taire()
                                gestes.fermerPanneau()
                            }
                        }
                    }
                    .semantics { contentDescription = libelle },
            )
        }
        // Pendant qu'elle réfléchit puis répond, la ligne du moment se tait.
        if (etat.ecoute == null && etat.panneau == null && etat.voix == null && !etat.occupe) {
            EnHaut(etat, gestes, Modifier.align(Alignment.TopCenter))
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { basPris = it.height }
                // Le bas se détache des points.
                .background(Brush.verticalGradient(0f to Color.Transparent, .34f to Color.Black))
                .then(
                    // Entre les boutons d'une carte, un toucher raté n'ouvre pas le micro.
                    if (carte) Modifier.pointerInput(Unit) { detectTapGestures {} } else Modifier,
                )
                // Le panneau touche le bas de l'écran et fait sa propre marge.
                .then(if (avecTiroir) Modifier else Modifier.navigationBarsPadding().padding(bottom = 12.dp))
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val ecoute = etat.ecoute
            etat.voix?.takeIf { it.ecrit && ecoute == null }?.let { Paroles(it) }
            etat.vue.nouveaux.firstOrNull()?.takeIf { ecoute == null && !carte && !etat.occupe }?.let { n ->
                Text("${n.nom} t'a écrit. Je garde un œil sur ses messages ?", style = style(16), textAlign = TextAlign.Center)
                Row {
                    BoutonTexte("Non", couleur = LocalTeintes.current.discret) { gestes.repondreNouveau(n.personne, false) }
                    BoutonTexte("Oui", couleur = LocalTeintes.current.accent) { gestes.repondreNouveau(n.personne, true) }
                }
            }
            if (etat.recherche && ecoute == null && !etat.occupe) {
                BoutonTexte("La recherche continue · arrêter", couleur = LocalTeintes.current.discret, action = gestes::annulerRecherche)
            }
            etat.page?.takeIf { ecoute == null && !etat.occupe }?.let {
                BoutonTexte("Voir sur ${it.site}", couleur = LocalTeintes.current.accent, action = gestes::montrerPage)
            }
            when {
                ecoute != null -> {}
                carte -> CarteEnBas(etat, gestes, Modifier.heightIn(max = hauteur * .55f))
                else -> etat.bandeau?.takeUnless { avecTiroir && etat.tiroirOuvert }?.let { Barre(it, gestes, Modifier.padding(bottom = 12.dp), etat.voix) }
            }
            when {
                ecoute != null && !ecoute.analyse ->
                    BarreDuBas("annuler", gestes::annulerEcoute, "c'est noté", gestes::validerEcoute, true)
                ecoute == null && !carte -> BarreDuBas("écrire", gestes::ecrire, "ma journée", gestes::ouvrirFlux, false)
            }
            // La place du panneau fermé, qui est posé par-dessus.
            if (avecTiroir) {
                Reglees(etat.tiroir.faites)
                Spacer(Modifier.height(with(densite) { tiroir.ferme.toDp() }))
            }
        }
        if (avecTiroir) Tiroir(etat, gestes, tiroir, hauteur * .9f, constraints.maxHeight)
    }
}

/** Un appui court et immobile : rien si le doigt a bougé, a duré ou a été pris par un autre geste. */
@Composable
private fun Modifier.appuiBref(libelle: String, action: () -> Unit): Modifier {
    val faire by rememberUpdatedState(action)
    return pointerInput(Unit) {
        awaitEachGesture {
            val appui = awaitFirstDown()
            val leve = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var fin: PointerInputChange? = null
                while (fin == null) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == appui.id } ?: break
                    if (c.isConsumed || (c.position - appui.position).getDistance() > viewConfiguration.touchSlop) break
                    if (!c.pressed) fin = c
                }
                fin
            }
            if (leve != null) {
                leve.consume()
                faire()
            }
        }
    }.semantics {
        role = Role.Button
        contentDescription = libelle
        onClick {
            faire()
            true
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
        if (etat.agenda.nouveaux.isNotEmpty()) {
            BoutonTexte("Un nouvel agenda est là. Voir", couleur = t.accent, marge = 0.dp, action = gestes::ouvrirReglages)
        }
        etat.alerteSource?.let {
            BoutonTexte("$it Voir", couleur = t.accent, marge = 0.dp, action = gestes::ouvrirObservation)
        }
    }
}

/** Son coupé : les mots sont écrits en points ; le lecteur d'écran, lui, reçoit la phrase entière. */
@Composable
private fun Paroles(voix: VueVoix) {
    Box(
        Modifier.size(1.dp).semantics {
            text = AnnotatedString(voix.texte)
            liveRegion = LiveRegionMode.Polite
        },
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
