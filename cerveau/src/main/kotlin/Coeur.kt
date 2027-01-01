package fr.rc4st.assistant.cerveau

import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

data class Etat(
    val faits: List<Fait>,
    val inferences: Map<String, Inference>,
    val regles: Map<String, Regle>,
    val entites: Map<String, Entite>,
    val capsules: Map<String, EtatCapsule>,
    val corrections: List<Correction>,
    val choses: Map<String, Chose>,
    val sensCoupes: Set<String>,
)

data class Explication(val enonce: String, val preuves: List<Evenement>, val regles: List<Regle>)

private const val PREFIXE = "soi."
private const val PREFIXE_COEUR = "coeur."
private const val PREUVES_APRES_REFUS = 3

private class Confirmation(
    val acte: String,
    val origine: String,
    val enonce: String,
    val preuves: Set<String>,
    val demiVie: Double,
    val at: Long,
)

private class Refus(val rang: Long, val at: Long, val preuves: Set<String>)

/** Ce que l'on tire des seuls actes de l'utilisateur. */
private class Actes {
    val regles = LinkedHashMap<String, Regle>()
    val confirmations = LinkedHashMap<String, Confirmation>()
    val refus = HashMap<String, Refus>()
    val entites = LinkedHashMap<String, Entite>()
    val fusions = LinkedHashMap<String, String>()
    val corrections = ArrayList<Correction>()
    val capsules = HashMap<String, EtatCapsule>()
    val sensCoupes = LinkedHashSet<String>()

    fun representant(id: String): String = fusions[id]?.takeIf { it in entites }?.let(::representant) ?: id

    fun entitesFusionnees(): Map<String, Entite> =
        entites.values.groupBy { representant(it.id) }.mapValues { (id, groupe) ->
            val tete = entites.getValue(id)
            tete.copy(
                alias = groupe.flatMap { it.alias + it.nom }.toSet() - tete.nom,
                spheres = groupe.flatMap { it.spheres }.toSet(),
                canaux = groupe.flatMap { it.canaux }.toSet(),
            )
        }

    fun appliquer(e: Evenement) {
        val c = e.contenu ?: return
        when (e.type.removePrefix(PREFIXE)) {
            "poserRegle" -> c.getValue("cle").let {
                regles[it] = Regle(it, c.getValue("enonce"), effetDe(c), e.survenu, e.id)
            }
            "retirerRegle" -> regles.remove(c.getValue("cle"))
            "confirmer" -> c.getValue("cle").let {
                refus.remove(it)
                confirmations[it] = Confirmation(
                    e.id, c.getValue("origine"), c.getValue("enonce"), liste(c, "preuve"),
                    c.getValue("demiVie").toDouble(), e.survenu,
                )
            }
            "refuser" -> c.getValue("cle").let {
                confirmations.remove(it)
                refus[it] = Refus(e.rang, e.survenu, refus[it]?.preuves.orEmpty() + liste(c, "preuve"))
            }
            "creerEntite" -> entites[e.id] = Entite(
                e.id, c.getValue("nom"), liste(c, "alias"), liste(c, "sphere"), liste(c, "canal"),
            )
            "ajouterAlias" -> entites[c.getValue("id")]?.let {
                entites[it.id] = it.copy(alias = it.alias + c.getValue("alias"))
            }
            "fusionner" -> {
                val source = c.getValue("source")
                val cible = c.getValue("cible")
                // Un oubli peut faire réapparaître une ancienne fusion : on refuse les cycles.
                if (source in entites && cible in entites && representant(cible) != source) fusions[source] = cible
            }
            "annulerFusion" -> fusions.remove(c.getValue("source"))
            "corrigerEntite" -> corrections.add(
                Correction(c.getValue("mention"), c.getValue("id"), c["canal"], c["sphere"]),
            )
            "changerCapsule" -> capsules[c.getValue("capsule")] = EtatCapsule.valueOf(c.getValue("etat"))
            "couperSens" -> sensCoupes.add(c.getValue("sens"))
            "reprendreSens" -> sensCoupes.remove(c.getValue("sens"))
        }
    }
}

