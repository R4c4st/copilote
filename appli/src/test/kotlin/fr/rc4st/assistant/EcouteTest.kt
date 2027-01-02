package fr.rc4st.assistant

import fr.rc4st.assistant.ecoute.Auditeur
import fr.rc4st.assistant.ecoute.Ecoute
import fr.rc4st.assistant.ecoute.Reconnaisseur
import fr.rc4st.assistant.ecoute.Souci
import fr.rc4st.assistant.ecoute.VueEcoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EcouteTest {
    private var temps = 0L
    private val tours = mutableListOf<Auditeur>()
    private val fabriques = mutableListOf<Boolean>()
    private var termine = 0
    private var ferme = 0
    private var vue: VueEcoute? = null
    private var dit: String? = null
    private var souci: Souci? = null

    private var comprise = false

    private val ecoute = Ecoute(
        fabrique = { surAppareil ->
            fabriques += surAppareil
            object : Reconnaisseur {
                override fun ecouter(auditeur: Auditeur) {
                    tours += auditeur
                }

                override fun terminer() {
                    termine++
                }

                override fun fermer() {
                    ferme++
                }
            }
        },
        horloge = { temps },
        surAppareil = true,
        change = { vue = it },
        niveau = {},
        fini = { dit = it },
        echec = { souci = it },
        comprise = { comprise },
    )

    private fun passer(ms: Long) {
        repeat((ms / 200).toInt()) {
            temps += 200
            ecoute.battre()
        }
    }

    @Test
    fun unePauseNeCoupePas() {
        ecoute.commencer()
        tours.last().partiel("rappeler")
        tours.last().resultat("rappeler Paul")
        assertNull(dit)
        assertEquals(2, tours.size)
        passer(3_000)
        tours.last().partiel("ce soir")
        assertEquals("rappeler Paul ce soir", vue!!.mots)
        tours.last().resultat("ce soir")
        passer(7_000)
        assertEquals("rappeler Paul ce soir", dit)
        assertTrue(vue!!.analyse)
        assertFalse(ecoute.active)
        assertEquals(1, ferme)
    }

    @Test
    fun unePhraseCompriseRepondVite() {
        comprise = true
        ecoute.commencer()
        tours.last().partiel("rappeler Paul ce soir")
        // Le reconnaisseur croit encore entendre parler : on ne l'attend pas.
        tours.last().parle(true)
        passer(1_000)
        assertNull(dit)
        passer(200)
        assertEquals("rappeler Paul ce soir", dit)
        assertEquals(0, termine)
    }

    @Test
    fun uneReponseQuiArriveApresLeSilencePartAussitot() {
        ecoute.commencer()
        tours.last().partiel("rappeler Paul ce soir")
        passer(2_000)
        assertNull(dit)
        comprise = true
        passer(200)
        assertEquals("rappeler Paul ce soir", dit)
    }

    @Test
    fun unePhraseEnSuspensAttendLaSuite() {
        comprise = true
        ecoute.commencer()
        tours.last().partiel("note un week-end avec")
        passer(2_200)
        assertNull(dit)
        tours.last().partiel("note un week-end avec Camille")
        passer(1_200)
        assertEquals("note un week-end avec Camille", dit)
    }

    @Test
    fun sansReponsePreteQuatreSecondesSuffisent() {
        ecoute.commencer()
        tours.last().partiel("rappeler Paul")
        tours.last().parle(true)
        passer(3_800)
        assertNull(dit)
        passer(1_200)
        assertEquals("rappeler Paul", dit)
    }

    @Test
    fun unResultatVideGardeLePartiel() {
        ecoute.commencer()
        tours.last().partiel("acheter du pain")
        tours.last().resultat("")
        assertEquals("acheter du pain", vue!!.mots)
    }

    @Test
    fun unTourPasseNeRepetePas() {
        ecoute.commencer()
        val premier = tours.last()
        premier.resultat("bonjour")
        premier.resultat("bonjour")
        premier.partiel("bonjour encore")
        assertEquals("bonjour", vue!!.mots)
    }

    @Test
    fun cEstNoteAttendLesDerniersMots() {
        ecoute.commencer()
        tours.last().partiel("sortir la")
        ecoute.valider()
        assertEquals(1, termine)
        tours.last().resultat("sortir la poubelle")
        assertEquals("sortir la poubelle", dit)
    }

    @Test
    fun cEstNoteNAttendPasSansFin() {
        ecoute.commencer()
        tours.last().partiel("sortir la poubelle")
        ecoute.valider()
        passer(2_000)
        assertEquals("sortir la poubelle", dit)
    }

    @Test
    fun annulerNeNoteRienMaisRendLesMots() {
        ecoute.commencer()
        tours.last().partiel("rien du tout")
        assertEquals("rien du tout", ecoute.annuler())
        assertNull(dit)
        assertNull(vue)
        assertEquals(1, ferme)
    }

    @Test
    fun sixSecondesSansUnMot() {
        ecoute.commencer()
        passer(6_200)
        assertEquals(Souci.RIEN, souci)
        assertNull(vue)
        assertFalse(ecoute.active)
    }

    @Test
    fun sansFrancaisSurLAppareilOnPasseAuServiceDuTelephone() {
        ecoute.commencer()
        tours.last().erreur(Souci.LANGUE)
        assertEquals(listOf(true, false), fabriques)
        assertTrue(ecoute.active)
    }

    @Test
    fun microRefuse() {
        ecoute.commencer()
        tours.last().erreur(Souci.PERMISSION)
        assertEquals(Souci.PERMISSION, souci)
        assertFalse(ecoute.active)
    }
}
