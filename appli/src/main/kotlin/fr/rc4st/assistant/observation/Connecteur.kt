package fr.rc4st.assistant.observation

import android.Manifest
import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telecom.TelecomManager
import fr.rc4st.assistant.organisation.Canal
import fr.rc4st.assistant.organisation.Message
import fr.rc4st.assistant.organisation.enMessage
import android.service.notification.StatusBarNotification
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.prise.Rappel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val HEURE = 3_600_000L
private const val MUET_NOTIFICATIONS = 36 * HEURE
private const val MUET_SMS = 7 * 24 * HEURE
val DUREES = listOf(7, 14, 30)

data class AppliVue(val paquet: String, val nom: String, val cochee: Boolean, val proposee: Boolean)

data class ReglageObservation(
    val notifications: Boolean = false,
    val accesNotifications: Boolean = false,
    val applis: List<AppliVue> = emptyList(),
    val sms: Boolean = false,
    val accesSms: Boolean = false,
    val contacts: Boolean = false,
    /** Noter les appels manqués : coupé tant qu'il ne l'allume pas. */
    val appels: Boolean = false,
    val jours: Int = 7,
    /** Installée hors boutique : Android peut bloquer les accès (« paramètre restreint »). */
    val restreintPossible: Boolean = false,
    /** L'état en une ligne, montré sous le titre replié. */
    val resume: String = "Rien n'est branché",
)

