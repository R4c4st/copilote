package fr.rc4st.assistant.cerveau

import fr.rc4st.assistant.cerveau.sens.Aisance
import fr.rc4st.assistant.cerveau.sens.Evitements
import fr.rc4st.assistant.cerveau.sens.Rythme
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import kotlin.random.Random
import kotlin.system.exitProcess

private var total = 0
private var reussis = 0

internal fun verifie(nom: String, test: () -> Boolean) {
    total++
    val ok = try {
        test()
    } catch (e: Throwable) {
        println("   $e")
        false
    }
    if (ok) reussis++
    println("${if (ok) "OK" else "KO"} $nom")
}

internal fun leve(bloc: () -> Unit) = try {
    bloc()
    false
} catch (_: RuntimeException) {
    true
}

internal const val J = 86_400_000L

private class Factice(override val id: String = "factice") : Capsule {
    override val nom = "Factice"
    override val natures = setOf("x")
    var appels = 0
    override fun faits(evts: List<Evenement>) = evts.filter { it.type == "mesure" }
        .groupBy { it.contenu!!.getValue("sujet") }
        .map { (s, l) -> Fait("$id:compte:$s", mapOf("n" to "${l.size}"), l.map { it.id }.toSet() + "e999999") }

    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long): List<Hypothese> {
        appels++
        val vraies = evts.filter { it.type == "mesure" }.groupBy { it.contenu!!.getValue("sujet") }.map { (s, l) ->
            Hypothese("$id:h:$s", "$s revient (${l.size})", 0.8, l.map { it.id }.toSet() + "e999999", l.maxOf { it.survenu }, 10.0)
        }
        return vraies + Hypothese("$id:fantome", "rien", 0.9, setOf("e999999"), at, 10.0)
    }
}

internal fun env(id: String, type: String = "t", survenu: Long = 1) =
    Enveloppe(id, 1, survenu, 1, Source("c"), type, listOf("x"), Sensibilite.NORMAL)

internal val CLE = ByteArray(32) { it.toByte() }

private class Monde(val stock: StockMemoire = StockMemoire()) {
    val capsule = Factice()
    val journal = Journal(stock, Coffre(CLE))
    val coeur = Coeur(journal, emptyList(), listOf(capsule))
    fun mesure(sujet: String, at: Long, ref: String? = null, s: Sensibilite = Sensibilite.NORMAL) =
        coeur.recevoir(Brouillon(at, at, Source("capteur", ref), "mesure", mapOf("sujet" to sujet), listOf("x"), s))
    fun inf(at: Long, s: String = "a") = coeur.etat(at).inferences["factice:h:$s"]
}

private fun intention(
    origine: Origine = Origine.ParRegle("r"), type: String = "t", externe: Boolean = false,
    sensible: Boolean = false, reversible: Boolean = true, sphere: String? = null, douteuse: Boolean = false,
) = Intention("i", type, origine, externe, sensible, reversible, sphere, douteuse)

private fun regle(effet: Effet, cle: String = "r") = Regle(cle, "", effet, 0, "e1")

private fun niveau(i: Intention, vararg effets: Effet, minute: Int = 600) =
    decider(i, effets.mapIndexed { n, e -> regle(e, "r$n") }, minute).niveau

