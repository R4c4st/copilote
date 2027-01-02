package fr.rc4st.assistant.sauvegarde

import android.content.SharedPreferences
import fr.rc4st.assistant.branchement.CerveauReel
import fr.rc4st.assistant.cle.CleLocale
import fr.rc4st.assistant.cle.Emballeur
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val JOUR = 86_400_000L

/** En-tête seul : un journal à cette taille ne contient encore rien. */
private const val JOURNAL_VIDE = 21L

enum class Resultat { REUSSIE, NON_CONFIRMEE, ECHEC, DISPARUE, ACCES_REFUSE }

/** Le fichier choisi par la personne, quel que soit son fournisseur. */
interface Document {
    fun ecrire(octets: ByteArray)

    fun lire(): ByteArray
}

data class InfoSauvegarde(
    val configuree: Boolean = false,
    val derniere: Long? = null,
    val resultat: Resultat? = null,
    /** Une ligne à montrer sur l'accueil. */
    val alerte: Boolean = false,
    val aReconfigurer: Boolean = false,
    val invitation: Boolean = false,
    /** Rien n'a encore été noté. */
    val vierge: Boolean = false,
    val retourPossible: Boolean = false,
)

data class Apercu(
    val date: Long?,
    val ouvertes: Int,
    val total: Int,
    val donneesPresentes: Boolean,
    val abimees: Boolean,
    val retour: Boolean = false,
)

