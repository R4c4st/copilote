package fr.rc4st.assistant.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Bleu nuit, verre sombre, blanc doux, or pour ce qui attend, cyan pour l'action. */
class Teintes {
    val texte = Color(0xFFF3F5FB)
    val discret = Color(0xFFA9B1C6)
    val accent = Color(0xFF8BE9F7)
    val ambre = Color(0xFFFFD08A)
    val carte = Color(0xFF12162A)
    val bord = Color(0x33BEC8FF)
    val creux = Color(0xFF080E28)
    val fils = Color(0xFF7F9CF0)
    val clair = Color(0xFFEEF2FF)
    val surClair = Color(0xFF0B0D16)
    val degrade = Brush.verticalGradient(0f to Color(0xFF010104), .5f to Color(0xFF040718), 1f to creux)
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
