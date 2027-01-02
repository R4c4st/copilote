package fr.rc4st.assistant.ui

import fr.rc4st.assistant.organisation.AVerifier
import fr.rc4st.assistant.organisation.Filtre
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.Reglages
import fr.rc4st.assistant.organisation.VueLecture
import fr.rc4st.assistant.organisation.VueTiroir
import fr.rc4st.assistant.agenda.EtatAgenda
import fr.rc4st.assistant.carnet.Note
import fr.rc4st.assistant.consultation.LigneConnecteur
import fr.rc4st.assistant.consultation.WidgetPropose
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.intelligence.Defaire
import fr.rc4st.assistant.intelligence.ReglageCerveau
import fr.rc4st.assistant.maison.CompteRendu
import fr.rc4st.assistant.modeles.Action
import fr.rc4st.assistant.maison.ReglageMaison
import fr.rc4st.assistant.maison.VueMaison
import fr.rc4st.assistant.observation.Attente
import fr.rc4st.assistant.observation.ColisVu
import fr.rc4st.assistant.observation.ReglageObservation
import fr.rc4st.assistant.observation.Vue
import fr.rc4st.assistant.prise.Choix
import fr.rc4st.assistant.prise.GesteMaison
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.prise.SensCoupe
import fr.rc4st.assistant.modeles.Page
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.sauvegarde.Apercu
import fr.rc4st.assistant.sauvegarde.InfoSauvegarde
import fr.rc4st.assistant.voix.VueEstelle
import fr.rc4st.assistant.voix.VueVoix
import java.time.ZoneId

sealed interface Ecran {
    data object Accueil : Ecran

    data object LesFlux : Ecran

    data object Reglages : Ecran

    /** La clé de l'intelligence, la dépense et les temps. Jamais capturable. */
    data object Cerveau : Ecran

    /** Le dernier envoi, en clair. */
    data object CePart : Ecran

    /** Ce qu'Alma peut consulter. */
    data object Connecteurs : Ecran

    /** Ce qu'Alma retient. */
    data object Carnet : Ecran

    /** Faire venir la mémoire de Nestor. */
    data object Import : Ecran

    /** Montré une fois : ce que la 0.9 envoie en plus. */
    data object Nouveautes : Ecran

    /** Les sources des messages et des colis. */
    data object Observation : Ecran

    /** Le connecteur « Organisation ». */
    data object Organisation : Ecran

    /** Le panneau de la maison. */
    data object Maison : Ecran

    /** Adresses, jeton et appareils permis. [formulaire] : on ressaisit les adresses et le jeton. */
    data class ReglagesMaison(val formulaire: Boolean = false) : Ecran

    /** Où écrire, et quoi montrer. [branche] : on modifie un réglage déjà actif. */
    data class Agendas(
        val agendas: List<AgendaDuTelephone>,
        val cible: String?,
        val lus: Set<String>,
        val branche: Boolean = false,
    ) : Ecran

    data class Phrase(val but: But, val depuis: Ecran, val erreur: String? = null, val travaille: Boolean = false) : Ecran

    /** Ce que contient la sauvegarde, avant de remplacer quoi que ce soit. */
    data class Resume(val apercu: Apercu, val depuis: Ecran, val travaille: Boolean = false) : Ecran

    data class Refus(val message: String, val depuis: Ecran) : Ecran

    /** [constat] : on peut le juger. [depuis] : l'écran où revenir. */
    data class Explication(val cle: String, val constat: Boolean, val contenu: Pourquoi?, val depuis: Ecran) : Ecran
}

enum class But { CONFIGURER, CHANGER, OUVRIR }

/** L'écran d'où l'on est entré dans la sauvegarde ou la restauration. */
fun Ecran.origine(): Ecran = when (this) {
    is Ecran.Phrase -> depuis
    is Ecran.Resume -> depuis
    is Ecran.Refus -> depuis
    else -> this
}

