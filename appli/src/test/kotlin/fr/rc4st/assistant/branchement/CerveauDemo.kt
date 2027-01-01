package fr.rc4st.assistant.branchement

import fr.rc4st.assistant.prise.Avance
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Constat
import fr.rc4st.assistant.prise.Flux
import fr.rc4st.assistant.prise.Pourquoi
import fr.rc4st.assistant.prise.Preuve
import fr.rc4st.assistant.prise.Question
import fr.rc4st.assistant.prise.Rappel
import java.time.LocalDateTime
import java.time.ZoneId

/** Des exemples inventés et figés, pour les captures d'écran. */
object CerveauDemo {
    val zone: ZoneId = ZoneId.of("Europe/Paris")

    private fun a(jour: Int, heure: Int, minute: Int = 0) =
        LocalDateTime.of(2027, 1, jour, heure, minute).atZone(zone).toInstant().toEpochMilli()

    val maintenant = a(15, 10, 30)

    private val constat = Constat(
        "rythme:matin-semaine:mieux",
        "Le matin en semaine, tu fais presque tout le jour prévu. Le reste du temps, moins d'une chose sur deux.",
    )

    val colis = Chose("d3", "Récupérer le colis", a(15, 18))

    val flux = Flux(
        questions = listOf(
            Question("q1", "« Rappeler Camille ce soir » : de quelle Camille s'agit-il ?", listOf("Au travail", "Une amie")),
            Question("q2", "La séance de sport, c'est chaque semaine ?", listOf("Oui", "Non")),
        ),
        avance = Avance(
            aujourdhui = listOf(
                Chose("d1", "Envoyer le compte rendu", a(15, 9), faite = true),
                Chose("d2", "Visite", a(15, 14)),
                colis,
                Chose("d4", "Dîner en famille", a(15, 20)),
            ),
            sansDate = listOf(Chose("d5", "Choisir un cadeau", null)),
        ),
        remarque = constat,
        plusTard = listOf(Chose("d6", "Réserver le train", a(16, 9)), Chose("d7", "Appeler le garage", a(18, 9))),
    )

    val rappels = listOf(Rappel("d2", "Visite", a(15, 14)), Rappel("d3", colis.titre, a(15, 18)))

    val soirVide = listOf(Rappel("d8", "Arroser les plantes", a(16, 7)))

    val pourquoi = Pourquoi(
        "Le matin en semaine, tu fais 9 choses sur 11 le jour prévu. Le reste du temps, 10 sur 24.",
        List(35) { i ->
            val matin = i < 11
            Preuve(
                listOf("Arroser les plantes", "Poster la lettre", "Rendre le livre", "Appeler le garage")[i % 4],
                a(14 - i % 13, 9),
                if (matin) i < 9 else i < 21,
                if (matin) "Matin en semaine" else "Le reste",
            )
        },
        35,
    )
}
