package fr.rc4st.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Question

@Composable
fun FluxEcran(etat: EtatUi, gestes: Gestes, plusTardOuvert: Boolean = false) {
    val flux = etat.flux
    Box(Modifier.fillMaxSize()) {
        Fond(reseau = true)
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Accueil", gestes::retour) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(34.dp),
            ) {
                if (flux.aTrancher.isNotEmpty()) ATrancher(flux.aTrancher + flux.autresATrancher, gestes)
                if (!flux.avance.vide || flux.reste.isNotEmpty() || flux.plusTard.isNotEmpty()) {
                    CeQuiAvance(etat, gestes, plusTardOuvert)
                }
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
                    flux.plusTard.isEmpty() && flux.remarque == null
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
        val prochaine = avance.aujourdhui.firstOrNull { !it.faite }?.id
        if (avance.enRetard.isNotEmpty()) {
            Groupe("En retard")
            avance.enRetard.forEach { Ligne(it, etat, gestes) }
        }
        if (avance.aujourdhui.isNotEmpty()) {
            if (avance.enRetard.isNotEmpty()) Groupe("Aujourd'hui")
            avance.aujourdhui.forEach { Ligne(it, etat, gestes, it.id == prochaine) }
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
        val apres = etat.flux.plusTard
        if (apres.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { plusTard = !plusTard },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Discret("Plus tard · ${apres.size}")
                Chevron(if (plusTard) Sens.HAUT else Sens.BAS)
            }
            if (plusTard) apres.forEach { Ligne(it, etat, gestes) }
        }
    }
}

@Composable
private fun Groupe(nom: String) = Discret(nom, Modifier.padding(top = 8.dp), taille = 13)

@Composable
private fun Ligne(chose: Chose, etat: EtatUi, gestes: Gestes, prochaine: Boolean = false) {
    val t = LocalTeintes.current
    val quand = when {
        chose.faite -> "fait"
        else -> chose.prevue?.let { quandCourt(it, etat.maintenant, etat.zone) }.orEmpty()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = !chose.faite, role = Role.Button) { gestes.choisir(chose) },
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
