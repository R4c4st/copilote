package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.modeles.claude.EDITEUR

@Composable
fun EcranImport(etat: EtatUi, gestes: Gestes) {
    val i = etat.import
    Page("Ce qu'Alma retient", "Faire venir la mémoire de Nestor", gestes) {
        i.message?.let { Text(it, style = style(15)) }
        if (i.travaille) Discret("Un instant…")
        if (i.propositions.isNotEmpty()) {
            Relecture(i, gestes)
            return@Page
        }
        Discret("En lecture seule : rien de Nestor n'est modifié. Rien n'entre au carnet avant ta relecture.")
        if (i.memoire) {
            // Jamais gardée avec l'état de l'écran.
            var phrase by remember { mutableStateOf("") }
            Carte {
                Text("Sa mémoire chiffrée", style = style(17))
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Phrase secrète de Nestor" },
                    textStyle = style(17),
                    shape = RoundedCornerShape(20.dp),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                )
                Discret("Ta phrase secrète n'est ni gardée ni envoyée.")
                Bouton("Lire la mémoire", Modifier.fillMaxWidth()) {
                    gestes.lireMemoireNestor(phrase.toCharArray())
                    phrase = ""
                }
            }
        }
        Carte {
            Text("Son fichier de sauvegarde", style = style(17))
            Discret("Les choses en cours et la fiche « Qui je suis ».")
            Bouton("Choisir le fichier", Modifier.fillMaxWidth(), action = gestes::choisirSauvegardeNestor)
        }
        Carte {
            var texte by remember { mutableStateOf("") }
            Text("Ajouter un texte", style = style(17))
            Champ(texte, "Texte à ajouter", une = false) { texte = it }
            Bouton("Ajouter", Modifier.fillMaxWidth()) {
                gestes.ajouterTexte(texte)
                texte = ""
            }
            BoutonTexte("Choisir un fichier .txt", marge = 0.dp, action = gestes::choisirTexte)
        }
        if (i.lignes > 0) {
            Carte {
                Text("${i.lignes} lignes rassemblées", style = style(17))
                Text("Ces textes partent chez $EDITEUR pour être condensés.", style = style(15))
                Discret("Au plus ${dollars(i.cout)}, comptés dans le plafond du mois.")
                Bouton("Envoyer et condenser", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::condenser)
            }
        }
    }
}

@Composable
private fun Relecture(i: VueImport, gestes: Gestes) {
    Discret("Relis : décoche, corrige ou retire. Rien n'est encore entré.")
    var groupe = ""
    i.propositions.forEachIndexed { rang, p ->
        if (p.groupe != groupe) {
            groupe = p.groupe
            Titre(groupe.replaceFirstChar(Char::uppercaseChar))
        }
        Carte {
            Champ(p.texte, "Note ${rang + 1}", une = false) { gestes.retoucher(rang, p.copy(texte = it)) }
            if (p.date.isNotEmpty()) Discret("Datée du ${p.date} : elle deviendra un rappel.", taille = 13)
            BoutonTexte(if (p.gardee) "✓ À garder" else "Écartée", marge = 0.dp) {
                gestes.retoucher(rang, p.copy(gardee = !p.gardee))
            }
            BoutonTexte("Retirer", marge = 0.dp) { gestes.retoucher(rang, null) }
        }
    }
    Bouton("Garder", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::garderImport)
}
