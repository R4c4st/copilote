package fr.rc4st.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Colis
import fr.rc4st.assistant.organisation.Filtre
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.LigneTiroir
import fr.rc4st.assistant.organisation.Moment
import fr.rc4st.assistant.organisation.Report
import fr.rc4st.assistant.organisation.reports
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val Haut = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Translucide, assez sombre pour rester lisible au soleil. */
private val Voile = Color(0xF5141414)

/** Les prochaines choses montrées panneau fermé. */
private const val DEVANT = 3

private val Report.libelle
    get() = when (this) {
        Report.DANS_UNE_HEURE -> "Dans une heure"
        Report.CET_APRES_MIDI -> "Cet après-midi"
        Report.CE_SOIR -> "Ce soir"
        Report.DEMAIN_MATIN -> "Demain matin"
        Report.DEMAIN_APRES_MIDI -> "Demain après-midi"
        Report.LUNDI -> "Lundi"
        Report.DEUX_SEMAINES -> "Dans deux semaines"
        Report.SANS_DATE -> "Sans date"
    }

/** Le panneau fermé : les trois prochaines choses, la poignée et « tout voir ». */
@Composable
fun TiroirFerme(etat: EtatUi, gestes: Gestes) {
    val v = etat.tiroir
    if (!v.branche || v.vide) return
    val t = LocalTeintes.current
    val lignes = v.lignes(etat.filtre)
    val reste = (lignes.size - DEVANT).coerceAtLeast(0) + v.colis(etat.filtre).size + v.aVerifier(etat.filtre).size
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Reglees(v.faites)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(Haut)
                .background(Voile)
                .border(1.dp, t.bord, Haut)
                .pointerInput(Unit) {
                    var monte = 0f
                    detectVerticalDragGestures(
                        onDragStart = { monte = 0f },
                        onDragEnd = { if (monte < -40f) gestes.ouvrirTiroir(true) },
                    ) { _, d -> monte += d }
                }
                .clickable(role = Role.Button, onClickLabel = "Ouvrir le panneau") { gestes.ouvrirTiroir(true) }
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Poignee()
            lignes.take(DEVANT).forEach { l ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Point(if (l.chaude) t.accent else null)
                    Text(l.titre, Modifier.weight(1f), style = style(16), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Discret(nomCourt(l), taille = 13)
                }
            }
            Text(
                if (reste > 0) "tout voir · $reste de plus" else "tout voir",
                Modifier.padding(top = 6.dp, bottom = 2.dp),
                style = style(15, androidx.compose.ui.text.font.FontWeight.Normal),
            )
        }
    }
}

private val LigneTiroir.chaude get() = urgent || moment == Moment.MAINTENANT

private fun nomCourt(l: LigneTiroir) = fr.rc4st.assistant.organisation.nomDuMoment(l.moment).lowercase(Locale.FRANCE)

/** Un point allumé par chose réglée aujourd'hui. */
@Composable
private fun Reglees(n: Int) {
    if (n == 0) return
    val t = LocalTeintes.current
    Row(
        Modifier.padding(bottom = 6.dp).semantics(mergeDescendants = true) {
            contentDescription = if (n == 1) "Une chose réglée aujourd'hui" else "$n choses réglées aujourd'hui"
        },
    ) {
        repeat(minOf(n, 12)) { Point(t.accent, Modifier.size(12.dp)) }
    }
}

@Composable
private fun Poignee() = Box(
    Modifier.padding(bottom = 8.dp).size(width = 40.dp, height = 4.dp)
        .background(LocalTeintes.current.bord, RoundedCornerShape(2.dp)),
)

