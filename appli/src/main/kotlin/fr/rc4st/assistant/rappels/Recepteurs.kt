package fr.rc4st.assistant.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import fr.rc4st.assistant.Appli
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private fun BroadcastReceiver.enFond(contexte: Context, travail: suspend Appli.() -> Unit) {
    val appli = contexte.applicationContext as Appli
    val attente = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            appli.travail()
            if (appli.agenda.synchroniser()) appli.rappels.replanifier()
            appli.changements.value++
        } catch (e: Exception) {
            // Pas de contenu dans le journal système, seulement la nature de la panne.
            Log.e("rappels", e.javaClass.simpleName)
        } finally {
            attente.finish()
        }
    }
}

class RecepteurAlarme : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarme = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        enFond(context) {
            try {
                rappels.sonner(alarme)
            } catch (e: Exception) {
                // Un rappel dû ne se tait jamais, même si les données sont illisibles.
                rappels.prevenirPanne()
                throw e
            }
        }
    }
}

class RecepteurAction : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.data?.authority ?: return
        val id = intent.data?.lastPathSegment ?: return
        enFond(context) { rappels.agir(action, id) }
    }
}

class RecepteurSysteme : BroadcastReceiver() {
    private val attendues = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in attendues) return
        enFond(context) {
            maison.replanifier()
            rappels.replanifier()
        }
    }
}
