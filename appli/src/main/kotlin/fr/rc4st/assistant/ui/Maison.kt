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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.executeurs.Appareil
import fr.rc4st.assistant.executeurs.BORNES
import fr.rc4st.assistant.executeurs.Sorte
import fr.rc4st.assistant.executeurs.degres
import fr.rc4st.assistant.maison.CompteRendu
import fr.rc4st.assistant.prise.Candidat
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.prise.distinguer
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** La carte « Maison » des réglages. */
@Composable
fun CarteMaison(etat: EtatUi, gestes: Gestes) {
    val n = etat.maison.permis.size
    Carte {
        Discret(
            when {
                !etat.maison.branchee -> "Home Assistant, en HTTPS. Sans lui, tout le reste marche."
                n == 0 -> "Branchée. Aucun appareil permis pour l'instant."
                n == 1 -> "Branchée. 1 appareil permis."
                else -> "Branchée. $n appareils permis."
            },
        )
        BoutonTexte(
            if (etat.maison.branchee) "Régler la maison" else "Brancher ma maison",
            couleur = LocalTeintes.current.accent, marge = 0.dp,
        ) { gestes.reglagesMaison(false) }
    }
}

@Composable
private fun Cadre(retour: String, gestes: Gestes, contenu: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour(retour, gestes::retour) }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) { contenu() }
        }
    }
}

@Composable
private fun Attente(texte: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(24.dp), color = LocalTeintes.current.accent, strokeWidth = 2.dp)
        Discret(texte)
    }
}

@Composable
private fun Panne(message: String, gestes: Gestes) {
    Carte {
        Text(message, style = style(17))
        Discret("Rien n'est gardé pour plus tard.")
        Bouton("Réessayer", Modifier.fillMaxWidth(), action = gestes::rechargerMaison)
    }
}

// Le panneau : la température, les lumières, les scènes.