private fun enListe(prefixe: String, valeurs: Collection<String>) =
    valeurs.withIndex().associate { "$prefixe.${it.index}" to it.value }

private fun liste(c: Map<String, String>, prefixe: String): Set<String> =
    c.filterKeys { it.startsWith("$prefixe.") }.values.toSet()

/** Un cite-t-il [id] ? Par ses entités, ou par le sujet d'une question, la clé d'un constat, un lieu. */
private fun citeEntite(e: Evenement, ids: Set<String>): Boolean {
    if (e.id in ids || e.entites.any { it in ids }) return true
    val c = e.contenu ?: return false
    if (c["lieu"] in ids) return true
    return listOfNotNull(c["sujet"], c["cle"]).any { v -> ids.any { v == it || v.endsWith(":$it") } }
}

private fun citeChose(e: Evenement, id: String): Boolean {
    val c = e.contenu ?: return false
    return c["chose"] == id || c["sujet"] == id ||
        listOfNotNull(c["sujet"], c["cle"]).any { it.endsWith(":chose:$id") }
}

/**
 * Seul point d'entrée qui écrit. Sûr pour des appels simultanés. L'état n'est jamais gardé :
 * chaque lecture rejoue le journal.
 */
class Coeur(private val journal: Journal, sens: List<Sens>, capsules: List<Capsule>) {
    private val sens = sens.toList()
    private val capsules = capsules.toList()
    private val verrou = ReentrantLock()

    init {
        val ids = sens.map { it.id } + capsules.map { it.id }
        require(ids.size == ids.toSet().size) { "Sens et capsules doivent avoir des identifiants distincts" }
    }

    fun recevoir(b: Brouillon): Evenement = verrou.withLock {
        require(!b.type.startsWith(PREFIXE) && !b.type.startsWith(PREFIXE_COEUR) && b.type != TYPE_OUBLI) {
            "Type réservé : ${b.type}"
        }
        // Une nuit est une donnée de santé, quoi qu'en dise le connecteur.
        journal.ajouter(if (b.type == SOMMEIL_NUIT) b.copy(sensibilite = Sensibilite.SANTE) else b)
    }

    private fun acte(
        type: String,
        contenu: Map<String, String>,
        at: Long,
        entites: List<String> = emptyList(),
        sensibilite: Sensibilite = Sensibilite.NORMAL,
    ) = journal.ajouter(Brouillon(at, at, Source(UTILISATEUR), PREFIXE + type, contenu, entites, sensibilite))

    private fun interne(
        type: String,
        contenu: Map<String, String>,
        at: Long,
        entites: List<String> = emptyList(),
        sensibilite: Sensibilite = Sensibilite.NORMAL,
    ) = journal.ajouter(Brouillon(at, at, Source("coeur"), type, contenu, entites, sensibilite))

    /** Ce que l'utilisateur vient de demander lui-même, à la voix ou au doigt. Jamais le contenu d'un message reçu. */
    fun demander(
        texte: String,
        at: Long,
        sensibilite: Sensibilite = Sensibilite.NORMAL,
        entites: List<String> = emptyList(),
    ): Evenement = verrou.withLock { acte("demander", mapOf("texte" to texte), at, entites, sensibilite) }

    fun poserRegle(cle: String, enonce: String, effet: Effet, at: Long): Evenement = verrou.withLock {
        acte("poserRegle", mapOf("cle" to cle, "enonce" to enonce) + effet.enContenu(), at)
    }

    fun retirerRegle(cle: String, at: Long): Evenement = verrou.withLock { acte("retirerRegle", mapOf("cle" to cle), at) }

    fun confirmer(cle: String, at: Long): Evenement = verrou.withLock {
        val i = requireNotNull(etat(at).inferences[cle]) { "Aucune inférence « $cle » à confirmer" }
        ecrireConfirmation(cle, i.origine, i.enonce, i.preuves, i.demiVieJours, i.sensibilite, at)
    }

