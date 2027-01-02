package fr.rc4st.assistant.observation

// Ce que le code Android remplit.

/**
 * [paquet] : l'appli. [canal] : « sms » pour l'appli de SMS, sinon le nom de l'appli.
 * [qui] : l'auteur ; pour une réponse de l'utilisateur, la personne à qui elle s'adresse.
 * [horodate] : [at] est l'heure du message lui-même, et pas celle de l'affichage.
 */
data class NotificationBrute(
    val paquet: String, val canal: String, val qui: String, val texte: String, val at: Long,
    val envoye: Boolean = false, val groupe: Boolean = false, val horodate: Boolean = true,
    val connu: Boolean = false,
    /** Le nom du groupe, quand c'en est un. */
    val fil: String = "",
)

/** [connu] : le numéro est dans les contacts. [nom] vaut alors le nom du contact. */
data class SmsBrut(
    val id: Long, val numero: String, val texte: String, val envoye: Boolean, val at: Long,
    val nom: String? = null,
) {
    val connu get() = nom != null
}