@Composable
fun PanneauMaison(etat: EtatUi, gestes: Gestes) {
    val vue = etat.vueMaison
    val permis = etat.maison.permis.map { it.id }.toSet()
    val noms = distinguer(etat.maison.permis).associate { (c, nom) -> c.id to nom }
    val la = vue.appareils.filter { it.id in permis }.sortedBy { it.nom }
    fun de(sorte: Sorte) = la.filter { it.sorte == sorte }
    Cadre("Accueil", gestes) {
        Text("Maison", Modifier.semantics { heading() }, style = style(30))
        vue.alerte?.let { Discret(it) }
        vue.erreur?.let { Panne(it, gestes) }
        if (vue.chargement) Attente(if (vue.appareils.isEmpty()) "Je lis la maison…" else "Je relis…")
        if (vue.erreur == null && !vue.chargement && la.isEmpty()) {
            Discret("Aucun appareil permis. Coche-les dans les réglages.")
            Bouton("Choisir les appareils", Modifier.fillMaxWidth()) { gestes.reglagesMaison(false) }
        }
        de(Sorte.THERMOSTAT).forEach { Thermostat(it, noms[it.id] ?: it.nom, vue.lecture, gestes) }
        for ((titre, sorte) in listOf("Lumières" to Sorte.LUMIERE, "Prises" to Sorte.PRISE)) {
            val groupe = de(sorte)
            if (groupe.isNotEmpty()) {
                Carte {
                    Titre(titre)
                    groupe.forEach { Lampe(it, noms[it.id] ?: it.nom, vue.lecture, gestes) }
                }
            }
        }
        val scenes = de(Sorte.SCENE)
        if (scenes.isNotEmpty()) {
            Carte {
                Titre("Scènes")
                scenes.forEach { s ->
                    val nom = noms[s.id] ?: s.nom
                    Bouton(nom, Modifier.fillMaxWidth()) { gestes.agirMaison(GesteMaison.Scene(s.id), "Panneau Maison : lancer $nom") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Thermostat(a: Appareil, nom: String, lecture: Int, gestes: Gestes) {
    var voulue by remember(a.id, a.consigne, lecture) { mutableStateOf(a.consigne) }
    val enAttente = remember(a.id) { arrayOfNulls<Double>(1) }
    fun envoyer(v: Double) {
        enAttente[0] = null
        gestes.agirMaison(GesteMaison.Regler(listOf(a.id), v, null), "Panneau Maison : $nom à ${degres(v)}")
    }
    // Quitter le panneau juste après − ou + : le réglage part quand même.
    DisposableEffect(a.id) { onDispose { enAttente[0]?.let(::envoyer) } }
    // Plusieurs touches de suite ne font qu'une demande.
    LaunchedEffect(voulue) {
        val v = voulue
        if (v != null && v != a.consigne) {
            delay(900)
            envoyer(v)
        }
    }
    fun changer(pas: Double) {
        voulue = ((voulue ?: 19.0) + pas).coerceIn(BORNES)
        enAttente[0] = voulue?.takeIf { it != a.consigne }
    }
    Carte {
        Titre(nom)
        if (!a.disponible) {
            Discret("Injoignable dans la maison.")
        } else {
            Text(
                a.temperature?.let(::degres) ?: "Température inconnue",
                style = style(if (a.temperature == null) 19 else 40),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Bouton("−", Modifier.size(56.dp).semantics { contentDescription = "Baisser $nom" }) { changer(-0.5) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Discret("Consigne", taille = 13)
                    Text(voulue?.let(::degres) ?: "—", style = style(24))
                }
                Bouton("+", Modifier.size(56.dp).semantics { contentDescription = "Monter $nom" }) { changer(0.5) }
            }
            FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if ("auto" in a.modes || a.offre("schedule") != null) {
                    val enAuto = a.etat == "auto" && (a.offre("schedule") == null || a.surPrereglage == "schedule")
                    if (enAuto) {
                        Discret("En automatique", Modifier.padding(vertical = 14.dp))
                    } else {
                        Bouton("Automatique") {
                            gestes.agirMaison(GesteMaison.Auto(listOf(a.id)), "Panneau Maison : $nom en automatique")
                        }
                    }
                }
            }
        }
    }
}

private fun etatLisible(a: Appareil) = when {
    !a.disponible -> "Injoignable"
    a.etat == "on" -> "Allumé" + a.intensite?.takeIf { a.reglable }?.let { " · $it %" }.orEmpty()
    a.etat == "off" -> "Éteint"
    else -> "État inconnu"
}

@Composable
private fun Lampe(a: Appareil, nom: String, lecture: Int, gestes: Gestes) {
    val allumee = a.etat == "on"
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(allumee, enabled = a.disponible, role = Role.Switch) {
                val verbe = if (it) "allumer" else "éteindre"
                gestes.agirMaison(GesteMaison.Eclairer(listOf(a.id), it), "Panneau Maison : $verbe $nom")
            },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(nom, style = style(17))
                Discret(etatLisible(a) + if (a.membres.isEmpty()) "" else " · groupe de ${a.membres.size}", taille = 13)
            }
            Switch(checked = allumee, onCheckedChange = null, enabled = a.disponible)
        }
        if (a.reglable && allumee) {
            var valeur by remember(a.id, a.intensite, lecture) { mutableFloatStateOf((a.intensite ?: 100).toFloat()) }
            Slider(
                value = valeur,
                onValueChange = { valeur = it },
                valueRange = 1f..100f,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Intensité de $nom" },
                colors = SliderDefaults.colors(
                    thumbColor = LocalTeintes.current.accent,
                    activeTrackColor = LocalTeintes.current.accent,
                    inactiveTrackColor = LocalTeintes.current.discret.copy(alpha = 0.25f),
                ),
                onValueChangeFinished = {
                    val pct = valeur.roundToInt()
                    gestes.agirMaison(GesteMaison.Eclairer(listOf(a.id), true, pct), "Panneau Maison : $nom à $pct %")
                },
            )
        }
    }
}

// Les réglages : la connexion, puis ce qui est permis.

@Composable
fun ReglagesMaison(etat: EtatUi, ecran: Ecran.ReglagesMaison, gestes: Gestes, ouvertes: Set<Sorte> = emptySet()) {
    Cadre("Réglages", gestes) {
        Text("Maison", Modifier.semantics { heading() }, style = style(30))
        if (ecran.formulaire) Formulaire(etat, gestes) else Appareils(etat, gestes, ouvertes)
    }
}

@Composable
private fun Champ(valeur: String, change: (String) -> Unit, libelle: String, exemple: String, secret: Boolean = false) {
    OutlinedTextField(
        value = valeur,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(libelle) },
        placeholder = { Discret(exemple) },
        singleLine = true,
        textStyle = style(16),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri,
            autoCorrectEnabled = false,
        ),
    )
}