    private fun ecrireConfirmation(
        cle: String, origine: String, enonce: String, preuves: Set<String>,
        demiVie: Double, sensibilite: Sensibilite, at: Long,
    ) = acte(
        "confirmer",
        mapOf("cle" to cle, "origine" to origine, "enonce" to enonce, "demiVie" to "$demiVie") +
            enListe("preuve", preuves),
        at,
        sensibilite = sensibilite,
    )

    fun refuser(cle: String, preuvesAuRefus: Set<String>, at: Long): Evenement = verrou.withLock {
        val sensibilite = etat(at).inferences[cle]?.sensibilite ?: Sensibilite.NORMAL
        acte("refuser", mapOf("cle" to cle) + enListe("preuve", preuvesAuRefus), at, sensibilite = sensibilite)
    }

    fun creerEntite(
        nom: String,
        at: Long,
        alias: Set<String> = emptySet(),
        spheres: Set<String> = emptySet(),
        canaux: Set<String> = emptySet(),
    ): String = verrou.withLock {
        acte(
            "creerEntite",
            mapOf("nom" to nom) + enListe("alias", alias) + enListe("sphere", spheres) + enListe("canal", canaux),
            at,
        ).id
    }

    private fun exigerEntites(at: Long, vararg ids: String) {
        val connues = etat(at).entites
        for (id in ids) require(id in connues) { "Entité inconnue ou déjà fusionnée : $id" }
    }

    fun ajouterAlias(idEntite: String, alias: String, at: Long): Evenement = verrou.withLock {
        exigerEntites(at, idEntite)
        acte("ajouterAlias", mapOf("id" to idEntite, "alias" to alias), at, listOf(idEntite))
    }

    fun corrigerEntite(mention: String, idEntite: String, contexte: Contexte, at: Long): Evenement = verrou.withLock {
        exigerEntites(at, idEntite)
        val c = buildMap {
            put("mention", mention)
            put("id", idEntite)
            contexte.canal?.let { put("canal", it) }
            contexte.sphere?.let { put("sphere", it) }
        }
        acte("corrigerEntite", c, at, listOf(idEntite))
    }

    fun fusionner(source: String, cible: String, at: Long): Evenement = verrou.withLock {
        require(source != cible) { "Fusion d'une entité avec elle-même" }
        exigerEntites(at, source, cible)
        acte("fusionner", mapOf("source" to source, "cible" to cible), at, listOf(source, cible))
    }

    fun annulerFusion(source: String, at: Long): Evenement =
        verrou.withLock { acte("annulerFusion", mapOf("source" to source), at, listOf(source)) }

    fun changerCapsule(id: String, etat: EtatCapsule, at: Long): Evenement = verrou.withLock {
        require(capsules.any { it.id == id }) { "Capsule inconnue : $id" }
        acte("changerCapsule", mapOf("capsule" to id, "etat" to etat.name), at)
    }

    /** Coupe le regard d'un sens : plus rien n'en est calculé ni montré, rien n'est perdu. */
    fun couperSens(id: String, at: Long): Evenement = verrou.withLock {
        require(sens.any { it.id == id }) { "Sens inconnu : $id" }
        acte("couperSens", mapOf("sens" to id), at)
    }

    fun reprendreSens(id: String, at: Long): Evenement = verrou.withLock {
        require(sens.any { it.id == id }) { "Sens inconnu : $id" }
        acte("reprendreSens", mapOf("sens" to id), at)
    }

    /** Rend l'identifiant de la question ; s'il y en a déjà une ouverte sur ce sujet, c'est la sienne. */
    fun poserQuestion(
        texte: String,
        choix: List<String>,
        sujet: String?,
        at: Long,
        entites: List<String> = emptyList(),
        sensibilite: Sensibilite = Sensibilite.NORMAL,
    ): String = verrou.withLock {
        require(choix.isNotEmpty() && choix.size == choix.toSet().size) { "Des choix distincts sont nécessaires" }
        val deja = questionsOuvertes(journal.lireTout(), at)
            .firstOrNull { if (sujet != null) it.sujet == sujet else it.sujet == null && it.texte == texte }
        deja?.id ?: interne(
            TYPE_QUESTION,
            mapOf("texte" to texte) + enListe("choix", choix) + listOfNotNull(sujet?.let { "sujet" to it }),
            at, entites, sensibilite,
        ).id
    }

