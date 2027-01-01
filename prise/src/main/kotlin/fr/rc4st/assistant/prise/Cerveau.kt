package fr.rc4st.assistant.prise

/**
 * La prise où se branche le cerveau, seule source de vérité.
 * Les instants sont en millisecondes depuis l'époque Unix.
 * Toutes les fonctions peuvent être appelées depuis le fil d'écran :
 * à l'implémentation de travailler ailleurs.
 */
interface Cerveau {
    /** Retourne l'identifiant de la chose créée. */
    suspend fun noter(titre: String, prevue: Long?): String

    suspend fun faire(id: String)

    /** Annule « fait » ou « abandonné ». */
    suspend fun rouvrir(id: String)

    /** Corrige la date d'une chose, sans compter un report. */
    suspend fun planifier(id: String, vers: Long)

    suspend fun reporter(id: String, vers: Long, raison: String?)

    suspend fun abandonner(id: String)

    /** Effacement réel, sans trace. */
    suspend fun oublier(id: String)

    suspend fun repondre(questionId: String, choix: String)

    /** Rend la phrase à afficher quand le jugement a une conséquence plus large, sinon nul. */
    suspend fun juger(cleConstat: String, jugement: Jugement): String?

    /** À appeler quand le constat a réellement été affiché. */
    suspend fun noterMontre(cleConstat: String)

    /** Ce que le cerveau a cessé de regarder à la demande de l'utilisateur. */
    suspend fun sensCoupes(): List<SensCoupe>

    suspend fun reprendreSens(id: String)

    suspend fun flux(maintenant: Long): Flux

    /** Choses faites depuis `depuis`, la plus ancienne d'abord. */
    suspend fun faites(depuis: Long): List<Chose>

    /** La clé est celle d'un constat ou l'identifiant d'une chose. */
    suspend fun pourquoi(cle: String): Pourquoi?

    /** Choses ni faites ni abandonnées dont l'heure prévue est au moins `maintenant`. */
    suspend fun rappelsAVenir(maintenant: Long): List<Rappel>
}
