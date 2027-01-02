package fr.rc4st.assistant

import fr.rc4st.assistant.organisation.VueTiroir
import fr.rc4st.assistant.organisation.Moment
import fr.rc4st.assistant.organisation.Espace
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import fr.rc4st.assistant.agenda.EtatAgenda
import fr.rc4st.assistant.carnet.DE_NESTOR
import fr.rc4st.assistant.carnet.Note
import fr.rc4st.assistant.connecteurs.Derniere
import fr.rc4st.assistant.consultation.LigneConnecteur
import fr.rc4st.assistant.ui.AjoutAppli
import fr.rc4st.assistant.ui.Proposee
import fr.rc4st.assistant.ui.VueImport
import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.intelligence.Defaire
import fr.rc4st.assistant.intelligence.ReglageCerveau
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.Appareil
import fr.rc4st.assistant.executeurs.Issue
import fr.rc4st.assistant.executeurs.Souci
import fr.rc4st.assistant.executeurs.Sorte
import fr.rc4st.assistant.maison.CompteRendu
import fr.rc4st.assistant.maison.ReglageMaison
import fr.rc4st.assistant.maison.VueMaison
import fr.rc4st.assistant.prise.Candidat
import fr.rc4st.assistant.prise.Choix
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Preuve
import fr.rc4st.assistant.prise.SensCoupe
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.rendu.Bibliotheque
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.sauvegarde.Apercu
import fr.rc4st.assistant.sauvegarde.InfoSauvegarde
import fr.rc4st.assistant.sauvegarde.Resultat
import fr.rc4st.assistant.ui.Bandeau
import fr.rc4st.assistant.ui.But
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.FluxEcran
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.voix.Transfert
import fr.rc4st.assistant.voix.VueEstelle
import fr.rc4st.assistant.voix.VueVoix
import fr.rc4st.assistant.ui.Fond
import fr.rc4st.assistant.ui.VoixEstelleReglages
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.ReglagesMaison
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.observation.AppliVue
import fr.rc4st.assistant.observation.Attente
import fr.rc4st.assistant.observation.ColisVu
import fr.rc4st.assistant.observation.Personne
import fr.rc4st.assistant.observation.ReglageObservation
import fr.rc4st.assistant.observation.Vue
import fr.rc4st.assistant.ui.ReglagesObservation
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "fr-rFR-w390dp-h844dp-xhdpi", application = android.app.Application::class)
class CapturesTest {
    @get:Rule
    val regle = createComposeRule()

    private val rien = object : Gestes {}

    private val plein = EtatUi(
        maintenant = CerveauDemo.maintenant,
        zone = CerveauDemo.zone,
        flux = CerveauDemo.flux,
        rappels = CerveauDemo.rappels,
        pret = true,
        dicteePossible = true,
    )

