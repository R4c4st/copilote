package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Json
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/*
 * La mémoire de Nestor, en lecture seule : seules les actions « etat », « ouvrir » et « liste » peuvent partir.
 */

class CleMemoire(val aes: ByteArray, val jeton: String)

/** Le serveur ne connaît pas cette phrase. */
class MauvaisePhrase : Exception()

/** Le serveur a compté trop d'essais : attendre une heure. */
class TropDEssais : Exception()

private val PERMISES = setOf("etat", "ouvrir", "liste")

/** La seule porte vers le serveur. [appel] envoie le corps et rend sa réponse. */
private fun demander(appel: (String) -> String, action: String, champs: Map<String, String> = emptyMap()): Map<*, *> {
    require(action in PERMISES)
    val r = Json.lire(appel(Json.ecrire(mapOf("action" to action) + champs))) as Map<*, *>
    if (r["ok"] != true) {
        if (r["error"] == "phrase") throw MauvaisePhrase()
        if (r["error"] == "rate") throw TropDEssais()
        error("refus")
    }
    return r
}

/** Demande le sel, fabrique la clé et vérifie la phrase auprès du serveur. La phrase est effacée. */
fun ouvrirMemoire(phrase: CharArray, appel: (String) -> String): CleMemoire {
    try {
        val sel = demander(appel, "etat")["sel"] as? String ?: error("pas de mémoire")
        val cle = deriver(phrase, Base64.getDecoder().decode(sel))
        demander(appel, "ouvrir", mapOf("jeton" to cle.jeton))
        return cle
    } finally {
        phrase.fill(' ')
    }
}

private const val TOURS = 600_000
private const val PAGES_MAX = 100

/** La phrase ne sert qu'ici ; l'appelant efface le tableau. */
fun deriver(phrase: CharArray, sel: ByteArray): CleMemoire {
    val net = Normalizer.normalize(String(phrase), Normalizer.Form.NFC).trim().toCharArray()
    val spec = PBEKeySpec(net, sel, TOURS, 512)
    val bits = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    spec.clearPassword()
    net.fill(' ')
    val cle = CleMemoire(bits.copyOf(32), Base64.getUrlEncoder().withoutPadding().encodeToString(bits.copyOfRange(32, 64)))
    bits.fill(0)
    return cle
}

private fun ouvrir(ligne: Map<*, *>, aes: ByteArray): Map<*, *>? = runCatching {
    val b64 = Base64.getDecoder()
    val c = Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE, SecretKeySpec(aes, "AES"), GCMParameterSpec(128, b64.decode(ligne["iv"] as String)))
    c.updateAAD((ligne["id"] as String).toByteArray())
    Json.lire(c.doFinal(b64.decode(ligne["ct"] as String)).toString(Charsets.UTF_8)) as Map<*, *>
}.getOrNull()

/** Tous les textes d'une valeur, sous leur nom ; les noms de clé, de jeton ou d'identifiant sont ignorés. */
private fun textes(valeur: Any?, nom: String): List<String> = when (valeur) {
    is String -> valeur.trim().takeIf { it.length > 1 }?.let { listOf(if (nom.isEmpty()) it else "$nom : $it") }.orEmpty()
    is Map<*, *> -> valeur.entries.flatMap { (k, v) ->
        val cle = k.toString()
        if (cle in TECHNIQUES || SENSIBLE.containsMatchIn(cle)) emptyList() else textes(v, cle)
    }
    is List<*> -> valeur.flatMap { textes(it, nom) }
    else -> emptyList()
}

private val TECHNIQUES = setOf("k", "q", "d", "p", "s", "id", "n", "j", "maj")
private val SENSIBLE = Regex(
    "cl[eé]|key|token|jeton|secret|pass|mdp|pin|id$|url|lien|mail|compte|login|auth|api|iban|code",
    RegexOption.IGNORE_CASE,
)

/**
 * Les souvenirs et la fiche profil, une ligne chacun.
 * Le journal, les conversations, la maison, l'humour, les archives, les refus, le lexique et la veille restent.
 */
