package fr.rc4st.assistant.maison

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Base64
import android.util.Log
import fr.rc4st.assistant.Appli
import fr.rc4st.assistant.MainActivity
import fr.rc4st.assistant.R
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Effet
import fr.rc4st.assistant.cerveau.Origine
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.executeurs.Action
import fr.rc4st.assistant.executeurs.Appareil
import fr.rc4st.assistant.executeurs.ClientMaison
import fr.rc4st.assistant.executeurs.Compte
import fr.rc4st.assistant.executeurs.Issue
import fr.rc4st.assistant.executeurs.Jeton
import fr.rc4st.assistant.executeurs.Maison
import fr.rc4st.assistant.executeurs.Ordre
import fr.rc4st.assistant.executeurs.PanneMaison
import fr.rc4st.assistant.executeurs.Reponse
import fr.rc4st.assistant.executeurs.Retour
import fr.rc4st.assistant.executeurs.ServiceMaison
import fr.rc4st.assistant.executeurs.Souci
import fr.rc4st.assistant.executeurs.adresseMaison
import fr.rc4st.assistant.executeurs.consigner
import fr.rc4st.assistant.executeurs.degres
import fr.rc4st.assistant.prise.Candidat
import fr.rc4st.assistant.prise.GesteMaison
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REGLE = "retour-chauffage"
private const val CANAL = "maison"
private const val RETARD_MAX = 12 * 3_600_000L

/** Ce qui est réglé sur le téléphone. Le jeton n'en fait pas partie. */
data class ReglageMaison(
    val branchee: Boolean = false,
    val locale: String = "",
    val dehors: String = "",
    /** Les appareils cochés ; aucun par défaut. */
    val permis: List<Candidat> = emptyList(),
    val baisser: Boolean = false,
)

/** Ce que la maison dit d'elle, le temps de l'écran. */
data class VueMaison(
    val chargement: Boolean = false,
    val appareils: List<Appareil> = emptyList(),
    val pieces: Map<String, String> = emptyMap(),
    val erreur: String? = null,
    val alerte: String? = null,
    /** Change à chaque lecture : l'écran repart de ce que dit la maison. */
    val lecture: Int = 0,
)

/** [annulable] : le compte rendu à défaire, pour le chauffage. */
data class CompteRendu(val issue: Issue, val message: String, val evenement: String? = null, val annulable: String? = null) {
    val reussi get() = issue == Issue.FAITE
}

sealed interface Branchement {
    data class Fait(val remarque: String?) : Branchement
    data class Refuse(val message: String) : Branchement
}

private data class Fin(val quand: Long, val cibles: List<String>, val consigne: Double, val avant: String)

private const val EXPIRE = "Le certificat de l'adresse à la maison a expiré."

/**
 * Le connecteur de la maison : les adresses, le jeton chiffré par une clé à part, la liste permise,
 * et les actions. Rien de tout cela n'est sauvegardé ni écrit dans le journal, hormis ce qui a été fait.
 */
