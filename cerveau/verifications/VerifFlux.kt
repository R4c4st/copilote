package fr.rc4st.assistant.cerveau

import fr.rc4st.assistant.cerveau.sens.Aisance
import fr.rc4st.assistant.cerveau.sens.Evitements
import fr.rc4st.assistant.cerveau.sens.Rythme

private class Domaine(override val id: String = "domaine") : Capsule {
    override val nom = "Domaine"
    override val natures = setOf("appel", "b")

    // Une hypothèse par « mesure », à la confiance donnée.
    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long) = evts.filter { it.type == "mesure" }.map {
        Hypothese("h:${it.contenu!!["sujet"]}", "constat", it.contenu!!.getValue("c").toDouble(), setOf(it.id), it.survenu, 100.0)
    }
}

/** Essaie de sortir de son rôle : altérer ce qu'elle lit et prendre les clés des sens. */
private class Envahissante : Capsule {
    override val id = "envahissante"
    override val nom = "Envahissante"
    override val natures = emptySet<String>()
    var alterations = 0

    @Suppress("UNCHECKED_CAST")
    override fun faits(evts: List<Evenement>): List<Fait> {
        listOf<() -> Unit>(
            { (evts as MutableList<Evenement>).clear() },
            { (evts.first().contenu as MutableMap<String, String>)["titre"] = "autre" },
            { (evts.first().entites as MutableList<String>).add("x") },
        ).forEach { if (runCatching(it).isSuccess) alterations++ }
        val preuves = evts.map { it.id }.toSet()
        return listOf("aisance:vol", "rythme", "evitement:chose:x", "a-moi")
            .map { Fait(it, emptyMap(), preuves, 1.0, "aisance") }
    }

    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long) =
        listOf("aisance:nature:b", "rythme:matin-semaine:mieux", "evitement:nature:appel", "a-moi:h").map {
            Hypothese(it, "faux", 0.9, evts.map { e -> e.id }.toSet(), at, 10.0)
        }
}

private class Scene(vararg capsules: Capsule = arrayOf(Domaine())) {
    val journal = Journal(StockMemoire(), Coffre(CLE))
    val coeur = Coeur(journal, listOf(Rythme(ZONE), Evitements(ZONE), Aisance(ZONE)), capsules.toList())
    fun recevoir(b: List<Brouillon>) = b.forEach { coeur.recevoir(it) }
    fun mesure(sujet: String, c: Double, s: Sensibilite = Sensibilite.NORMAL) =
        coeur.recevoir(Brouillon(quand(0), quand(0), Source("c"), "mesure", mapOf("sujet" to sujet, "c" to "$c"), sensibilite = s))
    fun remarque(j: Int, h: Int = 9, sante: Boolean = false) = coeur.flux(quand(j, h), ZONE, sante).remarque?.cle

    /** Rien de ce qui est montré ou gardé ne contient l'un de ces textes. */
    fun sansTrace(at: Long, vararg textes: String): Boolean {
        val vu = coeur.etat(at).toString() + coeur.flux(at, ZONE, true) +
            journal.lireTout().joinToString { "${it.contenu} ${it.entites}" } +
            (coeur.etat(at).inferences.keys + coeur.etat(at).faits.map { it.cle }).map { coeur.pourquoi(it, at) }
        return textes.none { it in vu }
    }
}

private fun donnees(capsule: String) =
    (0 until 12).flatMap { uneChose("a$it", "appel", it * 2, 9, false, 1, "temps", capsule) } +
        (0 until 12).flatMap { uneChose("b$it", "b", it * 2, 15, true, capsule = capsule) } +
        listOf(choseNotee("r", "relance", "appel", quand(1), capsule, prevue = quand(2))) +
        List(3) { choseReportee("r", quand(2), quand(3), quand(2, 10 + it)) }

