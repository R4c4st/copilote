package fr.rc4st.assistant.prise

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalyseurTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    // Un vendredi, à 10 h.
    private val maintenant = "2027-01-15 10:00"

    private class Cas(val phrase: String, val titre: String, val date: String?, val s: Array<out Supposition>)

    private fun c(phrase: String, titre: String, date: String?, vararg s: Supposition) = Cas(phrase, titre, date, s)

    private fun instant(texte: String) =
        ZonedDateTime.of(LocalDateTime.parse(texte, format), paris).toInstant().toEpochMilli()

    private fun verifier(vararg cas: Cas, a: String = maintenant) {
        val ecarts = cas.mapNotNull {
            val r = analyser(it.phrase, instant(a), paris)
            val date = r.prevue?.let { t -> format.format(java.time.Instant.ofEpochMilli(t).atZone(paris)) }
            val obtenu = Triple(r.titre, date, r.suppositions)
            val attendu = Triple(it.titre, it.date, it.s.toSet())
            if (obtenu == attendu) null else "« ${it.phrase} » : attendu $attendu, obtenu $obtenu"
        }
        assertEquals("", ecarts.joinToString("\n"))
    }

    private val supposee = Supposition.HEURE_SUPPOSEE
    private val reportee = Supposition.REPORTEE_AU_LENDEMAIN
    private val passee = Supposition.DEJA_PASSEE

    @Test
    fun `jours relatifs`() = verifier(
        c("rappelle-moi demain à 14h30 d'appeler le garage", "Appeler le garage", "2027-01-16 14:30"),
        c("Rappelle moi d’arroser les plantes demain", "Arroser les plantes", "2027-01-16 09:00", supposee),
        c("appeler le garage aujourd'hui à 17h", "Appeler le garage", "2027-01-15 17:00"),
        c("après-demain rendre le livre", "Rendre le livre", "2027-01-17 09:00", supposee),
        c("après demain à 8h rendre le livre", "Rendre le livre", "2027-01-17 08:00"),
        c("sortir le chien ce soir", "Sortir le chien", "2027-01-15 19:00", supposee),
        c("sortir le chien cet après-midi", "Sortir le chien", "2027-01-15 15:00", supposee),
        c("ce soir à 8h appeler Camille", "Appeler Camille", "2027-01-15 20:00"),
        c("demain soir à 8h appeler Camille", "Appeler Camille", "2027-01-16 20:00"),
        c("demain matin poster la lettre", "Poster la lettre", "2027-01-16 09:00", supposee),
        c("poster la lettre ce matin", "Poster la lettre", "2027-01-15 09:00", supposee, passee),
        c("appeler à 8h du soir", "Appeler", "2027-01-15 20:00"),
    )

    @Test
    fun `heures`() = verifier(
        c("réunion à 14h", "Réunion", "2027-01-15 14:00"),
        c("réunion 14h30", "Réunion", "2027-01-15 14:30"),
        c("réunion à 14:30", "Réunion", "2027-01-15 14:30"),
        c("réunion à 14 h 30", "Réunion", "2027-01-15 14:30"),
        c("partir à 8 heures et demie demain", "Partir", "2027-01-16 08:30"),
        c("partir à 11 heures et quart", "Partir", "2027-01-15 11:15"),
        c("partir à 12h moins le quart", "Partir", "2027-01-15 11:45"),
        c("manger à midi", "Manger", "2027-01-15 12:00"),
        c("appeler Dominique ce midi", "Appeler Dominique", "2027-01-15 12:00"),
        c("fermer le portail à minuit", "Fermer le portail", "2027-01-16 00:00"),
        c("demain à minuit couper l'eau", "Couper l'eau", "2027-01-17 00:00"),
        c("prendre le cachet à 8h", "Prendre le cachet", "2027-01-16 08:00", reportee),
        c("prendre le cachet aujourd'hui à 8h", "Prendre le cachet", "2027-01-15 08:00", passee),
    )

    @Test
    fun `jours de semaine`() = verifier(
        c("lundi appeler la banque", "Appeler la banque", "2027-01-18 09:00", supposee),
        c("appeler la banque lundi prochain à 10h", "Appeler la banque", "2027-01-18 10:00"),
        c("piscine vendredi", "Piscine", "2027-01-22 09:00", supposee),
        c("samedi matin marché", "Marché", "2027-01-16 09:00", supposee),
        c("dimanche soir préparer les affaires", "Préparer les affaires", "2027-01-17 19:00", supposee),
        c("dîner le lundi 25 à 20h", "Dîner", "2027-01-25 20:00"),
        c("dîner mardi 2 février", "Dîner", "2027-02-02 09:00", supposee),
        c("sortir les poubelles le lundi", "Sortir les poubelles le lundi", null),
        c("sortir les poubelles tous les lundis à 7h", "Sortir les poubelles tous les lundis à 7h", null),
        c("dîner lundi 12", "Dîner lundi 12", null),
        c("piscine lundi ou mardi", "Piscine lundi ou mardi", null),
        c("piscine mardi dernier", "Piscine mardi dernier", null),
        c("dentiste lundi en huit", "Dentiste lundi en huit", null),
    )

    @Test
    fun `dates du calendrier`() = verifier(
        c("le 20 payer la cantine", "Payer la cantine", "2027-01-20 09:00", supposee),
        c("payer la cantine le 12", "Payer la cantine", "2027-02-12 09:00", supposee),
        c("payer la cantine le 15 à 18h", "Payer la cantine", "2027-01-15 18:00"),
        c("le 12 mars anniversaire de Claude", "Anniversaire de Claude", "2027-03-12 09:00", supposee),
        c("rendez-vous le 3 janvier", "Rendez-vous", "2028-01-03 09:00", supposee),
        c("rendez-vous le 1er mars 2028 à 9h", "Rendez-vous", "2028-03-01 09:00"),
        c("contrôle technique le 12/03", "Contrôle technique", "2027-03-12 09:00", supposee),
        c("fête le 31 février", "Fête le 31 février", null),
    )

    @Test
    fun `dans un moment`() = verifier(
        c("sortir le gâteau dans 20 minutes", "Sortir le gâteau", "2027-01-15 10:20"),
        c("dans 2 heures rappeler Sasha", "Rappeler Sasha", "2027-01-15 12:00"),
        c("dans 2h rappeler Sasha", "Rappeler Sasha", "2027-01-15 12:00"),
        c("dans 1h30 lancer la machine", "Lancer la machine", "2027-01-15 11:30"),
        c("lancer la machine dans une demi-heure", "Lancer la machine", "2027-01-15 10:30"),
        c("lancer la machine dans un quart d'heure", "Lancer la machine", "2027-01-15 10:15"),
        c("dans trois jours relancer le devis", "Relancer le devis", "2027-01-18 09:00", supposee),
        c("dans 3 jours à 16h relancer le devis", "Relancer le devis", "2027-01-18 16:00"),
        c("dans 2 semaines tailler la haie", "Tailler la haie", "2027-01-29 09:00", supposee),
    )

    @Test
    fun `plages et bornes gardées dans le titre`() = verifier(
        c("réunion de 14h à 15h", "Réunion de 14h à 15h", "2027-01-15 14:00"),
        c("demain réunion de 9 à 10h", "Réunion de 9 à 10h", "2027-01-16 09:00"),
        c("disponible entre 14h et 16h", "Disponible entre 14h et 16h", "2027-01-15 14:00"),
        c("rendre le dossier avant lundi", "Rendre le dossier avant lundi", "2027-01-18 09:00", supposee),
        c("rendre le dossier avant le 20", "Rendre le dossier avant le 20", "2027-01-20 09:00", supposee),
        c("préparer le sac pour demain", "Préparer le sac pour demain", "2027-01-16 09:00", supposee),
        c("passer après 18h", "Passer après 18h", "2027-01-15 18:00"),
        c("demain 10h-12h peinture", "10h-12h peinture", "2027-01-16 10:00"),
    )

    @Test
    fun `pièges sans date`() {
        val phrases = listOf(
            "acheter 2 kg de pommes",
            "appeler le 12 rue des Lilas",
            "livrer au 12 rue des Lilas",
            "appeler le 15",
            "payer 30 euros",
            "acheter 12 mars",
            "préparer la réunion de demain",
            "lire le journal de ce soir",
            "ranger les notes du 12 mars",
            "faire 2 heures de sport",
            "courir 1h",
            "marcher pendant 2h",
            "visiter le midi de la France",
            "pas de nouvelles depuis lundi",
            "raconter la journée d'hier",
            "prévoir les vacances la semaine prochaine",
            "acheter des piles AA",
            "voir le film Minuit à Paris",
            "regarder le 20h",
            "appeler le 3919",
            "le match de 21h",
            "mettre à jour la version 2:1",
        )
        verifier(*phrases.map { c(it, it.replaceFirstChar(Char::titlecase), null) }.toTypedArray())
    }

    @Test
    fun `aucun mot utile perdu`() = verifier(
        c("demain à 9h", "Demain à 9h", "2027-01-16 09:00"),
        c("rappelle-moi demain", "Rappelle-moi demain", "2027-01-16 09:00", supposee),
        c("appeler demain le garage", "Appeler le garage", "2027-01-16 09:00", supposee),
        c("acheter du pain, demain, et du lait", "Acheter du pain, et du lait", "2027-01-16 09:00", supposee),
        c("   ", "", null),
    )

    @Test
    fun `passage à l'heure d'été`() {
        // Dans la nuit du 27 au 28 mars 2027, 2 h devient 3 h.
        verifier(
            c("demain à 2h30 vérifier l'horloge", "Vérifier l'horloge", "2027-03-28 03:30"),
            c("demain à 9h petit-déjeuner", "Petit-déjeuner", "2027-03-28 09:00"),
            c("dans 5 heures vérifier", "Vérifier", "2027-03-28 04:00"),
            a = "2027-03-27 22:00",
        )
    }

    @Test
    fun `passage à l'heure d'hiver et autre fuseau`() {
        verifier(c("demain à 9h petit-déjeuner", "Petit-déjeuner", "2027-10-31 09:00"), a = "2027-10-30 22:00")
        val tokyo = ZoneId.of("Asia/Tokyo")
        val r = analyser("demain à 9h thé", instant(maintenant), tokyo)
        assertEquals(
            ZonedDateTime.of(2027, 1, 16, 9, 0, 0, 0, tokyo).toInstant().toEpochMilli(),
            r.prevue,
        )
    }
}