class ConnecteurMaison(
    private val contexte: Context,
    private val cerveau: () -> CerveauReel,
    private val emballeur: Emballeur = TrousseauAndroid("maison"),
    private val ouvrir: (List<String>, Jeton) -> ServiceMaison = { a, j -> ClientMaison(a, j) },
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
    private val attendre: (Long) -> Unit = Thread::sleep,
) {
    private val preferences = contexte.getSharedPreferences("maison", Context.MODE_PRIVATE)
    private val tour = Mutex()
    private var lectures = 0

    fun reglage() = ReglageMaison(
        branchee = preferences.contains("jeton"),
        locale = preferences.getString("locale", "").orEmpty(),
        dehors = preferences.getString("dehors", "").orEmpty(),
        permis = preferences.getString("permis", "").orEmpty().lines().mapNotNull {
            val c = it.split('\t')
            if (c.size == 3) Candidat(c[0], c[1], c[2]) else null
        },
        baisser = preferences.getBoolean("baisser", false),
    )

    private suspend fun <T> seul(travail: suspend () -> T): T = withContext(Dispatchers.IO) { tour.withLock { travail() } }

    private fun jeton(): Jeton? = try {
        preferences.getString("jeton", null)?.let {
            Jeton.lire(emballeur.deballer(Base64.decode(it, Base64.NO_WRAP)).toString(Charsets.UTF_8))
        }
    } catch (e: Exception) {
        Log.e("maison", e.javaClass.simpleName)
        null
    }

    private fun service(): ServiceMaison? {
        val r = reglage()
        val jeton = jeton() ?: return null
        return ouvrir(listOf(r.locale, r.dehors).filter { it.isNotEmpty() }, jeton)
    }

    private val illisible = "Le jeton ne se lit plus : ressaisis-le dans les réglages."

    suspend fun brancher(locale: String, dehors: String, saisie: String): Branchement = seul {
        val ici = adresseMaison(locale) ?: return@seul Branchement.Refuse(Souci.ADRESSE.message)
        val loin = if (dehors.isBlank()) {
            ""
        } else {
            adresseMaison(dehors) ?: return@seul Branchement.Refuse(Souci.ADRESSE.message)
        }
        val jeton = Jeton.lire(saisie) ?: return@seul Branchement.Refuse("Ce jeton n'a pas la bonne forme.")
        val essais = listOf("À la maison" to ici, "Du dehors" to loin).filter { it.second.isNotEmpty() }.map { (ou, adresse) ->
            ou to try {
                ouvrir(listOf(adresse), jeton).verifier()
                null
            } catch (p: PanneMaison) {
                p.souci
            }
        }
        // Une adresse qui répond mal est refusée ; une adresse muette peut attendre, si l'autre répond.
        val grave = essais.firstOrNull { it.second == Souci.JETON || it.second == Souci.PAS_HA }
            ?: essais.first().takeIf { essais.all { e -> e.second != null } }
        if (grave != null) return@seul Branchement.Refuse("${grave.first} : ${grave.second!!.message}")
        val chiffre = try {
            Base64.encodeToString(emballeur.emballer(saisie.trim().toByteArray()), Base64.NO_WRAP)
        } catch (e: Exception) {
            return@seul Branchement.Refuse("Le téléphone n'a pas pu protéger le jeton.")
        }
        preferences.edit().putString("locale", ici).putString("dehors", loin).putString("jeton", chiffre)
            .remove("sansPieces").commit()
        Branchement.Fait(essais.firstOrNull { it.second != null }?.let { "${it.first} : ${it.second!!.message}" })
    }

    /** [avecPieces] : pour les réglages seulement, le panneau se sert des pièces gardées. */
    suspend fun voir(avecPieces: Boolean = true): VueMaison = seul {
        val service = service() ?: return@seul VueMaison(erreur = illisible)
        try {
            val appareils = service.etats()
            // Un refus n'est demandé qu'une fois : Home Assistant le compte comme une connexion ratée.
            val demander = avecPieces && !preferences.getBoolean("sansPieces", false)
            val lues = if (demander) service.pieces() else emptyMap()
            if (lues == null) preferences.edit().putBoolean("sansPieces", true).commit()
            val pieces = reglage().permis.associate { it.id to it.piece } + lues.orEmpty()
            // Les noms gardés suivent ceux de la maison.
            garder(reglage().permis.map { c ->
                appareils.firstOrNull { it.id == c.id }?.let { Candidat(c.id, it.nom, pieces[c.id] ?: c.piece) } ?: c
            })
            VueMaison(
                appareils = appareils, pieces = pieces, alerte = EXPIRE.takeIf { service.certificatExpire },
                lecture = ++lectures,
            )
        } catch (p: PanneMaison) {
            VueMaison(erreur = p.souci.message, lecture = ++lectures)
        }
    }

    private fun garder(permis: List<Candidat>) {
        // Une tabulation ou un retour à la ligne dans un nom ne doit pas changer la liste.
        fun net(s: String) = s.replace(Regex("\\s"), " ")
        preferences.edit().putString("permis", permis.joinToString("\n") { "${it.id}\t${net(it.nom)}\t${net(it.piece)}" }).commit()
    }

    /** Coche ou décoche des appareils vus dans [vue]. */
    fun permettre(ids: Collection<String>, oui: Boolean, vue: VueMaison) {
        val garde = reglage().permis.filter { it.id !in ids }
        val ajout = if (!oui) {
            emptyList()
        } else {
            vue.appareils.filter { it.id in ids }.map { Candidat(it.id, it.nom, vue.pieces[it.id].orEmpty()) }
        }
        garder((garde + ajout).sortedBy { it.id })
    }

    fun baisser(oui: Boolean) {
        preferences.edit().putBoolean("baisser", oui).commit()
    }

    /** Efface les adresses, le jeton, sa clé, la liste et les retours prévus. */
    suspend fun oublier() = seul {
        gestionnaire().cancel(alarme())
        preferences.edit().clear().commit()
        runCatching { (emballeur as? TrousseauAndroid)?.detruire() }
        Unit
    }

    suspend fun executer(geste: GesteMaison, phrase: String): CompteRendu {
        val aucun = CompteRendu(Issue.REFUSEE, "Aucun thermostat permis : je n'ai rien fait.")
        val action = when (geste) {
            is GesteMaison.Eclairer -> Action.Eclairer(geste.ids, geste.allumer, geste.intensite)
            is GesteMaison.Scene -> Action.LancerScene(geste.id)
            is GesteMaison.Regler -> Action.ReglerChauffage(geste.ids, geste.degres, geste.minutes)
            is GesteMaison.Auto -> if (geste.ids.isEmpty()) return aucun else Action.ChauffageAuto(geste.ids)
            is GesteMaison.Combien -> return if (geste.ids.isEmpty()) aucun else combien(geste.ids)
            GesteMaison.Partir -> Action.JePars(reglage().baisser)
        }
        return agir(action, phrase)
    }

    private suspend fun combien(ids: List<String>): CompteRendu = seul {
        val service = service() ?: return@seul CompteRendu(Issue.ECHOUEE, illisible)
        try {
            val lignes = service.etats().filter { it.id in ids }.sortedBy { it.nom }.map { t ->
                val la = t.temperature?.let(::degres) ?: "température inconnue"
                "${t.nom} : $la" + t.consigne?.let { " (consigne ${degres(it)})" }.orEmpty()
            }
            if (lignes.isEmpty()) {
                CompteRendu(Issue.ECHOUEE, "Thermostat introuvable dans la maison.")
            } else {
                CompteRendu(Issue.FAITE, lignes.joinToString("\n"))
            }
        } catch (p: PanneMaison) {
            CompteRendu(Issue.ECHOUEE, p.souci.message)
        }
    }

    /** Défait une action sur le chauffage, d'après son compte rendu. */
    suspend fun annuler(evenement: String): CompteRendu {
        val avant = cerveau().avecCoeur { c ->
            c.extraire(fr.rc4st.assistant.cerveau.Sensibilite.entries.toSet(), horloge())
                .firstOrNull { it.id == evenement }?.contenu?.get("avant")
        } ?: return CompteRendu(Issue.REFUSEE, "Rien à annuler.")
        return agir(Action.AnnulerChauffage(avant), "Annuler le réglage du chauffage")
    }

    /**
     * Une demande, un ordre, une action, un compte rendu. La maison est jointe hors du verrou du cerveau :
     * une maison lente ne retarde ni l'écran ni les rappels.
     */
    private suspend fun agir(action: Action, phrase: String): CompteRendu = seul {
        val service = service() ?: return@seul CompteRendu(Issue.ECHOUEE, illisible)
        val at = horloge()
        val reponse = cerveau().avecCoeur { c ->
            val demande = c.demander(phrase, at).id
            Ordre.Autorisation(c, fuseau()).demander(action, Origine.Demande(demande), at)
        }
        if (reponse !is Reponse.Accordee) return@seul CompteRendu(Issue.REFUSEE, "Pas permis : je n'ai rien fait.")
        val compte = jouer(service, reponse.ordre, at)
        val resultat = cerveau().avecCoeur { c -> consigner(c, reponse.ordre, compte, at) }
        suivreFins(action, compte)
        val message = compte.message + if (service.certificatExpire) " $EXPIRE" else ""
        CompteRendu(compte.issue, message, resultat.evenement, resultat.evenement.takeIf { compte.avant != null })
    }

    private fun jouer(service: ServiceMaison, ordre: Ordre, at: Long): Compte =
        Maison(service, reglage().permis.map { it.id }.toSet(), fuseau(), attendre).executer(ordre, at)

    private fun lireFins() = preferences.getString("fins", "").orEmpty().split('¤').mapNotNull {
        val c = it.split('§')
        if (c.size == 4) Fin(c[0].toLong(), c[1].split(','), c[2].toDouble(), c[3]) else null
    }

    private fun ecrireFins(fins: List<Fin>) {
        // Des séparateurs que les réglages (en XML) savent écrire.
        val texte = fins.joinToString("¤") { "${it.quand}§${it.cibles.joinToString(",")}§${it.consigne}§${it.avant}" }
        preferences.edit().putString("fins", texte).commit()
        replanifier(fins)
    }

    /** Un nouveau réglage remplace le retour prévu pour les mêmes thermostats. */
    private fun suivreFins(action: Action, compte: Compte) {
        if (compte.issue == Issue.ECHOUEE || compte.issue == Issue.REFUSEE) return
        val touches = when (action) {
            is Action.ReglerChauffage -> action.cibles
            is Action.ChauffageAuto -> action.cibles
            is Action.AnnulerChauffage -> action.avant.lines().map { it.substringBefore('\t') }
            else -> return
        }.toSet()
        val restent = lireFins().mapNotNull { f ->
            val cibles = f.cibles - touches
            if (cibles.isEmpty()) null else f.copy(cibles = cibles)
        }
        val nouveau = compte.retour?.let { r: Retour -> Fin(r.quand, r.cibles, r.consigne, r.avant) }
        ecrireFins(restent + listOfNotNull(nouveau))
    }

    private fun gestionnaire() = contexte.getSystemService(AlarmManager::class.java)

    private fun alarme(): PendingIntent = PendingIntent.getBroadcast(
        contexte, 0, Intent(contexte, RecepteurChauffage::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun replanifier(fins: List<Fin>) {
        val g = gestionnaire()
        val prochaine = fins.minOfOrNull { it.quand } ?: return g.cancel(alarme())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || g.canScheduleExactAlarms()) {
            g.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prochaine, alarme())
        } else {
            g.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prochaine, alarme())
        }
    }

    /** Après un redémarrage : l'alarme est reposée ; passée, elle sonne aussitôt. */
    fun replanifier() = replanifier(lireFins())

    /** Les durées arrivées à leur fin. Rend ce qu'il faut dire quand le chauffage n'a pas pu être remis. */
    suspend fun finirDurees(): String? = seul {
        val at = horloge()
        val (dues, reste) = lireFins().partition { it.quand <= at + 60_000 }
        // Retirées d'abord : une panne ne doit pas les faire rejouer plus tard.
        ecrireFins(reste)
        var dire: String? = null
        for (fin in dues) {
            val service = service()
            if (service == null || at - fin.quand > RETARD_MAX) {
                dire = "Je n'ai pas remis le chauffage après la durée demandée."
                continue
            }
            val action = Action.FinDeDuree(fin.cibles, fin.consigne, fin.avant)
            val reponse = cerveau().avecCoeur { c ->
                if (c.etat(at).regles[REGLE]?.effet != Effet.Autoriser(action.type)) {
                    c.poserRegle(REGLE, "Remettre le chauffage après une durée demandée", Effet.Autoriser(action.type), at)
                }
                Ordre.Autorisation(c, fuseau()).demander(action, Origine.ParRegle(REGLE), at)
            }
            if (reponse !is Reponse.Accordee) continue
            val compte = jouer(service, reponse.ordre, at)
            cerveau().avecCoeur { c -> consigner(c, reponse.ordre, compte, at) }
            if (compte.issue != Issue.FAITE) dire = compte.message
        }
        dire
    }
}

fun prevenirChauffage(contexte: Context, message: String) {
    val gestionnaire = contexte.getSystemService(NotificationManager::class.java)
    gestionnaire.createNotificationChannel(NotificationChannel(CANAL, "Maison", NotificationManager.IMPORTANCE_DEFAULT))
    val ouvrir = PendingIntent.getActivity(
        contexte, 0, Intent(contexte, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )
    val n = Notification.Builder(contexte, CANAL)
        .setSmallIcon(R.drawable.etoiles)
        .setContentTitle("Chauffage")
        .setContentText(message)
        .setStyle(Notification.BigTextStyle().bigText(message))
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(ouvrir)
        .setAutoCancel(true)
    gestionnaire.notify(CANAL, 1, n.build())
}

class RecepteurChauffage : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appli = context.applicationContext as Appli
        val attente = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                appli.maison.finirDurees()?.let { prevenirChauffage(appli, it) }
            } catch (e: Exception) {
                Log.e("maison", e.javaClass.simpleName)
                prevenirChauffage(appli, "Je n'ai pas pu remettre le chauffage après la durée demandée.")
            } finally {
                attente.finish()
            }
        }
    }
}
