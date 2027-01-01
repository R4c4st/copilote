package fr.rc4st.assistant.ui

import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.prise.SensCoupe
import fr.rc4st.assistant.prise.Supposition
import java.time.ZoneId

sealed interface Ecran {
    data object Accueil : Ecran

    data object LesFlux : Ecran

    data object Reglages : Ecran

    /** [constat] : on peut le juger. [depuis] : l'écran où revenir. */
    data class Explication(val cle: String, val constat: Boolean, val contenu: Pourquoi?, val depuis: Ecran) : Ecran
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
}
