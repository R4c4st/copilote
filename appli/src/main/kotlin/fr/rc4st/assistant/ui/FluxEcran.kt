package fr.rc4st.assistant.ui

import fr.rc4st.assistant.modeles.titreCourt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Question
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FluxEcran(etat: EtatUi, gestes: Gestes, plusTardOuvert: Boolean = false, messagesOuverts: Boolean = false) {
    val flux = etat.flux
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, top = 8.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LienRetour("Accueil", gestes::retour)
                Spacer(Modifier.weight(1f))
                if (etat.maison.branchee) BoutonTexte("Maison", action = gestes::ouvrirMaison)
                BoutonTexte("Réglages", action = gestes::ouvrirReglages)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(34.dp),
            ) {
                Text("Ma journée", Modifier.semantics { heading() }, style = style(28))
                etat.alerteSource?.let {
                    BoutonTexte("$it Voir", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirObservation)
                }
                if (flux.aTrancher.isNotEmpty()) ATrancher(flux.aTrancher + flux.autresATrancher, gestes)
                val rdv = duJour(etat.rdv, etat.maintenant, etat.zone)
                if (!flux.avance.vide || flux.reste.isNotEmpty() || flux.plusTard.isNotEmpty() || etat.rdv.isNotEmpty() ||
                    etat.vue.colis.isNotEmpty()
                ) {
                    CeQuiAvance(etat, gestes, plusTardOuvert)
                }
                if (etat.vue.attentes.isNotEmpty()) SansReponse(etat, gestes, messagesOuverts)
                flux.remarque?.let { constat ->
                    var vu by remember(constat.cle) { mutableStateOf(false) }
                    if (vu) LaunchedEffect(constat.cle) { gestes.constatAffiche(constat.cle) }
                    Column(
                        // Compté comme montré quand la moitié au moins est à l'écran.
                        Modifier.onGloballyPositioned {
                            if (it.boundsInWindow().height >= it.size.height / 2f && it.size.height > 0) vu = true
                        },
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Titre("Ce que j'ai remarqué")
                        Text(constat.enonce, style = style(17))
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { gestes.pourquoiConstat(constat.cle) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "Pourquoi ?",
                                style = style(15, FontWeight.Normal, LocalTeintes.current.accent)
                                    .copy(textDecoration = TextDecoration.Underline),
                            )
                        }
                    }
                }
                if (flux.aTrancher.isEmpty() && flux.avance.vide && flux.reste.isEmpty() &&
                    flux.plusTard.isEmpty() && flux.remarque == null && etat.rdv.isEmpty() && etat.vue.colis.isEmpty() &&
                    etat.vue.attentes.isEmpty()
                ) {
                    Discret("Rien pour l'instant.", taille = 17)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionCarte(question: Question, gestes: Gestes) {
    Carte {
        Text(question.enonce, style = style(17))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            question.choix.forEach { choix ->
                Bouton(choix, Modifier.weight(1f)) { gestes.repondre(question.id, choix) }
            }
        }
    }
}

@Composable
private fun ATrancher(questions: List<Question>, gestes: Gestes) {
    var tout by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Titre("À trancher")
        for (q in if (tout) questions else questions.take(1)) QuestionCarte(q, gestes)
        val reste = questions.size - 1
        if (reste > 0 && !tout) {
            val texte = if (reste == 1) "Encore une question après celle-ci" else "Encore $reste questions"
            BoutonTexte(texte, marge = 0.dp) { tout = true }
        }
    }
}

@Composable
private fun CeQuiAvance(etat: EtatUi, gestes: Gestes, plusTardOuvert: Boolean) {
    val avance = etat.flux.avance
    var tout by rememberSaveable { mutableStateOf(false) }
    var plusTard by rememberSaveable { mutableStateOf(plusTardOuvert) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Titre("Ce qui avance")
        if (!avance.vide) Discret("Glisse à droite : fait. À gauche : demain.", taille = 13)
        if (etat.vue.colis.isNotEmpty()) {
            Groupe("Colis à retirer")
            etat.vue.colis.forEach { LigneColis(it, etat, gestes) }
        }
        val prochaine = avance.aujourdhui.firstOrNull { !it.faite }?.id
        if (avance.enRetard.isNotEmpty()) {
            Groupe("En retard")
            avance.enRetard.forEach { Ligne(it, etat, gestes) }
        }
        val rdv = duJour(etat.rdv, etat.maintenant, etat.zone)
        if (avance.aujourdhui.isNotEmpty() || rdv.isNotEmpty()) {
            if (avance.enRetard.isNotEmpty()) Groupe("Aujourd'hui")
            // Choses et rendez-vous dans l'ordre de la journée ; les journées entières d'abord.
            val lignes: List<Pair<Long, Any>> = avance.aujourdhui.map { (it.prevue ?: Long.MAX_VALUE) to it } +
                rdv.map { (if (it.journee) Long.MIN_VALUE else it.debut) to it }
            lignes.sortedBy { it.first }.forEach { (_, ligne) ->
                when (ligne) {
                    is Chose -> Ligne(ligne, etat, gestes, ligne.id == prochaine)
                    is RendezVous -> LigneRendezVous(ligne, etat, gestes)
                }
            }
        }
        if (avance.sansDate.isNotEmpty()) {
            Groupe("Sans date")
            avance.sansDate.forEach { Ligne(it, etat, gestes) }
        }
        val reste = etat.flux.reste
        if (reste.isNotEmpty()) {
            if (tout) {
                Groupe("Et aussi")
                reste.forEach { Ligne(it, etat, gestes) }
            } else {
                val libelle = if (reste.size == 1) "Voir encore 1 chose" else "Voir les ${reste.size} autres"
                BoutonTexte(libelle, marge = 0.dp) { tout = true }
            }
        }
        // Les jours suivants : choses et rendez-vous de l'agenda, jour par jour.
        val apres: List<Pair<Long, Any>> = etat.flux.plusTard.map { (it.prevue ?: Long.MAX_VALUE) to it } +
            (etat.rdv - duJour(etat.rdv, etat.maintenant, etat.zone).toSet())
                .filter { it.debut < etat.maintenant + SEPT_JOURS }
                .map { it.debut to it }
        if (apres.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { plusTard = !plusTard },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Discret("Plus tard · ${apres.size}")
                Chevron(if (plusTard) Sens.HAUT else Sens.BAS)
            }
            if (plusTard) {
                var jour = ""
                apres.sortedBy { it.first }.forEach { (quand, ligne) ->
                    val nom = if (quand == Long.MAX_VALUE) "" else jourLisible(quand, etat.maintenant, etat.zone)
                    if (nom != jour) {
                        jour = nom
                        Groupe(nom.replaceFirstChar(Char::uppercaseChar))
                    }
                    when (ligne) {
                        is Chose -> Ligne(ligne, etat, gestes)
                        is RendezVous -> LigneRendezVous(ligne, etat, gestes, jourDit = true)
                    }
                }
            }
        }
    }
}

