package fr.rc4st.assistant.agenda

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.Entree
import fr.rc4st.assistant.executeurs.Genre
import fr.rc4st.assistant.executeurs.Occurrence
import fr.rc4st.assistant.executeurs.Panne
import fr.rc4st.assistant.executeurs.ServiceAgenda
import java.time.ZoneId

private const val MARQUE = "assistant://chose/"

private val COLONNES = arrayOf(
    Events._ID, Events.CALENDAR_ID, Events.TITLE, Events.DTSTART, Events.DTEND, Events.ALL_DAY,
    Events._SYNC_ID, Events.CUSTOM_APP_PACKAGE, Events.CUSTOM_APP_URI, Events.RRULE,
)

/**
 * L'agenda du téléphone (CalendarProvider), sans réseau : c'est le téléphone qui synchronise.
 * Aucune ligne de rappel n'est jamais écrite.
 */
class AgendaAndroid(
    private val resolveur: ContentResolver,
    private val paquet: String,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) : ServiceAgenda {
    private fun <T> proteger(geste: () -> T): T = try {
        geste()
    } catch (e: Panne) {
        throw e
    } catch (e: SecurityException) {
        throw Panne(Genre.REFUS)
    } catch (e: RuntimeException) {
        throw Panne(Genre.PANNE)
    }

    // Un curseur absent n'est pas une liste vide.
    private fun <T> lignes(
        adresse: Uri, colonnes: Array<String>, choix: String?, valeurs: Array<String>?, lire: (Cursor) -> T,
    ): List<T> = proteger {
        val curseur = resolveur.query(adresse, colonnes, choix, valeurs, null) ?: throw Panne(Genre.PANNE)
        curseur.use { c -> buildList { while (c.moveToNext()) add(lire(c)) } }
    }

    override fun agendas(): List<AgendaDuTelephone> = lignes(
        Calendars.CONTENT_URI,
        arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.CALENDAR_ACCESS_LEVEL,
            Calendars.ACCOUNT_TYPE,
        ),
        null, null,
    ) {
        AgendaDuTelephone(
            it.getString(0), it.getString(1).orEmpty(), it.getString(2).orEmpty(),
            it.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR, it.getString(4).orEmpty(),
        )
    }

    private fun entrees(choix: String, vararg valeurs: String): List<Entree> = lignes(
        Events.CONTENT_URI, COLONNES, "${Events.DELETED}=0 AND $choix", arrayOf(*valeurs),
    ) { c ->
        val marque = c.getString(8)?.takeIf { c.getString(7) == paquet && it.startsWith(MARQUE) }
        val debut = c.getLong(3)
        Entree(
            id = c.getString(0), agenda = c.getString(1), titre = c.getString(2).orEmpty(), debut = debut,
            fin = if (c.isNull(4)) debut else c.getLong(4), chose = marque?.removePrefix(MARQUE),
            synchro = c.getString(6), journee = c.getInt(5) == 1, recurrente = !c.getString(9).isNullOrEmpty(),
        )
    }

    override fun marquees() = entrees("${Events.CUSTOM_APP_PACKAGE}=?", paquet)

    override fun lire(id: String) = entrees("${Events._ID}=?", id).firstOrNull()

    override fun parSynchro(synchro: String) = entrees("${Events._SYNC_ID}=?", synchro).firstOrNull()

    override fun debutantA(debut: Long) = entrees("${Events.DTSTART}=?", debut.toString())

    override fun entre(de: Long, a: Long): List<Entree> = occurrences(de, a) { true }
        .filter { !it.first.journee && !it.first.annulee && !it.first.refusee && it.first.debut in de..a }
        .map { (o, agenda) -> Entree(o.entree, agenda, o.titre, o.debut, o.fin) }

    private fun horaire(debut: Long, fin: Long) = ContentValues().apply {
        put(Events.DTSTART, debut)
        put(Events.DTEND, fin)
        put(Events.EVENT_TIMEZONE, fuseau().id)
        put(Events.ALL_DAY, 0)
    }

    override fun creer(agenda: String, titre: String, debut: Long, fin: Long, chose: String): String = proteger {
        val valeurs = horaire(debut, fin).apply {
            put(Events.CALENDAR_ID, agenda.toLong())
            put(Events.TITLE, titre)
            put(Events.HAS_ALARM, 0)
            put(Events.CUSTOM_APP_PACKAGE, paquet)
            put(Events.CUSTOM_APP_URI, MARQUE + chose)
        }
        resolveur.insert(Events.CONTENT_URI, valeurs)?.lastPathSegment ?: throw Panne(Genre.PANNE)
    }

    override fun creerJournee(agenda: String, titre: String, jour: Long, chose: String): String = proteger {
        val valeurs = ContentValues().apply {
            put(Events.CALENDAR_ID, agenda.toLong())
            put(Events.TITLE, titre)
            put(Events.DTSTART, jour)
            put(Events.DTEND, jour + 86_400_000L)
            put(Events.ALL_DAY, 1)
            // Android exige le temps universel pour une journée entière.
            put(Events.EVENT_TIMEZONE, "UTC")
            put(Events.HAS_ALARM, 0)
            put(Events.CUSTOM_APP_PACKAGE, paquet)
            put(Events.CUSTOM_APP_URI, MARQUE + chose)
        }
        resolveur.insert(Events.CONTENT_URI, valeurs)?.lastPathSegment ?: throw Panne(Genre.PANNE)
    }

    override fun decrire(id: String, titre: String, lieu: String) = proteger {
        val valeurs = ContentValues().apply {
            put(Events.TITLE, titre)
            put(Events.EVENT_LOCATION, lieu)
        }
        if (resolveur.update(adresse(id), valeurs, null, null) == 0) throw Panne(Genre.INTROUVABLE)
    }

    private fun adresse(id: String) = ContentUris.withAppendedId(Events.CONTENT_URI, id.toLong())

    override fun deplacer(id: String, debut: Long, fin: Long) = proteger {
        if (resolveur.update(adresse(id), horaire(debut, fin), null, null) == 0) throw Panne(Genre.INTROUVABLE)
    }

    override fun effacer(id: String) = proteger {
        if (resolveur.delete(adresse(id), null, null) == 0) throw Panne(Genre.INTROUVABLE)
    }

    /** Les occurrences des agendas [choisis] entre deux instants, récurrences comprises. */
    fun occurrences(de: Long, a: Long, choisis: Set<String>): List<Occurrence> =
        occurrences(de, a) { it in choisis }.map { it.first }

    /** Le nombre de rendez-vous à venir de chaque agenda. */
    fun occurrencesParAgenda(de: Long, a: Long, choisis: Set<String>): Map<String, Int> =
        occurrences(de, a) { it in choisis }.groupingBy { it.second }.eachCount()

    private fun occurrences(de: Long, a: Long, choisi: (String) -> Boolean): List<Pair<Occurrence, String>> {
        val adresse = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, de)
            ContentUris.appendId(it, a)
        }.build()
        val colonnes = arrayOf(
            Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY,
            Instances.SELF_ATTENDEE_STATUS, Instances.STATUS, Instances.CALENDAR_ID, Instances.EVENT_LOCATION,
        )
        return lignes(adresse, colonnes, null, null) { c ->
            if (!choisi(c.getString(7))) {
                null
            } else {
                Occurrence(
                    c.getString(0), c.getString(1)?.takeIf { it.isNotBlank() } ?: "(Sans titre)",
                    c.getLong(2), c.getLong(3), c.getInt(4) == 1,
                    refusee = c.getInt(5) == Attendees.ATTENDEE_STATUS_DECLINED,
                    annulee = !c.isNull(6) && c.getInt(6) == Events.STATUS_CANCELED,
                    lieu = c.getString(8).orEmpty(),
                ) to c.getString(7)
            }
        }.filterNotNull()
    }
}
