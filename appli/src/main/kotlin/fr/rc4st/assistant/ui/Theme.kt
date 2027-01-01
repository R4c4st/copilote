package fr.rc4st.assistant.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

class Teintes(
    val sombre: Boolean,
    val fond: List<Pair<Float, Color>>,
    val texte: Color,
    val discret: Color,
    val accent: Color,
    val carte: Color,
    val bord: Color,
    val ambre: Color,
    val soleil: Color,
    val fils: Color,
    val branches: Color,
    val noyaux: Color,
    val arc: Color,
) {
    val degrade: Brush get() = Brush.verticalGradient(*fond.toTypedArray())

    /** La couleur du fond, pour le creux des points évidés. */
    val creux: Color get() = fond[1].second
}

private val Clair = Teintes(
    sombre = false,
    fond = listOf(0f to Color(0xFFE3F4F5), 0.48f to Color(0xFFF7FBFC), 1f to Color(0xFFE9F6F6)),
    texte = Color(0xFF0F2229),
    discret = Color(0xFF45616A),
    accent = Color(0xFF0B6570),
    carte = Color(0xFFFCFEFE),
    bord = Color(0xFFFFFFFF),
    ambre = Color(0xFFB07A14),
    soleil = Color(0xFFD9982B),
    fils = Color(0xFF2A7F88),
    branches = Color(0xFF1F6D76),
    noyaux = Color(0xFF145C65),
    arc = Color(0xFF4D7F88),
)

private val Sombre = Teintes(
    sombre = true,
    fond = listOf(0f to Color(0xFF03141A), 0.5f to Color(0xFF061C23), 1f to Color(0xFF0A2A31)),
    texte = Color(0xFFE6F0F1),
    discret = Color(0xFF9DB8BD),
    accent = Color(0xFF7FD6DC),
    carte = Color(0xFF0E2B33),
    bord = Color(0xFF1E414A),
    ambre = Color(0xFFE8B64C),
    soleil = Color(0xFFE8B64C),
    fils = Color(0xFF5FC7CF),
    branches = Color(0xFF7FD6DC),
    noyaux = Color(0xFFCFF3F4),
    arc = Color(0xFF6FA3AB),
)

val LocalTeintes = staticCompositionLocalOf { Clair }

@Composable
fun Theme(sombre: Boolean = isSystemInDarkTheme(), contenu: @Composable () -> Unit) {
    val t = if (sombre) Sombre else Clair
    val base = if (sombre) darkColorScheme() else lightColorScheme()
    val schema = base.copy(
        primary = t.accent,
        onPrimary = t.creux,
        background = t.creux,
        onBackground = t.texte,
        surface = t.carte,
        onSurface = t.texte,
        onSurfaceVariant = t.discret,
        outline = t.discret,
        surfaceContainerHigh = t.carte,
        surfaceContainerHighest = t.carte,
    )
    CompositionLocalProvider(LocalTeintes provides t) {
        MaterialTheme(colorScheme = schema, content = contenu)
    }
}
