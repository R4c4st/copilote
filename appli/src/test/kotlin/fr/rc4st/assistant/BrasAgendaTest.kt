package fr.rc4st.assistant

import fr.rc4st.assistant.executeurs.AgendaDuTelephone
import fr.rc4st.assistant.executeurs.Entree
import fr.rc4st.assistant.executeurs.Genre
import fr.rc4st.assistant.executeurs.Panne
import fr.rc4st.assistant.executeurs.ServiceAgenda
import fr.rc4st.assistant.organisation.BrasAgenda
import fr.rc4st.assistant.organisation.Categorie
import fr.rc4st.assistant.organisation.Geste
import fr.rc4st.assistant.organisation.Organisation
import fr.rc4st.assistant.organisation.Tache
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class Agendas : ServiceAgenda {
    val entrees = LinkedHashMap<String, Entree>()
    private var n = 0
    var tombe = false

    fun poser(titre: String, debut: Long, chose: String? = null): String {
        val id = "e${++n}"
        entrees[id] = Entree(id, "a", titre, debut, debut + 3_600_000, chose)
        return id
    }

    override fun agendas() = listOf(AgendaDuTelephone("a", "Perso", "moi", true))
    override fun marquees() = entrees.values.filter { it.chose != null }
    override fun lire(id: String) = entrees[id]
    override fun parSynchro(synchro: String): Entree? = null
    override fun debutantA(debut: Long) = entrees.values.filter { it.debut == debut }
    override fun entre(de: Long, a: Long) = entrees.values.filter { it.debut in de..a }
    override fun creer(agenda: String, titre: String, debut: Long, fin: Long, chose: String) = poser(titre, debut, chose)
    override fun deplacer(id: String, debut: Long, fin: Long) {
        entrees[id] = (entrees[id] ?: throw Panne(Genre.INTROUVABLE)).copy(debut = debut, fin = fin)
    }
    override fun effacer(id: String) {
        if (entrees.remove(id) == null) throw Panne(Genre.INTROUVABLE)
    }
    override fun decrire(id: String, titre: String, lieu: String) {
        entrees[id] = entrees.getValue(id).copy(titre = titre)
    }
}

class BrasAgendaTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private val at = a("2027-03-10T08:00")
    private val agenda = Agendas()
    private val bras = BrasAgenda(agenda)
    private val org = Organisation(zone)

    private fun noter(id: String, titre: String, heure: Int = 15) = org.ecrire(
        Geste.Ajouter(
            Tache(id, titre, Categorie.RDV, jour = LocalDate.parse("2027-03-11"), heure = LocalTime.of(heure, 0)),
            fusion = false,
        ),
        at,
    )

    private fun passe() = bras.synchroniser(org, "a", at, at, true) {}

    @Test
    fun `créée, déplacée, retirée une fois faite, sans toucher au reste`() {
        val autre = agenda.poser("Dentiste", a("2027-03-11T09:00"))
        noter("t", "Voir le toit")
        passe()
        assertEquals(2, agenda.entrees.size)
        assertEquals(0, passe())
        val t = org.etat.taches.getValue("t")
        org.ecrire(Geste.Modifier(t.copy(heure = LocalTime.of(17, 0))), at)
        passe()
        assertTrue(agenda.entrees.values.any { it.chose == "t" && it.debut == a("2027-03-11T17:00") })
        org.ecrire(Geste.Fait("t"), at)
        passe()
        assertEquals(listOf(autre), agenda.entrees.keys.toList())
    }

    @Test
    fun `après un plantage, la marque évite le doublon`() {
        noter("t", "Voir le toit")
        agenda.poser("Voir le toit", a("2027-03-11T15:00"), "t")
        passe()
        assertEquals(1, agenda.entrees.size)
        assertEquals(agenda.entrees.keys.single(), org.etat.traces.getValue("t").evenement)
    }

    @Test
    fun `un événement reçu qui dit pareil suffit, et ne part pas avec la tâche`() {
        val recu = agenda.poser("Toit avec Marc", a("2027-03-11T15:00"))
        noter("t", "Voir le toit")
        passe()
        org.ecrire(Geste.Supprimer("t"), at)
        passe()
        assertEquals(listOf(recu), agenda.entrees.keys.toList())
    }

    @Test
    fun `un étranger ne part qu'après confirmation et délai`() {
        val autre = agenda.poser("Dentiste", a("2027-03-11T09:00"))
        assertTrue(org.ecrire(Geste.SupprimerRendezVous(autre), at).aConfirmer)
        org.ecrire(Geste.SupprimerRendezVous(autre, confirme = true), at)
        passe()
        assertEquals(1, agenda.entrees.size)
        bras.synchroniser(org, "a", at, at + 7_000, true) {}
        assertTrue(agenda.entrees.isEmpty())
    }

    @Test
    fun `débrancher en retirant n'efface que les nôtres`() {
        val autre = agenda.poser("Dentiste", a("2027-03-11T09:00"))
        noter("t", "Voir le toit")
        passe()
        bras.retirerTout(org) {}
        assertEquals(listOf(autre), agenda.entrees.keys.toList())
        assertTrue(org.etat.traces.isEmpty())
    }
}
