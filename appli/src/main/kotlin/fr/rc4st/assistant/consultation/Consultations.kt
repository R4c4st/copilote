package fr.rc4st.assistant.consultation

import android.content.Context
import android.util.Log
import fr.rc4st.assistant.connecteurs.Appli
import fr.rc4st.assistant.connecteurs.Connecteurs
import fr.rc4st.assistant.connecteurs.Derniere
import fr.rc4st.assistant.connecteurs.Facon
import fr.rc4st.assistant.connecteurs.Fiche
import fr.rc4st.assistant.connecteurs.Web
import fr.rc4st.assistant.connecteurs.WebHttps
import fr.rc4st.assistant.connecteurs.lireFiche
import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.modeles.Retour
import fr.rc4st.assistant.observation.masquer

/** Une ligne des réglages. [widget] : l'appli ajoutée par la personne, qu'elle peut retirer. */
data class LigneConnecteur(
    val nom: String,
    val titre: String,
    val sort: String,
    val actif: Boolean,
    val derniere: Derniere? = null,
    val widget: Boolean = false,
    /** La recherche sur internet : elle a son bouton « Essayer ». */
    val recherche: Boolean = false,
)

private const val SORT_APPLI = "Ce que son widget affiche, envoyé à Claude quand Alma consultera cette appli."
private const val DOSSIER = "connecteurs"

/** Les fiches livrées, les applis ajoutées et les réglages de chacune. */
class Consultations(
    contexte: Context,
    val widgets: Widgets = Widgets(contexte),
    private val web: Web = WebHttps(),
    private val horloge: () -> Long = System::currentTimeMillis,
) {
    private val preferences = contexte.getSharedPreferences(DOSSIER, Context.MODE_PRIVATE)

    val fiches: List<Fiche> = contexte.assets.list(DOSSIER).orEmpty().sorted().mapNotNull { nom ->
        runCatching { lireFiche(contexte.assets.open("$DOSSIER/$nom").use { it.readBytes().toString(Charsets.UTF_8) }) }
            .onFailure { Log.e("connecteurs", "fiche refusée : $nom") }.getOrNull()
    }

    var ville: String
        get() = preferences.getString("ville", "").orEmpty()
        set(v) {
            preferences.edit().putString("ville", v.take(80)).apply()
        }

    private class Ajoutee(val widget: Int, val titre: String, val phrase: String) {
        val nom get() = "appli_$widget"
    }

    private fun ajoutees(): List<Ajoutee> = runCatching {
        (Json.lire(preferences.getString("applis", "[]")!!) as List<*>).map {
            val m = it as Map<*, *>
            Ajoutee((m["widget"] as Double).toInt(), m["titre"] as String, m["phrase"] as String)
        }
    }.getOrDefault(emptyList())

    private fun garder(applis: List<Ajoutee>) = preferences.edit().putString(
        "applis",
        Json.ecrire(applis.map { mapOf("widget" to it.widget, "titre" to it.titre, "phrase" to it.phrase) }),
    ).apply()

    fun ajouter(widget: Int, titre: String, phrase: String) =
        garder(ajoutees() + Ajoutee(widget, titre.take(60), phrase.trim().take(120)))

    fun retirer(nom: String) {
        val (parties, restent) = ajoutees().partition { it.nom == nom }
        parties.forEach { widgets.liberer(it.widget) }
        garder(restent)
        preferences.edit().remove("actif.$nom").remove("derniere.$nom").apply()
    }

    private fun actif(nom: String, parDefaut: Boolean) = preferences.getBoolean("actif.$nom", parDefaut)

    fun basculer(nom: String) {
        val avant = lignes().firstOrNull { it.nom == nom }?.actif ?: return
        preferences.edit().putBoolean("actif.$nom", !avant).apply()
    }

    private fun derniere(nom: String): Derniere? = preferences.getString("derniere.$nom", null)?.split('\n', limit = 3)?.let {
        runCatching { Derniere(it[0].toLong(), it[1] == "1", it[2]) }.getOrNull()
    }

    fun noter(nom: String, d: Derniere) {
        preferences.edit().putString("derniere.$nom", "${d.quand}\n${if (d.reussie) 1 else 0}\n${d.message}").apply()
    }

    fun lignes(): List<LigneConnecteur> =
        fiches.filter { it.facon != Facon.APPLICATION }.map {
            LigneConnecteur(
                it.nom, it.titre, it.sort, actif(it.nom, it.actif), derniere(it.nom), recherche = it.facon == Facon.RECHERCHE,
            )
        } + ajoutees().map {
            LigneConnecteur(it.nom, it.titre, SORT_APPLI, actif(it.nom, true), derniere(it.nom), widget = true)
        }

    /** [chercher] : la recherche sur internet, qui demande la clé. */
    fun registre(chercher: (String, Long, Annulation) -> Retour) = Connecteurs(
        fiches, ::actif, { masquer(it) != it }, web, chercher,
        { ajoutees().map { Appli(it.nom, it.titre, it.phrase) } },
        { nom, delai -> ajoutees().firstOrNull { it.nom == nom }?.let { masquer(widgets.lire(it.widget, delai)) }.orEmpty() },
        ::noter, horloge,
    )
}
