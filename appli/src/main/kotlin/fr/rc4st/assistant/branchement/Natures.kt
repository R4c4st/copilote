package fr.rc4st.assistant.branchement

import fr.rc4st.assistant.cerveau.NATURE_INCONNUE

private val PAR_VERBE = listOf(
    "appel" to listOf("appeler", "rappeler", "téléphoner"),
    "achat" to listOf("acheter", "racheter", "commander"),
    "message" to listOf("écrire", "envoyer", "répondre"),
    "paiement" to listOf("payer", "rembourser"),
    "réparation" to listOf("réparer"),
    "rangement" to listOf("ranger", "trier"),
    "ménage" to listOf("nettoyer", "laver"),
).flatMap { (nature, verbes) -> verbes.map { it to nature } }.toMap()

/** Déduite du premier mot, sur le téléphone. Dans le doute, inconnue. */
fun natureDe(titre: String): String =
    PAR_VERBE[titre.trim().lowercase().substringBefore(' ')] ?: NATURE_INCONNUE
