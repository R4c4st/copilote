package fr.rc4st.voix

import org.junit.Assert.assertEquals
import org.junit.Test

class MotsTest {
    private fun verifie(vararg cas: Pair<String, String>) {
        for ((ecrit, dit) in cas) assertEquals(ecrit, dit, enMots(ecrit))
    }

    @Test
    fun nombres() {
        val attendus = mapOf(
            0L to "zéro", 1L to "un", 21L to "vingt et un", 70L to "soixante-dix", 71L to "soixante et onze",
            77L to "soixante-dix-sept", 80L to "quatre-vingts", 81L to "quatre-vingt-un", 91L to "quatre-vingt-onze",
            100L to "cent", 200L to "deux cents", 201L to "deux cent un", 1000L to "mille", 2027L to "deux mille vingt-sept",
            80_000L to "quatre-vingt mille", 200_000L to "deux cent mille", 2_000_000L to "deux millions",
        )
        for ((n, mots) in attendus) assertEquals(mots, enLettres(n))
        verifie(
            "Il y a 3,5 litres" to "Il y a trois virgule cinq litres",
            "1 250 pas" to "mille deux cent cinquante pas",
            "il fait -4" to "il fait moins quatre",
            "dans 1 minute" to "dans une minute",
            "21 tâches" to "vingt et une tâches",
            "format A4" to "format A quatre",
            "le code 007" to "le code zéro zéro sept",
            "de 10-12" to "de dix-douze",
        )
    }

    @Test
    fun heures() = verifie(
        "à 14 h 30" to "à quatorze heures trente",
        "à 14:30." to "à quatorze heures trente.",
        "à 9h05" to "à neuf heures cinq",
        "à 1 h" to "à une heure",
        "à 21 h, chez Noé" to "à vingt et une heures, chez Noé",
        "à 00:00" to "à zéro heure",
        "demain à 14 h." to "demain à quatorze heures.",
    )

    @Test
    fun dates() = verifie(
        "le 03/03/2027" to "le trois mars deux mille vingt-sept",
        "le 1/05/27" to "le premier mai deux mille vingt-sept",
        "le 14/07" to "le quatorze juillet",
        "le 2027-12-25" to "le vingt-cinq décembre deux mille vingt-sept",
        "le 1er mai" to "le premier mai",
        "la 1re fois" to "la première fois",
        "le 2e étage" to "le deuxième étage",
        "le 5e, le 9e, le 21e, le 80e" to "le cinquième, le neuvième, le vingt et unième, le quatre-vingtième",
    )

    @Test
    fun unites() = verifie(
        "40 % de pluie" to "quarante pour cent de pluie",
        "12 °C" to "douze degrés",
        "-1°" to "moins un degré",
        "12,50 €" to "douze euros cinquante",
        "1 €" to "un euro",
        "3 000 euros" to "trois mille euros",
        "à 5 km" to "à cinq kilomètres",
        "90 km/h" to "quatre-vingt-dix kilomètres heure",
        "45 min" to "quarante-cinq minutes",
    )

    @Test
    fun abreviationsEtSigles() = verifie(
        "M. Noé et Mme Camille" to "monsieur Noé et madame Camille",
        "RDV chez le Dr Camille" to "rendez-vous chez le docteur Camille",
        "rue St-Noé, bd Ste Camille" to "rue saint-Noé, boulevard sainte Camille",
        "n° 12" to "numéro douze",
        "du pain, etc. et du lait, etc." to "du pain, et cetera et du lait, et cetera.",
        "Un SMS de la SNCF" to "Un esse emme esse de la esse enne cé effe",
        "La TV et le GPS" to "La té vé et le gé pé esse",
        "OUI, on y va" to "OUI, on y va",
        "Rappelle le 06 12 34 56 78" to "Rappelle le zéro six, douze, trente-quatre, cinquante-six, soixante-dix-huit",
    )

    @Test
    fun texteSansRienAChanger() = verifie(
        "C'est noté. Appeler le garage demain." to "C'est noté. Appeler le garage demain.",
        "" to "",
    )
}
