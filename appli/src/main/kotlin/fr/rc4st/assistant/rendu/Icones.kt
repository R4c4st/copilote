package fr.rc4st.assistant.rendu

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.zip.Inflater

/*
 * La bibliothèque d'icônes, sans réseau : le fichier `icones.bin` fabriqué par `outils/icones/convertir.py`.
 * « ALMI », un octet de version, la taille de l'index, l'index comprimé, puis un dessin comprimé par icône.
 * Une ligne d'index : nom, geste, mots français (;), mots anglais (; le premier est le nom d'origine), taille.
 */

private const val CASES = 625

private class Fiche(
    val nom: String,
    val geste: String,
    val francais: List<String>,
    val anglais: List<String>,
    val debut: Int,
    val taille: Int,
) {
    val id = anglais.first()
    val motsDuNom = id.split('-', ' ')
    val motsAnglais = (motsDuNom + anglais.flatMap { it.split(' ', '-') }).toSet()
}

/** Des mots trop larges : seuls, ils ne choisissent pas d'icône. Ceux d'un rendez-vous servent en dernier recours. */
private val VAGUES = setOf(
    "rendez vous", "rdv", "reservation", "appointment", "date", "planning", "agenda", "sante", "travail", "bureau",
    "message", "heure", "temps", "route", "trajet", "partir", "pause", "repas", "rappel", "rappeler", "semaine",
    "acheter", "prendre", "magasin", "ecran", "vue", "classe", "cours", "note", "non", "but", "code", "important",
    "info", "voir", "savoir", "port", "nuit", "soir", "envoyer", "lancer", "attendre", "chercher", "trouver",
    "regarder", "ecrire", "noter", "mer", "coupe", "direction", "fermer", "arreter", "prix", "etape",
)
private val RENDEZ_VOUS = setOf("rendez vous", "rdv")

