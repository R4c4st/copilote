package fr.rc4st.assistant.demo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.prise.Avance
import fr.rc4st.assistant.prise.Choix
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.sin

/** Un état figé, choisi par l'extra « etat ». Rien n'est lu ni écrit. */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val etat = etat(intent.getStringExtra("etat").orEmpty())
        val niveau = { (.5 + .5 * sin(System.nanoTime() / 1.4e8)).toFloat() }
        setContent { Theme { Racine(etat, object : Gestes {}, niveau = niveau) } }
    }

    private fun etat(nom: String): EtatUi {
        val zone = ZoneId.of("Europe/Paris")
        fun a(heure: Int, minute: Int = 0, jour: Int = 15) =
            LocalDateTime.of(2027, 1, jour, heure, minute).atZone(zone).toInstant().toEpochMilli()
        val colis = Chose("c2", "Récupérer le colis", a(18, 0))
        val base = EtatUi(
            maintenant = a(10, 30), zone = zone, pret = true, version = "0.6",
            flux = Flux(
                avance = Avance(
                    enRetard = listOf(Chose("c1", "Rendre le livre", a(9, 0, 14))),
                    aujourdhui = listOf(
                        Chose("c3", "Appeler le garage", a(14, 0)), colis,
                        Chose("c4", "Sortir les poubelles", a(19, 0)),
                        Chose("c5", "Réserver la table de samedi soir pour six personnes", a(20, 30)),
                    ),
                    sansDate = listOf(Chose("c6", "Choisir un cadeau", null)),
                ),
            ),
        )
        return when (nom) {
            "ecoute" -> base.copy(ecoute = VueEcoute("Rappeler Camille ce soir", 4))
            "analyse" -> base.copy(ecoute = VueEcoute("Rappeler Camille ce soir", 5, analyse = true))
            "reponse" -> base.copy(panneau = Panneau.Notee("x", "Rappeler Camille", a(19, 0)))
            "question" -> base.copy(
                panneau = Panneau.Demande(
                    "allume la lampe", "Lequel ?",
                    listOf(
                        Choix("Lampe du salon", GesteMaison.Eclairer(emptyList(), true)),
                        Choix("Lampe du bureau", GesteMaison.Eclairer(emptyList(), true)),
                    ),
                ),
            )
            "carte" -> base.copy(panneau = Panneau.UneChose(colis))
            "journee" -> base.copy(ecran = Ecran.LesFlux)
            "reglages" -> base.copy(ecran = Ecran.Reglages, groupesOuverts = setOf("voix"))
            else -> base
        }
    }
}
