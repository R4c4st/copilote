package fr.rc4st.assistant.organisation

import fr.rc4st.assistant.observation.NotificationBrute
import fr.rc4st.assistant.observation.SmsBrut

/* Ce que le téléphone a lu, mis dans la forme du moteur. */

/** [telephone] : la notification vient de l'appli des appels, qui ne sert qu'aux appels manqués. */
fun enMessage(n: NotificationBrute, telephone: Boolean): Message? {
    val titre = n.fil.ifEmpty { n.qui }
    val m = depuisNotification(if (telephone) "phone" else n.canal, titre, n.texte, n.at) ?: return null
    return if (telephone) m else m.copy(envoye = n.envoye, groupe = n.groupe || m.groupe)
}

fun enMessage(s: SmsBrut) =
    Message(Canal.SMS, s.nom ?: s.numero, s.texte, s.at, s.numero, "Messages", envoye = s.envoye)
