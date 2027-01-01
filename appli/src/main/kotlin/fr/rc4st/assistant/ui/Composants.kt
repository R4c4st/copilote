package fr.rc4st.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Pilule = RoundedCornerShape(percent = 50)

@Composable
fun style(taille: Int, poids: FontWeight = FontWeight.Light, couleur: Color = LocalTeintes.current.texte) =
    TextStyle(fontSize = taille.sp, lineHeight = (taille * 1.35f).sp, fontWeight = poids, color = couleur)

@Composable
fun Titre(texte: String, modifier: Modifier = Modifier) = Text(
    texte,
    modifier.semantics { heading() },
    style = style(19, FontWeight.Normal),
)

@Composable
fun Discret(texte: String, modifier: Modifier = Modifier, taille: Int = 15) =
    Text(texte, modifier, style = style(taille, couleur = LocalTeintes.current.discret))

enum class Genre { PLEIN, CONTOUR }

@Composable
fun Bouton(libelle: String, modifier: Modifier = Modifier, genre: Genre = Genre.CONTOUR, action: () -> Unit) {
    val t = LocalTeintes.current
    val plein = genre == Genre.PLEIN
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(Pilule)
            .background(if (plein) t.texte else Color.Transparent)
            .border(1.dp, if (plein) t.texte else t.discret, Pilule)
            .clickable(role = Role.Button, onClick = action)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            libelle,
            style = style(15, FontWeight.Normal, if (plein) t.creux else t.texte),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun BoutonTexte(
    libelle: String,
    modifier: Modifier = Modifier,
    couleur: Color = LocalTeintes.current.discret,
    marge: Dp = 8.dp,
    action: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(Pilule)
            .clickable(role = Role.Button, onClick = action)
            .padding(horizontal = marge),
        contentAlignment = Alignment.Center,
    ) {
        Text(libelle, style = style(15, FontWeight.Normal, couleur))
    }
}

@Composable
fun Carte(modifier: Modifier = Modifier, contenu: @Composable ColumnScope.() -> Unit) {
    val t = LocalTeintes.current
    val forme = RoundedCornerShape(24.dp)
    val ombre = Color(0xFF145C65).copy(alpha = 0.35f)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(8.dp, forme, ambientColor = ombre, spotColor = ombre)
            .background(t.carte, forme)
            .border(BorderStroke(1.dp, t.bord), forme)
            .padding(PaddingValues(20.dp)),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = contenu,
    )
}

enum class Sens { GAUCHE, HAUT, BAS }

@Composable
fun Chevron(sens: Sens, modifier: Modifier = Modifier) {
    val couleur = LocalTeintes.current.discret
    Canvas(modifier.size(16.dp)) {
        val u = size.width / 16f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        val points = when (sens) {
            Sens.GAUCHE -> listOf(p(10f, 3f), p(5f, 8f), p(10f, 13f))
            Sens.HAUT -> listOf(p(3f, 10f), p(8f, 5f), p(13f, 10f))
            Sens.BAS -> listOf(p(3f, 6f), p(8f, 11f), p(13f, 6f))
        }
        val chemin = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(chemin, couleur, style = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun LienRetour(libelle: String, action: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(Pilule)
            .clickable(role = Role.Button, onClick = action)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chevron(Sens.GAUCHE)
        Discret(libelle)
    }
}

/** Point plein (ambre ou accent) ou évidé. */
@Composable
fun Point(plein: Color?, modifier: Modifier = Modifier) {
    val bord = LocalTeintes.current.discret
    Canvas(modifier.size(16.dp)) {
        val u = size.width / 16f
        if (plein != null) drawCircle(plein, 4.5f * u) else drawCircle(bord, 4f * u, style = Stroke(1.4f * u))
    }
}
