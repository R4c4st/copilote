package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.Coeur
import java.time.Instant
import java.time.ZoneId

val BORNES = 7.0..24.0
private const val DUREE_MAX = 24 * 60
private const val TEMPERATURE_ABSENT = 16.0
private val ESSAIS = listOf(0L, 700L, 1_500L)

/** Quand remettre le chauffage, faute de pouvoir le confier au thermostat. */
data class Retour(val quand: Long, val cibles: List<String>, val consigne: Double, val avant: String)

/** Le compte rendu d'une action. [avant] : de quoi annuler. */
data class Compte(val issue: Issue, val message: String, val avant: String? = null, val retour: Retour? = null)

private data class Envoi(val domaine: String, val service: String, val donnees: Map<String, Any>, val repli: Envoi? = null)

/** Ce qu'on attend d'un appareil après l'envoi. */
private class Attendu(val id: String, val nom: String, val ok: (Appareil) -> Boolean)

private class Envois(val douteux: Boolean, val partis: Int, val echec: Souci?, val replies: Set<Envoi>)

/** Pour le journal et pour « Pourquoi ? » : ce qui a été fait, sans jamais le jeton. */
fun consigner(coeur: Coeur, ordre: Ordre, compte: Compte, at: Long): Resultat =
    rendre(coeur, ordre, compte.issue, at, "maison", compte.message, "avant" to compte.avant)

/**
 * Agit sur la maison, seulement sur ce qui est [permis]. Rien n'est gardé pour plus tard, rien n'est renvoyé.
 * L'état est relu après chaque action : faite, pas confirmée, ou échouée.
 */
