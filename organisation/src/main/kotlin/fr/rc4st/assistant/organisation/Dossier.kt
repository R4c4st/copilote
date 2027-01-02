package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.modeles.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalTime
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Ce que le connecteur garde sur le disque, chiffré avec la clé des données de l'appli : l'état du moteur,
 * les réglages, les correspondants et les messages cochés qui attendent leur lecture.
 */

/** Dix dollars par mois, en micro-dollars ; au plus l'équivalent de quinze euros. */
const val PLAFOND_DEFAUT = 10_000_000L
const val PLAFOND_MAX = 16_000_000L

/** Une personne ou un groupe vu dans les messages. Rien n'est coché sans lui. */
data class Correspondant(
    val nom: String, val numero: String = "", val groupe: Boolean = false, val cochee: Boolean = false,
    val espace: Espace = Espace.PERSO, val vu: Long = 0,
) {
    val cle get() = (if (groupe) "g:" else "p:") + plat(nom).trim()
}

data class Reglages(
    /** Débranché : plus d'organiseur, rien ne se perd. */
    val branche: Boolean = true,
    /** Toute tâche à heure fixe va à l'agenda, pas seulement les rendez-vous. */
    val toutAgenda: Boolean = true,
    /** L'écran d'explication a été accepté. */
    val accepte: Boolean = false,
    /** L'interrupteur de lecture par Claude : coupé tant qu'il ne l'allume pas. */
    val lecture: Boolean = false,
    val plafond: Long = PLAFOND_DEFAUT,
)

data class Dossier(
    val etat: Etat = Etat(),
    val reglages: Reglages = Reglages(),
    val correspondants: List<Correspondant> = emptyList(),
    val attente: List<Message> = emptyList(),
    /** Les choses déjà notées dans Alma sont passées ici, une fois. */
    val repris: Boolean = false,
    /** Les comptes de dépense et de coupe-circuit de la lecture. */
    val comptes: Map<String, String> = emptyMap(),
)

private fun objet(vararg p: Pair<String, Any?>) = p.filter { it.second != null && it.second != "" && it.second != false }.toMap()

