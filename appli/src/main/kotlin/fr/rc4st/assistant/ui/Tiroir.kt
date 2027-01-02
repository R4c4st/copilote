package fr.rc4st.assistant.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Colis
import fr.rc4st.assistant.organisation.Espace
import fr.rc4st.assistant.organisation.Filtre
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.LigneTiroir
import fr.rc4st.assistant.organisation.Moment
import fr.rc4st.assistant.organisation.Report
import fr.rc4st.assistant.organisation.Tache
import fr.rc4st.assistant.organisation.jour
import fr.rc4st.assistant.organisation.reporter
import fr.rc4st.assistant.organisation.reports
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val Haut = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Opaque : rien ne transparaît sous les textes. */
private val Voile = Color(0xFF151515)

/** Les prochaines choses montrées panneau fermé. */
private const val DEVANT = 3

/** Au-delà, un coup de doigt suffit, si court soit-il. */
private val VIF = 300.dp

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

/** Où en est le panneau : [p] va de 0 (fermé) à 1 (ouvert), sous le doigt comme en fin de course. */
@Stable
class EtatTiroir(ouvert: Boolean) {
    var p by mutableFloatStateOf(if (ouvert) 1f else 0f)
        private set

    /** Les hauteurs, en pixels, de l'aperçu fermé et du panneau ouvert. */
    var ferme by mutableIntStateOf(0)
    var haut by mutableIntStateOf(0)
    private var tenu = false
    private var anim: Job? = null

    private fun course(ecran: Int) = (haut - ferme).takeIf { haut > 0 && it > 0 } ?: (ecran / 2)

    fun prendre() {
        anim?.cancel()
        tenu = true
    }

    /** [dy] positif : le doigt descend. */
    fun glisser(dy: Float, ecran: Int) {
        p = (p - dy / course(ecran)).coerceIn(0f, 1f)
    }

    /** Vrai : il finit ouvert. [vitesse] en pixels par seconde, positive vers le bas. */
    fun lacher(vitesse: Float, seuil: Float, ouvert: Boolean): Boolean {
        tenu = false
        return when {
            vitesse < -seuil -> true
            vitesse > seuil -> false
            else -> p > if (ouvert) .65f else .35f
        }
    }

    fun aller(portee: CoroutineScope, ouvert: Boolean) {
        if (tenu) return
        val cible = if (ouvert) 1f else 0f
        anim?.cancel()
        if (p == cible) return
        anim = portee.launch {
            animate(p, cible, animationSpec = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = .001f)) { v, _ ->
                p = v.coerceIn(0f, 1f)
            }
        }
    }
}

/** Fin d'un geste : il s'ouvre ou se ferme, et une petite vibration le dit quand il change. */
@Composable
private fun arrivee(etat: EtatUi, gestes: Gestes, tiroir: EtatTiroir): (Float, Float) -> Unit {
    val portee = rememberCoroutineScope()
    val vue = LocalView.current
    val ouvert by rememberUpdatedState(etat.tiroirOuvert)
    val aJour by rememberUpdatedState(gestes)
    return remember(tiroir) {
        { vitesse, seuil ->
            val cible = tiroir.lacher(vitesse, seuil, ouvert)
            if (cible != ouvert) {
                vue.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                aJour.ouvrirTiroir(cible)
            }
            tiroir.aller(portee, cible)
        }
    }
}

/**
 * Le doigt tire le panneau : fermé, vers le haut depuis la moitié basse de l'écran ; ouvert, de partout.
 * Posé sur le fond de l'écran : il ne prend que ce que ses enfants ont laissé.
 */
