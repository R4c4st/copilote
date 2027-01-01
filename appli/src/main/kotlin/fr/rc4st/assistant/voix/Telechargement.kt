package fr.rc4st.assistant.voix

import fr.rc4st.voix.Annule
import fr.rc4st.voix.Modele
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** [MOBILE] : tout réseau facturé à l'usage. */
enum class Reseau { AUCUN, WIFI, MOBILE }

/** Les poids d'Estelle : là, en partie là, ou en route. */
data class Transfert(
    val installee: Boolean = false,
    val recu: Long = 0,
    val total: Long = Modele.FICHIERS.sumOf { it.taille },
    val enCours: Boolean = false,
    val message: String? = null,
)

/** Ce que les réglages montrent d'Estelle. */
data class VueEstelle(
    val transfert: Transfert = Transfert(),
    val wifiSeul: Boolean = true,
    /** Alma parle avec Estelle plutôt qu'avec la voix du téléphone. */
    val choisie: Boolean = false,
    /** Millisecondes jusqu'au premier son de la dernière phrase. */
    val premierSon: Long? = null,
    /** On demande de confirmer « Supprimer ». */
    val suppression: Boolean = false,
    /** Ce que « Essayer » a donné, quand il n'y a rien à entendre. */
    val essai: String? = null,
)

/** Le téléchargement de la voix, lancé à la main. Un seul à la fois, reprenable. */
class Telechargement(
    private val dossier: File,
    private val reseau: () -> Reseau,
    /** Exécute hors du fil d'écran, une tâche à la fois. */
    private val ailleurs: (() -> Unit) -> Unit,
    private val reussi: () -> Unit,
    private val fichiers: List<fr.rc4st.voix.Fichier> = Modele.FICHIERS,
    private val recevoir: ((Long, Long) -> Unit, () -> Boolean) -> Unit = { avancement, annule ->
        Modele.telecharger(dossier, avancement, annule)
    },
) {
    private val total = fichiers.sumOf { it.taille }
    private var courant: AtomicBoolean? = null

    val etat = MutableStateFlow(lire())

    private fun lire(message: String? = null): Transfert {
        val installee = Modele.present(dossier, fichiers)
        val recu = fichiers.sumOf { f ->
            maxOf(File(dossier, f.nom).length(), File(dossier, f.nom + ".part").length()).coerceAtMost(f.taille)
        }
        return Transfert(installee, recu, total, message = message)
    }

    private fun refus(wifiSeul: Boolean): String? = when (reseau()) {
        Reseau.AUCUN -> "Pas de réseau. Ce qui est reçu est gardé."
        Reseau.MOBILE -> if (wifiSeul) "Pas de Wi-Fi. Ce qui est reçu est gardé." else null
        Reseau.WIFI -> null
    }

    @Synchronized
    fun lancer(wifiSeul: Boolean) {
        if (courant != null || etat.value.installee) return
        refus(wifiSeul)?.let { m -> etat.value = lire(m); return }
        if (dossier.apply { mkdirs() }.usableSpace < total - etat.value.recu) {
            etat.value = lire("Pas assez de place sur le téléphone.")
            return
        }
        val annule = AtomicBoolean(false)
        courant = annule
        etat.value = lire().copy(enCours = true)
        ailleurs {
            var coupe: String? = null
            val message = try {
                if (!annule.get()) {
                    recevoir({ recu, _ -> etat.update { if (annule.get()) it else it.copy(recu = recu) } }) {
                        // Le Wi-Fi peut partir en route : on ne continue pas sur le forfait.
                        coupe = coupe ?: refus(wifiSeul)
                        annule.get() || coupe != null
                    }
                }
                null
            } catch (e: Annule) {
                coupe
            } catch (e: IOException) {
                coupe ?: "Téléchargement interrompu. Ce qui est reçu est gardé."
            } catch (e: Throwable) {
                "Téléchargement impossible."
            }
            synchronized(this) {
                // Annulé puis relancé : la suite appartient au nouveau.
                if (courant === annule) courant = null else if (courant != null) return@ailleurs
                val suite = lire(message)
                // Avant de l'annoncer : qui l'apprend trouve déjà Estelle choisie.
                if (suite.installee && !annule.get()) reussi()
                etat.value = suite
            }
        }
    }

    /** Ce qui est reçu reste, pour reprendre. */
    @Synchronized
    fun annuler() {
        val a = courant ?: return
        a.set(true)
        courant = null
        etat.update { it.copy(enCours = false, message = null) }
    }

    fun supprimer() {
        annuler()
        ailleurs {
            Modele.supprimer(dossier, fichiers)
            etat.value = lire()
        }
    }
}
