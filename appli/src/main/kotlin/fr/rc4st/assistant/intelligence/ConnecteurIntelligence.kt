package fr.rc4st.assistant.intelligence

import android.content.Context
import android.util.Base64
import android.util.Log
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.cle.TrousseauAndroid
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.CONSIGNE
import fr.rc4st.assistant.modeles.Cle
import fr.rc4st.assistant.modeles.Comprehension
import fr.rc4st.assistant.modeles.Contexte
import fr.rc4st.assistant.modeles.Element
import fr.rc4st.assistant.modeles.ErreurFournisseur
import fr.rc4st.assistant.modeles.Fournisseur
import fr.rc4st.assistant.modeles.IntelligenceRoutee
import fr.rc4st.assistant.modeles.Masque
import fr.rc4st.assistant.modeles.Memoire
import fr.rc4st.assistant.modeles.Panne
import fr.rc4st.assistant.modeles.Registre
import fr.rc4st.assistant.modeles.RendezVousVu
import fr.rc4st.assistant.modeles.Requete
import fr.rc4st.assistant.modeles.Routeur
import fr.rc4st.assistant.modeles.claude.NOM
import fr.rc4st.assistant.modeles.claude.Transport
import fr.rc4st.assistant.modeles.claude.TransportHttps
import fr.rc4st.assistant.modeles.claude.configurationClaude
import fr.rc4st.assistant.modeles.claude.fournisseursClaude
import fr.rc4st.assistant.modeles.claude.lireCle
import fr.rc4st.assistant.modeles.contexte
import fr.rc4st.assistant.observation.masquer
import fr.rc4st.assistant.prise.Cerveau
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ce que l'écran « Cerveau » montre. La clé entière n'en sort jamais. */
data class ReglageCerveau(
    /** Les quatre derniers caractères ; nul sans clé. */
    val cle: String? = null,
    val refusee: Boolean = false,
    /** En millionièmes de dollar. */
    val depense: Long = 0,
    val plafond: Long = 10_000_000,
    val mediane: Long? = null,
    val pire: Long? = null,
    val mesures: Int = 0,
)

/** Une demande prête, et les choses que le modèle pourra désigner. */
class Preparee(val requete: Requete, val choses: Map<String, Element>)

private const val MESURES = 20

/**
 * Le branchement de l'intelligence : la clé chiffrée, le contexte permis, les dépenses.
 * Rien ici ne dépend du fournisseur, hormis les trois fonctions qui le fabriquent.
 */
