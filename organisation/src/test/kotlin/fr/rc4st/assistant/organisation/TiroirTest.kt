package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TiroirTest {
    @Test
    fun `quatre chiffres dits en lettres sont masqués`() {
        assertEquals("le portail c'est [code]", nettoyerAvantEnvoi("le portail c'est quatre cinq deux un"))
        assertEquals("[code] voilà", nettoyerAvantEnvoi("Quatre, cinq, deux, un voilà"))
        assertEquals("on est deux ou trois, à neuf heures", nettoyerAvantEnvoi("on est deux ou trois, à neuf heures"))
    }

    private val zone = ZoneId.of("Europe/Paris")
    private val jour = LocalDate.of(2027, 3, 10)
    private fun a(h: Int, j: LocalDate = jour) = j.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()

    private val etat = Etat(
        taches = listOf(
            Tache("1", "Envoyer le devis", espace = Espace.PRO, jour = jour, heure = LocalTime.of(16, 0), urgence = 3),
            Tache("2", "Rappeler Nadia", Categorie.APPEL, jour = jour.plusDays(1)),
            Tache("3", "Payer la facture", jour = jour, faiteLe = a(9)),
            Tache("4", "Lâchée", jour = jour, faiteLe = a(9), abandonnee = true),
        ).associateBy { it.id },
        effacements = listOf(Effacement("parti", a(10))),
    )

    @Test
    fun `groupes, filtre et compte du jour`() {
        val v = tiroir(
            etat,
            listOf(
                RdvLu("e1", "Réunion", a(14), a(15)),
                RdvLu("passe", "Fini", a(8), a(9)),
                RdvLu("parti", "Retiré", a(17), a(18)),
            ),
            a(10), zone,
        )
        assertEquals(1, v.faites)
        assertEquals(listOf("Envoyer le devis", "Réunion", "Rappeler Nadia"), v.lignes.map { it.titre })
        assertEquals("Demain", v.groupes(Filtre.JOUR).last().first)
        assertEquals("appel", v.lignes.last().detail)
        assertEquals(listOf("Envoyer le devis", "Réunion"), v.lignes(Filtre.PRO).map { it.titre })
        assertTrue(v.lignes(Filtre.PERSO).none { it.titre == "Envoyer le devis" })
    }
}
