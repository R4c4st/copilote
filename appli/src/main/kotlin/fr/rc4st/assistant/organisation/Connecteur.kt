package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.executeurs.ServiceAgenda
import fr.rc4st.assistant.modeles.Budget
import fr.rc4st.assistant.modeles.Demande
import fr.rc4st.assistant.modeles.Echec
import fr.rc4st.assistant.modeles.Etat as Reponse
import fr.rc4st.assistant.modeles.Issue
import fr.rc4st.assistant.modeles.Motif
import fr.rc4st.assistant.modeles.Proposition
import fr.rc4st.assistant.modeles.Registre
import fr.rc4st.assistant.modeles.Resultat as ResultatIa
import fr.rc4st.assistant.modeles.claude.configurationClaude
import fr.rc4st.assistant.prise.Rappel
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val JOUR = 86_400_000L
private const val ATTENTE_MAX = 150
private const val ENTRE_DEUX_LECTURES = 2 * 60_000L
private const val SIGNAUX_MAX = 20

/** L'appel à l'IA : [registre] garde les comptes des messages, [plafond] est ce qui reste du mois. */
fun interface PorteIa {
    fun demander(demande: Demande, registre: Registre, plafond: Long, at: Long): ResultatIa?
}

/** Ce que l'écran montre de la lecture par Claude. */
data class VueLecture(
    val reglages: Reglages = Reglages(),
    val correspondants: List<Correspondant> = emptyList(),
    /** En millionièmes de dollar, ce mois-ci. */
    val depense: Long = 0,
    val plafondAtteint: Boolean = false,
)

/**
 * Le connecteur « Organisation » côté appli : ses données sur le disque, un appel à la fois.
 * Lire, écrire, signaler. Il marche sans réseau ; l'IA ne sert qu'à lire les messages cochés.
 */
