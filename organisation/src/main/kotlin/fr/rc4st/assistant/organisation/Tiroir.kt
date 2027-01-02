package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Ce que montre le panneau du bas, calculé sans rien d'Android. Le code d'un colis n'est lu que d'ici.
 */

enum class Filtre(val libelle: String) { PRO("pro"), JOUR("jour"), PERSO("perso") }

/** Un rendez-vous de l'agenda qui n'est pas à nous. */
data class RdvLu(
    val evenement: String, val titre: String, val debut: Long, val fin: Long, val journee: Boolean = false,
    val lieu: String = "",
)

data class LigneTiroir(
    val id: String, val titre: String, val detail: String, val moment: Moment,
    /** Nul : un rendez-vous de l'agenda, montré quel que soit le filtre. */
    val espace: Espace?,
    val urgent: Boolean = false,
    /** Seulement pour un rendez-vous de l'agenda. */
    val evenement: String? = null,
    /** La chose derrière la ligne, pour la modifier ; nulle pour un rendez-vous de l'agenda. */
    val tache: Tache? = null,
)

data class VueTiroir(
    val branche: Boolean = true,
    val lignes: List<LigneTiroir> = emptyList(),
    val colis: List<Colis> = emptyList(),
    val aVerifier: List<AVerifier> = emptyList(),
    /** Réglées aujourd'hui. */
    val faites: Int = 0,
    /** Les mêmes, les dernières d'abord, pour pouvoir les remettre. */
    val reglees: List<Tache> = emptyList(),
) {
    val vide get() = lignes.isEmpty() && colis.isEmpty() && aVerifier.isEmpty() && faites == 0

    fun lignes(f: Filtre) = lignes.filter {
        f == Filtre.JOUR || it.espace == null || it.espace == (if (f == Filtre.PRO) Espace.PRO else Espace.PERSO)
    }

    fun colis(f: Filtre) = if (f == Filtre.PRO) emptyList() else colis

    fun aVerifier(f: Filtre) =
        aVerifier.filter { f == Filtre.JOUR || it.espace == (if (f == Filtre.PRO) Espace.PRO else Espace.PERSO) }

    fun groupes(f: Filtre): List<Pair<String, List<LigneTiroir>>> =
        lignes(f).groupBy { nomDuMoment(it.moment) }.toList()
}

fun nomDuMoment(m: Moment) = when (m) {
    Moment.MAINTENANT -> "Maintenant"
    Moment.MATIN -> "Matin"
    Moment.APRES_MIDI -> "Après-midi"
    Moment.SOIR -> "Ce soir"
    Moment.AUJOURDHUI -> "Aujourd'hui"
    Moment.DEMAIN -> "Demain"
    Moment.SEMAINE, Moment.PLUS_LOIN -> "Plus loin"
    Moment.CONFIE -> "Confiées"
}

private val JOUR_COURT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)

private fun detail(t: Tache, moment: Moment, aujourdhui: LocalDate) = listOfNotNull(
    when (t.categorie) {
        Categorie.RDV -> "rendez-vous"
        Categorie.APPEL -> "appel"
        Categorie.MESSAGE -> "message"
        Categorie.TACHE -> null
    },
    t.jour?.takeIf { it < aujourdhui || moment == Moment.SEMAINE || moment == Moment.PLUS_LOIN }?.let { JOUR_COURT.format(it) },
    t.heure?.let { "%d h %02d".format(it.hour, it.minute) },
    t.chantier.ifEmpty { null },
    t.lieu.ifEmpty { null },
    t.pour?.let { if (it == "?") "à confier" else "pour $it" },
).joinToString(" · ")

fun tiroir(etat: Etat, rdv: List<RdvLu>, at: Long, zone: ZoneId): VueTiroir {
    val aujourdhui = at.jour(zone)
    val ouvertes = etat.taches.values.filter { !it.faite }.map { t ->
        val m = moment(t, at, zone)
        t to LigneTiroir(t.id, t.titre, detail(t, m, aujourdhui), m, t.espace, t.urgence >= 3, tache = t)
    }
    val effaces = etat.effacements.map { it.evenement }.toSet()
    val autres = rdv.filter { it.fin > at && it.evenement !in effaces }.map { r ->
        val t = Tache(
            "rdv:${r.evenement}", r.titre, Categorie.RDV, jour = maxOf(r.debut.jour(zone), aujourdhui),
            heure = if (r.journee) null else r.debut.heure(zone), fin = if (r.journee) null else r.fin.heure(zone),
            lieu = r.lieu,
        )
        val m = moment(t, at, zone)
        t to LigneTiroir(t.id, t.titre, detail(t, m, aujourdhui), m, null, evenement = r.evenement)
    }
    val reglees = etat.taches.values.filter { !it.abandonnee && it.faiteLe?.jour(zone) == aujourdhui }
        .sortedByDescending { it.faiteLe }
    return VueTiroir(
        lignes = (ouvertes + autres).sortedWith(
            compareBy<Pair<Tache, LigneTiroir>> { it.second.moment }.thenBy { it.first.jour ?: LocalDate.MAX }
                .thenByDescending { it.first.urgence }.thenBy { it.first.heure }.thenBy { it.first.cree },
        ).map { it.second },
        colis = aRetirer(ranger(etat.colis, at, zone)),
        aVerifier = etat.pile,
        faites = reglees.size,
        reglees = reglees,
    )
}
