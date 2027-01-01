package fr.rc4st.voix

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Un fichier du modèle, à une révision fixe. */
data class Fichier(val nom: String, val url: String, val taille: Long, val sha256: String)

class Annule : IOException("téléchargement annulé")

/**
 * Les poids officiels de Kyutai, pris tels quels sur Hugging Face (accès libre), à révision fixe.
 * Le seul réseau du module. Les fonctions sont longues : jamais sur le fil principal.
 */
object Modele {
    /** À afficher dans l'application (licence CC-BY-4.0). */
    const val ATTRIBUTION = "Voix : Pocket TTS et voix « estelle » de Kyutai, licence CC BY 4.0."

    private const val DEPOT = "https://huggingface.co/kyutai/pocket-tts-without-voice-cloning/resolve"

    /** Le seul hôte demandé, et les domaines de Hugging Face où il peut renvoyer (son CDN). */
    private const val HOTE = "huggingface.co"
    private val RENVOIS = listOf(".huggingface.co", ".hf.co")

    internal fun hoteAdmis(hote: String) = hote == HOTE || RENVOIS.any { hote.endsWith(it) }

    /** Dans l'ordre : poids, découpage en jetons, voix. */
    val FICHIERS = listOf(
        Fichier(
            "model.safetensors",
            "$DEPOT/1e08e6a23401048648a9fdcfde2f89348215c2a7/languages/french/model.safetensors",
            219_029_196,
            "56366cfed6c25bfcd3bf4c61e66e06efaf52e78a5d06e1dcade1c588495bc699",
        ),
        Fichier(
            "tokenizer.json",
            "$DEPOT/8843db76457a91db32077edf8dfcd1c0e3e755fd/languages/french/tokenizer.json",
            246_403,
            "6211acffe9cb95172f71f0051f18e26ea305b2b32ea00b331ee976551c70887f",
        ),
        Fichier(
            "estelle.safetensors",
            "$DEPOT/a7056f505a4a8ca72d8b5fb1440071d6f1a35739/languages/french/embeddings/estelle.safetensors",
            7_571_256,
            "d9efd55657f74ba9483caec23f9fd1d155e121b058feef86af3760d54ea8aa15",
        ),
    )

    /** Tous les fichiers sont là, à la bonne taille. Rapide ; [verifier] relit tout. */
    fun present(dossier: File, fichiers: List<Fichier> = FICHIERS): Boolean =
        fichiers.all { File(dossier, it.nom).length() == it.taille }

    fun verifier(dossier: File, fichiers: List<Fichier> = FICHIERS): Boolean {
        horsDuFilPrincipal()
        return fichiers.all { File(dossier, it.nom).let { f -> f.length() == it.taille && empreinte(f) == it.sha256 } }
    }

    fun supprimer(dossier: File, fichiers: List<Fichier> = FICHIERS) {
        for (f in fichiers) {
            File(dossier, f.nom).delete()
            File(dossier, f.nom + ".part").delete()
        }
    }

    /**
     * Télécharge ce qui manque dans [dossier], en reprenant où l'on s'était arrêté.
     * [avancement] reçoit les octets acquis et le total. Un fichier n'apparaît sous son nom
     * qu'une fois sa taille et son SHA-256 vérifiés.
     *
     * @throws Annule si [annule] rend vrai (ce qui est déjà reçu est gardé).
     * @throws IOException pour toute panne du réseau ou tout fichier qui ne correspond pas.
     */
    fun telecharger(
        dossier: File,
        avancement: (Long, Long) -> Unit = { _, _ -> },
        annule: () -> Boolean = { false },
    ) = telecharger(dossier, FICHIERS, avancement, annule, https = true)

