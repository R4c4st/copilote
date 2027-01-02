package fr.rc4st.assistant.modeles

import java.net.IDN
import java.net.URI

/** Une page rapportée par un connecteur : la seule chose qu'elle puisse proposer d'ouvrir. */
data class Page(val adresse: String, val titre: String = "") {
    /** L'hôte, tel qu'on le montre. */
    val site: String get() = IDN.toASCII(URI(adresse).host.orEmpty()).removePrefix("www.")
}

/** HTTPS, un hôte en clair, ni identifiants ni port à part. */
fun pageSure(adresse: String): Boolean = adresse.length <= 1_000 && runCatching {
    val u = URI(adresse)
    u.scheme == "https" && !u.host.isNullOrEmpty() && u.rawUserInfo == null && (u.port == -1 || u.port == 443)
}.getOrDefault(false)

const val LECTURES_GARDE = 15 * 60_000L
private const val LECTURES_MAX = 3
private const val LU_MAX = 2_500
private val ADRESSE_ECRITE = Regex("https?://[^\\s<>\"«»)\\]]+")

/**
 * Ce que les connecteurs ont rendu dans la conversation en cours, en mémoire vive seulement. Chaque page
 * reçoit un repère : le modèle désigne une page par lui, jamais par une adresse qu'il écrirait.
 */
class Lectures(private val horloge: () -> Long = System::currentTimeMillis) {
    private class Lue(val quand: Long, val texte: String, val libre: Boolean, val pages: Map<String, Page>)

    private val lues = ArrayDeque<Lue>()
    private var dernier = 0

    private fun vivantes(): List<Lue> {
        lues.removeAll { horloge() - it.quand >= LECTURES_GARDE }
        return lues
    }

    /** Garde ce qui a été lu et rend ce que le modèle en voit : des repères à la place des adresses. */
    @Synchronized
    fun ranger(r: Retour, libre: Boolean): Retour {
        if (r.erreur) return r
        val connues = pages().entries.associate { it.value.adresse to it.key }
        val pages = r.pages.filter { pageSure(it.adresse) }.distinctBy { it.adresse }
            .associateBy { connues[it.adresse] ?: "p${++dernier}" }
        var texte = r.texte
        if (pages.isNotEmpty()) {
            val reperes = pages.entries.associate { it.value.adresse to it.key }
            texte = ADRESSE_ECRITE.replace(texte) { m ->
                val adresse = m.value.trimEnd('.', ',', ';', ':')
                (reperes[adresse]?.let { "(page $it)" } ?: "") + m.value.removePrefix(adresse)
            }
            texte += "\nPAGES que tu peux montrer (repère = site, titre) :\n" + pages.entries.joinToString("\n") { (id, p) ->
                "$id = ${p.site}, « ${p.titre.replace(Regex("[\\p{Cc}\\p{Cf}\\s]+"), " ").trim().take(80)} »"
            }
        }
        lues.removeAll { it.texte == texte }
        lues.addLast(Lue(horloge(), texte, libre, pages))
        while (lues.size > LECTURES_MAX) lues.removeFirst()
        return r.copy(texte = texte)
    }

    /** Vide s'il n'y a rien de récent. */
    @Synchronized
    fun texte(): String = vivantes().joinToString("\n\n") {
        "Il y a ${(horloge() - it.quand) / 60_000} min :\n${it.texte.take(LU_MAX)}"
    }

    /** Un texte que n'importe qui a pu écrire est encore sous ses yeux. */
    @Synchronized
    fun libre(): Boolean = vivantes().any { it.libre }

    @Synchronized
    fun pages(): Map<String, Page> = vivantes().flatMap { it.pages.entries }.associate { it.key to it.value }

    @Synchronized
    fun vider() = lues.clear()
}
