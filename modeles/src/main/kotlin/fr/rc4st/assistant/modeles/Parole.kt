package fr.rc4st.assistant.modeles

private const val LONGUE = 180

/** Découpe un flux en phrases prêtes à dire. Une ponctuation ne compte que suivie d'un blanc. */
class PhrasesEnFlux {
    private val tampon = StringBuilder()
    private val fins = Regex("[.?!…]+[»\")]*(?=\\s)")
    private val abreviation = Regex("(?<![\\p{L}])(\\p{Lu}|MM|Mme|Mlle|Dr|Me|St|Ste|cf|ex|env|av|bd)\\.$")

    fun ajouter(morceau: String): List<String> {
        tampon.append(morceau)
        val phrases = mutableListOf<String>()
        while (true) {
            val coupe = prochaineCoupe() ?: return phrases
            tampon.substring(0, coupe).trim().takeIf { it.isNotEmpty() }?.let { phrases += it }
            tampon.delete(0, coupe)
        }
    }

    fun terminer(): List<String> {
        val reste = tampon.toString().trim()
        tampon.clear()
        return if (reste.isEmpty()) emptyList() else listOf(reste)
    }

    private fun prochaineCoupe(): Int? {
        val fin = fins.findAll(tampon).firstOrNull { m ->
            val avant = tampon.substring(0, m.range.last + 1)
            // « etc. » ne finit la phrase que si la suite commence par une majuscule.
            if (avant.endsWith("etc.")) tampon.substring(m.range.last + 1).trimStart().firstOrNull()?.isUpperCase() == true
            else !abreviation.containsMatchIn(avant)
        }?.let { it.range.last + 1 }
        val virgule = (LONGUE until (fin ?: tampon.length) - 1)
            .firstOrNull { tampon[it] == ',' && tampon[it + 1].isWhitespace() }
        return virgule?.plus(1) ?: fin
    }
}

data class Tour(val fini: Boolean, val texte: String)

class FinDeTour(private val silenceMs: Long = 1_000, private val silenceHesitationMs: Long = 2_200) {
    private val suspens = setOf(
        "euh", "heu", "hum", "et", "mais", "ou", "donc", "car", "or", "que", "qu", "qui", "si", "comme", "quand",
        "puisque", "avec", "pour", "sans", "chez", "dans", "sur", "de", "d", "du", "des", "le", "la", "les", "l",
        "un", "une", "à", "au", "aux", "mon", "ma", "mes",
    )
    private val cestTout = Regex("(?iu)(?<![\\p{L}])c['’]est tout[\\s.!…]*$")

    fun juger(transcription: String, silence: Long, reflexion: Boolean = false, touche: Boolean = false): Tour {
        val texte = transcription.trim()
        val signal = if (reflexion) cestTout.find(texte) else null
        // Un court silence après « c'est tout » évite de couper « c'est tout ce que… ».
        if (signal != null && (touche || silence >= silenceMs))
            return Tour(true, texte.substring(0, signal.range.first).trimEnd(' ', ',', ';'))
        if (touche) return Tour(true, texte)
        if (reflexion || texte.isEmpty()) return Tour(false, texte)
        val dernier = texte.lowercase().split(Regex("[^\\p{L}]+")).lastOrNull { it.isNotEmpty() }
        val attente = if (dernier in suspens) silenceHesitationMs else silenceMs
        return Tour(silence >= attente, texte)
    }
}
