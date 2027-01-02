package fr.rc4st.assistant

import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Filtre
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.Reglages
import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import fr.rc4st.assistant.consultation.WidgetPropose
import fr.rc4st.assistant.ui.Proposee
import fr.rc4st.assistant.ui.VueImport
import android.database.ContentObserver
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.rc4st.assistant.agenda.PERMISSIONS_AGENDA
import fr.rc4st.assistant.ecoute.reconnaissanceDisponible
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.observation.Attente
import fr.rc4st.assistant.observation.ColisVu
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.ui.ChoixDate
import fr.rc4st.assistant.agenda.OUTLOOK
import fr.rc4st.assistant.agenda.cheminsRendezVous
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Gestes
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.Racine
import fr.rc4st.assistant.ui.Theme
import fr.rc4st.assistant.ui.instantDe
import fr.rc4st.assistant.ui.origine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Vrai : pas de capture d'écran. Les saisies secrètes le sont toujours ; Connecteurs et Carnet jamais. */
fun protege(ecran: Ecran, verrou: Boolean, captures: Boolean, saisieCle: Boolean = true): Boolean {
    val secret = ecran is Ecran.Phrase || ecran is Ecran.ReglagesMaison && ecran.formulaire ||
        ecran == Ecran.Cerveau && saisieCle
    return secret || verrou && !captures && ecran != Ecran.Connecteurs && ecran != Ecran.Carnet
}

/** Le retour depuis l'import : avec des notes relues, il demande quoi en faire. */
fun retourImport(etat: EtatUi): EtatUi {
    val i = etat.import
    return when {
        i.quitter -> etat.copy(import = i.copy(quitter = false))
        i.propositions.isNotEmpty() && !i.reprise && !i.travaille -> etat.copy(import = i.copy(quitter = true))
        else -> etat.copy(ecran = Ecran.Carnet)
    }
}

/** Au-delà de ce temps hors de l'écran, on reverrouille. */
private const val GRACE = 30_000L
private const val REGLAGE_WIDGET = 4108

class MainActivity : ComponentActivity(), Gestes {
    private val modele: VueModele by viewModels()
    private val appli get() = application as Appli
    private val preferences by lazy { getSharedPreferences("reglages", Context.MODE_PRIVATE) }
    private var demandeEnCours = false

    private val verrouActif get() = preferences.getBoolean("verrou", true)
    private val captures get() = preferences.getBoolean("captures", true)
    private val verrouPossible get() = getSystemService(KeyguardManager::class.java).isDeviceSecure

