package fr.rc4st.assistant.modeles

import java.text.Normalizer

/** Une personne, un lieu… et toutes les façons de la nommer. */
data class Entite(val noms: List<String>, val genre: String = "Personne")

/**
 * Réduction de risque, pas anonymisation : un nom absent de la liste, une adresse postale,
 * un numéro écrit en lettres passent. Le contexte peut aussi trahir la personne.
 */
class Masque(entites: List<Entite>) {
    private val noms: List<Pair<Regex, Entite>> = entites
        .flatMap { e -> e.noms.filter { it.isNotBlank() }.map { it to e } }
        .sortedByDescending { it.first.length }
        .map { (nom, e) ->
            val mots = plat(nom).trim().split(Regex("[\\s-]+")).joinToString("[\\s-]+") { Regex.escape(it) }
            Regex("(?<![\\p{L}\\p{N}])$mots(?![\\p{L}\\p{N}])") to e
        }
    private val genres = entites.map { it.genre }.toSet() + formes.map { it.first }

    /** Les [textes] de la demande sont lus d'avance pour ne pas réutiliser un « Personne 1 » déjà écrit. */
    fun session(vararg textes: String) = Session(textes.joinToString("\n"))

    inner class Session internal constructor(tout: String) {
        private val parCle = HashMap<Any, String>()
        private val originaux = LinkedHashMap<String, String>()
        private val compteurs: MutableMap<String, Int> = genres.associateWith { genre ->
            Regex("(?<![\\p{L}])${Regex.escape(plat(genre))}\\s+(\\d{1,3})(?!\\d)").findAll(plat(tout))
                .maxOfOrNull { it.groupValues[1].toInt() } ?: 0
        }.toMutableMap()

        fun masquer(texte: String): String {
            val t = Normalizer.normalize(texte, Normalizer.Form.NFC)
            val p = plat(t)
            val pris = mutableListOf<Triple<IntRange, String, Any>>()
            fun prendre(r: IntRange, genre: String, cle: Any) {
                if (pris.none { it.first.first <= r.last && r.first <= it.first.last }) pris += Triple(r, genre, cle)
            }
            // Les formes d'abord (un mail contient souvent un nom), les codes après les noms.
            for ((genre, forme) in formes.dropLast(1)) forme.findAll(t).forEach { prendre(it.range, genre, it.value) }
            for ((forme, e) in noms) forme.findAll(p).forEach { prendre(it.range, e.genre, e) }
            formes.last().let { (genre, forme) -> forme.findAll(t).forEach { prendre(it.range, genre, it.value) } }

            val sortie = StringBuilder()
            var fin = 0
            for ((r, genre, cle) in pris.sortedBy { it.first.first }) {
                val pseudo = parCle.getOrPut(cle) {
                    val n = compteurs.merge(genre, 1, Int::plus)
                    "$genre $n".also { originaux[it] = t.substring(r) }
                }
                sortie.append(t, fin, r.first).append(pseudo)
                fin = r.last + 1
            }
            return sortie.append(t.substring(fin)).toString()
        }

        /** Une seule passe : ce qui est rétabli n'est pas relu. */
        fun retablir(texte: String): String {
            if (originaux.isEmpty()) return texte
            val motif = originaux.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
            val valeurs = originaux.mapKeys { plat(it.key) }
            return Regex("(?iu)(?<![\\p{L}])(?:$motif)(?!\\d)").replace(texte) { valeurs[plat(it.value)] ?: it.value }
        }

        fun flux() = Flux()

        /** Retient la fin d'un morceau tant qu'elle peut être un début de pseudonyme. */
        inner class Flux {
            private var attente = ""
            fun ajouter(morceau: String): String {
                attente += morceau
                val bas = plat(attente)
                val coupe = attente.indices.firstOrNull { i ->
                    originaux.keys.any { plat(it).startsWith(bas.substring(i)) }
                } ?: attente.length
                val pret = retablir(attente.substring(0, coupe))
                attente = attente.substring(coupe)
                return pret
            }
            fun terminer() = retablir(attente).also { attente = "" }
        }
    }

    /** Mots à majuscule restés après masquage, hors début de phrase : de quoi renoncer à envoyer. */
    fun restesSuspects(texte: String): List<String> {
        var masque = session(texte).masquer(texte)
        for (g in genres) masque = masque.replace(Regex("${Regex.escape(g)} \\d+"), "x")
        return Regex("\\p{Lu}[\\p{L}-]+").findAll(masque).filter { m ->
            val avant = masque.substring(0, m.range.first).trimEnd(' ', '«', '"', '(', '-', '–', '—')
            val debut = avant.isEmpty() || avant.last() in ".!?…:\n" && !titre.containsMatchIn(avant)
            !debut && m.value !in setOf("Mme", "Mlle", "Dr", "Me")
        }.map { it.value }.distinct().toList()
    }

    private companion object {
        val titre = Regex("(?<![\\p{L}])(M|MM|Mme|Mlle|Dr|Me|St|Ste)\\.$")
        val formes = listOf(
            "Mail" to Regex("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+"),
            "Lien" to Regex("(?i)\\b(https?://|www\\.)[^\\s<>\"]*[^\\s<>\".,;:!?)…]|\\b[a-z0-9-]+(\\.[a-z0-9-]+)*\\.(fr|com|net|org|eu|io)\\b(/[^\\s]*[^\\s.,;:!?)])?"),
            "IBAN" to Regex("\\b[A-Z]{2}\\d{2}( ?[A-Z0-9]{4}){2,7}( ?[A-Z0-9]{1,3})?\\b"),
            "Téléphone" to Regex("(?<![\\p{N}+])((\\+|00)[1-9]\\d{0,2}([ .-]?\\(0\\))?([ .-]?\\d){6,12}|0[1-9]([ .-]?\\d{2}){4})(?!\\d)"),
            "Code" to Regex("(?<![\\p{L}\\p{N}]|\\d[.,])\\d{4,8}(?![\\p{L}\\p{N}]|[.,]\\d)"),
        )

        /** Minuscules sans accents, caractère pour caractère (les positions restent valables). */
        fun plat(s: String) = String(CharArray(s.length) { i ->
            val c = s[i]
            if (c == '’') '\'' else Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
        })
    }
}
