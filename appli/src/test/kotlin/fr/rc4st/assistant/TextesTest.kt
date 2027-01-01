package fr.rc4st.assistant

import fr.rc4st.assistant.branchement.CerveauDemo
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.ui.ChoixDate
import fr.rc4st.assistant.ui.instantDe
import fr.rc4st.assistant.ui.quandLisible
import fr.rc4st.assistant.ui.resumer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextesTest {
    private val zone = CerveauDemo.zone
    private val maintenant = CerveauDemo.maintenant

    @Test
    fun `accueil plein`() {
        val r = resumer(CerveauDemo.flux, CerveauDemo.rappels, maintenant, zone)
        assertEquals("Jusqu'à 14 h,\nrien ne presse.", r.titre)
        assertEquals("2 choses à trancher", r.pilule)
    }

    @Test
    fun `accueil silencieux`() {
        assertEquals("Rien d'ici demain, 7 h.", resumer(Flux(), CerveauDemo.soirVide, maintenant, zone).silence)
        assertEquals("Rien de prévu.", resumer(Flux(), emptyList(), maintenant, zone).silence)
    }

    @Test
    fun `dates lisibles et choix rapides`() {
        assertEquals("Demain à 9 h", quandLisible(instantDe(ChoixDate.DEMAIN, maintenant, zone)!!, maintenant, zone))
        assertEquals("Lundi 18 à 9 h", quandLisible(instantDe(ChoixDate.LUNDI, maintenant, zone)!!, maintenant, zone))
        assertNull(instantDe(ChoixDate.CE_SOIR, maintenant + 10 * 3_600_000L, zone))
    }
}
