package fr.rc4st.assistant.observation

import fr.rc4st.assistant.cerveau.Brouillon
import fr.rc4st.assistant.cerveau.Coeur
import fr.rc4st.assistant.cerveau.Evenement
import fr.rc4st.assistant.cerveau.Sensibilite
import fr.rc4st.assistant.cerveau.Source
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private const val RECU = "msg.recu"
private const val ENVOYE = "msg.envoye"
private const val RESUME = "msg.resume"
private const val CLOS = "msg.clos"
private const val VUE = "personne.vue"
private const val IMPORTANTE = "personne.importante"
private const val ATTENTE = "msg.attente"
private const val PROPOSEE = "personne.proposee"
private const val COLIS = "colis.maj"
private const val COLIS_CLOS = "colis.clos"
private const val OUBLIEE = "obs.oubli"
private const val TOUT_OUBLIE = "obs.tout"

/** Portée par tout ce qui vient des messages : « Tout oublier » s'en sert. */
private const val TOUT = "obs"

private const val JOUR = 86_400_000L
private const val MEME_MESSAGE = 120_000L

/** Les faits sans texte (qui, quand) et les colis finis. */
const val JOURS_FAITS = 90L
const val JOURS_COLIS = 30L
private const val JOURS_SANS_NOUVELLE = 45L
private const val JOURS_SANS_LIMITE = 20L
const val JOURS_EXTRAIT_MAX = 30

private val MASQUES = setOf("sensitive notification content hidden", "contenu de notification sensible masque", "contenu masque")
private val SENSIBILITES = Sensibilite.entries.toSet()

data class ColisVu(
    val id: String, val transporteur: String?, val vendeur: String?, val code: String?,
    val limite: LocalDate?, val lieu: String?, val connu: Long,
)

/** Un message sans réponse connue. [extrait] est nul une fois effacé, ou quand Android le masque. */
data class Attente(
    val personne: String, val nom: String, val app: String, val canal: String, val at: Long, val extrait: String?,
) {
    val id get() = "$app|$personne"
}

data class Personne(val cle: String, val nom: String, val canal: String, val importante: Boolean)

/** Un proche, pas encore suivi, qui a écrit : à proposer une fois. */
data class Nouveau(val personne: String, val nom: String, val at: Long)

data class Vue(
    val colis: List<ColisVu> = emptyList(),
    val attentes: List<Attente> = emptyList(),
    val personnes: List<Personne> = emptyList(),
    val nouveaux: List<Nouveau> = emptyList(),
)

private fun Evenement.c(cle: String) = contenu?.get(cle)

/**
 * Tout ce qui vient des messages, recalculé depuis le journal : rien n'est gardé d'un démarrage à l'autre.
 * Un exemplaire sert à un lot d'opérations, sous le verrou du cerveau.
 * Ce module n'écrit jamais de chose, de règle ni de demande : un message reçu reste une donnée.
 */
class Carnet(private val coeur: Coeur, private val zone: ZoneId) {
    private val evts = ArrayList<Evenement>()
    private val rangs = HashSet<String>()
    private val fusion = Fusion()
    // Des repères sur [evts], pour ne pas tout reparcourir à chaque message d'un lot.
    private val importantes = HashSet<String>()
    private val vues = HashSet<String>()
    private val oublies = HashMap<String?, Long>()
    private var oublis = 0
    private val smsRecus = ArrayList<Evenement>()
    private val messagesColis = HashSet<String>()
    private val proposees = HashSet<String>()

    init {
        relire()
    }

    private fun relire() {
        evts.clear()
        rangs.clear()
        importantes.clear()
        vues.clear()
        oublies.clear()
        oublis = 0
        smsRecus.clear()
        messagesColis.clear()
        proposees.clear()
        fusion.vider()
        for (e in coeur.extraire(SENSIBILITES, Long.MAX_VALUE)) {
            if (e.type.startsWith("msg.") || e.type.startsWith("personne.") ||
                e.type.startsWith("colis.") || e.type.startsWith("obs.")
            ) {
                noter(e)
            }
        }
    }