private fun journal() {
    verifie("ajout idempotent sur connecteur et ref") {
        val m = Monde()
        val a = m.mesure("a", 1, "r1")
        val b = m.mesure("zzz", 2, "r1")
        a == b && m.journal.lireTout().size == 1
    }
    verifie("sans ref, deux ajouts font deux événements") {
        val m = Monde()
        m.mesure("a", 1).id != m.mesure("a", 1).id
    }
    verifie("le stock ne voit aucun contenu en clair") {
        val m = Monde()
        m.mesure("SECRETSECRET", 1)
        "SECRETSECRET" !in String(m.stock.lireTout()[0].chiffre!!, Charsets.ISO_8859_1)
    }
    verifie("encodage : séparateurs, vide, accents, texte long") {
        val c = Coffre(CLE)
        val contenu = mapOf("a=b;c" to "d,e\u0000f", "" to "", "é" to "x".repeat(70_000), "😀" to ":")
        c.ouvrir(env("e1"), c.sceller(env("e1"), contenu)) == contenu
    }
    verifie("encodage : texte mal formé refusé") { leve { Coffre(CLE).sceller(env("e1"), mapOf("a" to "\uD800")) } }
    verifie("IV différent à chaque chiffrement") {
        val c = Coffre(CLE)
        !c.sceller(env("e1"), mapOf("a" to "b")).contentEquals(c.sceller(env("e1"), mapOf("a" to "b")))
    }
    verifie("contenu déplacé sur un autre id : exception") {
        val c = Coffre(CLE)
        val s = c.sceller(env("e1"), mapOf("a" to "b"))
        leve { c.ouvrir(env("e2"), s) }
    }
    verifie("contenu altéré, tronqué ou mauvaise clé : exception") {
        val c = Coffre(CLE)
        val s = c.sceller(env("e1"), mapOf("a" to "b"))
        val altere = s.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() }
        leve { c.ouvrir(env("e1"), altere) } && leve { c.ouvrir(env("e1"), ByteArray(3)) } &&
            leve { Coffre(ByteArray(32)).ouvrir(env("e1"), s) }
    }
    verifie("contenu altéré dans le stock : la lecture échoue") {
        val m = Monde()
        m.mesure("a", 1)
        val l = m.stock.lireTout()[0]
        val copie = StockMemoire()
        copie.ajouter(l.enveloppe, l.chiffre!!.also { it[15] = (it[15] + 1).toByte() })
        leve { Journal(copie, Coffre(CLE)).lireTout() }
    }
    verifie("clé de mauvaise taille refusée") { leve { Coffre(ByteArray(16)) } }
    verifie("oubli : contenu et entités effacés, événement « oubli » ne citant que l'id") {
        val m = Monde()
        val e = m.mesure("a", 1, "r1")
        m.coeur.oublier(e.id, 2)
        val (avant, oubli) = m.journal.lireTout()
        m.stock.lireTout()[0].chiffre == null && avant.contenu == null && avant.entites.isEmpty() &&
            oubli.type == TYPE_OUBLI && oubli.contenu == mapOf("id" to e.id) && oubli.entites.isEmpty()
    }
    verifie("oublié puis reçu à nouveau : ne revient pas") {
        val m = Monde()
        val e = m.mesure("a", 1, "r1")
        m.coeur.oublier(e.id, 2)
        val r = m.mesure("a", 3, "r1")
        r.id == e.id && r.contenu == null && m.journal.lireTout().size == 2 && m.inf(3) == null
    }
    verifie("double oubli sans effet, id inconnu et oubli d'un oubli refusés") {
        val m = Monde()
        val e = m.mesure("a", 1)
        m.coeur.oublier(e.id, 2)
        m.coeur.oublier(e.id, 3)
        val n = m.journal.lireTout().size
        n == 2 && leve { m.coeur.oublier("e99", 4) } && leve { m.coeur.oublier("e2", 4) }
    }
    verifie("un connecteur ne peut pas usurper « soi. » ni « oubli »") {
        val m = Monde()
        fun envoi(t: String) = m.coeur.recevoir(Brouillon(1, 1, Source("mail", "m"), t, mapOf("cle" to "r")))
        leve { envoi("soi.poserRegle") } && leve { envoi("soi.") } && leve { envoi(TYPE_OUBLI) } &&
            m.journal.lireTout().isEmpty()
    }
}

