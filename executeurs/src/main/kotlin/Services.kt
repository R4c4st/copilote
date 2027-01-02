package fr.rc4st.assistant.executeurs

/** INTROUVABLE : la cible n'existe pas ou plus. REFUS : permission ou droit retiré. PANNE : le service n'a pas répondu. */
enum class Genre { INTROUVABLE, REFUS, PANNE }

/** Sans message libre : un adaptateur ne peut rien y glisser de privé. */
class Panne(val genre: Genre) : RuntimeException(genre.name)

data class AgendaDuTelephone(
    val id: String, val nom: String, val compte: String, val modifiable: Boolean,
    /** Le type du compte : l'appli qui le tient. */
    val type: String = "",
)

/** [chose] : notre marque sur l'entrée, si elle y est encore. [synchro] : son identité côté serveur, si connue. */
data class Entree(
    val id: String,
    val agenda: String,
    val titre: String,
    val debut: Long,
    val fin: Long,
    val chose: String? = null,
    val synchro: String? = null,
    val journee: Boolean = false,
    val recurrente: Boolean = false,
)

/** L'agenda du téléphone. Une entrée effacée n'est plus jamais rendue. Lève [Panne] plutôt que de rendre du vide. */
interface ServiceAgenda {
    fun agendas(): List<AgendaDuTelephone>
    /** Toutes les entrées qui portent notre marque. */
    fun marquees(): List<Entree>
    fun lire(id: String): Entree?
    fun parSynchro(synchro: String): Entree?
    fun debutantA(debut: Long): List<Entree>
    /** Ce qui commence entre [de] et [a], répétitions comprises, journées entières et annulés exclus. */
    fun entre(de: Long, a: Long): List<Entree>
    /** Sans aucun rappel. */
    fun creer(agenda: String, titre: String, debut: Long, fin: Long, chose: String): String
    fun deplacer(id: String, debut: Long, fin: Long)
    fun effacer(id: String)
    /** Titre et lieu d'une entrée à nous. */
    fun decrire(id: String, titre: String, lieu: String) {}
    /** Une journée entière, [jour] à minuit en temps universel. */
    fun creerJournee(agenda: String, titre: String, jour: Long, chose: String): String =
        creer(agenda, titre, jour, jour + 86_400_000L, chose)
}

/** L'Horloge du téléphone : elle reçoit des demandes et ne confirme rien. */
interface ServiceHorloge {
    fun reveil(heure: Int, minute: Int, libelle: String)
    fun minuteur(secondes: Int, libelle: String)
}