    private fun noter(e: Evenement) {
        evts.add(e)
        rangs.add(e.id)
        when (e.type) {
            IMPORTANTE -> if (e.c("oui") == "oui") importantes.add(e.c("p")!!) else importantes.remove(e.c("p"))
            VUE -> vues.add(e.c("p")!!)
            PROPOSEE -> proposees.add(e.c("p")!!)
            OUBLIEE, TOUT_OUBLIE -> {
                oublis++
                // Sans « p » : tout.
                oublies.merge(e.c("p"), e.survenu, ::maxOf)
            }
            RECU -> if (e.c("canal") == "sms") smsRecus.add(e)
        }
        when (e.type) {
            COLIS -> {
                e.c("message")?.let(messagesColis::add)
                fusion.reprendre(e.c("id")!!, info(e), e.survenu)
            }
            COLIS_CLOS -> fusion.clore(e.c("id")!!)
        }
    }

    /** Faux si le journal connaissait déjà cette référence (même effacée depuis). */
    private fun ecrire(
        source: String, ref: String?, type: String, at: Long, recu: Long, contenu: Map<String, String?>,
        entites: List<String>,
    ): Boolean {
        val e = coeur.recevoir(
            Brouillon(
                at, recu, Source("obs.$source", ref), type,
                contenu.mapNotNull { (k, v) -> v?.let { k to it } }.toMap(), entites,
                // Sous le seuil des sens : ils n'en tirent rien.
                Sensibilite.PRIVE, 0.5,
            ),
        )
        if (e.contenu == null || e.id in rangs) return false
        noter(e)
        return true
    }