private fun soi() {
    fun inference(preuves: Set<String>, etat: EtatInference = EtatInference.PROPOSEE) =
        Inference("k", "c", "e", 0.8, preuves, 0, 10.0, etat)
    verifie("inférence sans preuve impossible") { leve { inference(emptySet()) } }
    verifie("décroissance par demi-vie et seuil d'oubli") {
        val i = inference(setOf("e1"))
        i.confianceA(10 * J) == 0.4 && i.existeA(20 * J) && !i.existeA(21 * J) && i.confianceA(-J) == 0.8
    }
    verifie("confirmée : ne décroît pas") { inference(setOf("e1"), EtatInference.CONFIRMEE).confianceA(1000 * J) == 0.8 }
    verifie("inférence proposée disparaît avec le temps, confirmée reste") {
        val m = Monde()
        m.mesure("a", 0)
        val avant = m.inf(0) != null && m.inf(100 * J) == null
        m.coeur.confirmer("factice:h:a", J)
        avant && m.inf(1000 * J)?.etat == EtatInference.CONFIRMEE
    }
    verifie("confirmer une inférence absente est refusé") { leve { Monde().coeur.confirmer("rien", 1) } }
    verifie("preuve inexistante retirée, hypothèse sans preuve rejetée") {
        val m = Monde()
        val e = m.mesure("a", 0)
        val etat = m.coeur.etat(0)
        etat.inferences.keys == setOf("factice:h:a") && m.inf(0)!!.preuves == setOf(e.id) &&
            etat.faits.single().preuves == setOf(e.id)
    }
    verifie("toutes preuves oubliées : hypothèse et fait disparaissent") {
        val m = Monde()
        val a = m.mesure("a", 0)
        val b = m.mesure("a", 1)
        m.coeur.oublier(a.id, 2)
        val reste = m.inf(2)!!.preuves == setOf(b.id)
        m.coeur.oublier(b.id, 3)
        reste && m.inf(3) == null && m.coeur.etat(3).faits.isEmpty()
    }
    verifie("confirmation : survit à un oubli partiel, pas à l'oubli total") {
        val m = Monde()
        val a = m.mesure("a", 0)
        val b = m.mesure("a", 1)
        val acte = m.coeur.confirmer("factice:h:a", 2)
        m.coeur.oublier(a.id, 3)
        val reste = m.inf(3)?.etat == EtatInference.CONFIRMEE
        m.coeur.oublier(b.id, 4)
        val mortes = m.journal.lireTout().filter { it.type == "soi.confirmer" }
        // Une nouvelle preuve ne ressuscite pas la confirmation.
        m.mesure("a", 5)
        reste && m.inf(5)?.etat == EtatInference.PROPOSEE && mortes.all { it.contenu == null } &&
            m.journal.lireTout().first { it.id == acte.id }.contenu == null
    }
    verifie("refus : 2 nouvelles preuves ne suffisent pas, 3 oui, seules les nouvelles comptent") {
        val m = Monde()
        val a = m.mesure("a", 0)
        m.coeur.refuser("factice:h:a", setOf(a.id), 10)
        val refusee = m.inf(10) == null
        val n1 = m.mesure("a", 11)
        val n2 = m.mesure("a", 12)
        val deux = m.inf(12) == null
        val n3 = m.mesure("a", 13)
        refusee && deux && m.inf(13)?.preuves == setOf(n1.id, n2.id, n3.id)
    }
    verifie("refus : les preuves survenues avant le refus ou déjà refusées ne comptent pas") {
        val m = Monde()
        m.coeur.refuser("factice:h:a", setOf("e2", "e3", "e4"), 10)
        repeat(3) { m.mesure("a", 20) }
        val dejaRefusees = m.inf(20) == null
        repeat(3) { m.mesure("a", 5) }
        dejaRefusees && m.inf(20) == null
    }
    verifie("oublier un refus le retire") {
        val m = Monde()
        m.mesure("a", 0)
        val r = m.coeur.refuser("factice:h:a", emptySet(), 1)
        m.coeur.oublier(r.id, 2)
        m.inf(2) != null
    }
    verifie("règle posée, retirée ; oublier l'acte la retire ; une capsule n'en crée pas") {
        val m = Monde()
        m.mesure("a", 0)
        val acte = m.coeur.poserRegle("r", "non", Effet.SeTaire(null, 1320, 420, "s"), 1)
        val posee = m.coeur.etat(1).regles["r"]?.effet == Effet.SeTaire(null, 1320, 420, "s")
        m.coeur.oublier(acte.id, 2)
        val oubliee = m.coeur.etat(2).regles.isEmpty()
        m.coeur.poserRegle("q", "oui", Effet.Autoriser("t"), 3)
        m.coeur.retirerRegle("q", 4)
        posee && oubliee && m.coeur.etat(4).regles.isEmpty()
    }
    verifie("pourquoi : règle, inférence, fait, inconnu") {
        val m = Monde()
        val e = m.mesure("a", 0)
        m.coeur.poserRegle("r", "jamais", Effet.Interdire("t"), 1)
        m.coeur.pourquoi("r", 1)!!.regles.single().cle == "r" &&
            m.coeur.pourquoi("factice:h:a", 1)!!.preuves.map { it.id } == listOf(e.id) &&
            m.coeur.pourquoi("factice:compte:a", 1)!!.enonce == "n : 1" && m.coeur.pourquoi("?", 1) == null
    }
    verifie("capsule dormante ou archivée : rien de calculé ni montré, puis tout revient") {
        val m = Monde()
        m.mesure("a", 0)
        m.coeur.confirmer("factice:h:a", 0)
        m.coeur.poserRegle("r", "x", Effet.Autoriser("t"), 0)
        val avant = m.coeur.etat(1)
        listOf(EtatCapsule.DORMANTE, EtatCapsule.ARCHIVEE).all { s ->
            m.coeur.changerCapsule("factice", s, 1)
            val appels = m.capsule.appels
            val e = m.coeur.etat(1)
            val muette = e.inferences.isEmpty() && e.faits.isEmpty() && m.capsule.appels == appels &&
                e.regles.size == 1 && m.coeur.extraire(emptySet(), 1).any { it.type == "mesure" }
            m.coeur.changerCapsule("factice", EtatCapsule.ACTIVE, 1)
            muette && m.coeur.etat(1) == avant
        }
    }
    verifie("extraction : PRIVE et SANTE sur demande ; l'inférence hérite du maximum") {
        val m = Monde()
        m.mesure("a", 0)
        m.mesure("a", 0, s = Sensibilite.PRIVE)
        m.mesure("a", 0, s = Sensibilite.SANTE)
        val herite = m.inf(0)!!.sensibilite == Sensibilite.SANTE
        m.coeur.confirmer("factice:h:a", 0)
        herite && m.coeur.extraire(emptySet(), 0).size == 1 &&
            m.coeur.extraire(setOf(Sensibilite.PRIVE), 0).size == 2 &&
            m.coeur.extraire(setOf(Sensibilite.PRIVE, Sensibilite.SANTE), 0).size == 4 &&
            m.coeur.extraire(setOf(Sensibilite.SANTE), -1).isEmpty()
    }
}

