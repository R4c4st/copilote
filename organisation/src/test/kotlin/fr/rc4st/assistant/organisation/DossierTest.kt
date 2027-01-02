package fr.rc4st.assistant.organisation

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DossierTest {
    private val at = a("2027-03-10T14:00")
    private val cle = ByteArray(32) { it.toByte() }

    private fun plein(): Dossier {
        val o = Organisation(PARIS)
        o.ecrire(
            Geste.Ajouter(
                Tache(
                    "t1", "Appeler le \"garage\"", Categorie.RDV, Espace.PRO, jour = jour("2027-03-11"),
                    heure = java.time.LocalTime.of(9, 5), recurrence = Recurrence.MOIS, recue = true, note = "a\nb",
                ),
            ),
            at,
        )
        o.execute(o.planAgenda(emptySet(), at).first(), "77")
        o.recevoir(Message(Canal.SMS, "MondialR", "Colis disponible au relais TABAC DES TILLEULS. Code retrait 482913", at), at)
        return Dossier(
            o.etat.copy(
                ignorees = setOf("g:x"),
                pile = listOf(AVerifier("k", "p:zoe", "Voir Zoé", Espace.PERSO, at, false, AFaire("Voir Zoé", jour("2027-03-12"), null, "", 0.5))),
                effacements = listOf(Effacement("9", at)),
            ),
            Reglages(accepte = true, lecture = true, plafond = 12_000_000),
            listOf(Correspondant("Zoé Perrin", "0611223344", cochee = true, vu = at)),
            listOf(Message(Canal.WHATSAPP, "Zoé Perrin", "à jeudi", at, appli = "WhatsApp", envoye = true)),
            repris = true, comptes = mapOf("budget" to "2027-03 1 0 0"),
        )
    }

    @Test
    fun `tout revient, et rien ne se lit en clair`() {
        val fichier = File.createTempFile("org", "bin").apply { delete() }
        val coffret = Coffret(fichier, { cle })
        val d = plein()
        assertTrue(d.etat.colis.isNotEmpty())
        coffret.ecrire(d)
        assertEquals(d, coffret.lire())
        val brut = fichier.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("garage" in brut || "482913" in brut)
        // Une mauvaise clé ne rend jamais un dossier vide.
        assertTrue(runCatching { Coffret(fichier, { ByteArray(32) }).lire() }.exceptionOrNull() is DossierIllisible)
        fichier.delete()
    }

    @Test
    fun `les choses déjà notées passent une fois, avec leur événement`() {
        val quand = a("2027-03-12T10:30")
        val choses = listOf(Ancienne("u-1", "Rappeler Zoé", quand, at, reports = 2), Ancienne("u-2", "Du pain", null, at))
        val traces = listOf(AncienneTrace("u-1", "41"), AncienneTrace("u-3", "42"))
        val e = reprendre(Etat(), choses, traces, PARIS)
        assertEquals(2, e.taches.size)
        assertEquals(Categorie.APPEL, e.taches.getValue("u-1").categorie)
        assertEquals("41", e.traces.getValue("u-1").evenement)
        assertTrue(planAgenda(e.taches, e.traces, setOf("41"), emptyList(), at, PARIS).isEmpty())
        // Une seconde passe ne double rien et ne ressuscite rien.
        assertEquals(e, reprendre(e, choses, traces, PARIS))
    }

    @Test
    fun `reprendre une récurrence faite retire la suivante`() {
        val o = Organisation(PARIS)
        o.ecrire(Geste.Ajouter(Tache("t", "Poubelles", jour = jour("2027-03-10"), recurrence = Recurrence.SEMAINE)), at)
        o.ecrire(Geste.Fait("t"), at)
        assertEquals(2, o.etat.taches.size)
        o.ecrire(Geste.Rouvrir("t"), at)
        assertEquals(1, o.etat.taches.size)
        assertFalse(o.etat.taches.getValue("t").faite)
    }

    @Test
    fun `ce qu'il dicte n'est jamais fondu`() {
        val o = Organisation(PARIS)
        val t = Tache("", "Appeler le garage Dupont", jour = jour("2027-03-10"))
        val a = o.ecrire(Geste.Ajouter(t, fusion = false), at).ref
        val b = o.ecrire(Geste.Ajouter(t, fusion = false), at).ref
        assertTrue(a != b && o.etat.taches.size == 2)
    }
}
