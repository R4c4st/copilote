package fr.rc4st.assistant.agenda

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import fr.rc4st.assistant.executeurs.RendezVous

const val OUTLOOK = "com.microsoft.office.outlook"
const val AGENDA_SAMSUNG = "com.samsung.android.calendar"
const val AGENDA_GOOGLE = "com.google.android.calendar"

/** Ce compte d'agenda est-il tenu par l'appli Outlook ? */
fun compteOutlook(type: String) = "outlook" in type.lowercase()

/**
 * Les façons d'ouvrir un rendez-vous, dans l'ordre. Outlook n'ouvre que les siens : pour les autres il
 * affiche « Erreur ». Les dernières montrent la journée.
 */
fun cheminsRendezVous(rdv: RendezVous, type: String): List<Intent> {
    val applis = when {
        compteOutlook(type) -> listOf(OUTLOOK)
        type == "com.google" -> listOf(AGENDA_GOOGLE, AGENDA_SAMSUNG)
        else -> listOf(AGENDA_SAMSUNG, AGENDA_GOOGLE)
    }
    val evenement = rdv.entree.toLongOrNull()?.let { id ->
        applis.map {
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))
                .setPackage(it)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, rdv.debut)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, rdv.fin)
        }
    }.orEmpty()
    val journee = applis.map {
        Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/${rdv.debut}")).setPackage(it)
    }
    return evenement + journee
}