    private fun exigerQuestion(id: String, at: Long) =
        requireNotNull(questionsOuvertes(journal.lireTout(), at).firstOrNull { it.id == id }) {
            "Aucune question ouverte « $id »"
        }

    fun repondre(idQuestion: String, choix: String, at: Long): Evenement = verrou.withLock {
        val q = exigerQuestion(idQuestion, at)
        require(choix in q.choix) { "Choix non proposé : $choix" }
        acte("repondre", mapOf("question" to q.id, "choix" to choix), at, listOf(q.id), q.sensibilite)
    }

    fun ignorerQuestion(idQuestion: String, at: Long): Evenement = verrou.withLock {
        val q = exigerQuestion(idQuestion, at)
        acte("ignorerQuestion", mapOf("question" to q.id), at, listOf(q.id), q.sensibilite)
    }

    /** À appeler quand le constat du flux a réellement été affiché. */
    fun noterMontre(cle: String, at: Long) = verrou.withLock {
        val i = requireNotNull(etat(at).inferences[cle]) { "Aucune inférence « $cle » à montrer" }
        // Un constat ne revient qu'au bout de 7 jours : plus tôt, c'est le même affichage qui se répète.
        val deja = journal.lireTout().any {
            it.type == TYPE_MONTRE && it.contenu?.get("cle") == cle && at - it.survenu in 0 until 6 * 86_400_000L
        }
        if (!deja) interne(TYPE_MONTRE, mapOf("cle" to cle), at, sensibilite = i.sensibilite)
    }

    fun flux(at: Long, zone: ZoneId, santeVisible: Boolean = false): Flux = verrou.withLock {
        val evts = journal.lireTout()
        composerFlux(
            evts, choses(visibles(evts)).values.filter { it.notee <= at },
            inferences(evts, actes(evts), at), at, zone, santeVisible,
        )
    }

    fun oublier(idEvenement: String, at: Long) = verrou.withLock { effacer(setOf(idEvenement), at) }

    /** Oublie une entité, celles fusionnées avec elle, et tous les événements qui les citent. */
    fun oublierEntite(id: String, at: Long) = verrou.withLock {
        val evts = journal.lireTout()
        val a = actes(evts)
        val groupe =
            if (id in a.entites) a.entites.keys.filter { a.representant(it) == a.representant(id) }.toSet()
            else setOf(id)
        require(id in a.entites || evts.any { id in it.entites && it.type != TYPE_OUBLI }) { "Entité inconnue : $id" }
        effacer(evts.filter { it.type != TYPE_OUBLI && citeEntite(it, groupe) }.map { it.id }.toSet(), at)
    }

    fun oublierChose(idChose: String, at: Long) = verrou.withLock {
        val cibles = journal.lireTout().filter { it.type != TYPE_OUBLI && citeChose(it, idChose) }
        require(cibles.isNotEmpty()) { "Chose inconnue : $idChose" }
        effacer(cibles.map { it.id }.toSet(), at)
    }

    private fun effacer(demandes: Set<String>, at: Long) {
        val evts = journal.lireTout()
        val confirmations = actes(evts).confirmations
        // Les actes qui ne parlent que d'une chose disparue partent avec elle.
        val cibles = demandes.toMutableSet()
        do {
            val suite = evts.filter { e ->
                e.id !in cibles && (e.type.startsWith(PREFIXE) || e.type.startsWith(PREFIXE_COEUR)) &&
                    e.entites.any { it in cibles }
            }
            cibles += suite.map { it.id }
        } while (suite.isNotEmpty())
        // Un énoncé confirmé vient de ses preuves : on le réécrit sans celles qui sont oubliées.
        val aRefaire = evts.filter { e ->
            e.type == PREFIXE + "confirmer" && e.id !in cibles &&
                e.contenu?.let { c -> liste(c, "preuve").any { it in cibles } } == true
        }
        journal.oublier(cibles + aRefaire.map { it.id }, at)
        for (e in aRefaire) {
            val cle = e.contenu!!.getValue("cle")
            val active = confirmations[cle]?.takeIf { it.acte == e.id } ?: continue
            val restant = journal.lireTout()
            val presents = restant.filter { it.contenu != null }.map { it.id }.toSet()
            val courante = hypotheses(restant, at).firstOrNull { it.second.cle == cle }?.second
            val preuves = (active.preuves + courante?.preuves.orEmpty()).intersect(presents)
            if (preuves.isNotEmpty()) {
                ecrireConfirmation(
                    cle, active.origine, courante?.enonce ?: cle, preuves, active.demiVie, e.sensibilite, at,
                )
            }
        }
    }

