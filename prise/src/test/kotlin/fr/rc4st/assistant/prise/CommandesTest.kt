package fr.rc4st.assistant.prise

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandesTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    // Un vendredi à 10 h 30.
    private val maintenant = a("2027-01-15T10:30")

    private fun reveil(phrase: String, attendu: String, depuis: Long = maintenant) =
        assertEquals(phrase, Commande.Reveil(a(attendu)), commandeHorloge(phrase, depuis, zone))

    private fun minuteur(phrase: String, secondes: Int, libelle: String = "") =
        assertEquals(phrase, Commande.Minuteur(secondes, libelle), commandeHorloge(phrase, maintenant, zone))

    @Test
    fun reveils() {
        reveil("Réveille-moi à 6h45", "2027-01-16T06:45")
        reveil("réveille moi à 7 heures demain", "2027-01-16T07:00")
        reveil("Réveil demain 7h", "2027-01-16T07:00")
        reveil("Mets un réveil à 11h", "2027-01-15T11:00")
        reveil("mets-moi un réveil pour 6h30 demain matin", "2027-01-16T06:30")
        reveil("Programme un réveil lundi à 7h15", "2027-01-18T07:15")
        reveil("réveil à 7", "2027-01-16T07:00")
        reveil("alarme à 6:10", "2027-01-16T06:10")
        reveil("réveil à midi", "2027-01-15T12:00")
        reveil("réveille-moi ce soir à 9h", "2027-01-15T21:00")
        reveil("réveil demain soir à 8h", "2027-01-16T20:00")
        reveil("réveille-moi dans 20 minutes", "2027-01-15T10:50")
        reveil("Réveil dans une heure et demie.", "2027-01-15T12:00")
        reveil("réveil le 20 janvier à 5h", "2027-01-20T05:00")
        reveil("réveil après-demain à 8h30, s'il te plaît", "2027-01-17T08:30")
        reveil("Réveille-moi à 7h moins le quart", "2027-01-16T06:45")
        reveil("réveil à minuit", "2027-01-16T00:00")
    }

    @Test
    fun `au changement d'heure l'instant suit la pendule`() {
        reveil("réveil demain à 7h", "2027-03-28T07:00", a("2027-03-27T22:00"))
        reveil("réveil demain à 7h", "2027-10-31T07:00", a("2027-10-30T22:00"))
    }

    @Test
    fun minuteurs() {
        minuteur("Mets un minuteur de 10 minutes", 600)
        minuteur("minuteur 1h30", 5400)
        minuteur("Minuteur 10 min", 600)
        minuteur("minuteur de dix minutes", 600)
        minuteur("lance un minuteur d'une heure", 3600)
        minuteur("minuterie 45 secondes", 45)
        minuteur("timer 3 mn", 180)
        minuteur("mets-moi un minuteur d'un quart d'heure", 900)
        minuteur("minuteur une demi-heure", 1800)
        minuteur("minuteur de 2 minutes 30", 150)
        minuteur("minuteur 1 heure et demie", 5400)
        minuteur("minuteur 12 minutes pour les pâtes", 720, "les pâtes")
        minuteur("compte à rebours de 5 minutes", 300)
    }

    @Test
    fun `une chose reste une chose`() {
        for (phrase in listOf(
            "Acheter un réveil", "Réveiller Camille à 7h", "Réveille Camille à 7h", "Réveil musculaire demain à 7h",
            "Rappelle-moi de mettre un réveil à 7h", "Réparer le réveil", "Réveille-moi", "Réveil demain",
            "Mets un minuteur", "Acheter un minuteur de 10 minutes", "Minuteur cassé à rapporter",
            "Appeler le garage demain à 14h", "Alarme incendie à tester lundi", "Réveillon le 31 décembre à 20h",
            "Minuteur 30 heures", "Réveil à 25h", "Réveil aujourd'hui à 7h",
        )) {
            assertNull(phrase, commandeHorloge(phrase, maintenant, zone))
        }
    }
}
