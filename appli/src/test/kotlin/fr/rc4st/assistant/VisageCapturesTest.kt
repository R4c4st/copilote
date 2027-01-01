package fr.rc4st.assistant

import android.graphics.Bitmap
import android.graphics.Canvas
import fr.rc4st.assistant.rendu.Bibliotheque
import fr.rc4st.assistant.rendu.Entree
import fr.rc4st.assistant.rendu.Humeur
import fr.rc4st.assistant.rendu.Peintre
import fr.rc4st.assistant.rendu.Reaction
import fr.rc4st.assistant.rendu.Scene
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Le visage, les icônes et le texte en points, image par image : ce que les captures d'écran ne montrent pas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class VisageCapturesTest {
    private val bibliotheque = Bibliotheque(File("src/main/assets/icones.bin").readBytes())
    private val peintre = Peintre()

    private fun scene(l: Int = 390, h: Int = 640) = Scene { .9f }.apply { taille(l.toFloat(), h.toFloat()) }

    private fun Scene.jouer(entree: Entree, secondes: Float) {
        repeat((secondes * 60).toInt()) { avancer(1f / 60, entree) }
    }

    private fun image(s: Scene, l: Int = 390, h: Int = 640): Bitmap =
        Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888).also { peintre.dessiner(Canvas(it), s) }

    private fun garder(nom: String, images: List<Bitmap>, colonnes: Int = images.size) {
        val l = images[0].width
        val h = images[0].height
        val lignes = (images.size + colonnes - 1) / colonnes
        val planche = Bitmap.createBitmap(l * colonnes + 4 * (colonnes - 1), h * lignes + 4 * (lignes - 1), Bitmap.Config.ARGB_8888)
        val toile = Canvas(planche)
        toile.drawColor(android.graphics.Color.DKGRAY)
        images.forEachIndexed { i, b -> toile.drawBitmap(b, (i % colonnes) * (l + 4f), (i / colonnes) * (h + 4f), null) }
        File("build/captures").mkdirs()
        File("build/captures/$nom.png").outputStream().use { planche.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun chaqueEmotion() = garder(
        "visage-emotions",
        Humeur.entries.map { h -> scene().let { s -> s.jouer(Entree(h), 3f); image(s) } },
        4,
    )

    @Test
    fun contenteVersDesolee() {
        val s = scene()
        s.jouer(Entree(Humeur.CONTENTE), 2f)
        var t = 0f
        garder(
            "visage-contente-desolee",
            listOf(0f, .1f, .2f, .35f, .6f, 1.2f).map { quand ->
                s.jouer(Entree(Humeur.DESOLEE), quand - t)
                t = quand
                image(s)
            },
        )
    }

    @Test
    fun sixIcones() = garder(
        "visage-icones",
        listOf("Golf", "Courses", "Pharmacie", "Anniversaire", "Train", "Poubelles").map { nom ->
            val s = scene()
            s.jouer(Entree(), 1f)
            s.jouer(Entree(reaction = Reaction(1, Humeur.NOTE, bibliotheque.francais(nom)?.let(bibliotheque::dessin))), 1.4f)
            image(s)
        },
        3,
    )

    @Test
    fun texteEnPoints() {
        val s = scene()
        val entree = Entree(Humeur.PARLE, texte = "C'est noté : départ golf à 10 h. Ensuite, élève la tête, ça ira très bien.", bas = 90f)
        var t = 0f
        garder(
            "visage-texte",
            listOf(.7f, 2f, 5f, 7f).map { quand ->
                s.jouer(entree, quand - t)
                t = quand
                image(s)
            },
        )
    }

    /** Le temps d'une image à la taille d'un S25, sur la machine de construction : un ordre de grandeur, pas le téléphone. */
    @Test
    fun tempsDUneImage() {
        val s = scene(1080, 2340)
        val toile = Canvas(Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888))
        var calcul = 0L
        var dessin = 0L
        for (i in 0 until 360) {
            val entree = Entree(if (i / 60 % 2 == 0) Humeur.CONTENTE else Humeur.PARLE)
            val a = System.nanoTime()
            s.avancer(1f / 60, entree)
            val b = System.nanoTime()
            peintre.dessiner(toile, s)
            val c = System.nanoTime()
            if (i >= 60) {
                calcul += b - a
                dessin += c - b
            }
        }
        println("MESURE image ${s.colonnes}x${s.lignes} calcul ${calcul / 300 / 1000} us, dessin logiciel ${dessin / 300 / 1000} us")
    }
}
