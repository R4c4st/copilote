package fr.rc4st.assistant.organisation

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class Categorie { TACHE, RDV, APPEL, MESSAGE }

enum class Recurrence { JOUR, OUVRE, SEMAINE, MOIS, AN }

enum class Espace { PRO, PERSO }

/** [urgence] : 1 à 3. [pour] : le technicien à qui c'est confié, « ? » à attribuer, nul pour lui-même. */
data class Tache(
    val id: String,
    val titre: String,
    val categorie: Categorie = Categorie.TACHE,
    val espace: Espace = Espace.PERSO,
    val cree: Long = 0,
    val urgence: Int = 2,
    val jour: LocalDate? = null,
    val heure: LocalTime? = null,
    val fin: LocalTime? = null,
    val note: String = "",
    val chantier: String = "",
    val lieu: String = "",
    val faiteLe: Long? = null,
    val recurrence: Recurrence? = null,
    /** Le quantième voulu d'une récurrence mensuelle : le 31 reste le 31. */
    val quantieme: Int? = null,
    val suivante: String? = null,
    val pour: String? = null,
    val faitPar: String? = null,
    /** Heure fixe : ne glisse jamais. */
    val fixe: Boolean = false,
    /** « Dès que j'ai un moment ». */
    val libre: Boolean = false,
    val reports: Int = 0,
    val glisseDe: LocalTime? = null,
    /** Identité d'une réservation reçue par mail. */
    val reservation: String? = null,
    val sequence: Int = 0,
    /** Mise dans l'agenda à sa demande, même sans heure ou si c'est une réservation. */
    val forceAgenda: Boolean = false,
    /** La conversation d'où elle vient (personne ou groupe). */
    val conversation: String? = null,
    /** Née d'un message ou d'un appel lu par le téléphone seul : son titre ne part jamais à l'IA. */
    val recue: Boolean = false,
    /** Lâchée : elle ne compte pas comme faite, mais se reprend. */
    val abandonnee: Boolean = false,
) {
    val faite get() = faiteLe != null
    val confiee get() = !faite && pour != null && pour != "?"
    val rigide get() = categorie == Categorie.RDV || fixe || reservation != null
}

/** Un rendez-vous lu dans l'agenda du téléphone. */
data class RendezVous(val evenement: String, val titre: String, val debut: Long, val fin: Long, val lieu: String = "")

data class Personne(
    val nom: String,
    val numero: String = "",
    val espace: Espace = Espace.PERSO,
    /** Cochée par lui : ses messages peuvent partir à l'IA. */
    val cochee: Boolean = false,
    /** Un technicien de son équipe. */
    val equipe: Boolean = false,
)

/** Un fait nouveau : Alma juge s'il mérite d'être dit. Jamais de code dans le texte. */
data class Signal(val genre: Genre, val ref: String, val texte: String, val at: Long) {
    enum class Genre { APPEL_MANQUE, A_REPONDRE, COLIS, RESERVATION, PIEGE, DOUBLON }
}

internal fun Long.jour(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

internal fun Long.heure(zone: ZoneId): LocalTime = Instant.ofEpochMilli(this).atZone(zone).toLocalTime()

/** Une heure sautée au passage à l'heure d'été est repoussée d'une heure, comme dans Nestor. */
internal fun instant(jour: LocalDate, heure: LocalTime, zone: ZoneId): Long =
    LocalDateTime.of(jour, heure).atZone(zone).toInstant().toEpochMilli()

/** Minuscules sans accents, caractère pour caractère : les positions restent valables. */
internal fun plat(s: String) = String(CharArray(s.length) { i ->
    val c = s[i]
    when {
        c == '’' -> '\''
        c < '\u0080' -> c.lowercaseChar()
        else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
    }
})
