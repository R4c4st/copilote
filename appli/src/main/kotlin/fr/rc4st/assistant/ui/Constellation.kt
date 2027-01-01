package fr.rc4st.assistant.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private class Alea(private var graine: Long) {
    operator fun invoke(): Float {
        graine = graine * 16807 % 2147483647
        return graine / 2147483647f
    }
}

private class Reseau(
    val points: List<Offset>,
    val fils: Path,
    val branches: Path,
    val noyaux: List<Pair<Offset, Float>>,
)

private const val TOUR = 6.283f

/** Les mêmes tirages que la maquette : un réseau stable d'une ouverture à l'autre. */
private fun tisser(graine: Long, n: Int, centre: Offset, rx: Float, ry: Float): Reseau {
    val alea = Alea(graine)
    val points = mutableListOf<Offset>()
    val poids = mutableListOf<Float>()
    var essai = 0
    while (essai++ < 900 && points.size < n) {
        val a = alea() * TOUR
        val r = alea().pow(0.6f)
        val p = Offset(centre.x + cos(a) * r * rx, centre.y + sin(a) * r * ry)
        if (points.all { (it - p).getDistance() > 17 + 16 * alea() }) {
            points += p
            poids += alea()
        }
    }
    val fils = Path()
    val branches = Path()
    val noyaux = mutableListOf<Pair<Offset, Float>>()
    points.forEachIndexed { i, p ->
        points.withIndex()
            .filter { it.index > i && hypot(p.x - it.value.x, p.y - it.value.y) < 62 }
            .sortedBy { (p - it.value).getDistance() }
            .take(3)
            .forEach { (_, q) ->
                val mx = (p.x + q.x) / 2 + (alea() - 0.5f) * 14
                val my = (p.y + q.y) / 2 + (alea() - 0.5f) * 14
                fils.moveTo(p.x, p.y)
                fils.quadraticTo(mx, my, q.x, q.y)
            }
        val nb = 4 + (alea() * 4).toInt()
        for (b in 0 until nb) {
            val a = b.toFloat() / nb * TOUR + alea()
            val l = 4 + 7 * alea()
            val x = p.x + cos(a) * l
            val y = p.y + sin(a) * l
            branches.moveTo(p.x, p.y)
            branches.lineTo(x, y)
            branches.lineTo(x + cos(a + 0.6f) * 3, y + sin(a + 0.6f) * 3)
            branches.moveTo(x, y)
            branches.lineTo(x + cos(a - 0.6f) * 3, y + sin(a - 0.6f) * 3)
        }
        noyaux += p to 0.9f + poids[i] * 1.1f
    }
    return Reseau(points, fils, branches, noyaux)
}

private fun DrawScope.tracer(r: Reseau, t: Teintes) {
    drawPath(r.fils, t.fils.copy(alpha = 0.5f), style = Stroke(0.55f))
    drawPath(r.branches, t.branches.copy(alpha = 0.65f), style = Stroke(0.5f))
    r.noyaux.forEach { (p, rayon) -> drawCircle(t.noyaux, rayon, p) }
}

/** Place la zone logique [gauche, haut, largeur, hauteur] au centre, sans déformer. */
private inline fun DrawScope.cadrer(
    gauche: Float, haut: Float, largeur: Float, hauteur: Float,
    dessin: DrawScope.() -> Unit,
) {
    val e = min(size.width / largeur, size.height / hauteur)
    withTransform({
        translate((size.width - largeur * e) / 2 - gauche * e, (size.height - hauteur * e) / 2 - haut * e)
        scale(e, e, Offset.Zero)
    }, dessin)
}

@Composable
private fun animationsPermises(): Boolean {
    if (LocalInspectionMode.current) return false
    val contexte = LocalContext.current
    return Settings.Global.getFloat(contexte.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
}

/** Les secondes écoulées, seulement tant que l'écran est visible. Environ 30 images par seconde. */
@Composable
private fun horloge(anime: Boolean): () -> Float {
    val temps = remember { mutableFloatStateOf(0f) }
    val proprietaire = LocalLifecycleOwner.current
    val permis = anime && animationsPermises()
    LaunchedEffect(permis, proprietaire) {
        if (!permis) return@LaunchedEffect
        proprietaire.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var avant = withFrameMillis { it }
            while (true) {
                val t = withFrameMillis { it }
                if (t - avant >= 33) {
                    temps.floatValue += (t - avant) / 1000f
                    avant = t
                }
            }
        }
    }
    return { temps.floatValue }
}

private fun Modifier.respire(temps: () -> Float) = graphicsLayer {
    val s = temps()
    val echelle = 1f + 0.015f * sin(s * TOUR / 9f)
    scaleX = echelle
    scaleY = echelle
    rotationZ = 1.6f * sin(s * TOUR / 37f)
}

