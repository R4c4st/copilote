package fr.rc4st.assistant

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri

/** Un fournisseur d'agenda factice, sur une base en mémoire. */
class FauxCalendrier : ContentProvider() {
    lateinit var base: SQLiteDatabase

    /** Permission retirée : tout lève. */
    var refuse = false

    /** La prochaine écriture a lieu, puis lève. */
    var reponsePerdue = false
    var ecritures = 0

    override fun onCreate(): Boolean {
        base = SQLiteDatabase.create(null)
        base.execSQL(
            "CREATE TABLE calendars(_id INTEGER PRIMARY KEY AUTOINCREMENT, calendar_displayName TEXT, " +
                "account_name TEXT, calendar_access_level INTEGER, account_type TEXT)",
        )
        base.execSQL(
            "CREATE TABLE events(_id INTEGER PRIMARY KEY AUTOINCREMENT, calendar_id INTEGER, title TEXT, dtstart INTEGER, " +
                "dtend INTEGER, allDay INTEGER DEFAULT 0, _sync_id TEXT, customAppPackage TEXT, customAppUri TEXT, " +
                "rrule TEXT, deleted INTEGER DEFAULT 0, eventTimezone TEXT, hasAlarm INTEGER)",
        )
        base.execSQL("CREATE TABLE reminders(_id INTEGER PRIMARY KEY, event_id INTEGER)")
        base.execSQL(
            "CREATE TABLE instances(event_id INTEGER, title TEXT, begin INTEGER, \"end\" INTEGER, allDay INTEGER, " +
                "selfAttendeeStatus INTEGER, eventStatus INTEGER, calendar_id INTEGER, eventLocation TEXT)",
        )
        return true
    }

    private fun verifier() {
        if (refuse) throw SecurityException("retirée")
    }

    private fun <T> ecrire(geste: () -> T): T {
        verifier()
        val r = geste()
        ecritures++
        if (reponsePerdue) {
            reponsePerdue = false
            throw IllegalStateException("réponse perdue")
        }
        return r
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, tri: String?): Cursor {
        verifier()
        val table = uri.pathSegments.let { if (it.first() == "instances") "instances" else it.first() }
        val colonnes = projection?.map { if (it == "end") "\"end\" AS \"end\"" else it }?.toTypedArray()
        return base.query(table, colonnes, selection, args, null, null, tri)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = ecrire {
        ContentUris.withAppendedId(uri, base.insertOrThrow(uri.pathSegments.first(), null, values))
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = ecrire {
        base.update("events", values, "_id=?", arrayOf(uri.lastPathSegment))
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = ecrire {
        base.delete("events", "_id=?", arrayOf(uri.lastPathSegment))
    }

    override fun getType(uri: Uri): String? = null

    fun agenda(nom: String, niveau: Int = 700, type: String? = null): String = base.insert(
        "calendars", null,
        ContentValues().apply {
            put("calendar_displayName", nom)
            put("account_name", "camille@exemple.test")
            put("calendar_access_level", niveau)
            put("account_type", type)
        },
    ).toString()

    fun entree(agenda: String, titre: String, debut: Long): String = base.insert(
        "events", null,
        ContentValues().apply {
            put("calendar_id", agenda.toLong())
            put("title", titre)
            put("dtstart", debut)
            put("dtend", debut + 3_600_000)
        },
    ).toString()

    fun occurrence(
        entree: String, agenda: String, titre: String, debut: Long, fin: Long,
        journee: Boolean = false, moi: Int = 0, etat: Int? = null, lieu: String? = null,
    ) {
        base.insert(
            "instances", null,
            ContentValues().apply {
                put("event_id", entree.toLong())
                put("calendar_id", agenda.toLong())
                put("title", titre)
                put("begin", debut)
                put("\"end\"", fin)
                put("allDay", if (journee) 1 else 0)
                put("selfAttendeeStatus", moi)
                put("eventStatus", etat)
                put("eventLocation", lieu)
            },
        )
    }

    fun texte(sql: String): List<String> = base.rawQuery(sql, null).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).joinToString("|") { c.getString(it).orEmpty() }) }
    }
}
