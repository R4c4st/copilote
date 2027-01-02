package fr.rc4st.assistant.organisation

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TachesTest {
    private val at = a("2027-03-10T14:00") // un mercredi

    private fun t(titre: String, quand: String? = null, heure: String? = null, id: String = titre) =
        Tache(id, titre, jour = quand?.let(::jour), heure = heure?.let(LocalTime::parse))

    @Test
    fun `récurrences, le 31 reste le 31, le 29 février revient`() {
        assertEquals(Recurrence.SEMAINE, lireRecurrence("sortir les poubelles tous les mardis"))
        assertEquals(Recurrence.OUVRE, lireRecurrence("pointer en semaine"))
        val loyer = t("Loyer", "2027-01-31").copy(recurrence = Recurrence.MOIS)
        assertEquals(jour("2027-02-28"), prochaine(loyer, jour("2027-01-31")))
        val fevrier = loyer.copy(jour = jour("2027-02-28"), quantieme = 31)
        assertEquals(jour("2027-03-31"), prochaine(fevrier, jour("2027-02-28")))
        // Vendredi -> lundi ; en retard de plusieurs jours : jamais dans le passé.
        assertEquals(jour("2027-03-15"), prochaine(t("p", "2027-03-12").copy(recurrence = Recurrence.OUVRE), jour("2027-03-12")))
        assertEquals(jour("2027-03-10"), prochaine(t("p", "2027-03-01").copy(recurrence = Recurrence.JOUR), jour("2027-03-10")))
        assertEquals(jour("2032-02-29"), prochaine(t("n", "2028-02-29").copy(recurrence = Recurrence.AN), jour("2031-03-01")))
    }

    @Test
    fun `les moments, autour de minuit`() {
        fun m(x: Tache, quand: Long = at) = moment(x, quand, PARIS)
        assertEquals(Moment.MAINTENANT, m(t("retard", "2027-03-09")))
        assertEquals(Moment.AUJOURDHUI, m(t("sans heure", "2027-03-10")))
        assertEquals(Moment.SOIR, m(t("soir", "2027-03-10", "19:00")))
        assertEquals(Moment.DEMAIN, m(t("d", "2027-03-11")))
        assertEquals(Moment.PLUS_LOIN, m(t("loin", "2027-03-17")))
        val minuit = t("d", "2027-03-11", "00:10")
        assertEquals(Moment.DEMAIN, m(minuit, a("2027-03-10T23:59")))
        assertEquals(Moment.MATIN, m(minuit, a("2027-03-11T00:00")))
        assertEquals(Moment.CONFIE, m(t("c").copy(pour = "Alex")))
    }

    @Test
    fun `reports`() {
        assertEquals(LocalTime.of(0, 0), reporter(t("x"), Report.DANS_UNE_HEURE, a("2027-03-10T23:10"), PARIS).heure)
        assertEquals(jour("2027-03-11"), reporter(t("x"), Report.DANS_UNE_HEURE, a("2027-03-10T23:10"), PARIS).jour)
        assertEquals(jour("2027-03-15"), reporter(t("x"), Report.LUNDI, at, PARIS).jour)
        assertEquals(false, Report.CET_APRES_MIDI in reports(at, PARIS))
    }

    @Test
    fun `le souple dépassé glisse, le rendez-vous reste`() {
        val rdv = t("Dentiste", "2027-03-10", "14:00").copy(categorie = Categorie.RDV)
        val souple = t("Devis", "2027-03-10", "11:00")
        val r = glisser(listOf(rdv, souple), emptyList(), at, PARIS).single()
        assertEquals("Devis", r.id)
        assertEquals(LocalTime.of(15, 5), r.heure)
        assertEquals(LocalTime.of(11, 0), r.glisseDe)
        assertEquals(emptyList<Tache>(), glisser(listOf(souple), emptyList(), a("2027-03-10T21:00"), PARIS))
    }

    @Test
    fun `imprévu jusqu'à 17 h`() {
        val souple = t("Devis", "2027-03-10", "15:00")
        val urgent = t("Banque", "2027-03-10", "16:00").copy(urgence = 3)
        val r = imprevu(a("2027-03-10T17:00"), listOf(souple, urgent), emptyList(), at, PARIS)
        assertEquals(LocalTime.of(17, 5), r.decalees.single().heure)
        assertEquals("Banque", r.restent.single().id)
    }

    @Test
    fun `retour du technicien`() {
        val c = t("Caméras dépôt", "2027-03-10", "15:00").copy(pour = "Alex")
        assertEquals(a("2027-03-10T17:00"), rappelDeSuivi(c, at, PARIS))
        assertEquals(a("2027-03-10T15:00"), rappelDeSuivi(c.copy(titre = "Appeler Alex"), at, PARIS))
        assertNull(rappelDeSuivi(c.copy(pour = "?"), at, PARIS))
    }

    @Test
    fun `doublons sûrs, probables, absents`() {
        fun x(titre: String, id: String, heure: String? = null) = t(titre, "2027-03-12", heure, id)
        assertEquals(Ressemblance.SURE, ressemblance(x("Anniversaire de Zoé chez Mamie", "1"), x("Répondre invitation anniversaire Zoé", "2")))
        assertEquals(Ressemblance.PROBABLE, ressemblance(x("Réunion Dupont", "1"), x("Préparer devis Dupont", "2")))
        assertEquals(Ressemblance.AUCUNE, ressemblance(x("Réunion Dupont", "1", "09:00"), x("Réunion Dupont", "2", "15:00")))
    }
}