    private val dictee = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val texte = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (texte != null) modele.changer { it.copy(panneau = Panneau.Saisie(texte)) }
    }

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        etatDuTelephone()
        // Les notifications peuvent maintenant sortir.
        modele.rafraichir()
    }

    private val permissionAgenda = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (appli.agenda.autorise) {
            observerAgenda()
            modele.choisirAgendas()
        } else {
            modele.agendaRefuse()
        }
    }

    private val permissionsSources = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        modele.rafraichir()
    }

    private var observateur: ContentObserver? = null

    /** Tant que l'écran est visible : un changement dans l'agenda se voit tout de suite. */
    private fun observerAgenda() {
        if (observateur != null || !appli.agenda.autorise) return
        observateur = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!modele.etat.verrouille && appli.agenda.actif) modele.agendaChange()
            }
        }.also {
            // Un téléphone sans fournisseur d'agenda ne doit pas faire tomber l'application.
            runCatching { contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, it) }
        }
    }

    private val destination = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { adresse -> if (adresse != null) modele.destinationChoisie(adresse) }

    private val fichier = registerForActivityResult(ActivityResultContracts.OpenDocument()) { adresse ->
        if (adresse != null) modele.fichierChoisi(adresse)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        onBackPressedDispatcher.addCallback(this, retourArriere)
        // Les boutons de volume règlent la voix d'Alma.
        volumeControlStream = AudioManager.STREAM_MUSIC
        // Le sommeil et les choses qui arrivent : seulement au premier plan.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { modele.veiller() } }
        setContent {
            Theme {
                val etat = modele.etat
                retourArriere.isEnabled =
                    !etat.verrouille && (etat.ecoute != null || etat.panneau != null || etat.tiroirOuvert || etat.ecran != Ecran.Accueil)
                // L'heure avance même sans geste.
                LaunchedEffect(etat.verrouille) {
                    while (!etat.verrouille) {
                        delay(60_000)
                        modele.rafraichir()
                    }
                }
                SideEffect { securiser() }
                LaunchedEffect(etat.choisirDestination) {
                    if (etat.choisirDestination) {
                        modele.destinationDemandee()
                        choisirDestination()
                    }
                }
                Racine(
                    etat, this, niveau = { modele.niveauVoix },
                    parole = { modele.niveauParole },
                )
            }
        }
    }

    private val retourArriere = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = retour()
    }

    override fun onStart() {
        super.onStart()
        appli.visible = true
        modele.visible(true)
        if (appli.quitteA != 0L && SystemClock.elapsedRealtime() - appli.quitteA > GRACE) appli.ouvert = false
        etatDuTelephone()
        observerAgenda()
        if (modele.etat.verrouille) deverrouiller()
    }

    override fun onResume() {
        super.onResume()
        etatDuTelephone()
        if (!modele.etat.verrouille) {
            modele.rafraichir()
            replanifier()
            modele.synchroniser()
            if (modele.etat.ecran == Ecran.Maison) modele.lireMaison()
        }
    }

    override fun onStop() {
        super.onStop()
        // Jamais d'écoute sans l'écran.
        modele.arreterEcoute(garder = true)
        modele.visible(false)
        appli.visible = false
        observateur?.let(contentResolver::unregisterContentObserver)
        observateur = null
        if (!isChangingConfigurations) appli.quitteA = SystemClock.elapsedRealtime()
    }

    private fun replanifier() {
        lifecycleScope.launch {
            // Une panne de lecture est déjà montrée par l'écran.
            runCatching { appli.rappels.replanifier() }
        }
    }

    private fun etatDuTelephone() {
        val actif = verrouActif && verrouPossible
        securiser()
        val notifications = getSystemService(NotificationManager::class.java)
        modele.changer {
            it.copy(
                verrouille = actif && !appli.ouvert,
                verrouActif = verrouActif,
                verrouPossible = verrouPossible,
                captures = captures,
                dicteePossible = intentionDictee().resolveActivity(packageManager) != null,
                // Rien à signaler tant que la permission n'a pas été demandée.
                notificationsCoupees = preferences.getBoolean("notificationsDemandees", false) &&
                    !notifications.areNotificationsEnabled(),
            )
        }
    }

    /**
     * Les captures sont permises d'origine ; on peut les couper quand le verrou est actif. Les écrans où l'on saisit
     * une clé, un jeton ou une phrase secrète restent toujours protégés.
     */
    private fun securiser() {
        val ecran = modele.etat.ecran
        if (protege(ecran, verrouActif && verrouPossible, captures, modele.etat.cerveau.cle == null)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun authentifier(titre: String, reussite: () -> Unit) {
        if (demandeEnCours) return
        demandeEnCours = true
        BiometricPrompt.Builder(this)
            .setTitle(titre)
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        demandeEnCours = false
                        reussite()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        demandeEnCours = false
                    }
                },
            )
    }

    override fun deverrouiller() = authentifier("Déverrouiller") {
        appli.ouvert = true
        appli.quitteA = 0L
        etatDuTelephone()
        modele.rafraichir()
        replanifier()
        modele.synchroniser()
    }

    override fun basculerCaptures() {
        val basculer = {
            preferences.edit().putBoolean("captures", !captures).apply()
            appli.ouvert = true
            etatDuTelephone()
        }
        // Les autoriser demande d'abord de lever le verrou.
        if (captures) basculer() else authentifier("Autoriser les captures d'écran", basculer)
    }

    override fun ouvrirCerveau() = modele.ouvrirCerveau()

    override fun ouvrirCePart() = modele.ouvrirCePart()

    override fun accepterNouveautes() = modele.accepterNouveautes()

    override fun montrerPage() = modele.montrerPage()

    override fun essayerRecherche() = modele.essayerRecherche()

    override fun continuerImport() = modele.continuerImport()

    override fun recommencerImport() = modele.recommencerImport()

    override fun cocherImport(groupe: String?, oui: Boolean) = modele.cocherImport(groupe, oui)

    override fun saisirImport(texte: String) = modele.saisirImport(texte)

    override fun finirImportPlusTard() = modele.finirImportPlusTard()

    override fun abandonnerImport() = modele.abandonnerImport()

    override fun repondreNouveau(personne: String, oui: Boolean) = modele.repondreNouveau(personne, oui)

    override fun lireAgendaNouveau(oui: Boolean) = modele.lireAgendaNouveau(oui)

    override fun ouvrirOutlook() {
        packageManager.getLaunchIntentForPackage(OUTLOOK)?.let { runCatching { startActivity(it) } }
    }

    override fun interrompre() = modele.interrompre()

    override fun confirmerRetenues() = modele.confirmerRetenues(::demanderNotifications)

    override fun ouvrirConnecteurs() = modele.ouvrirConnecteurs()

    override fun basculerConnecteur(nom: String) = modele.basculerConnecteur(nom)

    override fun changerVille(ville: String) = modele.changerVille(ville)

    override fun proposerApplis() = modele.proposerApplis()

    /** Le widget en cours d'ajout : son numéro, son nom. */
    private var widgetDemande: Pair<Int, String>? = null

    private val liaison = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (id, titre) = widgetDemande ?: return@registerForActivityResult
        if (r.resultCode == Activity.RESULT_OK) reglerWidget(id, titre) else modele.refuserWidget(id, null)
    }

    override fun choisirWidget(propose: WidgetPropose) {
        val widgets = appli.consultations.widgets
        val id = widgets.reserver()
        val titre = propose.appli
        widgetDemande = id to titre
        if (widgets.lier(id, propose.fournisseur)) reglerWidget(id, titre)
        else liaison.launch(widgets.demande(id, propose.fournisseur))
    }

    private fun reglerWidget(id: Int, titre: String) {
        val widgets = appli.consultations.widgets
        if (!widgets.aRegler(id)) return modele.lireWidget(id, titre)
        try {
            widgets.regler(this, id, REGLAGE_WIDGET)
        } catch (e: Exception) {
            modele.refuserWidget(id, "Ce widget demande un réglage que je ne peux pas ouvrir.")
        }
    }

    // L'écran de réglage d'un widget ne passe que par cet ancien chemin.
    @Deprecated("Imposé par AppWidgetHost")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REGLAGE_WIDGET) return
        val (id, titre) = widgetDemande ?: return
        if (resultCode == Activity.RESULT_OK) modele.lireWidget(id, titre) else modele.refuserWidget(id, null)
    }

    override fun ajouterAppli(phrase: String) = modele.ajouterAppli(phrase)

    override fun annulerAjout() = modele.annulerAjout()

    override fun retirerAppli(nom: String) = modele.retirerAppli(nom)

    override fun ouvrirCarnet() = modele.ouvrirCarnet()

    override fun corrigerNote(id: String, texte: String) = modele.corrigerNote(id, texte)

    override fun effacerNote(id: String) = modele.effacerNote(id)

    override fun demanderOubliCarnet(ouvert: Boolean) = modele.demanderOubliCarnet(ouvert)

    override fun effacerCarnet() = modele.effacerCarnet()

    override fun ouvrirImport() = modele.ouvrirImport()

    override fun lireMemoireNestor(phrase: CharArray) = modele.lireMemoireNestor(phrase)

    private val sauvegardeNestor = registerForActivityResult(ActivityResultContracts.OpenDocument()) { adresse ->
        if (adresse != null) modele.sauvegardeNestor(adresse)
    }

    private val texteChoisi = registerForActivityResult(ActivityResultContracts.OpenDocument()) { adresse ->
        if (adresse != null) modele.fichierTexte(adresse)
    }

    override fun choisirSauvegardeNestor() = sauvegardeNestor.launch(arrayOf("application/json", "application/octet-stream"))

    override fun choisirTexte() = texteChoisi.launch(arrayOf("text/plain"))

    override fun ajouterTexte(texte: String) = modele.ajouterTexte(texte)

    override fun condenser() = modele.condenser()

    override fun retoucher(rang: Int, proposee: Proposee?) = modele.retoucher(rang, proposee)

    override fun garderImport() = modele.garderImport()

    override fun retirerNestor() = modele.retirerNestor()

    override fun enregistrerCle(saisie: String) = modele.enregistrerCle(saisie)

    override fun essayerCle() = modele.essayerCle()

    override fun retirerCle() = modele.retirerCle()

    override fun confirmerOubliCompris() = modele.confirmerOubliCompris()

    override fun defaireCompris() = modele.defaireCompris()

    override fun basculerVerrou() {
        val basculer = {
            preferences.edit().putBoolean("verrou", !verrouActif).apply()
            appli.ouvert = true
            etatDuTelephone()
        }
        // Retirer le verrou demande d'abord de le lever.
        if (verrouActif) authentifier("Retirer le verrou", basculer) else basculer()
    }

    private fun intentionDictee() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    override fun dicter() {
        runCatching { dictee.launch(intentionDictee()) }
    }

    private val permissionMicro = registerForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        if (accordee) ouvrirMicro() else sansMicro()
    }

    private fun ouvrirMicro() = modele.ecouter(::demanderNotifications, ::sansMicro)

    /** Sans micro à nous : la dictée du système, sinon le clavier. */
    private fun sansMicro() {
        if (modele.etat.dicteePossible) dicter() else ecrire()
    }

    override fun parler() {
        when {
            !reconnaissanceDisponible(this) -> sansMicro()
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> ouvrirMicro()
            else -> permissionMicro.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun validerEcoute() = modele.validerEcoute()

    override fun taire() = modele.faireTaire()

    override fun geste() = modele.geste()

    override fun basculerVoix() = modele.basculerVoix()

    override fun telechargerVoix() = modele.telechargerVoix()

    override fun annulerVoix() = modele.annulerVoix()

    override fun basculerWifiSeul() = modele.basculerWifiSeul()

    override fun choisirVoix(estelle: Boolean) = modele.choisirVoix(estelle)

    override fun demanderSuppressionVoix(ouvert: Boolean) = modele.demanderSuppressionVoix(ouvert)

    override fun supprimerVoix() = modele.supprimerVoix()

    override fun essayerVoix() = modele.essayerVoix()

    override fun annulerEcoute() = modele.arreterEcoute(garder = false)

    override fun basculerGroupe(cle: String) = modele.basculerGroupe(cle)

    override fun glisser(chose: Chose, fait: Boolean) = modele.glisser(chose, fait)

    /** Au premier rappel seulement. */
    private fun demanderNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val accordee = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (accordee || preferences.getBoolean("notificationsDemandees", false)) return
        preferences.edit().putBoolean("notificationsDemandees", true).apply()
        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun reglagesNotifications() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )
    }

    private fun choisirInstant(suite: (Long) -> Unit) {
        val zone = modele.etat.zone
        val depart = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone)
        DatePickerDialog(this, { _, annee, mois, jour ->
            TimePickerDialog(this, { _, heure, minute ->
                val choisi = ZonedDateTime.of(LocalDate.of(annee, mois + 1, jour), LocalTime.of(heure, minute), zone)
                suite(choisi.toInstant().toEpochMilli())
            }, 9, 0, true).show()
        }, depart.year, depart.monthValue - 1, depart.dayOfMonth).apply {
            datePicker.minDate = System.currentTimeMillis() - 1_000
        }.show()
    }

    override fun retour() {
        if (modele.etat.ecoute != null) return annulerEcoute()
        val e = modele.etat
        if (e.ecran == Ecran.Connecteurs && (e.ajout != null || e.proposes != null)) return modele.annulerAjout()
        reculer()
    }

    private fun reculer() = modele.changer {
        val ecran = it.ecran
        when {
            it.panneau != null -> it.copy(panneau = null)
            it.tiroirOuvert && ecran == Ecran.Accueil -> it.copy(tiroirOuvert = false)
            ecran is Ecran.Explication -> it.copy(ecran = ecran.depuis)
            ecran is Ecran.ReglagesMaison && ecran.formulaire && it.maison.branchee ->
                it.copy(ecran = Ecran.ReglagesMaison(), refusMaison = null)
            ecran is Ecran.ReglagesMaison -> it.copy(ecran = Ecran.Reglages, oubliMaison = false, refusMaison = null)
            ecran == Ecran.Organisation -> it.copy(ecran = Ecran.Reglages)
            ecran == Ecran.Observation -> it.copy(ecran = Ecran.Reglages, oubliMessages = false)
            ecran == Ecran.Cerveau -> it.copy(ecran = Ecran.Reglages, essaiCle = null)
            ecran == Ecran.CePart -> it.copy(ecran = Ecran.Cerveau)
            ecran == Ecran.Nouveautes -> it.copy(ecran = Ecran.Accueil)
            ecran == Ecran.Connecteurs || ecran == Ecran.Carnet -> it.copy(ecran = Ecran.Reglages)
            ecran == Ecran.Import -> retourImport(it)
            ecran !== ecran.origine() -> it.copy(ecran = ecran.origine())
            ecran == Ecran.Reglages || ecran == Ecran.Maison -> it.copy(ecran = Ecran.LesFlux)
            else -> it.copy(ecran = Ecran.Accueil)
        }
    }

    override fun annulerRecherche() = modele.annulerRecherche()

    override fun activerAppels(oui: Boolean) = modele.activerAppels(oui)

    override fun ouvrirTiroir(oui: Boolean) = modele.changer { it.copy(tiroirOuvert = oui) }

    override fun filtrer(filtre: Filtre) = modele.changer { it.copy(filtre = filtre) }

    override fun organiser(geste: Geste, message: String) = modele.organiser(geste, message)

    override fun supprimerRendezVous(evenement: String) = modele.supprimerRendezVous(evenement)

    override fun nePlusLire(proposition: AVerifier) = modele.nePlusLire(proposition)

    override fun annulerOrganisation() = modele.annulerOrganisation()

    override fun ouvrirOrganisation() = modele.ouvrirOrganisation()

    override fun reglerOrganisation(reglages: Reglages) = modele.reglerOrganisation(reglages)

    override fun cocherCorrespondant(cle: String, oui: Boolean) = modele.cocherCorrespondant(cle, oui)

    override fun ouvrirFlux() = modele.changer { it.copy(ecran = Ecran.LesFlux) }

    override fun ouvrirReglages() {
        modele.changer { it.copy(ecran = Ecran.Reglages) }
        modele.rafraichir()
    }

    override fun ecrire() = modele.changer { it.copy(panneau = Panneau.Saisie(), bandeau = null) }

    override fun fermerPanneau() = modele.changer { it.copy(panneau = null) }

    override fun saisir(texte: String) = modele.changer {
        it.copy(panneau = Panneau.Saisie(texte, (it.panneau as? Panneau.Saisie)?.donnee == true))
    }

    override fun noter() = modele.noter(::demanderNotifications)

    override fun annulerNote() = modele.annulerNote()

    override fun ouvrirDate() = modele.changer {
        val p = it.panneau as? Panneau.Notee ?: return@changer it
        it.copy(panneau = p.copy(dateOuverte = !p.dateOuverte, tue = false))
    }

    override fun corrigerDate(choix: ChoixDate) {
        if (choix == ChoixDate.CHOISIR) {
            choisirInstant { modele.corrigerDate(choix, it); demanderNotifications() }
        } else {
            modele.corrigerDate(choix)
            if (choix != ChoixDate.SANS_DATE) demanderNotifications()
        }
    }

    override fun choisir(chose: Chose) = modele.changer { it.copy(panneau = Panneau.UneChose(chose), bandeau = null) }

    override fun fait() = modele.fait()

    override fun abandonner() = modele.abandonner()

    override fun ouvrirReport() = modele.changer {
        val p = it.panneau as? Panneau.UneChose ?: return@changer it
        it.copy(panneau = p.copy(report = true))
    }

    override fun reporter(choix: ChoixDate, raison: String?) {
        val suite = { instant: Long ->
            modele.reporter(instant, raison)
            demanderNotifications()
        }
        if (choix == ChoixDate.CHOISIR) {
            choisirInstant(suite)
        } else {
            instantDe(choix, System.currentTimeMillis(), modele.etat.zone)?.let(suite)
        }
    }

    override fun demanderOubli(ouvert: Boolean) = modele.changer {
        val p = it.panneau as? Panneau.UneChose ?: return@changer it
        it.copy(panneau = p.copy(confirmerOubli = ouvert))
    }

    override fun oublier() = modele.oublier()

    override fun pourquoiChose() = modele.pourquoiChose()

    override fun pourquoiConstat(cle: String) = modele.pourquoiConstat(cle)

    override fun juger(cle: String, jugement: Jugement) = modele.juger(cle, jugement)

    override fun constatAffiche(cle: String) = modele.constatAffiche(cle)

    override fun repondre(question: String, choix: String) = modele.repondre(question, choix)

    override fun annuler(id: String) = modele.annuler(id)

    override fun reprendreSens(id: String) = modele.reprendreSens(id)

    override fun configurerSauvegarde() = modele.configurerSauvegarde()

    override fun changerPhrase() = modele.changerPhrase()

    override fun choisirDestination() {
        runCatching { destination.launch("assistant.sauvegarde") }
    }

    override fun sauvegarder() = modele.sauvegarder()

    override fun ecarterInvitation() = modele.ecarterInvitation()

    override fun restaurer() {
        runCatching { fichier.launch(arrayOf("*/*")) }
    }

    override fun validerPhrase(phrase: String) = modele.validerPhrase(phrase)

    override fun confirmerRestauration() = modele.confirmerRestauration()

    override fun revenirEnArriere() = modele.revenirEnArriere()

    override fun brancherAgenda() {
        if (appli.agenda.autorise) modele.choisirAgendas() else permissionAgenda.launch(PERMISSIONS_AGENDA)
    }

    override fun choisirCible(id: String) = modele.choisirCible(id)

    override fun basculerLecture(id: String) = modele.basculerLecture(id)

    override fun validerAgendas() = modele.validerAgendas()

    override fun demanderDebranchement(ouvert: Boolean) = modele.demanderDebranchement(ouvert)

    override fun debrancherAgenda(retirer: Boolean) = modele.debrancherAgenda(retirer)

    override fun reglagesApplication() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.fromParts("package", packageName, null)),
        )
    }

    /** L'appli qui sait montrer ce rendez-vous ; sinon la journée ; sinon son détail ici. Jamais rien de muet. */
    override fun ouvrirRendezVous(rdv: RendezVous) {
        lifecycleScope.launch {
            val type = appli.agenda.typeDuCompte(rdv.entree)
            val ouvert = cheminsRendezVous(rdv, type).any { intention ->
                intention.resolveActivity(packageManager) != null && runCatching { startActivity(intention) }.isSuccess
            }
            if (!ouvert) modele.changer { it.copy(panneau = Panneau.Rdv(rdv)) }
        }
    }

    override fun ouvrirHorloge(minuteur: Boolean) {
        val action = if (minuteur) AlarmClock.ACTION_SHOW_TIMERS else AlarmClock.ACTION_SHOW_ALARMS
        runCatching { startActivity(Intent(action)) }
    }

    override fun pourquoiAction(cle: String) = modele.pourquoiAction(cle)

    override fun ouvrirMaison() = modele.ouvrirMaison()

    override fun reglagesMaison(formulaire: Boolean) = modele.reglagesMaison(formulaire)

    override fun connecterMaison(locale: String, dehors: String, jeton: String) =
        modele.connecterMaison(locale, dehors, jeton)

    override fun rechargerMaison() = modele.lireMaison()

    override fun permettre(ids: List<String>, oui: Boolean) = modele.permettre(ids, oui)

    override fun baisserEnPartant(oui: Boolean) = modele.baisserEnPartant(oui)

    override fun demanderOubliMaison(ouvert: Boolean) = modele.demanderOubliMaison(ouvert)

    override fun oublierMaison() = modele.oublierMaison()

    override fun agirMaison(geste: GesteMaison, libelle: String) {
        modele.agirMaison(geste, libelle)
        if (geste is GesteMaison.Regler && geste.minutes != null) demanderNotifications()
    }

    override fun noterQuandMeme(phrase: String) = modele.noterChose(phrase, apres = ::demanderNotifications)

    override fun defaireMaison(evenement: String) = modele.defaireMaison(evenement)

    override fun ouvrirObservation() = modele.ouvrirObservation()

    override fun activerNotifications(oui: Boolean) = modele.activerNotifications(oui)

    override fun cocherAppli(paquet: String, oui: Boolean) = modele.cocherAppli(paquet, oui)

    override fun accesNotifications() {
        runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }

    override fun activerSms(oui: Boolean) {
        modele.activerSms(oui)
        if (oui && !appli.observation.accesSms) demanderSms()
    }

    override fun demanderSms() =
        permissionsSources.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))

    override fun demanderContacts() = permissionsSources.launch(arrayOf(Manifest.permission.READ_CONTACTS))

    override fun conserver(jours: Int) = modele.conserver(jours)

    override fun importante(personne: String, oui: Boolean) = modele.importante(personne, oui)

    override fun oublierPersonne(personne: String) = modele.oublierPersonne(personne)

    override fun demanderOubliMessages(ouvert: Boolean) = modele.changer { it.copy(oubliMessages = ouvert) }

    override fun toutOublierMessages() = modele.toutOublierMessages()

    override fun ouvrirColis(colis: ColisVu) = modele.changer { it.copy(panneau = Panneau.Colis(colis), bandeau = null) }

    override fun copierCode(code: String) {
        val copie = ClipData.newPlainText("Code", code)
        // Android ne l'affiche pas en clair dans son aperçu.
        copie.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(copie)
    }

    override fun colisClos(id: String) = modele.colisClos(id)

    override fun ouvrirMessage(attente: Attente) = appli.observation.ouvrir(this, attente)

    override fun clore(attente: Attente) = modele.clore(attente)

    override fun noterMessage(attente: Attente) = modele.changer {
        val texte = "Répondre à ${attente.nom}" + attente.extrait?.let { e -> " : $e" }.orEmpty()
        it.copy(panneau = Panneau.Saisie(texte, donnee = true), bandeau = null)
    }
}
