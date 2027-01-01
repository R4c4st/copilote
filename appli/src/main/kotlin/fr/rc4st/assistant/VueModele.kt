package fr.rc4st.assistant

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.rc4st.assistant.cerveau.ContenuIllisible
import fr.rc4st.assistant.cerveau.FichierCorrompu
import fr.rc4st.assistant.cle.CleIllisible
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.analyser
import fr.rc4st.assistant.ui.Bandeau
import fr.rc4st.assistant.ui.ChoixDate
import fr.rc4st.assistant.ui.Ecran
import fr.rc4st.assistant.ui.EtatUi
import fr.rc4st.assistant.ui.Panneau
import fr.rc4st.assistant.ui.instantDe
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class VueModele(application: Application) : AndroidViewModel(application) {
    private val appli = application as Appli
    private val cerveau: Cerveau get() = appli.cerveau
    private val tour = Mutex()
    private var effacement: Job? = null
    private var enTrainDeNoter = false

    var etat by mutableStateOf(EtatUi(System.currentTimeMillis(), ZoneId.systemDefault()))
        private set

    init {
        viewModelScope.launch { appli.changements.collect { rafraichir() } }
    }

    fun changer(f: (EtatUi) -> EtatUi) {
        etat = f(etat)
    }

    /** Un geste à la fois, dans l'ordre ; les pannes de lecture mènent à l'écran d'erreur. */
    private fun agir(travail: suspend () -> Unit): Job =
        viewModelScope.launch {
            tour.withLock {
                try {
                    travail()
                } catch (e: FichierCorrompu) {
                    changer { it.copy(erreur = "Le journal est abîmé ou ne correspond pas à la clé.") }
                } catch (e: ContenuIllisible) {
                    changer { it.copy(erreur = "Une partie du journal ne se déchiffre pas.") }
                } catch (e: CleIllisible) {
                    changer { it.copy(erreur = e.message) }
                } catch (e: Exception) {
                    Log.e("ecran", e.javaClass.simpleName)
                    montrer(Bandeau("Ça n'a pas marché. Réessaie."))
                }
            }
        }

    private suspend fun lire() {
        val maintenant = System.currentTimeMillis()
        val flux = cerveau.flux(maintenant)
        val rappels = cerveau.rappelsAVenir(maintenant)
        val coupes = if (etat.ecran == Ecran.Reglages) cerveau.sensCoupes() else etat.sensCoupes
        changer {
            it.copy(
                maintenant = maintenant, zone = ZoneId.systemDefault(),
                flux = flux, rappels = rappels, sensCoupes = coupes, pret = true, erreur = null,
            )
        }
    }

    fun rafraichir() {
        agir { lire() }
    }

    /** Après une écriture : relire, puis remettre les alarmes d'accord. */
    private suspend fun apresEcriture() {
        lire()
        appli.rappels.replanifier()
    }

    private fun montrer(bandeau: Bandeau) {
        effacement?.cancel()
        changer { it.copy(bandeau = bandeau) }
        effacement = viewModelScope.launch {
            delay(6_000)
            changer { it.copy(bandeau = null) }
        }
    }

    fun noter(apres: () -> Unit) {
        val texte = (etat.panneau as? Panneau.Saisie)?.texte?.trim().orEmpty()
        if (texte.isEmpty() || enTrainDeNoter) return
        enTrainDeNoter = true
        // La saisie reste là tant que ce n'est pas écrit : un échec ne perd pas la phrase.
        agir {
            val maintenant = System.currentTimeMillis()
            val a = analyser(texte, maintenant, ZoneId.systemDefault())
            val id = cerveau.noter(a.titre, a.prevue)
            changer { it.copy(panneau = Panneau.Notee(id, a.titre, a.prevue, a.suppositions)) }
            apresEcriture()
            if (a.prevue != null) apres()
        }.invokeOnCompletion { enTrainDeNoter = false }
    }

    fun annulerNote() {
        val p = etat.panneau as? Panneau.Notee ?: return
        changer { it.copy(panneau = null) }
        agir {
            cerveau.oublier(p.id)
            appli.rappels.retirer(p.id)
            apresEcriture()
        }
    }

    fun corrigerDate(choix: ChoixDate, instant: Long? = instantDe(choix, etat.maintenant, etat.zone)) {
        val p = etat.panneau as? Panneau.Notee ?: return
        if (choix == ChoixDate.SANS_DATE) {
            agir {
                // Retirer une date, c'est noter à nouveau : le cerveau ne « déplanifie » pas.
                cerveau.oublier(p.id)
                appli.rappels.retirer(p.id)
                val id = cerveau.noter(p.titre, null)
                changer { it.copy(panneau = Panneau.Notee(id, p.titre, null)) }
                apresEcriture()
            }
        } else if (instant != null) {
            changer { it.copy(panneau = p.copy(prevue = instant, suppositions = emptySet(), dateOuverte = false)) }
            agir {
                cerveau.planifier(p.id, instant)
                appli.rappels.retirer(p.id)
                apresEcriture()
            }
        }
    }

    private fun chose(): Chose? = (etat.panneau as? Panneau.UneChose)?.chose

    private fun surLaChose(message: String?, acte: suspend (String) -> Unit) {
        val c = chose() ?: return
        changer { it.copy(panneau = null) }
        agir {
            acte(c.id)
            appli.rappels.retirer(c.id)
            apresEcriture()
            if (message != null) montrer(Bandeau(message, annuler = c.id))
        }
    }

    fun fait() = surLaChose("Fait") { cerveau.faire(it) }

    fun abandonner() = surLaChose("Abandonné") { cerveau.abandonner(it) }

    fun oublier() = surLaChose(null) { cerveau.oublier(it) }

    fun reporter(instant: Long, raison: String?) = surLaChose(null) { cerveau.reporter(it, instant, raison) }

    fun annuler(id: String) {
        changer { it.copy(bandeau = null) }
        agir {
            cerveau.rouvrir(id)
            apresEcriture()
        }
    }

    private fun expliquer(cle: String, constat: Boolean) = agir {
        val contenu = cerveau.pourquoi(cle)
        changer { it.copy(panneau = null, ecran = Ecran.Explication(cle, constat, contenu, it.ecran)) }
        if (constat && contenu != null) cerveau.noterMontre(cle)
    }

    fun pourquoiChose() {
        chose()?.let { expliquer(it.id, constat = false) }
    }

    fun pourquoiConstat(cle: String) {
        expliquer(cle, constat = true)
    }

    fun constatAffiche(cle: String) {
        agir { cerveau.noterMontre(cle) }
    }

    fun juger(cle: String, jugement: Jugement) {
        agir {
            val message = cerveau.juger(cle, jugement)
            changer { it.copy(ecran = Ecran.LesFlux) }
            lire()
            if (message != null) montrer(Bandeau(message))
        }
    }

    fun repondre(question: String, choix: String) {
        agir {
            cerveau.repondre(question, choix)
            lire()
        }
    }

    fun reprendreSens(id: String) {
        agir {
            cerveau.reprendreSens(id)
            lire()
        }
    }
}