private const val SEPT_JOURS = 7 * 86_400_000L

@Composable
private fun Groupe(nom: String) = Discret(nom, Modifier.padding(top = 8.dp), taille = 13)

@Composable
private fun Ligne(chose: Chose, etat: EtatUi, gestes: Gestes, prochaine: Boolean = false) {
    val t = LocalTeintes.current
    val quand = when {
        chose.faite -> "fait"
        else -> chose.prevue?.let { quandCourt(it, etat.maintenant, etat.zone) }.orEmpty()
    }
    Glisse(chose, gestes) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = !chose.faite, role = Role.Button) { gestes.choisir(chose) }
                // Les mêmes gestes sans glisser, pour TalkBack.
                .semantics {
                    if (!chose.faite) {
                        customActions = buildList {
                            add(CustomAccessibilityAction("Fait") { gestes.glisser(chose, true); true })
                            if (chose.prevue != null) {
                                add(CustomAccessibilityAction("Reporter à demain") { gestes.glisser(chose, false); true })
                            }
                        }
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Point(
                when {
                    chose.faite -> t.ambre
                    prochaine -> t.accent
                    else -> null
                },
                Modifier.semantics { contentDescription = if (chose.faite) "Faite" else "À faire" },
            )
            Text(chose.titre, Modifier.weight(1f).padding(vertical = 6.dp), style = style(16))
            Discret(quand)
        }
    }
}

/** Glisser à droite : fait. À gauche : demain, seulement pour une chose datée (le report doit pouvoir s'annuler). */
@Composable
private fun Glisse(chose: Chose, gestes: Gestes, contenu: @Composable () -> Unit) {
    val t = LocalTeintes.current
    var decalage by remember(chose.id) { mutableFloatStateOf(0f) }
    val seuil = with(LocalDensity.current) { 90.dp.toPx() }
    val actuelle by rememberUpdatedState(chose)
    Box(Modifier.fillMaxWidth().testTag("glisse:${chose.id}"), contentAlignment = Alignment.CenterStart) {
        if (decalage != 0f) {
            Text(
                if (decalage > 0) "Fait" else "Demain",
                Modifier.align(if (decalage > 0) Alignment.CenterStart else Alignment.CenterEnd),
                style = style(15, FontWeight.Medium, if (decalage > 0) t.accent else t.ambre),
            )
        }
        Box(
            Modifier
                .offset { IntOffset(decalage.roundToInt(), 0) }
                .draggable(
                    rememberDraggableState { d ->
                        val gauche = if (actuelle.prevue != null) -2 * seuil else 0f
                        decalage = (decalage + d).coerceIn(gauche, 2 * seuil)
                    },
                    Orientation.Horizontal,
                    enabled = !chose.faite,
                    onDragStopped = {
                        val fin = decalage
                        decalage = 0f
                        if (abs(fin) >= seuil) gestes.glisser(actuelle, fin > 0)
                    },
                ),
        ) { contenu() }
    }
}

/** Un rendez-vous de l'agenda : un trait, pas un point, et rien à cocher. */
@Composable
private fun LigneRendezVous(rdv: RendezVous, etat: EtatUi, gestes: Gestes, jourDit: Boolean = false) {
    val t = LocalTeintes.current
    val quand = when {
        rdv.journee -> "journée"
        jourDit -> heureLisible(rdv.debut, etat.zone)
        else -> quandCourt(rdv.debut, etat.maintenant, etat.zone)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { gestes.ouvrirRendezVous(rdv) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(3.dp).height(14.dp).background(t.accent, RoundedCornerShape(2.dp)))
        }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(titreCourt(rdv.titre), style = style(16))
            Discret("Agenda", taille = 13)
        }
        Discret(quand)
    }
}
