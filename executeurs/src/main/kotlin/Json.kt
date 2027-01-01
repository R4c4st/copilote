package fr.rc4st.assistant.executeurs

/** Le strict nécessaire pour parler à la maison : objets, listes, textes, nombres, booléens, nul. */
internal object Json {
    private const val PROFONDEUR_MAX = 40

    fun lire(texte: String): Any? = Lecteur(texte).run {
        val v = valeur(0)
        blancs()
        require(i == t.length)
        v
    }

    fun ecrire(v: Any?): String = when (v) {
        null -> "null"
        is String -> buildString {
            append('"')
            for (c in v) {
                when {
                    c == '"' || c == '\\' -> append('\\').append(c)
                    c < ' ' -> append("\\u%04x".format(c.code))
                    else -> append(c)
                }
            }
            append('"')
        }
        is Boolean, is Int, is Long -> v.toString()
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        is Map<*, *> -> v.entries.joinToString(",", "{", "}") { ecrire(it.key.toString()) + ":" + ecrire(it.value) }
        is Iterable<*> -> v.joinToString(",", "[", "]") { ecrire(it) }
        else -> error("type non écrit")
    }

    private class Lecteur(val t: String) {
        var i = 0

        fun blancs() {
            while (i < t.length && t[i].isWhitespace()) i++
        }

        private fun prendre(c: Char): Boolean {
            blancs()
            if (i < t.length && t[i] == c) {
                i++
                return true
            }
            return false
        }

        fun valeur(niveau: Int): Any? {
            require(niveau < PROFONDEUR_MAX)
            blancs()
            return when {
                prendre('{') -> LinkedHashMap<String, Any?>().also { objet ->
                    if (prendre('}')) return@also
                    do {
                        blancs()
                        val cle = chaine()
                        require(prendre(':'))
                        objet[cle] = valeur(niveau + 1)
                    } while (prendre(','))
                    require(prendre('}'))
                }
                prendre('[') -> ArrayList<Any?>().also { liste ->
                    if (prendre(']')) return@also
                    do liste.add(valeur(niveau + 1)) while (prendre(','))
                    require(prendre(']'))
                }
                t.startsWith("\"", i) -> chaine()
                t.startsWith("true", i) -> true.also { i += 4 }
                t.startsWith("false", i) -> false.also { i += 5 }
                t.startsWith("null", i) -> null.also { i += 4 }
                else -> {
                    val debut = i
                    while (i < t.length && (t[i].isDigit() || t[i] in "+-.eE")) i++
                    t.substring(debut, i).toDouble()
                }
            }
        }

        private fun chaine(): String {
            require(t[i] == '"')
            i++
            val s = StringBuilder()
            while (true) {
                val c = t[i++]
                if (c == '"') return s.toString()
                if (c != '\\') {
                    s.append(c)
                    continue
                }
                when (val e = t[i++]) {
                    'n' -> s.append('\n')
                    't' -> s.append('\t')
                    'r' -> s.append('\r')
                    'b' -> s.append('\b')
                    'f' -> s.append('\u000c')
                    'u' -> s.append(t.substring(i, i + 4).toInt(16).toChar()).also { i += 4 }
                    else -> s.append(e)
                }
            }
        }
    }
}
