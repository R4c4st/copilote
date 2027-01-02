package fr.rc4st.assistant.modeles

import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.system.exitProcess

private var total = 0
private var reussis = 0

private fun verifie(nom: String, test: () -> Boolean) {
    total++
    val ok = try { test() } catch (e: Throwable) { println("   $e"); false }
    if (ok) reussis++
    println("${if (ok) "OK" else "KO"} $nom")
}

private val PARIS = ZoneId.of("Europe/Paris")
private fun date(a: Int, m: Int, j: Int, h: Int = 12, min: Int = 0) =
    ZonedDateTime.of(a, m, j, h, min, 0, 0, PARIS).toInstant().toEpochMilli()
private val T = date(2026, 12, 15)

private class Faux(override val id: String) : Fournisseur {
    override val modele = "modele-$id"
    val recus: MutableList<Demande> = Collections.synchronizedList(mutableListOf())
    var erreur: (() -> Exception)? = null
    var morceaux = listOf<String>()
    var jetons = 100L
    var reponse: ((Demande) -> String)? = null
    var pendant: () -> Unit = {}
    override fun demander(d: Demande, delaiMs: Long, surMorceau: ((String) -> Unit)?, annulation: Annulation): Reponse {
        recus += d
        pendant()
        morceaux.forEach { surMorceau?.invoke(it) }
        erreur?.let { throw it() }
        val texte = reponse?.invoke(d) ?: if (morceaux.isEmpty()) "réponse de $id" else morceaux.joinToString("")
        return Reponse(texte, jetons / 2, 0, jetons)
    }
}

private val ENTITES = listOf(
    Entite(listOf("Loïc Toussaint", "Loïc", "Lolo")),
    Entite(listOf("Stéphanie Boulay", "Stéphanie")),
    Entite(listOf("Baccarat"), "Lieu"),
)

private class Banc(
    global: Long = 1_000_000_000, reserve: Long = 0, plafondRole: Long = 1_000_000_000,
    sensibiliteB: Sensibilite = Sensibilite.SANTE, liste: List<String> = listOf("a", "b"),
) {
    val a = Faux("a")
    val b = Faux("b")
    val c = Faux("c")
    val traces: MutableList<Trace> = Collections.synchronizedList(mutableListOf())
    val signaux: MutableList<Signal> = Collections.synchronizedList(mutableListOf())
    private val tarif = Tarif(1_000_000, 100_000, 2_000_000)
    val routeur = Routeur(
        listOf(a, b, c),
        Configuration(
            Role.entries.associateWith {
                ConfigRole(if (it == Role.RELECTURE) listOf("b", "a") else liste, 5_000, plafondRole)
            },
            mapOf(
                "a" to Accord("alpha", Sensibilite.SANTE, tarif),
                "b" to Accord("beta", sensibiliteB, tarif),
                "c" to Accord("alpha", Sensibilite.SANTE, tarif),
            ),
            global, reserve, PARIS,
        ),
        Masque(ENTITES), { signaux += it }, { traces += it }, { 0 },
    )
    fun ask(texte: String = "bonjour", role: Role = Role.PROFOND, at: Long = T, s: Sensibilite = Sensibilite.NORMAL) =
        routeur.demander(role, Demande(texte, sensibilite = s, maxJetonsSortie = 100), at)
}

private fun Resultat.auteur() = (this as? Proposition)?.auteur
private fun Resultat.motif() = (this as? Echec)?.motif