class ConnecteurOrganisation(
    private val coffret: Coffret,
    /** La copie rangée dans le journal, après une restauration. */
    private val secours: suspend () -> String? = { null },
    /** Les choses qu'Alma avait déjà notées, et leurs événements : demandées une seule fois. */
    private val anciennes: suspend () -> Pair<List<Ancienne>, List<AncienneTrace>> = { emptyList<Ancienne>() to emptyList() },
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) {
    private val tour = Mutex()
    private val lectures = Mutex()
    private var dossier: Dossier? = null
    private var dernierePasse = 0L

    @Volatile
    var signaux: List<Signal> = emptyList()
        private set

    /** Pour qui ne peut pas attendre le disque : ce que coûtent les messages, le plafond choisi, branché ou non. */
    @Volatile
    var depenseMessages = 0L
        private set

    @Volatile
    var plafond = PLAFOND_DEFAUT
        private set

    @Volatile
    var enPlace = true
        private set

    /** Les tâches dont le titre ne part jamais à l'IA. */
    @Volatile
    var recues: Set<String> = emptySet()
        private set

    private fun garder(d: Dossier) {
        recues = d.etat.taches.values.filter { it.recue }.map { it.id }.toSet()
        depenseMessages = depense(d.comptes)
        plafond = d.reglages.plafond
        enPlace = d.reglages.branche
        dossier = d
    }

    private suspend fun charge(): Dossier {
        dossier?.let { return it }
        var d = coffret.lire() ?: secours()?.let(::lireDossier) ?: Dossier()
        if (!d.repris) {
            val (choses, traces) = anciennes()
            d = d.copy(etat = reprendre(d.etat, choses, traces, fuseau()), repris = true)
        }
        coffret.ecrire(d)
        garder(d)
        return d
    }

    private fun enregistrer(d: Dossier) {
        if (d == dossier) return
        coffret.ecrire(d)
        garder(d)
    }

    private fun personnes(d: Dossier) =
        d.correspondants.filter { !it.groupe }.map { Personne(it.nom, it.numero, it.espace, it.cochee) }

    private fun moteur(d: Dossier) = Organisation(fuseau(), d.etat, personnes(d))

    private suspend fun <T> seul(travail: suspend () -> T): T = withContext(Dispatchers.IO) { tour.withLock { travail() } }

    suspend fun dossier(): Dossier = seul { charge() }

    /** Un travail sur le moteur ; ce qu'il a changé est enregistré. */
    suspend fun <T> avec(travail: (Organisation) -> T): T = seul {
        val d = charge()
        val o = moteur(d)
        val r = travail(o)
        enregistrer(d.copy(etat = o.etat))
        r
    }

    suspend fun lire(q: Question): Faits = avec { it.lire(q, horloge()) }

    suspend fun ecrire(g: Geste): Resultat = avec { it.ecrire(g, horloge()) }.also { noter(it.signaux) }

    suspend fun annuler(a: Annulation): Boolean = avec { it.annuler(a, horloge()) }

    suspend fun reglages(changer: (Reglages) -> Reglages) = seul {
        val d = charge()
        val r = changer(d.reglages).let { it.copy(plafond = it.plafond.coerceIn(0, PLAFOND_MAX)) }
        // Coupée : plus un message n'attend de partir.
        enregistrer(d.copy(reglages = r, attente = if (r.lecture && r.accepte) d.attente else emptyList()))
    }

    suspend fun branchee(): Boolean = dossier().reglages.branche

    private fun noter(nouveaux: List<Signal>) {
        if (nouveaux.isNotEmpty()) signaux = (signaux + nouveaux).takeLast(SIGNAUX_MAX)
    }

    // ---- Les messages du téléphone ----

    /** Vrai si une tâche, un colis ou la liste des correspondants a changé. */
    suspend fun recevoir(messages: List<Message>): Boolean = seul {
        val d = charge()
        if (!d.reglages.branche || messages.isEmpty()) return@seul false
        val at = horloge()
        val o = moteur(d)
        val gens = d.correspondants.associateBy { it.cle }.toMutableMap()
        val attente = d.attente.filter { at - it.at <= 3 * JOUR }.toMutableList()
        val nouveaux = mutableListOf<Signal>()
        for (m in messages.sortedBy { it.at }) {
            if (at - m.at > 3 * JOUR) continue
            nouveaux += o.recevoir(m, at).signaux
            if (m.canal == Canal.NOTIFICATION || m.canal == Canal.APPEL_MANQUE || m.qui.isBlank()) continue
            // Le correspondant : reconnu par son numéro, sinon par son nom entier.
            val vu = gens[m.conversation] ?: gens.values.firstOrNull {
                !m.groupe && !it.groupe && m.numero.isNotEmpty() && it.numero.filter(Char::isDigit).takeLast(9) ==
                    m.numero.filter(Char::isDigit).takeLast(9)
            }
            val c = (vu ?: Correspondant(m.qui.trim(), m.numero, m.groupe))
                .let { it.copy(numero = it.numero.ifEmpty { m.numero }, vu = maxOf(it.vu, m.at)) }
            gens[c.cle] = c
            if (d.reglages.lecture && d.reglages.accepte && c.cochee && m !in attente) attente += m
        }
        noter(nouveaux)
        // Les cochés restent ; des autres, les cent derniers.
        val (coches, libres) = gens.values.partition { it.cochee }
        val neuf = d.copy(
            etat = o.etat, correspondants = coches + libres.sortedByDescending { it.vu }.take(100),
            attente = attente.takeLast(ATTENTE_MAX),
        )
        val change = neuf != d
        enregistrer(neuf)
        change
    }

    suspend fun cocher(cle: String, oui: Boolean) = seul {
        val d = charge()
        val gens = d.correspondants.map { if (it.cle == cle) it.copy(cochee = oui) else it }
        val coches = gens.filter { it.cochee }.map { it.cle }.toSet()
        enregistrer(d.copy(correspondants = gens, attente = d.attente.filter { it.conversation in coches }))
    }

    suspend fun oublierMessages() = seul {
        val d = charge()
        val o = moteur(d)
        o.oublierMessages()
        signaux = emptyList()
        enregistrer(d.copy(etat = o.etat, correspondants = emptyList(), attente = emptyList()))
    }

    // ---- La lecture par Claude ----

    private fun registre(comptes: MutableMap<String, String>) = object : Registre {
        override fun lire(cle: String) = comptes[cle]
        override fun ecrire(cle: String, valeur: String) {
            comptes[cle] = valeur
        }
    }

    private fun depense(comptes: Map<String, String>): Long =
        Budget(configurationClaude(fuseau()), {}, registre(comptes.toMutableMap())).depense(horloge())

    suspend fun depense(): Long = depense(dossier().comptes)

    suspend fun vueLecture(depenseAlma: Long): VueLecture {
        val d = dossier()
        val messages = depense(d.comptes)
        return VueLecture(
            d.reglages, d.correspondants.sortedWith(compareByDescending<Correspondant> { it.cochee }.thenByDescending { it.vu }),
            messages, depenseAlma + messages >= d.reglages.plafond,
        )
    }

    /**
     * Fait lire par Claude ce qui attend, par paquets de cinq conversations. [depenseAlma] : ce que le reste a
     * déjà coûté ce mois. [forcer] : sans attendre le délai entre deux lectures. Vrai si quelque chose a changé.
     */
    suspend fun lireParClaude(porte: PorteIa, depenseAlma: Long, forcer: Boolean = false): Boolean = lectures.withLock {
        val at = horloge()
        if (!forcer && at - dernierePasse < ENTRE_DEUX_LECTURES) return@withLock false
        var change = false
        val fils = seul {
            val d = charge()
            val r = d.reglages
            if (!r.branche || !r.accepte || !r.lecture || d.attente.isEmpty()) return@seul emptyList()
            val groupes = d.correspondants.filter { it.groupe && it.cochee }.map { it.nom }.toSet()
            moteur(d).aEnvoyer(d.attente, emptyList(), "", ReglageEnvoi(actif = true, groupes = groupes), at)
        }
        if (fils.isEmpty()) return@withLock false
        dernierePasse = at
        for (paquet in paquets(fils)) {
            // Les réglages peuvent avoir changé pendant l'appel précédent : la coupure est immédiate.
            val d = dossier()
            if (!d.reglages.lecture) break
            val jour = "jour ${at.jour(fuseau())}"
            val faites = d.comptes[jour]?.toIntOrNull() ?: 0
            if (faites >= LECTURES_PAR_JOUR) break
            val comptes = d.comptes.filterKeys { !it.startsWith("jour ") }.toMutableMap()
            val reste = d.reglages.plafond - depenseAlma
            val demande = demandeLecture(paquet, at, fuseau())
            val r = if (reste <= 0) Echec(Motif.PLAFOND) else {
                withContext(Dispatchers.IO) { porte.demander(demande, registre(comptes), reste, at) }
            }
            if (r == null) break
            comptes[jour] = (faites + 1).toString()
            seul {
                val actuel = charge()
                val o = moteur(actuel)
                // Jamais deux fois le même message, sauf si rien n'est parti.
                val parti = r is Proposition || r is Echec && r.issue != null &&
                    r.issue !in setOf(Issue.INJOIGNABLE, Issue.CLE_INVALIDE, Issue.QUOTA)
                if (parti) o.partis(paquet, at)
                if (r is Proposition && r.etat == Reponse.COMPLETE) {
                    lireAvis(r.texte, paquet.map { it.id }.toSet())?.let { noter(o.appliquer(it, paquet, at).signaux) }
                }
                change = change || o.etat.taches != actuel.etat.taches || o.etat.pile != actuel.etat.pile
                enregistrer(actuel.copy(etat = o.etat, comptes = comptes))
            }
            if (r !is Proposition) break
        }
        change
    }

    // ---- L'agenda ----

    /**
     * Le Fil glisse, puis le bras met l'agenda d'accord. [cible] nulle : pas d'agenda où écrire, rien ne part.
     * [blocs] : les rendez-vous, pour ne rien faire glisser dessus.
     */
    suspend fun synchroniser(service: ServiceAgenda, cible: String?, depuis: Long, blocs: List<Bloc> = emptyList()): Boolean = seul {
        val d = charge()
        if (!d.reglages.branche) return@seul false
        val at = horloge()
        val o = moteur(d)
        o.glisser(blocs, at)
        o.purger(at)
        val glisse = o.etat.taches != d.etat.taches
        try {
            if (cible != null) {
                BrasAgenda(service).synchroniser(o, cible, depuis, at, d.reglages.toutAgenda) {
                    enregistrer(charge0().copy(etat = o.etat))
                }
            }
        } finally {
            enregistrer(charge0().copy(etat = o.etat))
        }
        glisse
    }

    private fun charge0() = dossier!!

    suspend fun retirerDeLAgenda(service: ServiceAgenda) = seul {
        val d = charge()
        val o = moteur(d)
        BrasAgenda(service).retirerTout(o) { enregistrer(charge0().copy(etat = o.etat)) }
    }

    /** La veille de la date limite à 10 h ; connu plus tard, aussitôt. */
    suspend fun rappelsColis(depuis: Long): List<Rappel> {
        val d = dossier()
        if (!d.reglages.branche) return emptyList()
        val format = DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE)
        return d.etat.colis.filter { it.ouvert && it.limite != null && (it.statut == Statut.DISPO || it.code.isNotEmpty()) }
            .mapNotNull { c ->
                val veille = c.limite!!.minusDays(1).atTime(10, 0).atZone(fuseau()).toInstant().toEpochMilli()
                val quand = maxOf(veille, c.premier + 2 * 60_000L)
                if (quand < depuis || quand.jour(fuseau()) > c.limite) null
                else Rappel("colis:org:${c.id}", "Un colis à retirer avant le ${format.format(c.limite)}", quand)
            }
    }

    // ---- Sauvegarde ----

    /** Ce qui part dans la sauvegarde : sans les messages en attente. */
    suspend fun instantane(): String = seul { ecrireDossier(charge().copy(attente = emptyList(), comptes = emptyMap())) }

    /** Les données ont été remplacées : on repart de la copie du journal restauré. */
    suspend fun oublier() = seul {
        coffret.effacer()
        dossier = null
        signaux = emptyList()
        recues = emptySet()
    }
}
