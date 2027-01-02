package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.modeles.claude.NOM

const val AVANT_APPLI = "Ce texte sera envoyé à Claude quand Alma consultera cette appli."

@Composable
internal fun Champ(valeur: String, nom: String, une: Boolean = true, change: (String) -> Unit) = OutlinedTextField(
    value = valeur,
    onValueChange = change,
    modifier = Modifier.fillMaxWidth().semantics { contentDescription = nom },
    textStyle = style(17),
    shape = RoundedCornerShape(20.dp),
    singleLine = une,
)

/** « aujourd'hui à 8 h », ou rien. */
private fun consulte(l: Long, etat: EtatUi) = quandLisible(l, etat.maintenant, etat.zone).replaceFirstChar(Char::lowercaseChar)

@Composable
internal fun MaVille(etat: EtatUi, gestes: Gestes) {
    var ville by remember { mutableStateOf(etat.ville) }
    Text("Ma ville", style = style(17))
    Discret("Facultatif : le lieu à prendre quand rien d'autre ne le dit. Alma ne lit pas ta position.")
    Champ(ville, "Ma ville") {
        ville = it
        gestes.changerVille(it)
    }
}

@Composable
fun ReglagesConnecteurs(etat: EtatUi, gestes: Gestes) {
    Page("Réglages", "Connecteurs", gestes) {
        val ajout = etat.ajout
        val proposes = etat.proposes
        when {
            ajout != null -> {
                var phrase by remember(ajout.widget) { mutableStateOf("") }
                Text(ajout.titre, style = style(21))
                Discret("Voici ce que son widget montre :")
                Carte { Text(ajout.texte, style = style(13)) }
                Text(AVANT_APPLI, style = style(15))
                Discret("À quoi te sert cette appli ? (facultatif)")
                Champ(phrase, "À quoi sert cette appli") { phrase = it }
                Bouton("Ajouter", Modifier.fillMaxWidth(), Genre.PLEIN) { gestes.ajouterAppli(phrase) }
                Bouton("Annuler", Modifier.fillMaxWidth(), action = gestes::annulerAjout)
            }
            proposes != null -> {
                Discret("Les applis qui ont un widget. Les messages, le courrier, les banques et les mots de passe n'y sont pas.")
                if (proposes.isEmpty()) Text("Aucun widget à proposer.", style = style(17))
                proposes.forEach { p ->
                    Bouton("${p.appli} · ${p.nom}", Modifier.fillMaxWidth()) { gestes.choisirWidget(p) }
                }
                Bouton("Annuler", Modifier.fillMaxWidth(), action = gestes::annulerAjout)
            }
            else -> {
                Discret("Quand une question le demande, Alma va regarder ici. $NOM ne reçoit que le résultat.")
                etat.connecteurs.forEach { c ->
                    Carte {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.titre, style = style(17))
                            BoutonTexte(
                                if (c.actif) "Activé" else "Coupé",
                                Modifier.semantics { contentDescription = "${c.titre} : ${if (c.actif) "activé" else "coupé"}" },
                                couleur = if (c.actif) LocalTeintes.current.accent else LocalTeintes.current.discret,
                            ) { gestes.basculerConnecteur(c.nom) }
                        }
                        Discret("Ce qui part : ${c.sort}", taille = 13)
                        val d = c.derniere
                        Discret(
                            when {
                                d == null -> "Jamais consulté."
                                d.reussie -> "Consulté ${consulte(d.quand, etat)}."
                                else -> "Raté ${consulte(d.quand, etat)} : ${d.message}"
                            },
                            taille = 13,
                        )
                        if (c.recherche) {
                            Bouton("Essayer", Modifier.fillMaxWidth(), action = gestes::essayerRecherche)
                            etat.essaiRecherche?.let { Text(it, style = style(15)) }
                        }
                        if (c.widget) BoutonTexte("Retirer", marge = 0.dp) { gestes.retirerAppli(c.nom) }
                    }
                }
                Carte { MaVille(etat, gestes) }
                etat.refusAjout?.let { Text(it, style = style(15)) }
                Bouton("Ajouter une appli", Modifier.fillMaxWidth(), action = gestes::proposerApplis)
            }
        }
    }
}
