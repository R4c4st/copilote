package fr.rc4st.assistant.cerveau

import fr.rc4st.assistant.cerveau.sens.Aisance
import fr.rc4st.assistant.cerveau.sens.Evitements
import fr.rc4st.assistant.cerveau.sens.Rythme
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

internal val ZONE: ZoneId = ZoneId.of("Europe/Paris")
private val LUNDI = LocalDate.of(2026, 1, 5)

/** Heure locale, [j] jours après un lundi. */
internal fun quand(j: Int, h: Int = 9, min: Int = 0): Long =
    LUNDI.plusDays(j.toLong()).atTime(h, min).atZone(ZONE).toInstant().toEpochMilli()

internal fun evenements(brouillons: List<Brouillon>) = brouillons.mapIndexed { i, b ->
    Evenement("e${i + 1}", i + 1L, b.survenu, b.recu, b.source, b.type, b.entites, b.sensibilite, b.contenu, b.confiance)
}

/** Une chose datée : notée la veille, reportée [reports] fois, puis faite le jour dit ou le lendemain. */
internal fun uneChose(
    id: String, nature: String, j: Int, h: Int, aLHeure: Boolean,
    reports: Int = 0, raison: String? = null, capsule: String? = null,
): List<Brouillon> = buildList {
    add(choseNotee(id, "titre $id", nature, quand(j - 1), capsule = capsule, prevue = quand(j, h)))
    repeat(reports) { add(choseReportee(id, quand(j, h), quand(j, h), quand(j, h, 1 + it), raison)) }
    add(choseFaite(id, quand(if (aLHeure) j else j + 1, 23)))
}

/** Lecture onze semaines après le début : les tirages couvrent les dix premières. */
internal val FIN = quand(72)

/** Effets injectés dans un tirage ; sans effet réel, chaque issue est tirée au même taux partout. */
private class Effets(val matin: Boolean = false, val reports: Boolean = false, val nature: Boolean = false, val nuit: Boolean = false)

private fun tirage(alea: Random, effets: Effets, combien: Int): List<Evenement> {
    val courtes = (0 until 70).filter { alea.nextDouble() < 0.25 }.toSet()
    val nuits = (0 until 70).map { j ->
        val minutes = if (j in courtes) alea.nextInt(280, 330) else alea.nextInt(420, 500)
        sommeilNuit(minutes, quand(j, 7), Source("capteur"))
    }
    val choses = (0 until combien).flatMap { n ->
        val j = alea.nextInt(70)
        val nature = if (alea.nextDouble() < 0.35) "appel" else listOf("b", "c", "d").random(alea)
        val h = if (effets.matin && alea.nextDouble() < 0.4) alea.nextInt(5, 12) else alea.nextInt(6, 23)
        val pReport = if (!effets.reports) 0.3 else if (nature == "appel") 0.85 else 0.15
        val reports = if (alea.nextDouble() < pReport) alea.nextInt(1, 3) else 0
        val p = when {
            effets.matin -> if (h < 12 && j % 7 < 5) 0.95 else 0.2
            effets.nature -> if (nature == "appel") 0.95 else 0.3
            effets.nuit -> if (j in courtes) 0.1 else 0.85
            else -> 0.6
        }
        // Avec un effet à mesurer sur « à l'heure », les reports ne doivent pas le masquer.
        val sansReport = effets.matin || effets.nature || effets.nuit
        uneChose("c$n", nature, j, h, alea.nextDouble() < p, if (sansReport) 0 else reports, RAISONS.random(alea))
    }
    return evenements(nuits + choses)
}

private fun sens() = listOf(Rythme(ZONE), Evitements(ZONE), Aisance(ZONE))

private fun hypotheses(s: Sens, brouillons: List<Brouillon>, at: Long = FIN) =
    s.hypotheses(evenements(brouillons), emptyList(), at)

private fun <T> jeux(
    n: Int, graine: Int, effets: Effets = Effets(), combien: Int = 60, bloc: (List<Evenement>) -> T,
): List<T> {
    val alea = Random(graine)
    return List(n) { bloc(tirage(alea, effets, combien)) }
}

/** [n] appels dans le créneau visé, sur [semaines] semaines espacées, à l'opposé d'[autres] choses. */
private fun contraste(n: Int, semaines: Int, autres: Int = 12) =
    (0 until n).flatMap { uneChose("a$it", "appel", (it % semaines) * 21 + it % 5, 9, true) } +
        (0 until autres).flatMap { uneChose("b$it", "b", (it % 3) * 21 + it % 5, 15, false) }

