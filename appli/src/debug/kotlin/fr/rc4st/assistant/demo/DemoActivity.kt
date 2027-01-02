package fr.rc4st.assistant.demo

import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import fr.rc4st.assistant.carnet.Note
import fr.rc4st.assistant.consultation.LigneConnecteur
import fr.rc4st.assistant.consultation.Widgets
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.intelligence.ReglageCerveau
import fr.rc4st.assistant.prise.Avance
import fr.rc4st.assistant.prise.Choix
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.rendu.Bibliotheque
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.voix.Transfert
import fr.rc4st.assistant.voix.VueEstelle
import fr.rc4st.assistant.voix.VueVoix
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val PHRASE = "Trois choses réglées aujourd'hui. Le reste peut attendre lundi."

/** Un état figé, choisi par l'extra « etat ». Rien n'est lu ni écrit. */
class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val etat = etat(intent.getStringExtra("etat").orEmpty())
        val niveau = { (.5 + .5 * sin(System.nanoTime() / 1.4e8)).toFloat() }
        val nom = intent.getStringExtra("etat")
        if (nom == "widget") lireLeWidgetDEssai()
        setContent {
            Theme {
                // « note » : une chose est notée toutes les trois secondes.
                var reaction by remember { mutableStateOf<Reaction?>(null) }
                if (nom == "note") {
                    LaunchedEffect(Unit) {
                        val golf = Bibliotheque(assets.open("icones.bin").use { it.readBytes() }).dessin("Golf")
                        var n = 0
                        while (true) {
                            delay(3_000)
                            reaction = Reaction(++n, Humeur.NOTE, golf, SystemClock.elapsedRealtime())
                        }
                    }
                }
                Racine(etat.copy(reaction = reaction), object : Gestes {}, niveau = niveau)
            }
        }
    }

    /** Lie le widget d'essai, le lit sans l'afficher et l'écrit au journal, où le script le cherche. */
    private fun lireLeWidgetDEssai() {
        thread {
            val w = Widgets(this, elleMeme = "")
            val id = w.reserver()
            val lie = w.lier(id, ComponentName(this, WidgetEssai::class.java))
            val lu = if (lie) w.lire(id, 5_000) else ""
            val parAlma = if (lie) Widgets(this).lire(id, 5_000) else ""
            Log.i("essai", "widget lie=$lie lu=[${lu.replace('\n', ' ')}] refuse=${parAlma.isEmpty()}")
            w.liberer(id)
        }
    }

    private fun etat(nom: String): EtatUi {
        val zone = ZoneId.of("Europe/Paris")
        fun a(heure: Int, minute: Int = 0, jour: Int = 15) =
            LocalDateTime.of(2027, 1, jour, heure, minute).atZone(zone).toInstant().toEpochMilli()
        val colis = Chose("c2", "Récupérer le colis", a(18, 0))
        val base = EtatUi(
            maintenant = a(10, 30), zone = zone, pret = true, version = "0.9",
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
            "voix-estelle" -> base.copy(
                ecran = Ecran.Reglages, groupesOuverts = setOf("voix"),
                estelle = VueEstelle(Transfert(installee = true, recu = 226_846_855), choisie = true, premierSon = 240),
            )
            "parle" -> base.copy(voix = VueVoix(PHRASE, ecrit = false))
            "parle-muet" -> base.copy(voix = VueVoix(PHRASE, ecrit = true, vus = PHRASE.split(' ').size))
            "previent" -> base.copy(previent = true)
            "question-heure" -> base.copy(
                panneau = Panneau.Notee("x", "Golf avec Camille", a(9, 0, 16), remarque = "À quelle heure ?", question = true),
            )
            "cerveau" -> base.copy(ecran = Ecran.Cerveau, cerveau = ReglageCerveau(cle = "x4Qe", depense = 37_000))
            "dort" -> base.copy(dort = true)
            "connecteurs" -> base.copy(
                ecran = Ecran.Connecteurs,
                connecteurs = listOf(
                    LigneConnecteur("meteo", "Météo", "Le nom d'un lieu et un jour, vers open-meteo.com.", true),
                    LigneConnecteur("chercher", "Recherche sur internet", "La question seule, vers Claude.", true),
                ),
            )
            "carnet" -> base.copy(ecran = Ecran.Carnet, notes = listOf(Note("1", "Camille habite Ville-Neuve.", a(9))))
            else -> base
        }
    }
}
