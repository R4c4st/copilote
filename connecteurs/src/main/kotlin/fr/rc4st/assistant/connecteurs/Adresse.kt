package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Annulation
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.modeles.Retour
import java.net.URLEncoder

/** Le transport des lectures publiques, remplaçable dans les tests. Rend le code et le corps. */
fun interface Web {
    fun lire(adresse: String, delaiMs: Long, annulation: Annulation): Pair<Int, String>
}

private const val TEXTE_MAX = 4_000
private const val VALEUR_MAX = 80
private val TROU = Regex("\\{([a-z_]+)(\\|[a-z]+)?\\}")

/** « 3 rue Haute, 54000 Ville » : ce qui suit la dernière virgule, sans code postal. */
private fun fin(s: String) = if (',' !in s) "" else s.substringAfterLast(',').replace(Regex("\\b\\d{4,5}\\b"), "").trim()

/** Nul si un trou n'a pas de valeur. */
private fun remplir(modele: String, variables: Map<String, String>, encoder: Boolean): String? {
    var manque = false
    val s = TROU.replace(modele) { m ->
        val brut = variables[m.groupValues[1]].orEmpty()
        val v = if (m.groupValues[2] == "|fin") fin(brut) else brut
        if (v.isEmpty()) manque = true
        if (encoder) URLEncoder.encode(v, "UTF-8").replace("+", "%20") else v
    }
    return s.takeUnless { manque }
}

/** « a.0.b » dans un JSON ; nul si absent. */
private fun chemin(racine: Any?, chemin: String): Any? = chemin.split('.').fold(racine) { v, cle ->
    when (v) {
        is Map<*, *> -> v[cle]
        is List<*> -> cle.toIntOrNull()?.let { v.getOrNull(it) }
        else -> null
    }
}

private fun ecrit(v: Any?) = when (v) {
    null -> "?"
    is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
    is String -> v.replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").take(VALEUR_MAX)
    is Boolean -> v.toString()
    else -> "?"
}

/** Déroule les lectures d'une fiche, l'une après l'autre. */
fun lireAdresse(fiche: Fiche, parametres: Map<String, String>, web: Web, delaiMs: Long, annulation: Annulation): Retour {
    val fin = System.nanoTime() + delaiMs * 1_000_000
    val variables = LinkedHashMap(parametres)
    var dernier: Any? = null
    for (lecture in fiche.lectures) {
        val vues = mutableSetOf<String>()
        var trouve = false
        for (essai in lecture.essais) {
            val ici = LinkedHashMap(variables)
            if (essai.any { (cle, modele) -> remplir(modele, variables, false)?.also { ici[cle] = it } == null }) continue
            val adresse = remplir(lecture.adresse, ici, true) ?: continue
            if (!vues.add(adresse)) continue
            val reste = (fin - System.nanoTime()) / 1_000_000
            if (reste <= 0 || annulation.annulee) return Retour("Pas de réponse à temps.", erreur = true)
            val (code, corps) = web.lire(adresse, reste, annulation)
            if (code != 200) return Retour("Le service n'a pas répondu (code $code).", erreur = true)
            val recu = Json.lire(corps)
            // Un chemin terminé par « ? » peut manquer ; tout autre manque fait passer à l'essai suivant.
            val gardes = lecture.garder.mapValues { chemin(recu, it.value.removeSuffix("?")) }
            if (gardes.any { it.value == null && !lecture.garder.getValue(it.key).endsWith("?") }) continue
            gardes.forEach { (k, v) -> variables[k] = if (v == null) "-" else ecrit(v) }
            dernier = recu
            trouve = true
            break
        }
        if (!trouve) {
            val cherche = parametres.values.joinToString(", ")
            return Retour("${lecture.echec} ($cherche). Ne devine pas.", erreur = true)
        }
    }
    return Retour(mettreEnForme(fiche, variables, dernier))
}

private fun mettreEnForme(fiche: Fiche, variables: Map<String, String>, recu: Any?): String {
    val s = checkNotNull(fiche.sortie)
    val lignes = mutableListOf<String>()
    remplir(s.titre, variables, false)?.takeIf { it.isNotEmpty() }?.let(lignes::add)
    s.champs.forEach { (nom, ou) -> lignes += "$nom : ${ecrit(chemin(recu, ou))}" }
    if (s.colonnes.isNotEmpty()) {
        val table = chemin(recu, s.dans) as? Map<*, *> ?: emptyMap<Any, Any>()
        val colonnes = s.colonnes.map { c ->
            val champ = c.substringBefore(':').substringBefore('|')
            val valeurs = table[champ] as? List<*> ?: emptyList<Any>()
            valeurs.map { v ->
                var t = ecrit(v)
                if (c.endsWith("|heure")) t = t.substringAfter('T')
                if (':' in c) t = fiche.tables[c.substringAfter(':')]?.get(t) ?: "?"
                t
            }
        }
        for (i in 0 until (colonnes.maxOfOrNull { it.size } ?: 0)) {
            lignes += colonnes.joinToString(" ") { it.getOrElse(i) { "?" } }
        }
    }
    return lignes.joinToString("\n").take(TEXTE_MAX)
}
