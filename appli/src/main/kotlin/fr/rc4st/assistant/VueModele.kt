package fr.rc4st.assistant

import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Annulation as GesteFait
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.RdvLu
import fr.rc4st.assistant.organisation.Reglages
import fr.rc4st.assistant.organisation.SansOrganiseur
import fr.rc4st.assistant.organisation.Signal
import fr.rc4st.assistant.organisation.VueTiroir
import fr.rc4st.assistant.organisation.tiroir
import fr.rc4st.assistant.carnet.Relecture
import fr.rc4st.assistant.intelligence.demandeAOuvrir
import fr.rc4st.assistant.modeles.PAS_REGARDE
import fr.rc4st.assistant.modeles.PAS_REUSSI
import fr.rc4st.assistant.rappels.Notifications
import fr.rc4st.assistant.recherche.rechercheProgrammee
import fr.rc4st.assistant.modeles.Page
import fr.rc4st.assistant.modeles.pageSure
import kotlinx.coroutines.CompletableDeferred
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.rc4st.assistant.cerveau.ContenuIllisible
import fr.rc4st.assistant.cerveau.FichierCorrompu
import fr.rc4st.assistant.cle.CleIllisible
import fr.rc4st.assistant.ecoute.Ecoute
import fr.rc4st.assistant.ecoute.ReconnaisseurAndroid
import fr.rc4st.assistant.ecoute.Souci
import fr.rc4st.assistant.ecoute.reconnaissanceSurAppareil
import fr.rc4st.assistant.agenda.NULLE_PART
import fr.rc4st.assistant.horloge.Demande
import fr.rc4st.assistant.intelligence.Executeur
import fr.rc4st.assistant.intelligence.partager
import fr.rc4st.assistant.intelligence.Preparee
import fr.rc4st.assistant.intelligence.Tri
import fr.rc4st.assistant.intelligence.trier
import fr.rc4st.assistant.modeles.Action
import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.Anticipation
import fr.rc4st.assistant.modeles.Comprehension
import fr.rc4st.assistant.modeles.DELAI_TOTAL
import fr.rc4st.assistant.modeles.DELAI_CONSULTATION
import fr.rc4st.assistant.modeles.Panne
import fr.rc4st.assistant.modeles.Suivi as SuiviIa
import fr.rc4st.assistant.intelligence.Vitesse
import fr.rc4st.assistant.modeles.valider
import fr.rc4st.assistant.voix.Sortie
import fr.rc4st.assistant.voix.Suivi
import fr.rc4st.assistant.voix.VoixEstelle
import fr.rc4st.assistant.voix.VueEstelle
import fr.rc4st.assistant.maison.Branchement
import fr.rc4st.assistant.maison.CompteRendu
import fr.rc4st.assistant.maison.VueMaison
import fr.rc4st.assistant.observation.Attente
import fr.rc4st.assistant.observation.ConnecteurObservation
import fr.rc4st.assistant.observation.masquer
import fr.rc4st.assistant.ui.AjoutAppli
import fr.rc4st.assistant.ui.Proposee
import fr.rc4st.assistant.ui.VueImport
import fr.rc4st.assistant.carnet.DE_NESTOR
import fr.rc4st.assistant.connecteurs.MauvaisePhrase
import fr.rc4st.assistant.connecteurs.TropDEssais
import fr.rc4st.assistant.connecteurs.ouvrirMemoire
import fr.rc4st.assistant.connecteurs.lireMemoire
import fr.rc4st.assistant.connecteurs.lireSauvegardeNestor
import fr.rc4st.assistant.connecteurs.posterMemoire
import fr.rc4st.assistant.modeles.GROUPES
import fr.rc4st.assistant.modeles.demandesImport
import java.time.LocalDate
import fr.rc4st.assistant.prise.Choix
import fr.rc4st.assistant.prise.Comprise
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.prise.comprendreMaison
import fr.rc4st.assistant.prise.Commande
import fr.rc4st.assistant.ui.heureLisible
import fr.rc4st.assistant.ui.quandLisible
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.ui.delaiSommeil
import fr.rc4st.assistant.voix.Voix
import fr.rc4st.assistant.voix.VoixAndroid
import fr.rc4st.assistant.voix.phraseArrivee
import fr.rc4st.assistant.voix.phraseNotee
import fr.rc4st.assistant.voix.son
import fr.rc4st.assistant.voix.sortie
import fr.rc4st.assistant.prise.analyser
import fr.rc4st.assistant.rendu.Bibliotheque
import fr.rc4st.assistant.rendu.ChoixIcone
import fr.rc4st.assistant.rendu.Dessin
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.rendu.net
import fr.rc4st.assistant.sauvegarde.DocumentAndroid
import fr.rc4st.assistant.sauvegarde.Paquet
import fr.rc4st.assistant.sauvegarde.SauvegardeRefusee
import fr.rc4st.assistant.sauvegarde.planifierSauvegarde
import fr.rc4st.assistant.ui.Bandeau
import fr.rc4st.assistant.ui.But
import fr.rc4st.assistant.ui.ChoixDate
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.instantDe
import fr.rc4st.assistant.ui.origine
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Hors de l'écran au-delà de ce temps, la voix rend sa mémoire. */
private const val VOIX_EN_ARRIERE_PLAN = 2 * 60_000L

private const val PHRASE_D_ESSAI = "Bonjour, je suis Alma. Voici comment je parle."

/** Combien de temps on attend la réponse à « À quelle heure ? ». */
private const val ATTENTE_HEURE = 10 * 60_000L

/** Les actes dont la chose peut avoir une icône. */
private val AVEC_ICONE = setOf("noter", "rendez_vous", "rappel", "modifier", "reporter")

/** La clé publique « anon » de Supabase, déjà dans la page de Nestor : elle n'ouvre rien à elle seule. */
private const val CLE_NESTOR = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InB2YWZkanlneG52andvaGpqaGFsIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTU0NzQxMjgsImV4cCI6MjExMTA1MDEyOH0.gvX96mQ500J-R2rxhciDihJzKYKjhnCqg8Nc4l75A64"
private const val FICHIER_MAX = 2_000_000

private const val EN_RECHERCHE = "Je cherche…"

/** Après ce silence pendant une recherche, elle dit qu'elle regarde. */
private const val PATIENCE = 1_500L
private val JE_REGARDE = listOf("Je regarde.", "Je vais voir.", "Un instant, je cherche.", "Je vérifie.")

/** Combien de fois de suite le micro se rouvre après une question. */
private const val RELANCES_MAX = 3

/** Ce qu'une demande en route apprend avant d'avoir fini. */
private class SuiviRoute : SuiviIa() {
    private val finale = CountDownLatch(1)
    @Volatile private var abandonnee = false
    @Volatile var consultation = false
        private set
    /** Le temps en plus qu'un connecteur lent peut prendre. */
    @Volatile var supplement = 0L
        private set
    /** Ce qu'elle cherche sur internet, si elle cherche. */
    @Volatile var question: String? = null
        private set
    val longue = CompletableDeferred<Unit>()
    private var premiere: Pair<String, String>? = null
    private var auditeur: ((String, String) -> Unit)? = null

    override fun consulte(supplement: Long) {
        consultation = true
        if (supplement > 0) {
            this.supplement = supplement
            longue.complete(Unit)
        }
    }

    override fun recherche(question: String) {
        this.question = question
    }

    override fun attendreLaFin(): Boolean = finale.await(20, TimeUnit.SECONDS) && !abandonnee

    override fun dit(phrase: String, icone: String) {
        val a = synchronized(this) {
            premiere = phrase to icone
            auditeur
        }
        a?.invoke(phrase, icone)
    }

    /** La phrase est finale : les recherches peuvent partir, et la première phrase se dire. */
    fun finaliser(surDit: (String, String) -> Unit) {
        val deja = synchronized(this) {
            auditeur = surDit
            premiere
        }
        finale.countDown()
        deja?.let { surDit(it.first, it.second) }
    }

    fun abandonner() {
        abandonnee = true
        finale.countDown()
    }
}

