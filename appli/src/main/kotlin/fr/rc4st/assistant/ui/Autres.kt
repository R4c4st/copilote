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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.modeles.claude.NOM

@Composable
fun Reglages(etat: EtatUi, gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Ma journée", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Réglages", Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = style(28))

                @Composable
                fun groupe(cle: String, titre: String, resume: String?, force: Boolean = false, contenu: @Composable () -> Unit) {
                    Groupe(titre, resume, force || cle in etat.groupesOuverts, { gestes.basculerGroupe(cle) }, contenu)
                }
                val verrou = etat.verrouActif && etat.verrouPossible
                groupe("securite", "Sécurité", if (verrou) "Verrouillé à l'ouverture" else "Sans verrou") {
                    Verrou(etat, gestes)
                }
                groupe(
                    "cerveau", "Cerveau",
                    when {
                        etat.cerveau.cle == null -> "Sans IA"
                        etat.cerveau.refusee -> "Clé refusée"
                        else -> "Avec $NOM"
                    },
                ) { CarteCerveau(etat, gestes) }
                groupe("connecteurs", "Connecteurs", "Ce qu'Alma peut consulter") {
                    Carte {
                        Discret("La météo, la recherche sur internet, et les applis que tu choisis.")
                        BoutonTexte("Régler les connecteurs", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirConnecteurs)
                    }
                }
                groupe("carnet", "Ce qu'Alma retient", etat.nombreNotes?.let(::nombreDeNotes) ?: "Ses notes") {
                    Carte {
                        Discret("Ce qu'elle note d'elle-même pour plus tard. Tu peux tout lire, corriger et effacer.")
                        BoutonTexte("Ouvrir le carnet", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirCarnet)
                    }
                }
                groupe(
                    "agenda", "Agenda", if (etat.agenda.actif) "Branché" else "Débranché",
                    etat.agendaRefuse || etat.debranchement || etat.agenda.nouveaux.isNotEmpty(),
                ) { CarteAgenda(etat, gestes) }
                groupe("organisation", "Organisation", if (etat.tiroir.branche) "Branchée" else "Débranchée") {
                    Carte {
                        Discret("Tâches, colis, agenda, et ce que $NOM peut lire de tes messages.")
                        BoutonTexte("Régler l'organisation", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirOrganisation)
                    }
                }
                groupe("maison", "Maison", if (etat.maison.branchee) "Branchée" else "Pas branchée") {
                    CarteMaison(etat, gestes)
                }
                groupe("messages", "Messages et colis", etat.observation.resume) { CarteObservation(etat, gestes) }
                val s = etat.sauvegarde
                groupe(
                    "sauvegarde", "Sauvegarde", if (s.configuree) "Configurée" else "Pas configurée",
                    s.alerte || s.aReconfigurer,
                ) { CarteSauvegarde(etat, gestes) }
                groupe("voix", "Voix", if (etat.voixSurAppareil) "Sur le téléphone" else "Service vocal du téléphone") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (etat.voixSurAppareil) "La reconnaissance se fait sur l'appareil."
                            else "La reconnaissance passe par le service vocal du téléphone, qui peut utiliser le réseau.",
                            style = style(15),
                        )
                        Discret("Le micro n'écoute qu'après l'avoir touché, et se ferme dès que l'écran se cache.")
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(value = etat.almaParle, role = Role.Switch) { gestes.basculerVoix() },
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Alma parle", Modifier.weight(1f), style = style(17))
                            Switch(checked = etat.almaParle, onCheckedChange = null)
                        }
                        Discret("Téléphone en vibreur ou silencieux, ou volume des médias à zéro : elle écrit au lieu de parler.")
                        VoixEstelleReglages(etat.estelle, gestes)
                    }
                }
                if (etat.sensCoupes.isNotEmpty()) {
                    groupe("sens", "Ce que je ne regarde plus", "${etat.sensCoupes.size}") {
                        Column {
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
                }
                Discret("Version ${etat.version}", Modifier.align(Alignment.CenterHorizontally), taille = 13)
            }
        }
    }
}

@Composable
private fun Verrou(etat: EtatUi, gestes: Gestes) {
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
        // Sans verrou, les captures sont déjà possibles.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = etat.captures || !actif,
                enabled = actif,
                role = Role.Switch,
            ) { gestes.basculerCaptures() },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Autoriser les captures d'écran", Modifier.weight(1f), style = style(17))
            Switch(checked = etat.captures || !actif, onCheckedChange = null, enabled = actif)
        }
        Discret("La saisie d'une clé, d'un jeton ou d'une phrase secrète reste toujours protégée.")
    }
}

@Composable
fun Verrouille(gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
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
