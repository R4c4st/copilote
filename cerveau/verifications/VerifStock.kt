package fr.rc4st.assistant.cerveau

import fr.rc4st.assistant.cerveau.sens.Aisance
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

private val dossier: File by lazy { kotlin.io.path.createTempDirectory("stock").toFile() }
private var numero = 0
private fun neuf() = File(dossier, "s${numero++}")

private fun avec(f: File) = Coeur(Journal(StockFichier(f, CLE), Coffre(CLE)), listOf(Aisance(ZONE)), emptyList())

private fun brouillon(n: Int) = Brouillon(
    n.toLong(), n.toLong(), Source("connecteur-discret", "ref$n"), "type-discret",
    mapOf("t" to "contenu-discret-$n"), listOf("entite-discrete"), Sensibilite.PRIVE, 0.75,
)

/** Fichier de [n] événements, avec la position de début de chaque enregistrement. */
private fun rempli(n: Int = 4): Pair<File, List<Int>> {
    val f = neuf()
    val c = avec(f)
    val debuts = (1..n).map {
        val avant = f.length().toInt()
        c.recevoir(brouillon(it))
        avant
    }
    c.fermer()
    return f to debuts
}

private fun copie(octets: ByteArray) = neuf().also { it.writeBytes(octets) }

/** L'ouverture échoue avec une erreur claire et ne touche pas au fichier. */
private fun refuse(octets: ByteArray, cle: ByteArray = CLE): Boolean {
    val f = copie(octets)
    return try {
        StockFichier(f, cle).fermer()
        false
    } catch (e: FichierCorrompu) {
        f.readBytes().contentEquals(octets)
    }
}

private fun lignes(f: File) = StockFichier(f, CLE).let { s -> (s.lireTout().size to s.reparation).also { s.fermer() } }