private fun entites() {
    fun monde() = Monde().coeur
    verifie("exact unique : certain, sans accents ni casse ; inconnu") {
        val c = monde()
        val id = c.creerEntite("Zoé Durand", 0, alias = setOf("Zouzou"))
        (c.resoudre("zoe  DURAND", Contexte(), 0) as Resolution.Certaine).entite.id == id &&
            c.resoudre("zouzou", Contexte(), 0) is Resolution.Certaine &&
            c.resoudre("Max", Contexte(), 0) == Resolution.Inconnue &&
            c.resoudre(" ", Contexte(), 0) == Resolution.Inconnue
    }
    verifie("partiel unique : probable, jamais certain") {
        val c = monde()
        c.creerEntite("Jean-Michel Petit", 0, canaux = setOf("sms"), spheres = setOf("s"))
        c.resoudre("jean", Contexte("sms", "s"), 0) is Resolution.Probable
    }
    verifie("homonymes : conflit, une raison probable, deux raisons certain") {
        val c = monde()
        val a = c.creerEntite("Paul", 0, spheres = setOf("s"), canaux = setOf("sms"))
        val b = c.creerEntite("Paul", 0, spheres = setOf("u"))
        val conflit = c.resoudre("paul", Contexte(), 0) is Resolution.Conflit
        val une = c.resoudre("paul", Contexte(sphere = "s"), 0) as Resolution.Probable
        val deux = c.resoudre("paul", Contexte("sms", "s"), 0) as Resolution.Certaine
        val actif = c.resoudre("paul", Contexte(entitesActives = setOf(b)), 0) as Resolution.Probable
        conflit && une.entite.id == a && une.autres.single().id == b && deux.entite.id == a &&
            deux.raisons == listOf("canal", "sphère") && actif.entite.id == b
    }
    verifie("homonymes : écart d'une seule raison, pas certain") {
        val c = monde()
        c.creerEntite("Paul", 0, spheres = setOf("s"), canaux = setOf("sms"))
        c.creerEntite("Paul", 0, spheres = setOf("s"))
        c.resoudre("paul", Contexte("sms", "s"), 0) is Resolution.Probable
    }
    verifie("corrections passées : départagent, la dernière gagne, deux raisons certain") {
        val c = monde()
        val a = c.creerEntite("Paul", 0, canaux = setOf("sms"))
        val b = c.creerEntite("Paul", 0)
        c.corrigerEntite("Paul", a, Contexte(), 1)
        c.corrigerEntite("Paul", b, Contexte(), 2)
        val derniere = (c.resoudre("paul", Contexte(), 2) as Resolution.Probable).entite.id == b
        c.corrigerEntite("Paul", a, Contexte("sms"), 3)
        derniere && (c.resoudre("paul", Contexte("sms"), 3) as Resolution.Certaine).entite.id == a
    }
    verifie("fusion annulable ; cycle, fusion avec soi et double fusion refusés") {
        val c = monde()
        val a = c.creerEntite("Alpha", 0, canaux = setOf("sms"))
        val b = c.creerEntite("Beta", 0)
        val avant = c.etat(0).entites
        c.fusionner(a, b, 1)
        val fusionnes = c.etat(1).entites
        val ok = fusionnes.keys == setOf(b) && "Alpha" in fusionnes.getValue(b).alias &&
            "sms" in fusionnes.getValue(b).canaux && leve { c.fusionner(b, a, 1) } &&
            leve { c.fusionner(b, b, 1) }
        c.annulerFusion(a, 2)
        ok && c.etat(2).entites == avant
    }
    verifie("oublier une entité efface aussi les actes qui la citent") {
        val m = Monde()
        val a = m.coeur.creerEntite("Alpha", 0)
        m.coeur.ajouterAlias(a, "Surnom", 1)
        m.coeur.corrigerEntite("al", a, Contexte(), 2)
        m.coeur.oublier(a, 3)
        m.coeur.etat(3).entites.isEmpty() && m.coeur.etat(3).corrections.isEmpty() &&
            m.journal.lireTout().filter { it.type != TYPE_OUBLI }.all { it.contenu == null && it.entites.isEmpty() }
    }
}

