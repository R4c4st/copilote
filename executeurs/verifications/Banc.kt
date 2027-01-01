package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.*
import java.time.LocalDateTime
import java.time.ZoneId

val PARIS: ZoneId = ZoneId.of("Europe/Paris")

fun quand(jour: String, heure: String = "10:00") = LocalDateTime.parse("${jour}T$heure").atZone(PARIS).toInstant().toEpochMilli()

const val H = 3_600_000L
const val MIN = 60_000L

class Banc {
    val fa = FauxAgenda()
    val registre = FauxRegistre()
    val fh = FauxHorloge()
    private val stock = StockMemoire()
    var at = quand("2027-01-04")
    var actif = true
    var cible = "perso"
    val depuis = quand("2027-01-04")

    lateinit var coeur: Coeur

    init {
        demarrer()
        coeur.poserRegle("agenda", "Écrire dans mon agenda", Effet.Autoriser("agenda.projeter"), at)
    }

    /** Nouveau processus : seuls le journal, le registre et les services restent. */
    fun demarrer() {
        coeur = Coeur(Journal(stock, Coffre(ByteArray(32) { it.toByte() })), emptyList(), emptyList())
    }

    private fun autorisation() = Ordre.Autorisation(coeur, PARIS)
    private fun agenda() = Agenda(coeur, fa, registre, Interrupteur { actif }, PARIS)

    fun demande(texte: String = "fais-le") = Origine.Demande(coeur.demander(texte, at).id)
    fun ordre(action: Action, origine: Origine = demande()): Ordre =
        (autorisation().demander(action, origine, at) as Reponse.Accordee).ordre
    fun refuse(action: Action, origine: Origine) = autorisation().demander(action, origine, at) is Reponse.Refusee

    fun synchro() = agenda().synchroniser(ordre(Action.ProjeterAgenda, Origine.ParRegle("agenda")), cible, depuis, at)
    /** Une passe qui peut tomber en panne, comme dans l'application. */
    fun essai() = try { synchro() } catch (p: Panne) { null }
    fun retirerTout() = agenda().retirerTout(at)
    fun horloge(action: Action, texte: String = "fais-le") = Horloge(coeur, fh, PARIS).executer(ordre(action, demande(texte)), at)

    fun noter(id: String, titre: String, prevue: Long?) = coeur.recevoir(choseNotee(id, titre, "rdv", at, prevue = prevue))
    fun reporter(id: String, a: Long) = coeur.recevoir(choseReportee(id, at, a, at))
    fun planifier(id: String, a: Long) = coeur.recevoir(chosePlanifiee(id, a, at))
    fun finir(id: String) = coeur.recevoir(choseFaite(id, at))
    fun rouvrir(id: String) = coeur.recevoir(choseRouverte(id, at))
    fun abandonner(id: String) = coeur.recevoir(choseAbandonnee(id, at))

    fun chose(id: String) = coeur.etat(at).choses.getValue(id)
    fun evts(type: String) = coeur.extraire(Sensibilite.entries.toSet(), at).filter { it.type == type }
    fun questions() = evts("coeur.question")
    fun ouvertes(): List<Evenement> {
        val closes = (evts("soi.repondre") + evts("soi.ignorerQuestion")).mapNotNull { it.contenu?.get("question") }.toSet()
        return questions().filter { it.id !in closes }
    }
    fun texte() = ouvertes().single().contenu!!.getValue("texte")
    fun repondre(choix: String) = coeur.repondre(ouvertes().single().id, choix, at)
}
