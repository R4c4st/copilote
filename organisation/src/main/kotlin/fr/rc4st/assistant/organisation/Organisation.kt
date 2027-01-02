package fr.rc4st.assistant.organisation

import java.time.LocalTime
import java.time.ZoneId

/** Une chose proposée, pas créée : il tranche d'un geste. */
data class AVerifier(
    val cle: String, val conversation: String, val titre: String, val espace: Espace, val at: Long,
    val repondre: Boolean, val faire: AFaire? = null,
)

/** Tout ce que le connecteur garde. L'appli l'enregistre. */
data class Etat(
    val taches: Map<String, Tache> = emptyMap(),
    val colis: List<Colis> = emptyList(),
    val traces: Map<String, Trace> = emptyMap(),
    val effacements: List<Effacement> = emptyList(),
    val pile: List<AVerifier> = emptyList(),
    /** Propositions refusées : clé -> quand. */
    val refus: Map<String, Long> = emptyMap(),
    /** Conversations à ne plus lire. */
    val ignorees: Set<String> = emptySet(),
    /** Messages déjà traités : clé -> quand. */
    val vus: Map<String, Long> = emptyMap(),
    /** Lignes déjà envoyées à l'IA : clé -> quand. */
    val partis: Map<String, Long> = emptyMap(),
    val compteur: Long = 0,
)

sealed interface Question {
    data class Moments(val agenda: List<RendezVous> = emptyList()) : Question
    data object ColisARetirer : Question
    data class Confiees(val qui: String? = null) : Question
    data class Chercher(val mots: String) : Question
    data object APointer : Question
}

data class Faits(
    val taches: Map<Moment, List<Tache>> = emptyMap(),
    val liste: List<Tache> = emptyList(),
    val colis: List<Colis> = emptyList(),
    val rendezVous: List<RendezVous> = emptyList(),
    val aVerifier: List<AVerifier> = emptyList(),
)

sealed interface Geste {
    /** [fusion] faux : ce qu'il a dicté lui-même n'est jamais fondu dans autre chose. */
    data class Ajouter(val tache: Tache, val fusion: Boolean = true) : Geste
    /** Reprendre une chose faite ou lâchée : l'occurrence suivante, pas encore faite, repart avec. */
    data class Rouvrir(val id: String) : Geste
    data class Modifier(val tache: Tache) : Geste
    data class Fait(val id: String) : Geste
    data class Reporter(val id: String, val report: Report) : Geste
    data class Supprimer(val id: String) : Geste
    data class Confier(val id: String, val qui: String, val fin: LocalTime? = null) : Geste
    data class Reprendre(val id: String) : Geste
    data class Fusionner(val a: String, val b: String) : Geste
    data class Imprevu(val jusqua: Long, val agenda: List<Bloc> = emptyList()) : Geste
    data class ColisRetire(val id: String) : Geste
    data class ColisSupprimer(val id: String) : Geste
    data class ColisFusionner(val a: String, val b: String) : Geste
    /** Un rendez-vous de l'agenda : toujours confirmé s'il n'est pas à nous. */
    data class SupprimerRendezVous(val evenement: String, val confirme: Boolean = false) : Geste
    data class Trancher(val cle: String, val oui: Boolean) : Geste
}

/** Ce qu'une écriture a touché, tel que c'était avant. */
data class Annulation(val avant: Etat, val apres: Etat)

data class Resultat(
    val fait: Boolean,
    val annulation: Annulation? = null,
    val aConfirmer: Boolean = false,
    val signaux: List<Signal> = emptyList(),
    /** La tâche ajoutée, ou celle qui l'a reçue. */
    val ref: String? = null,
)

private const val DELAI_EFFACEMENT = 6_000L
private const val JOUR = 86_400_000L

/**
 * Le connecteur : lire, écrire, signaler. Sans réseau ni IA ; l'heure est toujours donnée.
 * [espaceInconnu] : pour un numéro inconnu.
 */
