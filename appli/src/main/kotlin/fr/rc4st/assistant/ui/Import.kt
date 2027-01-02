package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
    if (i.propositions.isNotEmpty() && !i.reprise) return Relire(i, gestes)
    Page("Ce qu'Alma retient", "Faire venir la mémoire de Nestor", gestes) {
        i.message?.let { Text(it, style = style(15)) }
        if (i.travaille) Discret("Un instant…")
        if (i.reprise) {
            val n = i.propositions.size
            Text("Tu en étais là : ${notes(n)} triées.", style = style(17))
            Bouton("Continuer", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::continuerImport)
            Bouton("Tout recommencer", Modifier.fillMaxWidth(), action = gestes::recommencerImport)
            return@Page
        }
        Discret("En lecture seule : rien de Nestor n'est modifié. Rien n'entre au carnet avant ta relecture.")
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
        Carte {
            Text("Son fichier de sauvegarde", style = style(17))
            Discret("Les choses en cours et la fiche « Qui je suis ».")
            Bouton("Choisir le fichier", Modifier.fillMaxWidth(), action = gestes::choisirSauvegardeNestor)
        }
        Carte {
            Text("Ajouter un texte", style = style(17))
            Champ(i.texte, "Texte à ajouter", une = false, change = gestes::saisirImport)
            Bouton("Ajouter", Modifier.fillMaxWidth()) { gestes.ajouterTexte(i.texte) }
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

private fun notes(n: Int) = if (n == 1) "1 note" else "$n notes"

/** La relecture : une liste paresseuse, et « Garder » toujours sous le pouce. */
@Composable
private fun Relire(i: VueImport, gestes: Gestes) {
    val gardees = i.propositions.count { it.gardee && it.texte.isNotBlank() }
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Ce qu'Alma retient", gestes::retour) }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        i.message?.let { Text(it, style = style(15)) }
                        Discret("Relis : décoche, corrige ou retire. Rien n'est encore entré.")
                        BoutonTexte("Tout garder", couleur = LocalTeintes.current.accent, marge = 0.dp) {
                            gestes.cocherImport(null, true)
                        }
                    }
                }
                itemsIndexed(i.propositions) { rang, p ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (rang == 0 || i.propositions[rang - 1].groupe != p.groupe) {
                            Titre(p.groupe.replaceFirstChar(Char::uppercaseChar))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                BoutonTexte("Tout cocher", marge = 0.dp) { gestes.cocherImport(p.groupe, true) }
                                BoutonTexte("Tout écarter", marge = 0.dp) { gestes.cocherImport(p.groupe, false) }
                            }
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
                }
            }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (i.travaille) Discret("Un instant…")
                if (i.quitter) {
                    Text("Que faire de cette relecture ?", style = style(16))
                    Bouton("Garder maintenant", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::garderImport)
                    Bouton("Finir plus tard", Modifier.fillMaxWidth(), action = gestes::finirImportPlusTard)
                    Bouton("Abandonner", Modifier.fillMaxWidth(), action = gestes::abandonnerImport)
                } else {
                    Bouton("Garder ${notes(gardees)}", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::garderImport)
                }
            }
        }
    }
}
