package fr.rc4st.assistant.ui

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.modeles.claude.NOM
import fr.rc4st.assistant.organisation.Correspondant
import fr.rc4st.assistant.organisation.PLAFOND_MAX

private const val PAS = 1_000_000L

/** Le connecteur « Organisation » : le brancher, et ce que Claude peut lire. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReglagesOrganisation(etat: EtatUi, gestes: Gestes) {
    val v = etat.lecture
    val r = v.reglages
    val t = LocalTeintes.current
    val coches = v.correspondants.any { it.cochee }
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Réglages", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Organisation", Modifier.padding(horizontal = 8.dp).semantics { heading() }, style = style(28))
                Carte {
                    Interrupteur("Brancher l'organiseur", r.branche) { gestes.reglerOrganisation(r.copy(branche = it)) }
                    Discret(
                        if (r.branche) "Tes tâches, tes colis et ton agenda passent par lui."
                        else "Débranché : je n'ai plus d'organiseur. Rien n'est effacé.",
                    )
                    if (r.branche) {
                        Interrupteur("Appels manqués", etat.observation.appels) { gestes.activerAppels(it) }
                        if (!etat.observation.appels) {
                            Discret("Coupé : l'appli Téléphone n'est pas lue.")
                        } else if (!etat.observation.accesNotifications) {
                            Bouton("Donner l'accès aux notifications", action = gestes::accesNotifications)
                        }
                        Interrupteur("Mettre dans l'agenda tout ce qui a une heure", r.toutAgenda) {
                            gestes.reglerOrganisation(r.copy(toutAgenda = it))
                        }
                        if (etat.agendaAChoisir) {
                            Discret("Aucun agenda où écrire n'est choisi.")
                            Bouton("Choisir l'agenda", action = gestes::brancherAgenda)
                        }
                    }
                }
                if (!r.branche) return@Column
                Carte {
                    Titre("Lire les messages avec $NOM")
                    if (!r.accepte) {
                        Discret(
                            "Si tu acceptes, les textos et messages des personnes que tu coches, et d'elles seules, " +
                                "partent chez Anthropic pour en tirer des tâches et des rendez-vous. Un groupe ne part " +
                                "que s'il est coché. Avant l'envoi, le téléphone masque les codes de colis, les codes " +
                                "reçus par SMS et les accès de la maison. En lettres, un code n'est masqué " +
                                "qu'à partir de quatre chiffres à la suite. Chaque lecture coûte un peu, sur ta clé. Tu coupes quand tu veux.",
                        )
                        Bouton("J'accepte", genre = Genre.PLEIN) { gestes.reglerOrganisation(r.copy(accepte = true)) }
                    } else {
                        Interrupteur("Lire les personnes cochées", r.lecture && coches, actif = coches) {
                            gestes.reglerOrganisation(r.copy(lecture = it))
                        }
                        if (!coches) Discret("Coche d'abord quelqu'un ci-dessous.")
                        BoutonTexte("Retirer mon accord", marge = 0.dp) {
                            gestes.reglerOrganisation(r.copy(accepte = false, lecture = false))
                        }
                    }
                    if (etat.cerveau.cle == null) Discret("Il faut d'abord une clé, dans Réglages › Cerveau.")
                }
                Carte {
                    Titre("Ce que coûtent les messages")
                    Text("${dollars(v.depense)} ce mois-ci", style = style(20))
                    Discret("Plafond du mois, avec le reste d'Alma : ${dollars(r.plafond)}")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Bouton("Baisser le plafond") { gestes.reglerOrganisation(r.copy(plafond = (r.plafond - PAS).coerceAtLeast(0))) }
                        Bouton("Monter le plafond") {
                            gestes.reglerOrganisation(r.copy(plafond = (r.plafond + PAS).coerceAtMost(PLAFOND_MAX)))
                        }
                    }
                    if (v.plafondAtteint) {
                        Text("Plafond atteint : je ne lis plus rien avec $NOM ce mois-ci.", style = style(15, couleur = t.accent))
                    }
                }
                Carte {
                    Titre("Qui je peux lire")
                    if (v.correspondants.isEmpty()) {
                        Discret("Les personnes apparaissent ici dès qu'un de leurs messages arrive (Réglages › Messages et colis).")
                    }
                    Column {
                        v.correspondants.forEach { Coche(it, gestes) }
                    }
                }
            }
        }
        etat.bandeau?.let { Barre(it, gestes, Modifier.align(Alignment.BottomCenter).safeDrawingPadding()) }
    }
}

@Composable
private fun Interrupteur(libelle: String, valeur: Boolean, actif: Boolean = true, basculer: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = valeur, enabled = actif, role = Role.Switch, onValueChange = basculer),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(libelle, Modifier.weight(1f), style = style(17))
        Switch(checked = valeur, onCheckedChange = null, enabled = actif)
    }
}

@Composable
private fun Coche(c: Correspondant, gestes: Gestes) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = c.cochee, role = Role.Checkbox) { gestes.cocherCorrespondant(c.cle, it) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = c.cochee, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(c.nom, style = style(16))
            if (c.groupe) Discret("groupe", taille = 13)
        }
    }
}
