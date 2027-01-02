package fr.rc4st.assistant.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.observation.Attente
import fr.rc4st.assistant.observation.ColisVu
import fr.rc4st.assistant.observation.DUREES
import fr.rc4st.assistant.observation.Personne
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TRANSPORTEURS = mapOf(
    "mondial_relay" to "Mondial Relay", "chronopost" to "Chronopost", "colissimo" to "Colissimo", "dpd" to "DPD",
    "ups" to "UPS", "relais_colis" to "Relais Colis", "amazon" to "Amazon",
)

fun nomColis(c: ColisVu): String {
    val de = c.vendeur?.replaceFirstChar { it.titlecase() } ?: c.transporteur?.let { TRANSPORTEURS[it] ?: it }
    return if (de == null) "Colis" else "Colis $de"
}

private fun limite(c: ColisVu) =
    c.limite?.let { "avant le " + DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE).format(it.atStartOfDay(ZoneOffset.UTC)) }

@Composable
fun LigneColis(colis: ColisVu, etat: EtatUi, gestes: Gestes) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { gestes.ouvrirColis(colis) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Point(LocalTeintes.current.ambre)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(nomColis(colis), style = style(16))
            colis.lieu?.let { Discret(it, taille = 13) }
        }
        limite(colis)?.let { Discret(it) }
    }
}

@Composable
fun PanneauColis(colis: ColisVu, etat: EtatUi, gestes: Gestes) {
    Discret(nomColis(colis))
    val code = colis.code
    if (code != null) {
        Text(code, Modifier.fillMaxWidth(), style = style(44), textAlign = TextAlign.Center)
        Bouton("Copier le code", Modifier.fillMaxWidth()) { gestes.copierCode(code) }
    } else {
        Text("Pas de code dans les messages.", style = style(17))
    }
    colis.lieu?.let { Text(it, style = style(17)) }
    limite(colis)?.let { Discret("À retirer $it") }
    Bouton("Retiré", Modifier.fillMaxWidth(), Genre.PLEIN) { gestes.colisClos(colis.id) }
    BoutonTexte("Ce n'est pas un colis") { gestes.colisClos(colis.id) }
}

@Composable
fun SansReponse(etat: EtatUi, gestes: Gestes, ouvertAuDepart: Boolean) {
    var ouvert by rememberSaveable { mutableStateOf(ouvertAuDepart) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { ouvert = !ouvert },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Titre("Sans réponse · ${etat.vue.attentes.size}")
            Chevron(if (ouvert) Sens.HAUT else Sens.BAS)
        }
        if (ouvert) etat.vue.attentes.forEach { Message(it, etat, gestes) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Message(a: Attente, etat: EtatUi, gestes: Gestes) {
    Carte {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { gestes.ouvrirMessage(a) },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(a.nom, style = style(17))
            val canal = if (a.canal == "sms") "SMS" else a.canal
            Discret("$canal · ${quandCourt(a.at, etat.maintenant, etat.zone)}", taille = 13)
            a.extrait?.let { Text(it, style = style(15), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BoutonTexte("Répondu", marge = 4.dp) { gestes.clore(a) }
            BoutonTexte("Pas important", marge = 4.dp) { gestes.clore(a) }
            BoutonTexte("Noter", couleur = LocalTeintes.current.accent, marge = 4.dp) { gestes.noterMessage(a) }
        }
    }
}

@Composable
fun CarteObservation(etat: EtatUi, gestes: Gestes) {
    val r = etat.observation
    Carte {
        Discret(
            when {
                r.notifications && r.sms -> "Je lis les notifications choisies et les SMS."
                r.notifications -> "Je lis les notifications des applis choisies."
                r.sms -> "Je lis les SMS."
                else -> "Rien n'est lu. Tout reste sur ce téléphone."
            },
        )
        BoutonTexte("Régler", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::ouvrirObservation)
    }
}

@Composable
private fun Interrupteur(libelle: String, actif: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(actif, role = Role.Switch, onValueChange = change),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(libelle, Modifier.weight(1f), style = style(17))
        Switch(checked = actif, onCheckedChange = null)
    }
}

@Composable
private fun Case(libelle: String, coche: Boolean, detail: String? = null, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(coche, role = Role.Checkbox, onValueChange = change),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = coche, onCheckedChange = null)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(libelle, style = style(16))
            detail?.let { Discret(it, taille = 13) }
        }
    }
}

@Composable
private fun Repli(titre: String, ouvertAuDepart: Boolean, contenu: @Composable () -> Unit) {
    var ouvert by rememberSaveable { mutableStateOf(ouvertAuDepart) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { ouvert = !ouvert },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Titre(titre)
            Chevron(if (ouvert) Sens.HAUT else Sens.BAS)
        }
        if (ouvert) contenu()
    }
}

