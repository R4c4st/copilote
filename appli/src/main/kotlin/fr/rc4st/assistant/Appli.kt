package fr.rc4st.assistant

import android.app.Application
import fr.rc4st.assistant.branchement.ouvrirCerveau
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.rappels.ServiceRappels
import kotlinx.coroutines.flow.MutableStateFlow

class Appli : Application() {
    /** Un seul exemplaire par processus, pour l'écran comme pour les récepteurs. */
    val cerveau: Cerveau by lazy { ouvrirCerveau(this) }
    val rappels by lazy { ServiceRappels(this) { cerveau } }

    /** Avance quand les données changent hors de l'écran. */
    val changements = MutableStateFlow(0)

    /** Vrai tant que le verrou a été levé. */
    var ouvert = false

    /** Quand l'écran a été quitté ; survit à la recréation de l'activité. */
    var quitteA = 0L
}