class Sauvegardes(
    private val dossier: File,
    private val memoire: SharedPreferences,
    private val cerveau: CerveauReel,
    private val emballeur: Emballeur,
    private val document: (String) -> Document,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val attendre: suspend (Long) -> Unit = { delay(it) },
    private val iterations: Int = ITERATIONS,
    private val remplacement: Remplacement = Remplacement(dossier),
) {
    /** Ce qui doit entrer dans le journal avant de le copier. */
    var avant: suspend () -> Unit = {}

    /** Sauvegarde et restauration ne se croisent jamais. */
    private val tour = Mutex()
    private val journal = File(dossier, "journal")
    private var apercu: Apercu? = null

    val destination: String? get() = memoire.getString("destination", null)

    val configuree get() = destination != null && memoire.contains("entete")

    fun info(): InfoSauvegarde {
        val configuree = configuree
        val derniere = memoire.getLong("derniere", 0).takeIf { it > 0 }
        val resultat = memoire.getString("resultat", null)?.let(Resultat::valueOf)
        val depuis = maxOf(derniere ?: 0, memoire.getLong("depuis", 0))
        val aReconfigurer = !configuree && memoire.getBoolean("aReconfigurer", false)
        val vierge = journal.length() <= JOURNAL_VIDE
        return InfoSauvegarde(
            configuree = configuree,
            derniere = derniere,
            resultat = resultat,
            alerte = configuree &&
                ((resultat != null && resultat != Resultat.REUSSIE) || horloge() - depuis > 3 * JOUR),
            aReconfigurer = aReconfigurer,
            invitation = !configuree && !aReconfigurer && !vierge && !memoire.getBoolean("invitationEcartee", false),
            vierge = vierge,
            retourPossible = remplacement.retourPossible,
        )
    }

    fun ecarterInvitation() {
        memoire.edit().putBoolean("invitationEcartee", true).commit()
    }

    private fun cle() = CleLocale(dossier, emballeur).obtenir(donneesPresentes = journal.length() > 0)

    /** Emballe la clé des données par la phrase. La phrase n'est pas gardée. */
    suspend fun choisirPhrase(phrase: String) {
        require(phraseAssezLongue(phrase))
        tour.withLock {
            val cle = cerveau.figer { cle() }
            val entete = withContext(Dispatchers.Default) { Paquet.emballer(phrase, cle, iterations) }
            val e = memoire.edit()
                .putString("entete", code(entete))
                .putString("empreinte", code(Paquet.empreinte(cle)))
            // Le fichier en place s'ouvre avec l'ancienne phrase : à réécrire.
            e.remove("hacheJournal").commit()
        }
    }

    /** La destination est choisie, et l'accès gardé. */
    suspend fun adopter(nouvelle: String) = tour.withLock {
        memoire.edit()
            .putString("destination", nouvelle)
            .putLong("depuis", horloge())
            .remove("derniere").remove("resultat").remove("ecrite").remove("hacheJournal").remove("hacheFichier")
            .remove("aReconfigurer")
            .commit()
        Unit
    }

    fun refuserAcces() {
        memoire.edit().putString("resultat", Resultat.ACCES_REFUSE.name).commit()
    }

    private fun oublierConfiguration() {
        val ecartee = memoire.getBoolean("invitationEcartee", false)
        memoire.edit().clear().putBoolean("invitationEcartee", ecartee).putBoolean("aReconfigurer", true).commit()
    }

    /** Nul si la sauvegarde n'est pas (ou plus) configurée. */
    suspend fun sauvegarder(forcer: Boolean): Resultat? = tour.withLock {
        withContext(Dispatchers.IO) { ecrireSiBesoin(forcer) }
    }

    private suspend fun ecrireSiBesoin(forcer: Boolean): Resultat? {
        val destination = destination ?: return null
        val entete = memoire.getString("entete", null)?.let(::decode) ?: return null
        return try {
            avant()
            val (cle, octets) = cerveau.figer { cle() to journal.readBytes() }
            if (code(Paquet.empreinte(cle)) != memoire.getString("empreinte", null)) {
                oublierConfiguration()
                return null
            }
            val hache = hacher(octets)
            val doc = document(destination)
            val recente = horloge() - memoire.getLong("ecrite", 0) < 7 * JOUR
            if (!forcer && recente && hache == memoire.getString("hacheJournal", null) &&
                runCatching { hacher(doc.lire()) }.getOrNull() == memoire.getString("hacheFichier", null)
            ) {
                return reussie(memoire.edit())
            }
            // Une copie que le moteur ne sait pas ouvrir n'écrase pas une bonne sauvegarde.
            verifierCopie(cle, octets)
            val fichier = Paquet.composer(entete, cle, horloge(), octets)
            doc.ecrire(fichier)
            if (!relu(doc, fichier)) {
                noter(Resultat.NON_CONFIRMEE)
            } else {
                reussie(
                    memoire.edit().putLong("ecrite", horloge())
                        .putString("hacheJournal", hache)
                        .putString("hacheFichier", hacher(fichier)),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            noter(Resultat.DISPARUE)
        } catch (e: SecurityException) {
            noter(Resultat.DISPARUE)
        } catch (e: Exception) {
            noter(Resultat.ECHEC)
        }
    }

    /** Certains fournisseurs relisent un instant l'ancienne version. */
    private suspend fun relu(doc: Document, attendu: ByteArray): Boolean {
        for (pause in longArrayOf(0, 2_000, 8_000)) {
            if (pause > 0) attendre(pause)
            val lu = try {
                doc.lire()
            } catch (e: FileNotFoundException) {
                throw e
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            if (lu.contentEquals(attendu)) return true
        }
        return false
    }

    private fun noter(resultat: Resultat): Resultat {
        memoire.edit().putString("resultat", resultat.name).commit()
        return resultat
    }

    private fun reussie(e: SharedPreferences.Editor): Resultat {
        e.putLong("derniere", horloge()).putString("resultat", Resultat.REUSSIE.name).commit()
        val garde = remplacement.dateAvant
        if (garde != null && horloge() - garde >= JOUR) remplacement.oublierAvant()
        return Resultat.REUSSIE
    }

    private suspend fun verifierCopie(cle: ByteArray, octets: ByteArray) {
        val controle = File(dossier, "controle")
        try {
            controle.deleteRecursively()
            check(controle.mkdirs())
            val copie = File(controle, "journal").apply { writeBytes(octets) }
            compter(copie, cle)
        } finally {
            controle.deleteRecursively()
        }
    }

    /** Ouvre un journal à part avec le vrai moteur. */
    private suspend fun compter(fichier: File, cle: ByteArray): Pair<Int, Int> {
        val essai = CerveauReel(fichier, { cle })
        return try {
            essai.compter()
        } finally {
            essai.fermer()
        }
    }

    /** Déchiffre et vérifie tout à part. Aucun fichier en place n'est touché. */
    suspend fun ouvrirSauvegarde(octets: ByteArray, phrase: String): Apercu = tour.withLock {
        apercu = null
        withContext(Dispatchers.IO) {
            val contenu = Paquet.ouvrir(octets, phrase, minOf(iterations, ITERATIONS))
            val p = remplacement.preparer()
            File(p, "journal").writeBytes(contenu.journal)
            File(p, "cle.bin").writeBytes(emballeur.emballer(contenu.cle))
            examiner(p, contenu.date)
        }
    }

    /** Ce qu'on avait avant la dernière restauration. */
    suspend fun ouvrirAvant(): Apercu = tour.withLock {
        apercu = null
        withContext(Dispatchers.IO) { examiner(remplacement.preparerAvant(), remplacement.dateAvant, retour = true) }
    }

    private suspend fun examiner(preparation: File, date: Long?, retour: Boolean = false): Apercu {
        val (ouvertes, total) = try {
            val cle = CleLocale(preparation, emballeur).obtenir(donneesPresentes = true)
            compter(File(preparation, "journal"), cle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SauvegardeRefusee.Abimee()
        }
        val actuel = runCatching { cerveau.compter() }.getOrNull()
        return Apercu(
            date, ouvertes, total,
            donneesPresentes = actuel != null && actuel.second > 0,
            abimees = actuel == null,
            retour = retour,
        ).also { apercu = it }
    }

    /** Met en place ce qui vient d'être vérifié. Appeler ensuite [apresRestauration]. */
    suspend fun restaurer() = tour.withLock {
        val a = checkNotNull(apercu) { "Rien de préparé" }
        val garde = when {
            a.retour -> Garde.CONSOMMER
            a.abimees -> Garde.ABIMES
            a.donneesPresentes -> Garde.AVANT
            else -> Garde.RIEN
        }
        cerveau.horsService { remplacement.valider(garde, horloge()) }
        apercu = null
    }

    /**
     * Les suites d'un remplacement, même interrompu : la clé a pu changer, la sauvegarde est à
     * reconfigurer et les alarmes à refaire. Sans effet s'il n'y en a pas eu.
     */
    suspend fun apresRestauration(rappels: suspend () -> Unit): Boolean = tour.withLock {
        cerveau.sousVerrou { remplacement.reprendre() }
        if (!remplacement.aTerminer) return@withLock false
        oublierConfiguration()
        rappels()
        remplacement.termine()
        true
    }

    private fun hacher(octets: ByteArray) = code(MessageDigest.getInstance("SHA-256").digest(octets))

    private fun code(octets: ByteArray) = Base64.getEncoder().encodeToString(octets)

    private fun decode(texte: String) = Base64.getDecoder().decode(texte)
}