/** Les réglages des sources restent ici ; tout le reste est dans le journal. */
class ConnecteurObservation(
    private val contexte: Context,
    private val cerveau: () -> CerveauReel,
    private val telephone: Telephone = TelephoneAndroid(contexte),
    private val horloge: () -> Long = System::currentTimeMillis,
) {
    /** Le connecteur « Organisation » reçoit ce qui est lu ici. Vrai : il a changé. */
    var aussi: suspend (List<Message>) -> Boolean = { false }

    private val preferences = contexte.getSharedPreferences("observation", Context.MODE_PRIVATE)
    private val tourSms = Mutex()
    private var purgeA = 0L

    /** Pour rouvrir la conversation tant que sa notification vit ; perdu au redémarrage, sans gravité. */
    private val liens = ConcurrentHashMap<String, PendingIntent>()

    private val notifs get() = preferences.getBoolean("notifications", false)
    private val sms get() = preferences.getBoolean("sms", false)
    private val appels get() = preferences.getBoolean("appels", false)
    private val cochees get() = preferences.getStringSet("applis", null).orEmpty()
    private val jours get() = preferences.getInt("jours", DUREES.first())

    val accesSms
        get() = accorde(Manifest.permission.READ_SMS) && accorde(Manifest.permission.RECEIVE_SMS)

    private val accesNotifications
        get() = contexte.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(contexte, EcouteurNotifications::class.java))

    private fun accorde(permission: String) =
        contexte.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun appliSms() = Telephony.Sms.getDefaultSmsPackage(contexte) ?: "sms"

    private val noms = ConcurrentHashMap<String, String>()

    private fun nomAppli(paquet: String): String = noms.getOrPut(paquet) {
        val paquets = contexte.packageManager
        runCatching { paquets.getApplicationLabel(paquets.getApplicationInfo(paquet, 0)).toString() }
            .getOrDefault(paquet)
    }

    private suspend fun <T> carnet(travail: Carnet.() -> T): T =
        cerveau().avecCoeur { Carnet(it, ZoneId.systemDefault()).travail() }

    // Les sources

    /** Seulement les applis cochées : les autres ne sont même pas lues. */
    suspend fun notifications(liste: List<StatusBarNotification>): Boolean {
        if (!notifs && !appels) return false
        val applis = if (notifs) cochees else emptySet()
        val depuis = preferences.getLong("notifications.depuis", 0)
        val appliSms = appliSms()
        // L'appli des appels : seulement avec « Appels manqués ». Les SMS déjà lus à la source ne le sont pas deux fois.
        val telephonie = appliDAppels()
        val depuisAppels = preferences.getLong("appels.depuis", 0)
        val messages = liste.filter {
            it.packageName != contexte.packageName && !(it.packageName == appliSms && sms && accesSms) &&
                if (it.packageName == telephonie) appels else it.packageName in applis
        }.flatMap { sbn ->
            val appel = sbn.packageName == telephonie
            val canal = if (sbn.packageName == appliSms) "sms" else nomAppli(sbn.packageName)
            val des = if (appel) depuisAppels else depuis
            lireNotification(sbn, canal, telephone::contact).filter { it.at >= des }
                .mapNotNull { enMessage(it, appel) }
                .filter { !appel || it.canal == Canal.APPEL_MANQUE }
        }
        val organise = aussi(messages)
        val retenues = liste.filter { it.packageName in applis && it.packageName != contexte.packageName }
        if (retenues.isEmpty()) return organise
        val brutes = retenues.flatMap { sbn ->
            val canal = if (sbn.packageName == appliSms) "sms" else nomAppli(sbn.packageName)
            val lues = lireNotification(sbn, canal, telephone::contact)
                // Rien d'avant l'activation.
                .filter { it.at >= depuis }
            sbn.notification.contentIntent?.let { lien ->
                lues.forEach { liens["${it.paquet}|${clePersonne(it.qui)}"] = lien }
            }
            lues
        }
        entendu("notifications")
        var neuf = brutes.isNotEmpty() && carnet {
            brutes.count { notification(it, horloge()) } > 0
        }
        // Un SMS envoyé ne s'annonce pas : la notification de l'appli est l'occasion de relire.
        if (retenues.any { it.packageName == appliSms }) neuf = lireSms() || neuf
        // L'effacement n'attend pas que l'application soit ouverte.
        return purgerSiDu() || neuf || organise
    }

    private fun appliDAppels() =
        runCatching { contexte.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()

    suspend fun lireSms(depuisLeDebut: Boolean = false): Boolean = tourSms.withLock {
        if (!sms || !accesSms) return@withLock false
        val curseur = if (depuisLeDebut) 0 else preferences.getLong("sms.curseur", 0)
        // Rien d'avant l'activation, ni d'avant la durée de conservation.
        val depuis = maxOf(preferences.getLong("sms.depuis", horloge()), horloge() - jours * 24 * HEURE)
        // Un téléphone qui refuse la lecture ne doit pas emporter le reste de l'écran.
        val (lus, suite) = withContext(Dispatchers.IO) { runCatching { telephone.sms(curseur, depuis) }.getOrNull() }
            ?: return@withLock false
        if (lus.isEmpty()) {
            preferences.edit().putLong("sms.curseur", maxOf(suite, 0)).apply()
            return@withLock false
        }
        val app = appliSms()
        val organise = aussi(lus.map { enMessage(it) })
        val neuf = carnet { lus.count { sms(it, app, horloge()) } > 0 } || organise
        // Le curseur n'avance qu'une fois tout écrit.
        preferences.edit().putLong("sms.curseur", suite).apply()
        entendu("sms")
        neuf
    }

    private fun entendu(source: String) =
        preferences.edit().putLong("$source.vu", horloge()).remove("$source.dit").apply()

    /** Lit ce qui attend et efface ce qui a expiré. Vrai si des rappels peuvent avoir changé. */
    suspend fun entretenir(): Boolean {
        val lu = lireSms()
        return purgerSiDu() || lu
    }

    /** Au plus une fois par heure. */
    suspend fun purgerSiDu(): Boolean {
        val maintenant = horloge()
        if (maintenant - purgeA < HEURE) return false
        val fait = carnet { purger(jours, maintenant) }
        purgeA = maintenant
        return fait
    }

    // Ce qu'on montre

    suspend fun vue(): Vue = carnet { vue(horloge()) }

    suspend fun rappels(depuis: Long): List<Rappel> = carnet { rappels(horloge()) }
        .filter { it.second >= depuis }
        .map { (colis, quand) ->
            val limite = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE).format(colis.limite)
            Rappel(colis.id, "Un colis à retirer avant le $limite", quand)
        }

    /** [avecApplis] : la liste des applis est longue à lire, seul son écran la demande. */
    fun reglage(avecApplis: Boolean = true): ReglageObservation {
        val paquets = contexte.packageManager
        val appliSms = appliSms()
        val applis = if (!notifs || !avecApplis) emptyList() else {
            val lanceur = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val installees = paquets.queryIntentActivities(lanceur, 0).map { it.activityInfo.packageName }.toSet()
            val proposees = setOf("com.whatsapp", "com.snapchat.android", appliSms).intersect(installees)
            val choisies = cochees
            (installees + choisies - contexte.packageName)
                .map { AppliVue(it, nomAppli(it), it in choisies, it in proposees) }
                .sortedBy { it.nom.lowercase() }
        }
        return ReglageObservation(
            notifications = notifs, accesNotifications = accesNotifications, applis = applis,
            sms = sms, accesSms = accesSms, contacts = accorde(Manifest.permission.READ_CONTACTS), appels = appels,
            jours = jours, restreintPossible = restreintPossible(),
            resume = resume(),
        )
    }

    /** Une source allumée et l'accès Android donné. */
    fun branches() = notifs && accesNotifications && cochees.isNotEmpty() || sms && accesSms

    private fun resume(): String {
        if (!notifs && !sms && !appels) return "Rien n'est branché"
        if ((notifs || appels) && !accesNotifications || sms && !accesSms) return "Accès Android à donner"
        val applis = if (notifs) cochees.map(::nomAppli).sorted() else emptyList()
        val sources = (applis.take(3) + listOfNotNull("SMS".takeIf { sms }, "Appels manqués".takeIf { appels })).distinct()
        if (sources.isEmpty()) return "Aucune appli choisie"
        val dernier = listOf("notifications", "sms").maxOf { preferences.getLong("$it.vu", 0) }
        if (dernier == 0L) return "${sources.joinToString()} · rien reçu encore"
        val zone = ZoneId.systemDefault()
        val quand = Instant.ofEpochMilli(dernier).atZone(zone)
        val moment = if (quand.toLocalDate() == Instant.ofEpochMilli(horloge()).atZone(zone).toLocalDate()) {
            "à ${quand.hour} h ${"%02d".format(quand.minute)}"
        } else {
            "le " + DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE).format(quand)
        }
        return "${sources.joinToString()} · dernier reçu $moment"
    }

    suspend fun repondreNouveau(personne: String, oui: Boolean) {
        carnet { repondreNouveau(personne, oui, horloge()) }
        if (oui) {
            lireSms(depuisLeDebut = true)
            EcouteurNotifications.instance?.relire()
        }
    }

    private fun restreintPossible(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val installeur = runCatching {
            contexte.packageManager.getInstallSourceInfo(contexte.packageName).installingPackageName
        }.getOrNull()
        return installeur != "com.android.vending"
    }

    /** Une phrase si une source active n'a plus d'accès ou plus rien depuis longtemps, tant qu'elle n'a pas été vue. */
    fun alerte(reglage: ReglageObservation): String? {
        fun de(source: String, active: Boolean, acces: Boolean, delai: Long, nom: String): String? {
            if (!active || preferences.getBoolean("$source.dit", false)) return null
            if (!acces) {
                // Jamais reçu : l'accès n'a pas encore été donné, rien n'a été perdu.
                return if (preferences.contains("$source.vu")) "Je n'ai plus accès aux $nom." else null
            }
            val vu = preferences.getLong("$source.vu", preferences.getLong("$source.depuis", horloge()))
            if (horloge() - vu < delai) return null
            val date = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)
                .format(Instant.ofEpochMilli(vu).atZone(ZoneId.systemDefault()))
            return "Plus rien reçu des $nom depuis le $date."
        }
        return de("notifications", reglage.notifications, reglage.accesNotifications, MUET_NOTIFICATIONS, "notifications")
            ?: de("sms", reglage.sms, reglage.accesSms, MUET_SMS, "SMS")
    }

    fun alerteDite() {
        if (alerte(reglage(avecApplis = false)) == null) return
        preferences.edit().putBoolean("notifications.dit", true).putBoolean("sms.dit", true).apply()
    }

    // Les gestes

    private fun activer(source: String, oui: Boolean) {
        val e = preferences.edit().putBoolean(source, oui).remove("$source.vu").remove("$source.dit")
        if (oui) e.putLong("$source.depuis", horloge()) else e.remove("$source.depuis")
        if (source == "sms") e.remove("sms.curseur")
        e.apply()
    }

    fun activerNotifications(oui: Boolean) {
        activer("notifications", oui)
        if (oui) EcouteurNotifications.instance?.relire() else liens.clear()
    }

    fun activerSms(oui: Boolean) = activer("sms", oui)

    fun activerAppels(oui: Boolean) {
        activer("appels", oui)
        if (oui) EcouteurNotifications.instance?.relire()
    }

    fun cocher(paquet: String, oui: Boolean) {
        preferences.edit().putStringSet("applis", if (oui) cochees + paquet else cochees - paquet).apply()
        if (oui) EcouteurNotifications.instance?.relire()
    }

    suspend fun conserver(choix: Int) {
        preferences.edit().putInt("jours", choix.coerceIn(1, JOURS_EXTRAIT_MAX)).apply()
        carnet { purger(jours, horloge()) }
    }

    suspend fun importante(personne: String, oui: Boolean) {
        carnet { importante(personne, oui, horloge()) }
        if (oui) {
            // Ses messages encore là sur le téléphone, depuis l'activation.
            lireSms(depuisLeDebut = true)
            EcouteurNotifications.instance?.relire()
        }
    }

    suspend fun oublierPersonne(personne: String) {
        liens.keys.removeAll { it.endsWith("|$personne") }
        carnet { oublierPersonne(personne, horloge()) }
    }

    suspend fun toutOublier() {
        liens.clear()
        carnet { toutOublier(horloge()) }
    }

    suspend fun cloreColis(id: String) = carnet { cloreColis(id, horloge()) }

    suspend fun clore(attente: Attente) = carnet { clore(attente, horloge()) }

    /** La conversation par sa notification si elle vit encore, sinon l'appli. [ecran] : l'activité visible. */
    fun ouvrir(ecran: Context, attente: Attente) {
        val lien = liens[attente.id]
        if (lien != null) {
            val envoye = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    )
                    lien.send(ecran, 0, null, null, null, null, options.toBundle())
                } else {
                    lien.send()
                }
            }
            if (envoye.isSuccess) return
        }
        ecran.packageManager.getLaunchIntentForPackage(attente.app)?.let { runCatching { ecran.startActivity(it) } }
    }
}
