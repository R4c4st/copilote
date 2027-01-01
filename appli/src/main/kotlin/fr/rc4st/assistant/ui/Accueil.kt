package fr.rc4st.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.rc4st.assistant.observation.Vue
import java.time.Instant

private const val DEBUT_JOURNEE = 6 * 60f
private const val FIN_JOURNEE = 23 * 60f

private fun EtatUi.arc(): Arc {
    fun position(ms: Long): Float {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        return ((t.hour * 60 + t.minute - DEBUT_JOURNEE) / (FIN_JOURNEE - DEBUT_JOURNEE)).coerceIn(0f, 1f)
    }
    val aVenir = flux.avance.aujourdhui.filter { !it.faite && it.prevue != null && it.prevue!! > maintenant }
    val rendezVous = duJour(rdv, maintenant, zone).filter { !it.journee && it.debut > maintenant }
    return Arc(position(maintenant), aVenir.map { position(it.prevue!!) }, rendezVous.map { position(it.debut) })
}

@Composable
fun Accueil(etat: EtatUi, gestes: Gestes, anime: Boolean = true) {
    val t = LocalTeintes.current
    val resume = resumer(etat.flux, etat.rappels, etat.maintenant, etat.zone, etat.rdv)
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp)) {
            Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                resume.titre?.let {
                    Text(
                        it,
                        Modifier.semantics { heading() },
                        style = TextStyle(
                            fontSize = 30.sp, lineHeight = 37.sp, fontWeight = FontWeight.Light,
                            letterSpacing = (-0.4).sp, color = t.texte,
                        ),
                    )
                }
                resume.sousTitre?.let {
                    Text(it, style = style(16, couleur = t.discret), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (etat.notificationsCoupees) {
                    BoutonTexte("Notifications coupées : autoriser", couleur = t.accent, action = gestes::reglagesNotifications)
                }
                LigneSauvegarde(etat, gestes)
                etat.alerteSource?.let {
                    BoutonTexte("$it Voir", couleur = t.accent, marge = 0.dp, action = gestes::ouvrirObservation)
                }
            }
            Constellation(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp), etat.arc(), anime)
            resume.silence?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth().padding(bottom = 20.dp),
                    style = style(17, couleur = t.discret),
                    textAlign = TextAlign.Center,
                )
            }
            (resume.pilule ?: pilule(etat.vue))?.let { Pilule(it, gestes::ouvrirFlux) }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BoutonTexte("Écrire", action = gestes::ecrire)
                if (etat.maison.branchee) BoutonTexte("Maison", action = gestes::ouvrirMaison)
                BoutonTexte("Réglages", action = gestes::ouvrirReglages)
            }
        }
    }
}

/** Quand seuls des colis ou des messages attendent. */
private fun pilule(vue: Vue) = when {
    vue.colis.size == 1 -> "1 colis à retirer"
    vue.colis.isNotEmpty() -> "${vue.colis.size} colis à retirer"
    vue.attentes.isNotEmpty() -> "Sans réponse"
    else -> null
}

@Composable
private fun Pilule(libelle: String, action: () -> Unit) {
    val t = LocalTeintes.current
    val forme = RoundedCornerShape(30.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(forme)
            .background(t.carte.copy(alpha = if (t.sombre) 0.85f else 0.75f))
            .border(1.dp, t.bord, forme)
            .clickable(role = Role.Button, onClick = action)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(libelle, Modifier.weight(1f), style = style(16, FontWeight.Normal))
        Chevron(Sens.HAUT)
    }
}
