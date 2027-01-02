package fr.rc4st.assistant.organisation

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgendaTest {
    private val at = a("2027-03-10T10:00")

    private fun Organisation.passe(presents: MutableSet<String>, quand: Long = at): List<Operation> =
        planAgenda(presents, quand).also { ops ->
            ops.forEachIndexed { i, op ->
                if (op is Operation.Creer) presents += "e${presents.size}$i"
                if (op is Operation.Supprimer) presents -= op.evenement
                execute(op, presents.lastOrNull().orEmpty())
            }
        }

    @Test
    fun `créée, déplacée, retirée quand c'est fait, recréée si on annule`() {
        val o = Organisation(PARIS)
        val la = mutableSetOf<String>()
        o.ecrire(Geste.Ajouter(Tache("t", "Devis", jour = jour("2027-03-11"), heure = LocalTime.of(9, 0))), at)
        val creer = o.passe(la).single() as Operation.Creer
        assertEquals(30 * 60_000L, creer.fiche.fin!! - creer.fiche.debut!!)
        assertTrue(o.passe(la).isEmpty())
        o.ecrire(Geste.Reporter("t", Report.DEMAIN_APRES_MIDI), at)
        assertTrue(o.passe(la).single() is Operation.Deplacer)
        val fait = o.ecrire(Geste.Fait("t"), at)
        assertTrue(o.passe(la).single() is Operation.Supprimer)
        o.annuler(fait.annulation!!, at)
        assertTrue(o.passe(la).single() is Operation.Creer)
    }

    @Test
    fun `sans heure rien, sauf rendez-vous en journée entière`() {
        val o = Organisation(PARIS)
        o.ecrire(Geste.Ajouter(Tache("a", "Ranger le garage", jour = jour("2027-03-11"))), at)
        o.ecrire(Geste.Ajouter(Tache("b", "Salon pro", Categorie.RDV, jour = jour("2027-03-20"))), at)
        val op = o.planAgenda(emptySet(), at).single() as Operation.Creer
        assertEquals("b", op.tache)
        assertEquals(null, op.fiche.debut)
    }

    @Test
    fun `l'heure sautée au printemps est repoussée d'une heure`() {
        val t = Tache("t", "Nuit", jour = jour("2027-03-28"), heure = LocalTime.of(2, 30))
        assertEquals(a("2027-03-28T03:30"), fiche(t, PARIS).debut)
        val tard = Tache("u", "Tard", jour = jour("2027-03-10"), heure = LocalTime.of(23, 45))
        assertEquals(a("2027-03-11T00:15"), fiche(tard, PARIS).fin)
    }

    @Test
    fun `un événement étranger se confirme, et s'annule quelques secondes`() {
        val o = Organisation(PARIS)
        assertTrue(o.ecrire(Geste.SupprimerRendezVous("x"), at).aConfirmer)
        val r = o.ecrire(Geste.SupprimerRendezVous("x", true), at)
        assertTrue(o.planAgenda(emptySet(), at).isEmpty())
        assertTrue(o.annuler(r.annulation!!, at + 3000))
        assertTrue(o.planAgenda(emptySet(), at + 60_000).isEmpty())
        val s = o.ecrire(Geste.SupprimerRendezVous("x", true), at)
        assertEquals(Operation.Supprimer("x", null), o.planAgenda(emptySet(), at + 7000).single())
        assertEquals(false, o.annuler(s.annulation!!, at + 7000))
    }
}