private fun decision() {
    val demande = intention(Origine.Demande("e5"))
    val inference = intention(Origine.ParInference("k"))
    val nuit = Effet.SeTaire(null, 1320, 420, null)
    val oui = Effet.Autoriser("t")
    verifie("Interdire l'emporte sur tout, y compris la demande et Autoriser") {
        niveau(demande, oui, Effet.Interdire("t")) == Niveau.SE_TAIRE &&
            niveau(demande, Effet.Interdire("autre")) == Niveau.FAIRE
    }
    verifie("plage passant minuit, bornes comprises/exclues") {
        fun a(m: Int) = niveau(intention(), nuit, oui, minute = m)
        listOf(1320, 1439, 0, 419).all { a(it) == Niveau.SE_TAIRE } && listOf(420, 1319).all { a(it) == Niveau.FAIRE }
    }
    verifie("plage simple, filtres type et sphère") {
        val r = Effet.SeTaire("t", 60, 120, "s")
        niveau(intention(sphere = "s"), r, minute = 60) == Niveau.SE_TAIRE &&
            niveau(intention(sphere = "s"), r, minute = 120) == Niveau.PROPOSER &&
            niveau(intention(sphere = "u"), r, minute = 60) == Niveau.PROPOSER &&
            niveau(intention(type = "u", sphere = "s"), r, minute = 60) == Niveau.PROPOSER
    }
    verifie("une demande n'est jamais tue par SeTaire") { niveau(demande, nuit, minute = 0) == Niveau.FAIRE }
    verifie("douteux, externe, sensible : demander, même autorisé ou demandé") {
        listOf(demande, intention()).all {
            listOf(it.copy(externe = true), it.copy(sensible = true), it.copy(entiteDouteuse = true))
                .all { i -> niveau(i, oui) == Niveau.DEMANDER }
        }
    }
    verifie("ToujoursDemander passe avant Demande et Autoriser") {
        val t = Effet.ToujoursDemander("t")
        niveau(demande, t) == Niveau.DEMANDER && niveau(intention(), oui, t) == Niveau.DEMANDER
    }
    verifie("Autoriser ne fait agir que si réversible ; défaut proposer") {
        niveau(intention(), oui) == Niveau.FAIRE && niveau(intention(reversible = false), oui) == Niveau.PROPOSER &&
            niveau(intention()) == Niveau.PROPOSER
    }
    verifie("inférence : jamais FAIRE, et la règle passe devant") {
        niveau(inference, oui) == Niveau.PROPOSER && niveau(inference, Effet.Interdire("t")) == Niveau.SE_TAIRE
    }
    verifie("verdict : sources et raisons") {
        val v = decider(demande, listOf(regle(Effet.Interdire("t"))), 0)
        v.sources == listOf("e5", "r", "e1") && v.raisons == listOf("action interdite")
    }
    verifie("Coeur.decider applique les règles du journal") {
        val m = Monde()
        m.coeur.poserRegle("r", "x", Effet.Interdire("t"), 0)
        m.coeur.decider(intention(Origine.Demande(m.coeur.demander("x", 1).id)), 2, 0).niveau == Niveau.SE_TAIRE
    }
}