@Composable
fun Modifier.tirerLeTiroir(etat: EtatUi, gestes: Gestes, tiroir: EtatTiroir, possible: Boolean): Modifier {
    val actif by rememberUpdatedState(possible)
    val lacher by rememberUpdatedState(arrivee(etat, gestes, tiroir))
    return pointerInput(tiroir) {
        awaitEachGesture {
            val appui = awaitFirstDown(requireUnconsumed = false)
            if (!actif || (tiroir.p == 0f && appui.position.y < size.height / 2)) return@awaitEachGesture
            var depart = 0f
            val pris = awaitVerticalTouchSlopOrCancellation(appui.id) { c, reste ->
                if (tiroir.p > 0f || reste < 0) {
                    depart = reste
                    c.consume()
                }
            } ?: return@awaitEachGesture
            val vitesse = VelocityTracker()
            vitesse.addPosition(appui.uptimeMillis, appui.position)
            vitesse.addPointerInputChange(pris)
            tiroir.prendre()
            tiroir.glisser(depart, size.height)
            var fini = false
            try {
                fini = verticalDrag(pris.id) { c ->
                    vitesse.addPointerInputChange(c)
                    tiroir.glisser(c.positionChange().y, size.height)
                    c.consume()
                }
            } finally {
                lacher(if (fini) vitesse.calculateVelocity().y else 0f, VIF.toPx())
            }
        }
    }
}

/** La liste défile ; tirée vers le bas alors qu'elle est en haut, c'est le panneau qui descend. */
@Composable
private fun listeEtPanneau(etat: EtatUi, gestes: Gestes, tiroir: EtatTiroir, ecran: Int): NestedScrollConnection {
    val lacher by rememberUpdatedState(arrivee(etat, gestes, tiroir))
    val seuil = with(androidx.compose.ui.platform.LocalDensity.current) { VIF.toPx() }
    return remember(tiroir, ecran, seuil) {
        object : NestedScrollConnection {
            private fun prendre(dy: Float): androidx.compose.ui.geometry.Offset {
                tiroir.prendre()
                tiroir.glisser(dy, ecran)
                return androidx.compose.ui.geometry.Offset(0f, dy)
            }

            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource) =
                if (source == NestedScrollSource.UserInput && tiroir.p < 1f && available.y != 0f) {
                    prendre(available.y)
                } else {
                    androidx.compose.ui.geometry.Offset.Zero
                }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: NestedScrollSource,
            ) = if (source == NestedScrollSource.UserInput && available.y > 0f) {
                prendre(available.y)
            } else {
                androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (tiroir.p >= 1f) return Velocity.Zero
                lacher(available.y, seuil)
                return available
            }
        }
    }
}

/** Le panneau : un seul, de l'aperçu de trois choses à la liste entière. */
@Composable
fun BoxScope.Tiroir(etat: EtatUi, gestes: Gestes, tiroir: EtatTiroir, hauteurMax: Dp, ecran: Int) {
    val portee = rememberCoroutineScope()
    LaunchedEffect(etat.tiroirOuvert) { tiroir.aller(portee, etat.tiroirOuvert) }
    val leve by remember(tiroir) { derivedStateOf { tiroir.p > 0f } }
    val entier by remember(tiroir) { derivedStateOf { tiroir.p >= 1f } }
    val t = LocalTeintes.current
    if (leve) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = tiroir.p }
                .background(Color(0x99000000))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fermer le panneau") {
                    gestes.ouvrirTiroir(false)
                    tiroir.aller(portee, false)
                },
        )
    }
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .layout { mesurable, contraintes ->
                val place = mesurable.measure(contraintes)
                val cache = if (tiroir.ferme == 0) 0 else (place.height - tiroir.ferme).coerceAtLeast(0)
                layout(place.width, place.height) { place.place(0, ((1 - tiroir.p) * cache).roundToInt()) }
            }
            .clip(Haut)
            .background(Voile)
            .border(1.dp, t.bord, Haut)
            // Il arrête les touchers pour ce qui est dessous, sans rien prendre à ses enfants.
            .pointerInput(Unit) {},
    ) {
        if (leve) {
            Contenu(
                etat, gestes, listeEtPanneau(etat, gestes, tiroir, ecran),
                // L'aperçu s'efface avant que la liste paraisse : jamais l'un écrit sur l'autre.
                Modifier.heightIn(max = hauteurMax).onSizeChanged { tiroir.haut = it.height }
                    .graphicsLayer { alpha = ((tiroir.p - .2f) / .3f).coerceIn(0f, 1f) },
            )
        }
        if (!entier) {
            Apercu(etat, gestes, Modifier.onSizeChanged { tiroir.ferme = it.height }.graphicsLayer { alpha = (1 - tiroir.p / .2f).coerceIn(0f, 1f) })
        }
    }
}