    private fun actes(evts: List<Evenement>) = Actes().also { a ->
        evts.filter { it.type.startsWith(PREFIXE) }.forEach(a::appliquer)
    }

    private fun visibles(evts: List<Evenement>) = evts.filter { it.contenu != null && it.type != TYPE_OUBLI }

    private class Regard(
        val id: String,
        val permanent: Boolean,
        val faits: (List<Evenement>) -> List<Fait>,
        val hypotheses: (List<Evenement>, List<Fait>, Long) -> List<Hypothese>,
    )

    /** Les sens non coupés, puis les capsules actives. */
    private fun regards(a: Actes) =
        sens.filter { it.id !in a.sensCoupes }.map { Regard(it.id, true, it::faits, it::hypotheses) } +
            capsules.filter { (a.capsules[it.id] ?: EtatCapsule.ACTIVE) == EtatCapsule.ACTIVE }
                .map { Regard(it.id, false, it::faits, it::hypotheses) }

    /** Ce qu'un regard a le droit de lire : une liste figée, et pour un sens les seuls événements sûrs. */
    private fun lisibles(regard: Regard, evts: List<Evenement>): List<Evenement> = Collections.unmodifiableList(
        if (regard.permanent) evts.filter { it.confiance >= SEUIL_CONFIANCE } else evts.toList(),
    )

    /** Les clés qui commencent par le nom d'un sens lui sont réservées, coupé ou non. */
    private fun permise(regard: Regard, cle: String) = regard.permanent || sens.none { cle.startsWith(it.id) }

    private fun faits(regard: Regard, evts: List<Evenement>): List<Fait> {
        val parId = evts.associateBy { it.id }
        return regard.faits(evts).filter { permise(regard, it.cle) }.mapNotNull { f ->
            val preuves = f.preuves.filter { it in parId }.toSet()
            if (preuves.isEmpty()) return@mapNotNull null
            // Un fait n'est pas plus sûr que sa preuve la moins sûre.
            val plafond = preuves.minOf { parId.getValue(it).confiance }
            f.copy(preuves = preuves, confiance = f.confiance.coerceIn(0.0, plafond), provenance = regard.id)
        }
    }

    private fun hypotheses(evts: List<Evenement>, at: Long): List<Pair<String, Hypothese>> {
        val vus = visibles(evts)
        return regards(actes(evts)).flatMap { r ->
            val lus = lisibles(r, vus)
            r.hypotheses(lus, faits(r, lus), at).filter { permise(r, it.cle) }.map { r.id to it }
        }
    }