fun lireMemoire(cle: CleMemoire, appel: (String) -> String): List<String> {
    val lus = LinkedHashMap<String, List<String>>()
    var depuis = "1970-01-01T00:00:00Z"
    // Jusqu'à une page vide : le serveur peut rendre moins de lignes qu'il n'en reste.
    for (page in 1..PAGES_MAX) {
        val r = demander(appel, "liste", mapOf("jeton" to cle.jeton, "depuis" to depuis))
        val lignes = (r["rows"] as List<*>).map { it as Map<*, *> }
        if (lignes.isEmpty()) break
        val avant = depuis
        for (ligne in lignes) {
            val id = ligne["id"] as String
            lus.remove(id)
            (ligne["maj"] as? String)?.let { depuis = it }
            if (ligne["supprime"] == true) continue
            val o = ouvrir(ligne, cle.aes) ?: continue
            when (o["k"]) {
                null -> (o["t"] as? String)?.let { lus[id] = listOf(it) }
                "profil" -> lus[id] = textes(o, "")
            }
        }
        if (depuis == avant) break
    }
    return lus.values.flatten()
}

private val MAIL = Regex("[^\\s:,;<>()]+@[^\\s:,;<>()]+")
private val TELEPHONE = Regex("\\+?\\d(?:[ .\\-()]{0,2}\\d){7,}")

private fun sansCoordonnees(s: String) =
    s.replace(MAIL, "").replace(TELEPHONE, "").replace(Regex("\\s+"), " ").trim().trim(':', ',', ';').trim()

private fun Map<*, *>.texte(nom: String) = (this[nom] as? String)?.trim().orEmpty()

/** La fiche d'un espace : qui il est, son équipe, ses contacts (noms et liens seulement), ses corrections. */
private fun fiche(f: Map<*, *>): List<String> {
    val profil = f.texte("profile").lines().map(::sansCoordonnees).filter { it.isNotEmpty() }.map { "Qui je suis : $it" }
    val equipe = f.texte("team").split(',').map(::sansCoordonnees).filter { it.isNotEmpty() }
    // Une ligne : « nom : mail : téléphone : rôle ». Les coordonnées ne sortent pas.
    val contacts = f.texte("contacts").lines().mapNotNull { ligne ->
        val parts = ligne.split(':').map(::sansCoordonnees)
        val nom = parts.first()
        val role = parts.drop(1).filter { it.isNotEmpty() }.joinToString(" ")
        if (nom.isEmpty()) null else "Contact : $nom" + if (role.isEmpty()) "" else " ($role)"
    }
    val corrections = (f["learn"] as? List<*>).orEmpty().mapNotNull { brut ->
        val o = brut as? Map<*, *> ?: return@mapNotNull null
        val dit = sansCoordonnees(o.texte("t"))
        val chantier = sansCoordonnees(o.texte("ch"))
        if (dit.isEmpty() || chantier.isEmpty()) null else "Rangement appris : « $dit » concerne $chantier"
    }
    return profil + listOfNotNull(equipe.takeIf { it.isNotEmpty() }?.let { "Mon équipe : ${it.joinToString()}" }) +
        contacts + corrections
}

/**
 * Le fichier « tempo-DATE.json » : les choses pas encore faites et la fiche. Seuls les champs nommés ici sont
 * lus : ni clé, ni jeton, ni identifiant. Nul : ce n'en est pas un.
 */
fun lireSauvegardeNestor(texte: String): List<String>? = runCatching {
    val racine = Json.lire(texte) as Map<*, *>
    val choses = ((racine["S"] as Map<*, *>)["items"] as List<*>).mapNotNull { brut ->
        val o = brut as? Map<*, *> ?: return@mapNotNull null
        val titre = sansCoordonnees(o.texte("title"))
        if (o["done"] == true || titre.isEmpty()) return@mapNotNull null
        val quand = listOf(o.texte("due"), o.texte("time")).filter { it.isNotEmpty() }.joinToString(" ")
        val precisions = listOf(
            o.texte("avec").let { if (it.isEmpty()) "" else "avec ${sansCoordonnees(it)}" },
            o.texte("ch").let { if (it.isEmpty()) "" else "dossier ${sansCoordonnees(it)}" },
            sansCoordonnees(o.texte("note")).take(200),
        ).filter { it.isNotEmpty() }
        "En cours : $titre" + (if (quand.isEmpty()) "" else " (pour le $quand)") +
            precisions.joinToString("") { " ; $it" }
    }
    val cfg = (racine["CFG"] as? Map<*, *>).orEmpty()
    val espaces = (cfg["sp"] as? Map<*, *>).orEmpty()
    val fiches = (listOf(cfg) + listOf("pro", "perso").mapNotNull { espaces[it] as? Map<*, *> }).flatMap(::fiche)
    fiches.distinct() + choses
}.getOrNull()