internal fun verifierSens() {
    verifie("sous les seuils : ni 7 cas, ni 2 semaines, ni 7 autres ne donnent une hypothèse") {
        listOf(contraste(7, 3), contraste(8, 2), contraste(8, 3, autres = 7)).all { b ->
            // Le groupe d'en face peut, lui, avoir assez de cas : on ne regarde que le groupe visé.
            (hypotheses(Rythme(ZONE), b) + hypotheses(Aisance(ZONE), b)).none { "matin" in it.cle || "appel" in it.cle }
        }
    }
    verifie("au seuil, avec un écart net : rythme et aisance le voient") {
        val b = contraste(8, 3)
        hypotheses(Rythme(ZONE), b).any { it.cle == "rythme:matin-semaine:mieux" } &&
            hypotheses(Aisance(ZONE), b).single().cle == "aisance:nature:appel"
    }
    verifie("évitement : raison majoritaire, pistes, et question seulement sans raison connue") {
        fun jeu(raison: String?) = (0 until 10).flatMap { uneChose("a$it", "appel", it * 6, 9, false, 1, raison) } +
            (0 until 12).flatMap { uneChose("b$it", "b", it * 5, 15, true) }
        val avec = hypotheses(Evitements(ZONE), jeu("envie")).single()
        val sans = hypotheses(Evitements(ZONE), jeu(null)).single()
        avec.cle == "evitement:nature:appel" && "10 sur 10, contre 0 sur 12" in avec.enonce &&
            "l'envie (10 sur 10)" in avec.enonce && avec.question == null &&
            avec.pistes == setOf(Piste.DECOUPER, Piste.ABANDONNER) &&
            sans.question != null && sans.pistes.isEmpty() && "Raison" !in sans.enonce
    }
    verifie("évitement : une chose ouverte reportée 3 fois donne un fait, pas 2") {
        fun jeu(n: Int) = evenements(
            listOf(choseNotee("x", "X", "b", 1)) + List(n) { choseReportee("x", 2, 3, 4L + it, "flou") },
        )
        Evitements(ZONE).faits(jeu(2)).isEmpty() && Evitements(ZONE).faits(jeu(3)).single().cle == "evitement:chose:x"
    }
    verifie("nuits courtes : rien sous 14 nuits, constat au-delà") {
        // Une nuit sur deux est courte, une nuit relevée tous les quatre jours, deux choses ces jours-là.
        fun jeu(nuits: Int) = (0 until nuits).flatMap {
            val courte = it % 2 == 1
            listOf(sommeilNuit(if (courte) 300 else 450, quand(it * 4, 7), Source("capteur"))) +
                uneChose("c$it", "b", it * 4, 10, !courte) + uneChose("d$it", "b", it * 4, 15, !courte)
        }
        hypotheses(Rythme(ZONE), jeu(13)).none { it.cle == "rythme:nuit-courte" } &&
            hypotheses(Rythme(ZONE), jeu(14)).any { it.cle == "rythme:nuit-courte" }
    }
    verifie("une chose en retard, encore ouverte, compte") {
        val ouvertes = (0 until 10).map { choseNotee("a$it", "t", "appel", quand(it * 6), prevue = quand(it * 6 + 1)) }
        val b = ouvertes + (0 until 12).flatMap { uneChose("b$it", "b", it * 5, 9, true) }
        val glisse = hypotheses(Evitements(ZONE), b).single()
        val aise = hypotheses(Aisance(ZONE), b).single()
        "(reportées ou en retard) : 10 sur 10, contre 0 sur 12" in glisse.enonce &&
            "12 sur 12, contre 0 sur 10" in aise.enonce &&
            // Le jour prévu n'est pas un retard.
            hypotheses(Evitements(ZONE), b, quand(1)).isEmpty()
    }
    verifie("une habitude de plus de 84 jours est oubliée") {
        val b = contraste(8, 3)
        sens().flatMap { hypotheses(it, b) }.isNotEmpty() && sens().all { hypotheses(it, b, quand(140)).isEmpty() }
    }
    verifie("un pic d'une semaine n'est pas retenu, tant qu'il ne tient pas") {
        val fond = (0 until 20).flatMap { uneChose("b$it", "b", it * 3 + 6, 15, it % 2 == 0) } +
            (0 until 4).flatMap { uneChose("a$it", "appel", 10 + it * 10, 9, it % 2 == 0) }
        val pic = (0 until 20).flatMap { uneChose("p$it", "appel", 66 + it % 4, 9, true) }
        fun vu(at: Long) = hypotheses(Aisance(ZONE), fond + pic, at).any { it.cle == "aisance:nature:appel" }
        // Deux semaines et demie plus tard, les mêmes données passent : seule la durée manquait.
        !vu(FIN) && vu(quand(90))
    }
    verifie("nature inconnue : jamais de constat sur elle, mais comptée dans le reste") {
        fun jeu(inconnueGlisse: Boolean) =
            (0 until 10).flatMap {
                uneChose("i$it", NATURE_INCONNUE, it * 6, 9, !inconnueGlisse, if (inconnueGlisse) 1 else 0)
            } + (0 until 12).flatMap {
                uneChose("a$it", "appel", it * 5, 9, inconnueGlisse, if (inconnueGlisse) 0 else 1)
            }
        val tous = listOf(Evitements(ZONE), Aisance(ZONE))
        val surAppel = tous.map { s -> hypotheses(s, jeu(false) ) + hypotheses(s, jeu(true)) }
        surAppel.all { l -> l.single().cle.endsWith(":appel") } &&
            "contre 0 sur 10" in surAppel[0].single().enonce && "contre 0 sur 10" in surAppel[1].single().enonce
    }
    verifie("données sans effet : moins de 15 % des 200 jeux donnent une hypothèse, par sens") {
        val parJeu = jeux(200, graine = 7) { evts -> sens().map { it.hypotheses(evts, emptyList(), FIN) } }
        val taux = sens().mapIndexed { i, s -> s.id to parJeu.count { it[i].isNotEmpty() } / 2.0 }
        println("   faux positifs : " + taux.joinToString { "${it.first} ${it.second} %" })
        taux.all { it.second < 15.0 }
    }
    verifie("effet net injecté : trouvé dans au moins 90 % des jeux") {
        fun part(effets: Effets, s: Sens, cle: String) =
            jeux(200, graine = 11, effets = effets, combien = 80) { e -> s.hypotheses(e, emptyList(), FIN).any { it.cle == cle } }
                .count { it } / 2.0
        val parts = listOf(
            "matin" to part(Effets(matin = true), Rythme(ZONE), "rythme:matin-semaine:mieux"),
            "nuit" to part(Effets(nuit = true), Rythme(ZONE), "rythme:nuit-courte"),
            "report" to part(Effets(reports = true), Evitements(ZONE), "evitement:nature:appel"),
            "aisance" to part(Effets(nature = true), Aisance(ZONE), "aisance:nature:appel"),
        )
        println("   détection : " + parts.joinToString { "${it.first} ${it.second} %" })
        parts.all { it.second >= 90.0 }
    }
    verifie("ni jugement ni diagnostic dans les énoncés, des effectifs partout, 3 au plus") {
        val toutes = listOf(Effets(matin = true), Effets(reports = true), Effets(nature = true), Effets(nuit = true))
            .flatMap { eff -> jeux(40, 3, eff) { e -> sens().map { it.hypotheses(e, emptyList(), FIN) } }.flatten() }
        val interdits = Regex(
            "évites|fatigu|paress|procrastin|échec|échou|mauvais|devrais|toujours|jamais|problème|trouble|tu es ",
            RegexOption.IGNORE_CASE,
        )
        toutes.flatten().size > 100 && toutes.all { it.size <= 3 } && toutes.flatten().all {
            !interdits.containsMatchIn(it.enonce + it.question.orEmpty()) && Regex("\\d").containsMatchIn(it.enonce) &&
                it.confiance in 0.3..0.9 && it.demiVieJours == 30.0
        }
    }
    verifie("les choses suivent l'ordre des faits, pas d'arrivée ; l'incomplet et l'inconnu sont ignorés") {
        val b = listOf(
            choseNotee("x", "X", "b", 1, prevue = 100), choseReportee("x", 100, 200, 2, "temps"),
            choseReportee("x", 200, 300, 3, "flou", source = Source("mail")), choseFaite("x", 4),
            choseRouverte("x", 5), chosePlanifiee("x", 400, 6), choseAbandonnee("x", 7),
        )
        val parasites = listOf(
            choseFaite("inconnue", 1), Brouillon(1, 1, Source("c"), CHOSE_NOTEE, mapOf("chose" to "y")),
            Brouillon(8, 8, Source("c"), CHOSE_PLANIFIEE, mapOf("chose" to "x", "prevue" to "bientôt")),
        )
        val droit = choses(evenements(b + parasites))
        val envers = choses(evenements((b + parasites).reversed()))
        val c = droit.getValue("x")
        droit.keys == setOf("x") && c.copy(evenements = emptySet()) == envers.getValue("x").copy(evenements = emptySet()) &&
            c.etat == EtatChose.ABANDONNEE && c.premierePrevue == 100L && c.prevue == 400L && c.reports == 2 &&
            c.raisons == listOf("temps") && c.evenements.size == 7
    }
}
