package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.carnet.DE_NESTOR
import fr.rc4st.assistant.carnet.Note

fun nombreDeNotes(n: Int) = when (n) {
    0 -> "Aucune note"
    1 -> "1 note"
    else -> "$n notes"
}

@Composable
fun EcranCarnet(etat: EtatUi, gestes: Gestes) {
    Page("Réglages", "Ce qu'Alma retient", gestes) {
        etat.bilanImport?.let { Carte { Text(it, style = style(16)) } }
        if (etat.notes.isNotEmpty()) Discret(nombreDeNotes(etat.notes.size))
        Bouton("Faire venir la mémoire de Nestor", Modifier.fillMaxWidth(), action = gestes::ouvrirImport)
        if (etat.notes.any { it.origine == DE_NESTOR }) {
            BoutonTexte("Retirer ce qui vient de Nestor", marge = 0.dp, action = gestes::retirerNestor)
        }
        if (etat.notes.isEmpty()) Discret("Elle n'a encore rien noté.")
        etat.notes.asReversed().forEach { UneNote(it, gestes) }
        if (etat.notes.isNotEmpty()) {
            if (etat.oubliCarnet) {
                Text("Effacer tout le carnet ? Rien ne pourra le retrouver.", style = style(16))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Bouton("Garder", Modifier.weight(1f)) { gestes.demanderOubliCarnet(false) }
                    Bouton("Tout effacer", Modifier.weight(1f), Genre.PLEIN, gestes::effacerCarnet)
                }
            } else {
                Bouton("Tout effacer", Modifier.fillMaxWidth()) { gestes.demanderOubliCarnet(true) }
            }
        }
    }
}

@Composable
private fun UneNote(note: Note, gestes: Gestes) {
    var texte by remember(note.id) { mutableStateOf<String?>(null) }
    Carte {
        val saisie = texte
        if (saisie == null) {
            Text(note.texte, style = style(15))
            if (note.origine == DE_NESTOR) Discret("vient de Nestor", taille = 13)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoutonTexte("Corriger", marge = 0.dp) { texte = note.texte }
                BoutonTexte("Effacer") { gestes.effacerNote(note.id) }
            }
        } else {
            Champ(saisie, "Note", une = false) { texte = it }
            Bouton("Garder", Modifier.fillMaxWidth()) {
                gestes.corrigerNote(note.id, saisie)
                texte = null
            }
        }
    }
}