/** Le panneau fermé : les trois prochaines choses, la poignée et « tout voir ». */
@Composable
private fun Apercu(etat: EtatUi, gestes: Gestes, modifier: Modifier) {
    val v = etat.tiroir
    val t = LocalTeintes.current
    val lignes = v.lignes(etat.filtre)
    val reste = (lignes.size - DEVANT).coerceAtLeast(0) + v.colis(etat.filtre).size + v.aVerifier(etat.filtre).size
    Column(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Ouvrir le panneau") { gestes.ouvrirTiroir(true) }
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { Poignee() }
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
            Modifier.padding(top = 6.dp),
            style = style(15, FontWeight.Normal),
        )
    }
}

private val LigneTiroir.chaude get() = urgent || moment == Moment.MAINTENANT

private fun nomCourt(l: LigneTiroir) = fr.rc4st.assistant.organisation.nomDuMoment(l.moment).lowercase(Locale.FRANCE)

/** Un point allumé par chose réglée aujourd'hui. */
@Composable
fun Reglees(n: Int) {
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
    Modifier.size(width = 40.dp, height = 4.dp).background(LocalTeintes.current.bord, RoundedCornerShape(2.dp)),
)

/** Le panneau ouvert : à la hauteur de ce qu'il contient, la liste défile quand elle déborde. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contenu(etat: EtatUi, gestes: Gestes, defilement: NestedScrollConnection, modifier: Modifier) {
    val v = etat.tiroir
    val t = LocalTeintes.current
    var ouverte by remember { mutableStateOf<String?>(null) }
    var loin by remember { mutableStateOf<Boolean?>(null) }
    var reglees by remember { mutableStateOf(false) }
    val basculer = { id: String -> ouverte = if (ouverte == id) null else id }
    Column(modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp)) {
        Box(
            Modifier.fillMaxWidth().height(48.dp)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fermer le panneau") {
                    gestes.ouvrirTiroir(false)
                }
                .semantics { contentDescription = "Poignée du panneau" },
            contentAlignment = Alignment.Center,
        ) { Poignee() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Filtre.entries.forEach { f ->
                Bouton(f.libelle, genre = if (f == etat.filtre) Genre.PLEIN else Genre.CONTOUR) { gestes.filtrer(f) }
            }
            BoutonTexte("Fermer") { gestes.ouvrirTiroir(false) }
        }
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().nestedScroll(defilement).verticalScroll(rememberScrollState())) {
            Ajout(etat, gestes)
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
            val avant = groupes.filter { it.first != "Plus loin" }.sumOf { it.second.size }
            groupes.forEach { (nom, lignes) ->
                val deplie = nom != "Plus loin" || (loin ?: (avant < 4))
                if (nom == "Plus loin") {
                    TitreRepli("PLUS LOIN · ${lignes.size}", deplie) { loin = !deplie }
                } else {
                    EnTete(nom, nom == "Maintenant")
                }
                if (deplie) lignes.forEach { l ->
                    key(l.id) { Ligne(etat, l, gestes, ouverte == l.id) { basculer(l.id) } }
                }
            }
            if (colis.isNotEmpty()) {
                EnTete("Colis", false)
                colis.forEach { c -> key(c.id) { LigneDeColis(c, gestes, ouverte == c.id) { basculer(c.id) } } }
            }
            if (pile.isNotEmpty()) {
                EnTete("À vérifier", false)
                pile.forEach { p -> key(p.cle) { Proposition(p, gestes) } }
            }
            if (v.faites > 0) {
                TitreRepli(
                    if (v.faites == 1) "1 réglée aujourd'hui" else "${v.faites} réglées aujourd'hui", reglees,
                ) { reglees = !reglees }
                if (reglees) v.reglees.forEach { f -> key(f.id) { Reglee(f, gestes) } }
            }
            BoutonTexte("Régler l'organisation", Modifier.align(Alignment.CenterHorizontally), action = gestes::ouvrirOrganisation)
        }
        etat.bandeau?.let { Barre(it, gestes) }
    }
}

/** Un titre qui se touche, avec sa flèche. */
@Composable
private fun TitreRepli(titre: String, deplie: Boolean, basculer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = if (deplie) "Replier" else "Déplier", onClick = basculer),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Discret(titre, taille = 13)
        Chevron(if (deplie) Sens.HAUT else Sens.BAS)
    }
}