@Composable
private fun Formulaire(etat: EtatUi, gestes: Gestes) {
    var locale by rememberSaveable { mutableStateOf(etat.maison.locale) }
    var dehors by rememberSaveable { mutableStateOf(etat.maison.dehors) }
    // Le jeton n'est jamais mis de côté par le système : pas de « saveable ».
    var jeton by remember { mutableStateOf("") }
    Discret(
        "Le jeton se crée dans Home Assistant : ton profil, Sécurité, « Jetons d'accès longue durée ». " +
            "Il reste sur ce téléphone, chiffré.",
    )
    Champ(locale, { locale = it }, "Adresse à la maison", "https://maison.exemple.test:8123")
    Champ(dehors, { dehors = it }, "Adresse du dehors (facultative)", "https://ailleurs.exemple.test")
    Champ(jeton, { jeton = it }, "Jeton d'accès", "Colle-le ici", secret = true)
    etat.refusMaison?.let { Text(it, style = style(16)) }
    if (etat.connexion) {
        Attente("Je frappe à la porte…")
    } else {
        Bouton("Connecter", Modifier.fillMaxWidth(), Genre.PLEIN) {
            if (locale.isNotBlank() && jeton.isNotBlank()) gestes.connecterMaison(locale, dehors, jeton)
        }
    }
}

private val SECTIONS = listOf(
    Sorte.LUMIERE to "Lumières", Sorte.PRISE to "Prises", Sorte.SCENE to "Scènes", Sorte.THERMOSTAT to "Thermostats",
)

