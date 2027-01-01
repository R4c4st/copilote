package fr.rc4st.assistant

import fr.rc4st.assistant.prise.Rappel
import fr.rc4st.assistant.rappels.Afficheur
import fr.rc4st.assistant.rappels.Alarmes
import fr.rc4st.assistant.rappels.Inscription
import fr.rc4st.assistant.rappels.Planificateur
import fr.rc4st.assistant.rappels.Registre
import fr.rc4st.assistant.rappels.demainMemeHeure
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanificateurTest {
    private val posees = mutableListOf<Long>()
    private val actives = mutableSetOf<Long>()
    private var inscriptions = emptyMap<String, Inscription>()
    private val montres = mutableListOf<List<String>>()

    private val plan = Planificateur(
        object : Alarmes {
            override fun poser(alarme: Long) {
                posees += alarme
                actives += alarme
            }

            override fun annuler(alarme: Long) {
                actives -= alarme
            }
        },
        object : Registre {
            override fun lire() = inscriptions

            override fun ecrire(inscriptions: Map<String, Inscription>) {
                this@PlanificateurTest.inscriptions = inscriptions
            }
        },
        object : Afficheur {
            override fun montrer(rappels: List<Rappel>) {
                montres += rappels.map { it.id }
            }
        },
    )

    private val minute = 60_000L
    private val t = 1_800_000_000_000L
    private fun r(id: String, dans: Long) = Rappel(id, id, t + dans * minute)

    @Test
    fun `groupe les rappels proches`() {
        plan.replanifier(t, listOf(r("c", 16), r("a", 10), r("b", 14)))
        assertEquals(setOf(t + 10 * minute, t + 16 * minute), actives)
        plan.sonner(t + 10 * minute, listOf(r("a", 10), r("b", 14), r("c", 16)))
        assertEquals(listOf(listOf("a", "b")), montres)
    }

    @Test
    fun `replanifier ne double rien, même après une sonnerie groupée`() {
        val rappels = listOf(r("a", 10), r("b", 14))
        plan.replanifier(t, rappels)
        plan.replanifier(t, rappels)
        assertEquals(1, actives.size)
        plan.sonner(t + 10 * minute, rappels)
        actives.clear()
        // « b » n'est pas encore à son heure, mais il a déjà été montré.
        plan.replanifier(t + 11 * minute, rappels)
        assertTrue(actives.isEmpty())
        plan.sonner(t + 10 * minute, rappels)
        assertEquals(1, montres.size)
    }

    @Test
    fun `fait ou oublié retire l'alarme`() {
        plan.replanifier(t, listOf(r("a", 10)))
        plan.replanifier(t, emptyList())
        assertTrue(actives.isEmpty())
        assertTrue(inscriptions.isEmpty())
    }

    @Test
    fun `reporté déplace l'alarme et peut resonner`() {
        plan.replanifier(t, listOf(r("a", 10)))
        plan.sonner(t + 10 * minute, listOf(r("a", 10)))
        plan.replanifier(t + 11 * minute, listOf(r("a", 71)))
        assertEquals(setOf(t + 71 * minute), actives.filter { it > t + 11 * minute }.toSet())
    }

    @Test
    fun `manqué montré une seule fois`() {
        plan.replanifier(t, listOf(r("a", 10)))
        plan.replanifier(t + 60 * minute, listOf(r("a", 10)))
        plan.replanifier(t + 61 * minute, listOf(r("a", 10)))
        assertEquals(listOf(listOf("a")), montres)
    }

    @Test
    fun `manqué en groupe ne resonne pas`() {
        val rappels = listOf(r("a", 10), r("b", 14))
        plan.replanifier(t, rappels)
        actives.clear()
        plan.replanifier(t + 11 * minute, rappels)
        plan.replanifier(t + 12 * minute, rappels)
        assertEquals(listOf(listOf("a", "b")), montres)
        assertTrue(actives.isEmpty())
    }

    @Test
    fun `une chose passée jamais programmée ne sonne pas`() {
        plan.replanifier(t, listOf(r("a", -10)))
        assertTrue(montres.isEmpty())
        assertTrue(actives.isEmpty())
    }

    @Test
    fun `demain garde l'heure, même au changement d'heure`() {
        val zone = ZoneId.of("Europe/Paris")
        val prevue = ZonedDateTime.of(2027, 3, 27, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            ZonedDateTime.of(2027, 3, 28, 9, 0, 0, 0, zone).toInstant().toEpochMilli(),
            demainMemeHeure(prevue, prevue + minute, zone),
        )
    }
}