/** Accès manquant : le dire, montrer le chemin, le reste marche. */
@Composable
private fun SansAcces(etat: EtatUi, gestes: Gestes, libelle: String, demander: () -> Unit) {
    Text("Accès pas encore donné, ou retiré. Le reste marche.", style = style(15))
    BoutonTexte(libelle, couleur = LocalTeintes.current.accent, marge = 0.dp, action = demander)
    if (etat.observation.restreintPossible) {
        Discret("Android bloque ? « Paramètre restreint » : Infos de l'appli › menu ⋮ › Autoriser les paramètres restreints.")
        BoutonTexte("Infos de l'appli", marge = 0.dp, action = gestes::reglagesApplication)
    }
}

/** [ouvertes] : sections dépliées d'avance, pour les captures. */
@Composable
fun ReglagesObservation(etat: EtatUi, gestes: Gestes, ouvertes: Boolean = false) {
    val r = etat.observation
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Réglages", gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text("Messages et colis", Modifier.semantics { heading() }, style = style(30))
                Carte {
                    Interrupteur("Notifications", r.notifications, gestes::activerNotifications)
                    Discret("Je lis les notifications des seules applis cochées, à partir de maintenant.")
                    if (r.notifications) {
                        if (!r.accesNotifications) SansAcces(etat, gestes, "Donner l'accès", gestes::accesNotifications)
                        val (avant, autres) = r.applis.partition { it.proposee || it.cochee }
                        avant.forEach { a -> Case(a.nom, a.cochee) { gestes.cocherAppli(a.paquet, it) } }
                        Repli("Autres applis", avant.isEmpty()) {
                            autres.forEach { a -> Case(a.nom, a.cochee) { gestes.cocherAppli(a.paquet, it) } }
                        }
                    }
                }
                Carte {
                    Interrupteur("SMS", r.sms, gestes::activerSms)
                    Discret("Je lis les SMS reçus et envoyés à partir de maintenant, pas l'historique.")
                    if (r.sms && !r.accesSms) SansAcces(etat, gestes, "Autoriser les SMS", gestes::demanderSms)
                }
                Carte {
                    Interrupteur("Appels manqués", r.appels, gestes::activerAppels)
                    Discret("Je lis les notifications de l'appli Téléphone, pour eux seuls, et je les note à rappeler.")
                    if (r.appels && !r.accesNotifications) SansAcces(etat, gestes, "Donner l'accès", gestes::accesNotifications)
                }
                Carte {
                    Titre("Contacts")
                    Discret("Facultatif. Je lis les noms pour savoir qui écrit.")
                    if (r.contacts) Discret("Autorisé.")
                    else BoutonTexte("Autoriser", couleur = LocalTeintes.current.accent, marge = 0.dp, action = gestes::demanderContacts)
                }
                Repli("Personnes importantes", ouvertes) {
                    Discret("Seuls leurs messages sont gardés et peuvent attendre une réponse. Les groupes, jamais.")
                    Discret("Pour WhatsApp et Snapchat, je ne vois pas toujours que tu as répondu.")
                    if (etat.vue.personnes.isEmpty()) Discret("Personne n'a encore écrit.")
                    etat.vue.personnes.forEach { Quelquun(it, gestes) }
                }
                Repli("Ce que je garde", ouvertes) {
                    Discret("Le texte des messages est effacé après :")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DUREES.forEach { j ->
                            Bouton("$j jours", genre = if (j == r.jours) Genre.PLEIN else Genre.CONTOUR) { gestes.conserver(j) }
                        }
                    }
                    Discret("Qui et quand restent 90 jours. Les colis retirés partent après 30 jours.")
                    Discret("Codes, mots de passe, IBAN et cartes sont masqués. La sauvegarde contient ce qui est gardé, chiffré.")
                    if (etat.oubliMessages) {
                        Text("Oublier tous les messages, les noms et les colis ?", style = style(16))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Bouton("Garder", Modifier.weight(1f)) { gestes.demanderOubliMessages(false) }
                            Bouton("Oublier", Modifier.weight(1f), Genre.PLEIN, gestes::toutOublierMessages)
                        }
                    } else {
                        BoutonTexte("Tout oublier des messages", marge = 0.dp) { gestes.demanderOubliMessages(true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Quelquun(p: Personne, gestes: Gestes) {
    var confirmer by rememberSaveable(p.cle) { mutableStateOf(false) }
    Column {
        Case(p.nom, p.importante, if (p.canal == "sms") "SMS" else p.canal) { gestes.importante(p.cle, it) }
        if (confirmer) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bouton("Garder", Modifier.weight(1f)) { confirmer = false }
                Bouton("Oublier", Modifier.weight(1f), Genre.PLEIN) { gestes.oublierPersonne(p.cle) }
            }
        } else {
            BoutonTexte("Oublier cette personne") { confirmer = true }
        }
    }
}
