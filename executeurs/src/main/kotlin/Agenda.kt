package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.Chose
import fr.rc4st.assistant.cerveau.EtatChose
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.TYPE_QUESTION
import fr.rc4st.assistant.cerveau.choseAbandonnee
import fr.rc4st.assistant.cerveau.chosePlanifiee
import fr.rc4st.assistant.cerveau.choses
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

const val DUREE_ENTREE = 30 * 60_000L
const val DUREE_DEPART = 15 * 60_000L
const val SUIVRE = "Oui"
const val REMETTRE = "Non, remets"
const val ABANDONNER = "Abandonner"
const val GARDER = "Garder"
private const val SUJET = "agenda:"
private const val EXPIRATION_QUESTION = 7 * 86_400_000L

/** Ce qu'on a posé pour une chose : des identifiants, une heure et une empreinte du titre, rien d'autre. */
data class Trace(
    val entree: String,
    val agenda: String,
    val synchro: String?,
    val debut: Long,
    val titre: String,
    /** Avance à chaque écriture : la réponse à une question ne ressert jamais. */
    val tour: Int = 0,
    /** Supprimée à la main : on ne la recrée pas. */
    val supprimee: Boolean = false,
    /** Déplacement en cours : notée avant d'écrire, pour reconnaître une réponse perdue. */
    val vise: Long? = null,
    /** Effacement en cours : une entrée absente est alors de notre fait. */
    val efface: Boolean = false,
    /**
     * La chose est déjà dans l'agenda par un événement reçu : [entree] et [debut] le désignent, [vise] est l'heure
     * de la chose. Cet événement n'est pas à nous : on ne le modifie ni ne l'efface jamais.
     */
    val rattachee: Boolean = false,
)

interface RegistreAgenda {
    fun lire(): Map<String, Trace>
    /** Nul : oublier la trace. Doit être sur disque au retour. */
    fun ecrire(chose: String, trace: Trace?)
}

fun empreinte(titre: String) = titre.trim().lowercase().hashCode().toString()

/** L'agenda ne garde pas les secondes : on compare à la minute. */
fun minute(ms: Long) = ms - Math.floorMod(ms, 60_000L)

/** [cerveau] : une chose ou une question a changé, l'écran et les rappels sont à relire. */
data class Passe(val ecritures: Int = 0, val cerveau: Boolean = false)

/**
 * Les choses datées recopiées dans un agenda, par comparaison : ce qui reste à faire se recalcule à chaque passe.
 * On ne touche qu'aux entrées portant notre marque, ou reconnues par ce qu'on a gardé en les créant.
 * Dans le doute, on ne crée rien et on ne touche à rien. Un événement reçu qui dit la même chose à la même heure
 * l'emporte sur notre entrée : la chose lui est rattachée. [lus] : les agendas où le chercher, en plus de la cible.
 */
