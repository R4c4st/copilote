package fr.rc4st.assistant.organisation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Messages inventés. */
class ColisTest {
    private val at = a("2027-03-10T10:00")

    private fun lu(texte: String, qui: String = "", appli: String = "SMS") = lireColis(texte, qui, appli, at, PARIS)!!

    private fun boite(vararg messages: Pair<String, Long>): List<Colis> {
        var l = emptyList<Colis>()
        messages.forEachIndexed { i, (t, quand) ->
            lireColis(t, "", "SMS", quand, PARIS)?.let { l = integrer(l, it, "sms", quand, "c$i").boite }
        }
        return l
    }

    @Test
    fun `chaque transporteur, son code, sa date et son lieu`() {
        val mr = lu("Mondial Relay : votre colis est disponible au Point Relais TABAC DES TILLEULS jusqu'au 18/03. Code de retrait : 483920")
        assertEquals(Statut.DISPO, mr.statut)
        assertEquals("Mondial Relay", mr.transporteur)
        assertEquals("483920", mr.code)
        assertEquals(jour("2027-03-18"), mr.limite)
        assertEquals("TABAC DES TILLEULS", mr.lieu)

        val cas = listOf(
            Triple("Chronopost", "Chronopost : votre colis vous attend au relais BOULANGERIE DU PARC. Code : 5521", "5521"),
            Triple("Colissimo", "Colissimo : colis disponible en bureau de poste, code retrait 778899", "778899"),
            Triple("InPost", "InPost : ton colis est arrivé dans le locker. Code d'ouverture 123 456", "123456"),
            Triple("Relais Colis", "Relais Colis : votre colis est à retirer. Code de retrait AB12CD", "AB12CD"),
            Triple("DPD", "DPD : votre colis a été livré au Pickup PRESSE CENTRALE, code 9012", "9012"),
            Triple("GLS", "GLS : votre colis est disponible au point relais. PIN : 3344", "3344"),
            Triple("UPS", "UPS : votre colis peut être retiré, code de retrait 6655", "6655"),
            Triple("DHL", "DHL : colis en attente de retrait, code 4455", "4455"),
        )
        for ((transporteur, texte, code) in cas) {
            val p = lu(texte)
            assertEquals(texte, Statut.DISPO, p.statut)
            assertEquals(texte, transporteur, p.transporteur)
            assertEquals(texte, code, p.code)
        }
        val amazon = lu("Votre colis Amazon est disponible dans l'Amazon Locker. Code de retrait 246810")
        assertEquals("Amazon", amazon.boutique)
        assertEquals("Locker", amazon.transporteur)
        assertEquals("Vinted", lu("Vinted Go : ton colis t'attend au locker").boutique)
    }

    @Test
    fun `dates limites, en mois, en jours, au passage de l'année`() {
        assertEquals(jour("2027-03-22"), lu("Votre colis DPD est disponible au relais jusqu'au lundi 22 mars").limite)
        assertEquals(jour("2027-03-15"), lu("Votre colis GLS est disponible, vous avez 5 jours pour le retirer").limite)
        val dec = lireColis("Colis UPS disponible, à retirer avant le 03/01", "", "SMS", a("2026-12-28T09:00"), PARIS)!!
        assertEquals(jour("2027-01-03"), dec.limite)
        assertNull(lu("Colis UPS disponible jusqu'au 31/02").limite)
    }

    @Test
    fun `statuts, pubs et codes qui n'en sont pas`() {
        assertEquals(Statut.ROUTE, lu("Votre colis Colissimo a été expédié et sera livré demain").statut)
        assertEquals(Statut.LIVRE, lu("Votre colis Chronopost a été livré dans votre boîte aux lettres").statut)
        assertEquals(Statut.RETIRE, lu("Votre colis Mondial Relay a bien été retiré, merci").statut)
        assertNull(lireColis("-20% sur la livraison Amazon ce week-end, profitez de nos offres", "", "SMS", at, PARIS))
        assertNull(lireColis("Tu passes prendre le pain ?", "", "SMS", at, PARIS))
        assertEquals("", lu("Colis DPD disponible au relais, 75001 code postal").code)
    }

    @Test
    fun `les relances ne font qu'une ligne, le code arrive ensuite`() {
        val l = boite(
            "Votre colis Vinted est disponible au locker GARE DU NORD" to at,
            "Mondial Relay : colis disponible au Locker GARE DU NORD, code de retrait 112233" to at + 60_000,
            "Mondial Relay : rappel, votre colis vous attend, code de retrait 112233" to at + 3 * 86_400_000L,
        )
        assertEquals(1, l.size)
        assertEquals("112233", l[0].code)
        assertEquals("Vinted", l[0].boutique)
        assertEquals("Mondial Relay", l[0].transporteur)
        assertEquals(3, l[0].messages)
    }

    @Test
    fun `le cas réel de quatre fiches et le statut seul`() {
        val h = 3_600_000L
        val l = listOf(
            Colis("c1", Statut.DISPO, transporteur = "Mondial Relay", code = "483920", lieu = "24/7 ELEPHANT BLEU VILLENEUVE CENTRE", premier = at - 9 * h, dernier = at - 9 * h),
            Colis("c2", Statut.ROUTE, boutique = "Vinted", premier = at - 6 * h, dernier = at - 6 * h),
            Colis("c3", Statut.ROUTE, boutique = "Vinted", premier = at - 4 * h, dernier = at - 4 * h),
            Colis("c4", Statut.DISPO, boutique = "Vinted", lieu = "LOCKER 24/7 ELEPHANT BLEU VILLENEUVE, AVENUE DES TILLEULS", premier = at - 3 * h, dernier = at - 3 * h),
        )
        val r = ranger(l, at, PARIS).single()
        assertEquals("483920", r.code)
        assertEquals("Vinted", r.boutique)
        val seul = lireColis("Le statut de ta commande a changé", "Vinted", "Vinted", at, PARIS)!!
        assertTrue(integrer(emptyList(), seul, "notif", at, "x").boite.isEmpty())
    }

    @Test
    fun `retiré ferme la ligne, les vieux sortent seuls`() {
        var l = boite("Mondial Relay : colis disponible au point relais, code 445566" to at)
        l = integrer(l, lu("Votre colis Mondial Relay a été récupéré avec succès"), "sms", at + 1000, "x").boite
        assertEquals(Statut.RETIRE, l.single().statut)
        assertTrue(ranger(l, at + 11 * 86_400_000L, PARIS).isEmpty())
        val sansDate = boite("Colis UPS disponible, code de retrait 6655" to at)
        assertEquals(Statut.EXPIRE, ranger(sansDate, at + 17 * 86_400_000L, PARIS).single().statut)
        assertTrue(chaud(Colis("y", Statut.DISPO, limite = jour("2027-03-11")), jour("2027-03-10")))
    }

    @Test
    fun `le code n'apparaît dans aucun journal`() {
        val c = boite("Colis UPS disponible, code de retrait 6655" to at).single()
        assertFalse("6655" in c.toString())
        assertFalse("6655" in lu("Colis UPS disponible, code de retrait 6655").toString())
    }
}