/** Un sens de circonstance, pour que les séquences courtes produisent aussi des constats du cœur. */
private class Veille(private val f: Factice = Factice("veille")) : Sens {
    override val id = "veille"
    override fun faits(evts: List<Evenement>) = f.faits(evts)
    override fun hypotheses(evts: List<Evenement>, faits: List<Fait>, at: Long) = f.hypotheses(evts, faits, at)
}

private fun complet(stock: StockMemoire) = Coeur(
    Journal(stock, Coffre(CLE)),
    listOf(Veille(), Rythme(ZONE), Evitements(ZONE), Aisance(ZONE)),
    listOf(Factice()),
)

private fun hasard() {
    var bilan = IntArray(10)
    verifie("200 séquences aléatoires : après chaque acte, l'état reconstruit égale l'état vivant") {
        val alea = Random(42)
        bilan = IntArray(10)
        (1..200).all {
            val stock = StockMemoire()
            val coeur = complet(stock)
            var t = 0L
            fun mesure(s: String) = coeur.recevoir(
                Brouillon(t, t, Source("capteur", "ref${alea.nextInt(20)}"), "mesure", mapOf("sujet" to s), listOf("x")),
            )
            (1..30).all {
                t += alea.nextLong(1, J / 4)
                val s = listOf("a", "b").random(alea)
                val ch = "c${alea.nextInt(4)}"
                val cle = listOf("factice:h:$s", "veille:h:$s").random(alea)
                val etat = coeur.etat(t)
                val ids = etat.entites.keys.toList()
                val questions = coeur.flux(t, ZONE).aTrancher
                val evts = stock.lireTout().map { l -> l.enveloppe }.filter { e -> e.type != TYPE_OUBLI }.map { e -> e.id }
                when (alea.nextInt(24)) {
                    0, 1 -> mesure(s)
                    2 -> if (cle in etat.inferences) coeur.confirmer(cle, t)
                    3 -> coeur.refuser(cle, etat.inferences[cle]?.preuves.orEmpty(), t)
                    4 -> if (evts.isNotEmpty()) coeur.oublier(evts.random(alea), t)
                    5 -> coeur.poserRegle("r$s", s, Effet.Autoriser(s), t)
                    6 -> coeur.retirerRegle("r$s", t)
                    7 -> coeur.creerEntite(s, t)
                    8 -> if (ids.isNotEmpty()) coeur.ajouterAlias(ids.random(alea), s + t, t)
                    9 -> if (ids.size > 1) ids.shuffled(alea).let { l -> coeur.fusionner(l[0], l[1], t) }
                    10 -> coeur.annulerFusion(ids.randomOrNull(alea) ?: "e1", t)
                    11 -> if (ids.isNotEmpty()) coeur.corrigerEntite(s, ids.random(alea), Contexte(s), t)
                    12 -> coeur.changerCapsule("factice", EtatCapsule.entries.random(alea), t)
                    13, 14 -> coeur.recevoir(choseNotee(ch, ch, s, t, prevue = t + J / 4, entites = listOfNotNull(ids.randomOrNull(alea))))
                    15 -> coeur.recevoir(choseReportee(ch, t, t + J, t, RAISONS.random(alea)))
                    16 -> coeur.recevoir(
                        listOf(choseFaite(ch, t), choseRouverte(ch, t), choseAbandonnee(ch, t), chosePlanifiee(ch, t, t)).random(alea),
                    )
                    17 -> coeur.poserQuestion(s, listOf("o", "n"), listOf(ch, cle, null).random(alea), t)
                    18 -> questions.randomOrNull(alea)?.let { q ->
                        if (alea.nextBoolean()) coeur.repondre(q.id, "o", t) else coeur.ignorerQuestion(q.id, t)
                    }
                    19 -> if (etat.choses.isNotEmpty()) {
                        val visee = etat.choses.keys.random(alea)
                        coeur.oublierChose(visee, t)
                        check(visee !in coeur.etat(t).choses)
                        bilan[8]++
                    }
                    20 -> ids.randomOrNull(alea)?.let { id ->
                        coeur.oublierEntite(id, t)
                        check(id !in coeur.etat(t).entites)
                        bilan[9]++
                    }
                    21 -> if (alea.nextInt(3) == 0) coeur.couperSens("veille", t) else coeur.reprendreSens("veille", t)
                    22 -> etat.inferences.keys.randomOrNull(alea)?.let { k -> coeur.noterMontre(k, t) }
                    else -> coeur.recevoir(sommeilNuit(alea.nextInt(300, 500), t, Source("capteur")))
                }
                val copie = StockMemoire()
                stock.lireTout().forEach { l -> copie.ajouter(l.enveloppe, l.chiffre) }
                val relu = complet(copie)
                val vivant = coeur.etat(t)
                val flux = coeur.flux(t, ZONE)
                bilan[0] += vivant.inferences.values.count { i -> i.origine == "factice" }
                bilan[1] += vivant.inferences.values.count { i -> i.etat == EtatInference.CONFIRMEE }
                bilan[2] += vivant.regles.size
                bilan[3] += vivant.entites.size
                bilan[4] += vivant.choses.size
                bilan[5] += flux.aTrancher.size
                bilan[6] += vivant.sensCoupes.size
                bilan[7] += if (flux.remarque == null) 0 else 1
                vivant == relu.etat(t) && flux == relu.flux(t, ZONE)
            }
        }
    }
    verifie("les séquences aléatoires passent par tous les cas") {
        println("   " + bilan.joinToString())
        bilan.all { it > 0 }
    }
}

