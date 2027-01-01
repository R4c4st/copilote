package fr.rc4st.assistant.ui

import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.prise.SensCoupe
import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.sauvegarde.Apercu
import fr.rc4st.assistant.sauvegarde.InfoSauvegarde
import java.time.ZoneId

sealed interface Ecran {
    data object Accueil : Ecran

    data object LesFlux : Ecran

    data object Reglages : Ecran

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
    data class Saisie(val texte: String = "") : Panneau

    data class Notee(
        val id: String,
        val titre: String,
        val prevue: Long?,
        val suppositions: Set<Supposition> = emptySet(),
        val dateOuverte: Boolean = false,
    ) : Panneau

    data class UneChose(val chose: Chose, val report: Boolean = false, val confirmerOubli: Boolean = false) : Panneau
}

/** La petite barre du bas : un message, et « Annuler » si [annuler] désigne une chose. */
data class Bandeau(val message: String, val annuler: String? = null)

data class EtatUi(
    val maintenant: Long,
    val zone: ZoneId,
    val ecran: Ecran = Ecran.Accueil,
    val panneau: Panneau? = null,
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
)

/** Tout ce que l'écran sait demander. */
interface Gestes {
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
}
