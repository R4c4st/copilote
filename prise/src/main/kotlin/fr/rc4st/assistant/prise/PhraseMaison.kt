package fr.rc4st.assistant.prise

import java.text.Normalizer
import java.time.ZoneId

/*
 * Les demandes pour la maison, lues sur le téléphone, sans IA.
 * La phrase entière doit en être une ; au moindre doute, on propose, on n'agit pas.
 * Les noms des appareils sont des données : on les compare, on ne les lit jamais comme une demande.
 */

/** Un appareil permis. [id] commence par « light. », « switch. », « scene. » ou « climate. ». */
data class Candidat(val id: String, val nom: String, val piece: String = "")

sealed interface GesteMaison {
    data class Eclairer(val ids: List<String>, val allumer: Boolean, val intensite: Int? = null) : GesteMaison
    data class Scene(val id: String) : GesteMaison
    data class Regler(val ids: List<String>, val degres: Double, val minutes: Int?) : GesteMaison
    /** Aussi « je rentre » : le chauffage seulement, jamais une lumière. */
    data class Auto(val ids: List<String>) : GesteMaison
    data class Combien(val ids: List<String>) : GesteMaison
    /** « je pars ». */
    data object Partir : GesteMaison
}

data class Choix(val libelle: String, val geste: GesteMaison)

sealed interface Comprise {
    data class Faire(val geste: GesteMaison) : Comprise
    /** Peut-être une chose à noter : on demande « Noter ou faire ? ». */
    data class Douter(val choix: Choix) : Comprise
    /** Plusieurs appareils répondent à ce nom. */
    data class Choisir(val choix: List<Choix>) : Comprise
    data class Introuvable(val message: String) : Comprise
    /** Une action demandée pour plus tard : elle n'existe pas encore, on la note. */
    data object PlusTard : Comprise
}

/** Nul : ce n'est pas une demande pour la maison, c'est une chose à noter. */
fun comprendreMaison(phrase: String, appareils: List<Candidat>, maintenant: Long, zone: ZoneId): Comprise? {
    val simple = simplifier(phrase)
    if (RAPPEL.containsMatchIn(simple)) return null
    val lecteur = LecteurMaison(appareils)
    val directe = lecteur.lire(simple)
    if (directe != null && directe !is Comprise.Introuvable) return directe
    val analyse = analyser(phrase, maintenant, zone)
    if (analyse.prevue == null) return directe
    val sansDate = simplifier(analyse.titre)
    // « je rentre à 18h » reste une simple chose datée : rien à signaler.
    if (sansDate.startsWith("je ")) return null
    val sans = lecteur.lire(sansDate)
    return if (sans == null || sans is Comprise.Introuvable) directe else Comprise.PlusTard
}

private val RAPPEL = Regex("^(?:rappelle|rappelez|fais[- ]moi penser|pense )")
private val POLITESSES = Regex("(?:,? (?:s'il te plait|s'il vous plait|stp|svp|merci)| maintenant| tout de suite)$")