private fun Map<*, *>.texte(c: String) = this[c] as? String ?: ""
private fun Map<*, *>.long(c: String) = (this[c] as? Double)?.toLong()
private fun Map<*, *>.vrai(c: String) = this[c] == true
private fun Map<*, *>.objets(c: String) = (this[c] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
private fun Map<*, *>.textes(c: String) = (this[c] as? List<*>).orEmpty().filterIsInstance<String>()
private fun Map<*, *>.dates(c: String) =
    (this[c] as? Map<*, *>).orEmpty().entries.associate { it.key as String to (it.value as Double).toLong() }

private inline fun <reified E : Enum<E>> Map<*, *>.un(c: String, repli: E): E =
    enumValues<E>().firstOrNull { it.name == this[c] } ?: repli

private fun Map<*, *>.date(c: String) = (this[c] as? String)?.let(LocalDate::parse)
private fun Map<*, *>.horaire(c: String) = (this[c] as? String)?.let(LocalTime::parse)

private fun tache(t: Tache) = objet(
    "id" to t.id, "titre" to t.titre, "categorie" to t.categorie.name, "espace" to t.espace.name, "cree" to t.cree,
    "urgence" to t.urgence, "jour" to t.jour?.toString(), "heure" to t.heure?.toString(), "fin" to t.fin?.toString(),
    "note" to t.note, "chantier" to t.chantier, "lieu" to t.lieu, "faiteLe" to t.faiteLe,
    "recurrence" to t.recurrence?.name, "quantieme" to t.quantieme, "suivante" to t.suivante, "pour" to t.pour,
    "faitPar" to t.faitPar, "fixe" to t.fixe, "libre" to t.libre, "reports" to t.reports,
    "glisseDe" to t.glisseDe?.toString(), "reservation" to t.reservation, "sequence" to t.sequence,
    "forceAgenda" to t.forceAgenda, "conversation" to t.conversation, "recue" to t.recue, "abandonnee" to t.abandonnee,
)

private fun tache(m: Map<*, *>) = Tache(
    id = m.texte("id"), titre = m.texte("titre"), categorie = m.un("categorie", Categorie.TACHE),
    espace = m.un("espace", Espace.PERSO), cree = m.long("cree") ?: 0, urgence = m.long("urgence")?.toInt() ?: 2,
    jour = m.date("jour"), heure = m.horaire("heure"), fin = m.horaire("fin"), note = m.texte("note"),
    chantier = m.texte("chantier"), lieu = m.texte("lieu"), faiteLe = m.long("faiteLe"),
    recurrence = enumValues<Recurrence>().firstOrNull { it.name == m["recurrence"] },
    quantieme = m.long("quantieme")?.toInt(), suivante = m["suivante"] as? String, pour = m["pour"] as? String,
    faitPar = m["faitPar"] as? String, fixe = m.vrai("fixe"), libre = m.vrai("libre"),
    reports = m.long("reports")?.toInt() ?: 0, glisseDe = m.horaire("glisseDe"), reservation = m["reservation"] as? String,
    sequence = m.long("sequence")?.toInt() ?: 0, forceAgenda = m.vrai("forceAgenda"),
    conversation = m["conversation"] as? String, recue = m.vrai("recue"), abandonnee = m.vrai("abandonnee"),
)

private fun colis(c: Colis) = objet(
    "id" to c.id, "statut" to c.statut.name, "boutique" to c.boutique, "transporteur" to c.transporteur,
    "code" to c.code, "reference" to c.reference, "lieu" to c.lieu, "limite" to c.limite?.toString(),
    "article" to c.article, "urgent" to c.urgent, "premier" to c.premier, "dernier" to c.dernier, "clos" to c.clos,
    "messages" to c.messages, "sources" to c.sources,
)

private fun colis(m: Map<*, *>) = Colis(
    m.texte("id"), m.un("statut", Statut.ROUTE), m.texte("boutique"), m.texte("transporteur"), m.texte("code"),
    m.texte("reference"), m.texte("lieu"), m.date("limite"), m.texte("article"), m.vrai("urgent"),
    m.long("premier") ?: 0, m.long("dernier") ?: 0, m.long("clos"), m.long("messages")?.toInt() ?: 1, m.textes("sources"),
)

private fun fiche(f: Fiche) = objet(
    "titre" to f.titre, "jour" to f.jour.toString(), "debut" to f.debut, "fin" to f.fin, "lieu" to f.lieu, "note" to f.note,
)

private fun fiche(m: Map<*, *>) =
    Fiche(m.texte("titre"), m.date("jour")!!, m.long("debut"), m.long("fin"), m.texte("lieu"), m.texte("note"))

private fun aFaire(a: AFaire) = objet(
    "titre" to a.titre, "jour" to a.jour?.toString(), "heure" to a.heure?.toString(), "lieu" to a.lieu, "sur" to a.sur,
)

private fun pile(p: AVerifier) = objet(
    "cle" to p.cle, "conversation" to p.conversation, "titre" to p.titre, "espace" to p.espace.name, "at" to p.at,
    "repondre" to p.repondre, "faire" to p.faire?.let(::aFaire),
)

private fun pile(m: Map<*, *>) = AVerifier(
    m.texte("cle"), m.texte("conversation"), m.texte("titre"), m.un("espace", Espace.PERSO), m.long("at") ?: 0,
    m.vrai("repondre"),
    (m["faire"] as? Map<*, *>)?.let {
        AFaire(it.texte("titre"), it.date("jour"), it.horaire("heure"), it.texte("lieu"), it["sur"] as? Double ?: 0.0)
    },
)

private fun etat(e: Etat) = objet(
    "taches" to e.taches.values.map(::tache), "colis" to e.colis.map(::colis),
    "traces" to e.traces.map { (id, t) -> objet("tache" to id, "evenement" to t.evenement, "fiche" to fiche(t.fiche)) },
    "effacements" to e.effacements.map { objet("evenement" to it.evenement, "pasAvant" to it.pasAvant) },
    "pile" to e.pile.map(::pile), "refus" to e.refus, "ignorees" to e.ignorees.toList(), "vus" to e.vus,
    "partis" to e.partis, "compteur" to e.compteur,
)

private fun etat(m: Map<*, *>) = Etat(
    taches = m.objets("taches").map(::tache).associateBy { it.id },
    colis = m.objets("colis").map(::colis),
    traces = m.objets("traces").associate {
        it.texte("tache") to Trace(it.texte("evenement"), fiche(it["fiche"] as Map<*, *>))
    },
    effacements = m.objets("effacements").map { Effacement(it.texte("evenement"), it.long("pasAvant") ?: 0) },
    pile = m.objets("pile").map(::pile), refus = m.dates("refus"), ignorees = m.textes("ignorees").toSet(),
    vus = m.dates("vus"), partis = m.dates("partis"), compteur = m.long("compteur") ?: 0,
)

fun ecrireDossier(d: Dossier): String = Json.ecrire(
    objet(
        "version" to 1, "etat" to etat(d.etat),
        "reglages" to mapOf(
            "branche" to d.reglages.branche, "toutAgenda" to d.reglages.toutAgenda, "accepte" to d.reglages.accepte,
            "lecture" to d.reglages.lecture, "plafond" to d.reglages.plafond,
        ),
        "correspondants" to d.correspondants.map {
            objet(
                "nom" to it.nom, "numero" to it.numero, "groupe" to it.groupe, "cochee" to it.cochee,
                "espace" to it.espace.name, "vu" to it.vu,
            )
        },
        "attente" to d.attente.map {
            objet(
                "canal" to it.canal.name, "qui" to it.qui, "texte" to it.texte, "at" to it.at, "numero" to it.numero,
                "appli" to it.appli, "envoye" to it.envoye, "groupe" to it.groupe,
            )
        },
        "repris" to d.repris, "comptes" to d.comptes,
    ),
)

fun lireDossier(texte: String): Dossier {
    val m = Json.lire(texte) as Map<*, *>
    val r = m["reglages"] as? Map<*, *> ?: emptyMap<String, Any>()
    return Dossier(
        etat = etat(m["etat"] as Map<*, *>),
        reglages = Reglages(
            r["branche"] != false, r["toutAgenda"] != false, r.vrai("accepte"), r.vrai("lecture"),
            (r.long("plafond") ?: PLAFOND_DEFAUT).coerceIn(0, PLAFOND_MAX),
        ),
        correspondants = m.objets("correspondants").map {
            Correspondant(
                it.texte("nom"), it.texte("numero"), it.vrai("groupe"), it.vrai("cochee"),
                it.un("espace", Espace.PERSO), it.long("vu") ?: 0,
            )
        },
        attente = m.objets("attente").map {
            Message(
                it.un("canal", Canal.SMS), it.texte("qui"), it.texte("texte"), it.long("at") ?: 0, it.texte("numero"),
                it.texte("appli"), it.vrai("envoye"), it.vrai("groupe"),
            )
        },
        repris = m.vrai("repris"),
        comptes = (m["comptes"] as? Map<*, *>).orEmpty().entries.associate { it.key as String to it.value as String },
    )
}

/** Le fichier existe mais ne se lit pas : il n'est jamais remplacé par du vide. */
class DossierIllisible(cause: Throwable) : Exception("Les tâches ne se lisent plus.", cause)

/** Un fichier chiffré en AES-GCM, remplacé d'un bloc. [cle] : la clé des données de l'appli. */
class Coffret(private val fichier: File, private val cle: () -> ByteArray) {
    private fun secret() = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(cle(), "HmacSHA256"))
        SecretKeySpec(doFinal("assistant:organisation:v1".toByteArray()), "AES")
    }

    /** Nul : rien d'enregistré. */
    fun lire(): Dossier? {
        if (!fichier.exists()) return null
        return try {
            val o = fichier.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, o, 0, 12))
            lireDossier(c.doFinal(o, 12, o.size - 12).toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw DossierIllisible(e)
        }
    }

    fun ecrire(d: Dossier) {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, secret(), GCMParameterSpec(128, iv))
        val temporaire = File(fichier.path + ".tmp")
        FileOutputStream(temporaire).use {
            it.write(iv + c.doFinal(ecrireDossier(d).toByteArray()))
            it.fd.sync()
        }
        Files.move(temporaire.toPath(), fichier.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    fun effacer() {
        fichier.delete()
    }
}