class Agenda(
    private val coeur: Coeur,
    private val service: ServiceAgenda,
    private val registre: RegistreAgenda,
    private val interrupteur: Interrupteur,
    private val zone: ZoneId,
    private val lus: Set<String> = emptySet(),
) {
    private var ecritures = 0
    private var cerveau = false

    private fun journal(at: Long) = coeur.extraire(setOf(Sensibilite.PRIVE, Sensibilite.SANTE), at)

    /** [cible] : l'agenda où écrire. [depuis] : l'activation ; ce qui était déjà passé n'est pas envoyé. */
    fun synchroniser(ordre: Ordre, cible: String, depuis: Long, at: Long): Passe {
        if (ordre.action != Action.ProjeterAgenda || !ordre.prendre(at) || !interrupteur.laisse("agenda")) return Passe()
        ecritures = 0
        cerveau = false
        val presents = service.agendas()
        // Agenda disparu ou passé en lecture seule : rien n'est conclu de ce qui manque.
        if (presents.none { it.id == cible && it.modifiable }) return Passe()
        val evts = journal(at)
        val toutes = choses(evts)
        val traces = registre.lire()
        // Une marque sur une chose inconnue d'ici (autre téléphone) ne nous regarde pas.
        val marquees = service.marquees().filter { it.chose in toutes || it.chose in traces }.groupBy { it.chose!! }
        val voulues = toutes.values.filter { it.etat == EtatChose.OUVERTE && it.prevue != null }.associateBy { it.id }
        val questions = mutableSetOf<String>()
        val existants = presents.map { it.id }.toSet()

        for (id in voulues.keys + traces.keys + marquees.keys) {
            var t = traces[id]
            if (t?.rattachee == true) {
                val prevue = voulues[id]?.prevue
                if (prevue != null && minute(prevue) == t.vise) continue
                // Faite, oubliée ou changée d'heure : on oublie le lien, sans toucher à l'événement reçu.
                registre.ecrire(id, null)
                t = null
            }
            val copies = marquees[id].orEmpty()
            val e = copies.firstOrNull { it.id == t?.entree } ?: copies.firstOrNull { it.agenda == cible }
                ?: copies.firstOrNull() ?: t?.let { retrouver(id, it) }
            val chose = voulues[id]
            if (e != null) retirerCopies(copies - e, e, t, chose)
            if (chose == null) {
                if (e != null && !e.recurrente) {
                    if (t != null) registre.ecrire(id, t.copy(entree = e.id, efface = true))
                    effacer(e.id)
                    if (id in toutes) compteRendu(ordre, at, id, "Retirée de ton agenda")
                }
                if (t != null) registre.ecrire(id, null)
            } else {
                projeter(ordre, at, cible, depuis, chose, t, e, existants, evts, questions)
            }
        }
        fermerQuestions(questions, at)
        return Passe(ecritures, cerveau)
    }

    private fun projeter(
        ordre: Ordre, at: Long, cible: String, depuis: Long, chose: Chose, ancienne: Trace?, e: Entree?,
        existants: Set<String>, evts: List<Evenement>, questions: MutableSet<String>,
    ) {
        val id = chose.id
        val voulu = minute(chose.prevue!!)
        fun trace(entree: String, agenda: String, synchro: String?, debut: Long, tour: Int) =
            Trace(entree, agenda, synchro, debut, empreinte(chose.titre), tour)

        fun creer(tour: Int) {
            recuPareil(chose.titre, voulu, cible)?.let { return rattacher(ordre, at, chose, it, tour) }
            val pareille = service.debutantA(voulu)
                .any { it.agenda == cible && it.chose == null && empreinte(it.titre) == empreinte(chose.titre) }
            if (pareille) return
            // Noté avant d'écrire : sans identifiant, la création est à vérifier ou à refaire.
            registre.ecrire(id, trace("", cible, null, voulu, tour))
            val duree = if (estUnDepart(chose.titre)) DUREE_DEPART else DUREE_ENTREE
            val neuve = service.creer(cible, chose.titre, voulu, voulu + duree, id)
            ecritures++
            registre.ecrire(id, trace(neuve, cible, null, voulu, tour))
            compteRendu(ordre, at, id, "Ajoutée à ton agenda")
        }

        if (e == null) {
            when {
                ancienne == null -> if (voulu >= minute(depuis)) creer(0)
                // Une écriture à nous, restée en route : ce n'est pas un geste de l'utilisateur.
                ancienne.entree.isEmpty() || ancienne.efface -> creer(ancienne.tour + 1)
                // Une nouvelle date vaut une nouvelle entrée.
                ancienne.debut != voulu -> creer(ancienne.tour + 1)
                // Une entrée qui lui ressemble est là : peut-être la nôtre, remplacée. Rien à faire.
                service.debutantA(voulu).any { it.chose == null && empreinte(it.titre) == ancienne.titre &&
                    (it.agenda == ancienne.agenda || it.agenda == cible) } -> {}
                ancienne.agenda !in existants -> creer(ancienne.tour + 1)
                else -> {
                    val sujet = "${SUJET}s${ancienne.tour}:$voulu:chose:$id"
                    val reponse = question(
                        evts, sujet, "« ${chose.titre} » n'est plus dans ton agenda : tu l'abandonnes ?",
                        listOf(ABANDONNER, GARDER), at,
                    )
                    questions += sujet
                    if (reponse == ABANDONNER) {
                        coeur.recevoir(choseAbandonnee(id, at))
                        cerveau = true
                        registre.ecrire(id, null)
                    } else if (!ancienne.supprimee) {
                        registre.ecrire(id, ancienne.copy(supprimee = true))
                    }
                }
            }
            return
        }

        // Retrouvée sans trace (réponse perdue, réinstallation) : on la suppose posée à l'heure voulue.
        var t = ancienne?.takeUnless { it.supprimee } ?: trace(e.id, e.agenda, e.synchro, voulu, ancienne?.tour ?: 0)
        t = t.copy(entree = e.id, agenda = e.agenda, synchro = e.synchro ?: t.synchro, efface = false)
        // Le déplacement en cours a eu lieu.
        if (e.debut == t.vise) t = t.copy(debut = e.debut, vise = null, tour = t.tour + 1)
        val intacte = !e.journee && !e.recurrente && e.debut == t.debut

        if (e.agenda != cible && intacte && empreinte(e.titre) == t.titre) {
            registre.ecrire(id, t.copy(efface = true))
            effacer(e.id)
            registre.ecrire(id, null)
            creer(t.tour + 1)
            return
        }

        // L'événement est arrivé après notre note : la nôtre part, si personne ne l'a retouchée.
        if (intacte && e.debut == voulu && t.vise == null && empreinte(e.titre) == t.titre) {
            val recu = recuPareil(chose.titre, voulu, cible)
            if (recu != null) {
                registre.ecrire(id, t.copy(efface = true))
                effacer(e.id)
                rattacher(ordre, at, chose, recu, t.tour + 1)
                return
            }
        }

        fun deplacer() {
            // La durée choisie à la main et le titre restent.
            val duree = if (e.journee) DUREE_ENTREE else maxOf(0, e.fin - e.debut)
            registre.ecrire(id, t.copy(debut = e.debut, vise = voulu))
            service.deplacer(e.id, voulu, voulu + duree)
            ecritures++
            t = t.copy(debut = voulu, vise = null, tour = t.tour + 1)
            compteRendu(ordre, at, id, "Déplacée dans ton agenda")
        }

        when {
            e.recurrente -> {}
            !e.journee && e.debut == voulu -> if (t.debut != voulu) t = t.copy(debut = voulu, tour = t.tour + 1)
            intacte -> deplacer()
            // Journée entière : pas d'heure à suivre, seule une nouvelle date dans l'application l'emporte.
            e.journee -> if (t.debut != voulu) deplacer()
            else -> {
                val sujet = "${SUJET}m${t.tour}:${e.debut}:$voulu:chose:$id"
                val reponse = question(
                    evts, sujet, "« ${chose.titre} » est passée ${quand(e.debut, voulu)} dans ton agenda : je suis ?",
                    listOf(SUIVRE, REMETTRE), at,
                )
                questions += sujet
                when (reponse) {
                    SUIVRE -> {
                        coeur.recevoir(chosePlanifiee(id, e.debut, at))
                        cerveau = true
                        t = t.copy(debut = e.debut, tour = t.tour + 1)
                    }
                    REMETTRE -> deplacer()
                }
            }
        }
        if (t != registre.lire()[id]) registre.ecrire(id, t)
    }

    /** Un événement qu'on n'a pas créé, à moins de [PROCHE] et sur le même sujet. */
    private fun recuPareil(titre: String, voulu: Long, cible: String): Entree? {
        val proches = service.entre(voulu - PROCHE + 1, voulu + PROCHE - 1)
            .filter { (it.agenda == cible || it.agenda in lus) && memeSujet(titre, it.titre) }
        if (proches.isEmpty()) return null
        val notres = service.marquees().map { it.id }.toSet() +
            registre.lire().values.filter { !it.rattachee }.map { it.entree }
        return proches.firstOrNull { it.id !in notres }
    }

    private fun rattacher(ordre: Ordre, at: Long, chose: Chose, recu: Entree, tour: Int) {
        registre.ecrire(
            chose.id,
            Trace(
                recu.id, recu.agenda, null, recu.debut, empreinte(chose.titre), tour,
                vise = minute(chose.prevue!!), rattachee = true,
            ),
        )
        compteRendu(ordre, at, chose.id, "Déjà dans ton agenda : rien d'ajouté")
    }

    /** Sans la marque : par son identifiant, puis par son identité serveur. Un identifiant seul ne suffit pas. */
    private fun retrouver(chose: String, t: Trace): Entree? {
        fun plausible(e: Entree) = (e.chose == null || e.chose == chose) && e.agenda == t.agenda
        service.lire(t.entree)?.let {
            val memeSerie = t.synchro == null || it.synchro == null || it.synchro == t.synchro
            val memeHeure = it.debut == t.debut || it.debut == t.vise
            if (plausible(it) && memeSerie && (empreinte(it.titre) == t.titre || memeHeure)) return it
        }
        return t.synchro?.let(service::parSynchro)?.takeIf(::plausible)
    }

    private fun retirerCopies(copies: List<Entree>, gardee: Entree, t: Trace?, chose: Chose?) {
        for (c in copies) {
            val heure = c.debut == t?.debut || c.debut == chose?.prevue?.let(::minute)
            val titre = empreinte(c.titre) == (t?.titre ?: chose?.titre?.let(::empreinte))
            if (heure && titre && c.agenda == gardee.agenda && !c.recurrente) effacer(c.id)
        }
    }

    private fun effacer(id: String) {
        try {
            service.effacer(id)
            ecritures++
        } catch (p: Panne) {
            if (p.genre != Genre.INTROUVABLE) throw p
        }
    }

    private fun compteRendu(ordre: Ordre, at: Long, chose: String, message: String) {
        rendre(coeur, ordre, Issue.FAITE, at, "agenda", message, "chose" to chose)
    }

    /** Pose la question une seule fois par situation, et rend la réponse s'il y en a une. */
    private fun question(evts: List<Evenement>, sujet: String, texte: String, choix: List<String>, at: Long): String? {
        val posee = evts.firstOrNull { it.type == TYPE_QUESTION && it.contenu?.get("sujet") == sujet }
        if (posee == null) {
            coeur.poserQuestion(texte, choix, sujet, at)
            cerveau = true
            return null
        }
        return evts.firstOrNull { it.type == "soi.repondre" && it.contenu?.get("question") == posee.id }
            ?.contenu?.get("choix")
    }

    /** Une question qui ne décrit plus la réalité est retirée. */
    private fun fermerQuestions(actuelles: Set<String>, at: Long) {
        val evts = journal(at)
        val closes = evts.filter { it.type == "soi.repondre" || it.type == "soi.ignorerQuestion" }
            .mapNotNull { it.contenu?.get("question") }.toSet()
        for (q in evts) {
            if (q.type != TYPE_QUESTION || q.id in closes || at - q.survenu >= EXPIRATION_QUESTION) continue
            val sujet = q.contenu?.get("sujet") ?: continue
            if (sujet.startsWith(SUJET) && sujet !in actuelles) {
                coeur.ignorerQuestion(q.id, at)
                cerveau = true
            }
        }
    }

    private fun quand(nouveau: Long, voulu: Long): String {
        val a = Instant.ofEpochMilli(nouveau).atZone(zone)
        val heure = "${a.hour} h" + if (a.minute == 0) "" else " %02d".format(a.minute)
        if (a.toLocalDate() == Instant.ofEpochMilli(voulu).atZone(zone).toLocalDate()) return "à $heure"
        return "au " + DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE).format(a) + " à $heure"
    }

    /** Retire toutes les entrées qu'on a créées. Les choses ne changent pas. */
    fun retirerTout(at: Long): Int {
        ecritures = 0
        val connues = choses(journal(at)).keys
        val traces = registre.lire()
        val marquees = service.marquees().filter { it.chose in connues || it.chose in traces }
        val retrouvees = traces.filterValues { !it.rattachee }.mapNotNull { (chose, t) -> retrouver(chose, t) }
        (marquees + retrouvees).filter { !it.recurrente }.map { it.id }.toSet().forEach(::effacer)
        traces.keys.forEach { registre.ecrire(it, null) }
        fermerQuestions(emptySet(), at)
        return ecritures
    }
}