/** Une demande à l'intelligence en route, peut-être avant la fin de l'écoute. */
private class EnRoute(
    val reponse: Deferred<Pair<Preparee, Comprehension>>,
    val annulation: Annulation,
    val suivi: SuiviRoute,
    val partie: Long,
) {
    fun abandonner() {
        suivi.abandonner()
        annulation.annuler()
        reponse.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun comprise() = reponse.isCompleted && !reponse.isCancelled && reponse.getCompletionExceptionOrNull() == null &&
        (reponse.getCompleted().second as? Comprehension.Actes)?.actes?.isNotEmpty() == true

    @OptIn(ExperimentalCoroutinesApi::class)
    fun coupee(): Boolean? = if (!reponse.isCompleted || reponse.isCancelled || reponse.getCompletionExceptionOrNull() != null) null
    else (reponse.getCompleted().second as? Comprehension.Actes)?.let { !it.complete }
}

/** Une durée que l'application tient elle-même peut devoir prévenir. */
private val GesteMaison.aUneDuree get() = this is GesteMaison.Regler && minutes != null

class VueModele(application: Application) : AndroidViewModel(application) {
    private val appli = application as Appli
    private val cerveau: Cerveau get() = appli.organiseur
    /** Le dernier geste du panneau, pour « Annuler ». */
    private var aDefaire: GesteFait? = null
    private var signalVu = 0L
    private var plafondDit = false
    private val tour = Mutex()
    private val ia get() = appli.intelligence
    /** La chose dont on a demandé l'heure, et quand. */
    private var attente: Pair<String, Long>? = null
    private var anticipation: Anticipation<EnRoute>? = null
    private var effacement: Job? = null
    private var enTrainDeNoter = false

    /** L'Horloge n'a pas pris le réveil ou le minuteur. */
    private var horlogeRatee = false

    /** La demande en cours de réflexion, pour pouvoir l'interrompre. */
    private var reflexion: Pair<Job, EnRoute>? = null

    /** La réponse en cours : ce qui en a déjà été dit, ce qui reste, et si elle a été fait taire. */
    private var dejaDit: String? = null
    private var reste: String? = null
    private var faiteTaire = false

    /** Après une question, le micro se rouvre seul. */
    private var relancer = false
    private var relances = 0
    private var ecouteurs: Pair<() -> Unit, () -> Unit>? = null

    /** Les temps de la demande dite en cours, jusqu'au premier son. */
    private class Temps(val finParole: Long) {
        var envoi = 0L
        var claude = 0L
        var connecteurs = 0L
    }

    private var temps: Temps? = null

    var etat by mutableStateOf(
        EtatUi(
            System.currentTimeMillis(), ZoneId.systemDefault(),
            version = application.packageManager.getPackageInfo(application.packageName, 0).versionName.orEmpty(),
            voixSurAppareil = reconnaissanceSurAppareil(application),
            almaParle = application.getSharedPreferences("reglages", Context.MODE_PRIVATE).getBoolean("parle", true),
            estelle = application.getSharedPreferences("reglages", Context.MODE_PRIVATE).let {
                VueEstelle(wifiSeul = it.getBoolean("voixWifiSeul", true), choisie = it.getString("voix", null) == "estelle")
            },
        ),
    )
        private set

    // La voix d'Alma

    private val preferences get() = appli.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    private val telephone = VoixAndroid(application)
    private val estelle get() = appli.estelle
    private val estelleChoisie get() = preferences.getString("voix", null) == "estelle"

    private fun plusTard(ms: Long, acte: () -> Unit): () -> Unit {
        val attente = viewModelScope.launch {
            delay(ms)
            acte()
        }
        return { attente.cancel() }
    }

    private val synthese = VoixEstelle(
        appli.estelle, telephone, { estelleChoisie }, ::plusTard, SystemClock::elapsedRealtime,
    )

    /** Le niveau réel de la parole, pour la bouche ; négatif quand il n'est pas connu. */
    var niveauParole = -1f
        private set

    /** « Essayer » est en train de se faire entendre. */
    private var essai = false
    private var liberation: Job? = null

    private val voix = Voix(
        synthese,
        plusTard = ::plusTard,
        change = { vue -> etat = etat.copy(voix = vue) },
        niveau = { niveauParole = it },
    )
    // Ce qu'elle montre quand quelque chose arrive

    /** La bibliothèque d'icônes, lue au premier besoin. */
    private val icones by lazy {
        try {
            val associations = appli.getSharedPreferences("icones", Context.MODE_PRIVATE)
            ChoixIcone(
                Bibliotheque(appli.assets.open("icones.bin").use { it.readBytes() }),
                { associations.getString(it, null) },
                { cle, nom ->
                    val e = associations.edit()
                    // Une borne simple : au-delà, on recommence.
                    if (associations.all.size >= 500) e.clear()
                    e.putString(cle, nom).apply()
                },
            )
        } catch (e: Exception) {
            Log.e("icones", e.javaClass.simpleName)
            null
        }
    }
    private var reactions = 0

    /** Une icône manquante ne bloque jamais rien. */
    private fun dessin(titre: String, propose: String? = null, recue: Boolean = false): Dessin? = try {
        icones?.dessin(titre, propose, recue)
    } catch (e: Exception) {
        Log.e("icones", e.javaClass.simpleName)
        null
    }

    private fun reagir(humeur: Humeur = Humeur.NOTE, dessin: Dessin? = null) {
        etat = etat.copy(reaction = Reaction(++reactions, humeur, dessin, SystemClock.elapsedRealtime()))
    }

    /** Une chose changée ou rappelée : son icône, sauf si elle vient d'un message reçu. */
    private fun reagirPour(id: String?, titre: String) = reagir(dessin = dessin(titre, recue = id in recues))

    private var visible = false
    private var alerte: Job? = null
    private var dernierGeste = SystemClock.elapsedRealtime()

    private val surLAccueil get() = visible && !etat.verrouille && etat.ecran == Ecran.Accueil && etat.ecoute == null

    fun visible(oui: Boolean) {
        visible = oui
        liberation?.cancel()
        if (oui) {
            preparerVoix()
        } else {
            taire()
            finEssai()
            liberation = viewModelScope.launch {
                delay(VOIX_EN_ARRIERE_PLAN)
                estelle.liberer()
            }
        }
    }

    /** Estelle se charge d'avance, quand c'est elle qui parlera. */
    private fun preparerVoix() {
        if (estelleChoisie && etat.almaParle) estelle.charger()
    }

    private fun voirEstelle(f: (VueEstelle) -> VueEstelle) {
        etat = etat.copy(estelle = f(etat.estelle))
    }

    fun telechargerVoix() = appli.telechargement.lancer(etat.estelle.wifiSeul)

    fun annulerVoix() = appli.telechargement.annuler()

    fun basculerWifiSeul() {
        val oui = !etat.estelle.wifiSeul
        preferences.edit().putBoolean("voixWifiSeul", oui).apply()
        voirEstelle { it.copy(wifiSeul = oui) }
    }

    fun choisirVoix(estelleVoulue: Boolean) {
        taire()
        finEssai()
        preferences.edit().putString("voix", if (estelleVoulue) "estelle" else "telephone").apply()
        voirEstelle { it.copy(choisie = estelleVoulue) }
        if (estelleVoulue) preparerVoix() else estelle.liberer()
    }

    fun demanderSuppressionVoix(ouvert: Boolean) = voirEstelle { it.copy(suppression = ouvert) }

    fun supprimerVoix() {
        choisirVoix(false)
        appli.telechargement.supprimer()
        estelle.premierSon.value = null
        voirEstelle { it.copy(suppression = false, essai = null) }
    }

    private fun finEssai() {
        if (!essai) return
        essai = false
        estelle.taire()
    }

    fun essayerVoix() {
        taire()
        essai = true
        voirEstelle {
            it.copy(essai = if (son(appli).volume == 0) "Le volume des médias est à zéro." else null)
        }
        estelle.essayer(
            PHRASE_D_ESSAI,
            object : Suivi {
                override fun commence() {}

                override fun mot() {}

                override fun fini() {
                    essai = false
                }

                override fun echec() {
                    essai = false
                    voirEstelle { it.copy(essai = "Estelle n'a pas pu parler : mémoire insuffisante ou fichiers abîmés.") }
                }
            },
        )
    }

    fun taire() {
        alerte?.cancel()
        if (etat.previent) etat = etat.copy(previent = false)
        voix.taire()
    }

    fun geste() {
        dernierGeste = SystemClock.elapsedRealtime()
        if (etat.dort) etat = etat.copy(dort = false)
    }

    fun basculerVoix() {
        val oui = !etat.almaParle
        preferences.edit().putBoolean("parle", oui).apply()
        if (!oui) taire()
        changer { it.copy(almaParle = oui) }
        if (oui) preparerVoix()
    }

    /** La carte ou la barre qui porte la phrase [dit] la tait, ou la reprend. */
    private fun marquer(dit: String, tue: Boolean) = changer {
        val panneau = when (val p = it.panneau) {
            is Panneau.Notee -> p.copy(tue = tue)
            is Panneau.Demande -> if (p.dit == dit) p.copy(tue = tue) else p
            is Panneau.Maison -> if (p.dit == dit) p.copy(tue = tue) else p
            is Panneau.Horloge -> if (p.dit == dit) p.copy(tue = tue) else p
            is Panneau.Compris -> if (p.message == dit) p.copy(tue = tue) else p
            is Panneau.Reponse -> if (p.message == dit) p.copy(tue = tue) else p
            is Panneau.Oubli -> if (p.message == dit) p.copy(tue = tue) else p
            is Panneau.Confirmer -> if (p.message == dit) p.copy(tue = tue) else p
            else -> p
        }
        it.copy(panneau = panneau, bandeau = it.bandeau?.let { b -> if (b.dit == dit) b.copy(tue = tue) else b })
    }

    private fun dire(texte: String, question: Boolean = false) {
        patienceEnCours = false
        if (!surLAccueil || etat.panneau is Panneau.Saisie) return
        val sortie = sortie(etat.almaParle, son(appli))
        reste = null
        relancer = question
        voix.dire(texte, sortie, ::premierSon, ::finDeParole) { marquer(texte, false) }
        if (etat.voix?.ecrit == false) marquer(texte, true)
    }

    /** Une chose arrive à l'heure : elle bat, puis dit le titre. */
    private fun arrivee(rappels: List<Rappel>) {
        taire()
        etat = etat.copy(previent = true, dort = false)
        rappels.firstOrNull()?.let { reagirPour(it.id, it.titre) }
        alerte = viewModelScope.launch {
            // Le temps de l'icône et du sourire, puis elle dit le titre.
            delay(3_300)
            etat = etat.copy(previent = false)
            val recues = preferences.getStringSet("recues", emptySet()).orEmpty()
            dire(rappels.joinToString(" ") { phraseArrivee(it.titre, it.id in recues) })
        }
    }

    /** Tant que l'écran est au premier plan : guette les heures et le sommeil. */
    suspend fun veiller() {
        geste()
        var attendus = emptyList<Rappel>()
        while (true) {
            val maintenant = System.currentTimeMillis()
            val arrives = attendus.filter { it.prevue <= maintenant }
            attendus = etat.rappels.filter { it.prevue > maintenant }
            if (arrives.isNotEmpty() && surLAccueil && etat.panneau !is Panneau.Saisie) arrivee(arrives)
            val calme = surLAccueil && etat.panneau == null && !etat.occupe && !etat.previent &&
                etat.voix?.enCours != true
            if (!calme) {
                dernierGeste = SystemClock.elapsedRealtime()
                if (etat.dort) etat = etat.copy(dort = false)
            } else if (!etat.dort &&
                SystemClock.elapsedRealtime() - dernierGeste >= delaiSommeil(LocalTime.now())
            ) {
                etat = etat.copy(dort = true)
            }
            montrerSuite()
            delay(500)
        }
    }

    override fun onCleared() {
        synthese.taire()
        telephone.fermer()
        estelle.liberer()
    }

    private val sauvegardes get() = appli.sauvegardes

    /** Le fichier à restaurer, le temps de saisir sa phrase. */
    private var aRestaurer: ByteArray? = null

    init {
        if (ia.aProposer()) changer { it.copy(ecran = Ecran.Nouveautes) }
        changer { it.copy(ville = appli.consultations.ville) }
        viewModelScope.launch {
            // Une panne de lecture est montrée par l'écran.
            runCatching { appli.apresRestauration() }
            runCatching { planifierSauvegarde(appli, sauvegardes.configuree) }
            runCatching { appli.agenda.planifier() }
            // Une suite que plus rien ne porte : elle le dit.
            if (appli.suite.enAttente() && !rechercheProgrammee(appli)) appli.suite.interrompre()
            appli.changements.collect { rafraichir() }
        }
        viewModelScope.launch {
            var installee = appli.telechargement.etat.value.installee
            appli.telechargement.etat.collect { t ->
                // Le téléchargement réussi a fait d'Estelle la voix choisie.
                voirEstelle { it.copy(transfert = t, choisie = estelleChoisie) }
                if (t.installee && !installee && visible) preparerVoix()
                installee = t.installee
            }
        }
        viewModelScope.launch { estelle.premierSon.collect { ms -> voirEstelle { it.copy(premierSon = ms) } } }
    }

    fun changer(f: (EtatUi) -> EtatUi) {
        etat = f(etat)
        // Hors de l'accueil, ou au clavier, elle se tait.
        if (etat.ecran != Ecran.Accueil || etat.verrouille || etat.panneau is Panneau.Saisie) taire()
        if (etat.ecran != Ecran.Reglages || etat.verrouille) finEssai()
    }

    /** Un geste à la fois, dans l'ordre ; les pannes de lecture mènent à l'écran d'erreur. */
    private fun agir(travail: suspend () -> Unit): Job =
        viewModelScope.launch {
            tour.withLock {
                try {
                    travail()
                } catch (e: FichierCorrompu) {
                    changer { it.copy(erreur = "Le journal est abîmé ou ne correspond pas à la clé.") }
                } catch (e: ContenuIllisible) {
                    changer { it.copy(erreur = "Une partie du journal ne se déchiffre pas.") }
                } catch (e: SansOrganiseur) {
                    montrer(Bandeau("Je n'ai plus d'organiseur. Rebranche-le dans Réglages › Organisation."))
                } catch (e: CleIllisible) {
                    changer { it.copy(erreur = e.message) }
                } catch (e: Exception) {
                    Log.e("ecran", e.javaClass.simpleName)
                    reagir(Humeur.DESOLEE)
                    montrer(Bandeau("Ça n'a pas marché. Réessaie."))
                }
            }
        }

    private suspend fun lire() {
        val maintenant = System.currentTimeMillis()
        val flux = cerveau.flux(maintenant)
        val rappels = cerveau.rappelsAVenir(maintenant)
        val coupes = if (etat.ecran == Ecran.Reglages) cerveau.sensCoupes() else etat.sensCoupes
        val agenda = appli.agenda.etat()
        val rdv = appli.agenda.rendezVous(maintenant)
        val observation = appli.observation
        if (observation.entretenir()) appli.rappels.replanifier()
        val vue = observation.vue()
        val reglage = observation.reglage(avecApplis = etat.ecran == Ecran.Observation)
        val alerte = observation.alerte(reglage)
        val nombreNotes = if (etat.ecran == Ecran.Reglages) appli.notes.toutes().size else etat.nombreNotes
        val organisation = appli.organisation
        val dossier = organisation.dossier()
        val zone = ZoneId.systemDefault()
        val branche = dossier.reglages.branche
        val panneau = if (!branche) VueTiroir(branche = false) else tiroir(
            dossier.etat, rdv.map { RdvLu(it.entree, it.titre, it.debut, it.fin, it.journee, it.lieu) }, maintenant, zone,
        )
        val lecture = if (etat.ecran == Ecran.Organisation) organisation.vueLecture(ia.depense()) else etat.lecture
        changer {
            it.copy(
                tiroir = panneau, lecture = lecture, recherche = appli.suite.enAttente(),
                // Les colis ont une seule maison : le panneau, tant que l'organiseur est branché.
                vue = if (branche) vue.copy(colis = emptyList()) else vue, observation = reglage, alerteSource = alerte, nombreNotes = nombreNotes,
                agenda = agenda, rdv = rdv, maison = appli.maison.reglage(),
                cerveau = ia.reglage(),
                maintenant = maintenant, zone = zone,
                flux = flux, rappels = rappels, sensCoupes = coupes, pret = true, erreur = null,
                sauvegarde = sauvegardes.info(),
            )
        }
        signaler()
        lireLesMessages()
        montrerSuite()
    }

    /** Un colis ou une réservation qui vient d'arriver : son visage le montre, sans un mot. */
    private fun signaler() {
        val neufs = appli.organisation.signaux.filter { it.at > signalVu }
        if (neufs.isEmpty() || !surLAccueil) return
        signalVu = neufs.maxOf { it.at }
        if (neufs.any { it.genre == Signal.Genre.COLIS || it.genre == Signal.Genre.RESERVATION }) reagir(Humeur.NOTE)
    }

    /** Hors du tour : un appel à Claude ne doit rien bloquer. */
    private fun lireLesMessages(forcer: Boolean = false) {
        viewModelScope.launch {
            if (appli.lireMessages(forcer)) {
                appli.rappels.replanifier()
                rafraichir()
            }
            if (!plafondDit && appli.organisation.dossier().reglages.lecture &&
                appli.organisation.vueLecture(ia.depense()).plafondAtteint
            ) {
                plafondDit = true
                montrer(Bandeau("Plafond du mois atteint : je ne lis plus tes messages avec Claude."))
            }
        }
    }

    // Le panneau et le connecteur « Organisation »

    fun organiser(geste: Geste, message: String) {
        agir {
            val r = appli.organisation.ecrire(geste)
            if (!r.fait) return@agir
            aDefaire = r.annulation
            if (geste is Geste.Fait) appli.rappels.retirer(geste.id)
            if (geste is Geste.Reporter) appli.rappels.retirer(geste.id)
            if (geste is Geste.Supprimer) appli.rappels.retirer(geste.id)
            if (geste is Geste.Confier) appli.rappels.retirer(geste.id)
            if (geste is Geste.ColisRetire) appli.rappels.retirer("colis:org:${geste.id}")
            apresEcriture()
            if (geste is Geste.Fait || geste is Geste.ColisRetire) reagir(Humeur.CONTENTE)
            montrer(Bandeau(message, organisation = r.annulation != null))
        }
    }

    fun supprimerRendezVous(evenement: String) {
        agir {
            if (!appli.agenda.unique(evenement)) {
                montrer(Bandeau("Ce rendez-vous se répète ou je ne peux pas le toucher : je le laisse."))
                return@agir
            }
            val r = appli.organisation.ecrire(Geste.SupprimerRendezVous(evenement, confirme = true))
            aDefaire = r.annulation
            lire()
            montrer(Bandeau("Retiré de l'agenda", organisation = r.annulation != null))
            // L'effacement attend le temps d'un « Annuler ».
            viewModelScope.launch {
                delay(6_500)
                agir { accorderAgenda() }
            }
        }
    }

    fun nePlusLire(proposition: AVerifier) {
        agir {
            appli.organisation.avec {
                it.ecrire(Geste.Trancher(proposition.cle, false), System.currentTimeMillis())
                it.ignorer(proposition.conversation, true)
            }
            lire()
            montrer(Bandeau("Je ne lirai plus cette conversation."))
        }
    }

    fun annulerOrganisation() {
        val annulation = aDefaire ?: return
        aDefaire = null
        changer { it.copy(bandeau = null) }
        agir {
            if (!appli.organisation.annuler(annulation)) montrer(Bandeau("C'est déjà parti : je ne peux plus l'annuler."))
            apresEcriture()
        }
    }

    fun ouvrirOrganisation() {
        changer { it.copy(ecran = Ecran.Organisation, panneau = null, tiroirOuvert = false) }
        rafraichir()
    }

    fun reglerOrganisation(reglages: Reglages) {
        agir {
            appli.organisation.reglages { reglages }
            plafondDit = false
            apresEcriture()
            if (reglages.lecture) lireLesMessages(forcer = true)
        }
    }

    fun cocherCorrespondant(cle: String, oui: Boolean) {
        agir {
            appli.organisation.cocher(cle, oui)
            lire()
        }
    }

    fun rafraichir() {
        agir { lire() }
    }

    /** Après une écriture : relire, puis remettre les alarmes et l'agenda d'accord. */
    private suspend fun apresEcriture() {
        lire()
        appli.rappels.replanifier()
        accorderAgenda()
    }

    private suspend fun accorderAgenda() {
        // Une réponse à l'agenda peut avoir déplacé ou abandonné une chose.
        if (appli.agenda.synchroniser()) {
            lire()
            appli.rappels.replanifier()
        } else if (etat.agenda.actif) {
            lire()
        }
    }

    fun synchroniser() {
        agir { accorderAgenda() }
    }

    private var observation: Job? = null

    /** L'agenda du téléphone a bougé : on attend qu'il se calme. */
    fun agendaChange() {
        observation?.cancel()
        observation = viewModelScope.launch {
            delay(700)
            synchroniser()
        }
    }

    // Maison, hors de la file des gestes : une maison lente ne bloque rien.

    private var enTrainDAgir = false
    private var lectureMaison: Job? = null

    fun agirMaison(
        geste: GesteMaison,
        phrase: String,
        auMicro: Boolean = (etat.panneau as? Panneau.Demande)?.micro == true,
    ) = surLaMaison(auMicro) { appli.maison.executer(geste, phrase) }

    fun defaireMaison(evenement: String) = surLaMaison(false) { appli.maison.annuler(evenement) }

    private fun surLaMaison(auMicro: Boolean, acte: suspend () -> CompteRendu) {
        // Un geste à la fois : rien n'est mis en file pour plus tard.
        if (enTrainDAgir) return montrer(Bandeau("J'attends encore la maison : rien d'envoyé."))
        enTrainDAgir = true
        effacement?.cancel()
        changer { it.copy(occupe = true, panneau = null, bandeau = Bandeau("Je demande à la maison…")) }
        viewModelScope.launch {
            try {
                val compte = acte()
                val dit = compte.message.replace(Regex("\\s+"), " ").trim().takeIf { auMicro }
                reagir(if (compte.reussi) Humeur.NOTE else Humeur.DESOLEE)
                when {
                    !compte.reussi || '\n' in compte.message ->
                        changer { it.copy(panneau = Panneau.Maison(compte, dit), bandeau = null) }
                    else -> montrer(
                        Bandeau(compte.message, pourquoi = compte.evenement, defaire = compte.annulable, dit = dit),
                    )
                }
                dit?.let(::dire)
            } catch (e: Exception) {
                Log.e("maison", e.javaClass.simpleName)
                reagir(Humeur.DESOLEE)
                montrer(Bandeau("Ça n'a pas marché. Vérifie la maison."))
            } finally {
                enTrainDAgir = false
                changer { it.copy(occupe = false) }
            }
            if (etat.ecran == Ecran.Maison) lireMaison()
        }
    }

    fun ouvrirMaison() {
        changer { it.copy(ecran = Ecran.Maison, panneau = null, vueMaison = VueMaison(chargement = true)) }
        lireMaison()
    }

    fun reglagesMaison(formulaire: Boolean) {
        val branchee = appli.maison.reglage().branchee
        changer {
            it.copy(
                ecran = Ecran.ReglagesMaison(formulaire || !branchee), maison = appli.maison.reglage(),
                vueMaison = VueMaison(chargement = branchee), refusMaison = null, oubliMaison = false,
            )
        }
        if (branchee) lireMaison()
    }

    fun lireMaison() {
        lectureMaison?.cancel()
        lectureMaison = viewModelScope.launch {
            changer { it.copy(vueMaison = it.vueMaison.copy(chargement = true)) }
            val vue = appli.maison.voir(avecPieces = etat.ecran is Ecran.ReglagesMaison)
            changer { it.copy(vueMaison = vue, maison = appli.maison.reglage()) }
        }
    }

    fun connecterMaison(locale: String, dehors: String, jeton: String) {
        if (etat.connexion) return
        changer { it.copy(connexion = true, refusMaison = null) }
        viewModelScope.launch {
            when (val r = appli.maison.brancher(locale, dehors, jeton)) {
                is Branchement.Refuse -> changer { it.copy(connexion = false, refusMaison = r.message) }
                is Branchement.Fait -> {
                    changer { it.copy(connexion = false) }
                    // La personne est partie entre-temps : on ne l'y ramène pas.
                    if (etat.ecran is Ecran.ReglagesMaison) reglagesMaison(false)
                    changer { it.copy(maison = appli.maison.reglage()) }
                    r.remarque?.let { montrer(Bandeau(it)) }
                }
            }
        }
    }

    fun permettre(ids: List<String>, oui: Boolean) {
        appli.maison.permettre(ids, oui, etat.vueMaison)
        changer { it.copy(maison = appli.maison.reglage()) }
    }

    fun baisserEnPartant(oui: Boolean) {
        appli.maison.baisser(oui)
        changer { it.copy(maison = appli.maison.reglage()) }
    }

    fun demanderOubliMaison(ouvert: Boolean) = changer { it.copy(oubliMaison = ouvert) }

    fun oublierMaison() {
        lectureMaison?.cancel()
        viewModelScope.launch {
            appli.maison.oublier()
            changer {
                it.copy(
                    ecran = Ecran.Reglages, maison = appli.maison.reglage(), vueMaison = VueMaison(), oubliMaison = false,
                )
            }
        }
    }

    // Agenda

    private var brancheEnCours = false

    fun choisirAgendas() {
        agir {
            val agendas = appli.agenda.agendas()
            val actuel = appli.agenda.etat()
            changer {
                val lus = if (actuel.actif) actuel.lus else agendas.map { a -> a.id }.toSet()
                it.copy(
                    ecran = Ecran.Agendas(agendas, if (actuel.lectureSeule) NULLE_PART else actuel.cible?.id, lus, actuel.actif),
                    agendaRefuse = false, debranchement = false,
                )
            }
        }
    }

    fun choisirCible(id: String) = changer {
        val e = it.ecran as? Ecran.Agendas ?: return@changer it
        it.copy(ecran = e.copy(cible = id))
    }

    fun basculerLecture(id: String) = changer {
        val e = it.ecran as? Ecran.Agendas ?: return@changer it
        it.copy(ecran = e.copy(lus = if (id in e.lus) e.lus - id else e.lus + id))
    }

    fun validerAgendas() {
        val e = etat.ecran as? Ecran.Agendas ?: return
        val cible = e.cible ?: return
        if (brancheEnCours) return
        brancheEnCours = true
        agir {
            appli.agenda.brancher(cible, e.lus)
            changer { it.copy(ecran = Ecran.Reglages) }
            lire()
            appli.rappels.replanifier()
        }.invokeOnCompletion { brancheEnCours = false }
    }

    fun agendaRefuse() = changer { it.copy(agendaRefuse = true) }

    fun demanderDebranchement(ouvert: Boolean) = changer { it.copy(debranchement = ouvert) }

    fun debrancherAgenda(retirer: Boolean) {
        agir {
            val fait = appli.agenda.debrancher(retirer)
            changer { it.copy(debranchement = false) }
            lire()
            if (!fait) montrer(Bandeau("Je n'ai pas pu retirer les entrées. L'agenda reste branché."))
        }
    }

    // Horloge

    private fun heureOuMinuteur(commande: Commande, texte: String, auMicro: Boolean, apres: () -> Unit) {
        enTrainDeNoter = true
        agir {
            val reponse = appli.horloge.demander(commande, texte)
            val maintenant = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val minuteur = commande is Commande.Minuteur
            val panneau = when (reponse) {
                is Demande.Envoyee ->
                    // Le titre dit déjà « demandé » : le détail ne le répète pas.
                    Panneau.Horloge(
                        "Demandé à l'Horloge", reponse.message.replace(", demandé à l'Horloge", ""),
                        minuteur, true, reponse.explication,
                    )
                is Demande.Differee -> Panneau.Horloge(
                    "Pas encore demandé",
                    "L'Horloge ne prend pas de date. Je te rappelle ${quandLisible(reponse.rappel, maintenant, zone).lowercase()} " +
                        "de poser ton réveil de ${heureLisible(reponse.reveil, zone)}.",
                    minuteur, false, reponse.chose,
                )
                is Demande.SansHorloge -> Panneau.Horloge(
                    "Rien de demandé", "Aucune application d'horloge sur ce téléphone.", minuteur, false, reponse.explication,
                )
                is Demande.Echec -> Panneau.Horloge("Rien de demandé", reponse.message, minuteur, true, reponse.explication)
            }
            val dit = (if (reponse is Demande.Envoyee) reponse.message else panneau.detail).takeIf { auMicro }
            changer { it.copy(panneau = panneau.copy(dit = dit)) }
            if (reponse is Demande.Envoyee || reponse is Demande.Differee) {
                reagir(dessin = dessin(if (minuteur) "minuteur" else "réveil"))
            } else {
                reagir(Humeur.DESOLEE)
            }
            dit?.let(::dire)
            apresEcriture()
            if (reponse is Demande.Differee) apres()
        }.invokeOnCompletion { enTrainDeNoter = false }
    }

    fun pourquoiAction(cle: String) {
        expliquer(cle, constat = false)
    }

    private fun montrer(bandeau: Bandeau) {
        effacement?.cancel()
        changer { it.copy(bandeau = bandeau) }
        effacement = viewModelScope.launch {
            delay(6_000)
            changer { it.copy(bandeau = null) }
        }
    }

    fun noter(apres: () -> Unit) {
        val saisie = etat.panneau as? Panneau.Saisie ?: return
        traiter(saisie.texte.trim(), saisie.donnee, false, apres)
    }

    /**
     * Le même chemin pour ce qui est écrit et ce qui est dit. Le certain s'exécute tout de suite ;
     * le reste va à l'intelligence si elle est là, aux règles sinon. [prete] : demandé pendant l'écoute.
     */
    private fun traiter(texte: String, donnee: Boolean, auMicro: Boolean, apres: () -> Unit, prete: EnRoute? = null) {
        if (texte.isEmpty() || enTrainDeNoter) {
            prete?.abandonner()
            return
        }
        // « ouvre », juste après qu'elle a proposé une page.
        if (!donnee && etat.page != null && demandeAOuvrir(texte)) {
            prete?.abandonner()
            return montrerPage()
        }
        changer { it.copy(page = null) }
        // Un texte venu d'un message se note : il ne règle ni réveil ni maison, et ne part pas.
        if (donnee) return noterChose(texte, donnee = true, auMicro = false, apres = apres)
        val maintenant = System.currentTimeMillis()
        val attendue = heureAttendue()
        val tri = trier(texte, attendue != null, permis(), maintenant, ZoneId.systemDefault())
        if (tri !is Tri.AComprendre) prete?.abandonner()
        when (tri) {
            is Tri.Heure -> completer(checkNotNull(attendue), tri, texte, auMicro, apres)
            is Tri.Horloge -> heureOuMinuteur(tri.commande, texte, auMicro, apres)
            is Tri.Maison -> regles(texte, auMicro, apres, tri.comprise)
            is Tri.AComprendre -> if (ia.disponible()) {
                reflechir(texte, auMicro, apres, tri.maison, prete)
            } else {
                prete?.abandonner()
                regles(texte, auMicro, apres, tri.maison, ia.avisIndisponible())
            }
        }
    }

    private fun permis() = appli.maison.reglage().takeIf { it.branchee }?.permis

    private fun heureAttendue() =
        attente?.takeIf { SystemClock.elapsedRealtime() - it.second < ATTENTE_HEURE }?.first

    private fun demanderMaison(phrase: String, message: String, choix: List<Choix>, auMicro: Boolean) {
        val dit = message.takeIf { auMicro }
        changer { it.copy(panneau = Panneau.Demande(phrase, message, choix, auMicro, dit), bandeau = null) }
        if (!message.endsWith("?")) reagir(Humeur.DESOLEE)
        dit?.let(::dire)
    }

    /** Les règles du téléphone : la maison, le doute, ou la note. [avis] : pourquoi l'intelligence n'a pas servi. */
    private fun regles(
        texte: String,
        auMicro: Boolean,
        apres: () -> Unit,
        comprise: Comprise?,
        avis: String? = null,
    ) {
        var remarque = avis
        when (comprise) {
            null -> {}
            is Comprise.Faire -> return agirMaison(comprise.geste, texte, auMicro).also { if (comprise.geste.aUneDuree) apres() }
            is Comprise.Douter -> return demanderMaison(
                texte, "Noter, ou faire ?",
                listOf(comprise.choix.copy(libelle = "Faire : ${comprise.choix.libelle}")), auMicro,
            )
            is Comprise.Choisir -> return demanderMaison(texte, "Lequel ?", comprise.choix, auMicro)
            is Comprise.Introuvable -> return demanderMaison(texte, comprise.message, emptyList(), auMicro)
            Comprise.PlusTard -> remarque = listOfNotNull(
                avis, "Agir tout seul plus tard n'existe pas encore : je le garde comme chose à faire.",
            ).joinToString(" ")
        }
        noterChose(texte, remarque, auMicro = auMicro, apres = apres)
    }

    // L'intelligence

    private fun demander(phrase: String): EnRoute {
        val annulation = Annulation()
        val attendue = heureAttendue()
        val suivi = SuiviRoute()
        return EnRoute(
            viewModelScope.async {
                val p = ia.preparer(phrase, attendue)
                p to ia.comprendre(p, annulation, suivi)
            },
            annulation, suivi, SystemClock.elapsedRealtime(),
        )
    }

    private fun reflechir(texte: String, auMicro: Boolean, apres: () -> Unit, maison: Comprise?, prete: EnRoute?) {
        enTrainDeNoter = true
        val debut = SystemClock.elapsedRealtime()
        changer { it.copy(occupe = true, bandeau = null) }
        val route = prete ?: demander(texte)
        dejaDit = null
        reste = null
        faiteTaire = false
        patienceEnCours = false
        val mesure = temps?.takeIf { auMicro }
        temps = mesure
        if (mesure != null) mesure.envoi = (route.partie - mesure.finParole).coerceAtLeast(0)
        val travail = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var panne: Panne? = null
            var actions = emptyList<Action>()
            var icone: String? = null
            var sienne: String? = null
            var libre = false
            var ecartes = false
            var informe = false
            var inachevee: String? = null
            var page: Page? = null
            // La recherche est longue : elle le dit, une fois, sans rien attendre du réseau.
            val patience = launch {
                route.suivi.longue.await()
                delay(PATIENCE)
                if (auMicro && !faiteTaire && dejaDit == null && sortie(etat.almaParle, son(appli)) == Sortie.VOIX) patienter()
            }
            try {
                var recu = withTimeoutOrNull(DELAI_TOTAL) { route.reponse.await() }
                // Elle consulte : le temps s'allonge.
                if (recu == null && route.suivi.consultation) {
                    recu = withTimeoutOrNull(DELAI_CONSULTATION - DELAI_TOTAL + 500) { route.reponse.await() }
                }
                if (recu == null && route.suivi.supplement > 0) {
                    recu = withTimeoutOrNull(route.suivi.supplement) { route.reponse.await() }
                }
                if (recu == null) {
                    route.abandonner()
                    panne = Panne.DELAI
                } else {
                    val (p, reponse) = recu
                    mesure?.claude = p.dureeClaude
                    mesure?.connecteurs = p.dureeConnecteurs
                    when (reponse) {
                        is Comprehension.Rate -> panne = reponse.panne
                        is Comprehension.Actes -> {
                            libre = reponse.lectureLibre
                            informe = reponse.consulte
                            inachevee = reponse.inachevee
                            icone = reponse.actes.firstOrNull { it.type in AVEC_ICONE }?.icone
                            sienne = reponse.actes.firstOrNull { it.type == "repondre" }?.icone
                            actions = valider(
                                reponse.actes, p.choses, System.currentTimeMillis(), ZoneId.systemDefault(), p.notes, ia.pages(),
                            )
                            // Une page mal désignée n'est qu'un bouton en moins.
                            ecartes = actions.count { it !is Action.Montrer } < reponse.actes.count { it.type != "montrer" }
                            if (actions.isEmpty()) panne = Panne.ILLISIBLE
                            page = actions.filterIsInstance<Action.Montrer>().firstOrNull()?.page
                            actions = actions.filter { it !is Action.Montrer }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("cerveau", e.javaClass.simpleName)
                panne = Panne.INDISPONIBLE
            }
            if (panne == null || panne == Panne.DELAI) ia.mesurer(SystemClock.elapsedRealtime() - debut)
            patience.cancel()
            reflexion = null
            enTrainDeNoter = false
            changer { it.copy(occupe = false, patiente = false, page = page, cerveau = ia.reglage()) }
            val rate = panne
            val partage = partager(actions, libre)
            actions = partage.faire
            val carnet = partage.carnet
            val retenues = partage.retenues
            val seuleMaison = actions.singleOrNull() as? Action.Maison
            // Une recherche courte ou hors délai continue vraiment, et seulement alors elle le dit.
            val aSuivre = when (rate) {
                null -> inachevee
                Panne.DELAI, Panne.INDISPONIBLE -> route.suivi.question
                else -> null
            }
            val annonce = aSuivre?.let { appli.continuerRecherche(it, page) }
            if (annonce != null) {
                changer { it.copy(recherche = true) }
                if (rate == null) actions = annoncer(actions, annonce)
            }
            when {
                // La recherche n'est pas une chose à noter.
                rate != null && annonce != null -> if (dejaDit == null) {
                    ia.retenir(texte, annonce)
                    changer { it.copy(panneau = Panneau.Reponse(annonce)) }
                    if (auMicro) repondreAVoix(annonce, false)
                }
                // La phrase n'est jamais perdue : les règles du téléphone prennent le relais.
                rate != null -> if (dejaDit == null) {
                    val avis = listOfNotNull(PAS_REGARDE.takeIf { route.suivi.consultation }, ia.avis(rate))
                    regles(texte, auMicro, apres, maison, avis.joinToString(" ").ifEmpty { null })
                }
                retenues.isNotEmpty() -> confirmer(retenues, actions, texte, auMicro, apres)
                seuleMaison != null -> maisonDite(seuleMaison.phrase, auMicro, apres)
                else -> executer(actions, texte, auMicro, apres, icone, sienne, ecartes, informe)
            }
            // Le carnet s'écrit après la réponse, sans la retarder.
            if (carnet.isNotEmpty()) agir { ia.tenirCarnet(carnet) }
        }
        reflexion = travail to route
        travail.start()
        // La première phrase se dit dès qu'elle arrive, quand elle répond à voix haute.
        route.suivi.finaliser { phrase, icone ->
            viewModelScope.launch {
                // Tant qu'elle dit « Je regarde », la réponse entière attendra son tour.
                if (auMicro && !faiteTaire && !etat.patiente && reflexion?.second === route &&
                    sortie(etat.almaParle, son(appli)) == Sortie.VOIX
                ) {
                    dejaDit = phrase
                    dessinPropose(icone)?.let { reagir(Humeur.PARLE, it) }
                    dire(phrase)
                }
            }
        }
    }

    private fun annoncer(actions: List<Action>, annonce: String): List<Action> {
        val i = actions.indexOfFirst { it is Action.Repondre }
        if (i < 0) return actions + Action.Repondre(annonce)
        val dit = (actions[i] as Action.Repondre).texte.replace(PAS_REGARDE, "").replace(PAS_REUSSI, "").trim()
        return actions.mapIndexed { j, a -> if (j == i) Action.Repondre("$dit $annonce".trim()) else a }
    }

    /** La réponse d'une suite de recherche, dès que l'accueil est libre. */
    private fun montrerSuite() {
        if (!surLAccueil || etat.panneau != null || etat.occupe) return
        val fini = appli.suite.aDire() ?: return
        val reponse = fini.reponse ?: return
        appli.suite.dite()
        Notifications(appli).retirerReponse()
        ia.retenir(fini.question, reponse)
        changer { it.copy(panneau = Panneau.Reponse(reponse), page = fini.page, recherche = false) }
        reagir()
    }

    fun annulerRecherche() {
        appli.annulerRecherche()
        changer { it.copy(recherche = false) }
        montrer(Bandeau("J'arrête de chercher."))
    }

    /** Une phrase courte, visage pensif ; elle ne compte pas dans la vitesse mesurée. */
    private fun patienter() {
        if (!surLAccueil || etat.panneau is Panneau.Saisie) return
        changer { it.copy(patiente = true) }
        patienceEnCours = true
        reste = null
        relancer = false
        val phrase = JE_REGARDE.random()
        voix.dire(phrase, Sortie.VOIX, {}, ::finDeParole) { marquer(phrase, false) }
    }

    /** Ouvre la page proposée, dans le navigateur ou l'appli du site : seulement à sa demande. */
    fun montrerPage() {
        val page = etat.page?.takeIf { pageSure(it.adresse) } ?: return
        faireTaire()
        val intention = Intent(Intent.ACTION_VIEW, Uri.parse(page.adresse))
            .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appli.startActivity(intention) }
            .onFailure { montrer(Bandeau("Je n'arrive pas à ouvrir cette page.")) }
    }

    private fun premierSon() {
        val t = temps ?: return
        temps = null
        ia.mesurerVitesse(Vitesse(t.envoi, t.claude, t.connecteurs, SystemClock.elapsedRealtime() - t.finParole))
    }

    /** Toucher le visage pendant qu'elle réfléchit : tout s'arrête, rien ne se fait. */
    fun interrompre() {
        val (travail, route) = reflexion ?: return
        reflexion = null
        travail.cancel()
        route.abandonner()
        enTrainDeNoter = false
        faireTaire()
        changer { it.copy(occupe = false, patiente = false) }
    }

    private fun lisible(a: Action) = when (a) {
        is Action.Maison -> "Maison : ${a.phrase}"
        is Action.Oublier -> "Oublier « ${a.chose.titre} »"
        is Action.Modifier -> "Changer « ${a.chose.titre} »"
        is Action.Fait -> "Marquer fait « ${a.chose.titre} »"
        is Action.Reporter -> "Reporter « ${a.chose.titre} »"
        is Action.Reveil -> "Régler un réveil"
        is Action.Minuteur -> "Lancer un minuteur"
        else -> "Autre chose"
    }

    /** Le permis se fait tout de suite ; le reste attend un oui à l'écran. */
    private fun confirmer(retenues: List<Action>, permises: List<Action>, texte: String, auMicro: Boolean, apres: () -> Unit) {
        enTrainDeNoter = true
        agir {
            if (permises.isNotEmpty()) appliquer(permises, texte, false, apres)
            // Sa réponse d'abord : la demande d'accord ne la fait pas taire.
            val message = (
                permises.filterIsInstance<Action.Repondre>().map { it.texte } +
                    "J'ai lu un texte venu de l'extérieur : je ne fais pas ça sans ton accord."
                ).joinToString(" ")
            changer { it.copy(panneau = Panneau.Confirmer(message, retenues.map(::lisible), retenues, texte)) }
            if (auMicro) dire(message)
        }.invokeOnCompletion { enTrainDeNoter = false }
    }

    fun confirmerRetenues(apres: () -> Unit) {
        val p = etat.panneau as? Panneau.Confirmer ?: return
        changer { it.copy(panneau = null) }
        val seule = p.actions.singleOrNull() as? Action.Maison
        if (seule != null) maisonDite(seule.phrase, false, apres) else executer(p.actions, p.phrase, false, apres, null)
    }

    private fun comprisePourLaMaison(phrase: String): Comprise? = permis()?.let {
        comprendreMaison(phrase, it, System.currentTimeMillis(), ZoneId.systemDefault())
    }

    /** Un ordre pour la maison reformulé par l'intelligence : c'est notre grammaire qui le lit. */
    private fun maisonDite(phrase: String, auMicro: Boolean, apres: () -> Unit) {
        when (val comprise = comprisePourLaMaison(phrase)) {
            null, Comprise.PlusTard -> demanderMaison(phrase, "Je n'ai pas compris pour la maison.", emptyList(), auMicro)
            else -> regles(phrase, auMicro, apres, comprise)
        }
    }

    private val executeur
        get() = Executeur(
            cerveau,
            { commande, dit ->
                when (val r = appli.horloge.demander(commande, dit)) {
                    is Demande.Envoyee -> r.message
                    is Demande.Differee -> {
                        horlogeRatee = true
                        "L'Horloge ne prend pas de date : je te rappellerai de poser ce réveil"
                    }
                    is Demande.SansHorloge -> {
                        horlogeRatee = true
                        "Aucune application d'horloge sur ce téléphone"
                    }
                    is Demande.Echec -> {
                        horlogeRatee = true
                        r.message
                    }
                }
            },
            { appli.rappels.retirer(it) },
            { recues },
            ::marquerRecue,
        )

    private val recues get() = preferences.getStringSet("recues", emptySet()).orEmpty()

    private fun marquerRecue(id: String) {
        preferences.edit().putStringSet("recues", recues + id).apply()
    }

    /** « 14 h » : la même chose, à la bonne heure, sans rien demander dehors. */
    private fun completer(id: String, tri: Tri.Heure, texte: String, auMicro: Boolean, apres: () -> Unit) {
        enTrainDeNoter = true
        agir {
            val chose = ia.ouvertes().firstOrNull { it.id == id }
            attente = null
            if (chose?.prevue == null) {
                enTrainDeNoter = false
                noterChose(texte, auMicro = auMicro, apres = apres)
                return@agir
            }
            val zone = ZoneId.systemDefault()
            val vers = Instant.ofEpochMilli(chose.prevue!!).atZone(zone).with(tri.heure).toInstant().toEpochMilli()
            appliquer(listOf(Action.Modifier(chose, chose.titre, vers)), texte, auMicro, apres)
        }.invokeOnCompletion { enTrainDeNoter = false }
    }

    private fun executer(
        actions: List<Action>,
        texte: String,
        auMicro: Boolean,
        apres: () -> Unit,
        icone: String?,
        sienne: String? = null,
        ecartes: Boolean = false,
        informe: Boolean = false,
    ) {
        enTrainDeNoter = true
        var fait = false
        agir {
            appliquer(actions, texte, auMicro, apres, icone, sienne, ecartes, informe)
            fait = true
        }.invokeOnCompletion {
            enTrainDeNoter = false
            // Rien d'écrit : la phrase revient à l'écran plutôt que de se perdre.
            if (!fait && etat.panneau !is Panneau.Saisie) changer { it.copy(panneau = Panneau.Saisie(texte)) }
        }
    }

    /** Ce qu'elle en montre : l'icône de la chose notée ou changée, sinon une émotion. */
    private fun montrerActes(actions: List<Action>, texte: String, icone: String?, maisonRatee: Boolean, sienne: String?) {
        val chose = actions.firstNotNullOfOrNull {
            when (it) {
                is Action.Creer -> null to it.titre
                is Action.Modifier -> it.chose.id to it.titre
                is Action.Reporter -> it.chose.id to it.chose.titre
                else -> null
            }
        }
        val horloge = actions.firstOrNull { it is Action.Minuteur || it is Action.Reveil }
        when {
            maisonRatee -> reagir(Humeur.DESOLEE)
            // Trois choses ou plus d'une seule phrase : le seul cas où elle s'étonne.
            actions.count { it is Action.Creer } >= 3 -> reagir(Humeur.SURPRISE)
            chose != null -> reagir(dessin = dessin(chose.second, icone, chose.first in recues))
            actions.any { it is Action.Fait } -> reagir(Humeur.CONTENTE)
            horloge != null -> reagir(dessin = dessin(if (horloge is Action.Minuteur) "minuteur" else "réveil"))
            actions.any { it is Action.Maison } -> reagir()
            // Un merci : le seul clin d'œil.
            actions.all { it is Action.Repondre } && net(texte).startsWith("merci") -> reagir(Humeur.COMPLICE)
            // L'icône de sa réponse, au début, sauf si elle a déjà été montrée.
            dejaDit == null && actions.any { it is Action.Repondre } -> sienne?.let(::dessinPropose)?.let { reagir(Humeur.PARLE, it) }
        }
    }

    /** Seuls les mots proposés comptent : le texte de la réponse ne choisit rien. */
    private fun dessinPropose(icone: String): Dessin? =
        if (icone.isBlank()) null else dessin("", propose = icone)

    /** Dit la réponse, ou ce qui en reste ; après une question, le micro se rouvrira. */
    private var patienceEnCours = false

    private fun repondreAVoix(message: String, ouvrable: Boolean) {
        if (faiteTaire) return
        val question = ouvrable && message.trimEnd().endsWith('?') && relances < RELANCES_MAX
        val debut = dejaDit
        dejaDit = null
        if (debut != null && message.startsWith(debut)) {
            val suite = message.removePrefix(debut).trim()
            relancer = question
            when {
                // Encore en train de dire le début : la suite attend.
                etat.voix?.enCours == true -> reste = suite.takeIf { it.isNotEmpty() }
                suite.isNotEmpty() -> dire(suite, question)
                question -> rouvrir()
            }
        } else {
            // « Je regarde » se finit avant la réponse.
            if (patienceEnCours && etat.voix?.enCours == true) {
                reste = message
                relancer = question
            } else {
                dire(message, question)
            }
        }
    }

    /** Elle a fini de parler d'elle-même. */
    private fun finDeParole() {
        patienceEnCours = false
        val suite = reste
        reste = null
        if (suite != null) dire(suite, relancer) else if (relancer) rouvrir()
    }

    private fun rouvrir() {
        relancer = false
        val (apres, repli) = ecouteurs ?: return
        if (!visible || etat.verrouille || etat.ecran != Ecran.Accueil || etat.panneau is Panneau.Oubli) return
        relances++
        ecouter(apres, repli, relance = true)
    }

    /** La personne la fait taire : ce qui restait à dire est abandonné. */
    fun faireTaire() {
        faiteTaire = true
        patienceEnCours = false
        dejaDit = null
        reste = null
        relancer = false
        taire()
    }

    private suspend fun appliquer(
        actions: List<Action>,
        texte: String,
        auMicro: Boolean,
        apres: () -> Unit,
        icone: String? = null,
        /** L'icône proposée avec sa réponse. */
        sienne: String? = null,
        /** Un acte proposé n'a pas été retenu. */
        ecartes: Boolean = false,
        informe: Boolean = false,
    ) {
        val maintenant = System.currentTimeMillis()
        horlogeRatee = false
        var maisonRatee = false
        // Sa phrase à elle ne se dit que si tout peut réussir.
        val incomprise = actions.filterIsInstance<Action.Maison>().any { comprisePourLaMaison(it.phrase) !is Comprise.Faire }
        val bilan = executeur.executer(actions, texte, maintenant, ZoneId.systemDefault(), informe) {
            horlogeRatee || ecartes || incomprise
        }
        val dites = bilan.maison.map { phrase ->
            val geste = (comprisePourLaMaison(phrase) as? Comprise.Faire)?.geste
            if (geste == null) {
                maisonRatee = true
                "Pour la maison, je n'ai pas compris « $phrase »."
            } else {
                appli.maison.executer(geste, phrase).also { if (!it.reussi) maisonRatee = true }.message
            }
        }
        // Quand la maison refuse, son compte rendu complète la phrase.
        val message = (if (bilan.sienne && !maisonRatee) listOf(bilan.message) else listOf(bilan.message) + dites)
            .filter { it.isNotBlank() }.joinToString(" ")
        if (message.isEmpty()) return
        // Ce qui touche à la maison ne repart pas : ses noms restent ici.
        if (bilan.maison.isEmpty()) ia.retenir(texte, message)
        bilan.attente?.let { attente = it to SystemClock.elapsedRealtime() }
        val seule = bilan.seule
        val oubli = bilan.oubli
        val panneau = when {
            seule != null -> Panneau.Notee(
                seule.id, seule.titre, seule.prevue, seule.suppositions,
                remarque = bilan.question, question = bilan.question != null,
            )
            oubli != null -> Panneau.Oubli(oubli.id, oubli.titre, message, bilan.defaire)
            bilan.defaire.isNotEmpty() -> Panneau.Compris(message, bilan.defaire, question = bilan.question != null)
            // Dit à voix haute, il n'y a rien à laisser à l'écran.
            auMicro && son(appli).let { sortie(etat.almaParle, it) } == Sortie.VOIX -> null
            else -> Panneau.Reponse(message)
        }
        changer { it.copy(panneau = panneau, bandeau = null) }
        montrerActes(actions, texte, icone, maisonRatee, sienne)
        if (auMicro) repondreAVoix(message, oubli == null)
        apresEcriture()
        if (bilan.datee) apres()
    }

    fun confirmerOubliCompris() {
        val p = etat.panneau as? Panneau.Oubli ?: return
        changer { it.copy(panneau = null) }
        agir {
            cerveau.oublier(p.id)
            appli.rappels.retirer(p.id)
            ia.oublierConversation()
            apresEcriture()
        }
    }

    fun defaireCompris() {
        val defaire = when (val p = etat.panneau) {
            is Panneau.Compris -> p.defaire
            is Panneau.Oubli -> p.defaire
            else -> return
        }
        changer { it.copy(panneau = null) }
        attente = null
        agir {
            executeur.defaire(defaire)
            ia.oublierConversation()
            apresEcriture()
        }
    }

    // Connecteurs

    private fun montrerConnecteurs() = changer {
        it.copy(connecteurs = appli.consultations.lignes(), ville = appli.consultations.ville)
    }

    fun ouvrirConnecteurs() {
        montrerConnecteurs()
        changer { it.copy(ecran = Ecran.Connecteurs, panneau = null, proposes = null, ajout = null, refusAjout = null) }
    }

    fun repondreNouveau(personne: String, oui: Boolean) {
        agir {
            appli.observation.repondreNouveau(personne, oui)
            apresEcriture()
        }
    }

    fun lireAgendaNouveau(oui: Boolean) {
        agir {
            appli.agenda.adopter(etat.agenda.nouveaux.map { it.id }.toSet(), oui)
            lire()
            appli.rappels.replanifier()
        }
    }

    fun essayerRecherche() {
        if (etat.essaiRecherche == EN_RECHERCHE) return
        changer { it.copy(essaiRecherche = EN_RECHERCHE) }
        viewModelScope.launch {
            val resultat = ia.essayerRecherche()
            montrerConnecteurs()
            changer { it.copy(essaiRecherche = resultat) }
        }
    }

    fun basculerConnecteur(nom: String) {
        appli.consultations.basculer(nom)
        montrerConnecteurs()
    }

    fun changerVille(ville: String) {
        appli.consultations.ville = ville.trim()
        changer { it.copy(ville = ville) }
    }

    fun proposerApplis() = changer { it.copy(proposes = appli.consultations.widgets.proposes(), refusAjout = null) }

    /** Le widget est lié : on lit ce qu'il montre, et on le montre avant d'ajouter quoi que ce soit. */
    fun lireWidget(id: Int, titre: String) {
        viewModelScope.launch {
            val texte = withContext(Dispatchers.IO) { masquer(appli.consultations.widgets.lire(id, 4_000)) }
            if (texte.isBlank()) {
                refuserWidget(id, "Le widget de $titre ne montre aucun texte : je ne peux rien en lire.")
            } else {
                changer { it.copy(proposes = null, ajout = AjoutAppli(id, titre, texte)) }
            }
        }
    }

    fun refuserWidget(id: Int, message: String?) {
        appli.consultations.widgets.liberer(id)
        changer { it.copy(proposes = null, ajout = null, refusAjout = message) }
    }

    fun ajouterAppli(phrase: String) {
        val a = etat.ajout ?: return
        appli.consultations.ajouter(a.widget, a.titre, phrase)
        changer { it.copy(ajout = null) }
        montrerConnecteurs()
    }

    fun annulerAjout() {
        etat.ajout?.let { appli.consultations.widgets.liberer(it.widget) }
        changer { it.copy(ajout = null, proposes = null) }
    }

    fun retirerAppli(nom: String) {
        appli.consultations.retirer(nom)
        montrerConnecteurs()
    }

    // Carnet

    private fun carnet(geste: suspend () -> Unit = {}) {
        agir {
            geste()
            val notes = appli.notes.toutes()
            changer { it.copy(notes = notes, nombreNotes = notes.size, oubliCarnet = false) }
        }
    }

    fun ouvrirCarnet() {
        changer { it.copy(ecran = Ecran.Carnet, panneau = null, oubliCarnet = false, bilanImport = appli.importNestor.bilan) }
        carnet()
    }

    fun corrigerNote(id: String, texte: String) = carnet {
        if (texte.isBlank()) appli.notes.effacer(id) else appli.notes.corriger(id, masquer(texte.trim()))
    }

    fun effacerNote(id: String) = carnet { appli.notes.effacer(id) }

    fun demanderOubliCarnet(ouvert: Boolean) = changer { it.copy(oubliCarnet = ouvert) }

    fun effacerCarnet() = carnet {
        appli.notes.toutEffacer()
        changer { it.copy(bilanImport = null) }
    }

    // La mémoire de Nestor, en lecture seule

    /** Les lignes rassemblées : jamais gardées ailleurs qu'en mémoire vive. */
    private val aImporter = LinkedHashSet<String>()
    private var essaisPhrase = 0

    private fun importer(change: (VueImport) -> VueImport) = changer { it.copy(import = change(it.import)) }

    /** La relecture s'écrit à chaque geste : un retour ou un arrêt de l'appli ne la perd pas. */
    private fun garderBrouillon() {
        val i = etat.import
        runCatching { appli.brouillonImport.ecrire(Relecture(aImporter.toList(), i.propositions, i.texte)) }
            .onFailure { e ->
                Log.e("import", e.javaClass.simpleName)
                importer { it.copy(message = "Je n'arrive pas à mettre le brouillon à l'abri.") }
            }
    }

    fun ouvrirImport() {
        // Un envoi en cours garde ce qu'il a.
        if (etat.import.travaille) return changer { it.copy(ecran = Ecran.Import) }
        val garde = appli.brouillonImport.lire()
        aImporter.clear()
        aImporter += garde?.lignes.orEmpty()
        val propositions = garde?.propositions.orEmpty()
        val cout = if (aImporter.isEmpty()) 0L else ia.coutImport(demandesImport(aImporter.toList(), LocalDate.now().toString()))
        changer {
            it.copy(
                ecran = Ecran.Import,
                import = VueImport(
                    lignes = aImporter.size, cout = cout, propositions = propositions,
                    reprise = propositions.isNotEmpty(), texte = garde?.texte.orEmpty(),
                ),
            )
        }
    }

    fun continuerImport() = importer { it.copy(reprise = false) }

    fun recommencerImport() {
        aImporter.clear()
        appli.brouillonImport.effacer()
        importer { VueImport() }
    }

    fun saisirImport(texte: String) {
        importer { it.copy(texte = texte) }
        garderBrouillon()
    }

    /** [groupe] nul : tout. */
    fun cocherImport(groupe: String?, oui: Boolean) {
        importer { i ->
            i.copy(propositions = i.propositions.map { if (groupe == null || it.groupe == groupe) it.copy(gardee = oui) else it })
        }
        garderBrouillon()
    }

    fun finirImportPlusTard() {
        importer { it.copy(quitter = false) }
        changer { it.copy(ecran = Ecran.Carnet) }
        ouvrirCarnet()
    }

    fun abandonnerImport() {
        recommencerImport()
        ouvrirCarnet()
    }

    /** Les secrets restent, comme ce qui est déjà dans l'agenda ou les choses d'Alma. */
    private suspend fun rassembler(lignes: List<String>) {
        val connus = (ia.ouvertes().map { it.titre } + etat.rdv.map { it.titre }).map(::net).toSet()
        val neuves = lignes.flatMap { it.lines() }.map { it.trim() }.filter {
            it.isNotEmpty() && masquer(it) == it && net(it.removePrefix("En cours : ").substringBefore(" (pour le ").substringBefore(" ; ")) !in connus
        }
        aImporter += neuves
        val demandes = demandesImport(aImporter.toList(), LocalDate.now().toString())
        val cout = ia.coutImport(demandes)
        importer {
            it.copy(
                lignes = aImporter.size, cout = cout, travaille = false,
                message = if (neuves.isEmpty()) "Rien à reprendre là-dedans." else "${neuves.size} lignes ajoutées.",
            )
        }
        garderBrouillon()
    }

    private fun source(lire: suspend () -> List<String>?, refus: String) {
        if (etat.import.travaille) return
        importer { it.copy(travaille = true, message = null) }
        viewModelScope.launch {
            val lues = try {
                withContext(Dispatchers.IO) { lire() }
            } catch (e: MauvaisePhrase) {
                essaisPhrase++
                importer { it.copy(travaille = false, message = "Ce n'est pas la bonne phrase.") }
                return@launch
            } catch (e: TropDEssais) {
                importer { it.copy(travaille = false, message = "Trop d'essais : réessaie dans une heure.") }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("import", e.javaClass.simpleName)
                null
            }
            if (lues == null) importer { it.copy(travaille = false, message = refus) } else rassembler(lues)
        }
    }

    fun lireMemoireNestor(phrase: CharArray) {
        if (essaisPhrase >= 3) {
            importer { it.copy(message = "Trois essais : attends une minute.") }
            viewModelScope.launch {
                delay(60_000)
                essaisPhrase = 0
            }
            return phrase.fill(' ')
        }
        source({
            val appel = { corps: String -> posterMemoire(corps, CLE_NESTOR) }
            lireMemoire(ouvrirMemoire(phrase, appel), appel)
        }, "La mémoire ne répond pas. Vérifie le réseau.")
    }

    private fun lireFichier(adresse: Uri): String = appli.contentResolver.openInputStream(adresse)!!.use {
        val sortie = ByteArrayOutputStream()
        val tampon = ByteArray(8_192)
        while (true) {
            val n = it.read(tampon)
            if (n < 0) break
            sortie.write(tampon, 0, n)
            require(sortie.size() <= FICHIER_MAX)
        }
        sortie.toString("UTF-8")
    }

    fun sauvegardeNestor(adresse: Uri) =
        source({ lireSauvegardeNestor(lireFichier(adresse)) }, "Ce n'est pas une sauvegarde de Nestor.")

    fun fichierTexte(adresse: Uri) = source({ lireFichier(adresse).lines() }, "Je n'arrive pas à lire ce fichier.")

    fun ajouterTexte(texte: String) {
        importer { it.copy(texte = "") }
        source({ texte.lines() }, "")
    }

    fun condenser() {
        if (etat.import.travaille || aImporter.isEmpty()) return
        importer { it.copy(travaille = true, message = null) }
        viewModelScope.launch {
            val (notes, refus) = ia.condenser(demandesImport(aImporter.toList(), LocalDate.now().toString()))
            importer {
                it.copy(
                    travaille = false, message = refus,
                    propositions = notes.filter { n -> masquer(n.texte) == n.texte }
                        .sortedBy { n -> GROUPES.indexOf(n.groupe) }.map { n -> Proposee(n.groupe, n.texte, n.date) },
                )
            }
            garderBrouillon()
            changer { it.copy(cerveau = ia.reglage()) }
        }
    }

    fun retoucher(rang: Int, proposee: Proposee?) {
        importer {
            val liste = it.propositions.toMutableList()
            if (rang in liste.indices) {
                if (proposee == null) liste.removeAt(rang) else liste[rang] = proposee
            }
            it.copy(propositions = liste)
        }
        garderBrouillon()
    }

    /** Rien n'entre avant ce geste. Ce qui porte une date à venir devient un rappel ordinaire. */
    fun garderImport() {
        val propositions = etat.import.propositions
        if (etat.import.travaille || propositions.none { it.gardee && it.texte.isNotBlank() }) return
        importer { it.copy(travaille = true, quitter = false, message = null) }
        agir {
            try {
                val bilan = appli.importNestor.garder(propositions)
                if (bilan.restent.isEmpty()) {
                    aImporter.clear()
                    appli.brouillonImport.effacer()
                    changer { it.copy(ecran = Ecran.Carnet, import = VueImport(), bilanImport = bilan.phrase) }
                } else {
                    importer {
                        it.copy(
                            propositions = bilan.restent,
                            message = "${bilan.phrase} ${bilan.restent.size} n'ont pas pu être écrites : réessaie.",
                        )
                    }
                    garderBrouillon()
                }
                apresEcriture()
                val notes = appli.notes.toutes()
                changer { it.copy(notes = notes, nombreNotes = notes.size) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("import", e.javaClass.simpleName)
                importer { it.copy(message = "Je n'ai pas pu les garder (${e.javaClass.simpleName}). Rien n'est perdu.") }
            } finally {
                importer { it.copy(travaille = false) }
            }
        }
    }

    fun retirerNestor() = carnet {
        appli.notes.toutEffacer(DE_NESTOR)
        for (id in appli.importNestor.datees) {
            runCatching { appli.organiseur.oublier(id) }
            appli.rappels.retirer(id)
        }
        appli.importNestor.oublier()
        changer { it.copy(bilanImport = null) }
        apresEcriture()
    }

    // Réglages du cerveau

    fun ouvrirCerveau() {
        changer { it.copy(ecran = Ecran.Cerveau, panneau = null, essaiCle = null, cerveau = ia.reglage()) }
    }

    fun accepterNouveautes() {
        ia.accepter()
        changer {
            it.copy(cerveau = ia.reglage(), ecran = if (it.ecran == Ecran.Nouveautes) Ecran.Accueil else it.ecran)
        }
    }

    fun ouvrirCePart() = changer { it.copy(ecran = Ecran.CePart, envoi = ia.dernierEnvoi) }

    fun enregistrerCle(saisie: String) {
        val bonne = try {
            ia.enregistrer(saisie)
        } catch (e: Exception) {
            Log.e("cerveau", e.javaClass.simpleName)
            false
        }
        changer { it.copy(cerveau = ia.reglage(), essaiCle = if (bonne) null else "Cette clé n'a pas la bonne forme.") }
        if (bonne) essayerCle()
    }

    fun essayerCle() {
        changer { it.copy(essaiCle = "J'essaie…") }
        viewModelScope.launch {
            val resultat = ia.essayer()
            changer { it.copy(essaiCle = resultat, cerveau = ia.reglage()) }
        }
    }

    fun retirerCle() {
        ia.retirer()
        attente = null
        changer { it.copy(cerveau = ia.reglage(), essaiCle = null, envoi = null) }
    }

    /** [donnee] : le texte vient d'un message reçu. */
    fun noterChose(
        texte: String,
        remarque: String? = null,
        donnee: Boolean = false,
        auMicro: Boolean = (etat.panneau as? Panneau.Demande)?.micro == true,
        apres: () -> Unit,
    ) {
        if (enTrainDeNoter) return
        enTrainDeNoter = true
        var ecrit = false
        // La saisie reste là tant que ce n'est pas écrit : un échec ne perd pas la phrase.
        agir {
            val maintenant = System.currentTimeMillis()
            val a = analyser(texte, maintenant, ZoneId.systemDefault())
            val id = cerveau.noter(a.titre, a.prevue)
            ecrit = true
            if (donnee) marquerRecue(id)
            changer { it.copy(panneau = Panneau.Notee(id, a.titre, a.prevue, a.suppositions, remarque = remarque)) }
            val dit = phraseNotee(a.titre, a.prevue, maintenant, ZoneId.systemDefault(), a.suppositions, remarque)
            reagir(dessin = dessin(a.titre, recue = donnee))
            if (!donnee) ia.retenir(texte, dit)
            if (auMicro) dire(dit)
            apresEcriture()
            if (a.prevue != null) apres()
        }.invokeOnCompletion {
            enTrainDeNoter = false
            // Une phrase dite n'avait pas de saisie : on la lui donne plutôt que de la perdre.
            if (!ecrit && etat.panneau !is Panneau.Saisie) changer { it.copy(panneau = Panneau.Saisie(texte)) }
        }
    }

    fun annulerNote() {
        val p = etat.panneau as? Panneau.Notee ?: return
        changer { it.copy(panneau = null) }
        if (attente?.first == p.id) attente = null
        agir {
            cerveau.oublier(p.id)
            appli.rappels.retirer(p.id)
            ia.oublierConversation()
            apresEcriture()
        }
    }

    fun corrigerDate(choix: ChoixDate, instant: Long? = instantDe(choix, etat.maintenant, etat.zone)) {
        val p = etat.panneau as? Panneau.Notee ?: return
        if (choix == ChoixDate.SANS_DATE) {
            agir {
                // Retirer une date, c'est noter à nouveau : le cerveau ne « déplanifie » pas.
                val recue = p.id in recues
                cerveau.oublier(p.id)
                appli.rappels.retirer(p.id)
                val id = cerveau.noter(p.titre, null)
                if (recue) marquerRecue(id)
                changer { it.copy(panneau = Panneau.Notee(id, p.titre, null)) }
                apresEcriture()
            }
        } else if (instant != null) {
            changer { it.copy(panneau = p.copy(prevue = instant, suppositions = emptySet(), dateOuverte = false)) }
            reagirPour(p.id, p.titre)
            agir {
                cerveau.planifier(p.id, instant)
                appli.rappels.retirer(p.id)
                apresEcriture()
            }
        }
    }

    private fun chose(): Chose? = (etat.panneau as? Panneau.UneChose)?.chose

    private fun surLaChose(message: String?, apres: (Chose) -> Unit = {}, acte: suspend (String) -> Unit) {
        val c = chose() ?: return
        changer { it.copy(panneau = null) }
        agir {
            acte(c.id)
            apres(c)
            appli.rappels.retirer(c.id)
            apresEcriture()
            if (message != null) montrer(Bandeau(message, annuler = c.id))
        }
    }

    fun fait() = surLaChose("Fait", { reagir(Humeur.CONTENTE) }) { cerveau.faire(it) }

    fun abandonner() = surLaChose("Abandonné") { cerveau.abandonner(it) }

    fun oublier() = surLaChose(null) { cerveau.oublier(it) }

    fun reporter(instant: Long, raison: String?) =
        surLaChose(null, { reagirPour(it.id, it.titre) }) { cerveau.reporter(it, instant, raison) }

    fun annuler(id: String) {
        val avant = etat.bandeau?.retablir
        changer { it.copy(bandeau = null) }
        agir {
            if (avant == null) cerveau.rouvrir(id) else cerveau.planifier(id, avant)
            appli.rappels.retirer(id)
            apresEcriture()
        }
    }

    /** Glisser une ligne de « Ma journée ». */
    fun glisser(chose: Chose, fait: Boolean) {
        val avant = chose.prevue
        val vers = instantDe(ChoixDate.DEMAIN, System.currentTimeMillis(), ZoneId.systemDefault()) ?: return
        // Sans date, un report ne pourrait pas s'annuler.
        if (!fait && avant == null) return
        agir {
            if (fait) cerveau.faire(chose.id) else cerveau.reporter(chose.id, vers, null)
            appli.rappels.retirer(chose.id)
            apresEcriture()
            if (fait) reagir(Humeur.CONTENTE) else reagirPour(chose.id, chose.titre)
            montrer(
                if (fait) Bandeau("Fait", annuler = chose.id)
                else Bandeau("Reporté à demain", annuler = chose.id, retablir = avant),
            )
        }
    }

    fun basculerGroupe(cle: String) = changer {
        it.copy(groupesOuverts = if (cle in it.groupesOuverts) it.groupesOuverts - cle else it.groupesOuverts + cle)
    }

    // Écoute

    /** Le niveau de la voix, à part : il change trop vite pour l'état de l'écran. */
    var niveauVoix by mutableFloatStateOf(0f)
        private set

    private var ecoute: Ecoute? = null
    private var battement: Job? = null

    /** [apres] : une chose datée vient d'être notée. [repli] : le micro n'a pas pu écouter. */
    fun ecouter(apres: () -> Unit, repli: () -> Unit, relance: Boolean = false) {
        if (ecoute?.active == true || etat.ecoute != null) return
        if (!relance) relances = 0
        ecouteurs = apres to repli
        // Le micro n'est jamais ouvert pendant qu'elle parle.
        taire()
        effacement?.cancel()
        changer { it.copy(panneau = null, bandeau = null) }
        preparerVoix()
        viewModelScope.launch { runCatching { ia.prechauffer() } }
        // Après un court silence, on demande déjà ; rien ne s'exécute avant la fin.
        fun certain(mots: String) = trier(
            mots, heureAttendue() != null, permis(), System.currentTimeMillis(), ZoneId.systemDefault(),
        ) !is Tri.AComprendre || etat.page != null && demandeAOuvrir(mots)
        val avance = Anticipation<EnRoute>(
            partir = { mots ->
                if (certain(mots) || !ia.disponible()) null else demander(mots)
            },
            abandonner = { it.abandonner() },
        )
        anticipation?.annuler()
        anticipation = avance
        val nouvelle = Ecoute(
            fabrique = { surAppareil -> ReconnaisseurAndroid(appli, surAppareil) },
            horloge = SystemClock::elapsedRealtime,
            surAppareil = etat.voixSurAppareil,
            change = { vue ->
                if (vue != null && !vue.analyse) avance.entendre(vue.mots, SystemClock.elapsedRealtime())
                changer { it.copy(ecoute = vue) }
            },
            niveau = { niveauVoix = it },
            fini = { texte ->
                temps = ecoute?.let { Temps(it.dernierMotA) }
                val prete = avance.conclure(texte.trim())
                viewModelScope.launch {
                    changer { it.copy(ecoute = null) }
                    traiter(texte.trim(), false, true, apres, prete)
                }
            },
            echec = { souci ->
                avance.annuler()
                // Micro rouvert après une question : le silence ne se commente pas.
                if (relance) return@Ecoute
                if (souci == Souci.RIEN) {
                    reagir(Humeur.DESOLEE)
                    montrer(Bandeau("Je n'ai rien entendu."))
                } else {
                    repli()
                }
            },
            sansAppareil = { changer { it.copy(voixSurAppareil = false) } },
            comprise = { mots -> avance.pour(mots)?.comprise() ?: certain(mots) },
            coupee = { mots -> avance.pour(mots)?.coupee() },
            attendue = { mots -> avance.pour(mots)?.let { it.coupee() != true } == true },
        )
        ecoute = nouvelle
        nouvelle.commencer()
        battement?.cancel()
        battement = viewModelScope.launch {
            while (nouvelle.active) {
                delay(100)
                nouvelle.battre()
            }
        }
    }

    fun validerEcoute() {
        ecoute?.valider()
    }

    /** [garder] : l'écran s'est caché, ce qui a été dit reste en saisie. */
    fun arreterEcoute(garder: Boolean) {
        val mots = ecoute?.takeIf { it.active }?.annuler() ?: return
        anticipation?.annuler()
        if (garder && mots.isNotBlank()) changer { it.copy(panneau = Panneau.Saisie(mots)) }
    }

    private fun expliquer(cle: String, constat: Boolean) = agir {
        val contenu = cerveau.pourquoi(cle)
        changer { it.copy(panneau = null, ecran = Ecran.Explication(cle, constat, contenu, it.ecran)) }
        if (constat && contenu != null) cerveau.noterMontre(cle)
    }

    fun pourquoiChose() {
        chose()?.let { expliquer(it.id, constat = false) }
    }

    fun pourquoiConstat(cle: String) {
        expliquer(cle, constat = true)
    }

    fun constatAffiche(cle: String) {
        agir { cerveau.noterMontre(cle) }
    }

    fun juger(cle: String, jugement: Jugement) {
        agir {
            val message = cerveau.juger(cle, jugement)
            changer { it.copy(ecran = Ecran.LesFlux) }
            lire()
            if (message != null) montrer(Bandeau(message))
        }
    }

    fun repondre(question: String, choix: String) {
        agir {
            cerveau.repondre(question, choix)
            apresEcriture()
        }
    }

    fun reprendreSens(id: String) {
        agir {
            cerveau.reprendreSens(id)
            lire()
        }
    }

    // Messages et colis

    fun ouvrirObservation() {
        appli.observation.alerteDite()
        changer { it.copy(ecran = Ecran.Observation, panneau = null, oubliMessages = false, alerteSource = null) }
        rafraichir()
    }

    private fun observer(acte: suspend ConnecteurObservation.() -> Unit) {
        agir {
            appli.observation.acte()
            lire()
            appli.rappels.replanifier()
        }
    }

    fun activerNotifications(oui: Boolean) = observer { activerNotifications(oui) }

    fun cocherAppli(paquet: String, oui: Boolean) = observer { cocher(paquet, oui) }

    fun activerAppels(oui: Boolean) = observer { activerAppels(oui) }

    fun activerSms(oui: Boolean) = observer { activerSms(oui) }

    fun conserver(jours: Int) = observer { conserver(jours) }

    fun importante(personne: String, oui: Boolean) = observer { importante(personne, oui) }

    fun oublierPersonne(personne: String) = observer { oublierPersonne(personne) }

    fun toutOublierMessages() {
        changer { it.copy(oubliMessages = false) }
        agir {
            appli.observation.toutOublier()
            appli.organisation.oublierMessages()
            lire()
            appli.rappels.replanifier()
            montrer(Bandeau("Messages et colis oubliés."))
        }
    }

    fun colisClos(id: String) {
        changer { it.copy(panneau = null) }
        appli.rappels.retirer(id)
        observer { cloreColis(id) }
        reagir(Humeur.CONTENTE)
    }

    fun clore(attente: Attente) {
        observer { clore(attente) }
        reagir(Humeur.CONTENTE)
    }

    // Sauvegarde et restauration, hors de la file des gestes : un fournisseur lent ne bloque rien.

    private fun infoSauvegarde() = changer { it.copy(sauvegarde = sauvegardes.info()) }

    private fun saisirPhrase(but: But) = changer {
        it.copy(ecran = Ecran.Phrase(but, it.ecran.origine()), panneau = null, bandeau = null)
    }

    fun configurerSauvegarde() = saisirPhrase(But.CONFIGURER)

    fun changerPhrase() = saisirPhrase(But.CHANGER)

    fun sauvegarder() {
        if (etat.sauvegardeEnCours) return
        changer { it.copy(sauvegardeEnCours = true) }
        viewModelScope.launch {
            runCatching { sauvegardes.sauvegarder(forcer = true) }
                .onFailure { montrer(Bandeau("Ça n'a pas marché. Réessaie.")) }
            changer { it.copy(sauvegardeEnCours = false, sauvegarde = sauvegardes.info()) }
        }
    }

    fun ecarterInvitation() {
        sauvegardes.ecarterInvitation()
        infoSauvegarde()
    }

    fun destinationDemandee() = changer { it.copy(choisirDestination = false) }

    fun destinationChoisie(adresse: Uri) {
        val resolveur = appli.contentResolver
        val droits = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolveur.takePersistableUriPermission(adresse, droits)
        } catch (e: SecurityException) {
            sauvegardes.refuserAcces()
            changer { it.copy(ecran = Ecran.Reglages, sauvegarde = sauvegardes.info()) }
            return
        }
        viewModelScope.launch {
            val ancienne = sauvegardes.destination
            sauvegardes.adopter(adresse.toString())
            if (ancienne != null && ancienne != adresse.toString()) {
                runCatching { resolveur.releasePersistableUriPermission(Uri.parse(ancienne), droits) }
            }
            planifierSauvegarde(appli, sauvegardes.configuree)
            infoSauvegarde()
            sauvegarder()
        }
    }

    fun fichierChoisi(adresse: Uri) {
        val depuis = etat.ecran.origine()
        viewModelScope.launch {
            val refus = try {
                aRestaurer = withContext(Dispatchers.IO) {
                    DocumentAndroid(appli.contentResolver, adresse).lire().also { Paquet.examiner(it) }
                }
                null
            } catch (e: SauvegardeRefusee) {
                e.message
            } catch (e: Exception) {
                "Je n'arrive pas à lire ce fichier."
            }
            changer {
                val suite = if (refus == null) Ecran.Phrase(But.OUVRIR, depuis) else Ecran.Refus(refus, depuis)
                it.copy(ecran = suite, panneau = null, bandeau = null)
            }
        }
    }

    fun validerPhrase(phrase: String) {
        val ecran = etat.ecran as? Ecran.Phrase ?: return
        if (ecran.travaille) return
        val enCours = ecran.copy(erreur = null, travaille = true)
        changer { it.copy(ecran = enCours) }
        viewModelScope.launch {
            val suite = try {
                if (ecran.but == But.OUVRIR) {
                    val octets = checkNotNull(aRestaurer)
                    Ecran.Resume(sauvegardes.ouvrirSauvegarde(octets, phrase), ecran.depuis)
                } else {
                    sauvegardes.choisirPhrase(phrase)
                    ecran.depuis
                }
            } catch (e: SauvegardeRefusee.PhraseFausse) {
                ecran.copy(erreur = e.message, travaille = false)
            } catch (e: SauvegardeRefusee) {
                Ecran.Refus(e.message.orEmpty(), ecran.depuis)
            } catch (e: Exception) {
                ecran.copy(erreur = "Ça n'a pas marché. Réessaie.", travaille = false)
            }
            // La personne est partie entre-temps : on n'y revient pas.
            if (etat.ecran != enCours) return@launch
            changer { it.copy(ecran = suite) }
            if (suite == ecran.depuis) {
                infoSauvegarde()
                if (ecran.but == But.CONFIGURER) changer { it.copy(choisirDestination = true) } else sauvegarder()
            }
        }
    }

    fun confirmerRestauration() {
        val ecran = etat.ecran as? Ecran.Resume ?: return
        if (ecran.travaille) return
        changer { it.copy(ecran = ecran.copy(travaille = true)) }
        viewModelScope.launch { remplacer("Restauré. Pense à reconfigurer la sauvegarde.", ecran.depuis) {} }
    }

    fun revenirEnArriere() {
        viewModelScope.launch {
            remplacer("Tu es revenu à tes données d'avant.", etat.ecran) { sauvegardes.ouvrirAvant() }
        }
    }

    private suspend fun remplacer(message: String, depuis: Ecran, preparer: suspend () -> Unit) {
        try {
            preparer()
            sauvegardes.restaurer()
        } catch (e: Exception) {
            Log.e("restauration", e.javaClass.simpleName)
            val refus = "La restauration n'a pas abouti. Ferme puis rouvre l'application."
            changer { it.copy(ecran = Ecran.Refus(refus, depuis)) }
            return
        }
        aRestaurer = null
        // Si les suites échouent, elles seront refaites à la prochaine ouverture.
        runCatching { appli.apresRestauration() }
        changer { it.copy(ecran = Ecran.Accueil, panneau = null, erreur = null, pret = false) }
        agir {
            lire()
            montrer(Bandeau(message))
        }
    }
}
