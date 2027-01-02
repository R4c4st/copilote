package fr.rc4st.assistant

import fr.rc4st.assistant.ecoute.Auditeur
import fr.rc4st.assistant.ecoute.Ecoute
import fr.rc4st.assistant.ecoute.Reconnaisseur
import fr.rc4st.assistant.ecoute.Souci
import fr.rc4st.assistant.ecoute.VueEcoute
import fr.rc4st.assistant.modeles.Anticipation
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

    /**
     * L'écoute et la demande anticipée ensemble, comme dans l'application, avec un Claude qui répond en 1,5 s.
     * Rend le temps entre le dernier mot et la fin de l'écoute, et les textes demandés.
     */
    private fun chronologie(partiels: List<Pair<Long, String>>, final: String): Pair<Long, List<String>> {
        var t = 0L
        var tour: Auditeur? = null
        var finie: Long? = null
        val demandes = mutableListOf<String>()
        val avance = Anticipation<Long>({ demandes += it; t }, {})
        fun prete(mots: String) = avance.pour(mots)?.let { t - it >= 1_500 } == true
        val e = Ecoute(
            fabrique = {
                object : Reconnaisseur {
                    override fun ecouter(auditeur: Auditeur) {
                        tour = auditeur
                    }

                    override fun terminer() {}

                    override fun fermer() {}
                }
            },
            horloge = { t },
            surAppareil = true,
            change = { v -> if (v != null && !v.analyse) avance.entendre(v.mots, t) },
            niveau = {},
            fini = { texte ->
                assertTrue("une demande doit être en route", avance.conclure(texte) != null)
                finie = t
            },
            echec = {},
            comprise = ::prete,
            coupee = { mots -> if (prete(mots)) false else null },
            attendue = { mots -> avance.pour(mots) != null },
        )
        e.commencer()
        val dernier = partiels.last().first
        while (finie == null && t < dernier + 10_000) {
            partiels.firstOrNull { it.first == t }?.let { tour!!.partiel(it.second) }
            // Android rend son texte final 1,9 s après la parole, un peu différent du partiel.
            if (t == dernier + 1_900) tour!!.resultat(final)
            e.battre()
            t += 100
        }
        return finie!! - dernier to demandes
    }

    @Test
    fun phraseCourteMoinsDeDeuxSecondesEtDemie() {
        val (delai, demandes) = chronologie(
            listOf(100L to "rendez-vous", 700L to "rendez-vous golf", 1_300L to "rendez-vous golf à 11h30"),
            "Rendez-vous golf à 11 h 30.",
        )
        assertTrue("$delai ms", delai < 2_500)
        // Une par pause ; le texte final d'Android, un peu différent, n'en relance aucune.
        assertEquals(3, demandes.size)
        assertEquals("rendez-vous golf à 11h30", demandes.last())
    }

    @Test
    fun phraseLongueAvecPausesDeuxSecondesEtDemieAuPlus() {
        val mots = "demain je pars tôt puis je passe chercher Camille et ensuite le golf".split(' ')
        // Des pauses de 0,8 s : les quatre demandes vives sont prises avant la fin.
        val partiels = (1..6).map { i -> (100L + (i - 1) * 800L) to mots.take(i * 2).joinToString(" ") }
        val (delai, demandes) = chronologie(partiels, partiels.last().second + ".")
        assertTrue("$delai ms", delai <= 2_500)
        assertEquals(5, demandes.size)
        assertEquals(partiels.last().second, demandes.last())
    }
}