internal fun verifierStock() {
    verifie("fichier : relu à l'identique, sans rien de lisible dedans") {
        val f = neuf()
        val a = avec(f)
        a.recevoir(brouillon(1))
        val e = a.recevoir(brouillon(2))
        a.creerEntite("nom-discret", 3)
        a.oublier(e.id, 4)
        val avant = a.etat(5) to a.extraire(setOf(Sensibilite.PRIVE), 5)
        a.fermer()
        val brut = String(f.readBytes(), Charsets.ISO_8859_1)
        val b = avec(f)
        val apres = b.etat(5) to b.extraire(setOf(Sensibilite.PRIVE), 5)
        val doublon = b.recevoir(brouillon(2)).contenu == null
        b.fermer()
        apres == avant && apres.second.first().confiance == 0.75 && doublon &&
            listOf("discret", "PRIVE", "creerEntite", "oubli", "utilisateur").none { it in brut }
    }
    verifie("écriture coupée à chaque octet du dernier enregistrement : ignorée, réparée, on continue") {
        val (f, debuts) = rempli()
        val octets = f.readBytes()
        val dernier = debuts.last()
        (dernier until octets.size).all { coupe ->
            val c = copie(octets.copyOf(coupe))
            val lu = lignes(c) == (3 to (coupe != dernier))
            val coeur = avec(c)
            coeur.recevoir(brouillon(9))
            coeur.fermer()
            lu && lignes(c) == (4 to false)
        } && lignes(copie(octets + ByteArray(40))) == (4 to true)
    }
    verifie("création coupée : le fichier repart de zéro") {
        val (f, debuts) = rempli(1)
        val tete = f.readBytes().copyOf(debuts[0])
        (0 until tete.size).all { lignes(copie(tete.copyOf(it))).first == 0 }
    }
    verifie("tout octet abîmé, même dans une longueur : exception, fichier intact") {
        val (f, _) = rempli(3)
        val octets = f.readBytes()
        octets.indices.all { i -> refuse(octets.copyOf().also { it[i] = (it[i] + 1).toByte() }) }
    }
    verifie("enregistrement déplacé, retiré au milieu ou inséré : détecté") {
        val (f, d) = rempli(3)
        val o = f.readBytes()
        val tete = o.copyOfRange(0, d[0])
        val (a, b, c) = listOf(o.copyOfRange(d[0], d[1]), o.copyOfRange(d[1], d[2]), o.copyOfRange(d[2], o.size))
        ByteBuffer.wrap(a).int == a.size - 12 && refuse(tete + b + a + c) && refuse(tete + a + c) &&
            refuse(tete + a + a + b + c) && refuse("rien".toByteArray())
    }
    verifie("mauvaise clé : exception, rien de modifié, même avec une fin coupée et un temporaire") {
        val (f, _) = rempli(2)
        val o = f.readBytes()
        val coupe = o.copyOf(o.size - 3)
        val autre = ByteArray(32)
        val g = copie(coupe)
        val tmp = File(g.path + ".tmp").also { it.writeText("x") }
        refuse(o, autre) && refuse(coupe, autre) && leve { StockFichier(g, autre) } &&
            g.readBytes().contentEquals(coupe) && tmp.exists()
    }
    verifie("temporaire qui traîne : ignoré et retiré") {
        val (f, _) = rempli(2)
        val tmp = File(f.path + ".tmp").also { it.writeText("réécriture interrompue") }
        lignes(f) == (2 to false) && !tmp.exists()
    }
    verifie("double ouverture refusée ; le premier continue ; rien après fermeture") {
        val f = neuf()
        val a = StockFichier(f, CLE)
        val refusee = leve { StockFichier(f, CLE) } && leve { StockFichier(File(f.parentFile, "./" + f.name), CLE) }
        val env = Enveloppe("e1", 1, 1, 1, Source("c"), "t", emptyList(), Sensibilite.NORMAL)
        a.ajouter(env, byteArrayOf(1))
        a.fermer()
        refusee && lignes(f) == (1 to false) && leve { a.lireTout() } && leve { a.ajouter(env.copy(id = "e2"), null) }
    }
    verifie("effacement : le contenu chiffré et les entités quittent le fichier") {
        val (f, _) = rempli(3)
        val s = StockFichier(f, CLE)
        val avant = f.length()
        s.effacerContenus(listOf("e1", "e3"))
        s.ajouter(Enveloppe("e4", 4, 1, 1, Source("c"), "t", emptyList(), Sensibilite.NORMAL), byteArrayOf(1))
        s.fermer()
        val relu = StockFichier(f, CLE).let { r -> r.lireTout().also { r.fermer() } }
        f.length() < avant && !File(f.path + ".tmp").exists() &&
            relu.map { it.chiffre == null } == listOf(true, false, true, false) &&
            relu.map { it.enveloppe.entites.size } == listOf(0, 1, 0, 0)
    }
    verifie("8 fils en même temps : ni perte, ni doublon, ni question en double") {
        val f = neuf()
        val c = avec(f)
        val erreurs = ConcurrentLinkedQueue<Throwable>()
        (0 until 8).map { fil ->
            thread {
                try {
                    repeat(40) { i ->
                        val e = c.recevoir(brouillon(fil * 1000 + i))
                        c.recevoir(brouillon(100_000 + i))
                        c.poserQuestion("q", listOf("o"), "sujet${i % 5}", 100_000)
                        if (i % 10 == 0) c.oublier(e.id, 11)
                        c.etat(100_000)
                        c.flux(100_000, ZONE)
                    }
                } catch (e: Throwable) {
                    erreurs.add(e)
                }
            }
        }.forEach { it.join() }
        val vivant = c.extraire(setOf(Sensibilite.PRIVE), 1_000_000)
        c.fermer()
        val relu = avec(f)
        val evts = relu.extraire(setOf(Sensibilite.PRIVE), 1_000_000)
        relu.fermer()
        erreurs.firstOrNull()?.let { throw it }
        // 320 propres + 40 partagés - 32 oubliés + 5 questions
        evts == vivant && evts.size == 320 + 40 - 32 + 5 && evts.map { it.id }.toSet().size == evts.size
    }
    dossier.deleteRecursively()
}