/** L'arc de la journée : [fait] entre 0 et 1, [aVenir] les choses encore à faire, [rendezVous] ceux de l'agenda. */
data class Arc(val fait: Float, val aVenir: List<Float>, val rendezVous: List<Float> = emptyList())

@Composable
fun Constellation(modifier: Modifier = Modifier, arc: Arc? = null, anime: Boolean = true) {
    val t = LocalTeintes.current
    val reseau = remember { tisser(41, 74, Offset(195f, 268f), 168f, 178f) }
    val poussiere = remember {
        val alea = Alea(12)
        List(900) { i ->
            val u = (i + alea()) / 900
            val th = PI.toFloat() * (1 - u)
            val e = (alea() + alea() + alea() - 1.5f) * 4.2f
            val r = 0.35f + alea() * 0.5f
            Triple(u, Offset(195 + (171 + e) * cos(th), 208 - (168 + e) * sin(th)), r)
        }
    }
    val temps = horloge(anime)
    val haut = if (arc == null) 78f else 24f
    val hauteur = if (arc == null) 380f else 432f
    fun surArc(u: Float) = (PI.toFloat() * (1 - u)).let { Offset(195 + 171 * cos(it), 208 - 168 * sin(it)) }

    Box(modifier) {
        if (arc != null) {
            Canvas(Modifier.fillMaxSize()) {
                cadrer(10f, haut, 370f, hauteur) {
                    for ((u, p, r) in poussiere) {
                        drawCircle(if (u <= arc.fait) t.ambre else t.arc.copy(alpha = 0.75f), r, p)
                    }
                    for (u in arc.aVenir) {
                        drawCircle(t.creux, 4.5f, surArc(u))
                        drawCircle(t.fils, 4.5f, surArc(u), style = Stroke(1.6f))
                    }
                    // Un losange : un rendez-vous n'est pas une chose.
                    for (u in arc.rendezVous) {
                        val c = surArc(u)
                        val losange = Path().apply {
                            moveTo(c.x, c.y - 6f)
                            lineTo(c.x + 6f, c.y)
                            lineTo(c.x, c.y + 6f)
                            lineTo(c.x - 6f, c.y)
                            close()
                        }
                        drawPath(losange, t.accent)
                    }
                    drawCircle(t.soleil.copy(alpha = 0.32f), 15f, surArc(arc.fait))
                    drawCircle(t.soleil, 5.5f, surArc(arc.fait))
                }
            }
        }
        Canvas(Modifier.fillMaxSize().respire(temps)) {
            cadrer(10f, haut, 370f, hauteur) { tracer(reseau, t) }
        }
        // Quelques points qui s'éclairent à tour de rôle : seul ce calque est redessiné.
        Canvas(Modifier.fillMaxSize().respire(temps)) {
            val s = temps()
            cadrer(10f, haut, 370f, hauteur) {
                for (k in 0 until 7) {
                    val phase = s / 4f + k * 0.37f
                    val p = reseau.points[(k * 11 + phase.toInt() * 17) % reseau.points.size]
                    val a = max(0f, sin((phase % 1f) * PI.toFloat()))
                    drawCircle(t.noyaux.copy(alpha = 0.22f * a), 7f, p)
                }
            }
        }
    }
}

/** Le même réseau, pâle et immobile, derrière les flux. Sombre : quelques étoiles. */
@Composable
fun Fond(modifier: Modifier = Modifier, reseau: Boolean = false) {
    val t = LocalTeintes.current
    val grand = remember { tisser(77, 70, Offset(195f, 470f), 230f, 420f) }
    val etoiles = remember {
        val alea = Alea(5)
        List(110) { Triple(alea(), alea(), 0.25f + alea() * 0.6f) }
    }
    Canvas(modifier.fillMaxSize().graphicsLayer { alpha = 0.99f }) {
        drawRect(t.degrade)
        if (t.sombre) {
            val u = size.width / 390f
            for ((x, y, r) in etoiles) {
                drawCircle(t.texte.copy(alpha = 0.55f), r * u, Offset(x * size.width, y * size.height))
            }
        }
        if (reseau) {
            cadrer(0f, 0f, 390f, 844f) {
                val pale = 0.28f
                drawPath(grand.fils, t.fils.copy(alpha = 0.5f * pale), style = Stroke(0.55f))
                drawPath(grand.branches, t.branches.copy(alpha = 0.6f * pale), style = Stroke(0.5f))
                grand.noyaux.forEach { (p, r) -> drawCircle(t.noyaux.copy(alpha = pale), r, p) }
            }
        }
    }
}
