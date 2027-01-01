package fr.rc4st.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.prise.RAISONS_DE_REPORT
import fr.rc4st.assistant.prise.Comprise
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.prise.commandeHorloge
import fr.rc4st.assistant.prise.comprendreMaison

@Composable
fun ContenuPanneau(etat: EtatUi, panneau: Panneau, gestes: Gestes) {
    when (panneau) {
        is Panneau.Saisie -> Saisie(etat, panneau, gestes)
        is Panneau.Colis -> PanneauColis(panneau.colis, etat, gestes)
        is Panneau.Notee -> Notee(etat, panneau, gestes)
        is Panneau.UneChose -> UneChose(etat, panneau, gestes)
        is Panneau.Horloge -> PanneauHorloge(panneau, gestes)
        is Panneau.Demande -> DemandeMaison(panneau, gestes)
        is Panneau.Maison -> CompteMaison(panneau.compte, gestes)
    }
}

/** Sur l'accueil, ces cartes se posent sous la constellation au lieu de la couvrir. */
fun EtatUi.poseEnBas() =
    ecran == Ecran.Accueil && (panneau is Panneau.UneChose || panneau is Panneau.Notee || panneau is Panneau.Demande)

@Composable
fun CarteEnBas(etat: EtatUi, gestes: Gestes, modifier: Modifier = Modifier) {
    val panneau = etat.panneau ?: return
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ContenuPanneau(etat, panneau, gestes)
    }
}

/** Une feuille posée en bas, au-dessus du clavier. Toucher à côté la ferme. */
@Composable
fun Feuille(etat: EtatUi, panneau: Panneau, gestes: Gestes) {
    val t = LocalTeintes.current
    val forme = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = .6f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = gestes::fermerPanneau)
            .semantics { contentDescription = "Fermer" },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(forme)
                .background(t.creux)
                .border(1.dp, t.bord, forme)
                // La feuille absorbe les touches pour ne pas se fermer toute seule.
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ContenuPanneau(etat, panneau, gestes)
        }
    }
}

@Composable
private fun Saisie(etat: EtatUi, panneau: Panneau.Saisie, gestes: Gestes) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = panneau.texte,
        onValueChange = gestes::saisir,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        placeholder = { Discret("Appeler le garage demain à 14 h", taille = 16) },
        textStyle = style(17),
        shape = RoundedCornerShape(20.dp),
        maxLines = 4,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { gestes.noter() }),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (etat.dicteePossible) Bouton("Dicter", Modifier.weight(1f), action = gestes::dicter)
        // Ce que le bouton fera se lit dessus.
        val agira = !panneau.donnee && etat.maison.branchee && commandeHorloge(panneau.texte, etat.maintenant, etat.zone) == null &&
            comprendreMaison(panneau.texte, etat.maison.permis, etat.maintenant, etat.zone) is Comprise.Faire
        Bouton(if (agira) "Faire" else "Noter", Modifier.weight(1f), Genre.PLEIN, gestes::noter)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dates(etat: EtatUi, choix: List<ChoixDate>, action: (ChoixDate) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choix
            .filter { it != ChoixDate.CE_SOIR || instantDe(it, etat.maintenant, etat.zone) != null }
            .forEach { c -> Bouton(c.libelle) { action(c) } }
    }
}

@Composable
private fun Notee(etat: EtatUi, panneau: Panneau.Notee, gestes: Gestes) {
    Discret("Noté")
    Text(panneau.titre, style = style(21))
    val date = panneau.prevue?.let { quandLisible(it, etat.maintenant, etat.zone) } ?: "Sans date"
    Bouton(date, action = gestes::ouvrirDate)
    val precision = when {
        Supposition.DEJA_PASSEE in panneau.suppositions -> "C'est déjà passé : rien ne sonnera."
        Supposition.REPORTEE_AU_LENDEMAIN in panneau.suppositions -> "L'heure était passée : placé demain."
        Supposition.HEURE_SUPPOSEE in panneau.suppositions -> "Heure supposée."
        else -> null
    }
    precision?.let { Discret(it) }
    panneau.remarque?.let { Discret(it) }
    if (panneau.dateOuverte) Dates(etat, ChoixDate.entries, gestes::corrigerDate)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BoutonTexte("Annuler", action = gestes::annulerNote)
        BoutonTexte("C'est bon", couleur = LocalTeintes.current.accent, action = gestes::fermerPanneau)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UneChose(etat: EtatUi, panneau: Panneau.UneChose, gestes: Gestes) {
    val chose = panneau.chose
    Text(chose.titre, style = style(21))
    chose.prevue?.let { Discret(quandLisible(it, etat.maintenant, etat.zone)) }
    when {
        panneau.confirmerOubli -> {
            Text("Oublier pour de bon ? Rien ne pourra le retrouver.", style = style(16))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bouton("Garder", Modifier.weight(1f)) { gestes.demanderOubli(false) }
                Bouton("Oublier", Modifier.weight(1f), Genre.PLEIN, gestes::oublier)
            }
        }
        panneau.report -> {
            var raison by remember { mutableStateOf<String?>(null) }
            Discret("Pourquoi, si tu veux")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RAISONS_DE_REPORT.forEach { (cle, libelle) ->
                    val choisie = raison == cle
                    Bouton(libelle, genre = if (choisie) Genre.PLEIN else Genre.CONTOUR) {
                        raison = if (choisie) null else cle
                    }
                }
            }
            Discret("Reporter à")
            Dates(etat, ChoixDate.entries - ChoixDate.SANS_DATE) { gestes.reporter(it, raison) }
        }
        else -> {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bouton("Fait", Modifier.weight(1f), Genre.PLEIN, gestes::fait)
                Bouton("Reporter", Modifier.weight(1f), action = gestes::ouvrirReport)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BoutonTexte("Pourquoi ?", action = gestes::pourquoiChose)
                BoutonTexte("Abandonner", action = gestes::abandonner)
                BoutonTexte("Oublier") { gestes.demanderOubli(true) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanneauHorloge(panneau: Panneau.Horloge, gestes: Gestes) {
    Discret(panneau.titre)
    Text(panneau.detail, style = style(19))
    if (panneau.ouvrir) {
        Bouton("Ouvrir l'Horloge", Modifier.fillMaxWidth()) { gestes.ouvrirHorloge(panneau.minuteur) }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        panneau.explication?.let { cle -> BoutonTexte("Pourquoi ?") { gestes.pourquoiAction(cle) } }
        BoutonTexte("C'est bon", couleur = LocalTeintes.current.accent, action = gestes::fermerPanneau)
    }
}
