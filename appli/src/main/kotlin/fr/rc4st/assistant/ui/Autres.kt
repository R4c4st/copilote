package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun Reglages(etat: EtatUi, gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Accueil", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Carte {
                    val actif = etat.verrouActif && etat.verrouPossible
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                            value = actif,
                            enabled = etat.verrouPossible,
                            role = Role.Switch,
                        ) { gestes.basculerVerrou() },
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Verrouiller à l'ouverture", Modifier.weight(1f), style = style(17))
                        Switch(checked = actif, onCheckedChange = null, enabled = etat.verrouPossible)
                    }
                    Discret(
                        if (etat.verrouPossible) "Empreinte ou code du téléphone. Les rappels sonnent quand même."
                        else "Ce téléphone n'a pas de code de verrouillage.",
                    )
                }
                CarteAgenda(etat, gestes)
                CarteMaison(etat, gestes)
                CarteObservation(etat, gestes)
                CarteSauvegarde(etat, gestes)
                if (etat.sensCoupes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Titre("Ce que je ne regarde plus")
                        etat.sensCoupes.forEach { sens ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sens.libelle, Modifier.weight(1f), style = style(16))
                                BoutonTexte("Reprendre", couleur = LocalTeintes.current.accent) {
                                    gestes.reprendreSens(sens.id)
                                }
                            }
                        }
                    }
                }
                Discret("Version ${etat.version}", Modifier.align(Alignment.CenterHorizontally), taille = 13)
            }
        }
    }
}

@Composable
fun Verrouille(gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Constellation(Modifier.fillMaxWidth().weight(1f), anime = false)
            Bouton("Déverrouiller", Modifier.fillMaxWidth(), action = gestes::deverrouiller)
        }
    }
}

@Composable
fun Erreur(message: String, gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text("Je ne peux pas lire tes données.", style = style(26))
            Discret(message, taille = 17)
            Text(
                "Rien n'a été effacé. Ne désinstalle pas l'application et n'efface pas ses données : " +
                    "tout serait perdu.",
                style = style(17),
                textAlign = TextAlign.Start,
            )
            Bouton("Restaurer une sauvegarde", Modifier.fillMaxWidth(), action = gestes::restaurer)
        }
    }
}
