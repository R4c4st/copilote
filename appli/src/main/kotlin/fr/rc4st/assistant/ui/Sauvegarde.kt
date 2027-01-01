package fr.rc4st.assistant.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.sauvegarde.PHRASE_MIN
import fr.rc4st.assistant.sauvegarde.Resultat
import fr.rc4st.assistant.sauvegarde.normaliser
import fr.rc4st.assistant.sauvegarde.phraseAssezLongue
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dateLisible(ms: Long, zone: ZoneId): String =
    DateTimeFormatter.ofPattern("d MMMM yyyy 'à' H 'h' mm", Locale.FRANCE).format(Instant.ofEpochMilli(ms).atZone(zone))

private fun probleme(resultat: Resultat?): String? = when (resultat) {
    Resultat.NON_CONFIRMEE -> "Dernière sauvegarde non confirmée : le fichier relu n'est pas à jour."
    Resultat.ECHEC -> "La dernière sauvegarde a échoué."
    Resultat.DISPARUE -> "Le fichier n'est plus accessible. Choisis un autre endroit."
    Resultat.ACCES_REFUSE -> "Android ne permet pas de garder l'accès à cet endroit. Choisis ailleurs."
    Resultat.REUSSIE, null -> null
}

/** Au plus une ligne sur l'accueil. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LigneSauvegarde(etat: EtatUi, gestes: Gestes) {
    val s = etat.sauvegarde
    val accent = LocalTeintes.current.accent
    when {
        s.alerte -> BoutonTexte("Sauvegarde en retard : voir", couleur = accent, action = gestes::ouvrirReglages)
        s.aReconfigurer -> BoutonTexte("Sauvegarde à reconfigurer", couleur = accent, action = gestes::ouvrirReglages)
        s.invitation -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoutonTexte("Protéger mes données", couleur = accent, action = gestes::configurerSauvegarde)
            BoutonTexte("Non merci", action = gestes::ecarterInvitation)
        }
        s.vierge && !s.configuree -> BoutonTexte("J'ai une sauvegarde", couleur = accent, action = gestes::restaurer)
    }
}

@Composable
fun CarteSauvegarde(etat: EtatUi, gestes: Gestes) {
    val s = etat.sauvegarde
    val accent = LocalTeintes.current.accent
    var confirmer by remember { mutableStateOf(false) }
    Carte {
        Titre("Sauvegarde")
        if (s.configuree) {
            Discret(s.derniere?.let { "Dernière réussie le ${dateLisible(it, etat.zone)}" } ?: "Pas encore de sauvegarde.")
        } else {
            Discret(
                if (s.aReconfigurer) "À reconfigurer depuis la restauration."
                else "Un fichier chiffré, où tu veux, Google Drive compris.",
            )
        }
        Discret("Elle contient aussi les messages et colis gardés, chiffrés.", taille = 13)
        probleme(s.resultat)?.let { Text(it, style = style(15)) }
        if (s.configuree) {
            Bouton(
                if (etat.sauvegardeEnCours) "Sauvegarde en cours…" else "Sauvegarder maintenant",
                Modifier.fillMaxWidth(),
                action = gestes::sauvegarder,
            )
            Column {
                BoutonTexte("Choisir ailleurs", action = gestes::choisirDestination)
                BoutonTexte("Changer de phrase", action = gestes::changerPhrase)
                BoutonTexte("Restaurer une sauvegarde", action = gestes::restaurer)
            }
        } else {
            Bouton("Configurer", Modifier.fillMaxWidth(), Genre.PLEIN, gestes::configurerSauvegarde)
            BoutonTexte("Restaurer une sauvegarde", action = gestes::restaurer)
        }
        if (s.retourPossible) {
            if (confirmer) {
                Text("Ce que tu as noté depuis la restauration sera perdu.", style = style(15))
                Bouton("Revenir à mes données d'avant", Modifier.fillMaxWidth(), Genre.PLEIN) {
                    confirmer = false
                    gestes.revenirEnArriere()
                }
                BoutonTexte("Garder l'état actuel") { confirmer = false }
            } else {
                BoutonTexte("Revenir en arrière", couleur = accent) { confirmer = true }
            }
        }
    }
}

/** La phrase, le résumé avant remplacement, ou le refus d'un fichier. */
@Composable
fun EcranSauvegarde(etat: EtatUi, gestes: Gestes) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Retour", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (val e = etat.ecran) {
                    is Ecran.Phrase -> Phrase(e, gestes)
                    is Ecran.Resume -> Resume(etat, e, gestes)
                    is Ecran.Refus -> {
                        Text(e.message, style = style(21))
                        Discret("Rien n'a été modifié.")
                        Bouton("Choisir un autre fichier", Modifier.fillMaxWidth(), action = gestes::restaurer)
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun Champ(valeur: String, libelle: String, visible: Boolean, fin: () -> Unit, changer: (String) -> Unit) {
    OutlinedTextField(
        value = valeur,
        onValueChange = changer,
        modifier = Modifier.fillMaxWidth(),
        label = { Discret(libelle, taille = 14) },
        textStyle = style(17),
        shape = RoundedCornerShape(20.dp),
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        // Clavier de mot de passe : ni suggestions, ni apprentissage.
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { fin() }),
    )
}