class OrdreDeNoterTest {
    private val zone = java.time.ZoneId.of("Europe/Paris")
    private val maintenant = java.time.LocalDateTime.parse("2027-01-15T10:30").atZone(zone).toInstant().toEpochMilli()
    private fun titre(phrase: String) = analyser(phrase, maintenant, zone).titre

    @Test
    fun `la formule d'ordre ne reste pas dans le titre`() {
        val attendus = mapOf(
            "note que j'ai une partie de golf demain avec Camille" to "Partie de golf avec Camille",
            "Note que Camille préfère le thé" to "Camille préfère le thé",
            "note : acheter du pain" to "Acheter du pain",
            "note acheter du pain" to "Acheter du pain",
            "note-moi de rappeler Marc" to "Rappeler Marc",
            "ajoute du lait" to "Du lait",
            "mets dentiste demain à 14h" to "Dentiste",
            "mets-moi dentiste demain" to "Dentiste",
            "ajoute un rendez-vous pour le dentiste demain" to "Le dentiste",
            "il faut que je pense à réserver le train" to "Réserver le train",
            "faut que je pense au pain" to "Pain",
            "n'oublie pas de sortir les poubelles ce soir" to "Sortir les poubelles",
            "euh note que j'ai rendez-vous chez le coiffeur demain" to "Rendez-vous chez le coiffeur",
        )
        for ((phrase, attendu) in attendus) org.junit.Assert.assertEquals(phrase, attendu, titre(phrase))
    }

    @Test
    fun `ce qui n'est pas un ordre reste entier`() {
        for (p in listOf("Note de frais à envoyer", "Mets de l'essence", "Noter les devoirs", "Mets la table", "Note")) {
            org.junit.Assert.assertEquals(p, titre(p))
        }
    }

    @Test
    fun `une heure seule`() {
        fun h(s: String) = heureSeule(s)?.toString()
        org.junit.Assert.assertEquals("14:00", h("14 h"))
        org.junit.Assert.assertEquals("14:00", h("À 14h."))
        org.junit.Assert.assertEquals("14:30", h("vers deux heures et demie"))
        org.junit.Assert.assertEquals("12:00", h("midi"))
        org.junit.Assert.assertEquals("09:15", h("à 9 h 15"))
        org.junit.Assert.assertEquals("19:00", h("sept heures du soir"))
        for (s in listOf("14 h avec Camille", "demain", "non plutôt 15", "2 heures de sport", "40 h")) {
            org.junit.Assert.assertNull(s, h(s))
        }
    }
}
