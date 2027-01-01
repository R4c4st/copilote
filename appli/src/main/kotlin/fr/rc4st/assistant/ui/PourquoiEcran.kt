package fr.rc4st.assistant.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Preuve
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val PREUVES_MONTREES = 5

@Composable
fun PourquoiEcran(etat: EtatUi, ecran: Ecran.Explication, gestes: Gestes) {
    val t = LocalTeintes.current
    val p = ecran.contenu
    Box(Modifier.fillMaxSize()) {
        Fond()
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.padding(start = 20.dp, top = 8.dp)) { LienRetour("Retour", gestes::retour) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    p?.enonce ?: "Je n'ai rien à expliquer ici.",
                    Modifier.semantics { heading() },
                    style = TextStyle(
                        fontSize = if (ecran.constat) 24.sp else 21.sp,
                        lineHeight = if (ecran.constat) 31.sp else 28.sp,
                        fontWeight = FontWeight.Light, letterSpacing = (-0.3).sp, color = t.texte,
                    ),
                )
                if (p == null) return@Column
                val montrees = if (ecran.constat) PREUVES_MONTREES else p.preuves.size
                val jugees = p.preuves.filter { it.tenue != null }
                if (ecran.constat && jugees.isNotEmpty()) Grappes(jugees)
                Column {
                    p.preuves.take(montrees).forEach { LignePreuve(it, etat, ecran.constat) }
                }
                val autres = p.total - minOf(montrees, p.preuves.size)
                if (autres > 0) Discret(if (autres == 1) "et 1 autre" else "et $autres autres")
                if (ecran.constat) Discret("Sans nouvelle preuve, ce constat s'effacera tout seul.")
            }
            if (ecran.constat && p != null) {
                Column(
                    Modifier.padding(horizontal = 28.dp).padding(top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Bouton("C'est juste", Modifier.weight(1f), Genre.PLEIN) { gestes.juger(ecran.cle, Jugement.JUSTE) }
                        Bouton("C'est faux", Modifier.weight(1f)) { gestes.juger(ecran.cle, Jugement.FAUX) }
                    }
                    BoutonTexte("Ne regarde pas ça", Modifier.fillMaxWidth()) {
                        gestes.juger(ecran.cle, Jugement.NE_REGARDE_PAS)
                    }
                }
            }
        }
    }
}

@Composable
private fun LignePreuve(preuve: Preuve, etat: EtatUi, constat: Boolean) {
    val t = LocalTeintes.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (constat) Point(if (preuve.tenue == true) t.ambre else null)
        Text(preuve.libelle, Modifier.weight(1f), style = style(15))
        if (constat) preuve.quand?.let { Discret(quandCourt(it, etat.maintenant, etat.zone), taille = 14) }
    }
}

/** Une grappe par groupe, un point par preuve, les points reliés à leurs voisins. */
@Composable
private fun Grappes(preuves: List<Preuve>) {
    val t = LocalTeintes.current
    val groupes = preuves.groupBy { it.groupe }.entries.sortedBy { it.value.size }.take(2)
    val plusGrand = groupes.maxOf { it.value.size }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            for ((nom, liste) in groupes) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val tenues = liste.count { it.tenue == true }
                    Canvas(
                        Modifier.fillMaxWidth().height(150.dp).semantics {
                            contentDescription = "${nom.orEmpty()} : $tenues sur ${liste.size}"
                        },
                    ) {
                        // Spirale régulière : les points tenus au cœur.
                        val tries = liste.sortedByDescending { it.tenue }
                        val rayon = minOf(size.width, size.height) / 2 - 8.dp.toPx()
                        val pas = rayon / sqrt(maxOf(plusGrand, 12).toFloat())
                        val points = tries.indices.map { i ->
                            val a = i * 2.39996f
                            val r = pas * sqrt(i + 0.5f)
                            Offset(center.x + r * cos(a), center.y + r * sin(a))
                        }
                        points.forEachIndexed { i, a ->
                            points.indices.filter { it != i }.sortedBy { (points[it] - a).getDistanceSquared() }
                                .take(2)
                                .forEach { drawLine(t.fils.copy(alpha = 0.45f), a, points[it], 0.8.dp.toPx()) }
                        }
                        val r = minOf(6.dp.toPx(), pas * 0.55f)
                        points.forEachIndexed { i, a ->
                            if (tries[i].tenue == true) {
                                drawCircle(t.ambre, r, a)
                            } else {
                                drawCircle(t.creux, r, a)
                                drawCircle(t.discret, r * 0.9f, a, style = Stroke(1.4.dp.toPx()))
                            }
                        }
                    }
                    nom?.let { Text(it, style = style(14), textAlign = TextAlign.Center) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Legende(true, "le jour prévu")
            Legende(false, "pas le jour prévu")
        }
    }
}

@Composable
private fun Legende(plein: Boolean, texte: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Point(if (plein) LocalTeintes.current.ambre else null)
        Discret(texte, taille = 14)
    }
}
