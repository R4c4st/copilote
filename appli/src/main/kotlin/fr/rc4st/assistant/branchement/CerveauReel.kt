package fr.rc4st.assistant.branchement

import fr.rc4st.assistant.cerveau.CHOSE_ABANDONNEE
import fr.rc4st.assistant.cerveau.CHOSE_FAITE
import fr.rc4st.assistant.cerveau.CHOSE_NOTEE
import fr.rc4st.assistant.cerveau.CHOSE_PLANIFIEE
import fr.rc4st.assistant.cerveau.CHOSE_REPORTEE
import fr.rc4st.assistant.cerveau.CHOSE_ROUVERTE
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.Coffre
import fr.rc4st.assistant.cerveau.EtatChose
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Inference
import fr.rc4st.assistant.cerveau.Journal
import fr.rc4st.assistant.cerveau.RAISONS
import fr.rc4st.assistant.cerveau.SOMMEIL_NUIT
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.StockFichier
import fr.rc4st.assistant.cerveau.TYPE_QUESTION
import fr.rc4st.assistant.cerveau.choseAbandonnee
import fr.rc4st.assistant.cerveau.choseFaite
import fr.rc4st.assistant.cerveau.choseNotee
import fr.rc4st.assistant.cerveau.chosePlanifiee
import fr.rc4st.assistant.cerveau.choseReportee
import fr.rc4st.assistant.cerveau.choseRouverte
import fr.rc4st.assistant.cerveau.choses
import fr.rc4st.assistant.cerveau.sens.Aisance
import fr.rc4st.assistant.cerveau.sens.Evitements
import fr.rc4st.assistant.cerveau.sens.Rythme
import fr.rc4st.assistant.executeurs.Action
import fr.rc4st.assistant.executeurs.FAITE
import fr.rc4st.assistant.executeurs.pourquoiAction
import fr.rc4st.assistant.prise.Avance
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Constat
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Jugement
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Preuve
import fr.rc4st.assistant.prise.Question
import fr.rc4st.assistant.prise.RAISONS_DE_REPORT
import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.prise.SensCoupe
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import fr.rc4st.assistant.cerveau.Chose as ChoseDuCoeur

private val TOUT = Sensibilite.entries.toSet()
private const val EXPIRATION_QUESTION = 7 * 86_400_000L

private val SENS = mapOf(
    "rythme" to "ton rythme",
    "evitement" to "ce qui glisse",
    "aisance" to "ce qui te réussit",
)