/** Le panneau ouvert, par-dessus l'accueil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TiroirOuvert(etat: EtatUi, gestes: Gestes) {
    val v = etat.tiroir
    val t = LocalTeintes.current
    var ouverte by remember { mutableStateOf<String?>(null) }
    var confirme by remember { mutableStateOf<String?>(null) }
    var loin by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fermer le panneau") {
                    gestes.ouvrirTiroir(false)
                },
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(.9f)
                .clip(Haut)
                .background(Voile)
                .border(1.dp, t.bord, Haut)
                // Un toucher dans le panneau ne le ferme pas.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var descend = 0f
                    detectVerticalDragGestures(
                        onDragStart = { descend = 0f },
                        onDragEnd = { if (descend > 60f) gestes.ouvrirTiroir(false) },
                    ) { _, d -> descend += d }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(top = 8.dp)) { Poignee() }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filtre.entries.forEach { f ->
                        Bouton(f.libelle, genre = if (f == etat.filtre) Genre.PLEIN else Genre.CONTOUR) { gestes.filtrer(f) }
                    }
                    BoutonTexte("Fermer") { gestes.ouvrirTiroir(false) }
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (etat.agendaAChoisir) {
                    Discret("Je ne sais pas dans quel agenda écrire : rien n'y part.", Modifier.padding(top = 10.dp))
                    BoutonTexte("Choisir l'agenda", couleur = t.accent, marge = 0.dp, action = gestes::brancherAgenda)
                }
                val groupes = v.groupes(etat.filtre)
                val colis = v.colis(etat.filtre)
                val pile = v.aVerifier(etat.filtre)
                if (groupes.isEmpty() && colis.isEmpty() && pile.isEmpty()) {
                    Discret("Rien à faire ici.", Modifier.padding(vertical = 24.dp))
                }
                groupes.forEach { (nom, lignes) ->
                    val replie = nom == "Plus loin" && !loin
                    if (nom == "Plus loin") {
                        BoutonTexte("PLUS LOIN · ${lignes.size}", marge = 0.dp) { loin = !loin }
                    } else {
                        EnTete(nom, nom == "Maintenant")
                    }
                    if (!replie) lignes.forEach { l ->
                        key(l.id) {
                            Ligne(etat, l, gestes, ouverte == l.id, confirme == l.id, { confirme = l.id }) {
                                ouverte = if (ouverte == l.id) null else l.id
                                confirme = null
                            }
                        }
                    }
                }
                if (colis.isNotEmpty()) {
                    EnTete("Colis", false)
                    colis.forEach { c -> key(c.id) { LigneDeColis(c, gestes) } }
                }
                if (pile.isNotEmpty()) {
                    EnTete("À vérifier", false)
                    pile.forEach { p -> key(p.cle) { Proposition(p, gestes) } }
                }
                if (v.faites > 0) {
                    Discret(
                        if (v.faites == 1) "1 réglée aujourd'hui" else "${v.faites} réglées aujourd'hui",
                        Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp), taille = 13,
                    )
                }
                BoutonTexte("Régler l'organisation", Modifier.align(Alignment.CenterHorizontally), action = gestes::ouvrirOrganisation)
            }
            etat.bandeau?.let { Barre(it, gestes) }
        }
    }
}

@Composable
private fun EnTete(nom: String, chaud: Boolean) {
    val t = LocalTeintes.current
    Text(
        nom.uppercase(Locale.FRANCE),
        Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { heading() },
        style = style(13, androidx.compose.ui.text.font.FontWeight.Normal, if (chaud) t.accent else t.discret),
    )
}

/** Glisser à droite : [droite] ; à gauche : [gauche]. Les mêmes gestes sont offerts au lecteur d'écran. */
@Composable
private fun Glissable(
    libelleDroite: String, droite: () -> Unit, libelleGauche: String, gauche: () -> Unit, contenu: @Composable () -> Unit,
) {
    var x by remember { mutableFloatStateOf(0f) }
    val aDroite by rememberUpdatedState(droite)
    val aGauche by rememberUpdatedState(gauche)
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), 0) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(x) > size.width * .3f) if (x > 0) aDroite() else aGauche()
                        x = 0f
                    },
                    onDragCancel = { x = 0f },
                ) { _, d -> x += d }
            }
            .semantics(mergeDescendants = true) {
                customActions = listOf(
                    CustomAccessibilityAction(libelleDroite) { aDroite(); true },
                    CustomAccessibilityAction(libelleGauche) { aGauche(); true },
                )
            },
    ) { contenu() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ligne(
    etat: EtatUi, l: LigneTiroir, gestes: Gestes, ouverte: Boolean, confirmee: Boolean, confirmer: () -> Unit,
    basculer: () -> Unit,
) {
    val t = LocalTeintes.current
    val rdv = l.evenement
    val fait = { gestes.organiser(Geste.Fait(l.id), "Fait") }
    val corps: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = basculer),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Point(if (l.chaude) t.accent else null)
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(l.titre, style = style(17))
                if (l.detail.isNotEmpty()) Discret(l.detail, taille = 13)
            }
        }
    }
    if (rdv == null) {
        Glissable("Fait", fait, "Plus tard", basculer, corps)
    } else {
        corps()
    }
    if (!ouverte) return
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 28.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (rdv == null) {
            Bouton("Fait", genre = Genre.PLEIN, action = fait)
            reports(etat.maintenant, etat.zone).forEach { r ->
                Bouton(r.libelle) { gestes.organiser(Geste.Reporter(l.id, r), "Reporté : ${r.libelle.lowercase(Locale.FRANCE)}") }
            }
        } else if (etat.agendaAChoisir) {
            Discret("Un rendez-vous de ton agenda.")
        } else if (confirmee) {
            Bouton("Oui, le retirer de l'agenda", genre = Genre.PLEIN) { gestes.supprimerRendezVous(rdv) }
        } else {
            Bouton("Retirer de l'agenda", action = confirmer)
        }
    }
}

@Composable
private fun LigneDeColis(c: Colis, gestes: Gestes) {
    val t = LocalTeintes.current
    val nom = if (c.nom == "Colis") c.nom else "Colis ${c.nom}"
    val retire = { gestes.organiser(Geste.ColisRetire(c.id), "Colis retiré") }
    Glissable("Retiré", retire, "Retiré", retire) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Point(t.accent)
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(nom, style = style(17))
                val detail = listOfNotNull(
                    c.lieu.ifEmpty { null },
                    c.limite?.let { "avant le " + DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE).format(it) },
                ).joinToString(" · ")
                if (detail.isNotEmpty()) Discret(detail, taille = 13)
                if (c.code.isNotEmpty()) Text(c.code, style = style(30))
            }
            BoutonTexte("Retiré", couleur = t.accent, action = retire)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Proposition(p: AVerifier, gestes: Gestes) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(p.titre, style = style(17))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Bouton("Oui", genre = Genre.PLEIN) { gestes.organiser(Geste.Trancher(p.cle, true), "Ajouté") }
            Bouton("Non") { gestes.organiser(Geste.Trancher(p.cle, false), "Écarté") }
            BoutonTexte("Ne plus lire cette conversation") { gestes.nePlusLire(p) }
        }
    }
}
