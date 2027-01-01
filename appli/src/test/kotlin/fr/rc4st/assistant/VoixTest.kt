package fr.rc4st.assistant

import fr.rc4st.assistant.prise.Supposition
import fr.rc4st.assistant.voix.Son
import fr.rc4st.assistant.voix.Sortie
import fr.rc4st.assistant.voix.Suivi
import fr.rc4st.assistant.voix.Synthese
import fr.rc4st.assistant.voix.Voix
import fr.rc4st.assistant.voix.VueVoix
import fr.rc4st.assistant.voix.phraseArrivee
import fr.rc4st.assistant.voix.phraseNotee
import fr.rc4st.assistant.voix.sortie
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoixTest {
    private class Fausse : Synthese {
        val dits = mutableListOf<String>()
        var tues = 0
        lateinit var suivi: Suivi

        override fun dire(texte: String, suivi: Suivi) {
            dits += texte
            this.suivi = suivi
        }

        override fun taire() {
            tues++
        }
    }

    private var heure = 0L
    private val file = mutableListOf<Pair<Long, () -> Unit>>()
    private val synthese = Fausse()
    private val vues = mutableListOf<VueVoix?>()
    private var impulsions = 0
    private var replis = 0
    private val voix = Voix(
        synthese,
        { ms, acte ->
            val attente = (heure + ms) to acte
            file += attente
            val renoncer: () -> Unit = { file.remove(attente) }
            renoncer
        },
        { vues += it },
        { impulsions++ },
    )
    private val vue get() = vues.lastOrNull()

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

    private fun dire(sortie: Sortie) = voix.dire("C'est noté. Appeler Paul.", sortie) { replis++ }

    @Test
    fun leSonDecide() {
        val actif = Son(sonnerie = true, volume = 5, lecteurEcran = false)
        assertEquals(Sortie.VOIX, sortie(true, actif))
        assertEquals(Sortie.TEXTE, sortie(true, actif.copy(sonnerie = false)))
        assertEquals(Sortie.TEXTE, sortie(true, actif.copy(volume = 0)))
        assertEquals(Sortie.TEXTE, sortie(false, actif))
        assertEquals(Sortie.LECTEUR, sortie(true, actif.copy(lecteurEcran = true)))
        assertEquals(Sortie.LECTEUR, sortie(false, actif.copy(sonnerie = false, lecteurEcran = true)))
    }

    @Test
    fun sonActifElleParleEtRienNeSEcrit() {
        dire(Sortie.VOIX)
        synthese.suivi.commence()
        synthese.suivi.mot()
        assertEquals(listOf("C'est noté. Appeler Paul."), synthese.dits)
        assertEquals(1, impulsions)
        assertTrue(vue!!.enCours)
        passer(20_000)
        synthese.suivi.fini()
        assertNull(vue)
        assertTrue(vues.filterNotNull().none { it.ecrit })
        assertEquals(0, replis)
    }

    @Test
    fun sonCoupeLesMotsUnAUnPuisPlusRien() {
        dire(Sortie.TEXTE)
        assertTrue(synthese.dits.isEmpty())
        passer(60)
        assertEquals(1, vue!!.vus)
        passer(210)
        assertEquals(2, vue!!.vus)
        // Quatre mots : le dernier à 690 ms.
        passer(420)
        assertEquals(4, vue!!.vus)
        passer(3_199)
        assertEquals(4, vue!!.vus)
        assertTrue(!vue!!.enCours)
        passer(1)
        assertNull(vue)
    }

    @Test
    fun pasDeVoixOnEcrit() {
        dire(Sortie.VOIX)
        synthese.suivi.echec()
        assertEquals(1, replis)
        assertTrue(vue!!.ecrit)
    }

    @Test
    fun uneVoixQuiNePartPasLaisseLaPlaceAuTexte() {
        dire(Sortie.VOIX)
        passer(5_000)
        assertEquals(1, replis)
        assertTrue(vue!!.ecrit)
    }

    @Test
    fun unePanneEnCoursDeRouteNEcritRien() {
        dire(Sortie.VOIX)
        synthese.suivi.commence()
        synthese.suivi.echec()
        assertNull(vue)
        assertEquals(0, replis)
    }

    @Test
    fun seTaireOublieTout() {
        dire(Sortie.VOIX)
        val suivi = synthese.suivi
        voix.taire()
        assertNull(vue)
        assertEquals(1, synthese.tues)
        suivi.echec()
        passer(60_000)
        assertNull(vue)
        assertEquals(0, replis)
    }

    @Test
    fun avecUnLecteurDEcranLeTexteEntier() {
        dire(Sortie.LECTEUR)
        assertEquals(4, vue!!.vus)
        assertTrue(vue!!.ecrit && !vue!!.enCours)
        assertTrue(synthese.dits.isEmpty())
    }

    @Test
    fun lesPhrases() {
        val zone = ZoneId.of("Europe/Paris")
        fun a(jour: Int, h: Int) = LocalDateTime.of(2027, 1, jour, h, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("C'est noté. Appeler le garage, demain à 14 h.", phraseNotee("Appeler le garage", a(16, 14), a(15, 10), zone))
        assertEquals("C'est noté. Choisir un cadeau.", phraseNotee("Choisir un cadeau", null, a(15, 10), zone))
        assertEquals(
            "C'est noté. Arroser, aujourd'hui à 19 h. Heure supposée.",
            phraseNotee("Arroser", a(15, 19), a(15, 10), zone, setOf(Supposition.HEURE_SUPPOSEE)),
        )
        assertEquals("Sortir les poubelles.", phraseArrivee("Sortir les poubelles", false))
        // Le contenu d'un message ne se dit jamais.
        assertEquals("Répondre à Camille.", phraseArrivee("Répondre à Camille : le code est 1234", true))
        assertEquals("Une chose notée depuis un message est prévue maintenant.", phraseArrivee("le code est 1234", true))
    }
}
