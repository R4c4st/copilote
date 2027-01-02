package fr.rc4st.assistant.connecteurs

import java.text.Normalizer

/*
 * Les applis dont le widget n'est jamais lu : SMS, messageries, courrier, banques, mots de passe,
 * authentification, et Alma elle-même. Dans le doute, refusée.
 */

/** Cherchés n'importe où dans le nom du paquet ou le titre. */
private val MORCEAUX = listOf(
    "sms", "mms", "messag", "mail", "outlook", "whatsapp", "telegram", "signal", "messenger", "discord", "slack",
    "skype", "viber", "snapchat", "instagram", "facebook", "threema", "teams",
    "banque", "bank", "banco", "boursorama", "boursobank", "fortuneo", "revolut", "paypal", "lydia", "sumeria", "paylib",
    "wallet", "creditagricole", "creditmutuel", "caisse d epargne", "caisseepargne", "societegenerale",
    "societe generale", "bnpparibas", "bnp paribas", "labanquepostale", "hellobank", "monabanq", "n26",
    "password", "mot de passe", "mots de passe", "passwd", "lastpass", "bitwarden", "keepass", "dashlane", "1password", "onepassword",
    "nordpass", "protonpass", "proton pass", "enpass", "keeper", "authenticat", "authy", "otp", "2fa", "freeotp",
    "aegis", "identite", "identity", "franceconnect", "securipass", "certicode", "cle digitale",
)

/** Des mots trop courts pour être cherchés dans un autre. */
private val MOTS = setOf("lcl", "cic", "bred", "ing", "amex", "gpay", "vault", "pass", "chat", "sg")

private fun simple(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()

/** [reservees] : les applis par défaut du téléphone pour les SMS et le courrier, et Alma. */
fun interdite(paquet: String, titre: String, reservees: Set<String>): Boolean {
    if (paquet in reservees) return true
    val tout = simple("$paquet $titre")
    return MORCEAUX.any { it in tout } || tout.split(' ').any { it in MOTS }
}