@Composable
private fun Saisie(valeur: String, invite: String, changer: (String) -> Unit, valider: () -> Unit) = OutlinedTextField(
    valeur, changer, Modifier.fillMaxWidth().padding(top = 8.dp),
    placeholder = { Discret(invite) },
    textStyle = style(16),
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { valider() }),
)

/** Une ligne à écrire ; le jour et le moment en un toucher, qui l'ajoute. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ajout(etat: EtatUi, gestes: Gestes) {
    var titre by remember { mutableStateOf("") }
    fun ajouter(r: Report?) {
        val nom = titre.trim()
        if (nom.isEmpty()) return
        val base = Tache(
            "", nom, espace = if (etat.filtre == Filtre.PRO) Espace.PRO else Espace.PERSO,
            jour = etat.maintenant.jour(etat.zone),
        )
        val tache = if (r == null) base else reporter(base, r, etat.maintenant, etat.zone).copy(reports = 0, urgence = 2)
        val quand = (r?.libelle ?: "Aujourd'hui").lowercase(Locale.FRANCE)
        gestes.organiser(Geste.Ajouter(tache, fusion = false), "Ajouté : $quand")
        titre = ""
    }
    Saisie(titre, "Ajouter une chose", { titre = it }) { ajouter(null) }
    if (titre.isNotBlank()) {
        Puces {
            Bouton("Aujourd'hui", genre = Genre.PLEIN) { ajouter(null) }
            reports(etat.maintenant, etat.zone).forEach { r -> Bouton(r.libelle) { ajouter(r) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Puces(contenu: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { contenu() }

@Composable
private fun EnTete(nom: String, chaud: Boolean) {
    val t = LocalTeintes.current
    Text(
        nom.uppercase(Locale.FRANCE),
        Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { heading() },
        style = style(13, FontWeight.Normal, if (chaud) t.accent else t.discret),
    )
}

/**
 * Glisser à droite : [droite] ; à gauche : [gauche], et le fond le dit avant qu'on lâche.
 * [contenu] reçoit les mêmes gestes pour le lecteur d'écran.
 */
@Composable
private fun Glissable(
    libelleDroite: String, droite: () -> Unit, libelleGauche: String, gauche: () -> Unit,
    contenu: @Composable (Modifier) -> Unit,
) {
    var x by remember { mutableFloatStateOf(0f) }
    var largeur by remember { mutableIntStateOf(0) }
    val aDroite by rememberUpdatedState(droite)
    val aGauche by rememberUpdatedState(gauche)
    val t = LocalTeintes.current
    Box(
        Modifier
            .onSizeChanged { largeur = it.width }
            .pointerInput(Unit) {
                val vitesse = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { vitesse.resetTracking() },
                    onDragEnd = {
                        // Loin, ou vif : un petit mouvement hésitant ne fait rien.
                        val vif = vitesse.calculateVelocity().x
                        val loin = abs(x) > size.width * .3f
                        val coup = abs(x) > 40.dp.toPx() && abs(vif) > VIF.toPx() * 2 && (vif > 0) == (x > 0)
                        if (loin || coup) if (x > 0) aDroite() else aGauche()
                        x = 0f
                    },
                    onDragCancel = { x = 0f },
                ) { c, d ->
                    vitesse.addPointerInputChange(c)
                    x += d
                }
            },
    ) {
        val sens by remember { derivedStateOf { x.compareTo(0f) } }
        val assez by remember { derivedStateOf { abs(x) > largeur * .3f } }
        if (sens != 0) {
            Box(
                Modifier.matchParentSize()
                    .background(if (assez) t.accent else Color(0xFF3A2E17), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = if (sens > 0) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Text(
                    if (sens > 0) libelleDroite else libelleGauche,
                    style = style(15, FontWeight.Normal, if (assez) t.surClair else t.texte),
                )
            }
        }
        Box(Modifier.offset { IntOffset(x.roundToInt(), 0) }.background(Voile)) {
            contenu(
                Modifier.semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(libelleDroite) { aDroite(); true },
                        CustomAccessibilityAction(libelleGauche) { aGauche(); true },
                    )
                },
            )
        }
    }
}