sealed interface Panneau {
    /** [donnee] : le texte vient d'un message reçu. Il se note, il ne commande rien. */
    data class Saisie(val texte: String = "", val donnee: Boolean = false) : Panneau

    data class Colis(val colis: ColisVu) : Panneau

    data class Notee(
        val id: String,
        val titre: String,
        val prevue: Long?,
        val suppositions: Set<Supposition> = emptySet(),
        val dateOuverte: Boolean = false,
        val remarque: String? = null,
        /** Alma l'a dit à voix haute : la phrase ne s'écrit pas. */
        val tue: Boolean = false,
        /** Elle attend une réponse : toucher le visage rouvre le micro. */
        val question: Boolean = false,
    ) : Panneau

    /** Plusieurs choses faites d'une phrase, ou une chose changée. */
    data class Compris(
        val message: String,
        val defaire: List<Defaire>,
        val tue: Boolean = false,
        val question: Boolean = false,
    ) : Panneau

    /** Une réponse ou une question, sans rien à défaire. */
    data class Reponse(val message: String, val tue: Boolean = false) : Panneau

    /** Rien ne s'efface sans un oui. [defaire] : le reste de la même phrase. */
    data class Oubli(
        val id: String,
        val titre: String,
        val message: String,
        val defaire: List<Defaire> = emptyList(),
        val tue: Boolean = false,
    ) : Panneau

    /** [phrase] peut être notée ; [choix] : ce que je pourrais faire. */
    data class Demande(
        val phrase: String,
        val message: String,
        val choix: List<Choix>,
        /** La phrase a été dite au micro. */
        val micro: Boolean = false,
        /** Ce qu'Alma en dit, et si c'est à voix haute. */
        val dit: String? = null,
        val tue: Boolean = false,
    ) : Panneau

    /** Après un texte venu de l'extérieur, [actions] attendent un oui. */
    data class Confirmer(
        val message: String,
        val lignes: List<String>,
        val actions: List<Action>,
        val phrase: String,
        val tue: Boolean = false,
    ) : Panneau

    /** Le compte rendu de la maison. */
    data class Maison(val compte: CompteRendu, val dit: String? = null, val tue: Boolean = false) : Panneau

    /** [explication] : la clé pour « Pourquoi ? ». [ouvrir] : proposer l'Horloge. */
    data class Horloge(
        val titre: String,
        val detail: String,
        val minuteur: Boolean,
        val ouvrir: Boolean,
        val explication: String?,
        val dit: String? = null,
        val tue: Boolean = false,
    ) : Panneau

    /** Le détail complet d'un rendez-vous qu'aucune appli ne sait montrer. */
    data class Rdv(val rdv: RendezVous) : Panneau

    data class UneChose(val chose: Chose, val report: Boolean = false, val confirmerOubli: Boolean = false) : Panneau
}

/** La petite barre du bas : un message, et « Annuler » si [annuler] désigne une chose. */
data class Bandeau(
    val message: String,
    val annuler: String? = null,
    /** Avec [annuler] : annuler un report, c'est remettre cette date. */
    val retablir: Long? = null,
    /** Un compte rendu de la maison : à expliquer, ou à défaire. */
    val pourquoi: String? = null,
    val defaire: String? = null,
    val dit: String? = null,
    val tue: Boolean = false,
    /** « Annuler » défait le dernier geste du panneau. */
    val organisation: Boolean = false,
)