private fun routage() {
    verifie("réponse : une Proposition du titulaire") {
        Banc().ask() == Proposition("réponse de a", "a", Etat.COMPLETE)
    }
    verifie("liste blanche vide : refus clair, rien ne part") {
        val x = Banc(liste = emptyList())
        x.ask().motif() == Motif.AUCUN_AUTORISE && x.a.recus.isEmpty() && x.b.recus.isEmpty() && x.c.recus.isEmpty()
    }
    verifie("un fournisseur non autorisé ne reçoit jamais rien, même quand tout échoue") {
        val x = Banc()
        x.a.erreur = { ErreurFournisseur.Panne() }
        x.b.erreur = { ErreurFournisseur.Panne() }
        repeat(8) { x.ask() }
        x.c.recus.isEmpty()
    }
    verifie("délai, quota, panne, exception inconnue : repli tracé") {
        listOf<() -> Exception>(
            { ErreurFournisseur.Delai() }, { ErreurFournisseur.Quota() }, { ErreurFournisseur.Panne() }, { IllegalStateException() },
        ).all { e ->
            val x = Banc()
            x.a.erreur = e
            x.ask().auteur() == "b" && x.traces.size == 2 && x.traces[1].repliDe == "a"
        }
    }
    verifie("clé invalide : repli et signalement") {
        val x = Banc()
        x.a.erreur = { ErreurFournisseur.CleInvalide() }
        x.ask().auteur() == "b" && Signal.CleRefusee("a") in x.signaux
    }
    verifie("refus : aucun repli") {
        val x = Banc()
        x.a.erreur = { ErreurFournisseur.Refus() }
        x.ask().motif() == Motif.REFUS_DU_MODELE && x.b.recus.isEmpty()
    }
    verifie("panne en cours de parole : interrompue, pas de repli") {
        val x = Banc()
        x.a.morceaux = listOf("Bonjour ", "Raph")
        x.a.erreur = { ErreurFournisseur.Panne() }
        val dit = StringBuilder()
        val r = x.routeur.demander(Role.PAROLE, Demande("salut"), T, { dit.append(it) })
        r == Proposition("Bonjour Raph", "a", Etat.INTERROMPUE) && dit.toString() == "Bonjour Raph" && x.b.recus.isEmpty()
    }
    verifie("annulation : transmission arrêtée, pas de repli ni d'échec au coupe-circuit") {
        val x = Banc()
        x.a.morceaux = listOf("un ", "deux ", "trois ")
        repeat(4) {
            val stop = Annulation()
            val dit = StringBuilder()
            val r = x.routeur.demander(Role.PAROLE, Demande("compte"), T, { m -> dit.append(m); stop.annuler() }, stop)
            check(r == Proposition("un ", "a", Etat.ANNULEE) && dit.toString() == "un ")
        }
        x.b.recus.isEmpty() && x.ask().auteur() == "a"
    }
    verifie("annulation avant l'appel : rien ne part") {
        val x = Banc()
        val stop = Annulation().apply { annuler() }
        x.routeur.demander(Role.PROFOND, Demande("x"), T, annulation = stop).motif() == Motif.ANNULE && x.a.recus.isEmpty()
    }
    verifie("coupe-circuit : 3 échecs, 5 min à l'écart, un essai, puis retour") {
        val x = Banc()
        x.a.erreur = { ErreurFournisseur.Panne() }
        repeat(3) { x.ask() }
        x.ask(at = T + 299_999)
        val ecarte = x.a.recus.size == 3
        x.ask(at = T + 300_000)
        x.ask(at = T + 300_001)
        val unSeulEssai = x.a.recus.size == 4
        x.a.erreur = null
        ecarte && unSeulEssai && x.ask(at = T + 600_001).auteur() == "a" && x.ask(at = T + 600_002).auteur() == "a"
    }
    verifie("sensibilité : au-dessus de l'accord on passe au suivant, sinon refus") {
        val x = Banc(sensibiliteB = Sensibilite.NORMAL, liste = listOf("b", "a"))
        val y = Banc(sensibiliteB = Sensibilite.PRIVE, liste = listOf("b"))
        x.ask(s = Sensibilite.SANTE).auteur() == "a" && y.ask(s = Sensibilite.SANTE).motif() == Motif.SENSIBILITE &&
            x.b.recus.isEmpty() && y.b.recus.isEmpty()
    }
}