private enum class Volet { GESTES, REPORTER, MODIFIER, CONFIER, RETIRER }

@Composable
private fun Ligne(etat: EtatUi, l: LigneTiroir, gestes: Gestes, ouverte: Boolean, basculer: () -> Unit) {
    val t = LocalTeintes.current
    val rdv = l.evenement
    val fait = { gestes.organiser(Geste.Fait(l.id), "Fait") }
    fun reporterA(r: Report) = gestes.organiser(Geste.Reporter(l.id, r), "Reporté : ${r.libelle.lowercase(Locale.FRANCE)}")
    val corps: @Composable (Modifier) -> Unit = { actions ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val rond = Modifier.size(48.dp)
            Box(
                if (rdv != null) rond else {
                    rond.clickable(role = Role.Checkbox, onClick = fait).semantics { contentDescription = "Cocher ${l.titre}" }
                },
                contentAlignment = Alignment.Center,
            ) { Point(if (l.chaude) t.accent else null, Modifier.size(if (rdv == null) 22.dp else 16.dp)) }
            Column(
                Modifier.weight(1f).heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClick = basculer).then(actions).padding(vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(l.titre, style = style(17))
                if (l.detail.isNotEmpty()) Discret(l.detail, taille = 13)
            }
        }
    }
    if (rdv == null) {
        Glissable("Fait", fait, Report.DEMAIN_MATIN.libelle, { reporterA(Report.DEMAIN_MATIN) }, corps)
    } else {
        corps(Modifier)
    }
    if (!ouverte) return
    var volet by remember { mutableStateOf(Volet.GESTES) }
    Column(Modifier.fillMaxWidth().padding(start = 48.dp)) {
        if (rdv != null) {
            Puces {
                etat.rdv.firstOrNull { it.entree == rdv }?.let { r ->
                    Bouton("Ouvrir dans l'agenda", genre = Genre.PLEIN) { gestes.ouvrirRendezVous(r) }
                }
                if (etat.agendaAChoisir) {
                    Discret("Un rendez-vous de ton agenda.")
                } else if (volet == Volet.RETIRER) {
                    Bouton("Oui, le retirer de l'agenda", genre = Genre.PLEIN) { gestes.supprimerRendezVous(rdv) }
                } else {
                    Bouton("Retirer de l'agenda") { volet = Volet.RETIRER }
                }
            }
            return@Column
        }
        val tache = l.tache
        Puces {
            fun genre(v: Volet) = if (volet == v) Genre.PLEIN else Genre.CONTOUR
            fun choisir(v: Volet) {
                volet = if (volet == v) Volet.GESTES else v
            }
            Bouton("Fait", genre = if (volet == Volet.GESTES) Genre.PLEIN else Genre.CONTOUR, action = fait)
            Bouton("Reporter", genre = genre(Volet.REPORTER)) { choisir(Volet.REPORTER) }
            if (tache != null) {
                Bouton("Modifier", genre = genre(Volet.MODIFIER)) { choisir(Volet.MODIFIER) }
                Bouton("Confier", genre = genre(Volet.CONFIER)) { choisir(Volet.CONFIER) }
            }
            Bouton("Supprimer") { gestes.organiser(Geste.Supprimer(l.id), "Supprimé") }
        }
        when (volet) {
            Volet.REPORTER -> Puces {
                reports(etat.maintenant, etat.zone).forEach { r -> Bouton(r.libelle) { reporterA(r) } }
            }
            Volet.MODIFIER -> tache?.let { Modification(etat, it, gestes) { volet = Volet.GESTES } }
            Volet.CONFIER -> Confier(etat, l.id, gestes) { volet = Volet.GESTES }
            else -> {}
        }
    }
}

private val JOUR_CHOISI = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)