data class EtatUi(
    val maintenant: Long,
    val zone: ZoneId,
    val ecran: Ecran = Ecran.Accueil,
    val panneau: Panneau? = null,
    /** La page qu'elle propose d'ouvrir. */
    val page: Page? = null,
    /** Elle dit qu'elle regarde : elle réfléchit encore. */
    val patiente: Boolean = false,
    val flux: Flux = Flux(),
    val rappels: List<Rappel> = emptyList(),
    val pret: Boolean = false,
    val erreur: String? = null,
    val verrouille: Boolean = false,
    val verrouActif: Boolean = true,
    val verrouPossible: Boolean = true,
    val dicteePossible: Boolean = false,
    val notificationsCoupees: Boolean = false,
    val sensCoupes: List<SensCoupe> = emptyList(),
    val bandeau: Bandeau? = null,
    val sauvegarde: InfoSauvegarde = InfoSauvegarde(),
    val sauvegardeEnCours: Boolean = false,
    /** Demande à l'activité d'ouvrir le sélecteur de destination. */
    val choisirDestination: Boolean = false,
    val version: String = "",
    val agenda: EtatAgenda = EtatAgenda(),
    /** Les rendez-vous à venir des agendas lus. */
    val rdv: List<RendezVous> = emptyList(),
    val agendaRefuse: Boolean = false,
    /** On demande quoi faire des entrées créées. */
    val debranchement: Boolean = false,
    val maison: ReglageMaison = ReglageMaison(),
    val vueMaison: VueMaison = VueMaison(),
    /** La connexion à la maison est en cours. */
    val connexion: Boolean = false,
    val refusMaison: String? = null,
    /** On demande de confirmer « Oublier cette maison ». */
    val oubliMaison: Boolean = false,
    /** Ce que le journal sait des colis et des messages. */
    val vue: Vue = Vue(),
    val observation: ReglageObservation = ReglageObservation(),
    /** Une source devenue muette ou inaccessible, à dire une fois. */
    val alerteSource: String? = null,
    /** On demande de confirmer « Tout oublier des messages ». */
    val oubliMessages: Boolean = false,
    /** Le micro est ouvert, ou ce qu'il a entendu se range. */
    val ecoute: VueEcoute? = null,
    val voixSurAppareil: Boolean = true,
    /** Les rubriques dépliées des réglages. */
    val groupesOuverts: Set<String> = emptySet(),
    /** Une demande à la maison est en cours. */
    val occupe: Boolean = false,
    /** Ce qui vient d'arriver : son visage le montre, une fois. */
    val reaction: Reaction? = null,
    /** Ce qu'Alma est en train de dire. */
    val voix: VueVoix? = null,
    /** Réglage « Alma parle ». */
    val almaParle: Boolean = true,
    /** Une chose vient d'arriver à l'heure. */
    val previent: Boolean = false,
    val dort: Boolean = false,
    val cerveau: ReglageCerveau = ReglageCerveau(),
    /** Ce que « Essayer » ou « Enregistrer » ont donné. */
    val essaiCle: String? = null,
    /** Le dernier envoi à l'intelligence, pour « Ce qui part ». */
    val envoi: String? = null,
    /** Réglage « Autoriser les captures d'écran », le verrou restant. */
    val captures: Boolean = false,
    val estelle: VueEstelle = VueEstelle(),
    val connecteurs: List<LigneConnecteur> = emptyList(),
    /** Ce que le dernier import a fait entrer. */
    val bilanImport: String? = null,
    /** Nul tant qu'on ne l'a pas compté. */
    val nombreNotes: Int? = null,
    /** Ce qu'a donné « Essayer » la recherche. */
    val essaiRecherche: String? = null,
    /** Le lieu habituel, quand la personne le donne. */
    val ville: String = "",
    /** Les widgets qu'on peut ajouter, pendant qu'on choisit. */
    val proposes: List<WidgetPropose>? = null,
    val ajout: AjoutAppli? = null,
    val refusAjout: String? = null,
    val notes: List<Note> = emptyList(),
    /** On demande de confirmer « Tout effacer ». */
    val oubliCarnet: Boolean = false,
    val import: VueImport = VueImport(),
    /** Ce que montre le panneau du bas. */
    val tiroir: VueTiroir = VueTiroir(),
    val tiroirOuvert: Boolean = false,
    val filtre: Filtre = Filtre.JOUR,
    /** Les réglages de l'organiseur et ce que coûtent les messages. */
    val lecture: VueLecture = VueLecture(),
    /** La suite d'une recherche tourne. */
    val recherche: Boolean = false,
) {
    /** Aucun agenda où l'organiseur puisse écrire. */
    val agendaAChoisir get() = !agenda.actif || agenda.lectureSeule || agenda.cible == null
}