/** Minuscules, sans accents, mots séparés d'une espace. */
fun net(texte: String): String =
    Normalizer.normalize(texte.lowercase().replace("œ", "oe"), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

private fun decomprimer(octets: ByteArray, debut: Int, taille: Int): ByteArray {
    val i = Inflater()
    i.setInput(octets, debut, taille)
    val sortie = ByteArrayOutputStream()
    val tampon = ByteArray(4096)
    while (!i.finished()) {
        val n = i.inflate(tampon)
        require(n > 0 || i.finished()) { "icônes abîmées" }
        sortie.write(tampon, 0, n)
    }
    i.end()
    return sortie.toByteArray()
}

/**
 * L'icône d'une chose, dans cet ordre : les mots français du téléphone ; sinon les mots anglais proposés par
 * l'intelligence, retenus pour la fois suivante ; sinon aucune. [lire] et [ecrire] gardent les associations,
 * sous une empreinte : le titre lui-même n'est pas écrit.
 */
class ChoixIcone(
    private val bibliotheque: Bibliotheque,
    private val lire: (String) -> String?,
    private val ecrire: (String, String) -> Unit,
) {
    /** [recue] : la chose vient d'un message reçu ; elle n'a jamais d'icône, et rien n'en est retenu. */
    fun dessin(titre: String, propose: String? = null, recue: Boolean = false): Dessin? =
        if (recue) null else nom(titre, propose)?.let(bibliotheque::dessin)

    fun nom(titre: String, propose: String? = null): String? {
        bibliotheque.francais(titre)?.let { return it }
        val cle = MessageDigest.getInstance("SHA-256").digest(net(titre).toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        propose?.let(bibliotheque::anglais)?.let {
            ecrire(cle, it)
            return it
        }
        return lire(cle) ?: bibliotheque.rendezVous(titre)
    }
}

class Bibliotheque(private val octets: ByteArray) {
    private val fiches: List<Fiche>

    init {
        require(octets.size > 9 && String(octets, 0, 4, Charsets.US_ASCII) == "ALMI" && octets[4].toInt() == 1)
        var longueur = 0
        for (i in 5..8) longueur = (longueur shl 8) or (octets[i].toInt() and 0xFF)
        var place = 9 + longueur
        fiches = String(decomprimer(octets, 9, longueur), Charsets.UTF_8).split('\n').filter { it.isNotEmpty() }.map {
            val (nom, geste, fr, en, taille) = it.split('\t')
            Fiche(nom, geste, fr.split(';').filter(String::isNotEmpty), en.split(';'), place, taille.toInt())
                .also { f -> place += f.taille }
        }
        require(place == octets.size)
    }

    val nombre get() = fiches.size

    val noms: List<String> get() = fiches.map { it.nom }

    /** Lu à la demande ; nul si le nom est inconnu. */
    fun dessin(nom: String): Dessin? {
        val f = fiches.firstOrNull { it.nom == nom } ?: return null
        val cases = decomprimer(octets, f.debut, f.taille)
        return if (cases.size == CASES && cases.all { it in 0..20 }) Dessin(cases, f.geste) else null
    }

    /**
     * La fiche qu'un mot français de la phrase désigne : d'abord un mot qui est son nom, puis le premier dit,
     * puis le plus précis.
     */
    fun francais(phrase: String): String? = chercherFrancais(phrase) { it !in VAGUES }

    /** En dernier recours : un rendez-vous sans autre sujet. */
    fun rendezVous(phrase: String): String? = chercherFrancais(phrase) { it in RENDEZ_VOUS }

    private fun chercherFrancais(phrase: String, admis: (String) -> Boolean): String? {
        val m = " ${net(phrase)} "
        var meilleur: String? = null
        var nomme = false
        var place = Int.MAX_VALUE
        var long = 0
        for (f in fiches) {
            if (f.francais.isEmpty()) continue
            val nom = net(f.nom)
            for (p in f.francais.map(::net) + nom) {
                if (p.isEmpty() || !admis(p)) continue
                val ici = m.indexOf(" $p ").takeIf { it >= 0 } ?: m.indexOf(" ${p}s ").takeIf { it >= 0 } ?: continue
                val estLeNom = p == nom
                val mieux = when {
                    estLeNom != nomme -> estLeNom
                    ici != place -> ici < place
                    else -> p.length > long
                }
                if (meilleur == null || mieux) {
                    meilleur = f.nom
                    nomme = estLeNom
                    place = ici
                    long = p.length
                }
            }
        }
        return meilleur
    }

    /**
     * Les 1 à 3 mots anglais proposés par l'intelligence. Tous doivent se retrouver dans la même icône :
     * mieux vaut rien qu'une icône à côté.
     */
    fun anglais(propose: String): String? {
        if (propose.length > 40) return null
        val mots = propose.lowercase().split(' ', '-', '_').filter { it.isNotEmpty() }
        if (mots.isEmpty() || mots.size > 3 || mots.any { m -> m.any { it !in 'a'..'z' } }) return null
        val colle = mots.joinToString("-")
        fiches.firstOrNull { it.id == colle }?.let { return it.nom }
        val phrase = mots.joinToString(" ")
        fun singulier(m: String) = if (m.length > 3) m.removeSuffix("s") else m
        return fiches
            .filter { f -> mots.all { it in f.motsAnglais || singulier(it) in f.motsAnglais } }
            .minWithOrNull(
                compareByDescending<Fiche> { f -> mots.count { it in f.motsDuNom || singulier(it) in f.motsDuNom } }
                    // Le mot lui-même parmi les étiquettes, et le plus tôt possible : les premières sont les plus justes.
                    .thenBy { f -> f.anglais.indexOf(phrase).let { if (it < 0) Int.MAX_VALUE else it } }
                    .thenBy { f -> if (f.francais.isEmpty()) 1 else 0 }
                    .thenBy { it.motsDuNom.size }
                    .thenBy { it.id },
            )?.nom
    }
}