@Composable
private fun Modification(etat: EtatUi, tache: Tache, gestes: Gestes, fini: () -> Unit) {
    var titre by remember { mutableStateOf(tache.titre) }
    var jour by remember { mutableStateOf(tache.jour) }
    var heure by remember { mutableStateOf(tache.heure) }
    val contexte = LocalContext.current
    fun enregistrer() {
        if (titre.isBlank()) return
        val neuve = tache.copy(titre = titre.trim(), jour = jour, heure = heure.takeIf { jour != null })
        gestes.organiser(Geste.Modifier(if (neuve.heure == tache.heure) neuve else neuve.copy(glisseDe = null)), "Modifié")
        fini()
    }
    Saisie(titre, "Titre", { titre = it }, ::enregistrer)
    Puces {
        Bouton(jour?.let { JOUR_CHOISI.format(it) } ?: "Sans date") {
            val j = jour ?: etat.maintenant.jour(etat.zone)
            DatePickerDialog(contexte, { _, a, m, d -> jour = java.time.LocalDate.of(a, m + 1, d) }, j.year, j.monthValue - 1, j.dayOfMonth)
                .show()
        }
        Bouton(heure?.let { "%d h %02d".format(it.hour, it.minute) } ?: "Sans heure") {
            val h = heure ?: LocalTime.of(9, 0)
            TimePickerDialog(contexte, { _, hh, mm ->
                heure = LocalTime.of(hh, mm)
                if (jour == null) jour = etat.maintenant.jour(etat.zone)
            }, h.hour, h.minute, true).show()
        }
        if (heure != null) BoutonTexte("Retirer l'heure") { heure = null }
        Bouton("Enregistrer", genre = Genre.PLEIN, action = ::enregistrer)
    }
}

@Composable
private fun Confier(etat: EtatUi, id: String, gestes: Gestes, fini: () -> Unit) {
    var qui by remember { mutableStateOf("") }
    fun confier(nom: String) {
        if (nom.isBlank()) return
        gestes.organiser(Geste.Confier(id, nom.trim()), "Confié à ${nom.trim()}")
        fini()
    }
    val connus = (etat.tiroir.lignes.mapNotNull { it.tache?.pour } + etat.tiroir.reglees.mapNotNull { it.faitPar })
        .filter { it != "?" }.distinct()
    Saisie(qui, "À qui ?", { qui = it }) { confier(qui) }
    Puces {
        connus.forEach { n -> Bouton(n) { confier(n) } }
        if (qui.isNotBlank()) Bouton("Confier à ${qui.trim()}", genre = Genre.PLEIN) { confier(qui) }
    }
}

@Composable
private fun Reglee(f: Tache, gestes: Gestes) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(f.titre, Modifier.weight(1f), style = style(16, couleur = LocalTeintes.current.discret))
        BoutonTexte("Remettre", couleur = LocalTeintes.current.accent) { gestes.organiser(Geste.Rouvrir(f.id), "Remis") }
    }
}

@Composable
private fun LigneDeColis(c: Colis, gestes: Gestes, ouverte: Boolean, basculer: () -> Unit) {
    val t = LocalTeintes.current
    val nom = if (c.nom == "Colis") c.nom else "Colis ${c.nom}"
    val retire = { gestes.organiser(Geste.ColisRetire(c.id), "Colis retiré") }
    Glissable("Retiré", retire, "Retiré", retire) { actions ->
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Point(t.accent) }
            Column(
                Modifier.weight(1f)
                    .clickable(role = Role.Button, onClickLabel = "Voir le code", onClick = basculer)
                    .then(actions).padding(vertical = 4.dp),
            ) {
                Text(nom, style = style(17))
                val detail = listOfNotNull(
                    c.lieu.ifEmpty { null },
                    c.limite?.let { "avant le " + DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE).format(it) },
                ).joinToString(" · ")
                if (detail.isNotEmpty()) Discret(detail, taille = 13)
                // Ouverte, le code prend toute la largeur, plus bas.
                if (c.code.isNotEmpty() && !ouverte) Text(c.code, style = style(30))
            }
            BoutonTexte("Retiré", couleur = t.accent, action = retire)
        }
    }
    if (ouverte) {
        Text(
            c.code.ifEmpty { "Pas de code pour ce colis." },
            Modifier.fillMaxWidth().clickable(onClick = basculer).padding(vertical = 12.dp),
            style = style(if (c.code.isEmpty()) 15 else 44),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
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