class Maison(
    private val service: ServiceMaison,
    private val permis: Set<String>,
    private val zone: ZoneId,
    private val attendre: (Long) -> Unit = Thread::sleep,
) {
    fun executer(ordre: Ordre, at: Long): Compte {
        val a = ordre.action
        val refus = Compte(Issue.REFUSEE, "Pas permis.")
        fun tous(cibles: List<String>, vararg sortes: Sorte) =
            cibles.isNotEmpty() && cibles.all { it in permis && Sorte.de(it) in sortes }
        val juste = when (a) {
            is Action.Eclairer -> tous(a.cibles, Sorte.LUMIERE, Sorte.PRISE) && (a.intensite == null || a.intensite in 1..100)
            is Action.LancerScene -> tous(listOf(a.scene), Sorte.SCENE)
            is Action.JePars -> true
            is Action.ReglerChauffage -> tous(a.cibles, Sorte.THERMOSTAT)
            is Action.ChauffageAuto -> tous(a.cibles, Sorte.THERMOSTAT)
            is Action.FinDeDuree -> tous(a.cibles, Sorte.THERMOSTAT)
            is Action.AnnulerChauffage -> true
            else -> return Compte(Issue.REFUSEE, REFUS_ORDRE.message)
        }
        if (!juste) return refus
        if (a is Action.ReglerChauffage && (a.temperature !in BORNES || (a.minutes != null && a.minutes !in 1..DUREE_MAX))) {
            return Compte(Issue.REFUSEE, "Entre 7 et 24 °C, et 24 h au plus.")
        }
        if (!ordre.prendre(at)) return Compte(Issue.REFUSEE, REFUS_ORDRE.message)
        val etats = try {
            lire()
        } catch (p: PanneMaison) {
            return Compte(Issue.ECHOUEE, "${p.souci.message} Rien n'a été fait.")
        }
        return when (a) {
            is Action.Eclairer -> eclairer(a, etats)
            is Action.LancerScene -> scene(a.scene, etats)
            is Action.JePars -> partir(a.baisser, etats)
            is Action.ReglerChauffage -> regler(a, etats, at)
            is Action.ChauffageAuto -> auto(a.cibles, etats)
            is Action.FinDeDuree -> finir(a, etats)
            is Action.AnnulerChauffage -> annuler(a.avant, etats)
            else -> refus
        }
    }

    private fun lire() = service.etats().associateBy { it.id }

    /** Les appareils présents et joignables parmi [cibles], et les noms de ceux qui ne le sont pas. */
    private fun presents(cibles: List<String>, etats: Map<String, Appareil>): Pair<List<Appareil>, List<String>> {
        val la = cibles.mapNotNull { etats[it] }.filter { it.disponible }
        val absents = cibles.filter { id -> la.none { it.id == id } }.map { etats[it]?.nom ?: it.substringAfter('.') }
        return la to absents
    }

    private fun introuvables(absents: List<String>) =
        if (absents.isEmpty()) "" else " Injoignable dans la maison : ${absents.joinToString()}."

    private fun envoyer(envois: List<Envoi>): Envois {
        var douteux = false
        var partis = 0
        var echec: Souci? = null
        val replies = mutableSetOf<Envoi>()
        for (envoi in envois) {
            var e = envoi
            try {
                try {
                    service.appeler(e.domaine, e.service, e.donnees)
                } catch (p: PanneMaison) {
                    // Refusé net : rien n'a eu lieu, le repli peut partir.
                    val repli = e.repli
                    if (p.souci != Souci.REFUS || repli == null) throw p
                    replies += envoi
                    e = repli
                    service.appeler(e.domaine, e.service, e.donnees)
                }
                partis++
            } catch (p: PanneMaison) {
                if (p.souci == Souci.DOUTE) {
                    douteux = true
                    partis++
                } else {
                    echec = p.souci
                }
                // Après un doute ou une panne, on n'envoie rien de plus.
                break
            }
        }
        return Envois(douteux, partis, echec, replies)
    }

    /** Relit jusqu'à trois fois : les noms de ceux qui ne sont pas comme attendu ; nul si on ne sait pas lire. */
    private fun relire(attendus: List<Attendu>): List<String>? {
        var restants: List<String>? = null
        for (pause in ESSAIS) {
            if (pause > 0) attendre(pause)
            val etats = try {
                lire()
            } catch (p: PanneMaison) {
                continue
            }
            restants = attendus.filter { x -> etats[x.id]?.let(x.ok) != true }.map { it.nom }
            if (restants.isEmpty()) break
        }
        return restants
    }

    private fun conclure(envois: Envois, attendus: List<Attendu>, fait: String, avant: String? = null): Compte {
        val echec = envois.echec
        if (echec != null && envois.partis == 0) return Compte(Issue.ECHOUEE, "${echec.message} Rien n'a été fait.")
        val restants = relire(attendus)
        return when {
            restants == null -> Compte(Issue.INCERTAINE, "Demandé, pas confirmé : je ne peux pas relire la maison.", avant)
            restants.isEmpty() && echec == null -> Compte(Issue.FAITE, fait, avant)
            else -> {
                val cause = echec?.let { " ${it.message}" }.orEmpty()
                Compte(Issue.INCERTAINE, "Pas confirmé : ${restants.ifEmpty { attendus.map { it.nom } }.joinToString()}.$cause", avant)
            }
        }
    }

    private fun quoi(la: List<Appareil>) = when {
        la.size == 1 -> la.single().nom
        la.all { it.sorte == Sorte.LUMIERE } -> "${la.size} lumières"
        else -> "${la.size} appareils"
    }

    private fun eclairer(a: Action.Eclairer, etats: Map<String, Appareil>): Compte {
        val (joignables, absents) = presents(a.cibles, etats)
        val pct = a.intensite?.takeIf { a.allumer }
        val la = if (pct == null) joignables else joignables.filter { it.sorte == Sorte.LUMIERE && it.reglable }
        if (la.isEmpty()) {
            val pourquoi = if (joignables.isNotEmpty()) "L'intensité ne se règle pas ici." else introuvables(absents).trim()
            return Compte(Issue.ECHOUEE, "$pourquoi Rien n'a été fait.")
        }
        val envois = la.groupBy { it.sorte.domaine }.map { (domaine, groupe) ->
            val donnees = mutableMapOf<String, Any>("entity_id" to groupe.map { it.id })
            if (pct != null) donnees["brightness_pct"] = pct
            Envoi(domaine, if (a.allumer) "turn_on" else "turn_off", donnees)
        }
        val voulu = if (a.allumer) "on" else "off"
        val attendus = la.map { app ->
            Attendu(app.id, app.nom) { it.etat == voulu && (pct == null || (it.intensite ?: -99) in pct - 3..pct + 3) }
        }
        val fait = when {
            pct != null -> "Intensité à $pct % : ${quoi(la)}."
            a.allumer -> "Allumé : ${quoi(la)}."
            else -> "Éteint : ${quoi(la)}."
        }
        return conclure(envoyer(envois), attendus, fait + introuvables(absents))
    }

    private fun scene(id: String, etats: Map<String, Appareil>): Compte {
        val scene = etats[id]?.takeIf { it.disponible }
            ?: return Compte(Issue.ECHOUEE, "Cette scène n'est plus dans la maison. Rien n'a été fait.")
        // L'état d'une scène est l'heure de son dernier lancement.
        val attendu = Attendu(id, scene.nom) { it.etat != scene.etat }
        return conclure(
            envoyer(listOf(Envoi("scene", "turn_on", mapOf("entity_id" to id)))), listOf(attendu),
            "Scène « ${scene.nom} » lancée.",
        )
    }

    private fun thermostats(etats: Map<String, Appareil>) = permis.filter { Sorte.de(it) == Sorte.THERMOSTAT }
        .mapNotNull { etats[it] }.filter { it.disponible }.sortedBy { it.id }

    private fun partir(baisser: Boolean, etats: Map<String, Appareil>): Compte {
        val lumieres = permis.filter { Sorte.de(it) == Sorte.LUMIERE }.mapNotNull { etats[it] }
            .filter { it.etat == "on" }.sortedBy { it.id }
        val envois = mutableListOf<Envoi>()
        val attendus = mutableListOf<Attendu>()
        if (lumieres.isNotEmpty()) {
            envois += Envoi("light", "turn_off", mapOf("entity_id" to lumieres.map { it.id }))
            attendus += lumieres.map { Attendu(it.id, it.nom) { a -> a.etat == "off" } }
        }
        val baisses = mutableListOf<Appareil>()
        if (baisser) {
            for (t in thermostats(etats)) {
                if (t.etat == "off") continue
                val absent = t.offre("away")
                if (absent != null) {
                    if (t.surPrereglage == "away") continue
                    envois += Envoi("climate", "set_preset_mode", mapOf("entity_id" to t.id, "preset_mode" to absent))
                    attendus += Attendu(t.id, t.nom) { it.surPrereglage == "away" }
                } else {
                    // On baisse, on ne monte jamais.
                    if ((t.consigne ?: continue) <= TEMPERATURE_ABSENT) continue
                    envois += temperature(t.id, TEMPERATURE_ABSENT)
                    attendus += Attendu(t.id, t.nom) { it.consigne == TEMPERATURE_ABSENT }
                }
                baisses += t
            }
        }
        if (envois.isEmpty()) return Compte(Issue.FAITE, "Rien à éteindre : aucune lumière permise n'est allumée.")
        val faits = listOfNotNull(
            when (lumieres.size) {
                0 -> null
                1 -> "Éteint : ${lumieres.single().nom}."
                else -> "${lumieres.size} lumières éteintes."
            },
            "Chauffage baissé.".takeIf { baisses.isNotEmpty() },
        )
        return conclure(envoyer(envois), attendus, faits.joinToString(" "), baisses.takeIf { it.isNotEmpty() }?.let(::coder))
    }

    private fun temperature(id: String, degres: Double) =
        Envoi("climate", "set_temperature", mapOf("entity_id" to id, "temperature" to degres))

    private fun regler(a: Action.ReglerChauffage, etats: Map<String, Appareil>, at: Long): Compte {
        val (la, absents) = presents(a.cibles, etats)
        if (la.isEmpty()) return Compte(Issue.ECHOUEE, "${introuvables(absents).trim()} Rien n'a été fait.")
        val envois = mutableListOf<Envoi>()
        val confies = mutableMapOf<String, Envoi>()
        for (t in la) {
            // Netatmo : « heat » veut dire à fond, la consigne seule suffit.
            if (t.etat == "off" && "heat" in t.modes && !t.netatmo) {
                envois += Envoi("climate", "set_hvac_mode", mapOf("entity_id" to t.id, "hvac_mode" to "heat"))
            }
            val simple = temperature(t.id, a.temperature)
            if (a.minutes != null && t.netatmo) {
                val duree = mapOf("hours" to a.minutes / 60, "minutes" to a.minutes % 60)
                val tenu = Envoi(
                    "netatmo", "set_temperature_with_time_period",
                    mapOf("entity_id" to t.id, "target_temperature" to a.temperature, "time_period" to duree),
                    repli = simple,
                )
                confies[t.id] = tenu
                envois += tenu
            } else {
                envois += simple
            }
        }
        val avant = coder(la)
        val envoi = envoyer(envois)
        val attendus = la.map { t -> Attendu(t.id, t.nom) { it.consigne == a.temperature } }
        val degres = degres(a.temperature)
        val compte = conclure(envoi, attendus, "Consigne à $degres : ${noms(la)}.", avant)
        if (a.minutes == null || envoi.partis == 0) return compte.copy(message = compte.message + introuvables(absents))
        // La durée que le thermostat ne tient pas lui-même : c'est l'application qui reviendra.
        val aReprendre = la.filter { t -> confies[t.id].let { it == null || it in envoi.replies } }
        val quand = at + a.minutes * 60_000L
        val heure = Instant.ofEpochMilli(quand).atZone(zone)
        val fin = "%d h %02d".format(heure.hour, heure.minute).removeSuffix(" 00")
        val retour = Retour(quand, aReprendre.map { it.id }, a.temperature, coder(aReprendre))
            .takeIf { aReprendre.isNotEmpty() }
        val suite = when {
            retour != null && aReprendre.all { aUnAuto(it) } -> " Je remettrai en automatique à $fin."
            retour != null -> " Je remettrai comme avant à $fin."
            // Réponse perdue : la consigne ne dit pas si la durée est partie avec.
            compte.issue == Issue.FAITE && !envoi.douteux -> " Jusqu'à $fin."
            else -> ""
        }
        return compte.copy(message = compte.message + suite + introuvables(absents), retour = retour)
    }

    private fun aUnAuto(t: Appareil) = "auto" in t.modes || t.offre("schedule") != null

    private fun versAuto(t: Appareil): List<Envoi> = listOfNotNull(
        Envoi("climate", "set_hvac_mode", mapOf("entity_id" to t.id, "hvac_mode" to "auto")).takeIf { "auto" in t.modes },
        t.offre("schedule")?.let { Envoi("climate", "set_preset_mode", mapOf("entity_id" to t.id, "preset_mode" to it)) },
    )

    private fun enAuto(avant: Appareil) = Attendu(avant.id, avant.nom) {
        ("auto" !in avant.modes || it.etat == "auto") && (avant.offre("schedule") == null || it.surPrereglage == "schedule")
    }

    private fun auto(cibles: List<String>, etats: Map<String, Appareil>): Compte {
        val (la, absents) = presents(cibles, etats)
        val possibles = la.filter { aUnAuto(it) }
        val sans = la.filter { !aUnAuto(it) }.map { it.nom }
        val remarque = introuvables(absents) + if (sans.isEmpty()) "" else " Sans mode automatique : ${sans.joinToString()}."
        if (possibles.isEmpty()) return Compte(Issue.ECHOUEE, "${remarque.trim()} Rien n'a été fait.")
        val compte = conclure(
            envoyer(possibles.flatMap(::versAuto)), possibles.map(::enAuto),
            "Chauffage en automatique.", coder(possibles),
        )
        return compte.copy(message = compte.message + remarque)
    }

    private fun finir(a: Action.FinDeDuree, etats: Map<String, Appareil>): Compte {
        val avant = decoder(a.avant).associateBy { it.id }
        // Changée entre-temps, à la main ou autrement : on n'y touche pas.
        val notres = a.cibles.filter { etats[it]?.consigne == a.consigne }
        if (notres.isEmpty()) {
            return if (a.cibles.any { etats[it]?.disponible != true }) {
                Compte(Issue.ECHOUEE, "Thermostat injoignable : le chauffage n'a pas été remis.")
            } else {
                Compte(Issue.FAITE, "La consigne avait changé entre-temps : je n'ai rien touché.")
            }
        }
        val (la, _) = presents(notres, etats)
        val envois = la.flatMap { t -> if (aUnAuto(t)) versAuto(t) else avant[t.id]?.let { commeAvant(t, it) }.orEmpty() }
        val attendus = la.map { t ->
            if (aUnAuto(t)) enAuto(t) else avant[t.id]?.let { attenduAvant(t, it) } ?: enAuto(t)
        }
        return conclure(envoyer(envois), attendus, "Fin de la durée demandée : chauffage remis.")
    }

    private fun special(t: Appareil, e: Etat) = e.prereglage
        ?.takeIf { it.lowercase().replace(' ', '_') in setOf("away", "frost_guard", "boost") && it in t.prereglages }

    private fun commeAvant(t: Appareil, e: Etat): List<Envoi> {
        val special = special(t, e)
        return when {
            special != null ->
                listOf(Envoi("climate", "set_preset_mode", mapOf("entity_id" to t.id, "preset_mode" to special)))
            e.mode == "auto" -> versAuto(t)
            e.mode == "off" -> listOf(Envoi("climate", "set_hvac_mode", mapOf("entity_id" to t.id, "hvac_mode" to "off")))
            else -> listOfNotNull(
                Envoi("climate", "set_hvac_mode", mapOf("entity_id" to t.id, "hvac_mode" to e.mode))
                    .takeIf { !t.netatmo && e.mode in t.modes && e.mode != t.etat },
                e.consigne?.let { temperature(t.id, it.coerceIn(BORNES)) },
            )
        }
    }

    private fun attenduAvant(t: Appareil, e: Etat): Attendu {
        val special = special(t, e)
        return when {
            special != null -> Attendu(t.id, t.nom) { it.prereglage == special }
            e.mode == "auto" -> enAuto(t)
            e.mode == "off" -> Attendu(t.id, t.nom) { it.etat == "off" }
            else -> Attendu(t.id, t.nom) { it.consigne == e.consigne?.coerceIn(BORNES) }
        }
    }

    private fun annuler(code: String, etats: Map<String, Appareil>): Compte {
        val avant = decoder(code).filter { it.id in permis && etats[it.id]?.disponible == true }
        if (avant.isEmpty()) return Compte(Issue.ECHOUEE, "Rien à annuler : thermostat injoignable ou plus permis.")
        val envois = avant.flatMap { commeAvant(etats.getValue(it.id), it) }
        val attendus = avant.map { attenduAvant(etats.getValue(it.id), it) }
        return conclure(envoyer(envois), attendus, "Chauffage remis comme avant.")
    }

    private data class Etat(val id: String, val mode: String, val prereglage: String?, val consigne: Double?)

    private fun coder(la: List<Appareil>) = la.joinToString("\n") {
        "${it.id}\t${it.etat}\t${it.prereglage.orEmpty()}\t${it.consigne ?: ""}"
    }

    private fun decoder(t: String) = t.split("\n").mapNotNull { ligne ->
        val c = ligne.split("\t")
        if (c.size != 4) null else Etat(c[0], c[1], c[2].ifEmpty { null }, c[3].toDoubleOrNull())
    }

    private fun noms(la: List<Appareil>) = la.joinToString { it.nom }
}

fun degres(t: Double) = (if (t % 1.0 == 0.0) t.toInt().toString() else t.toString().replace('.', ',')) + " °C"