@Composable
private fun Phrase(ecran: Ecran.Phrase, gestes: Gestes) {
    val nouvelle = ecran.but != But.OUVRIR
    var phrase by remember { mutableStateOf("") }
    var encore by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var reproche by remember { mutableStateOf<String?>(null) }
    val valider = {
        reproche = when {
            !nouvelle -> null
            !phraseAssezLongue(phrase) -> "Au moins $PHRASE_MIN caractères."
            normaliser(phrase) != normaliser(encore) -> "Les deux saisies diffèrent."
            else -> null
        }
        if (reproche == null && phrase.isNotEmpty() && !ecran.travaille) gestes.validerPhrase(phrase)
    }
    Text(if (nouvelle) "Choisis une phrase" else "La phrase de cette sauvegarde", style = style(26))
    if (nouvelle) {
        Discret("Au moins $PHRASE_MIN caractères. Si tu l'oublies, personne ne peut ouvrir la sauvegarde.", taille = 17)
    }
    Champ(phrase, "Phrase", visible, valider) { phrase = it }
    if (nouvelle) Champ(encore, "La même, encore", visible, valider) { encore = it }
    BoutonTexte(if (visible) "Masquer" else "Afficher") { visible = !visible }
    (reproche ?: ecran.erreur)?.let { Text(it, style = style(15)) }
    Bouton(
        when {
            ecran.travaille -> "Un instant…"
            nouvelle -> "Continuer"
            else -> "Ouvrir"
        },
        Modifier.fillMaxWidth(),
        Genre.PLEIN,
        valider,
    )
}

@Composable
private fun Resume(etat: EtatUi, ecran: Ecran.Resume, gestes: Gestes) {
    val a = ecran.apercu
    Text(a.date?.let { "Sauvegarde du ${dateLisible(it, etat.zone)}" } ?: "Sauvegarde", style = style(26))
    val ouvertes = if (a.ouvertes > 1) "${a.ouvertes} choses ouvertes" else "${a.ouvertes} chose ouverte"
    Discret("$ouvertes, ${a.total} au total.", taille = 17)
    if (a.donneesPresentes) {
        Text("Tes données actuelles seront remplacées. Tu pourras revenir en arrière.", style = style(17))
    }
    if (a.abimees) Text("Tes fichiers illisibles seront mis de côté, pas effacés.", style = style(17))
    Bouton(
        when {
            ecran.travaille -> "Un instant…"
            a.donneesPresentes -> "Remplacer mes données"
            else -> "Restaurer"
        },
        Modifier.fillMaxWidth(),
        Genre.PLEIN,
        gestes::confirmerRestauration,
    )
    Bouton("Annuler", Modifier.fillMaxWidth(), action = gestes::retour)
}