private fun couts() {
    // « bonjour » : au plus 71 jetons d'entrée et 100 de sortie, soit 271 ; le réel vaut 250 pour 50 + 100.
    verifie("coût régularisé après l'appel, en micro-unités") {
        val x = Banc()
        x.a.jetons = 10
        x.ask()
        x.routeur.budget.depense(T) == 25L && x.traces.single().cout == 25L
    }
    verifie("100 appels simultanés ne dépassent pas le plafond") {
        val x = Banc(global = 2_000)
        val depart = CountDownLatch(1)
        val retenus = CountDownLatch(1)
        val reussites = AtomicInteger()
        val finis = AtomicInteger()
        x.a.jetons = 10
        x.a.pendant = { retenus.await() }
        val fils = List(100) {
            thread { depart.await(); if (x.ask() is Proposition) reussites.incrementAndGet(); finis.incrementAndGet() }
        }
        depart.countDown()
        val limite = System.currentTimeMillis() + 10_000
        while (finis.get() + x.a.recus.size < 100 && System.currentTimeMillis() < limite) Thread.sleep(2)
        val engage = x.routeur.budget.depense(T)
        retenus.countDown()
        fils.forEach { it.join() }
        engage <= 2_000 && reussites.get() == 7 && x.routeur.budget.depense(T) == 175L
    }
    verifie("plafond global : seul RAPIDE continue dans sa réserve, puis refus") {
        val x = Banc(global = 300, reserve = 400)
        x.ask()
        val profond = x.ask().motif() == Motif.PLAFOND
        val r1 = x.ask(role = Role.RAPIDE) is Proposition
        val r2 = x.ask(role = Role.RAPIDE).motif() == Motif.PLAFOND
        profond && r1 && r2 && x.routeur.budget.depense(T) == 500L
    }
    verifie("plafond par rôle indépendant") {
        val x = Banc(plafondRole = 300)
        x.ask()
        x.ask().motif() == Motif.PLAFOND && x.ask(role = Role.DICTEE) is Proposition
    }
    verifie("alerte à 80 % une seule fois par mois") {
        val x = Banc(global = 1_500)
        repeat(3) { x.ask() }
        val avant = x.signaux.isEmpty()
        repeat(2) { x.ask() }
        avant && x.signaux == listOf(Signal.BudgetA80("2026-12"))
    }
    verifie("changement de mois à minuit heure de Paris") {
        val x = Banc(global = 300)
        x.ask(at = date(2026, 12, 31, 23, 30))
        x.ask(at = date(2026, 12, 31, 23, 59)).motif() == Motif.PLAFOND && x.ask(at = date(2027, 1, 1, 0, 30)) is Proposition
    }
    verifie("appel sans décompte : le maximum reste compté, sauf quota") {
        val x = Banc(liste = listOf("a"))
        x.a.erreur = { ErreurFournisseur.Quota() }
        x.ask()
        val rien = x.routeur.budget.depense(T) == 0L
        x.a.erreur = { ErreurFournisseur.Delai() }
        x.ask()
        rien && x.routeur.budget.depense(T) == 271L
    }
}

private fun relecture() {
    verifie("relecture : autre éditeur, une seule passe, ébauche intacte") {
        val x = Banc()
        val ebauche = Proposition("Loïc viendra lundi", "a", Etat.COMPLETE)
        val r = x.routeur.relire(Demande("Préviens Loïc"), ebauche, T)
        r == Relecture.Remarques("réponse de b", "b") && x.b.recus.size == 1 && x.a.recus.isEmpty() &&
            "Loïc" !in x.b.recus[0].texte && ebauche.texte == "Loïc viendra lundi"
    }
    verifie("relecture indisponible : « non relue », pas de second relecteur") {
        val x = Banc()
        x.b.erreur = { ErreurFournisseur.Panne() }
        val r = x.routeur.relire(Demande("q"), Proposition("e", "c", Etat.COMPLETE), T)
        (r as Relecture.NonRelue).mention == "non relue" && x.b.recus.size == 1 && x.a.recus.isEmpty()
    }
    verifie("relecture : jamais le même éditeur, budget propre") {
        val x = Banc(plafondRole = 1)
        val y = Banc()
        x.routeur.relire(Demande("q"), Proposition("e", "a", Etat.COMPLETE), T) == Relecture.NonRelue(Motif.PLAFOND) &&
            y.routeur.relire(Demande("q"), Proposition("e", "b", Etat.COMPLETE), T) is Relecture.Remarques &&
            y.b.recus.isEmpty() && y.a.recus.size == 1
    }
}