    private fun jour(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toEpochDay()

    private fun qui(personne: String) = "qui:" + sceau("personne", personne)

    /** Ce qui précède un « Oublier » ne revient pas, même relu depuis le téléphone. */
    private fun oublie(personne: String?, at: Long): Boolean {
        val tout = oublies[null]
        val elle = personne?.let { oublies[sceau("personne", it)] }
        return (tout != null && at <= tout) || (elle != null && at <= elle)
    }

    private class Message(
        val source: String, val ref: String, val app: String, val canal: String, val qui: String,
        val texte: String, val at: Long, val envoye: Boolean, val groupe: Boolean, val connu: Boolean,
    )

    fun notification(n: NotificationBrute, maintenant: Long): Boolean {
        val at = minOf(n.at, maintenant)
        val texte = nettoyer(n.texte)
        val quand = if (n.horodate) "$at" else "j${jour(at)}"
        val ref = sceau(n.paquet, clePersonne(n.qui), texte, quand, "${n.envoye}")
        return recevoir(
            Message("notif", ref, n.paquet, n.canal, n.qui, texte, at, n.envoye, n.groupe, n.connu), maintenant,
        )
    }

    fun sms(s: SmsBrut, app: String, maintenant: Long): Boolean {
        val at = minOf(s.at, maintenant)
        return recevoir(
            Message("sms", "${s.id}:${s.at}", app, "sms", s.nom ?: s.numero, nettoyer(s.texte), at, s.envoye, false, s.connu),
            maintenant,
        )
    }

    private fun recevoir(m: Message, maintenant: Long): Boolean {
        val masque = simplifier(m.texte).trim('.', ' ') in MASQUES
        val texte = if (masque) "" else m.texte
        val nom = nomPropre(m.qui)
        val p = clePersonne(m.qui)
        val connu = m.connu || p in importantes
        val suspect = !m.envoye && !connu && hameconnage(texte)
        // Un proche qui parle d'un colis reste une conversation ; un lien piégé n'est jamais un colis.
        if (!m.envoye && !connu && !m.groupe && !suspect) {
            lireColis(nettoyer(m.qui, 100), texte, m.at, zone)?.let { return colis(m, it, maintenant) }
        }
        // Les groupes n'attendent jamais de réponse : rien n'en est gardé.
        if (m.groupe || p.isEmpty() || suspect || oublie(p, m.at)) return false
        var neuf = false
        if (!m.envoye && p !in vues) {
            // La génération permet de revoir quelqu'un après l'avoir oublié.
            neuf = ecrire(
                "personne", "$oublis:$p", VUE, m.at, maintenant,
                mapOf("p" to p, "nom" to nom, "app" to m.app, "canal" to m.canal), listOf(TOUT, qui(p)),
            )
        }
        // Le texte et les dates ne sont gardés que pour les personnes cochées.
        if (p !in importantes) return attendre(m, p, nom, texte, maintenant) || neuf
        if (jour(m.at) < jour(maintenant) - JOURS_FAITS) return neuf
        if (m.envoye) {
            return ecrire(
                m.source, m.ref, ENVOYE, m.at, maintenant, mapOf("p" to p, "app" to m.app, "canal" to m.canal),
                listOf(TOUT, qui(p), "v:${jour(m.at)}"),
            ) || neuf
        }
        val extrait = couper(masquer(texte), EXTRAIT_MAX)
        // Le même SMS vu par sa notification et par la lecture des SMS.
        val double = m.canal == "sms" && smsRecus.any {
            it.source.connecteur != "obs.${m.source}" &&
                kotlin.math.abs(it.survenu - m.at) <= MEME_MESSAGE && memeTexte(it.c("texte").orEmpty(), extrait)
        }
        if (double) return neuf
        return ecrire(
            m.source, m.ref, RECU, m.at, maintenant,
            mapOf("p" to p, "nom" to nom, "app" to m.app, "canal" to m.canal, "texte" to extrait.ifEmpty { null }),
            listOf(TOUT, qui(p), "j:${jour(m.at)}"),
        ) || neuf
    }

    /**
     * Le premier message d'un proche pas encore suivi : gardé un jour, le temps de proposer de le suivre.
     * Jamais un groupe ni un numéro sans nom.
     */
    private fun attendre(m: Message, p: String, nom: String, texte: String, maintenant: Long): Boolean {
        if (m.envoye || !m.connu || p in proposees || normaliserNumero(m.qui) != null) return false
        if (maintenant - m.at >= JOUR) return false
        ecrire(
            "geste", null, PROPOSEE, m.at, maintenant, mapOf("p" to p), listOf(TOUT, qui(p)),
        )
        return ecrire(
            "attente", m.ref, ATTENTE, m.at, maintenant,
            mapOf(
                "p" to p, "nom" to nom, "app" to m.app, "canal" to m.canal,
                "texte" to couper(masquer(texte), EXTRAIT_MAX).ifEmpty { null }, "source" to m.source, "ref" to m.ref,
            ),
            listOf(TOUT, qui(p), attente(p)),
        )
    }

    private fun attente(p: String) = "att:" + sceau("personne", p)

    /** Oui : la personne est suivie et son message paraît. Non : le texte part, et on ne demande plus. */
    fun repondreNouveau(personne: String, oui: Boolean, maintenant: Long) {
        val gardes = evts.filter { it.type == ATTENTE && it.c("p") == personne }
        if (oui) {
            importante(personne, true, maintenant)
            for (e in gardes) {
                ecrire(
                    e.c("source")!!, e.c("ref"), RECU, e.survenu, maintenant,
                    mapOf(
                        "p" to personne, "nom" to e.c("nom"), "app" to e.c("app"), "canal" to e.c("canal"),
                        "texte" to e.c("texte"),
                    ),
                    listOf(TOUT, qui(personne), "j:${jour(e.survenu)}"),
                )
            }
        }
        if (gardes.isNotEmpty()) {
            effacer(attente(personne), maintenant)
            relire()
        }
    }

    private fun memeTexte(a: String, b: String): Boolean {
        val x = simplifier(a).filter(Char::isLetterOrDigit)
        val y = simplifier(b).filter(Char::isLetterOrDigit)
        // Une notification masquée ou tronquée.
        return x.isEmpty() || y.isEmpty() || x == y || (minOf(x.length, y.length) >= 20 && (x.startsWith(y) || y.startsWith(x)))
    }

    private fun info(e: Evenement) = InfoColis(
        e.c("transporteur"), e.c("vendeur"), e.c("etat")?.let(EtatColis::valueOf), e.c("numero"), e.c("code"),
        e.c("limite")?.let(LocalDate::parse), e.c("lieu"),
    )

    private fun colis(m: Message, lu: InfoColis, maintenant: Long): Boolean {
        if (oublie(null, m.at) || jour(m.at) < jour(maintenant) - JOURS_SANS_NOUVELLE) return false
        // Le même message, déjà rangé : ne pas le confronter une seconde fois.
        val message = sceau(m.source, m.ref)
        if (message in messagesColis) return false
        val suivi = fusion.integrer(lu, m.at) ?: return false
        val i = suivi.info
        val ref = sceau(suivi.id, "${i.etat}", "${i.code}", "${i.limite}", "${i.numero}", "${i.lieu}")
        return ecrire(
            "colis", ref, COLIS, m.at, maintenant,
            mapOf(
                "id" to suivi.id, "transporteur" to i.transporteur, "vendeur" to i.vendeur, "etat" to i.etat?.name,
                "numero" to i.numero, "code" to i.code, "limite" to i.limite?.toString(), "lieu" to i.lieu,
                "message" to message,
            ),
            listOf(TOUT, suivi.id),
        )
    }

    private fun colisOuverts(maintenant: Long): List<ColisVu> {
        val clos = evts.filter { it.type == COLIS_CLOS }.map { it.c("id") }.toSet()
        val aujourdhui = LocalDate.ofEpochDay(jour(maintenant))
        return evts.filter { it.type == COLIS }.groupBy { it.c("id")!! }.mapNotNull { (id, liste) ->
            val dernier = liste.last()
            val i = info(dernier)
            val vu = liste.maxOf { it.survenu }
            // Les simples étapes d'acheminement ne se montrent pas.
            val aRetirer = i.etat != EtatColis.LIVRE && (i.etat == EtatColis.RELAIS || i.code != null)
            val encore = i.limite?.let { !it.isBefore(aujourdhui) } ?: (maintenant - vu < JOURS_SANS_LIMITE * JOUR)
            if (id in clos || !aRetirer || !encore) return@mapNotNull null
            val connu = liste.firstOrNull { it.c("limite") == i.limite?.toString() }?.recu ?: dernier.recu
            ColisVu(id, i.transporteur, i.vendeur, i.code, i.limite, i.lieu, connu)
        }.sortedWith(compareBy<ColisVu> { it.limite ?: LocalDate.MAX }.thenBy { it.connu })
    }

    /**
     * Un rappel par colis, la veille de la date limite à 10 h ; connu plus tard, aussitôt.
     * L'heure ne dépend que du journal : la recalculer ne le fait pas resonner.
     */
    fun rappels(maintenant: Long): List<Pair<ColisVu, Long>> = colisOuverts(maintenant).mapNotNull { c ->
        val limite = c.limite ?: return@mapNotNull null
        val veille = ZonedDateTime.of(limite.minusDays(1), LocalTime.of(10, 0), zone).toInstant().toEpochMilli()
        val quand = maxOf(veille, c.connu + MEME_MESSAGE)
        if (jour(quand) > limite.toEpochDay()) null else c to quand
    }

    fun vue(maintenant: Long): Vue {
        val messages = evts.filter { it.type == RECU || it.type == RESUME }
        val envoyes = HashMap<String, Long>()
        val clos = HashMap<String, Long>()
        for (e in evts) {
            when (e.type) {
                ENVOYE -> envoyes.merge(e.c("p")!!, e.survenu, ::maxOf)
                CLOS -> clos.merge("${e.c("app")}|${e.c("p")}", e.c("jusqu")!!.toLong(), ::maxOf)
            }
        }
        val attentes = messages.filter { it.c("p") in importantes }
            .groupBy { "${it.c("app")}|${it.c("p")}" }
            .mapNotNull { (id, liste) ->
                // À heure égale, le message garde son texte ; le résumé n'en a pas.
                val dernier = liste.maxWith(compareBy<Evenement> { it.survenu }.thenBy { it.type == RECU })
                val p = dernier.c("p")!!
                if (dernier.survenu <= (envoyes[p] ?: Long.MIN_VALUE) || dernier.survenu <= (clos[id] ?: Long.MIN_VALUE)) {
                    null
                } else {
                    Attente(p, dernier.c("nom")!!, dernier.c("app")!!, dernier.c("canal")!!, dernier.survenu, dernier.c("texte"))
                }
            }
            .sortedByDescending { it.at }
        val personnes = evts.filter { it.type == VUE }.map {
            val p = it.c("p")!!
            Personne(p, it.c("nom")!!, it.c("canal")!!, p in importantes)
        }.distinctBy { it.cle }.sortedWith(compareBy<Personne> { !it.importante }.thenBy { simplifier(it.nom) })
        val nouveaux = evts.filter { it.type == ATTENTE && maintenant - it.survenu < JOUR && it.c("p") !in importantes }
            .map { Nouveau(it.c("p")!!, it.c("nom")!!, it.survenu) }.sortedByDescending { it.at }
        return Vue(colisOuverts(maintenant), attentes, personnes, nouveaux)
    }

    fun importante(personne: String, oui: Boolean, maintenant: Long) {
        if ((personne in importantes) == oui) return
        ecrire(
            "geste", null, IMPORTANTE, maintenant, maintenant, mapOf("p" to personne, "oui" to if (oui) "oui" else "non"),
            listOf(TOUT, qui(personne)),
        )
    }

    /** « Répondu » comme « Pas important » : ce message n'attend plus. */
    fun clore(attente: Attente, maintenant: Long) {
        ecrire(
            "geste", null, CLOS, maintenant, maintenant,
            mapOf("p" to attente.personne, "app" to attente.app, "jusqu" to "${attente.at}"),
            listOf(TOUT, qui(attente.personne), "v:${jour(maintenant)}"),
        )
    }

    /** « Retiré » ou « Ce n'est pas un colis » : il ne revient pas. */
    fun cloreColis(id: String, maintenant: Long) {
        ecrire("geste", null, COLIS_CLOS, maintenant, maintenant, mapOf("id" to id), listOf(TOUT, id))
    }

    /** Efface d'un coup (une seule réécriture) tout ce qui porte cette marque. */
    private fun effacer(marque: String, maintenant: Long) {
        coeur.oublierEntite(marque, maintenant)
    }

    private fun presente(marque: String) = evts.any { marque in it.entites }

    fun oublierPersonne(personne: String, maintenant: Long) {
        val marque = qui(personne)
        if (!presente(marque)) return
        effacer(marque, maintenant)
        ecrire("geste", null, OUBLIEE, maintenant, maintenant, mapOf("p" to sceau("personne", personne)), emptyList())
        relire()
    }

    fun toutOublier(maintenant: Long) {
        if (presente(TOUT)) effacer(TOUT, maintenant)
        ecrire("geste", null, TOUT_OUBLIE, maintenant, maintenant, emptyMap(), emptyList())
        relire()
    }

    /**
     * Efface le texte des messages plus vieux que [joursExtrait] (au plus 30), après avoir gardé qui et quand ;
     * puis les faits de plus de 90 jours et les colis finis depuis 30 jours. Vrai s'il y a eu du travail.
     */
    fun purger(joursExtrait: Int, maintenant: Long): Boolean {
        val aujourdhui = jour(maintenant)
        val limite = aujourdhui - joursExtrait.coerceIn(1, JOURS_EXTRAIT_MAX)
        fun marques(prefixe: String, avant: Long) = evts.flatMap { e -> e.entites }
            .filter { it.startsWith(prefixe) && it.substringAfter(':').toLong() <= avant }.toSet()

        val vieux = marques("j:", limite)
        val faits = marques("v:", aujourdhui - JOURS_FAITS)
        val clos = evts.filter { it.type == COLIS_CLOS && maintenant - it.survenu >= JOURS_COLIS * JOUR }.map { it.c("id")!! }
        val muets = evts.filter { it.type == COLIS }.groupBy { it.c("id")!! }
            .filterValues { l -> l.all { maintenant - it.survenu >= JOURS_SANS_NOUVELLE * JOUR } }.keys
        val colis = (clos + muets).toSet()
        // Proposé et resté sans réponse un jour : le texte part.
        val attentes = evts.filter { it.type == ATTENTE && maintenant - it.survenu >= JOUR }.map { attente(it.c("p")!!) }.toSet()
        if (vieux.isEmpty() && faits.isEmpty() && colis.isEmpty() && attentes.isEmpty()) return false

        // Le dernier « qui, quand » de chaque conversation, avant d'effacer le texte.
        evts.filter { e -> e.type == RECU && e.entites.any { it in vieux } }
            .groupBy { "${it.c("app")}|${it.c("p")}" }
            .forEach { (cle, liste) ->
                val d = liste.maxBy { it.survenu }
                if (jour(d.survenu) > aujourdhui - JOURS_FAITS) {
                    ecrire(
                        "resume", "$cle:${d.survenu}", RESUME, d.survenu, maintenant,
                        mapOf("p" to d.c("p"), "nom" to d.c("nom"), "app" to d.c("app"), "canal" to d.c("canal")),
                        listOf(TOUT, qui(d.c("p")!!), "v:${jour(d.survenu)}"),
                    )
                }
            }
        (vieux + faits + colis + attentes).filter(::presente).forEach { marque ->
            effacer(marque, maintenant)
        }
        relire()
        return true
    }
}
