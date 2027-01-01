package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.voix.VueEstelle
import fr.rc4st.voix.Modele

/** En millions d'octets, comme les opérateurs les comptent. */
fun mo(octets: Long) = (octets + 500_000) / 1_000_000

/** Réglages › Voix : télécharger Estelle, la choisir, l'essayer, la retirer. */
@Composable
fun VoixEstelleReglages(v: VueEstelle, gestes: Gestes) {
    val t = v.transfert
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Estelle, ${mo(t.total)} Mo", style = style(17))
        Discret(
            "Une voix calculée sur le téléphone. Un seul téléchargement depuis huggingface.co ; " +
                "aucun texte n'est envoyé.",
        )
        if (t.installee) {
            Column(Modifier.selectableGroup()) {
                Choix("Estelle", v.choisie) { gestes.choisirVoix(true) }
                Choix("Voix du téléphone", !v.choisie) { gestes.choisirVoix(false) }
            }
            if (v.suppression) {
                Text("Supprimer Estelle du téléphone ?", style = style(15))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Bouton("Supprimer") { gestes.supprimerVoix() }
                    Bouton("Garder") { gestes.demanderSuppressionVoix(false) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Bouton("Essayer", genre = Genre.PLEIN) { gestes.essayerVoix() }
                    Bouton("Supprimer la voix") { gestes.demanderSuppressionVoix(true) }
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(value = v.wifiSeul, enabled = !t.enCours, role = Role.Switch) { gestes.basculerWifiSeul() },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("En Wi-Fi seulement", Modifier.weight(1f), style = style(17))
                Switch(checked = v.wifiSeul, onCheckedChange = null, enabled = !t.enCours)
            }
            if (t.enCours || t.recu > 0) {
                LinearProgressIndicator(
                    progress = { t.recu.toFloat() / t.total },
                    modifier = Modifier.fillMaxWidth(),
                )
                Discret("${mo(t.recu)} sur ${mo(t.total)} Mo")
            }
            if (t.enCours) {
                Bouton("Annuler") { gestes.annulerVoix() }
            } else {
                Bouton(if (t.recu > 0) "Reprendre" else "Télécharger", genre = Genre.PLEIN) { gestes.telechargerVoix() }
                Discret("Sans elle, Alma garde la voix du téléphone.")
            }
        }
        t.message?.let { Text(it, style = style(15)) }
        v.essai?.let { Text(it, style = style(15)) }
        v.premierSon?.let { Discret("Premier son en $it ms", taille = 13) }
        Discret(Modele.ATTRIBUTION, taille = 13)
        Discret(ICONES_ATTRIBUTION, taille = 13)
    }
}

/** Les textes complets des licences sont dans l'application (assets/licences-icones.txt). */
const val ICONES_ATTRIBUTION = "Icônes : Lucide (licence ISC, © 2026 Lucide Icons and Contributors ; " +
    "une partie vient de Feather, licence MIT, © 2013-present Cole Bemis) et Phosphor (licence MIT, " +
    "© 2023 Phosphor Icons), converties en points."

@Composable
private fun Choix(libelle: String, choisi: Boolean, choisir: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = choisi, role = Role.RadioButton, onClick = choisir),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = choisi, onClick = null)
        Text(libelle, style = style(17))
    }
}