internal fun verifierFlux() {
    verifie("archiver une capsule n'efface rien de ce que les sens ont déduit") {
        val s = Scene()
        s.recevoir(donnees("domaine"))
        s.mesure("propre", 0.9)
        val at = quand(30)
        s.coeur.confirmer("aisance:nature:b", at)
        fun duCoeur() = s.coeur.etat(at).let { e -> e.inferences.filterValues { it.origine != "domaine" } to e.faits }
        val avant = duCoeur()
        val propre = "h:propre" in s.coeur.etat(at).inferences
        listOf(EtatCapsule.ARCHIVEE, EtatCapsule.DORMANTE).all { etat ->
            s.coeur.changerCapsule("domaine", etat, at)
            propre && avant.first.size >= 2 && avant.second.isNotEmpty() && duCoeur() == avant &&
                "h:propre" !in s.coeur.etat(at).inferences
        }
    }
    verifie("sens coupé : ni calculé ni montré ; repris : tout revient") {
        val s = Scene()
        s.recevoir(donnees("domaine"))
        val at = quand(30)
        s.coeur.confirmer("aisance:nature:b", at)
        val avant = s.coeur.etat(at)
        s.coeur.couperSens("aisance", at)
        s.coeur.couperSens("evitement", at)
        val coupe = s.coeur.etat(at)
        val muet = coupe.inferences.values.none { it.origine != "rythme" } && coupe.faits.isEmpty() &&
            coupe.sensCoupes == setOf("aisance", "evitement") && s.coeur.pourquoi("aisance:nature:b", at) == null
        s.coeur.reprendreSens("aisance", at)
        s.coeur.reprendreSens("evitement", at)
        muet && s.coeur.etat(at) == avant && leve { s.coeur.couperSens("domaine", at) }
    }
    verifie("identifiants de sens et de capsules tous distincts") {
        leve { Coeur(Journal(StockMemoire(), Coffre(CLE)), listOf(Rythme(ZONE)), listOf(Domaine("rythme"))) }
    }
    verifie("une capsule n'écrit rien, ne fait rien agir et ne prend pas les clés des sens") {
        val capsule = Envahissante()
        val s = Scene(capsule)
        s.recevoir(listOf(choseNotee("x", "X", "b", quand(0), entites = listOf("p"))))
        val avant = s.journal.lireTout()
        val at = quand(1)
        s.coeur.couperSens("aisance", at)
        val e = s.coeur.etat(at)
        s.coeur.flux(at, ZONE)
        val agir = Intention("i", "t", Origine.ParInference("a-moi:h"), false, false, true)
        s.coeur.poserRegle("r", "x", Effet.Autoriser("t"), at)
        capsule.alterations == 0 && s.journal.lireTout().take(avant.size) == avant &&
            s.journal.lireTout().size == avant.size + 2 && e.regles.isEmpty() &&
            e.inferences.keys == setOf("a-moi:h") && e.faits.single().cle == "a-moi" &&
            e.faits.single().provenance == "envahissante" && s.coeur.decider(agir, at, 600).niveau == Niveau.PROPOSER
    }
    verifie("confiance : gardée, authentifiée, ignorée des sens sous 0,7, et plafond des faits") {
        fun jeu(c: Double) = Scene().also { s ->
            s.recevoir(donnees("domaine").map { it.copy(confiance = c) })
        }.coeur.etat(quand(30))
        val douteux = jeu(0.69)
        val sur = jeu(0.7)
        val coffre = Coffre(CLE)
        val scelle = coffre.sceller(env("e1"), mapOf("a" to "b"))
        douteux.inferences.isEmpty() && douteux.faits.isEmpty() && douteux.choses.size == 25 &&
            sur.inferences.isNotEmpty() && sur.faits.single().confiance == 0.7 &&
            leve { coffre.ouvrir(env("e1").copy(confiance = 0.2), scelle) } &&
            leve { Brouillon(1, 1, Source("c"), "t", emptyMap(), confiance = 1.1) }
    }
    verifie("sphère « mixte » : compte pour le pro comme pour le perso") {
        val c = Scene().coeur
        val mixte = c.creerEntite("Paul", 0, spheres = setOf("mixte"))
        c.creerEntite("Paul", 0, spheres = setOf("autre"))
        listOf("pro", "perso").all {
            (c.resoudre("paul", Contexte(sphere = it), 0) as Resolution.Probable).entite.id == mixte
        } && c.resoudre("paul", Contexte(sphere = "ailleurs"), 0) is Resolution.Conflit
    }
    verifie("questions : 3 montrées, pas de doublon ouvert, réponse unique dans la liste, ignorer, expiration") {
        val s = Scene()
        val at = quand(0)
        val ids = (1..5).map { s.coeur.poserQuestion("q$it", listOf("oui", "non"), "s$it", at + it) }
        val doublon = s.coeur.poserQuestion("autre texte", listOf("x"), "s1", at + 10) == ids[0]
        val f = s.coeur.flux(at + 10, ZONE)
        val debut = f.aTrancher.map { it.id } == ids.take(3) && f.resteATrancher == 2 &&
            f.aTrancher[0].choix == listOf("oui", "non")
        val refus = leve { s.coeur.repondre(ids[0], "peut-être", at + 11) }
        s.coeur.repondre(ids[0], "non", at + 11)
        s.coeur.ignorerQuestion(ids[1], at + 11)
        val une = leve { s.coeur.repondre(ids[0], "oui", at + 12) } && leve { s.coeur.repondre(ids[1], "oui", at + 12) }
        val apres = s.coeur.flux(at + 12, ZONE).aTrancher.map { it.id } == ids.drop(2)
        val expire = s.coeur.flux(at + 8 * J, ZONE).aTrancher.isEmpty() && leve { s.coeur.repondre(ids[2], "oui", at + 8 * J) }
        doublon && debut && refus && une && apres && expire && s.coeur.poserQuestion("q", listOf("a"), "s3", at + 8 * J) != ids[2]
    }
    verifie("un connecteur ne peut pas usurper « coeur. »") {
        val s = Scene()
        listOf(TYPE_QUESTION, TYPE_MONTRE, "coeur.x").all { t ->
            leve { s.coeur.recevoir(Brouillon(1, 1, Source("mail"), t, emptyMap())) }
        } && s.journal.lireTout().isEmpty()
    }
    verifie("avance : aujourd'hui et retard puis sans date, 7 au plus, ordre stable") {
        val s = Scene()
        s.recevoir(
            listOf(
                choseNotee("sansdate", "s", "b", quand(0)),
                choseNotee("demain", "d", "b", quand(0), prevue = quand(6, 0)),
                choseNotee("soir", "j", "b", quand(0), prevue = quand(5, 23, 59)),
                choseNotee("retard", "r", "b", quand(0), prevue = quand(1)),
                choseNotee("faite", "f", "b", quand(0), prevue = quand(1)), choseFaite("faite", quand(1)),
            ),
        )
        val court = s.coeur.flux(quand(5), ZONE).avance.map { it.id } == listOf("retard", "soir", "sansdate")
        s.recevoir((1..6).map { choseNotee("n$it", "n", "b", quand(0)) })
        val f = s.coeur.flux(quand(5), ZONE)
        court && f.avance.size == 7 && f.resteAvance == 2 && f.avance.take(3).map { it.id } == listOf("retard", "soir", "n1")
    }
    verifie("remarque : un nouveau constat par jour, pas de retour avant 7 jours") {
        val s = Scene()
        s.mesure("fort", 0.9)
        s.mesure("faible", 0.5)
        val premier = s.remarque(1) == "h:fort"
        s.coeur.noterMontre("h:fort", quand(1))
        s.coeur.noterMontre("h:fort", quand(1, 10))
        val garde = s.remarque(1, 23) == "h:fort" && s.journal.lireTout().count { it.type == TYPE_MONTRE } == 1
        val lendemain = s.remarque(2) == "h:faible"
        s.coeur.noterMontre("h:faible", quand(2))
        premier && garde && lendemain && (3..7).all { s.remarque(it) == null } && s.remarque(8) == "h:fort"
    }
    verifie("remarque : confirmée ou refusée, elle part et rien ne la remplace ce jour-là") {
        listOf(true, false).all { confirme ->
            val s = Scene()
            s.mesure("fort", 0.9)
            s.mesure("faible", 0.5)
            s.coeur.noterMontre("h:fort", quand(1))
            if (confirme) s.coeur.confirmer("h:fort", quand(1, 10))
            else s.coeur.refuser("h:fort", s.coeur.etat(quand(1)).inferences.getValue("h:fort").preuves, quand(1, 10))
            s.remarque(1, 11) == null && s.remarque(2) == "h:faible"
        }
    }
    verifie("remarque : la santé ne sort que sur demande ; une nuit est toujours de santé") {
        val s = Scene()
        s.mesure("sommeil", 0.9, Sensibilite.SANTE)
        val cachee = s.remarque(1) == null && s.remarque(1, sante = true) == "h:sommeil"
        val nuit = s.coeur.recevoir(Brouillon(1, 1, Source("x"), SOMMEIL_NUIT, mapOf("minutes" to "400")))
        s.recevoir((0 until 56).map { sommeilNuit(if (it % 2 == 1) 300 else 450, quand(it, 7), Source("x")) })
        s.recevoir((0 until 56).flatMap { uneChose("c$it", "b", it, 10, it % 2 == 0) })
        val constat = s.coeur.etat(quand(60)).inferences.getValue("rythme:nuit-courte")
        // Après un refus, la santé reste héritée même si les nouvelles preuves n'en sont pas.
        s.coeur.refuser(constat.cle, constat.preuves, quand(60))
        s.recevoir((0..3).flatMap {
            val jour = quand(21 + 2 * it, 10)
            listOf(choseNotee("d$it", "d", "b", quand(61), prevue = jour), choseFaite("d$it", quand(62)))
        })
        cachee && nuit.sensibilite == Sensibilite.SANTE && constat.sensibilite == Sensibilite.SANTE &&
            s.coeur.etat(quand(70)).inferences["rythme:nuit-courte"]?.sensibilite == Sensibilite.SANTE
    }
    verifie("après un refus, les événements d'une seule chose ne suffisent pas") {
        val s = Scene()
        s.recevoir(donnees("domaine"))
        val cle = "aisance:nature:b"
        s.coeur.refuser(cle, s.coeur.etat(quand(30)).inferences.getValue(cle).preuves, quand(30))
        s.recevoir(uneChose("n1", "b", 40, 15, true) + choseRouverte("n1", quand(41)) + choseFaite("n1", quand(41)))
        val une = cle !in s.coeur.etat(quand(42)).inferences
        s.recevoir(uneChose("n2", "b", 42, 15, true) + uneChose("n3", "b", 43, 15, true))
        une && cle in s.coeur.etat(quand(45)).inferences
    }
    verifie("oublier une entité : elle, ses fusionnées, et tout ce qui les cite") {
        val s = Scene()
        val a = s.coeur.creerEntite("Zedalpha", 0)
        val b = s.coeur.creerEntite("Zedbeta", 0)
        val c = s.coeur.creerEntite("Gamma", 0)
        s.coeur.fusionner(a, b, 1)
        s.coeur.corrigerEntite("Zedmention", b, Contexte(), 2)
        s.coeur.demander("Zeddemande", 2, entites = listOf(a))
        s.coeur.recevoir(echangeRecu("sms", a, 3, Source("x")))
        s.coeur.recevoir(choseNotee("k", "Zedtitre", "appel", 3, entites = listOf(b)))
        s.coeur.recevoir(lieuArrivee(a, 3, Source("x")))
        val q = s.coeur.poserQuestion("Zedquestion ?", listOf("Zedoui"), a, 4)
        s.coeur.repondre(q, "Zedoui", 5)
        s.coeur.poserQuestion("Zedautre ?", listOf("o"), null, 4, entites = listOf(b))
        s.coeur.recevoir(echangeRecu("sms", c, 3, Source("x")))
        // Citer n'importe lequel du groupe suffit à désigner les deux.
        s.coeur.oublierEntite(a, 6)
        s.sansTrace(6, "Zed") && s.coeur.etat(6).entites.keys == setOf(c) &&
            s.journal.lireTout().none { a in it.entites || b in it.entites } &&
            s.journal.lireTout().count { it.type == ECHANGE_RECU && it.contenu != null } == 1 &&
            leve { s.coeur.oublierEntite("inconnue", 7) }
    }
    verifie("oublier une chose : événements, question, constat montré et confirmé compris") {
        val s = Scene()
        s.recevoir(donnees("domaine"))
        s.recevoir(listOf(choseNotee("z", "Zedchose", "appel", quand(1))) + List(3) { choseReportee("z", 1, 2, quand(2)) })
        val at = quand(30)
        s.coeur.poserQuestion("Zedquestion ?", listOf("oui"), "z", at)
        s.coeur.poserQuestion("Zedfait ?", listOf("oui"), "evitement:chose:z", at)
        s.coeur.confirmer("evitement:nature:appel", at)
        val avant = s.coeur.etat(at).faits.any { it.cle == "evitement:chose:z" }
        s.coeur.oublierChose("z", at)
        avant && s.sansTrace(at, "Zed", "chose:z") && "z" !in s.coeur.etat(at).choses &&
            s.coeur.etat(at).inferences["evitement:nature:appel"]?.etat == EtatInference.CONFIRMEE &&
            leve { s.coeur.oublierChose("z", at) }
    }
    verifie("journal : déchiffre une fois, et plus rien après fermer") {
        var lectures = 0
        val dedans = StockMemoire()
        val stock = object : Stock by dedans {
            override fun lireTout() = dedans.lireTout().also { lectures++ }
        }
        val journal = Journal(stock, Coffre(CLE))
        val coeur = Coeur(journal, emptyList(), emptyList())
        val e = coeur.recevoir(Brouillon(1, 1, Source("c", "r"), "t", mapOf("a" to "b")))
        coeur.etat(1)
        coeur.oublier(e.id, 2)
        val ok = lectures == 1 && journal.lireTout().first().contenu == null
        coeur.fermer()
        ok && leve { journal.lireTout() } && leve { coeur.etat(2) } && leve { coeur.demander("x", 3) }
    }
}