class Organisation(
    private val zone: ZoneId,
    etat: Etat = Etat(),
    var personnes: List<Personne> = emptyList(),
    var reservations: List<String> = listOf("golf"),
) {
    var etat = etat
        private set

    fun lire(q: Question, at: Long): Faits {
        val ouvertes = etat.taches.values.filter { !it.faite }
        return when (q) {
            is Question.Moments -> Faits(
                ouvertes.sortedWith(compareByDescending<Tache> { it.urgence }.thenBy { it.jour }.thenBy { it.heure }.thenBy { it.cree })
                    .groupBy { moment(it, at, zone) },
                colis = aRetirer(ranger(etat.colis, at, zone)), rendezVous = q.agenda.sortedBy { it.debut },
                aVerifier = etat.pile,
            )
            Question.ColisARetirer -> Faits(colis = aRetirer(ranger(etat.colis, at, zone)))
            is Question.Confiees -> Faits(
                liste = ouvertes.filter { it.confiee && (q.qui == null || plat(it.pour!!) == plat(q.qui)) }
                    .sortedWith(compareBy<Tache> { it.jour }.thenBy { it.heure }),
            )
            is Question.Chercher -> {
                val mots = plat(q.mots).split(Regex("\\s+")).filter { it.length > 2 }
                Faits(
                    liste = if (mots.isEmpty()) emptyList() else ouvertes.filter { t ->
                        val k = plat("${t.titre} ${t.note} ${t.chantier} ${t.lieu}")
                        mots.all { it in k }
                    },
                )
            }
            Question.APointer -> Faits(aVerifier = etat.pile)
        }
    }

    private fun changer(signaux: List<Signal> = emptyList(), geste: () -> Boolean): Resultat {
        val avant = etat
        if (!geste()) return Resultat(false, signaux = signaux)
        return Resultat(true, Annulation(avant, etat), signaux = signaux)
    }

    private fun poser(vararg t: Tache) {
        etat = etat.copy(taches = etat.taches + t.associateBy { it.id })
    }

    private fun retirer(id: String) {
        etat = etat.copy(taches = etat.taches - id)
    }

    private fun identifiant(at: Long): String {
        etat = etat.copy(compteur = etat.compteur + 1)
        return "${at.toString(36)}-${etat.compteur}"
    }

    /** Remet seulement ce que ce geste avait touché. Faux si un effacement est déjà parti. */
    fun annuler(a: Annulation, at: Long): Boolean {
        val partis = a.apres.effacements - a.avant.effacements.toSet()
        if (partis.any { at >= it.pasAvant }) return false
        val taches = etat.taches.toMutableMap()
        for (id in a.avant.taches.keys + a.apres.taches.keys) {
            val avant = a.avant.taches[id]
            if (avant == a.apres.taches[id]) continue
            // L'occurrence suivante déjà faite entre-temps reste.
            if (avant == null) taches[id]?.takeUnless { it.faite }?.let { taches.remove(id) } else taches[id] = avant
        }
        val colisAvant = a.avant.colis.associateBy { it.id }
        val colisApres = a.apres.colis.associateBy { it.id }
        val touches = (colisAvant.keys + colisApres.keys).filter { colisAvant[it] != colisApres[it] }.toSet()
        etat = etat.copy(
            taches = taches,
            colis = etat.colis.filter { it.id !in touches } + touches.mapNotNull { colisAvant[it] },
            effacements = etat.effacements - partis.toSet(),
            pile = etat.pile.filter { it !in a.apres.pile || it in a.avant.pile } + (a.avant.pile - a.apres.pile.toSet()),
            refus = etat.refus - (a.apres.refus.keys - a.avant.refus.keys),
        )
        return true
    }

    private fun terminer(t: Tache, at: Long) {
        val quantieme = t.quantieme ?: t.jour?.dayOfMonth?.takeIf { t.recurrence == Recurrence.MOIS }
        var faite = t.copy(faiteLe = at, faitPar = t.pour.takeIf { t.confiee }, quantieme = quantieme)
        if (t.recurrence != null && t.suivante == null) {
            prochaine(faite, at.jour(zone))?.let { jour ->
                val n = faite.copy(
                    id = identifiant(at), cree = at, faiteLe = null, faitPar = null, jour = jour, suivante = null,
                    heure = t.glisseDe ?: t.heure, glisseDe = null,
                )
                faite = faite.copy(suivante = n.id)
                poser(n)
            }
        }
        poser(faite)
    }

    fun ecrire(g: Geste, at: Long): Resultat {
        val t = { id: String -> etat.taches[id] }
        return when (g) {
            is Geste.Ajouter -> ajouter(g.tache, at, g.fusion)
            is Geste.Rouvrir -> changer { rouvrir(g.id) }
            is Geste.Modifier -> changer { t(g.tache.id)?.let { poser(g.tache) } != null }
            is Geste.Fait -> changer { t(g.id)?.takeUnless { it.faite }?.let { terminer(it, at) } != null }
            is Geste.Reporter -> changer { t(g.id)?.let { poser(reporter(it, g.report, at, zone)) } != null }
            is Geste.Supprimer -> changer { t(g.id)?.let { retirer(g.id) } != null }
            is Geste.Confier -> changer {
                t(g.id)?.let { poser(it.copy(pour = g.qui, fin = g.fin ?: it.fin, espace = Espace.PRO)) } != null
            }
            is Geste.Reprendre -> changer { t(g.id)?.let { poser(it.copy(pour = null)) } != null }
            is Geste.Fusionner -> changer { fusionner(g.a, g.b) }
            is Geste.Imprevu -> changer {
                val r = imprevu(g.jusqua, etat.taches.values, g.agenda, at, zone)
                poser(*r.decalees.toTypedArray())
                r.decalees.isNotEmpty()
            }
            is Geste.ColisRetire -> changer {
                majColis(g.id) { it.copy(statut = Statut.RETIRE, clos = at) }
            }
            is Geste.ColisSupprimer -> changer {
                val n = etat.colis.size
                etat = etat.copy(colis = etat.colis.filter { it.id != g.id })
                etat.colis.size < n
            }
            is Geste.ColisFusionner -> changer {
                val deux = etat.colis.filter { it.id == g.a || it.id == g.b }.sortedBy { it.premier }
                if (deux.size < 2) return@changer false
                etat = etat.copy(colis = etat.colis.filter { it.id != deux[1].id })
                majColis(deux[0].id) { fondre(it, deux[1]) }
            }
            is Geste.SupprimerRendezVous -> supprimerRendezVous(g, at)
            is Geste.Trancher -> changer { trancher(g.cle, g.oui, at) }
        }
    }

    private fun majColis(id: String, maj: (Colis) -> Colis): Boolean {
        if (etat.colis.none { it.id == id }) return false
        etat = etat.copy(colis = etat.colis.map { if (it.id == id) maj(it) else it })
        return true
    }

    private fun supprimerRendezVous(g: Geste.SupprimerRendezVous, at: Long): Resultat {
        val notre = etat.traces.entries.firstOrNull { it.value.evenement == g.evenement }
        if (notre != null) return ecrire(Geste.Supprimer(notre.key), at)
        if (!g.confirme) return Resultat(false, aConfirmer = true)
        return changer {
            etat = etat.copy(effacements = etat.effacements + Effacement(g.evenement, at + DELAI_EFFACEMENT))
            true
        }
    }

    /** Fusion dans la plus ancienne ; l'autre disparaît, son événement avec au prochain plan. */
    private fun fusionner(a: String, b: String): Boolean {
        val x = etat.taches[a] ?: return false
        val y = etat.taches[b] ?: return false
        if (a == b) return false
        val (garde, autre) = if (x.cree <= y.cree) x to y else y to x
        poser(absorber(garde, autre))
        retirer(autre.id)
        return true
    }

    /** Sûr : fusionné ; probable : gardé, et on le signale. */
    private fun rouvrir(id: String): Boolean {
        val t = etat.taches[id]?.takeIf { it.faite } ?: return false
        t.suivante?.let { s -> if (etat.taches[s]?.faite == false) retirer(s) }
        poser(t.copy(faiteLe = null, faitPar = null, suivante = null, abandonnee = false))
        return true
    }

    private fun ajouter(neuve: Tache, at: Long, fusion: Boolean = true): Resultat {
        val signaux = mutableListOf<Signal>()
        var ref = ""
        val r = changer(signaux) {
            val t = neuve.copy(id = neuve.id.ifEmpty { identifiant(at) }, cree = if (neuve.cree == 0L) at else neuve.cree)
            ref = t.id
            val proche = etat.taches.values.map { it to ressemblance(it, t) }.filter { it.second != Ressemblance.AUCUNE }
                .sortedWith(compareByDescending<Pair<Tache, Ressemblance>> { it.second }.thenBy { it.first.cree }).firstOrNull()
            if (fusion && proche?.second == Ressemblance.SURE) {
                ref = proche.first.id
                poser(absorber(proche.first, t))
            } else {
                poser(t)
                if (proche != null) {
                    signaux += Signal(Signal.Genre.DOUBLON, t.id, "« ${t.titre} » ressemble à « ${proche.first.titre} »", at)
                }
            }
            true
        }
        return r.copy(signaux = signaux, ref = ref)
    }

    /** Le souple dépassé glisse tout seul (à appeler de temps en temps). */
    fun glisser(agenda: List<Bloc>, at: Long): Resultat = changer {
        val l = glisser(etat.taches.values, agenda, at, zone)
        poser(*l.toTypedArray())
        l.isNotEmpty()
    }

    private fun repondreA(conversation: String) =
        etat.taches.values.firstOrNull { !it.faite && it.categorie == Categorie.MESSAGE && it.conversation == conversation }

    /** Un message, une notification ou un appel du téléphone : ce que le téléphone peut en faire seul. */
    fun recevoir(m: Message, at: Long): Resultat {
        if (at - m.at > 3 * JOUR) return Resultat(false)
        val cle = listOf(m.canal, plat(m.qui), m.numero, plat(m.texte).take(400), m.envoye).joinToString("|").hashCode().toString()
        etat = etat.copy(vus = etat.vus.filterValues { at - it < JOUR })
        // Un envoi rejoué ne fait que refermer : pas besoin de le retenir.
        if (!m.envoye && cle in etat.vus) return Resultat(false)
        etat = etat.copy(vus = etat.vus + (cle to at))
        if (!m.envoye && estPiege(m.texte)) {
            return Resultat(false, signaux = listOf(Signal(Signal.Genre.PIEGE, m.conversation, "Un message ressemble à un piège : rien n'en a été fait", at)))
        }
        if (m.canal == Canal.APPEL_MANQUE) return appelManque(m, at)
        val connu = connue(personnes, m.qui, m.numero)
        // Un proche qui parle d'un colis reste une conversation.
        if (!m.envoye && (m.canal == Canal.NOTIFICATION || (m.canal == Canal.SMS && connu == null))) {
            lireColis(m.texte, m.qui, m.appli.ifEmpty { "SMS" }, m.at, zone)?.let { p ->
                if (p.statut != null) return colis(p, m.canal.name.lowercase(), m.at, at)
            }
        }
        if (m.canal == Canal.NOTIFICATION || m.conversation in etat.ignorees) return Resultat(false)
        val ouverte = repondreA(m.conversation)
        if (m.envoye) {
            return changer { ouverte?.takeIf { m.at >= it.cree }?.let { terminer(it, at) } != null }
        }
        if (m.groupe || !expediteurConnu(m, personnes)) return Resultat(false)
        val nom = connu?.nom ?: m.qui
        val note = nettoyerAvantEnvoi(m.texte, codes()).take(220)
        val signaux = listOf(Signal(Signal.Genre.A_REPONDRE, m.conversation, "$nom attend peut-être une réponse", at))
        if (ouverte != null) return changer { poser(ouverte.copy(note = note)); true }
        return changer(signaux) {
            poser(
                Tache(
                    identifiant(at), "Répondre à $nom", Categorie.MESSAGE, connu?.espace ?: Espace.PERSO, m.at,
                    jour = at.jour(zone), note = note, conversation = m.conversation, recue = true,
                ),
            )
            true
        }
    }

    private fun codes() = etat.colis.map { it.code }.filter { it.isNotEmpty() }

    private fun appelManque(m: Message, at: Long): Resultat {
        if (estSpam(m.qui)) return Resultat(false)
        val nomLu = if (estNumero(m.qui)) "" else m.qui
        val connu = connue(personnes, nomLu, m.numero)
        val nom = connu?.nom ?: nomLu
        if (nom.isEmpty() && m.numero.isEmpty()) return Resultat(false)
        val prenom = plat(nom).substringBefore(' ')
        val fin = m.numero.filter(Char::isDigit).takeLast(9)
        val heure = m.at.heure(zone).let { "%02dh%02d".format(it.hour, it.minute) }
        val affiche = nom.ifEmpty {
            val n = m.numero.replace(Regex("^(\\+33|0033)"), "0")
            if (Regex("0\\d{9}").matches(n)) n.chunked(2).joinToString(" ") else n
        }
        val ouverte = etat.taches.values.firstOrNull {
            !it.faite && it.categorie == Categorie.APPEL && (
                (prenom.isNotEmpty() && prenom in plat(it.titre)) ||
                    (fin.length == 9 && fin in (it.titre + " " + it.note).filter(Char::isDigit))
                )
        }
        val signal = listOf(Signal(Signal.Genre.APPEL_MANQUE, m.conversation, "Appel manqué de $affiche à $heure", at))
        return changer(signal) {
            if (ouverte != null) {
                val note = (if (ouverte.note.isEmpty()) "" else ouverte.note + " · ") + "t'a appelé à $heure"
                poser(ouverte.copy(note = note.takeLast(600), urgence = maxOf(ouverte.urgence, 2)))
            } else {
                val weekEnd = at.jour(zone).dayOfWeek.value >= 6
                poser(
                    Tache(
                        identifiant(at), "Rappeler $affiche", Categorie.APPEL,
                        connu?.espace ?: if (weekEnd) Espace.PERSO else Espace.PRO, at, jour = at.jour(zone),
                        note = "appel manqué à $heure", recue = true,
                    ),
                )
            }
            true
        }
    }

    private fun colis(p: ColisLu, source: String, quand: Long, at: Long): Resultat {
        val signaux = mutableListOf<Signal>()
        val r = changer(signaux) {
            val id = "c" + identifiant(at)
            val i = integrer(etat.colis, p, source, quand, id)
            etat = etat.copy(colis = ranger(i.boite, at, zone))
            val c = i.colis
            if (c != null && (i.quoi == "arrive" || i.quoi == "code" || (p.urgent && c.statut == Statut.DISPO))) {
                signaux += Signal(Signal.Genre.COLIS, c.id, "Colis ${c.nom} à retirer", at)
            }
            i.quoi != "rien" && i.quoi != "vieux"
        }
        return r.copy(signaux = signaux)
    }

    /** Un mail : réservation ou colis, sans IA. Le reste attend l'IA ([mailsAEnvoyer]). */
    fun recevoirMail(m: Mail, at: Long): Resultat {
        if (estPiege("${m.sujet} ${m.texte}")) {
            return Resultat(false, signaux = listOf(Signal(Signal.Genre.PIEGE, m.id, "Un mail ressemble à un piège : rien n'en a été fait", at)))
        }
        if (estReservation(m, reservations)) {
            val evts = m.ics.flatMap { lireIcs(it, zone) }
            return if (evts.isEmpty()) Resultat(false) else reserver(evts, m.sujet, at)
        }
        val p = lireColis("${m.sujet} — ${m.texte}".take(3000), nomDe(m.de), "Mail", m.at, zone)
        return if (p?.statut != null) colis(p, "mail", m.at, at) else Resultat(false)
    }

    fun reserver(evts: List<Resa>, sujet: String, at: Long): Resultat {
        val signaux = mutableListOf<Signal>()
        fun dire(ref: String, texte: String) = signaux.add(Signal(Signal.Genre.RESERVATION, ref, texte, at))
        val r = changer(signaux) {
            var change = false
            for (e in evts) {
                val uid = e.uid.ifEmpty { "sans-uid:${plat(e.titre)}:${e.jour}" }
                val ex = etat.taches.values.firstOrNull { it.reservation == uid }
                val titre = e.titre.ifEmpty { sujet }.ifEmpty { "Réservation" }.replace(Regex("\\s+"), " ").take(90)
                val note = listOf(e.lieu, e.detail.replace(Regex("\\s+"), " ").take(220)).filter { it.isNotEmpty() }.joinToString(" · ")
                if (e.annule) {
                    if (ex != null && !ex.faite) {
                        retirer(ex.id)
                        dire(ex.id, "$titre annulé")
                        change = true
                    }
                    continue
                }
                if (e.jour < at.jour(zone)) continue
                if (ex != null) {
                    if (ex.sequence > e.sequence) continue
                    val neuve = ex.copy(
                        jour = e.jour, heure = e.heure, titre = titre, note = note.ifEmpty { ex.note },
                        sequence = e.sequence, lieu = e.lieu.ifEmpty { ex.lieu },
                    )
                    if (neuve == ex) continue
                    poser(neuve)
                    if (ex.jour != e.jour || ex.heure != e.heure) dire(ex.id, "$titre déplacé")
                } else {
                    val t = Tache(
                        identifiant(at), titre, Categorie.RDV, Espace.PERSO, at, jour = e.jour, heure = e.heure,
                        note = note, lieu = e.lieu, reservation = uid, sequence = e.sequence,
                    )
                    poser(t)
                    dire(t.id, "$titre noté")
                }
                change = true
            }
            change
        }
        return r.copy(signaux = signaux)
    }

    // ---- Ce qui part à l'IA, et ce qu'elle a compris ----

    /** Les fils prêts à partir : trois jours au plus, rien de déjà parti, rien d'ignoré. */
    fun aEnvoyer(messages: List<Message>, mails: List<Mail>, moi: String, reglage: ReglageEnvoi, at: Long): List<Fil> {
        val partis = etat.partis.keys
        return quiPeutPartir(
            messages.filter { at - it.at <= 3 * JOUR && it.conversation !in etat.ignorees },
            personnes, reglage, partis, codes(), zone,
        ) + mailsAEnvoyer(mails.filter { at - it.at <= 3 * JOUR }, moi, reglage, partis, codes())
    }

    /** À appeler dès que l'IA a répondu, lisible ou non : jamais deux fois le même message. */
    fun partis(fils: List<Fil>, at: Long) {
        etat = etat.copy(
            partis = etat.partis.filterValues { at - it < 7 * JOUR } + fils.flatMap { it.lignes }.associate { it.cle to at },
        )
    }

    private fun proposer(p: AVerifier) {
        if (p.cle in etat.refus || etat.pile.any { it.cle == p.cle }) return
        etat = etat.copy(pile = (etat.pile + p).takeLast(30))
    }

    /** Les avis lus par [lireAvis], appliqués comme le lecteur de Nestor. */
    fun appliquer(avis: List<Avis>, fils: List<Fil>, at: Long): Resultat {
        val signaux = mutableListOf<Signal>()
        val r = changer(signaux) {
            etat = etat.copy(
                pile = etat.pile.filter { at - it.at < 7 * JOUR }, refus = etat.refus.filterValues { at - it < 30 * JOUR },
            )
            for (a in avis) {
                val f = fils.firstOrNull { it.id == a.id } ?: continue
                if (a.piege) {
                    signaux += Signal(Signal.Genre.PIEGE, f.id, "Un message ressemble à un piège : rien n'en a été fait", at)
                    continue
                }
                val conversation = (if (f.groupe) "g:" else "p:") + plat(f.nom).trim()
                if (conversation in etat.ignorees) continue
                val connu = if (f.groupe) null else connue(personnes, f.nom, "")
                val espace = connu?.takeIf { it.equipe }?.let { Espace.PRO } ?: connu?.espace ?: a.espace ?: Espace.PERSO
                val nom = if (f.groupe) "« ${f.nom} »" else f.nom
                val ouverte = repondreA(conversation)
                val attend = a.attend && !a.repondu
                if (!attend) {
                    // Répondu : c'est fait. Rien n'attendait : la supposition du téléphone s'efface sans compter.
                    ouverte?.let {
                        if (a.repondu || !it.recue) terminer(it, at) else poser(it.copy(faiteLe = at, abandonnee = true))
                    }
                } else if (ouverte == null) {
                    if (a.confiance >= 0.65) {
                        poser(
                            Tache(
                                identifiant(at), "Répondre à $nom", Categorie.MESSAGE, espace, at, jour = at.jour(zone),
                                note = (f.lignes.lastOrNull { !it.moi }?.texte.orEmpty()).take(220), conversation = conversation,
                            ),
                        )
                        signaux += Signal(Signal.Genre.A_REPONDRE, conversation, "$nom attend une réponse", at)
                    } else {
                        proposer(AVerifier("repondre|$conversation", conversation, "Répondre à $nom", espace, at, true))
                    }
                }
                for (x in a.faire) {
                    if (x.sur >= 0.9 && (x.jour != null || x.heure != null)) {
                        if (etat.taches.values.none { !it.faite && plat(it.titre) == plat(x.titre) }) {
                            signaux += ajouter(tacheDe(x, espace, conversation, nom), at).signaux
                        }
                    } else {
                        proposer(AVerifier("faire|$conversation|${plat(x.titre)}", conversation, x.titre, espace, at, false, x))
                    }
                }
            }
            true
        }
        return r.copy(signaux = signaux)
    }

    private fun tacheDe(x: AFaire, espace: Espace, conversation: String, nom: String) = Tache(
        "", x.titre, if (x.rendezVous) Categorie.RDV else Categorie.TACHE, espace, jour = x.jour, heure = x.heure,
        lieu = x.lieu, note = nom, conversation = conversation,
    )

    private fun trancher(cle: String, oui: Boolean, at: Long): Boolean {
        val p = etat.pile.firstOrNull { it.cle == cle } ?: return false
        etat = etat.copy(pile = etat.pile - p)
        if (!oui) {
            etat = etat.copy(refus = etat.refus + (cle to at))
        } else if (p.faire != null) {
            ajouter(tacheDe(p.faire, p.espace, p.conversation, ""), at)
        } else {
            poser(
                Tache(
                    identifiant(at), p.titre, Categorie.MESSAGE, p.espace, at, jour = at.jour(zone),
                    conversation = p.conversation,
                ),
            )
        }
        return true
    }

    /** « Juste de l'info » ou « pas pour moi » : ce groupe ou cette personne n'est plus lu. */
    fun ignorer(conversation: String, oui: Boolean) {
        etat = etat.copy(ignorees = if (oui) etat.ignorees + conversation else etat.ignorees - conversation)
    }

    /** Les faites depuis plus d'un mois s'en vont, une fois leur événement retiré. */
    fun purger(at: Long) {
        val vieilles = etat.taches.values.filter { it.faiteLe?.let { f -> at - f > 30 * JOUR } == true && it.id !in etat.traces }
        if (vieilles.isNotEmpty()) etat = etat.copy(taches = etat.taches - vieilles.map { it.id }.toSet())
        val rangee = ranger(etat.colis, at, zone)
        if (rangee != etat.colis) etat = etat.copy(colis = rangee)
    }

    /** Tout ce qui vient des messages s'oublie : colis, propositions, traces de lecture, tâches nées d'eux. */
    fun oublierMessages() {
        etat = etat.copy(
            colis = emptyList(), pile = emptyList(), vus = emptyMap(), partis = emptyMap(), refus = emptyMap(),
            ignorees = emptySet(), taches = etat.taches.filterValues { !it.recue && it.conversation == null },
        )
    }

    // ---- Agenda ----

    fun planAgenda(presents: Set<String>, at: Long, tout: Boolean = true) =
        planAgenda(etat.taches, etat.traces, presents, etat.effacements, at, zone, tout)

    /** L'appli confirme ce qu'elle a exécuté ; [evenement] : l'identifiant reçu à la création. */
    fun execute(op: Operation, evenement: String = "") {
        etat = when (op) {
            is Operation.Creer -> etat.copy(traces = etat.traces + (op.tache to Trace(evenement, op.fiche)))
            is Operation.Deplacer -> etat.copy(traces = etat.traces + (op.tache to Trace(op.evenement, op.fiche)))
            is Operation.Oublier -> etat.copy(traces = etat.traces - op.tache)
            is Operation.Supprimer -> op.tache?.let { etat.copy(traces = etat.traces - it) }
                ?: etat.copy(effacements = etat.effacements.filter { it.evenement != op.evenement })
        }
    }
}
