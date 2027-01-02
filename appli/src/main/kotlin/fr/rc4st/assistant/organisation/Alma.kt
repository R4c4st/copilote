package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cerveau.Brouillon
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.EtatChose
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.Source
import fr.rc4st.assistant.cerveau.choses
import fr.rc4st.assistant.modeles.Appel
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.modeles.Outil
import fr.rc4st.assistant.modeles.Retour
import fr.rc4st.assistant.prise.Avance
import fr.rc4st.assistant.prise.Cerveau
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Preuve
import fr.rc4st.assistant.prise.Rappel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.runBlocking

/*
 * Le contrat entre Alma et le connecteur : elle lit des faits, elle écrit par des gestes contrôlés, il signale.
 * Son intelligence ne connaît que des « choses » et un moyen de consulter ; elle ne nomme aucun connecteur.
 */

class SansOrganiseur : Exception("Pas d'organiseur")

private const val COPIE = "organisation.copie"

/** « Demande à Camille de… » : une tâche confiée. Un nom propre seulement, pas « à la mairie ». */
private val CONFIEE = Regex(
    "^(?i:(?:il faut )?(?:demander|demandez|demande|dire|dis) à )(\\p{Lu}[\\p{L}-]+(?: \\p{Lu}[\\p{L}-]+)?) (?:de |d'|d’)(.+)$",
)
private val TOUT = Sensibilite.entries.toSet()

// ---- La reprise et la copie dans le journal ----