/** Minuscules, sans accents, sans ponctuation finale ni politesse. */
private fun simplifier(s: String): String {
    var t = Normalizer.normalize(s.lowercase().replace('’', '\''), Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        .replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', '?', ' ')
    while (true) {
        val court = t.replace(POLITESSES, "").removePrefix("s'il te plait ").removePrefix("s'il vous plait ")
        if (court == t) return t
        t = court.trimEnd(',', ' ')
    }
}

private val DEMANDE_POLIE = Regex("^(?:est-ce que )?(?:tu peux|peux[- ]tu|tu pourrais|pourrais[- ]tu)(?: me)? ")
private val DEVOIR = Regex("^(?:il faut|faut|je dois|on doit) ")
private const val ALLUMER = "allume|allumes|allumez|rallume|rallumez"
private const val ETEINDRE = "eteins|eteint|eteignez|coupe|coupez"
private const val INFINITIF_ALLUMER = "allumer|rallumer"
private const val INFINITIF_ETEINDRE = "eteindre|couper"
private val BASCULE = Regex("^($ALLUMER|$ETEINDRE|$INFINITIF_ALLUMER|$INFINITIF_ETEINDRE)(?:[- ]moi)? (.+)$")
private val ACTIF = Regex("^(?:$ALLUMER|$ETEINDRE)$")

private const val REGLER = "mets|met|mettez|mettre|baisse|baissez|baisser|monte|montez|monter|regle|reglez|regler|passe|passez|passer"
private val INTENSITE = Regex("^(?:($REGLER)(?:[- ]moi)? )?(.+?) a (\\d{1,3}) ?(?:%|pour ?cent)$")

private val SCENE = Regex(
    "^(?:(lance|lancez|lancer|active|activez|activer|mets|met|mettez|demarre|demarrez)(?:[- ]moi)? )?" +
        "(?:la |l')?(?:scene|ambiance) (.+)$",
)
private val LANCER = Regex("^(?:lance|lancez|active|activez) (?:la |le |l')?(.+)$")

private val NOMBRES_DUREE = mapOf(
    "un" to 1, "une" to 1, "deux" to 2, "trois" to 3, "quatre" to 4, "cinq" to 5, "six" to 6,
    "sept" to 7, "huit" to 8, "neuf" to 9, "dix" to 10, "douze" to 12,
)
private val N = "\\d{1,3}|" + NOMBRES_DUREE.keys.joinToString("|")
private val DUREE = "(?:(une demi[- ]heure)|(?:($N) ?(?:heures?|h)(?: ?(?:et )?(demie?|\\d{1,2}))?)|(?:($N) ?(?:minutes?|mins?|mn)))"
private const val PIECE = "(?: (?:du|de la|de l'|dans le|dans la|dans l'|au|a la) ?([\\p{L} '-]+?))?"
private val TEMPERATURE = Regex(
    "^(?:($REGLER|chauffe|chauffez|chauffer)(?:[- ]moi)? )?" +
        "(?:(le chauffage|les radiateurs|le radiateur|le thermostat|la temperature)$PIECE (?:a |sur )?|a )?" +
        "(\\d{1,2}(?:[.,]5| et demi)?) ?(degres?|°c|°)?$PIECE(?: (?:pendant|pour|durant) $DUREE)?$",
)
private val AUTOMATIQUE = Regex(
    "^(?:(remets|remet|remettez|remettre|mets|met|mettez|mettre|passe|passez|passer) )?" +
        "(?:le chauffage|les radiateurs|le radiateur|le thermostat|chauffage)$PIECE " +
        "(?:en |sur )?(?:mode )?(?:le )?(?:automatique|auto|programme|planning)$",
)
private val COMBIEN = Regex(
    "^(?:il fait combien|combien il fait|combien fait[- ]il|quelle temperature(?: fait[- ]il| il fait| est[- ]il)?|" +
        "quelle est la temperature)(?: (?:ici|a la maison|chez moi))?$PIECE(?: (?:ici|a la maison|chez moi))?$",
)
private val PARTIR = Regex("^(?:je pars|je m'en vais|je pars de la maison|je quitte la maison)$")
private val RENTRER = Regex("^(?:je rentre|je rentre a la maison|je rentre chez moi)$")

// Les mots d'un nom qui ne distinguent rien.
private val VIDES = setOf("le", "la", "les", "l", "de", "du", "des", "d", "au", "aux", "a", "dans", "en", "mon", "ma", "mes", "un", "une")
private val LUMIERE = setOf("lumiere", "eclairage", "luminaire", "ampoule")
private val GENERIQUES = LUMIERE + "lampe" + "prise"

private fun mots(s: String): Set<String> = simplifier(s).split(Regex("[^\\p{L}\\p{N}]+"))
    .filter { it.isNotEmpty() && it !in VIDES }
    .map { if (it.length > 3 && it.endsWith('s')) it.dropLast(1) else it }
    .toSet()

private class LecteurMaison(appareils: List<Candidat>) {
    private val lumieres = appareils.filter { it.id.startsWith("light.") }
    private val prises = appareils.filter { it.id.startsWith("switch.") }
    private val scenes = appareils.filter { it.id.startsWith("scene.") }
    private val thermostats = appareils.filter { it.id.startsWith("climate.") }

    fun lire(phrase: String): Comprise? {
        val polie = DEMANDE_POLIE.find(phrase)
        val devoir = DEVOIR.find(phrase)
        val reste = phrase.substring((polie ?: devoir)?.range?.last?.plus(1) ?: 0)
        val comprise = demande(reste, polie != null) ?: return null
        // « il faut éteindre… » ressemble autant à une chose à noter.
        return if (devoir != null && comprise is Comprise.Faire) douter(comprise.geste) else comprise
    }

    private fun demande(p: String, polie: Boolean): Comprise? {
        if (PARTIR.matches(p)) return Comprise.Faire(GesteMaison.Partir)
        if (p == "je sors") return douter(GesteMaison.Partir)
        if (RENTRER.matches(p)) return Comprise.Faire(GesteMaison.Auto(thermostats.map { it.id }))
        if (p == "je suis rentre") return douter(GesteMaison.Auto(thermostats.map { it.id }))
        return combien(p) ?: automatique(p) ?: scene(p) ?: intensite(p, polie) ?: temperature(p, polie) ?: bascule(p, polie)
    }

    private fun douter(geste: GesteMaison) = Comprise.Douter(Choix(libelle(geste), geste))

    private fun libelle(g: GesteMaison): String {
        fun noms(ids: List<String>) = when {
            ids.size == 1 -> (lumieres + prises + thermostats + scenes).first { it.id == ids.single() }.nom
            ids.all { it.startsWith("light.") } -> "les lumières"
            else -> "${ids.size} appareils"
        }
        return when (g) {
            is GesteMaison.Eclairer -> when {
                g.intensite != null -> "Mettre ${noms(g.ids)} à ${g.intensite} %"
                g.allumer -> "Allumer ${noms(g.ids)}"
                else -> "Éteindre ${noms(g.ids)}"
            }
            is GesteMaison.Scene -> "Lancer ${noms(listOf(g.id))}"
            is GesteMaison.Regler -> "Chauffer à ${g.degres.toString().removeSuffix(".0").replace('.', ',')} °C"
            is GesteMaison.Auto -> "Chauffage en automatique"
            is GesteMaison.Combien -> "Voir la température"
            GesteMaison.Partir -> "Faire « je pars »"
        }
    }

    /** Les thermostats de [piece] (tous si elle est vide) ; nul si la pièce ne dit rien. */
    private fun thermostatsDe(piece: String): List<Candidat>? {
        val q = mots(piece) - "chauffage" - "thermostat" - "radiateur" - "maison" - "appartement"
        if (q.isEmpty()) return thermostats
        return thermostats.filter { (mots(it.nom) + mots(it.piece)).containsAll(q) }.ifEmpty { null }
    }

    private fun combien(p: String): Comprise? {
        val m = COMBIEN.find(p) ?: return null
        val la = thermostatsDe(m.groupValues[1]) ?: return null
        return Comprise.Faire(GesteMaison.Combien(la.map { it.id }))
    }

    /** Un seul thermostat, ou tous : s'il y en a plusieurs sans pièce dite, on demande. */
    private fun surThermostats(piece: String, sur: Boolean, geste: (List<String>) -> GesteMaison): Comprise {
        val la = thermostatsDe(piece).orEmpty()
        if (la.isEmpty()) return Comprise.Introuvable("Aucun thermostat permis ne correspond.")
        if (la.size == 1) {
            val g = geste(listOf(la.single().id))
            return if (sur) Comprise.Faire(g) else douter(g)
        }
        return Comprise.Choisir(distinguer(la).map { (c, nom) -> Choix(nom, geste(listOf(c.id))) } + Choix("Tous", geste(la.map { it.id })))
    }

    private fun automatique(p: String): Comprise? {
        val g = (AUTOMATIQUE.find(p) ?: return null).groupValues
        val la = thermostatsDe(g[2]) ?: return Comprise.Introuvable("Aucun thermostat permis ne correspond.")
        if (g[1].isNotEmpty()) return Comprise.Faire(GesteMaison.Auto(la.map { it.id }))
        return douter(GesteMaison.Auto(la.map { it.id }))
    }

    private fun temperature(p: String, polie: Boolean): Comprise? {
        val g = (TEMPERATURE.find(p) ?: return null).groupValues
        val verbe = g[1]
        val chauffage = g[2].isNotEmpty()
        val degres = g[4].replace(" et demi", ".5").replace(',', '.').toDouble()
        val unite = g[5].isNotEmpty()
        val piece = g[3].ifEmpty { g[6] }
        fun n(s: String) = s.toIntOrNull() ?: NOMBRES_DUREE.getValue(s)
        val minutes = when {
            g[7].isNotEmpty() -> 30
            g[8].isNotEmpty() -> n(g[8]) * 60 + when {
                g[9].startsWith("demi") -> 30
                else -> g[9].toIntOrNull() ?: 0
            }
            g[10].isNotEmpty() -> n(g[10])
            else -> null
        }
        if (verbe.isEmpty() && !chauffage && !unite) return null
        // « mets 21 » seul ne dit pas de quoi l'on parle.
        val clair = chauffage || unite || (minutes != null && degres in 7.0..24.0)
        if (thermostatsDe(piece) == null) return if (clair) Comprise.Introuvable("Aucun thermostat permis ne correspond.") else null
        if (!clair && (degres !in 7.0..24.0 || thermostats.isEmpty())) return null
        val sur = clair && (verbe.isNotEmpty() || polie)
        return surThermostats(piece, sur) { GesteMaison.Regler(it, degres, minutes) }
    }

    private fun scene(p: String): Comprise? {
        SCENE.find(p)?.let { m ->
            val la = parNom(m.groupValues[2], scenes)
            return when (la.size) {
                0 -> Comprise.Introuvable("Aucune scène permise ne s'appelle ainsi.")
                1 -> GesteMaison.Scene(la.single().id).let { if (m.groupValues[1].isEmpty()) douter(it) else Comprise.Faire(it) }
                else -> Comprise.Choisir(distinguer(la).map { (c, nom) -> Choix(nom, GesteMaison.Scene(c.id)) })
            }
        }
        // « lance Lecture », sans le mot « scène » : peut-être.
        val nom = LANCER.find(p)?.groupValues?.get(1) ?: return null
        val la = scenes.filter { mots(it.nom) == mots(nom) }
        return la.singleOrNull()?.let { douter(GesteMaison.Scene(it.id)) }
    }

    private fun parNom(nom: String, parmi: List<Candidat>): List<Candidat> {
        val q = mots(nom)
        if (q.isEmpty()) return emptyList()
        return parmi.filter { mots(it.nom) == q }.ifEmpty { parmi.filter { mots(it.nom).containsAll(q) } }
    }

    /** Les appareils désignés, et s'ils le sont au pluriel ; nul si la phrase ne parle pas de la maison. */
    private fun cibles(cible: String): Pair<List<Candidat>, Boolean>? {
        if (cible in setOf("tout", "toute la maison", "toutes les lumieres", "toutes les lampes", "les lumieres", "tout partout")) {
            return lumieres to true
        }
        val q = mots(cible)
        if (q.isEmpty()) return null
        val tous = lumieres + prises
        val pluriel = cible.startsWith("les ") || cible.startsWith("toutes ") || cible.startsWith("tous ")
        tous.filter { mots(it.nom) == q }.takeIf { it.isNotEmpty() }?.let { return it to pluriel }
        val generiques = q intersect GENERIQUES
        val precis = q - GENERIQUES - "toute" - "tou"
        val portee = when {
            generiques.any { it in LUMIERE } -> lumieres
            "prise" in generiques -> prises
            "lampe" in generiques -> lumieres + prises.filter { "lampe" in mots(it.nom) || precis.isNotEmpty() && mots(it.nom).containsAll(precis) }
            else -> tous
        }
        val la = if (precis.isEmpty()) portee else portee.filter { (mots(it.nom) + mots(it.piece)).containsAll(precis) }
        if (la.isEmpty()) {
            return if (generiques.isNotEmpty()) emptyList<Candidat>() to pluriel else null
        }
        // Un nom qui dit exactement cela l'emporte : « la lampe du salon » désigne « Salon ».
        val exacts = if (pluriel || precis.isEmpty()) emptyList() else la.filter { mots(it.nom) - GENERIQUES == precis }
        return (if (exacts.size == 1) exacts else la) to pluriel
    }

    private fun surAppareils(cible: String, sur: Boolean, geste: (List<String>) -> GesteMaison): Comprise? {
        val (la, pluriel) = cibles(cible) ?: return null
        if (la.isEmpty()) return Comprise.Introuvable("Je ne trouve pas « $cible » parmi les appareils permis.")
        if (la.size == 1 || pluriel) {
            val g = geste(la.map { it.id })
            return if (sur) Comprise.Faire(g) else douter(g)
        }
        val choix = distinguer(la).map { (c, nom) -> Choix(nom, geste(listOf(c.id))) }
        val toutes = if (la.all { it.id.startsWith("light.") }) listOf(Choix("Toutes", geste(la.map { it.id }))) else emptyList()
        return Comprise.Choisir(choix + toutes)
    }

    private fun intensite(p: String, polie: Boolean): Comprise? {
        val g = (INTENSITE.find(p) ?: return null).groupValues
        val pct = g[3].toInt()
        if (pct > 100) return null
        val verbe = g[1]
        // « baisser » est aussi le verbe d'une chose à noter.
        val sur = verbe.isNotEmpty() && (polie || !verbe.endsWith("er") || verbe.endsWith("ez")) && verbe != "mettre"
        return surAppareils(g[2], sur) {
            if (pct == 0) GesteMaison.Eclairer(it, false) else GesteMaison.Eclairer(it, true, pct)
        }
    }

    private fun bascule(p: String, polie: Boolean): Comprise? {
        val (verbe, cible) = (BASCULE.find(p) ?: return null).destructured
        val allumer = Regex("$ALLUMER|$INFINITIF_ALLUMER").matches(verbe)
        return surAppareils(cible, polie || ACTIF.matches(verbe)) { GesteMaison.Eclairer(it, allumer) }
    }
}

/** Assez pour distinguer deux appareils du même nom : la pièce, puis l'identifiant. */
fun distinguer(la: List<Candidat>): List<Pair<Candidat, String>> = la.map { c ->
    val memes = la.filter { it.nom == c.nom }
    c to when {
        memes.size == 1 -> c.nom
        c.piece.isNotEmpty() && memes.count { it.piece == c.piece } == 1 -> "${c.nom} (${c.piece})"
        else -> "${c.nom} (${c.id.substringAfter('.')})"
    }
}