/** L'adaptateur entre la prise et le moteur. Tout passe sur Dispatchers.IO, un appel à la fois. */
class CerveauReel(
    private val fichier: File,
    private val cle: () -> ByteArray,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
    private val horloge: () -> Long = System::currentTimeMillis,
) : Cerveau {
    private val tour = Mutex()
    private var coeur: Coeur? = null
    private var zone: ZoneId? = null

    private fun ouvert(): Coeur {
        val actuel = fuseau()
        // Les sens gardent leur fuseau : on rouvre s'il a changé.
        coeur?.let { if (zone == actuel) return it else fermerMaintenant() }
        val k = cle()
        val stock = StockFichier(fichier, k)
        return try {
            Coeur(
                Journal(stock, Coffre(k)),
                listOf(Rythme(actuel), Evitements(actuel), Aisance(actuel)),
                emptyList(),
            ).also {
                coeur = it
                zone = actuel
            }
        } catch (e: Throwable) {
            stock.fermer()
            throw e
        }
    }

    private fun fermerMaintenant() {
        coeur?.fermer()
        coeur = null
    }

    suspend fun fermer() = tour.withLock { fermerMaintenant() }

    /** Pour les connecteurs qui agissent : le moteur lui-même, un appel à la fois. */
    suspend fun <T> avecCoeur(travail: (Coeur) -> T): T = avec(travail)

    /** Rien n'écrit dans le journal pendant [travail] : la copie est cohérente. */
    suspend fun <T> figer(travail: () -> T): T = avec { travail() }

    /** Comme [figer], sans ouvrir le journal. */
    suspend fun <T> sousVerrou(travail: () -> T): T = withContext(Dispatchers.IO) { tour.withLock { travail() } }

    /** Ferme le moteur pour remplacer ses fichiers ; il rouvrira au prochain appel. */
    suspend fun <T> horsService(travail: () -> T): T = sousVerrou {
        fermerMaintenant()
        travail()
    }

    /** Choses ouvertes, et total. */
    suspend fun compter(): Pair<Int, Int> = avec { c ->
        val toutes = choses(c.evenements()).values
        toutes.count { it.etat == EtatChose.OUVERTE } to toutes.size
    }

    private suspend fun <T> avec(travail: (Coeur) -> T): T = withContext(Dispatchers.IO) {
        tour.withLock { travail(ouvert()) }
    }

    private fun Coeur.evenements() = extraire(TOUT, Long.MAX_VALUE)

    private fun Coeur.chose(id: String) = choses(evenements())[id]

    override suspend fun noter(titre: String, prevue: Long?): String = avec { c ->
        val id = UUID.randomUUID().toString()
        c.recevoir(choseNotee(id, titre, natureDe(titre), horloge(), prevue = prevue))
        id
    }

    // Une notification peut survivre à un oubli : on n'écrit rien sur une chose inconnue.
    private suspend fun sur(id: String, acte: (Coeur, ChoseDuCoeur) -> Unit) = avec { c ->
        c.chose(id)?.let { acte(c, it) }
        Unit
    }

    override suspend fun faire(id: String) = sur(id) { c, chose ->
        if (chose.etat == EtatChose.OUVERTE) c.recevoir(choseFaite(id, horloge()))
    }

    override suspend fun rouvrir(id: String) = sur(id) { c, chose ->
        if (chose.etat != EtatChose.OUVERTE) c.recevoir(choseRouverte(id, horloge()))
    }

    override suspend fun planifier(id: String, vers: Long) = sur(id) { c, _ ->
        c.recevoir(chosePlanifiee(id, vers, horloge()))
    }

    override suspend fun reporter(id: String, vers: Long, raison: String?) = sur(id) { c, chose ->
        if (chose.etat == EtatChose.OUVERTE) {
            val maintenant = horloge()
            c.recevoir(
                choseReportee(id, chose.prevue ?: maintenant, vers, maintenant, raison?.takeIf { it in RAISONS }),
            )
        }
    }

    override suspend fun abandonner(id: String) = sur(id) { c, chose ->
        if (chose.etat == EtatChose.OUVERTE) c.recevoir(choseAbandonnee(id, horloge()))
    }

    override suspend fun oublier(id: String) = sur(id) { c, _ -> c.oublierChose(id, horloge()) }

    override suspend fun repondre(questionId: String, choix: String) = avec { c ->
        if (questions(c.evenements(), horloge()).any { it.id == questionId }) {
            c.repondre(questionId, choix, horloge())
        }
        Unit
    }

    override suspend fun juger(cleConstat: String, jugement: Jugement): String? = avec { c ->
        val maintenant = horloge()
        val i = c.etat(maintenant).inferences[cleConstat] ?: return@avec null
        when (jugement) {
            Jugement.JUSTE -> c.confirmer(cleConstat, maintenant).let { null }
            Jugement.FAUX -> c.refuser(cleConstat, i.preuves, maintenant).let { null }
            Jugement.NE_REGARDE_PAS -> {
                c.couperSens(i.origine, maintenant)
                "Je ne regarde plus ${SENS[i.origine] ?: i.origine}."
            }
        }
    }

    override suspend fun noterMontre(cleConstat: String) = avec { c ->
        val maintenant = horloge()
        if (cleConstat in c.etat(maintenant).inferences) c.noterMontre(cleConstat, maintenant)
    }

    override suspend fun sensCoupes(): List<SensCoupe> = avec { c ->
        c.etat(horloge()).sensCoupes.map { id ->
            SensCoupe(id, SENS[id]?.replaceFirstChar { it.titlecase() } ?: id)
        }
    }

    override suspend fun reprendreSens(id: String) = avec { c ->
        if (id in SENS) c.reprendreSens(id, horloge())
        Unit
    }

    override suspend fun flux(maintenant: Long): Flux = avec { c ->
        val z = fuseau()
        val f = c.flux(maintenant, z)
        val evts = c.evenements()
        val toutes = choses(evts).values.filter { it.notee <= maintenant }
        val aujourdhui = jour(maintenant, z)
        val finDuJour = aujourdhui.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
        val ouvertes = toutes.filter { it.etat == EtatChose.OUVERTE }
            .sortedWith(compareBy<ChoseDuCoeur> { it.prevue == null }.thenBy { it.prevue }.thenBy { it.notee })
        val enAvant = f.avance.map { it.id }.toSet()
        val faites = toutes.filter { it.etat == EtatChose.FAITE && jour(it.finie!!, z) == aujourdhui }

        val (retard, aVenir) = f.avance.filter { it.prevue != null }.partition { it.prevue!! < maintenant }
        val questions = questions(evts, maintenant)
        Flux(
            questions = f.aTrancher.map { Question(it.id, it.texte, it.choix) } +
                questions.filter { q -> f.aTrancher.none { it.id == q.id } },
            avance = Avance(
                aujourdhui = faites.map(::enPrise).sortedBy { it.prevue } + aVenir.map(::enPrise),
                enRetard = retard.map(::enPrise),
                sansDate = f.avance.filter { it.prevue == null }.map(::enPrise),
            ),
            remarque = f.remarque?.let { Constat(it.cle, it.enonce) },
            reste = ouvertes.filter { it.id !in enAvant && (it.prevue == null || it.prevue!! < finDuJour) }
                .map(::enPrise),
            plusTard = ouvertes.filter { it.prevue != null && it.prevue!! >= finDuJour }.map(::enPrise),
        )
    }

    /** Toutes les questions ouvertes : le moteur n'en rend que trois. */
    private fun questions(evts: List<Evenement>, at: Long): List<Question> {
        val closes = evts.filter { it.type == "soi.repondre" || it.type == "soi.ignorerQuestion" }
            .mapNotNull { it.contenu?.get("question") }.toSet()
        return evts.filter {
            it.type == TYPE_QUESTION && it.id !in closes && it.sensibilite != Sensibilite.SANTE &&
                it.survenu <= at && at - it.survenu < EXPIRATION_QUESTION
        }.map { e ->
            val contenu = e.contenu!!
            val choix = generateSequence(0) { it + 1 }.map { contenu["choix.$it"] }.takeWhile { it != null }
            Question(e.id, contenu.getValue("texte"), choix.filterNotNull().toList())
        }
    }

    override suspend fun rappelsAVenir(maintenant: Long): List<Rappel> = avec { c ->
        choses(c.evenements()).values
            .filter { it.etat == EtatChose.OUVERTE && it.prevue != null && it.prevue!! >= maintenant }
            .map { Rappel(it.id, it.titre, it.prevue!!) }
    }

    override suspend fun faites(depuis: Long): List<Chose> = avec { c ->
        choses(c.evenements()).values
            .filter { it.etat == EtatChose.FAITE && it.finie!! >= depuis }
            .sortedBy { it.finie }
            .map(::enPrise)
    }

    override suspend fun pourquoi(cle: String): Pourquoi? = avec { c ->
        val z = fuseau()
        val evts = c.evenements()
        val toutes = choses(evts)
        toutes[cle]?.let { return@avec histoire(it, evts, z) }
        pourquoiAction(c, cle, horloge())?.let { (fait, cause) ->
            return@avec Pourquoi(fait, listOf(Preuve(cause)), 1)
        }
        val i = c.etat(horloge()).inferences[cle] ?: return@avec null
        constat(i, toutes.values, evts, z)
    }

    private fun constat(i: Inference, toutes: Collection<ChoseDuCoeur>, evts: List<Evenement>, z: ZoneId): Pourquoi {
        val maintenant = horloge()
        val parChose = toutes.filter { chose -> chose.evenements.any { it in i.preuves } }
            .sortedByDescending { it.premierePrevue ?: it.notee }
            .map { chose ->
                val prevue = chose.premierePrevue
                val retard = chose.etat == EtatChose.OUVERTE && prevue != null &&
                    jour(prevue, z).isBefore(jour(maintenant, z))
                val tenue = when {
                    chose.reports > 0 || retard -> false
                    chose.etat == EtatChose.FAITE && prevue != null -> !jour(chose.finie!!, z).isAfter(jour(prevue, z))
                    else -> null
                }
                Preuve(chose.titre, prevue ?: chose.notee, tenue, groupeDe(i.cle, chose, z))
            }
        val nuits = evts.filter { it.id in i.preuves && it.type == SOMMEIL_NUIT }
            .map { Preuve("Une nuit", it.survenu) }
        val preuves = parChose + nuits
        return Pourquoi(i.enonce, preuves, preuves.size)
    }

    // Les mêmes découpages que les sens, pour le dessin seulement.
    private fun groupeDe(cle: String, chose: ChoseDuCoeur, z: ZoneId): String? {
        val parties = cle.split(':')
        return when {
            cle.startsWith("rythme:") && parties.size == 3 -> {
                val d = Instant.ofEpochMilli(chose.premierePrevue ?: return null).atZone(z)
                val moment = when (d.hour) {
                    in 5..11 -> "matin"
                    in 12..17 -> "apres-midi"
                    else -> "soir"
                }
                val weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
                val ici = "$moment-${if (weekend) "weekend" else "semaine"}"
                if (ici != parties[1]) return "Le reste"
                val nom = mapOf("matin" to "Matin", "apres-midi" to "Après-midi", "soir" to "Soir").getValue(moment)
                nom + if (weekend) " le week-end" else " en semaine"
            }
            parties.getOrNull(1) == "nature" ->
                if (chose.nature == parties[2]) "« ${chose.nature} »" else "Le reste"
            else -> null
        }
    }

    private fun histoire(chose: ChoseDuCoeur, evts: List<Evenement>, z: ZoneId): Pourquoi {
        val format = DateTimeFormatter.ofPattern("d MMMM 'à' H 'h' mm", Locale.FRANCE)
        fun date(ms: Long) = format.format(Instant.ofEpochMilli(ms).atZone(z)).removeSuffix(" 00")
        val lignes = evts.filter { it.id in chose.evenements || (it.type == FAITE && it.contenu?.get("chose") == chose.id) }
            .sortedWith(compareBy({ it.survenu }, { it.rang }))
            .mapNotNull { e ->
                val contenu = e.contenu!!
                val texte = when (e.type) {
                    CHOSE_NOTEE -> "Notée" +
                        (contenu["prevue"]?.toLongOrNull()?.let { ", prévue le ${date(it)}" } ?: ", sans date")
                    CHOSE_PLANIFIEE -> "Date fixée au ${date(contenu.getValue("prevue").toLong())}"
                    CHOSE_REPORTEE -> "Reportée au ${date(contenu.getValue("a").toLong())}" +
                        (RAISONS_DE_REPORT.toMap()[contenu["raison"]]?.let { " (${it.lowercase()})" } ?: "")
                    CHOSE_FAITE -> "Faite"
                    CHOSE_ROUVERTE -> "Rouverte"
                    CHOSE_ABANDONNEE -> "Abandonnée"
                    FAITE -> contenu.getValue("detail") +
                        if (contenu["action"] == Action.ProjeterAgenda.type) " (réglage « Mon agenda »)" else ""
                    else -> return@mapNotNull null
                }
                Preuve(texte, e.survenu)
            }
        val reports = when (chose.reports) {
            0 -> ""
            1 -> " Tu l'as reportée une fois."
            else -> " Tu l'as reportée ${chose.reports} fois."
        }
        return Pourquoi("« ${chose.titre} » est là parce que tu l'as notée.$reports", lignes, lignes.size)
    }

    private fun jour(ms: Long, z: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(z).toLocalDate()

    private fun enPrise(c: ChoseDuCoeur) = Chose(c.id, c.titre, c.prevue, c.etat == EtatChose.FAITE)
}
