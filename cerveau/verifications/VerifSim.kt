package fr.rc4st.assistant.cerveau

import fr.rc4st.assistant.cerveau.sens.Aisance
import fr.rc4st.assistant.cerveau.sens.Evitements
import fr.rc4st.assistant.cerveau.sens.Rythme
import java.util.stream.Collectors
import java.util.stream.IntStream
import kotlin.random.Random

private const val PERSONNES = 40
private const val JOURS = 90
private const val EFFET = 0.25
private val NATURES = listOf("appel", "message", "papier", "tache")

/**
 * Une personne simulée pendant trois mois. Les choses d'un même jour se ressemblent (jours « avec » et « sans »),
 * les nuits sont tirées au hasard, sans effet. [matin] injecte un écart réel. Version réduite : 40 personnes,
 * donc des pourcentages à quelques points près.
 */
private fun vie(a: Random, matin: Boolean): List<Evenement> {
    val b = ArrayList<Brouillon>()
    for (j in 0 until JOURS) {
        val humeur = (a.nextDouble() * 2 - 1) * 0.25
        b += sommeilNuit(a.nextInt(330, 510), quand(j, 7), Source("capteur"))
        val weekend = j % 7 >= 5
        repeat(if (weekend) 2 else 4) { k ->
            val h = listOf(9, 11, 14, 16, 19).random(a)
            val n = NATURES.random(a)
            val id = "c$j-$k"
            var p = 0.6 + humeur
            if (matin && h < 12 && !weekend) p += EFFET
            b += choseNotee(id, "x", n, quand(j - 1, 8), prevue = quand(j, h))
            if (a.nextDouble() < p.coerceIn(0.05, 0.95)) {
                b += choseFaite(id, quand(j, h + 1))
            } else if (a.nextDouble() < 0.7) {
                b += choseReportee(id, quand(j, h), quand(j + 2, h), quand(j, 20))
                b += choseFaite(id, quand(j + 2, h))
            }
        }
    }
    return evenements(b)
}

/** Lit chaque matin, du quinzième au dernier jour : pour chaque clé vue, le premier jour où elle l'a été. */
private fun suivre(vie: List<Evenement>): List<Map<String, Int>> {
    val sens = listOf(Rythme(ZONE), Evitements(ZONE), Aisance(ZONE))
    val vus = sens.map { HashMap<String, Int>() }
    for (j in 14..JOURS) {
        val at = quand(j, 7)
        val connus = vie.filter { it.survenu <= at }
        sens.forEachIndexed { i, s -> s.hypotheses(connus, emptyList(), at).forEach { vus[i].putIfAbsent(it.cle, j) } }
    }
    return vus
}

/** Chaque personne a sa graine : le résultat ne dépend pas de l'ordre des fils. */
private fun population(graine: Int, matin: Boolean = false) =
    IntStream.range(0, PERSONNES).parallel()
        .mapToObj { suivre(vie(Random(graine * 1000 + it), matin)) }
        .collect(Collectors.toList())

internal fun verifierSimulation() {
    verifie("lecture quotidienne sur 90 jours, sans effet : au plus 15 % des personnes voient un faux, par sens") {
        val gens = population(5)
        val taux = listOf("rythme", "evitement", "aisance").mapIndexed { i, nom ->
            nom to gens.count { it[i].isNotEmpty() } * 100 / PERSONNES
        }
        println("   au moins un faux en trois mois : " + taux.joinToString { "${it.first} ${it.second} %" })
        taux.all { it.second <= 15 }
    }
    verifie("lecture quotidienne, effet de 25 points : trouvé chez au moins 80 % des personnes") {
        val jours = population(6, matin = true).mapNotNull { it[0]["rythme:matin-semaine:mieux"] }.sorted()
        val part = jours.size * 100 / PERSONNES
        println("   matin trouvé chez $part %, médiane ${jours.getOrNull(jours.size / 2)} jours")
        part >= 80
    }
}
