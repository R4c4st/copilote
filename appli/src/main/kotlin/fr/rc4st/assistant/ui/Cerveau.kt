package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.modeles.claude.EDITEUR
import fr.rc4st.assistant.modeles.claude.NOM
import fr.rc4st.assistant.modeles.claude.OU_LA_CLE
import java.util.Locale

/** L'accord demandé avant d'enregistrer la clé. */
val ACCORD = "En enregistrant la clé, tu acceptes que ce que tu me dis parte chez $EDITEUR, qui fait tourner $NOM, " +
    "avec la date, tes choses en cours, tes rendez-vous de la semaine et leur lieu, ta ville si tu la donnes, " +
    "mon carnet de notes, ce que mes connecteurs rapportent et nos échanges du jour. " +
    "Jamais tes codes, ton jeton ni les noms de ta maison. Tes messages restent sur le téléphone, sauf ceux " +
    "des personnes que tu coches dans Organisation, si tu l'actives. Chaque demande te coûte, " +
    "dans la limite de 10 $ par mois."

val EN_PLUS = "Cette version envoie en plus chez $EDITEUR : le lieu de tes rendez-vous et ta ville si tu la donnes, " +
    "le carnet de notes qu'Alma tient, les textes que ses connecteurs lisent (météo, recherche, applis que tu choisis) " +
    "et nos échanges du jour."

/** Tant qu'on n'a pas dit « D'accord », rien de tout cela ne part. */
@Composable
private fun Nouveautes(gestes: Gestes) {
    Text(EN_PLUS, style = style(17))
    Discret("Sans ton accord, tout marche comme avant, sans carnet ni connecteurs.")
    Bouton("D'accord", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::accepterNouveautes)
}

@Composable
fun EcranNouveautes(etat: EtatUi, gestes: Gestes) {
    Page("Ma journée", "Avant de continuer", gestes) {
        Carte { MaVille(etat, gestes) }
        Nouveautes(gestes)
        Bouton("Pas maintenant", Modifier.fillMaxWidth(), action = gestes::retour)
    }
}

fun dollars(micro: Long): String = String.format(Locale.FRANCE, "%.2f $", micro / 1_000_000.0)

private fun secondes(ms: Long) = String.format(Locale.FRANCE, "%.1f s", ms / 1000.0)

/** La carte « Cerveau » des réglages. */
@Composable
fun CarteCerveau(etat: EtatUi, gestes: Gestes) {
    val c = etat.cerveau
    Carte {
        Discret(
            if (c.cle == null) "Avec une clé $NOM, je comprends ce que tu dis comme tu le dis. Sans elle, tout marche comme avant."
            else "Dépensé ce mois-ci : ${dollars(c.depense)} sur ${dollars(c.plafond)}.",
        )
        BoutonTexte("Régler le cerveau", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirCerveau)
    }
}

@Composable
internal fun Page(retour: String, titre: String, gestes: Gestes, contenu: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour(retour, gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(titre, Modifier.semantics { heading() }, style = style(28))
                contenu()
            }
        }
    }
}

@Composable
fun ReglagesCerveau(etat: EtatUi, gestes: Gestes) {
    val c = etat.cerveau
    Page("Réglages", "Cerveau", gestes) {
        if (c.cle == null) {
            // Jamais gardée avec l'état de l'écran : elle ne survit pas à une recréation.
            var saisie by remember { mutableStateOf("") }
            Text("La clé $NOM", style = style(17))
            Discret("Elle se crée sur $OU_LA_CLE.")
            OutlinedTextField(
                value = saisie,
                onValueChange = { saisie = it },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Clé" },
                textStyle = style(17),
                shape = RoundedCornerShape(20.dp),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
            Discret(ACCORD)
            Bouton("J'accepte et j'enregistre", Modifier.fillMaxWidth(), Genre.PLEIN) { gestes.enregistrerCle(saisie) }
        } else {
            Carte {
                Text("Clé enregistrée, finissant par ${c.cle}", style = style(17))
                if (c.refusee) Discret("La dernière fois, elle a été refusée.")
                Bouton("Essayer", Modifier.fillMaxWidth(), action = gestes::essayerCle)
                Bouton("Retirer", Modifier.fillMaxWidth(), action = gestes::retirerCle)
            }
        }
        if (c.cle != null && !c.accord) Carte { Nouveautes(gestes) }
        if (c.cle != null) Carte { MaVille(etat, gestes) }
        etat.essaiCle?.let { Text(it, style = style(17)) }
        Carte {
            Text("Ce mois-ci : ${dollars(c.depense)} sur ${dollars(c.plafond)}", style = style(17))
            Discret("Au plafond, je reviens à mes règles jusqu'au mois suivant.")
        }
        Carte {
            if (c.mediane == null || c.pire == null) {
                Discret("Pas encore de mesure.")
            } else {
                Text("Temps médian : ${secondes(c.mediane)}", style = style(17))
                Text("Le plus long : ${secondes(c.pire)}", style = style(17))
                Discret("De la fin de ta phrase à l'acte prêt, sur les ${c.mesures} dernières demandes.")
            }
            c.vitesse?.let {
                Text("À la voix, au milieu : premier son ${secondes(it.son)}", style = style(17))
                Discret(
                    "Après ton dernier mot : envoi ${secondes(it.envoi)}, $NOM ${secondes(it.claude)}, " +
                        "connecteurs ${secondes(it.connecteurs)}.",
                )
            }
        }
        Bouton("Ce qui part", Modifier.fillMaxWidth(), action = gestes::ouvrirCePart)
    }
}

@Composable
fun CePart(etat: EtatUi, gestes: Gestes) {
    Page("Cerveau", "Ce qui part", gestes) {
        val envoi = etat.envoi
        if (envoi == null) {
            Discret("Rien n'est parti depuis l'ouverture de l'application.")
        } else {
            Discret("Le dernier envoi, tel qu'il est parti. La clé voyage à part et ne s'affiche pas.")
            SelectionContainer { Text(envoi, style = style(13)) }
        }
    }
}
