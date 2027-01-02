package fr.rc4st.assistant.modeles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitreCourtTest {
    @Test
    fun `une réservation entière tient en une ligne, sans date ni numéro`() {
        val brut = "Golf de Pont-Vert - Golf de Pont-Vert - 16/01/2027 - 18 trous - 06 12 34 56 78\n" +
            "Joueurs : Camille Exemple, Noé Exemple\nTél. +33 6 12 34 56 78"
        assertEquals("Golf de Pont-Vert - 18 trous", titreCourt(brut))
        assertEquals("Dîner", titreCourt("Dîner le samedi 16 janvier 2027"))
        assertEquals("RES-48213 TEE1 18T", titreCourt("RES-48213 TEE1 18T"))
        assertEquals("Golf avec Camille", titreCourt("Golf avec Camille"))
        assertTrue(titreCourt("x".repeat(200)).length <= TITRE_COURT)
        for (n in listOf("0612345678", "06.12.34.56.78", "+33612345678", "0033 6 12 34 56 78")) {
            assertFalse(n, "12" in titreCourt("Appeler $n"))
            assertFalse(n, "12" in sansTelephone("Salle $n"))
        }
    }
}
