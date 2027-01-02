package fr.rc4st.assistant.connecteurs

import fr.rc4st.assistant.modeles.Annulation
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Timer
import kotlin.concurrent.schedule

private const val OCTETS_MAX = 100_000
private const val DELAI_MAX = 5_000L

/** HTTPS seulement, aucune redirection, réponse bornée, délai court. L'adresse vient d'une fiche. */
class WebHttps : Web {
    override fun lire(adresse: String, delaiMs: Long, annulation: Annulation): Pair<Int, String> {
        require(adresse.startsWith("https://"))
        val delai = delaiMs.coerceIn(1, DELAI_MAX)
        val c = URL(adresse).openConnection() as HttpURLConnection
        // Les délais de la connexion bornent chaque attente, pas le total.
        val garde = Timer(true)
        garde.schedule(delai) { c.disconnect() }
        try {
            annulation.surAnnulation { Thread { c.disconnect() }.start() }
            c.instanceFollowRedirects = false
            c.connectTimeout = delai.toInt()
            c.readTimeout = delai.toInt()
            val code = c.responseCode
            if (code != 200) return code to ""
            val sortie = ByteArrayOutputStream()
            c.inputStream.use { flux ->
                val tampon = ByteArray(8_192)
                while (true) {
                    val n = flux.read(tampon)
                    if (n < 0) break
                    sortie.write(tampon, 0, n)
                    if (sortie.size() > OCTETS_MAX) throw IOException("trop long")
                }
            }
            return code to sortie.toString("UTF-8")
        } finally {
            garde.cancel()
            annulation.surAnnulation(null)
            c.disconnect()
        }
    }
}

private const val MEMOIRE = "https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/copilote-memoire"
private const val PAGE_MAX = 5_000_000

/** La mémoire de Nestor : hôte fixe, [clePublique] déjà publique dans sa page. */
fun posterMemoire(corps: String, clePublique: String): String {
    val c = URL(MEMOIRE).openConnection() as HttpURLConnection
    try {
        c.instanceFollowRedirects = false
        c.connectTimeout = 20_000
        c.readTimeout = 20_000
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("content-type", "application/json")
        c.setRequestProperty("apikey", clePublique)
        c.setRequestProperty("Authorization", "Bearer $clePublique")
        c.outputStream.use { it.write(corps.toByteArray()) }
        // Le serveur explique ses refus dans le corps, quel que soit le code.
        val flux = if (c.responseCode < 400) c.inputStream else c.errorStream ?: throw IOException("sans réponse")
        val sortie = ByteArrayOutputStream()
        flux.use {
            val tampon = ByteArray(8_192)
            while (true) {
                val n = it.read(tampon)
                if (n < 0) break
                sortie.write(tampon, 0, n)
                if (sortie.size() > PAGE_MAX) throw IOException("trop long")
            }
        }
        return sortie.toString("UTF-8")
    } finally {
        c.disconnect()
    }
}
