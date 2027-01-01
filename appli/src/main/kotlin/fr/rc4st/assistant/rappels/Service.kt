package fr.rc4st.assistant.rappels

import android.content.Context
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Rappel
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Le connecteur des rappels : lit le cerveau, tient les alarmes et les notifications. */
class ServiceRappels(
    private val contexte: Context,
    /** D'autres rappels que ceux des choses (les colis). */
    private val autres: suspend (Long) -> List<Rappel> = { emptyList() },
    private val cerveau: () -> Cerveau,
) {
    private val notifications = Notifications(contexte)
    private val registre by lazy { RegistreAndroid(contexte) }
    private val planificateur by lazy { Planificateur(AlarmesAndroid(contexte), registre, notifications) }
    private val tour = Mutex()

    private suspend fun <T> seul(travail: suspend () -> T): T = withContext(Dispatchers.IO) {
        tour.withLock { travail() }
    }

    suspend fun replanifier() = seul {
        val maintenant = System.currentTimeMillis()
        planificateur.replanifier(maintenant, aVenir(maintenant - FENETRE_DES_MANQUES))
    }

    suspend fun sonner(alarme: Long) = seul {
        val depuis = minOf(alarme, System.currentTimeMillis() - FENETRE_DES_MANQUES)
        planificateur.sonner(alarme, aVenir(depuis))
    }

    private suspend fun aVenir(depuis: Long) = cerveau().rappelsAVenir(depuis) + autres(depuis)

    suspend fun agir(action: String, id: String) {
        val maintenant = System.currentTimeMillis()
        when (action) {
            ACTION_FAIT -> cerveau().faire(id)
            ACTION_UNE_HEURE -> cerveau().reporter(id, maintenant + 3_600_000L, null)
            ACTION_DEMAIN -> {
                val prevue = cerveau().rappelsAVenir(maintenant - FENETRE_DES_MANQUES)
                    .firstOrNull { it.id == id }?.prevue ?: maintenant
                cerveau().reporter(id, demainMemeHeure(prevue, maintenant, ZoneId.systemDefault()), null)
            }
            else -> return
        }
        retirer(id)
        replanifier()
    }

    /** Les données ont été remplacées : plus aucune alarme ni notification d'avant. */
    suspend fun toutOublier() = seul {
        val alarmes = AlarmesAndroid(contexte)
        registre.lire().values.map { it.alarme }.toSet().forEach(alarmes::annuler)
        registre.ecrire(emptyMap())
        notifications.toutRetirer()
    }

    fun prevenirPanne() = notifications.panne()

    fun retirer(id: String) = notifications.retirer(id)
}