    /** [https] n'est levé que par les tests, qui servent les fichiers en local. */
    internal fun telecharger(
        dossier: File,
        fichiers: List<Fichier>,
        avancement: (Long, Long) -> Unit,
        annule: () -> Boolean,
        https: Boolean,
    ) {
        horsDuFilPrincipal()
        if (!dossier.isDirectory && !dossier.mkdirs()) throw IOException("dossier impossible à créer : $dossier")
        val total = fichiers.sumOf { it.taille }
        var acquis = 0L
        for (f in fichiers) {
            val final = File(dossier, f.nom)
            if (final.length() != f.taille || empreinte(final) != f.sha256) {
                final.delete()
                val partiel = File(dossier, f.nom + ".part")
                if (partiel.length() > f.taille) partiel.delete()
                if (partiel.length() < f.taille) recevoir(f, partiel, annule, https) { avancement(acquis + it, total) }
                if (partiel.length() != f.taille) throw IOException("${f.nom} : reçu en partie seulement")
                if (empreinte(partiel) != f.sha256) {
                    partiel.delete()
                    throw IOException("${f.nom} : contenu inattendu (SHA-256)")
                }
                if (!partiel.renameTo(final)) throw IOException("${f.nom} : impossible à ranger")
            }
            acquis += f.taille
            avancement(acquis, total)
        }
    }

    private fun recevoir(f: Fichier, partiel: File, annule: () -> Boolean, https: Boolean, recu: (Long) -> Unit) {
        if (annule()) throw Annule()
        var debut = partiel.length()
        val connexion = ouvrir(f.url, debut, https)
        try {
            when (val code = connexion.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val plage = connexion.getHeaderField("Content-Range").orEmpty()
                    if (!plage.startsWith("bytes $debut-")) throw IOException("${f.nom} : reprise refusée ($plage)")
                }
                // Le serveur renvoie tout : on repart de zéro.
                HttpURLConnection.HTTP_OK -> debut = 0
                else -> throw IOException("${f.nom} : réponse $code")
            }
            RandomAccessFile(partiel, "rw").use { sortie ->
                sortie.setLength(debut)
                sortie.seek(debut)
                connexion.inputStream.use { entree ->
                    val tampon = ByteArray(64 * 1024)
                    var ecrit = debut
                    var annonce = debut
                    while (true) {
                        if (annule()) throw Annule()
                        val n = entree.read(tampon)
                        if (n < 0) break
                        if (ecrit + n > f.taille) throw IOException("${f.nom} : plus long qu'attendu")
                        sortie.write(tampon, 0, n)
                        ecrit += n
                        if (ecrit - annonce >= 512 * 1024) {
                            annonce = ecrit
                            recu(ecrit)
                        }
                    }
                }
            }
        } finally {
            connexion.disconnect()
        }
    }

    /** Suit les redirections à la main : la reprise est redemandée à chaque saut, et reste en HTTPS. */
    private fun ouvrir(adresse: String, debut: Long, https: Boolean): HttpURLConnection {
        var url = URL(adresse)
        repeat(6) {
            if (https && url.protocol != "https") throw IOException("adresse non chiffrée refusée : ${url.host}")
            if (https && !hoteAdmis(url.host)) throw IOException("hôte refusé : ${url.host}")
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("Accept-Encoding", "identity")
            if (debut > 0) c.setRequestProperty("Range", "bytes=$debut-")
            if (c.responseCode !in listOf(301, 302, 303, 307, 308)) return c
            val suite = c.getHeaderField("Location") ?: throw IOException("redirection sans adresse")
            c.disconnect()
            url = URL(url, suite)
        }
        throw IOException("trop de redirections")
    }

    private fun empreinte(fichier: File): String {
        if (!fichier.isFile) return ""
        val somme = MessageDigest.getInstance("SHA-256")
        fichier.inputStream().use { entree ->
            val tampon = ByteArray(64 * 1024)
            while (true) {
                val n = entree.read(tampon)
                if (n < 0) break
                somme.update(tampon, 0, n)
            }
        }
        return somme.digest().joinToString("") { "%02x".format(it) }
    }
}