    private fun inferences(evts: List<Evenement>, a: Actes, at: Long): Map<String, Inference> {
        val parId = visibles(evts).associateBy { it.id }
        fun sensibilite(preuves: Set<String>) = preuves.maxOf { parId.getValue(it).sensibilite }

        val resultat = LinkedHashMap<String, Inference>()
        val proposees = hypotheses(evts, at)
        for ((origine, h) in proposees) {
            if (h.cle in a.confirmations || h.cle in resultat) continue
            val toutes = h.preuves.filter { it in parId }.toSet()
            var preuves = toutes
            a.refus[h.cle]?.let { refus ->
                preuves = preuves.filter {
                    val e = parId.getValue(it)
                    it !in refus.preuves && e.rang > refus.rang && e.survenu > refus.at
                }.toSet()
                // Plusieurs événements d'une même chose ne font qu'une nouvelle preuve.
                val sujets = preuves.map { parId.getValue(it).contenu!!["chose"] ?: it }.toSet()
                if (sujets.size < PREUVES_APRES_REFUS) preuves = emptySet()
            }
            if (preuves.isEmpty()) continue
            val derniere = minOf(h.survenueDerniere, preuves.maxOf { parId.getValue(it).survenu })
            // La sensibilité vient de tout ce qui a servi, même de ce qu'un refus écarte des preuves.
            val i = Inference(
                h.cle, origine, h.enonce, h.confiance, preuves, derniere, h.demiVieJours,
                EtatInference.PROPOSEE, sensibilite(toutes), h.question, h.pistes,
            )
            if (i.existeA(at)) resultat[h.cle] = i
        }
        val ids = regards(a).map { it.id }.toSet()
        for ((cle, c) in a.confirmations) {
            if (c.origine !in ids) continue
            val courante = proposees.firstOrNull { it.second.cle == cle }?.second
            val preuves = (c.preuves + courante?.preuves.orEmpty()).filter { it in parId }.toSet()
            if (preuves.isEmpty()) continue
            resultat[cle] = Inference(
                cle, c.origine, courante?.enonce ?: c.enonce, 1.0, preuves, c.at, c.demiVie,
                EtatInference.CONFIRMEE, sensibilite(preuves), courante?.question, courante?.pistes.orEmpty(),
            )
        }
        return resultat
    }

    fun etat(at: Long): Etat = verrou.withLock {
        val evts = journal.lireTout()
        val a = actes(evts)
        val entites = a.entitesFusionnees()
        val vus = visibles(evts)
        Etat(
            faits = regards(a).flatMap { faits(it, lisibles(it, vus)) },
            inferences = inferences(evts, a, at),
            regles = a.regles,
            entites = entites,
            capsules = capsules.associate { it.id to (a.capsules[it.id] ?: EtatCapsule.ACTIVE) },
            corrections = a.corrections.map { it.copy(entite = a.representant(it.entite)) }
                .filter { it.entite in entites },
            choses = choses(vus),
            sensCoupes = a.sensCoupes,
        )
    }

    fun decider(intention: Intention, at: Long, minuteDuJour: Int): Verdict = verrou.withLock {
        val origine = intention.origine
        if (origine is Origine.Demande) {
            val acte = journal.lireTout().firstOrNull { it.id == origine.evenement }
            require(acte?.type == PREFIXE + "demander" && acte.contenu != null) {
                "« ${origine.evenement} » n'est pas une demande de l'utilisateur"
            }
        }
        decider(intention, etat(at).regles.values, minuteDuJour)
    }

    fun resoudre(mention: String, contexte: Contexte, at: Long): Resolution = verrou.withLock {
        etat(at).let { resoudre(mention, contexte, it.entites.values, it.corrections) }
    }

    /** Explique une règle, une inférence ou un fait ; null si la clé ne désigne rien de visible. */
    fun pourquoi(cle: String, at: Long): Explication? = verrou.withLock {
        val etat = etat(at)
        val regle = etat.regles[cle]
        val inference = etat.inferences[cle]
        val fait = etat.faits.firstOrNull { it.cle == cle }
        val (enonce, preuves) = when {
            regle != null -> regle.enonce to setOf(regle.evenement)
            inference != null -> inference.enonce to inference.preuves
            fait != null -> fait.valeurs.entries.joinToString { "${it.key} : ${it.value}" } to fait.preuves
            else -> return@withLock null
        }
        Explication(enonce, journal.lireTout().filter { it.id in preuves }, listOfNotNull(regle))
    }

    /** Événements connus à [at] ; PRIVE et SANTE seulement s'ils sont demandés. */
    fun extraire(sphereDemandee: Set<Sensibilite>, at: Long): List<Evenement> = verrou.withLock {
        visibles(journal.lireTout()).filter {
            it.recu <= at && (it.sensibilite == Sensibilite.NORMAL || it.sensibilite in sphereDemandee)
        }
    }

    /** Vide la mémoire du journal ; le cœur ne sert plus ensuite. */
    fun fermer() = verrou.withLock { journal.fermer() }
}
