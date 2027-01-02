package fr.rc4st.assistant.organisation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvoiTest {
    private val at = a("2027-03-10T14:00")
    private val gens = listOf(Personne("Julie Martin", "06 11 22 33 44", cochee = true), Personne("Marc Petit"))
    private val oui = ReglageEnvoi(actif = true)

    private fun sms(qui: String, texte: String, numero: String = "", groupe: Boolean = false) =
        Message(Canal.SMS, qui, texte, at, numero, groupe = groupe)

    @Test
    fun `seules les personnes et groupes cochés, jamais deux fois`() {
        val messages = listOf(
            sms("Julie Martin", "Dîner jeudi ?"),
            sms("Julie Durand", "Salut"),
            sms("Marc Petit", "Devis ?"),
            sms("Copains", "Foot ?", groupe = true),
            sms("", "Je passe à 8h", "+33611223344"),
        )
        val fils = quiPeutPartir(messages, gens, oui, emptySet(), emptyList(), PARIS)
        assertEquals(listOf("Julie Martin"), fils.map { it.nom })
        assertEquals(2, fils.single().lignes.size)
        val partis = fils.single().lignes.map { it.cle }.toSet()
        assertTrue(quiPeutPartir(messages, gens, oui, partis, emptyList(), PARIS).isEmpty())
        assertEquals(2, quiPeutPartir(messages, gens, oui.copy(groupes = setOf("Copains")), emptySet(), emptyList(), PARIS).size)
    }

    @Test
    fun `coupé ou plafond atteint, rien ne part`() {
        val m = listOf(sms("Julie Martin", "Dîner jeudi ?"))
        for (r in listOf(ReglageEnvoi(), oui.copy(plafondAtteint = true))) {
            assertTrue(quiPeutPartir(m, gens, r, emptySet(), emptyList(), PARIS).isEmpty())
        }
    }

    @Test
    fun `parti une fois, ignoré ou trop vieux, ne repart pas`() {
        val o = Organisation(PARIS, personnes = gens)
        val m = listOf(sms("Julie Martin", "Dîner jeudi ?"))
        val fils = o.aEnvoyer(m, emptyList(), "", oui, at)
        o.partis(fils, at)
        assertTrue(o.aEnvoyer(m, emptyList(), "", oui, at + 1000).isEmpty())
        assertTrue(o.aEnvoyer(listOf(sms("Julie Martin", "Autre")), emptyList(), "", oui, at + 4 * 86_400_000L).isEmpty())
        o.ignorer("p:julie martin", true)
        assertTrue(o.aEnvoyer(listOf(sms("Julie Martin", "Autre")), emptyList(), "", oui, at).isEmpty())
    }

    @Test
    fun `les mails automatiques restent`() {
        fun mail(id: String, de: String, entetes: Map<String, String> = emptyMap(), a: String = "Moi <m.oi@gmail.com>") =
            Mail(id, de, a, "Devis", "Bonjour, vous passez mardi ?\nLe lun. 8 mars, Moi a écrit :\n> avant", at, entetes)
        val mails = listOf(
            mail("1", "Paul <paul@example.com>"),
            mail("2", "Boutique <no-reply@shop.example>"),
            mail("3", "Lettre <paul@example.com>", mapOf("List-Unsubscribe" to "<x>")),
            mail("4", "Paul <paul@example.com>", a = "autre@example.com"),
            mail("5", "Robot <paul@example.com>", mapOf("Auto-Submitted" to "auto-generated")),
        )
        val fils = mailsAEnvoyer(mails, "moi@gmail.com", oui, emptySet(), emptyList())
        assertEquals(1, fils.size)
        assertFalse("avant" in fils[0].lignes[0].texte)
        assertTrue(mailsAEnvoyer(mails, "moi@gmail.com", oui, setOf(fils[0].lignes[0].cle), emptyList()).isEmpty())
    }

    @Test
    fun `codes, accès de la maison et banque retirés`() {
        val cas = mapOf(
            "Ton colis est au locker, code de retrait 483 920" to "483",
            "Votre code de vérification est 904512" to "904512",
            "G-482913 est votre code de connexion" to "482913",
            "Le digicode c'est 45A12" to "45A12",
            "Portail : #4521*" to "4521",
            "Alarme 7788 avant de monter" to "7788",
            "Tape 45A12 en arrivant" to "45A12",
            "Utilisez 482913 pour valider" to "482913",
            "La clé est sous le pot bleu." to "pot bleu",
            "Wifi : maisonbleue2027" to "maisonbleue",
            "IBAN FR76 3000 6000 0112 3456 7890 189" to "3000",
            "Suis ici https://exemple.test/x?t=abc123" to "abc123",
        )
        for ((texte, secret) in cas) {
            val s = nettoyerAvantEnvoi(texte)
            assertFalse("$texte -> $s", secret in s)
        }
        assertFalse("483920" in nettoyerAvantEnvoi("prends le 48 39 20 en passant", listOf("483920")).replace(" ", ""))
        assertEquals("On se voit à 14h30 le 12 mars ?", nettoyerAvantEnvoi("On se voit à 14h30 le 12 mars ?"))
    }

    private val reponse = """Voici : {"c":[
      {"id":"A","attend":true,"repondu":false,"confiance":0.9,"raison":"question","faire":[{"titre":"Dîner avec Julie","date":"2027-03-11","heure":"20:00","lieu":null,"sur":0.95},{"titre":"Apporter le vin","date":"bientôt","sur":0.5}],"espace":"perso"},
      {"id":"B","attend":"oui","repondu":false},
      {"id":"Z","attend":true,"repondu":false,"confiance":1}
    ]}"""

    @Test
    fun `lecture stricte de la réponse`() {
        val l = lireAvis(reponse, setOf("A", "B"))!!
        assertEquals(listOf("A"), l.map { it.id })
        assertNull(l[0].faire[1].jour)
        assertNull(lireAvis("désolé", setOf("A")))
        assertNull(lireAvis("{\"x\":1}", setOf("A")))
        assertNull(lireAvis("{\"c\":[{", setOf("A")))
    }

    @Test
    fun `les avis deviennent rendez-vous, réponse et pile à vérifier`() {
        val o = Organisation(PARIS, personnes = gens)
        val fil = Fil("A", "Julie Martin", "Messages", false, listOf(Ligne("k", at, false, "Dîner jeudi ?")))
        o.appliquer(lireAvis(reponse, setOf("A"))!!, listOf(fil), at)
        val t = o.etat.taches.values
        assertEquals(setOf("Répondre à Julie Martin", "Dîner avec Julie"), t.map { it.titre }.toSet())
        assertEquals(Categorie.RDV, t.single { it.titre == "Dîner avec Julie" }.categorie)
        val p = o.etat.pile.single()
        o.ecrire(Geste.Trancher(p.cle, false), at)
        assertTrue(o.etat.pile.isEmpty())
        o.appliquer(lireAvis("""{"c":[{"id":"A","attend":false,"repondu":true}]}""", setOf("A"))!!, listOf(fil), at)
        assertTrue(o.etat.taches.values.single { it.categorie == Categorie.MESSAGE }.faite)
    }
}