class ConnecteurIntelligence(
    contexte: Context,
    private val cerveau: () -> Cerveau,
    private val rendezVous: suspend (Long) -> List<RendezVous>,
    /** Les choses nées d'un message reçu : elles ne partent jamais. */
    private val recues: () -> Set<String>,
    private val emballeur: Emballeur = TrousseauAndroid("cerveau"),
    private val transport: Transport = TransportHttps(),
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) {
    private val preferences = contexte.getSharedPreferences("cerveau", Context.MODE_PRIVATE)
    val memoire = Memoire()

    /** Le dernier corps envoyé, en clair, pour « Ce qui part ». Gardé en mémoire seulement. */
    @Volatile
    var dernierEnvoi: String? = null
        private set

    private val registre = object : Registre {
        override fun lire(cle: String) = preferences.getString(cle, null)

        override fun ecrire(cle: String, valeur: String) {
            preferences.edit().putString(cle, valeur).apply()
        }
    }

    private class Branche(val fournisseurs: List<Fournisseur>, val routeur: Routeur, val intelligence: IntelligenceRoutee)

    private var branche: Branche? = null

    private val temoin = Transport { adresse, entetes, corps, delai, annulation ->
        if (corps != null) dernierEnvoi = corps
        transport.envoyer(adresse, entetes, corps, delai, annulation)
    }

    private fun cle(): Cle? = try {
        preferences.getString("cle", null)?.let {
            lireCle(emballeur.deballer(Base64.decode(it, Base64.NO_WRAP)).toString(Charsets.UTF_8))
        }
    } catch (e: Exception) {
        Log.e("cerveau", e.javaClass.simpleName)
        null
    }

    @Synchronized
    private fun branche(): Branche? = branche ?: cle()?.let { cle ->
        val fournisseurs = fournisseursClaude(cle, temoin)
        val routeur = Routeur(
            fournisseurs, configurationClaude(fuseau()), Masque(emptyList()), chrono = horloge, registre = registre,
        )
        Branche(fournisseurs, routeur, IntelligenceRoutee(routeur, horloge))
    }.also { branche = it }

    private val aUneCle get() = preferences.contains("cle")
    private val refusee get() = preferences.getBoolean("refusee", false)

    private fun depense(): Long =
        fr.rc4st.assistant.modeles.Budget(configurationClaude(fuseau()), {}, registre).depense(horloge())

    /** Ce qui empêche de demander, une clé étant saisie ; nul si rien. */
    private fun empechement(): Panne? = when {
        refusee -> Panne.CLE_REFUSEE
        depense() >= ReglageCerveau().plafond -> Panne.PLAFOND
        else -> null
    }

    fun disponible() = aUneCle && empechement() == null && branche() != null

    /** Quand la clé est là mais inutilisable : à dire une fois. */
    fun avisIndisponible(): String? = if (aUneCle) empechement()?.let(::avis) else null

    /** La phrase à montrer pour cette panne, ou nul si elle a déjà été dite. */
    fun avis(panne: Panne): String? {
        val message = when (panne) {
            Panne.HORS_RESEAU -> "Pas de réseau : je fais avec mes règles."
            Panne.DELAI -> "J'ai mis trop longtemps à réfléchir : j'ai fait avec mes règles."
            Panne.PLAFOND -> "Le plafond du mois est atteint : je fais avec mes règles."
            Panne.CLE_REFUSEE -> "La clé est refusée : je fais avec mes règles."
            Panne.QUOTA -> "$NOM refuse pour l'instant, quota ou crédit : je fais avec mes règles."
            Panne.ANNULE -> return null
            else -> "Je n'ai pas réussi à réfléchir : j'ai fait avec mes règles."
        }
        val uneFois = panne in setOf(Panne.HORS_RESEAU, Panne.PLAFOND, Panne.CLE_REFUSEE, Panne.QUOTA)
        if (!uneFois) return message
        if (preferences.getString("avis", null) == panne.name) return null
        preferences.edit().putString("avis", panne.name).apply()
        return message
    }

    /** Toutes les choses ouvertes, telles que le téléphone les connaît. */
    suspend fun ouvertes(): List<Element> {
        val f = cerveau().flux(horloge())
        return (f.avance.aujourdhui + f.avance.enRetard + f.avance.sansDate + f.reste + f.plusTard)
            .filter { !it.faite }.distinctBy { it.id }.map { Element(it.id, it.titre, it.prevue) }
    }

    /**
     * LA SEULE PORTE DE SORTIE des données : la phrase, la date, les choses en cours, la semaine d'agenda
     * et les derniers échanges. Rien de ce qui vient d'un message reçu, rien de la maison.
     */
    suspend fun preparer(phrase: String, attente: String? = null): Preparee {
        val maintenant = horloge()
        val ecartees = recues()
        val (cachees, montrees) = ouvertes().partition { it.id in ecartees || it.titre.startsWith("Répondre à ") }
        val titresCaches = cachees.map { it.titre.lowercase() }.toSet()
        val rdv = rendezVous(maintenant)
            .filter { !it.titre.startsWith("Répondre à ") && it.titre.lowercase() !in titresCaches }
            .map { RendezVousVu(masquer(it.titre), it.debut, it.journee) }
        val c: Contexte = contexte(
            montrees.map { it.copy(titre = masquer(it.titre)) }, rdv, maintenant, fuseau(), attente,
        )
        // Les titres gardés ici sont les vrais : le masque ne vaut que pour l'envoi.
        val vrais = montrees.associateBy { it.id }
        return Preparee(
            Requete(CONSIGNE, c.texte, memoire.recents(maintenant), phrase),
            c.choses.mapValues { vrais.getValue(it.value.id) },
        )
    }

    fun retenir(phrase: String, reponse: String) {
        if (aUneCle) memoire.retenir(phrase, masquer(reponse), horloge())
    }

    /** Bloquant pour le réseau : hors du fil d'écran. */
    suspend fun comprendre(p: Preparee, annulation: Annulation): Comprehension = withContext(Dispatchers.IO) {
        val b = branche() ?: return@withContext Comprehension.Rate(Panne.INDISPONIBLE)
        val r = b.intelligence.comprendre(p.requete, annulation)
        if (r is Comprehension.Actes) preferences.edit().remove("avis").apply()
        if (r == Comprehension.Rate(Panne.CLE_REFUSEE)) preferences.edit().putBoolean("refusee", true).apply()
        r
    }

    suspend fun prechauffer() = withContext(Dispatchers.IO) {
        if (disponible()) branche()?.fournisseurs?.first()?.prechauffer()
    }

    // Réglages

    fun reglage(): ReglageCerveau {
        val delais = delais()
        val tries = delais.sorted()
        return ReglageCerveau(
            cle = cle()?.reveler()?.takeLast(4),
            refusee = refusee,
            depense = depense(),
            mediane = tries.getOrNull((tries.size - 1) / 2),
            pire = tries.lastOrNull(),
            mesures = tries.size,
        )
    }

    /** Faux si la saisie n'a pas la forme d'une clé. */
    @Synchronized
    fun enregistrer(saisie: String): Boolean {
        val cle = lireCle(saisie) ?: return false
        val emballee = Base64.encodeToString(emballeur.emballer(cle.reveler().toByteArray()), Base64.NO_WRAP)
        preferences.edit().putString("cle", emballee).remove("refusee").remove("avis").remove("coupe").apply()
        branche = null
        return true
    }

    /** Les dépenses restent comptées. */
    @Synchronized
    fun retirer() {
        preferences.edit().remove("cle").remove("refusee").remove("avis").remove("coupe").apply()
        branche = null
        dernierEnvoi = null
        memoire.vider()
    }

    /** Ce qu'on dit après « Essayer ». */
    suspend fun essayer(): String = withContext(Dispatchers.IO) {
        val b = branche() ?: return@withContext "La clé ne se lit plus : ressaisis-la."
        try {
            b.fournisseurs.first().essayer()
            preferences.edit().remove("refusee").remove("avis").apply()
            b.routeur.oublierPannes()
            "La clé marche."
        } catch (e: ErreurFournisseur.CleInvalide) {
            preferences.edit().putBoolean("refusee", true).apply()
            "La clé est refusée."
        } catch (e: ErreurFournisseur.Injoignable) {
            "Pas de réseau."
        } catch (e: ErreurFournisseur.Quota) {
            "$NOM refuse pour l'instant, quota ou crédit."
        } catch (e: ErreurFournisseur) {
            "Pas de réponse. Réessaie."
        }
    }

    // Temps des dernières demandes : fin de parole, puis acte prêt.

    private fun delais() =
        preferences.getString("delais", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    fun mesurer(ms: Long) {
        preferences.edit().putString("delais", (delais() + ms).takeLast(MESURES).joinToString(",")).apply()
    }
}
