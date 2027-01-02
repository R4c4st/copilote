package fr.rc4st.assistant.modeles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class Memo : MemoDeSuite {
    var garde: SuiteEnCours? = null
    override fun lire() = garde
    override fun ecrire(suite: SuiteEnCours?) {
        garde = suite
    }
}

class SuiteTest {
    private val memo = Memo()
    private val page = Page("https://cinema.exemple/seances", "Séances")
    private var reponse: Resultat? = Proposition("Séances à 14 h et 20 h.", "rapide", Etat.COMPLETE, pages = listOf(page))
    private val delais = mutableListOf<Long>()
    private var pendant: () -> Unit = {}
    private val suite = Suite(memo) { _, delai, _ ->
        delais += delai
        pendant()
        reponse
    }

    private fun lancer(): SuiteEnCours? {
        assertTrue(suite.demander("séances au cinéma du centre"))
        return suite.executer()
    }

    @Test
    fun `inachevée puis trouvée, avec sa page, en quatre-vingt-dix secondes au plus`() {
        val fini = lancer()!!
        assertEquals("Séances à 14 h et 20 h.", fini.reponse)
        assertEquals(page, fini.page)
        assertEquals(listOf(90_000L), delais)
    }

    @Test
    fun `inachevée puis rien, elle le dit avec la page du premier essai`() {
        reponse = Echec(Motif.INDISPONIBLE, Issue.DELAI)
        assertTrue(suite.demander("séances", page))
        val fini = suite.executer()!!
        assertTrue(fini.reponse!!.startsWith("Je n'ai pas trouvé"))
        assertEquals(page, fini.page)
    }

    @Test
    fun `appli fermée, la réponse attend d'être montrée`() {
        lancer()
        val relancee = Suite(memo) { _, _, _ -> error("rien à chercher") }
        assertEquals("Séances à 14 h et 20 h.", relancee.aDire()?.reponse)
        assertNull(relancee.executer())
        relancee.dite()
        assertNull(relancee.aDire())
    }

    @Test
    fun `arrêtée par le système, elle le dit au retour`() {
        suite.demander("séances")
        assertEquals(SUITE_ARRETEE, suite.interrompre()?.reponse)
        assertNull(suite.executer())
        assertEquals(SUITE_ARRETEE, suite.aDire()?.reponse)
    }

    @Test
    fun `réseau coupé`() {
        reponse = Echec(Motif.INDISPONIBLE, Issue.INJOIGNABLE)
        assertTrue("réseau" in lancer()!!.reponse!!)
    }

    @Test
    fun `plafond atteint`() {
        reponse = Echec(Motif.PLAFOND)
        assertTrue("plafond" in lancer()!!.reponse!!)
    }

    @Test
    fun `annulée pendant l'appel, rien ne se dit`() {
        pendant = { suite.annuler() }
        assertNull(lancer())
        assertNull(memo.garde)
    }

    @Test
    fun `jamais deux en même temps`() {
        assertTrue(suite.demander("un"))
        assertFalse(suite.demander("deux"))
        pendant = { assertNull(suite.executer()) }
        suite.executer()
        assertEquals(1, delais.size)
        assertTrue(suite.demander("deux"))
    }

    @Test
    fun `une promesse s'efface, le reste reste`() {
        assertEquals(
            "Je n'ai pas les infos.",
            sansPromesse("Je n'ai pas les infos, je cherche encore un peu, je reviens."),
        )
        assertEquals("", sansPromesse("Je te tiens au courant."))
        assertTrue(promet("Laisse-moi quelques instants"))
        assertFalse(promet("Veux-tu que je continue à chercher ?"))
        assertFalse(promet("Je reviendrais bien là-dessus demain ?"))
        assertEquals("La séance est à 20 h.", sansPromesse("La séance est à 20 h."))
    }
}