class NettoyageRenforceTest {
    private fun n(s: String) = nettoyerAvantEnvoi(s)

    @Test
    fun aucunCodeSansMotQuiLAnnonce() {
        for (s in listOf(
            "fais 4521 en arrivant", "c'est 12B45 puis étoile", "B4521 et monte", "tu tapes 45 21 B", "B 45 21 en bas",
            "45-21-87 pour entrer", "4521#", "*1234", "c'est 4521.", "rappelle au 06 12 34 56 78", "dossier 1234567890",
            "2027 pour le bas", "prends 4521, merci", "A45B7",
        )) {
            val r = n(s)
            assertTrue("$s -> $r", "[code]" in r)
            assertFalse("$s -> $r", Regex("\\d\\d").containsMatchIn(r))
        }
    }

    @Test
    fun datesHeuresEtMontantsRestent() {
        for (s in listOf(
            "rendez-vous le 15/01 à 14h30", "le 15/01/2027 à 9 h", "livré le 2027-01-15", "en janvier 2027",
            "ça fait 1250,50 € en tout", "4500 euros d'acompte", "on est 12 au 2e étage", "à 18:45 devant le 3",
        )) {
            assertEquals(s, n(s))
        }
        assertEquals("le 15/01 à 14h, fais [code]", n("le 15/01 à 14h, fais 4521"))
    }
}