/** Une note proposée à la relecture. */
data class Proposee(val groupe: String, val texte: String, val date: String = "", val gardee: Boolean = true)

/** L'import, des sources à la relecture. Les textes lus ne sont pas dans l'état de l'écran. */
data class VueImport(
    /** Un brouillon retrouvé : continuer ou recommencer. */
    val reprise: Boolean = false,
    /** Le retour demande quoi faire. */
    val quitter: Boolean = false,
    /** Le texte en train d'être tapé. */
    val texte: String = "",
    /** Le nombre de lignes rassemblées. */
    val lignes: Int = 0,
    /** Ce que l'envoi peut coûter au plus, en micro-dollars. */
    val cout: Long = 0,
    val travaille: Boolean = false,
    val message: String? = null,
    val propositions: List<Proposee> = emptyList(),
)

/** Un widget lu, montré avant d'être ajouté. */
data class AjoutAppli(val widget: Int, val titre: String, val texte: String)

/** Tout ce que l'écran sait demander. */
interface Gestes {
    fun annulerRecherche() {}
    fun activerAppels(oui: Boolean) {}
    fun ouvrirTiroir(oui: Boolean) {}
    fun filtrer(filtre: Filtre) {}
    fun organiser(geste: Geste, message: String) {}
    fun supprimerRendezVous(evenement: String) {}
    fun nePlusLire(proposition: AVerifier) {}
    fun annulerOrganisation() {}
    fun ouvrirOrganisation() {}
    fun reglerOrganisation(reglages: Reglages) {}
    fun cocherCorrespondant(cle: String, oui: Boolean) {}
    fun retour() {}
    fun ouvrirFlux() {}
    fun ouvrirReglages() {}
    fun ecrire() {}
    fun fermerPanneau() {}
    fun saisir(texte: String) {}
    fun dicter() {}
    fun noter() {}
    fun annulerNote() {}
    fun ouvrirDate() {}
    fun corrigerDate(choix: ChoixDate) {}
    fun choisir(chose: Chose) {}
    fun fait() {}
    fun abandonner() {}
    fun ouvrirReport() {}
    fun reporter(choix: ChoixDate, raison: String?) {}
    fun demanderOubli(ouvert: Boolean) {}
    fun oublier() {}
    fun pourquoiChose() {}
    fun pourquoiConstat(cle: String) {}
    fun juger(cle: String, jugement: Jugement) {}
    fun constatAffiche(cle: String) {}
    fun repondre(question: String, choix: String) {}
    fun annuler(id: String) {}
    fun basculerVerrou() {}
    fun basculerCaptures() {}
    fun ouvrirCerveau() {}
    fun ouvrirCePart() {}
    fun accepterNouveautes() {}
    fun interrompre() {}
    fun montrerPage() {}
    fun confirmerRetenues() {}
    fun ouvrirConnecteurs() {}
    fun basculerConnecteur(nom: String) {}
    fun essayerRecherche() {}
    fun continuerImport() {}
    fun recommencerImport() {}
    fun cocherImport(groupe: String?, oui: Boolean) {}
    fun saisirImport(texte: String) {}
    fun finirImportPlusTard() {}
    fun abandonnerImport() {}
    fun repondreNouveau(personne: String, oui: Boolean) {}
    fun lireAgendaNouveau(oui: Boolean) {}
    fun ouvrirOutlook() {}
    fun changerVille(ville: String) {}
    fun proposerApplis() {}
    fun choisirWidget(propose: WidgetPropose) {}
    fun ajouterAppli(phrase: String) {}
    fun annulerAjout() {}
    fun retirerAppli(nom: String) {}
    fun ouvrirCarnet() {}
    fun corrigerNote(id: String, texte: String) {}
    fun effacerNote(id: String) {}
    fun demanderOubliCarnet(ouvert: Boolean) {}
    fun effacerCarnet() {}
    fun ouvrirImport() {}
    fun lireMemoireNestor(phrase: CharArray) {}
    fun choisirSauvegardeNestor() {}
    fun choisirTexte() {}
    fun ajouterTexte(texte: String) {}
    fun condenser() {}
    fun retoucher(rang: Int, proposee: Proposee?) {}
    fun garderImport() {}
    fun retirerNestor() {}
    fun enregistrerCle(saisie: String) {}
    fun essayerCle() {}
    fun retirerCle() {}
    fun confirmerOubliCompris() {}
    fun defaireCompris() {}
    fun reprendreSens(id: String) {}
    fun deverrouiller() {}
    fun reglagesNotifications() {}
    fun configurerSauvegarde() {}
    fun changerPhrase() {}
    fun choisirDestination() {}
    fun sauvegarder() {}
    fun ecarterInvitation() {}
    fun restaurer() {}
    fun validerPhrase(phrase: String) {}
    fun confirmerRestauration() {}
    fun revenirEnArriere() {}
    fun brancherAgenda() {}
    fun choisirCible(id: String) {}
    fun basculerLecture(id: String) {}
    fun validerAgendas() {}
    fun demanderDebranchement(ouvert: Boolean) {}
    fun debrancherAgenda(retirer: Boolean) {}
    fun reglagesApplication() {}
    fun ouvrirRendezVous(rdv: RendezVous) {}
    fun ouvrirHorloge(minuteur: Boolean) {}
    fun pourquoiAction(cle: String) {}
    fun ouvrirMaison() {}
    fun reglagesMaison(formulaire: Boolean) {}
    fun connecterMaison(locale: String, dehors: String, jeton: String) {}
    fun rechargerMaison() {}
    fun permettre(ids: List<String>, oui: Boolean) {}
    fun baisserEnPartant(oui: Boolean) {}
    fun demanderOubliMaison(ouvert: Boolean) {}
    fun oublierMaison() {}
    fun agirMaison(geste: GesteMaison, libelle: String) {}
    fun noterQuandMeme(phrase: String) {}
    fun defaireMaison(evenement: String) {}
    fun ouvrirObservation() {}
    fun activerNotifications(oui: Boolean) {}
    fun cocherAppli(paquet: String, oui: Boolean) {}
    fun accesNotifications() {}
    fun activerSms(oui: Boolean) {}
    fun demanderSms() {}
    fun demanderContacts() {}
    fun conserver(jours: Int) {}
    fun importante(personne: String, oui: Boolean) {}
    fun oublierPersonne(personne: String) {}
    fun demanderOubliMessages(ouvert: Boolean) {}
    fun toutOublierMessages() {}
    fun ouvrirColis(colis: ColisVu) {}
    fun copierCode(code: String) {}
    fun colisClos(id: String) {}
    fun ouvrirMessage(attente: Attente) {}
    fun clore(attente: Attente) {}
    fun noterMessage(attente: Attente) {}
    fun parler() {}
    fun taire() {}
    fun geste() {}
    fun basculerVoix() {}
    fun telechargerVoix() {}
    fun annulerVoix() {}
    fun basculerWifiSeul() {}
    fun choisirVoix(estelle: Boolean) {}
    fun demanderSuppressionVoix(ouvert: Boolean) {}
    fun supprimerVoix() {}
    fun essayerVoix() {}
    fun validerEcoute() {}
    fun annulerEcoute() {}
    fun basculerGroupe(cle: String) {}
    /** Glisser une ligne : [fait], sinon demain. */
    fun glisser(chose: Chose, fait: Boolean) {}
}
