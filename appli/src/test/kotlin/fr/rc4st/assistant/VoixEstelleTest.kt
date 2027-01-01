package fr.rc4st.assistant

import fr.rc4st.assistant.voix.Estelle
import fr.rc4st.assistant.voix.EtatMoteur
import fr.rc4st.assistant.voix.LENT_MS
import fr.rc4st.assistant.voix.RELAIS_MS
import fr.rc4st.assistant.voix.Suivi
import fr.rc4st.assistant.voix.Synthese
import fr.rc4st.assistant.voix.VoixEstelle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quelle voix parle, et quand la voix du téléphone prend le relais. */
class VoixEstelleTest {
    private class Moteur : Estelle {
        override var disponible = true
        override var etat = EtatMoteur.PRET
        var charges = 0
        var tues = 0
        val dits = mutableListOf<String>()
        lateinit var suivi: Suivi

        override fun charger() {
            charges++
        }

        override fun dire(texte: String, suivi: Suivi) {
            dits += texte
            this.suivi = suivi
        }

        override fun taire() {
            tues++
        }
    }

    private class Telephone : Synthese {
        val dits = mutableListOf<String>()
        var tues = 0

        override fun dire(texte: String, suivi: Suivi) {
            dits += texte
        }

        override fun taire() {
            tues++
        }
    }

    private val recu = mutableListOf<String>()
    private val suivi = object : Suivi {
        override fun commence() {
            recu += "commence"
        }

        override fun mot() {}

        override fun niveau(valeur: Float) {
            recu += "niveau $valeur"
        }

        override fun fini() {
            recu += "fini"
        }

        override fun echec() {
            recu += "echec"
        }
    }

    private var heure = 0L
    private val file = mutableListOf<Pair<Long, () -> Unit>>()
    private var choisie = true
    private val estelle = Moteur()
    private val telephone = Telephone()
    private val voix = VoixEstelle(
        estelle, telephone, { choisie },
        { ms, acte ->
            val attente = (heure + ms) to acte
            file += attente
            val renoncer: () -> Unit = { file.remove(attente) }
            renoncer
        },
        { heure },
    )

    private fun passer(ms: Long) {
        val fin = heure + ms
        while (true) {
            val suivante = file.filter { it.first <= fin }.minByOrNull { it.first } ?: break
            file.remove(suivante)
            heure = suivante.first
            suivante.second()
        }
        heure = fin
    }

    private fun dire(texte: String = "Bonjour.") = voix.dire(texte, suivi)

    @Test
    fun estellePreteParleEtDonneSonNiveau() {
        dire()
        passer(200)
        estelle.suivi.commence()
        estelle.suivi.niveau(.5f)
        passer(20_000)
        estelle.suivi.fini()
        assertEquals(listOf("Bonjour."), estelle.dits)
        assertTrue(telephone.dits.isEmpty())
        assertEquals(listOf("commence", "niveau 0.5", "fini"), recu)
    }

    @Test
    fun voixDuTelephoneChoisie() {
        choisie = false
        dire()
        assertEquals(listOf("Bonjour."), telephone.dits)
        assertTrue(estelle.dits.isEmpty())
        assertEquals(0, estelle.charges)
    }

    @Test
    fun poidsAbsents() {
        estelle.disponible = false
        dire()
        assertEquals(listOf("Bonjour."), telephone.dits)
        assertEquals(0, estelle.charges)
    }

    @Test
    fun pasChargeePasFinieOuImpossible() {
        for (etat in listOf(EtatMoteur.DECHARGE, EtatMoteur.CHARGEMENT, EtatMoteur.IMPOSSIBLE)) {
            estelle.etat = etat
            dire(etat.name)
        }
        assertEquals(listOf("DECHARGE", "CHARGEMENT", "IMPOSSIBLE"), telephone.dits)
        assertTrue(estelle.dits.isEmpty())
        assertEquals(3, estelle.charges)
    }

    @Test
    fun aucunSonATempsLeTelephonePrendLaPhraseEtLaSuivante() {
        dire("Un.")
        passer(RELAIS_MS)
        assertEquals(listOf("Un."), telephone.dits)
        // Le son d'Estelle arrivé trop tard n'est plus écouté.
        estelle.suivi.commence()
        estelle.suivi.fini()
        assertTrue(recu.isEmpty())
        dire("Deux.")
        assertEquals(listOf("Un.", "Deux."), telephone.dits)
        dire("Trois.")
        assertEquals(listOf("Un.", "Trois."), estelle.dits)
    }

    @Test
    fun premierSonTropLongLaPhraseFinitLaSuivanteChangeDeVoix() {
        dire("Un.")
        passer(LENT_MS + 1)
        estelle.suivi.commence()
        passer(20_000)
        assertTrue(telephone.dits.isEmpty())
        dire("Deux.")
        assertEquals(listOf("Deux."), telephone.dits)
        dire("Trois.")
        assertEquals(listOf("Un.", "Trois."), estelle.dits)
    }

    @Test
    fun panneAvantLeSonLeTelephoneReprend() {
        dire()
        estelle.suivi.echec()
        assertEquals(listOf("Bonjour."), telephone.dits)
        assertTrue(recu.isEmpty())
    }

    @Test
    fun panneEnCoursDeRouteEstDite() {
        dire()
        estelle.suivi.commence()
        estelle.suivi.echec()
        assertTrue(telephone.dits.isEmpty())
        assertEquals(listOf("commence", "echec"), recu)
    }

    @Test
    fun taireCoupeToutEtPlusRienNArrive() {
        dire()
        val tues = estelle.tues
        voix.taire()
        assertEquals(tues + 1, estelle.tues)
        estelle.suivi.commence()
        estelle.suivi.echec()
        passer(20_000)
        assertTrue(recu.isEmpty())
        assertTrue(telephone.dits.isEmpty())
    }
}