/** Les choses déjà notées : ouvertes, ou faites aujourd'hui. Les originaux restent dans le journal. */
fun anciennes(c: Coeur, at: Long, zone: ZoneId, recues: Set<String>): List<Ancienne> {
    fun jour(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    return choses(c.extraire(TOUT, Long.MAX_VALUE)).values
        .filter { it.etat == EtatChose.OUVERTE || it.etat == EtatChose.FAITE && jour(it.finie!!) == jour(at) }
        .map {
            Ancienne(
                it.id, it.titre, it.prevue, it.notee, it.finie.takeIf { _ -> it.etat == EtatChose.FAITE },
                it.reports, it.id in recues,
            )
        }
}

private fun copies(c: Coeur) = c.extraire(TOUT, Long.MAX_VALUE).filter { it.type == COPIE }.sortedBy { it.rang }

fun copieDuJournal(c: Coeur): String? = copies(c).lastOrNull()?.contenu?.get("dossier")

/** Range [dossier] dans le journal, que la sauvegarde emporte, et efface la copie d'avant. */
fun copierDansLeJournal(c: Coeur, dossier: String, at: Long) {
    val avant = copies(c)
    if (avant.lastOrNull()?.contenu?.get("dossier") == dossier) return
    c.recevoir(Brouillon(at, at, Source("organisation"), COPIE, mapOf("dossier" to dossier), sensibilite = Sensibilite.PRIVE))
    avant.forEach { c.oublier(it.id, at) }
}

// ---- Le cerveau, tâches confiées au connecteur ----

/**
 * Ce qui est « à faire » passe par le connecteur ; les questions, les constats et le carnet restent au cerveau.
 */
class CerveauOrganise(
    private val reel: CerveauReel,
    private val organisation: ConnecteurOrganisation,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) : Cerveau by reel {
    private fun jour(ms: Long) = Instant.ofEpochMilli(ms).atZone(fuseau()).toLocalDate()
    private fun heure(ms: Long) = Instant.ofEpochMilli(ms).atZone(fuseau()).toLocalTime().withSecond(0).withNano(0)
    private fun instant(j: LocalDate, h: LocalTime) = j.atTime(h).atZone(fuseau()).toInstant().toEpochMilli()

    /** Sans heure : à venir, on la montre le matin ; aujourd'hui ou passée, sans heure inventée. */
    private fun prevue(t: Tache, at: Long): Long? {
        val j = t.jour ?: return null
        t.heure?.let { return instant(j, it) }
        return if (j > jour(at)) instant(j, LocalTime.of(9, 0)) else null
    }

    private fun chose(t: Tache, at: Long) = Chose(t.id, t.titre, prevue(t, at), t.faite)

    override suspend fun noter(titre: String, prevue: Long?): String {
        if (!organisation.branchee()) throw SansOrganiseur()
        val confiee = CONFIEE.find(titre)
        val quoi = confiee?.groupValues?.get(2)?.replaceFirstChar { it.titlecase(Locale.FRANCE) } ?: titre
        val t = Tache(
            UUID.randomUUID().toString(), quoi,
            if (Regex("^(r?appeler|t[ée]l[ée]phoner)\\b", RegexOption.IGNORE_CASE).containsMatchIn(quoi)) Categorie.APPEL else Categorie.TACHE,
            espace = if (confiee != null) Espace.PRO else Espace.PERSO,
            jour = prevue?.let(::jour), heure = prevue?.let(::heure), pour = confiee?.groupValues?.get(1),
        )
        return organisation.ecrire(Geste.Ajouter(t, fusion = false)).ref!!
    }

    private suspend fun modifier(id: String, changer: (Tache) -> Tache) {
        organisation.avec { o -> o.etat.taches[id]?.let { o.ecrire(Geste.Modifier(changer(it)), horloge()) } }
    }

    override suspend fun faire(id: String) {
        organisation.ecrire(Geste.Fait(id))
    }

    override suspend fun rouvrir(id: String) {
        organisation.ecrire(Geste.Rouvrir(id))
    }

    override suspend fun planifier(id: String, vers: Long) =
        modifier(id) { it.copy(jour = jour(vers), heure = heure(vers), glisseDe = null, libre = false) }

    override suspend fun reporter(id: String, vers: Long, raison: String?) =
        modifier(id) { it.copy(jour = jour(vers), heure = heure(vers), glisseDe = null, libre = false, reports = it.reports + 1) }

    override suspend fun abandonner(id: String) =
        modifier(id) { if (it.faite) it else it.copy(faiteLe = horloge(), abandonnee = true) }

    /** Effacement réel : la tâche, et l'original gardé dans le journal. */
    override suspend fun oublier(id: String) {
        organisation.ecrire(Geste.Supprimer(id))
        reel.oublier(id)
    }

    private suspend fun taches(): List<Tache> =
        organisation.avec { it.etat.taches.values.toList() }.takeIf { organisation.branchee() }.orEmpty()

    override suspend fun flux(maintenant: Long): Flux {
        val f = reel.flux(maintenant)
        val toutes = taches()
        val auj = jour(maintenant)
        val finDuJour = auj.plusDays(1).atStartOfDay(fuseau()).toInstant().toEpochMilli()
        val faites = toutes.filter { it.faite && !it.abandonnee && jour(it.faiteLe!!) == auj }.map { chose(it, maintenant) }
        val ouvertes = toutes.filter { !it.faite && !it.confiee }.map { chose(it, maintenant) }
            .sortedWith(compareBy<Chose> { it.prevue == null }.thenBy { it.prevue })
        val dates = ouvertes.filter { it.prevue != null }
        return Flux(
            questions = f.aTrancher + f.autresATrancher,
            avance = Avance(
                aujourdhui = faites.sortedBy { it.prevue } + dates.filter { it.prevue!! >= maintenant && it.prevue!! < finDuJour },
                enRetard = dates.filter { it.prevue!! < maintenant },
                sansDate = ouvertes.filter { it.prevue == null },
            ),
            remarque = f.remarque,
            plusTard = dates.filter { it.prevue!! >= finDuJour },
        )
    }

    override suspend fun faites(depuis: Long): List<Chose> = taches()
        .filter { it.faite && !it.abandonnee && it.faiteLe!! >= depuis }.sortedBy { it.faiteLe }.map { chose(it, horloge()) }

    override suspend fun rappelsAVenir(maintenant: Long): List<Rappel> = taches()
        .filter { !it.faite && !it.confiee && it.jour != null && it.heure != null }
        .map { Rappel(it.id, it.titre, instant(it.jour!!, it.heure!!)) }
        .filter { it.prevue >= maintenant }

    override suspend fun pourquoi(cle: String): Pourquoi? {
        val t = taches().firstOrNull { it.id == cle } ?: return reel.pourquoi(cle)
        val format = DateTimeFormatter.ofPattern("d MMMM 'à' H 'h' mm", Locale.FRANCE)
        val notee = "Notée le " + format.format(Instant.ofEpochMilli(t.cree).atZone(fuseau())).removeSuffix(" 00")
        val reports = when (t.reports) {
            0 -> ""
            1 -> " Tu l'as reportée une fois."
            else -> " Tu l'as reportée ${t.reports} fois."
        }
        val origine = if (t.recue || t.conversation != null) "d'après un message ou un appel" else "parce que tu l'as notée"
        return Pourquoi("« ${t.titre} » est là $origine.$reports", listOf(Preuve(notee, t.cree)), 1)
    }
}

// ---- Ce qu'Alma peut consulter ----

const val OUTIL_ORGANISATION = "ce_qui_attend"

val OUTIL = Outil(
    OUTIL_ORGANISATION,
    "Ce qui attend en dehors de la liste des choses : les colis à retirer (lieu et date limite), les propositions " +
        "à vérifier, les tâches confiées à d'autres et les nouveautés arrivées sur le téléphone.",
    """{"type":"object","properties":{"sujet":{"type":"string","enum":["colis","a_verifier","confiees","nouveautes"]}},"required":["sujet"],"additionalProperties":false}""",
)

/** Des faits, jamais un code de colis : il ne se lit qu'à l'écran. Bloquant : hors du fil d'écran. */
fun consulter(organisation: ConnecteurOrganisation, appel: Appel): Retour = runBlocking {
    val sujet = appel.parametres["sujet"] as? String
    val d = organisation.dossier()
    val codes = d.etat.colis.map { it.code }.filter { it.isNotEmpty() }
    fun net(s: String) = nettoyerAvantEnvoi(s, codes)
    val faits: List<Any> = when (sujet) {
        "colis" -> organisation.lire(Question.ColisARetirer).colis.map {
            mapOf("colis" to net(it.nom), "lieu" to net(it.lieu), "avant_le" to (it.limite?.toString() ?: ""))
        }
        "a_verifier" -> organisation.lire(Question.APointer).aVerifier.map { net(it.titre) }
        "confiees" -> organisation.lire(Question.Confiees()).liste.filter { !it.recue }.map {
            mapOf("tache" to net(it.titre), "a" to net(it.pour.orEmpty()), "date" to (it.jour?.toString() ?: ""))
        }
        // Les autres signaux nomment des gens qui ne sont pas forcément cochés : ils restent ici.
        "nouveautes" -> organisation.signaux
            .filter { it.genre == Signal.Genre.COLIS || it.genre == Signal.Genre.RESERVATION }.map { net(it.texte) }
        else -> return@runBlocking Retour("Sujet inconnu.", erreur = true)
    }
    Retour(if (faits.isEmpty()) "Rien." else Json.ecrire(faits))
}
