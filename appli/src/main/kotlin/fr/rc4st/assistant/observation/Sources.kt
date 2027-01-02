package fr.rc4st.assistant.observation

import android.Manifest
import android.app.Notification
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.content.ComponentName
import android.util.Log
import fr.rc4st.assistant.Appli
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PERSISTANTE =
    Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY

// Les lectures typées d'un Bundle demandent Android 13 : on garde les anciennes.
@Suppress("DEPRECATION")
private fun Bundle.personne(cle: String) = getParcelable<Person>(cle)?.name?.toString()

/** Ce qu'une notification dit de messages. [connu] : ce nom est-il dans les contacts ? */
@Suppress("DEPRECATION")
fun lireNotification(sbn: StatusBarNotification, canal: String, connu: (String) -> Boolean = { false }): List<NotificationBrute> {
    val n = sbn.notification
    if (n.flags and PERSISTANTE != 0) return emptyList()
    val x = n.extras
    val paquet = sbn.packageName
    val titre = x.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    val messages = x.getParcelableArray(Notification.EXTRA_MESSAGES).orEmpty().filterIsInstance<Bundle>()
    if (messages.isEmpty()) {
        val qui = titre ?: return emptyList()
        val texte = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString() ?: return emptyList()
        val at = n.`when`.takeIf { it > 0 } ?: sbn.postTime
        return listOf(NotificationBrute(paquet, canal, qui, texte, at, horodate = false, connu = connu(qui)))
    }
    val groupe = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION)
    val moi = x.personne(Notification.EXTRA_MESSAGING_PERSON)
    fun auteurDe(m: Bundle) = m.personne("sender_person") ?: m.getCharSequence("sender")?.toString()
    // À deux, la personne d'en face : l'auteur d'un message reçu. Android peut mettre notre propre nom en titre.
    val conversation = messages.mapNotNull(::auteurDe).lastOrNull { !groupe && it != moi }
        ?: x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        ?: titre?.takeIf { it != moi }
    return messages.mapNotNull { m ->
        val auteur = auteurDe(m)
        // Sans auteur : c'est l'utilisateur qui a écrit.
        val envoye = auteur == null || auteur == moi
        val qui = (if (envoye) conversation else auteur) ?: return@mapNotNull null
        NotificationBrute(
            paquet, canal, qui, m.getCharSequence("text")?.toString().orEmpty(), m.getLong("time"),
            envoye, groupe, connu = !envoye && connu(qui),
            fil = if (groupe) x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty() else "",
        )
    }
}

class EcouteurNotifications : NotificationListenerService() {
    private val appli get() = application as Appli

    override fun onListenerConnected() {
        instance = this
        relire()
    }

    override fun onListenerDisconnected() {
        instance = null
        requestRebind(ComponentName(this, EcouteurNotifications::class.java))
    }

    /** Ce qui est encore affiché : la reprise après une coupure ne double rien. */
    fun relire() {
        val actives = runCatching { activeNotifications }.getOrNull() ?: return
        traiter(actives.sortedBy { it.postTime })
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = traiter(listOf(sbn))

    private fun traiter(liste: List<StatusBarNotification>) {
        val appli = appli
        file.launch {
            try {
                if (appli.observation.notifications(liste)) appli.suites()
            } catch (e: Exception) {
                // Jamais de contenu dans les traces.
                Log.e("messages", e.javaClass.simpleName)
            }
        }
    }

    companion object {
        var instance: EcouteurNotifications? = null
            private set

        /** Un seul à la fois, dans l'ordre d'arrivée. */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val file = CoroutineScope(Dispatchers.Default.limitedParallelism(1))
    }
}

private suspend fun Appli.suites() {
    agenda.synchroniser()
    rappels.replanifier()
    changements.value++
    if (lireMessages()) {
        agenda.synchroniser()
        rappels.replanifier()
        changements.value++
    }
}

class RecepteurSms : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val appli = context.applicationContext as Appli
        val attente = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // L'appli de SMS range le message juste après l'annonce.
                delay(2_000)
                if (appli.observation.entretenir()) appli.suites()
            } catch (e: Exception) {
                Log.e("messages", e.javaClass.simpleName)
            } finally {
                attente.finish()
            }
        }
    }
}

/** Les SMS rangés par le téléphone, et les contacts pour les noms. */
interface Telephone {
    /** Après [curseur] et depuis [depuis] ; rend aussi le nouveau curseur. */
    fun sms(curseur: Long, depuis: Long): Pair<List<SmsBrut>, Long>

    fun contact(nom: String): Boolean
}

class TelephoneAndroid(private val contexte: Context) : Telephone {
    private val contacts
        get() = contexte.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override fun sms(curseur: Long, depuis: Long): Pair<List<SmsBrut>, Long> {
        val lus = ArrayList<SmsBrut>()
        val noms = HashMap<String, String?>()
        var dernier = curseur
        var enAttente: Long? = null
        contexte.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "address", "body", "type", "date"),
            "_id > ? AND date >= ?", arrayOf("$curseur", "$depuis"), "_id",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val type = c.getInt(3)
                dernier = maxOf(dernier, id)
                // En cours d'envoi : à relire quand il sera parti.
                if (type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED) {
                    if (enAttente == null) enAttente = id
                    continue
                }
                if (type != Telephony.Sms.MESSAGE_TYPE_INBOX && type != Telephony.Sms.MESSAGE_TYPE_SENT) continue
                val numero = c.getString(1) ?: continue
                lus += SmsBrut(
                    id, numero, c.getString(2).orEmpty(), type == Telephony.Sms.MESSAGE_TYPE_SENT, c.getLong(4),
                    noms.getOrPut(numero) { runCatching { nomDe(numero) }.getOrNull() },
                )
            }
        }
        return lus to (enAttente?.let { it - 1 } ?: dernier)
    }

    private fun nomDe(numero: String): String? {
        if (!contacts) return null
        val adresse = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(numero))
        return contexte.contentResolver
            .query(adresse, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    override fun contact(nom: String): Boolean {
        if (!contacts) return false
        return runCatching {
            contexte.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID),
                "${ContactsContract.Contacts.DISPLAY_NAME} = ?", arrayOf(nom), null,
            )?.use { it.moveToFirst() } == true
        }.getOrDefault(false)
    }
}