private fun masque() {
    val m = Masque(ENTITES)
    verifie("masque aller-retour : alias, accents, casse, même pseudonyme") {
        val texte = "LOIC voit Stephanie Boulay chez Baccarat ; Lolo rappelle Loïc Toussaint."
        val s = m.session(texte)
        val masque = s.masquer(texte)
        masque == "Personne 1 voit Personne 2 chez Lieu 1 ; Personne 1 rappelle Personne 1." &&
            s.retablir("personne 1 et Personne 2 à Lieu 1") == "LOIC et Stephanie Boulay à Baccarat"
    }
    verifie("masque : mots entiers seulement") {
        m.session().masquer("Loïcia et Baccarats") == "Loïcia et Baccarats"
    }
    verifie("masque : téléphones, mails, IBAN, liens, codes") {
        val texte = "06 12 34 56 78, +33 6 12 34 56 78, +44 20 7946 0958, camille@exemple.fr, " +
            "FR76 3000 6000 0112 3456 7890 189, https://exemple.fr/a?b=1, www.exemple.com, code 48151, à 14.30 ou 3,5"
        val s = m.session(texte)
        val r = s.masquer(texte)
        r == "Téléphone 1, Téléphone 2, Téléphone 3, Mail 1, IBAN 1, Lien 1, Lien 2, code Code 1, à 14.30 ou 3,5" &&
            s.retablir(r) == texte
    }
    verifie("masque : « Personne 1 » déjà présent, pas de collision") {
        val texte = "Personne 1 du formulaire, c'est Loïc."
        val s = m.session(texte)
        val r = s.masquer(texte)
        r == "Personne 1 du formulaire, c'est Personne 2." && s.retablir(r) == texte
    }
    verifie("restes suspects") {
        m.restesSuspects("Demain Loïc voit Kevin. Ensuite M. Durand part à Metz.") == listOf("Kevin", "Durand", "Metz")
    }
    verifie("repli masqué, réponse rétablie même en morceaux coupés") {
        val x = Banc()
        x.a.erreur = { ErreurFournisseur.Panne() }
        x.b.morceaux = listOf("Pers", "onne 1", " arrive, dit Personne", " 1")
        val dit = StringBuilder()
        val r = x.routeur.demander(Role.PAROLE, Demande("Où est Loïc ?"), T, { dit.append(it) })
        x.b.recus[0].texte == "Où est Personne 1 ?" && dit.toString() == "Loïc arrive, dit Loïc" &&
            (r as Proposition).texte == "Loïc arrive, dit Loïc"
    }
}

private fun traces() {
    verifie("ni clé ni contenu dans les traces, signaux, résultats et toString") {
        val secret = "sk-TRES-SECRET-42"
        val x = Banc()
        x.a.erreur = { RuntimeException("401 pour la clé $secret") }
        x.b.erreur = { ErreurFournisseur.CleInvalide() }
        val r = x.ask("contenu confidentiel")
        val tout = "$r ${x.traces} ${x.signaux} ${Cle(secret)}"
        secret !in tout && "confidentiel" !in tout && x.traces.size == 2
    }
}

private fun parole() {
    fun decouper(texte: String, pas: Int): List<String> {
        val f = PhrasesEnFlux()
        return texte.chunked(pas).flatMap { f.ajouter(it) } + f.terminer()
    }
    verifie("phrases : heures, M., décimales, etc., adresses web") {
        val texte = "Rdv à 14.30 avec M. Martin. Il faut 3,5 m, des câbles, etc. pour www.exemple.fr/a.b?x=1 ! Ça va ? Oui… reste"
        val attendu = listOf(
            "Rdv à 14.30 avec M. Martin.", "Il faut 3,5 m, des câbles, etc. pour www.exemple.fr/a.b?x=1 !", "Ça va ?", "Oui…", "reste",
        )
        listOf(1, 3, 1000).all { decouper(texte, it) == attendu }
    }
    verifie("phrase très longue coupée à une virgule après 180 caractères") {
        val debut = "mot, ".repeat(36) + "et encore,"
        decouper("$debut la suite, puis la fin.", 7) == listOf(debut, "la suite, puis la fin.")
    }
    val f = FinDeTour()
    verifie("fin de tour : 1 s, ou 2,2 s après hésitation ou mot de liaison") {
        !f.juger("je viens demain", 999).fini && f.juger("je viens demain", 1_000).fini &&
            listOf("je viens euh", "je viens parce que", "le plan de,", "je viens et…").all {
                !f.juger(it, 2_199).fini && f.juger(it, 2_200).fini
            }
    }
    verifie("mode réflexion : jamais sur silence, « c'est tout » retiré, ou toucher") {
        !f.juger("je réfléchis", 60_000, reflexion = true).fini &&
            f.juger("On livre lundi, c’est tout.", 1_000, reflexion = true) == Tour(true, "On livre lundi") &&
            !f.juger("c'est tout ce que je sais", 9_000, reflexion = true).fini &&
            f.juger("je réfléchis", 0, reflexion = true, touche = true) == Tour(true, "je réfléchis")
    }
}

fun main() {
    routage()
    couts()
    relecture()
    masque()
    traces()
    parole()
    println("$reussis/$total")
    exitProcess(if (reussis == total) 0 else 1)
}