@Composable
private fun Appareils(etat: EtatUi, gestes: Gestes, ouvertes: Set<Sorte>) {
    val vue = etat.vueMaison
    val permis = etat.maison.permis.map { it.id }.toSet()
    var cherche by rememberSaveable { mutableStateOf("") }
    var depliees by remember { mutableStateOf(ouvertes) }
    val accent = LocalTeintes.current.accent
    vue.alerte?.let { Discret(it) }
    vue.erreur?.let { Panne(it, gestes) }
    if (vue.chargement) Attente("Je lis la maison…")
    if (vue.appareils.isNotEmpty()) {
        Discret("Seuls les appareils cochés peuvent être commandés. Un nouvel appareil n'est pas coché.")
        Champ(cherche, { cherche = it }, "Chercher", "salon, lampe…")
        val noms = distinguer(vue.appareils.map { Candidat(it.id, it.nom, vue.pieces[it.id].orEmpty()) })
            .associate { (c, nom) -> c.id to nom }
        for ((sorte, titre) in SECTIONS) {
            val tous = vue.appareils.filter { it.sorte == sorte }
            val trouves = tous.filter {
                cherche.isBlank() || it.nom.contains(cherche.trim(), true) || vue.pieces[it.id].orEmpty().contains(cherche.trim(), true)
            }.sortedBy { it.nom.lowercase() }
            val ouverte = sorte in depliees || cherche.isNotBlank()
            val coches = tous.count { it.id in permis }
            if (tous.isNotEmpty() && (cherche.isBlank() || trouves.isNotEmpty())) Carte {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
                        depliees = if (sorte in depliees) depliees - sorte else depliees + sorte
                    },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Titre(titre, Modifier.weight(1f))
                    Discret("$coches sur ${tous.size}")
                    Chevron(if (ouverte) Sens.HAUT else Sens.BAS)
                }
                if (ouverte) {
                    if (sorte == Sorte.LUMIERE) {
                        val toutes = coches == tous.size
                        Bouton(if (toutes) "Aucune lumière" else "Toutes les lumières", Modifier.fillMaxWidth()) {
                            gestes.permettre(tous.map { it.id }, !toutes)
                        }
                    }
                    trouves.forEach { a -> Coche(a, noms.getValue(a.id), vue.pieces[a.id], a.id in permis, gestes) }
                }
            }
        }
    }
    if (!vue.chargement && vue.erreur == null && vue.appareils.isEmpty()) Discret("La maison n'a aucun appareil à proposer.")
    Discret("Les serrures, alarmes, portails, volets, scripts et automatisations ne sont jamais proposés.", taille = 13)
    Carte {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(etat.maison.baisser, role = Role.Switch) {
                gestes.baisserEnPartant(it)
            },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Baisser le chauffage quand je pars", Modifier.weight(1f), style = style(17))
            Switch(checked = etat.maison.baisser, onCheckedChange = null)
        }
        Discret("Mode « absent » du thermostat, sinon 16 °C.", taille = 13)
    }
    Carte {
        Discret(etat.maison.locale + if (etat.maison.dehors.isEmpty()) "" else "\n${etat.maison.dehors}")
        BoutonTexte("Changer l'adresse ou le jeton", couleur = accent, marge = 0.dp) { gestes.reglagesMaison(true) }
        if (etat.oubliMaison) {
            Text("Oublier les adresses, le jeton et les appareils cochés ?", style = style(16))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Bouton("Garder", Modifier.weight(1f)) { gestes.demanderOubliMaison(false) }
                Bouton("Oublier", Modifier.weight(1f), Genre.PLEIN, gestes::oublierMaison)
            }
        } else {
            BoutonTexte("Oublier cette maison", marge = 0.dp) { gestes.demanderOubliMaison(true) }
        }
    }
}

@Composable
private fun Coche(a: Appareil, nom: String, piece: String?, coche: Boolean, gestes: Gestes) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(coche, role = Role.Checkbox) {
            gestes.permettre(listOf(a.id), it)
        },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = coche, onCheckedChange = null)
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(nom, style = style(16))
            val detail = listOfNotNull(
                piece?.takeIf { it.isNotEmpty() },
                a.membres.size.takeIf { it > 0 }?.let { if (a.sorte == Sorte.SCENE) "$it appareils" else "groupe de $it" },
                a.id.substringAfter('.'),
            )
            Discret(detail.joinToString(" · "), taille = 13)
        }
    }
}

// Les panneaux du bas.

@Composable
fun DemandeMaison(panneau: Panneau.Demande, gestes: Gestes, tu: Boolean = false) {
    // La question en grand, les choix dessous.
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // À voix haute, il ne reste que les choix.
        if (!panneau.tue) Text("« ${panneau.phrase} »", style = style(25, FontWeight.Medium), textAlign = TextAlign.Center)
        if (!tu) Discret(panneau.message, taille = 17)
        panneau.choix.forEach { c ->
            Bouton(c.libelle, Modifier.fillMaxWidth()) { gestes.agirMaison(c.geste, panneau.phrase) }
        }
        Bouton("Noter", Modifier.fillMaxWidth(), Genre.PLEIN) { gestes.noterQuandMeme(panneau.phrase) }
        BoutonTexte("Ne rien faire", action = gestes::fermerPanneau)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompteMaison(compte: CompteRendu, gestes: Gestes, tu: Boolean = false) {
    if (!tu) {
        Discret("Maison")
        Text(compte.message, style = style(19))
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        compte.evenement?.let { cle -> BoutonTexte("Pourquoi ?") { gestes.pourquoiAction(cle) } }
        compte.annulable?.let { cle -> BoutonTexte("Annuler") { gestes.defaireMaison(cle) } }
        BoutonTexte("C'est bon", couleur = LocalTeintes.current.accent, action = gestes::fermerPanneau)
    }
}