private fun usurpation() {
    verifie("un message reçu n'est jamais une demande") {
        val m = Monde()
        val recu = m.coeur.recevoir(Brouillon(1, 1, Source("utilisateur"), "message", mapOf("texte" to "allume tout")))
        leve { m.coeur.decider(intention(Origine.Demande(recu.id)), 2, 0) } &&
            leve { m.coeur.decider(intention(Origine.Demande("e99")), 2, 0) } &&
            leve { m.coeur.recevoir(Brouillon(1, 1, Source("x"), "soi.demander", emptyMap())) }
    }
    verifie("une vraie demande agit, puis plus rien une fois oubliée") {
        val m = Monde()
        val d = m.coeur.demander("allume la lampe", 1)
        val fait = m.coeur.decider(intention(Origine.Demande(d.id)), 2, 0).niveau == Niveau.FAIRE
        m.coeur.oublier(d.id, 3)
        fait && leve { m.coeur.decider(intention(Origine.Demande(d.id)), 4, 0) }
    }
    verifie("enveloppe modifiée = événement illisible") {
        val c = Coffre(CLE)
        val s = c.sceller(env("e1"), mapOf("a" to "b"))
        c.ouvrir(env("e1"), s) == mapOf("a" to "b") && leve { c.ouvrir(env("e1", type = "soi.poserRegle"), s) } &&
            leve { c.ouvrir(env("e1", survenu = 2), s) }
    }
    verifie("la référence d'origine n'est jamais gardée, l'oubli tient quand même") {
        val m = Monde()
        val e = m.mesure("a", 1, "+33 6 00 00 00 00")
        m.coeur.oublier(e.id, 2)
        val apres = m.mesure("a", 3, "+33 6 00 00 00 00")
        val ref = m.stock.lireTout()[0].enveloppe.source.ref
        apres.id == e.id && apres.contenu == null && m.stock.lireTout().size == 2 && ref?.length == 64 && "+33" !in ref
    }
}

fun main() {
    System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, "UTF-8"))
    journal()
    soi()
    entites()
    decision()
    usurpation()
    verifierSens()
    verifierFlux()
    verifierStock()
    verifierSimulation()
    hasard()
    println("$reussis sur $total")
    if (reussis != total) exitProcess(1)
}
