package fr.rc4st.assistant.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Noir pur, blanc, gris ; l'ambre pour l'accent, comme les points d'Alma. */
class Teintes {
    val texte = Color(0xFFF4F4F2)
    val discret = Color(0xFFA3A3A0)
    val accent = Color(0xFFF5B041)
    val ambre = accent
    val carte = Color(0xFF111111)
    val bord = Color(0x3DFFFFFF)
    val creux = Color.Black
    val fils = discret
    val clair = texte
    val surClair = Color.Black
}

val LocalTeintes = staticCompositionLocalOf { Teintes() }

@Composable
fun Theme(contenu: @Composable () -> Unit) {
    val t = Teintes()
    val schema = darkColorScheme().copy(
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