    private fun capturer(nom: String, police: Float = 1f, vue: @Composable () -> Unit) {
        regle.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, police)) {
                Theme { vue() }
            }
        }
        regle.waitForIdle()
        regle.onRoot().captureRoboImage("build/captures/$nom.png")
    }

    private fun ecran(nom: String, etat: EtatUi, police: Float = 1f) =
        capturer(nom, police) { Racine(etat, rien, anime = false) }

    @Test
    fun accueilPlein() = ecran("accueil-plein", plein)

    @Test
    fun accueilPleinGrand() = ecran("accueil-plein-police13", plein, 1.3f)

    @Test
    fun accueilVide() = ecran("accueil-vide", plein.copy(flux = Flux(), rappels = CerveauDemo.soirVide))

    private val phrase = "Trois choses réglées aujourd'hui. Le reste peut attendre lundi."

    @Test
    fun accueilPanneauFerme() = ecran("accueil-panneau", panneau())

    @Test
    fun accueilPanneauFermeGrand() = ecran("accueil-panneau-police13", panneau(), 1.3f)

    @Test
    fun accueilPanneauOuvert() = ecran("accueil-panneau-ouvert", panneau().copy(tiroirOuvert = true))

    @Test
    fun accueilPanneauOuvertGrand() = ecran("accueil-panneau-ouvert-police13", panneau().copy(tiroirOuvert = true), 1.3f)

    private fun avecPanneau(nom: String, etat: EtatUi, police: Float = 1f, geste: () -> Unit) {
        regle.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, police)) {
                Theme { Racine(etat, rien, anime = false) }
            }
        }
        regle.waitForIdle()
        geste()
        regle.waitForIdle()
        regle.onRoot().captureRoboImage("build/captures/$nom.png")
    }

    private fun charge(n: Int) = panneau().let { e ->
        e.copy(
            tiroirOuvert = true,
            tiroir = e.tiroir.copy(lignes = (1..n).map { ligne("t$it", "Chose numéro $it", "", Moment.AUJOURDHUI, Espace.PERSO) }),
        )
    }

    @Test
    fun panneauMiCourse() = avecPanneau("panneau-mi-course", panneau()) {
        regle.onRoot().performTouchInput {
            down(Offset(390f, 1500f))
            moveBy(Offset(0f, -200f))
            moveBy(Offset(0f, -250f))
        }
    }

    @Test
    fun panneauPeu() = panneau().let { e ->
        avecPanneau(
            "panneau-peu",
            e.copy(tiroirOuvert = true, tiroir = VueTiroir(lignes = e.tiroir.lignes.subList(1, 3))),
        ) {}
    }

    @Test
    fun panneauBeaucoup() = avecPanneau("panneau-beaucoup", charge(20)) {}

    @Test
    fun panneauLigneOuverte() = avecPanneau("panneau-ligne-ouverte", panneau().copy(tiroirOuvert = true)) {
        regle.onNodeWithText("Rappeler ma sœur").performClick()
    }

    @Test
    fun panneauLigneOuverteGrand() = avecPanneau("panneau-ligne-ouverte-police13", panneau().copy(tiroirOuvert = true), 1.3f) {
        regle.onNodeWithText("Rappeler ma sœur").performClick()
    }

    @Test
    fun panneauModifier() = avecPanneau("panneau-modifier-police13", panneau().copy(tiroirOuvert = true), 1.3f) {
        regle.onNodeWithText("Rappeler ma sœur").performClick()
        regle.onNodeWithText("Modifier").performClick()
        regle.onNodeWithText("Enregistrer").performScrollTo()
    }

    @Test
    fun panneauGlisseeLigne() = avecPanneau("panneau-glissee", panneau().copy(tiroirOuvert = true)) {
        regle.onNodeWithText("Envoyer le devis").performTouchInput {
            down(centerLeft)
            moveBy(Offset(-40f, 0f))
            moveBy(Offset(-200f, 0f))
        }
    }

    @Test
    fun panneauColisEtReglees() = avecPanneau("panneau-colis-reglees", panneau().copy(tiroirOuvert = true)) {
        regle.onNodeWithText("Colis Chronopost").performScrollTo().performClick()
        regle.onNodeWithText("3 réglées aujourd'hui").performScrollTo().performClick()
        regle.onNodeWithText("Régler l'organisation").performScrollTo()
    }

    @Test
    fun organisation() = ecran("organisation", plein.copy(ecran = Ecran.Organisation))

    @Test
    fun accueilEcoute() = ecran("accueil-ecoute", plein.copy(ecoute = VueEcoute("Rappeler Camille", 4)))

    @Test
    fun accueilParle() = ecran("accueil-parle", plein.copy(voix = VueVoix(phrase, ecrit = false)))

    @Test
    fun accueilParleMuet() = ecran("accueil-parle-muet", plein.copy(voix = VueVoix(phrase, ecrit = true, vus = 10)))

    @Test
    fun accueilNoteeDite() = ecran(
        "accueil-notee-dite",
        plein.copy(panneau = Panneau.Notee("x", "Rappeler Camille", CerveauDemo.maintenant + 30_000_000L, tue = true)),
    )

    @Test
    fun accueilPrevient() = ecran("accueil-previent", plein.copy(previent = true))

    @Test
    fun accueilDort() = ecran("accueil-dort", plein.copy(dort = true))

    @Test
    fun accueilIcone() = ecran(
        "accueil-icone",
        plein.copy(reaction = Reaction(1, Humeur.NOTE, bibliotheque().dessin("Golf"))),
    )

    private fun bibliotheque() = Bibliotheque(java.io.File("src/main/assets/icones.bin").readBytes())

    @Test
    fun accueilReponseAvecIcone() = ecran(
        "accueil-reponse-icone",
        plein.copy(
            voix = VueVoix("Ta partie de golf est à 11 h 30.", ecrit = false),
            reaction = Reaction(1, Humeur.PARLE, bibliotheque().dessin("Golf")),
        ),
    )

    private val connecteurs = listOf(
        LigneConnecteur("meteo", "Météo", "Le nom d'un lieu et un jour, vers open-meteo.com.", true, Derniere(CerveauDemo.maintenant, true, "")),
        LigneConnecteur("chercher", "Recherche sur internet", "La question seule, vers Claude.", true),
        LigneConnecteur("appli_1", "Marées", "Ce que son widget affiche.", false, widget = true),
    )

    @Test
    fun reglagesConnecteurs() = ecran("connecteurs", plein.copy(ecran = Ecran.Connecteurs, connecteurs = connecteurs))

    @Test
    fun ajoutDUneAppli() = ecran(
        "connecteurs-ajout",
        plein.copy(ecran = Ecran.Connecteurs, ajout = AjoutAppli(1, "Marées", "Pont-Vert\nPleine mer 14 h 12")),
    )

    @Test
    fun carnet() = ecran(
        "carnet",
        plein.copy(
            ecran = Ecran.Carnet,
            notes = listOf(
                Note("1", "Camille est ma sœur, elle habite Ville-Neuve.", CerveauDemo.maintenant),
                Note("2", "Je joue au golf le mardi à Pont-Vert.", CerveauDemo.maintenant, DE_NESTOR),
            ),
        ),
    )

    @Test
    fun nouveautes() = ecran("nouveautes", plein.copy(ecran = Ecran.Nouveautes))

    @Test
    fun relectureDeLImport() = ecran(
        "import-relecture",
        plein.copy(
            ecran = Ecran.Import,
            import = VueImport(
                propositions = listOf(
                    Proposee("personnes", "Noé, mon voisin, garde le chat quand je pars."),
                    Proposee("projets", "Repeindre le portail.", "2027-03-02", gardee = false),
                ),
            ),
        ),
    )

    @Test
    fun flux() = ecran("flux", plein.copy(ecran = Ecran.LesFlux))

    @Test
    fun fluxGrand() = ecran("flux-police13", plein.copy(ecran = Ecran.LesFlux), 1.3f)

    @Test
    fun fluxPlusTard() = capturer("flux-plus-tard") {
        FluxEcran(plein.copy(flux = Flux(avance = CerveauDemo.flux.avance, plusTard = CerveauDemo.flux.plusTard)), rien, true)
    }

    @Test
    fun pourquoi() = ecran(
        "pourquoi",
        plein.copy(ecran = Ecran.Explication("rythme:x", true, CerveauDemo.pourquoi, Ecran.LesFlux)),
    )

    @Test
    fun saisie() = ecran("saisie", plein.copy(panneau = Panneau.Saisie("Appeler le garage demain à 14h30")))

    @Test
    fun carteApresSaisie() = ecran(
        "carte-notee",
        plein.copy(
            panneau = Panneau.Notee(
                "x", "Appeler le garage", CerveauDemo.maintenant + 81_000_000L, setOf(Supposition.HEURE_SUPPOSEE), true,
            ),
        ),
    )

    @Test
    fun uneChose() = ecran("une-chose", plein.copy(ecran = Ecran.LesFlux, panneau = Panneau.UneChose(CerveauDemo.colis)))

    @Test
    fun report() = ecran(
        "report",
        plein.copy(ecran = Ecran.LesFlux, panneau = Panneau.UneChose(CerveauDemo.colis, report = true)),
    )

    @Test
    fun reglages() = ecran(
        "reglages",
        plein.copy(
            ecran = Ecran.Reglages, version = "0.2", sensCoupes = listOf(SensCoupe("rythme", "Ton rythme")),
            groupesOuverts = setOf("securite", "sens", "voix"),
        ),
    )

    @Test
    fun annulation() = ecran("annulation", plein.copy(ecran = Ecran.LesFlux, bandeau = Bandeau("Fait", "d3")))

    private val avecCle = ReglageCerveau(cle = "x4Qe", depense = 37_000, mediane = 900, pire = 2_300, mesures = 20)

    @Test
    fun questionHeure() = ecran(
        "question-heure",
        plein.copy(
            panneau = Panneau.Notee(
                "x", "Golf avec Camille", CerveauDemo.maintenant + 81_000_000L, setOf(Supposition.HEURE_SUPPOSEE),
                remarque = "À quelle heure ?", question = true,
            ),
        ),
    )

    @Test
    fun compris() = ecran(
        "compris",
        plein.copy(
            panneau = Panneau.Compris(
                "C'est noté. Acheter du pain. Rappeler Marc, jeudi 21 à 9 h. Heure supposée.",
                listOf(Defaire.Oublier("x")),
            ),
        ),
    )

    @Test
    fun oubli() = ecran(
        "oubli",
        plein.copy(panneau = Panneau.Oubli("x", "Acheter des piles", "Tu veux que j'oublie « Acheter des piles » ?")),
    )

    @Test
    fun cerveauSansCle() = ecran("cerveau-cle", plein.copy(ecran = Ecran.Cerveau))

    @Test
    fun cerveauRegle() = ecran("cerveau", plein.copy(ecran = Ecran.Cerveau, cerveau = avecCle, essaiCle = "La clé marche."))

    @Test
    fun cePart() = ecran(
        "ce-part",
        plein.copy(
            ecran = Ecran.CePart,
            envoi = """{"model":"claude-haiku-5-5","max_tokens":1000,"messages":[{"role":"user","content":"CONTEXTE : {...}\n\nPHRASE :\nqu'est-ce que j'ai demain ?"}]}""",
        ),
    )

    @Test
    fun reglagesCerveauEtSecurite() = ecran(
        "reglages-securite",
        plein.copy(ecran = Ecran.Reglages, version = "0.7", cerveau = avecCle, groupesOuverts = setOf("securite", "cerveau")),
    )

    @Test
    fun erreur() = ecran("erreur", plein.copy(erreur = "Le journal est abîmé ou ne correspond pas à la clé."))

    private val reglee = InfoSauvegarde(configuree = true, derniere = CerveauDemo.maintenant - 3_600_000L)
    private val apercu = Apercu(CerveauDemo.maintenant - 86_400_000L, 7, 31, donneesPresentes = true, abimees = false)
    private val reglages = plein.copy(ecran = Ecran.Reglages, version = "0.2", groupesOuverts = setOf("sauvegarde"))

    @Test
    fun accueilInvitation() = ecran("accueil-invitation", plein.copy(sauvegarde = InfoSauvegarde(invitation = true)))

    @Test
    fun accueilInvitationGrand() =
        ecran("accueil-invitation-police13", plein.copy(sauvegarde = InfoSauvegarde(invitation = true)), 1.3f)

    @Test
    fun accueilAlerte() = ecran("accueil-alerte", plein.copy(sauvegarde = reglee.copy(alerte = true)))

    @Test
    fun accueilVierge() = ecran(
        "accueil-vierge",
        plein.copy(flux = Flux(), rappels = emptyList(), sauvegarde = InfoSauvegarde(vierge = true)),
    )

    @Test
    fun reglagesSauvegarde() = ecran("reglages-sauvegarde", reglages.copy(sauvegarde = reglee))

    @Test
    fun reglagesProbleme() = ecran(
        "reglages-probleme-police13",
        reglages.copy(sauvegarde = reglee.copy(resultat = Resultat.DISPARUE, retourPossible = true)),
        1.3f,
    )

    @Test
    fun phraseNouvelle() = ecran("phrase-nouvelle", plein.copy(ecran = Ecran.Phrase(But.CONFIGURER, Ecran.Reglages)))

    @Test
    fun phraseNouvelleGrand() =
        ecran("phrase-nouvelle-police13", plein.copy(ecran = Ecran.Phrase(But.CONFIGURER, Ecran.Reglages)), 1.3f)

    @Test
    fun phraseFausse() = ecran(
        "phrase-fausse",
        plein.copy(ecran = Ecran.Phrase(But.OUVRIR, Ecran.Accueil, "Phrase incorrecte.")),
    )

    @Test
    fun resume() = ecran("resume", plein.copy(ecran = Ecran.Resume(apercu, Ecran.Reglages)))

    @Test
    fun resumeGrand() = ecran("resume-police13", plein.copy(ecran = Ecran.Resume(apercu, Ecran.Reglages)), 1.3f)

    @Test
    fun refus() = ecran(
        "refus",
        plein.copy(ecran = Ecran.Refus("Ce fichier est incomplet : il a été coupé.", Ecran.Reglages)),
    )

    private val perso = AgendaDuTelephone("1", "Perso", "camille@exemple.test", true)
    private val agendas = listOf(
        perso,
        AgendaDuTelephone("2", "Famille", "camille@exemple.test", true),
        AgendaDuTelephone("3", "Jours fériés en France", "camille@exemple.test", false),
    )

    private fun rdv(titre: String, heure: Long, journee: Boolean = false) =
        RendezVous(titre, titre, heure, heure + 3_600_000L, journee)

    private val rendezVous = listOf(
        rdv("Anniversaire de Camille", CerveauDemo.maintenant - 37_800_000L, journee = true),
        rdv("Réunion d'équipe", CerveauDemo.maintenant + 1_800_000L),
        rdv("Cours de piano", CerveauDemo.maintenant + 27_000_000L),
    )
    private val branche = EtatAgenda(actif = true, autorise = true, cible = perso, lus = setOf("1", "2"))
    private val avecAgenda = plein.copy(agenda = branche, rdv = rendezVous)

    @Test
    fun accueilRendezVous() = ecran("accueil-rdv", avecAgenda)

    @Test
    fun accueilRendezVousGrand() = ecran("accueil-rdv-police13", avecAgenda, 1.3f)

    @Test
    fun accueilRendezVousSeuls() = ecran(
        "accueil-rdv-seuls",
        avecAgenda.copy(flux = Flux(), rappels = emptyList(), rdv = rendezVous.take(1)),
    )

    @Test
    fun fluxRendezVous() = ecran("flux-rdv", avecAgenda.copy(ecran = Ecran.LesFlux, flux = Flux(avance = CerveauDemo.flux.avance)))

    @Test
    fun fluxRendezVousGrand() = ecran(
        "flux-rdv-police13", avecAgenda.copy(ecran = Ecran.LesFlux, flux = Flux(avance = CerveauDemo.flux.avance)), 1.3f,
    )

    private fun agenda(nom: String, etat: EtatUi, police: Float = 1f) =
        ecran(nom, etat.copy(ecran = Ecran.Reglages, version = "0.3", groupesOuverts = setOf("agenda")), police)

    @Test
    fun agendaDebranche() = agenda("agenda-debranche", plein)

    @Test
    fun agendaRefuse() = agenda("agenda-refuse", plein.copy(agendaRefuse = true))

    @Test
    fun agendaBranche() = agenda("agenda-branche", plein.copy(agenda = branche))

    @Test
    fun agendaIntrouvable() = agenda("agenda-introuvable-police13", plein.copy(agenda = branche.copy(cible = null)), 1.3f)

    @Test
    fun agendaDebranchement() =
        agenda("agenda-debranchement-police13", plein.copy(agenda = branche, debranchement = true), 1.3f)

    @Test
    fun agendaChoix() = ecran("agenda-choix", plein.copy(ecran = Ecran.Agendas(agendas, "1", setOf("1", "2", "3"))))

    @Test
    fun agendaChoixGrand() =
        ecran("agenda-choix-police13", plein.copy(ecran = Ecran.Agendas(agendas, null, setOf("1"))), 1.3f)

    @Test
    fun horlogeDemande() = ecran(
        "horloge-demande",
        plein.copy(
            panneau = Panneau.Horloge("Demandé à l'Horloge", "Réveil à 6 h 45 demain.", false, true, "x"),
        ),
    )

    @Test
    fun horlogeDifferee() = ecran(
        "horloge-differee-police13",
        plein.copy(
            panneau = Panneau.Horloge(
                "Pas encore demandé",
                "L'Horloge ne prend pas de date. Je te rappelle dimanche 17 à 20 h de poser ton réveil de 7 h.",
                false, false, "x",
            ),
        ),
        1.3f,
    )

    @Test
    fun horlogeAbsente() = ecran(
        "horloge-absente",
        plein.copy(
            panneau = Panneau.Horloge("Rien de demandé", "Aucune application d'horloge sur ce téléphone.", true, false, "x"),
        ),
    )

    private val appareils = listOf(
        Appareil("light.salon", "Lampe du salon", "on", intensite = 60, reglable = true),
        Appareil("light.chevet_1", "Chevet", "off"),
        Appareil("light.chevet_2", "Chevet", "unavailable"),
        Appareil("light.plafond", "Plafonniers", "off", membres = listOf("light.a", "light.b", "light.c")),
        Appareil("switch.bouilloire", "Bouilloire", "off"),
        Appareil("scene.lecture", "Lecture", "unknown"),
        Appareil("scene.soiree", "Soirée film", "unknown"),
        Appareil(
            "climate.salon", "Thermostat salon", "heat", temperature = 18.5, consigne = 20.0,
            modes = listOf("auto", "heat"), prereglages = listOf("schedule", "away"), prereglage = "away",
        ),
    )
    private val pieces = mapOf("light.chevet_1" to "Chambre", "light.chevet_2" to "Chambre d'amis", "light.salon" to "Salon")
    private val permis = appareils.map { Candidat(it.id, it.nom, pieces[it.id].orEmpty()) }
    private val reglageMaison = ReglageMaison(
        true, "https://maison.exemple.test:8123", "https://ailleurs.exemple.test", permis,
    )
    private val vue = VueMaison(appareils = appareils, pieces = pieces)
    private val avecMaison = plein.copy(maison = reglageMaison, vueMaison = vue)

    @Test
    fun maisonAccueil() = ecran("maison-accueil-police13", avecMaison, 1.3f)

    @Test
    fun maisonSaisie() = ecran("maison-saisie", avecMaison.copy(panneau = Panneau.Saisie("allume la lampe du salon")))

    @Test
    fun maisonPanneau() = ecran("maison-panneau", avecMaison.copy(ecran = Ecran.Maison))

    @Test
    fun maisonPanneauGrand() = ecran("maison-panneau-police13", avecMaison.copy(ecran = Ecran.Maison), 1.3f)

    @Test
    fun maisonLumieres() = capturer("maison-lumieres") {
        Racine(
            avecMaison.copy(
                ecran = Ecran.Maison,
                vueMaison = vue.copy(appareils = appareils.filter { !it.id.startsWith("climate.") }),
            ),
            rien, anime = false,
        )
    }

    @Test
    fun maisonChargement() =
        ecran("maison-chargement", avecMaison.copy(ecran = Ecran.Maison, vueMaison = VueMaison(chargement = true)))

    @Test
    fun maisonPanne() = ecran(
        "maison-panne-police13",
        avecMaison.copy(ecran = Ecran.Maison, vueMaison = VueMaison(erreur = Souci.CERTIFICAT_EXPIRE.message)),
        1.3f,
    )

    @Test
    fun maisonConnexion() = ecran(
        "maison-connexion",
        plein.copy(ecran = Ecran.ReglagesMaison(formulaire = true), refusMaison = "À la maison : La maison refuse le jeton."),
    )

    @Test
    fun maisonConnexionGrand() = ecran(
        "maison-connexion-police13", plein.copy(ecran = Ecran.ReglagesMaison(formulaire = true), connexion = true), 1.3f,
    )

    private val coches = avecMaison.copy(
        ecran = Ecran.ReglagesMaison(), maison = reglageMaison.copy(permis = permis.take(2)),
    )

    @Test
    fun maisonReglages() = ecran("maison-reglages", coches)

    @Test
    fun maisonReglagesOuverts() = capturer("maison-reglages-ouverts-police13", 1.3f) {
        ReglagesMaison(coches, Ecran.ReglagesMaison(), rien, ouvertes = setOf(Sorte.LUMIERE))
    }

    @Test
    fun maisonCarte() = ecran("maison-carte", avecMaison.copy(ecran = Ecran.Reglages, version = "0.4", groupesOuverts = setOf("maison")))

    @Test
    fun maisonDemande() = ecran(
        "maison-demande",
        avecMaison.copy(
            panneau = Panneau.Demande(
                "allume le chevet", "Lequel ?",
                listOf("Chevet (Chambre)", "Chevet (Chambre d'amis)", "Toutes").map { Choix(it, GesteMaison.Partir) },
            ),
        ),
    )

    @Test
    fun maisonEchec() = ecran(
        "maison-echec-police13",
        avecMaison.copy(
            panneau = Panneau.Maison(CompteRendu(Issue.INCERTAINE, "Pas confirmé : Lampe du salon.", "x")),
        ),
        1.3f,
    )

    @Test
    fun maisonReussite() = ecran(
        "maison-reussite-police13",
        avecMaison.copy(
            bandeau = Bandeau("Consigne à 21 °C : Thermostat salon. Jusqu'à 12 h.", pourquoi = "x", defaire = "x"),
        ),
        1.3f,
    )

    @Test
    fun agendaLectureSeule() = agenda(
        "agenda-lecture-seule", plein.copy(agenda = branche.copy(cible = null, lectureSeule = true)),
    )

    @Test
    fun agendaChoixNullePart() = ecran(
        "agenda-choix-nulle-part-police13", plein.copy(ecran = Ecran.Agendas(agendas, "", setOf("1"))), 1.3f,
    )

    @Test
    fun pourquoiAgenda() = ecran(
        "pourquoi-agenda",
        plein.copy(
            ecran = Ecran.Explication(
                "d2", false,
                Pourquoi(
                    "« Visite » est là parce que tu l'as notée.",
                    listOf(
                        Preuve("Notée, prévue le 15 janvier à 14 h"),
                        Preuve("Ajoutée à ton agenda (réglage « Mon agenda »)"),
                    ),
                    2,
                ),
                Ecran.LesFlux,
            ),
        ),
    )

    private val colis = ColisVu(
        "colis:x", "mondial_relay", null, "482913", LocalDate.of(2027, 1, 18), "Tabac des Lilas", 0,
    )
    private val messages = Vue(
        colis = listOf(colis, ColisVu("colis:y", "chronopost", "vinted", "7K2Q", null, null, 0)),
        attentes = listOf(
            Attente(
                "zoe exemple", "Zoé Exemple", "com.whatsapp", "WhatsApp", CerveauDemo.maintenant - 3_600_000,
                "Tu viens samedi ? On fait des crêpes chez nous vers midi, dis-moi si tu peux apporter du cidre.",
            ),
            Attente("+33639980001", "06 39 98 00 01", "sms", "sms", CerveauDemo.maintenant - 90_000_000, null),
        ),
        personnes = listOf(
            Personne("zoe exemple", "Zoé Exemple", "WhatsApp", true),
            Personne("max essai", "Max Essai", "sms", false),
        ),
    )
    private val reglageSources = ReglageObservation(
        notifications = true, accesNotifications = true,
        applis = listOf(
            AppliVue("com.whatsapp", "WhatsApp", true, true),
            AppliVue("sms", "Messages", false, true),
            AppliVue("x", "Météo", false, false),
        ),
        sms = true, accesSms = false, restreintPossible = true,
    )
    private val avecMessages = plein.copy(vue = messages, observation = reglageSources)

    @Test
    fun fluxColis() = ecran("flux-colis", avecMessages.copy(ecran = Ecran.LesFlux, flux = Flux()))

    @Test
    fun fluxSansReponse() = capturer("flux-sans-reponse") {
        FluxEcran(avecMessages.copy(flux = Flux()), rien, messagesOuverts = true)
    }

    @Test
    fun fluxSansReponseGrand() = capturer("flux-sans-reponse-police13", 1.3f) {
        FluxEcran(avecMessages.copy(flux = Flux()), rien, messagesOuverts = true)
    }

    @Test
    fun panneauColis() = ecran(
        "panneau-colis", avecMessages.copy(ecran = Ecran.LesFlux, panneau = Panneau.Colis(colis)),
    )

    @Test
    fun panneauColisGrand() = ecran(
        "panneau-colis-police13", avecMessages.copy(ecran = Ecran.LesFlux, panneau = Panneau.Colis(colis)), 1.3f,
    )

    @Test
    fun noterUnMessage() = ecran(
        "noter-message",
        avecMessages.copy(ecran = Ecran.LesFlux, panneau = Panneau.Saisie("Répondre à Zoé Exemple : éteins tout", true)),
    )

    @Test
    fun sources() = ecran("sources", avecMessages.copy(ecran = Ecran.Observation))

    @Test
    fun sourcesOuvertes() = capturer("sources-ouvertes-police13", 1.3f) {
        ReglagesObservation(avecMessages, rien, ouvertes = true)
    }

    private fun voix(nom: String, vue: VueEstelle, police: Float = 1f) = capturer(nom, police) {
        Box(Modifier.fillMaxSize()) {
            Fond()
            Column(Modifier.padding(24.dp)) { VoixEstelleReglages(vue, rien) }
        }
    }

    @Test
    fun voixAbsente() = voix("voix-absente", VueEstelle())

    @Test
    fun voixEnRoute() = voix(
        "voix-en-route", VueEstelle(Transfert(recu = 96_000_000, enCours = true)),
    )

    @Test
    fun voixInterrompue() = voix(
        "voix-interrompue-police13",
        VueEstelle(Transfert(recu = 96_000_000, message = "Téléchargement interrompu. Ce qui est reçu est gardé.")),
        1.3f,
    )

    @Test
    fun voixPrete() = voix(
        "voix-prete", VueEstelle(Transfert(installee = true, recu = 226_846_855), choisie = true, premierSon = 240),
    )

    @Test
    fun voixSuppression() = voix(
        "voix-suppression", VueEstelle(Transfert(installee = true, recu = 226_846_855), suppression = true),
    )

    @Test
    fun accueilSourceMuette() = ecran(
        "accueil-source-police13", avecMessages.copy(flux = Flux(), alerteSource = "Je n'ai plus accès aux SMS."), 1.3f,
    )

    @Test
    @Config(qualifiers = "fr-rFR-w390dp-h2200dp-xhdpi")
    fun sourcesEntieres() = capturer("sources-entieres-police13", 1.3f) {
        ReglagesObservation(avecMessages.copy(oubliMessages = true), rien, ouvertes = true)
    }
}
