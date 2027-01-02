package fr.rc4st.assistant.rappels

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import fr.rc4st.assistant.MainActivity
import fr.rc4st.assistant.R
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.ui.heureLisible
import java.time.ZoneId

private const val CANAL = "rappels"
private const val CANAL_REPONSES = "reponses"
private const val REPONSE = "recherche"
private const val REPONSE_ID = 9
private const val IMMUABLE = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

const val ACTION_FAIT = "fait"
const val ACTION_UNE_HEURE = "une-heure"
const val ACTION_DEMAIN = "demain"

class AlarmesAndroid(private val contexte: Context) : Alarmes {
    private val gestionnaire = contexte.getSystemService(AlarmManager::class.java)

    private fun intention(alarme: Long): PendingIntent = PendingIntent.getBroadcast(
        contexte,
        0,
        Intent(contexte, RecepteurAlarme::class.java).setData(Uri.parse("assistant://alarme/$alarme")),
        IMMUABLE,
    )

    override fun poser(alarme: Long) {
        val exacte = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || gestionnaire.canScheduleExactAlarms()
        if (exacte) {
            gestionnaire.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarme, intention(alarme))
        } else {
            gestionnaire.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarme, intention(alarme))
        }
    }

    override fun annuler(alarme: Long) = gestionnaire.cancel(intention(alarme))
}

class RegistreAndroid(contexte: Context) : Registre {
    private val preferences = contexte.getSharedPreferences("alarmes", Context.MODE_PRIVATE)

    override fun lire(): Map<String, Inscription> = preferences.all.mapNotNull { (id, valeur) ->
        val p = (valeur as? String)?.split(' ') ?: return@mapNotNull null
        id to Inscription(p[0].toLong(), p[1].toLong(), p[2] == "1")
    }.toMap()

    override fun ecrire(inscriptions: Map<String, Inscription>) {
        val e = preferences.edit().clear()
        for ((id, i) in inscriptions) e.putString(id, "${i.quand} ${i.alarme} ${if (i.montre) 1 else 0}")
        e.commit()
    }
}

class Notifications(private val contexte: Context) : Afficheur {
    private val gestionnaire = contexte.getSystemService(NotificationManager::class.java)

    private fun preparerCanal() = gestionnaire.createNotificationChannel(
        NotificationChannel(CANAL, "Rappels", NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        },
    )

    fun panne() {
        preparerCanal()
        val n = base()
            .setContentTitle("Un rappel est prévu maintenant")
            .setContentText("Je n'arrive pas à lire lequel. Ouvre l'application.")
        gestionnaire.notify(PANNE, n.build())
    }

    override fun montrer(rappels: List<Rappel>) {
        preparerCanal()
        val groupe = if (rappels.size > 1) "groupe-${rappels.first().prevue}" else null
        for (r in rappels) {
            val n = base().setContentTitle(r.titre)
            // Un colis se règle dans l'application : il n'est pas une chose.
            if (!r.id.startsWith("colis:")) {
                n.setContentText(heureLisible(r.prevue, ZoneId.systemDefault()))
                    .addAction(action("Fait", ACTION_FAIT, r))
                    .addAction(action("+1 h", ACTION_UNE_HEURE, r))
                    .addAction(action("Demain", ACTION_DEMAIN, r))
            }
            if (groupe != null) n.setGroup(groupe).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
            gestionnaire.notify(r.id, RAPPEL, n.build())
        }
        if (groupe != null) {
            val resume = base()
                .setContentTitle("${rappels.size} rappels")
                .setGroup(groupe)
                .setGroupSummary(true)
            gestionnaire.notify(groupe, RESUME, resume.build())
        }
    }

    /** La suite d'une recherche, quand l'application n'est pas à l'écran. Toucher l'ouvre. */
    fun reponse(texte: String) {
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL_REPONSES, "Réponses", NotificationManager.IMPORTANCE_DEFAULT).apply {
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
        val publique = Notification.Builder(contexte, CANAL_REPONSES)
            .setSmallIcon(R.drawable.visage).setContentTitle("J'ai une réponse").build()
        val ouvrir = PendingIntent.getActivity(contexte, 0, Intent(contexte, MainActivity::class.java), IMMUABLE)
        val n = Notification.Builder(contexte, CANAL_REPONSES)
            .setSmallIcon(R.drawable.visage)
            .setContentTitle("J'ai une réponse")
            .setContentText(texte)
            .setStyle(Notification.BigTextStyle().bigText(texte))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publique)
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
        gestionnaire.notify(REPONSE, REPONSE_ID, n.build())
    }

    fun retirerReponse() = gestionnaire.cancel(REPONSE, REPONSE_ID)

    fun toutRetirer() = gestionnaire.cancelAll()

    fun retirer(id: String) {
        gestionnaire.cancel(id, RAPPEL)
        // Un résumé sans rappel n'a plus de raison d'être.
        val actives = gestionnaire.activeNotifications
        val restants = actives.filter { it.id == RAPPEL && it.tag != id }.map { it.notification.group }.toSet()
        actives.filter { it.id == RESUME && it.notification.group !in restants }
            .forEach { gestionnaire.cancel(it.tag, RESUME) }
    }

    private fun base(): Notification.Builder {
        val publique = Notification.Builder(contexte, CANAL)
            .setSmallIcon(R.drawable.visage)
            .setContentTitle("Rappel")
            .build()
        val ouvrir = PendingIntent.getActivity(contexte, 0, Intent(contexte, MainActivity::class.java), IMMUABLE)
        return Notification.Builder(contexte, CANAL)
            .setSmallIcon(R.drawable.visage)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publique)
            .setContentIntent(ouvrir)
            .setAutoCancel(true)
    }

    private fun action(libelle: String, nom: String, r: Rappel): Notification.Action {
        val intention = Intent(contexte, RecepteurAction::class.java)
            .setData(Uri.Builder().scheme("assistant").authority(nom).appendPath(r.id).build())
        return Notification.Action.Builder(
            Icon.createWithResource(contexte, R.drawable.visage),
            libelle,
            PendingIntent.getBroadcast(contexte, 0, intention, IMMUABLE),
        ).build()
    }

    private companion object {
        const val RAPPEL = 1
        const val RESUME = 2
        const val PANNE = 3
    }
}
