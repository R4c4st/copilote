package fr.rc4st.assistant

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.performTouchInput

/** Un vrai doigt ne reste pas immobile : quelques pixels de tremblement pendant une centaine de millisecondes. */
fun TouchInjectionScope.appuiTremblant(ou: Offset = center) {
    down(ou)
    listOf(Offset(1f, 2f), Offset(-2f, 1f), Offset(3f, -2f), Offset(1f, 3f), Offset(-2f, -3f)).forEach {
        // moveBy avance l'horloge de lui-même : « delayMillis » est tout le temps écoulé.
        moveBy(it, delayMillis = 20)
    }
    advanceEventTime(10)
    up()
}

fun SemanticsNodeInteraction.toucherCommeUnDoigt() = performTouchInput { appuiTremblant() }
