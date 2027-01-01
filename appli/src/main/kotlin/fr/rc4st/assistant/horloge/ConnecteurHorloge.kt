package fr.rc4st.assistant.horloge

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Origine
import fr.rc4st.assistant.executeurs.Action
import fr.rc4st.assistant.executeurs.EtatSonnerie
import fr.rc4st.assistant.executeurs.Genre
import fr.rc4st.assistant.executeurs.Horloge
import fr.rc4st.assistant.executeurs.Ordre
import fr.rc4st.assistant.executeurs.Panne
import fr.rc4st.assistant.executeurs.Reponse
import fr.rc4st.assistant.executeurs.ServiceHorloge
import fr.rc4st.assistant.executeurs.noterReveilDiffere
import fr.rc4st.assistant.executeurs.rappelDeReveil
import fr.rc4st.assistant.prise.Commande
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** L'Horloge du téléphone, par ses intentions publiques. */
class HorlogeAndroid(private val contexte: Context) : ServiceHorloge {
    private fun envoyer(intention: Intent, libelle: String) {
        intention.putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (libelle.isNotEmpty()) intention.putExtra(AlarmClock.EXTRA_MESSAGE, libelle)
        if (intention.resolveActivity(contexte.packageManager) == null) throw Panne(Genre.INTROUVABLE)
        try {
            contexte.startActivity(intention)
        } catch (e: ActivityNotFoundException) {
            throw Panne(Genre.INTROUVABLE)
        } catch (e: SecurityException) {
            throw Panne(Genre.REFUS)
        }
    }

    override fun reveil(heure: Int, minute: Int, libelle: String) = envoyer(
        Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, heure).putExtra(AlarmClock.EXTRA_MINUTES, minute),
        libelle,
    )

    override fun minuteur(secondes: Int, libelle: String) =
        envoyer(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, secondes), libelle)
}

sealed interface Demande {
    /** Parti vers l'Horloge, sans confirmation possible. [explication] répond à « Pourquoi ? ». */
    data class Envoyee(val message: String, val explication: String?) : Demande
    /** Trop lointain : [chose] rappellera à [rappel] de poser le réveil. */
    data class Differee(val chose: String, val reveil: Long, val rappel: Long) : Demande
    data class SansHorloge(val explication: String?) : Demande
    data class Echec(val message: String, val explication: String?) : Demande
}

class ConnecteurHorloge(
    contexte: Context,
    private val cerveau: () -> CerveauReel,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) {
    private val service = HorlogeAndroid(contexte)

    suspend fun demander(commande: Commande, phrase: String): Demande = cerveau().avecCoeur { c ->
        val maintenant = horloge()
        val zone = fuseau()
        val demande = c.demander(phrase, maintenant).id
        val action = when (commande) {
            is Commande.Minuteur -> Action.LancerMinuteur(commande.secondes, commande.libelle)
            is Commande.Reveil -> {
                val rappel = rappelDeReveil(commande.quand, maintenant, zone)
                if (rappel != null) {
                    val id = UUID.randomUUID().toString()
                    noterReveilDiffere(c, id, demande, commande.quand, rappel, maintenant, zone)
                    return@avecCoeur Demande.Differee(id, commande.quand, rappel)
                }
                val t = Instant.ofEpochMilli(commande.quand).atZone(zone)
                Action.PoserReveil(t.hour, t.minute, "")
            }
        }
        when (val r = Ordre.Autorisation(c, zone).demander(action, Origine.Demande(demande), maintenant)) {
            is Reponse.Refusee -> Demande.Echec("Je n'ai rien demandé à l'Horloge.", null)
            is Reponse.Accordee -> {
                val s = Horloge(c, service, zone).executer(r.ordre, maintenant)
                when (s.etat) {
                    EtatSonnerie.DEMANDE -> Demande.Envoyee(s.resultat.message, s.resultat.evenement)
                    EtatSonnerie.SANS_HORLOGE -> Demande.SansHorloge(s.resultat.evenement)
                    EtatSonnerie.ECHEC -> Demande.Echec(s.resultat.message, s.resultat.evenement)
                }
            }
        }
    }
}
