package fr.rc4st.assistant.cerveau

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val TYPE_QUESTION = "coeur.question"
const val TYPE_MONTRE = "coeur.montre"

private const val EXPIRATION_QUESTION = 7 * 86_400_000L
private const val JOURS_AVANT_RETOUR = 7
private const val QUESTIONS_MONTREES = 3
private const val CHOSES_MONTREES = 7

data class Question(
    val id: String,
    val texte: String,
    val choix: List<String>,
    val sujet: String?,
    val poseeAt: Long,
    val sensibilite: Sensibilite,
)

/** Les trois flux de l'écran. */
data class Flux(
    val aTrancher: List<Question>,
    val resteATrancher: Int,
    val avance: List<Chose>,
    val resteAvance: Int,
    val remarque: Inference?,
)

/** Questions ni répondues, ni ignorées, ni expirées à [at], les plus anciennes d'abord. */
internal fun questionsOuvertes(evts: List<Evenement>, at: Long): List<Question> {
    val closes = evts.filter { it.type == "soi.repondre" || it.type == "soi.ignorerQuestion" }
        .mapNotNull { it.contenu?.get("question") }.toSet()
    return evts.filter {
        it.type == TYPE_QUESTION && it.contenu != null && it.id !in closes &&
            it.survenu <= at && at - it.survenu < EXPIRATION_QUESTION
    }.sortedWith(compareBy({ it.survenu }, { it.rang })).map { e ->
        val c = e.contenu!!
        val choix = generateSequence(0) { it + 1 }.map { c["choix.$it"] }.takeWhile { it != null }.map { it!! }.toList()
        Question(e.id, c.getValue("texte"), choix, c["sujet"], e.survenu, e.sensibilite)
    }
}

/** Au plus un nouveau constat par jour : le premier montré aujourd'hui reste, ou rien. */
private fun remarque(
    evts: List<Evenement>,
    inferences: Map<String, Inference>,
    at: Long,
    zone: ZoneId,
    santeVisible: Boolean,
): Inference? {
    fun jour(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun montrable(i: Inference?) =
        i?.takeIf { it.etat == EtatInference.PROPOSEE && (santeVisible || it.sensibilite != Sensibilite.SANTE) }

    val aujourdhui = jour(at)
    val montres = evts.filter { it.type == TYPE_MONTRE && it.contenu != null && it.survenu <= at }
        .sortedWith(compareBy({ it.survenu }, { it.rang }))
    val duJour = montres.firstOrNull { jour(it.survenu) == aujourdhui }
    if (duJour != null) {
        val cle = duJour.contenu!!.getValue("cle")
        val tranche = evts.any {
            (it.type == "soi.confirmer" || it.type == "soi.refuser") && it.rang > duJour.rang &&
                it.contenu?.get("cle") == cle
        }
        return if (tranche) null else montrable(inferences[cle])
    }
    val recents = montres
        .filter { ChronoUnit.DAYS.between(jour(it.survenu), aujourdhui) < JOURS_AVANT_RETOUR }
        .map { it.contenu!!.getValue("cle") }.toSet()
    return inferences.values.filter { it.cle !in recents }.mapNotNull(::montrable)
        .sortedWith(compareByDescending<Inference> { it.confianceA(at) }.thenBy { it.cle })
        .firstOrNull()
}

internal fun composerFlux(
    evts: List<Evenement>,
    choses: Collection<Chose>,
    inferences: Map<String, Inference>,
    at: Long,
    zone: ZoneId,
    santeVisible: Boolean,
): Flux {
    val questions = questionsOuvertes(evts, at).filter { santeVisible || it.sensibilite != Sensibilite.SANTE }
    val finDuJour = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone)
        .toInstant().toEpochMilli()
    val avance = choses.filter { it.etat == EtatChose.OUVERTE && (it.prevue == null || it.prevue < finDuJour) }
        .sortedWith(compareBy<Chose> { it.prevue == null }.thenBy { it.prevue }.thenBy { it.notee }.thenBy { it.id })
    return Flux(
        questions.take(QUESTIONS_MONTREES),
        maxOf(0, questions.size - QUESTIONS_MONTREES),
        avance.take(CHOSES_MONTREES),
        maxOf(0, avance.size - CHOSES_MONTREES),
        remarque(evts, inferences, at, zone, santeVisible),
    )
}
