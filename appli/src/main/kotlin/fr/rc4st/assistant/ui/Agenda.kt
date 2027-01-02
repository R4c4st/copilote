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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.agenda.NULLE_PART
import fr.rc4st.assistant.executeurs.AgendaDuTelephone

/** La carte « Agenda » des réglages. */
@Composable
fun CarteAgenda(etat: EtatUi, gestes: Gestes) {
    val agenda = etat.agenda
    val accent = LocalTeintes.current.accent
    Carte {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = agenda.actif, role = Role.Switch) {
                when {
                    !agenda.actif -> gestes.brancherAgenda()
                    // Rien n'a été écrit : il n'y a rien à demander.
                    agenda.lectureSeule && !agenda.entrees -> gestes.debrancherAgenda(false)
                    else -> gestes.demanderDebranchement(!etat.debranchement)
                }
            },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Mon agenda", Modifier.weight(1f), style = style(17))
            Switch(checked = agenda.actif, onCheckedChange = null)
        }
        when {
            etat.debranchement -> {
                Text("Que faire des entrées que j'ai créées ?", style = style(16))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Bouton("Les retirer", Modifier.weight(1f)) { gestes.debrancherAgenda(true) }
                    Bouton("Les laisser", Modifier.weight(1f), Genre.PLEIN) { gestes.debrancherAgenda(false) }
                }
                BoutonTexte("Annuler", marge = 0.dp) { gestes.demanderDebranchement(false) }
            }
            etat.agendaRefuse || (agenda.actif && !agenda.autorise) -> {
                Discret("L'accès à l'agenda est refusé. Tout le reste marche sans.")
                BoutonTexte("Réglages du téléphone", couleur = accent, marge = 0.dp, action = gestes::reglagesApplication)
            }
            agenda.actif && agenda.lectureSeule -> {
                Discret("Je montre tes rendez-vous, sans rien écrire. ${lus(agenda.lus.size)}")
                BoutonTexte("Choisir les agendas", couleur = accent, marge = 0.dp, action = gestes::brancherAgenda)
            }
            agenda.actif && agenda.cible == null -> {
                Discret("L'agenda choisi n'est plus là ou ne se modifie plus. Je n'écris nulle part.")
                BoutonTexte("Choisir les agendas", couleur = accent, marge = 0.dp, action = gestes::brancherAgenda)
            }
            agenda.actif -> {
                Discret("J'écris dans « ${agenda.cible?.nom} » (${agenda.cible?.compte}). ${lus(agenda.lus.size)}")
                BoutonTexte("Choisir les agendas", couleur = accent, marge = 0.dp, action = gestes::brancherAgenda)
            }
            else -> Discret("Débranché. Tes choses datées y apparaîtraient, et tes rendez-vous ici.")
        }
        NouveauxAgendas(etat, gestes)
        if (agenda.actif && agenda.autorise && agenda.tous.isNotEmpty()) {
            Discret("Les agendas que ton téléphone partage :", taille = 13)
            agenda.tous.forEach { a ->
                Column {
                    Text(a.nom, style = style(15))
                    val combien = if (a.aVenir == 1) "1 rendez-vous à venir" else "${a.aVenir} rendez-vous à venir"
                    Discret("${a.compte} · $combien · ${if (a.lu) "lu" else "pas lu"}", taille = 13)
                }
            }
        }
        if (agenda.outlookCache) {
            Text(
                "Outlook garde son agenda pour lui. Dans Outlook : Paramètres › ton compte › Synchroniser les calendriers.",
                style = style(15),
            )
            Bouton("Ouvrir Outlook", Modifier.fillMaxWidth(), action = gestes::ouvrirOutlook)
        }
    }
}

@Composable
private fun NouveauxAgendas(etat: EtatUi, gestes: Gestes) {
    val nouveaux = etat.agenda.nouveaux
    if (nouveaux.isEmpty()) return
    val noms = nouveaux.joinToString { "« ${it.nom} »" }
    Text("Un nouvel agenda est là : $noms. Je le lis aussi ?", style = style(15))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Bouton("Non", Modifier.weight(1f)) { gestes.lireAgendaNouveau(false) }
        Bouton("Oui", Modifier.weight(1f), Genre.PLEIN) { gestes.lireAgendaNouveau(true) }
    }
}

private fun lus(n: Int) = when (n) {
    0 -> "Je n'en lis aucun."
    1 -> "J'en lis 1."
    else -> "J'en lis $n."
}

@Composable
fun ChoixAgendas(ecran: Ecran.Agendas, gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Réglages", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val modifiables = ecran.agendas.filter { it.modifiable }
                Titre("Où écrire ?")
                if (modifiables.isEmpty()) Discret("Aucun agenda modifiable sur ce téléphone.")
                val nullePart = ecran.cible == NULLE_PART
                Row(
                    Modifier.selectable(nullePart, role = Role.RadioButton) { gestes.choisirCible(NULLE_PART) }
                        .fillMaxWidth().heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = nullePart, onClick = null)
                    Text("Nulle part, montrer seulement", Modifier.weight(1f), style = style(16))
                }
                modifiables.forEach { a ->
                    val choisi = ecran.cible == a.id
                    Choix(a, Modifier.selectable(choisi, role = Role.RadioButton) { gestes.choisirCible(a.id) }) {
                        RadioButton(selected = choisi, onClick = null)
                    }
                }
                if (ecran.agendas.isNotEmpty()) {
                    Titre("Quels rendez-vous montrer ?", Modifier.padding(top = 20.dp))
                }
                ecran.agendas.forEach { a ->
                    val coche = a.id in ecran.lus
                    Choix(a, Modifier.toggleable(coche, role = Role.Checkbox) { gestes.basculerLecture(a.id) }) {
                        Checkbox(checked = coche, onCheckedChange = null)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 28.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ecran.cible == null) {
                    Discret("Choisis un agenda où écrire.", taille = 14)
                } else {
                    Bouton(
                        if (ecran.branche) "Enregistrer" else "Brancher",
                        Modifier.fillMaxWidth(), Genre.PLEIN, gestes::validerAgendas,
                    )
                }
            }
        }
    }
}

@Composable
private fun Choix(agenda: AgendaDuTelephone, modifier: Modifier, coche: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coche()
        Column(Modifier.weight(1f)) {
            Text(agenda.nom, style = style(16))
            Discret(agenda.compte, taille = 13)
        }
    }
}
