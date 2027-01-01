package fr.rc4st.assistant.rendu

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.RectF
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.min
import kotlinx.coroutines.delay
import android.graphics.Canvas as Toile

private const val FAIBLE = .3f
private const val ECHELONS = 8

/** Dessine l'image calculée par la [Scene]. Tout est préparé d'avance : rien n'est alloué d'une image à l'autre. */
internal class Peintre {
    private val halo = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        blendMode = BlendMode.PLUS
        alpha = (.34f * 255).toInt()
    }
    private val faible = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        blendMode = BlendMode.PLUS
        strokeCap = Paint.Cap.ROUND
    }
    private val vif = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cadre = RectF()
    private var image: Bitmap? = null

    /** Les points presque éteints, par paliers de lumière : un seul appel de dessin par palier. */
    private var paliers = emptyArray<FloatArray>()
    private val nombres = IntArray(ECHELONS)
    private val teintes = IntArray(ECHELONS)

    private fun preparer(s: Scene): Bitmap {
        image?.let { if (it.width == s.colonnes && it.height == s.lignes) return it }
        paliers = Array(ECHELONS) { FloatArray(s.colonnes * s.lignes * 2) }
        return Bitmap.createBitmap(s.colonnes, s.lignes, Bitmap.Config.ARGB_8888).also { image = it }
    }

    private fun rayon(s: Scene, z: Float) = s.pas * (.3f + .13f * min(1f, z * 1.4f))

    fun dessiner(toile: Toile, s: Scene) {
        if (s.colonnes == 0) return
        val c = s.colonnes
        val petite = preparer(s)
        toile.drawColor(android.graphics.Color.BLACK)
        petite.setPixels(s.halo, 0, c, 0, 0, c, s.lignes)
        cadre.set(s.x0, s.y0, s.x0 + c * s.pas, s.y0 + s.lignes * s.pas)
        toile.drawBitmap(petite, null, cadre, halo)
        // D'abord les éteints, qui s'ajoutent au halo ; puis les allumés, qui le couvrent et gardent leur couleur.
        nombres.fill(0)
        for (i in s.lumieres.indices) {
            val z = s.lumieres[i]
            if (z > FAIBLE) continue
            val x = s.x0 + (i % c + .5f) * s.pas
            val y = s.y0 + (i / c + .5f) * s.pas
            if (z < .04f) {
                val k = (z * 25 * ECHELONS).toInt().coerceIn(0, ECHELONS - 1)
                val n = nombres[k]
                paliers[k][n] = x
                paliers[k][n + 1] = y
                nombres[k] = n + 2
                teintes[k] = s.couleurs[i]
            } else {
                faible.color = s.couleurs[i]
                toile.drawCircle(x, y, rayon(s, z), faible)
            }
        }
        for (k in 0 until ECHELONS) {
            if (nombres[k] == 0) continue
            faible.color = teintes[k]
            faible.strokeWidth = 2 * rayon(s, (k + .5f) * .04f / ECHELONS)
            toile.drawPoints(paliers[k], 0, nombres[k], faible)
        }
        for (i in s.lumieres.indices) {
            val z = s.lumieres[i]
            if (z <= FAIBLE) continue
            vif.color = s.couleurs[i]
            toile.drawCircle(s.x0 + (i % c + .5f) * s.pas, s.y0 + (i / c + .5f) * s.pas, rayon(s, z), vif)
        }
    }
}

@Composable
private fun economie(): Boolean {
    val contexte = LocalContext.current
    val energie = contexte.getSystemService(PowerManager::class.java)
    var active by remember { mutableStateOf(energie.isPowerSaveMode) }
    DisposableEffect(contexte) {
        val ecoute = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                active = energie.isPowerSaveMode
            }
        }
        contexte.registerReceiver(ecoute, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        onDispose { contexte.unregisterReceiver(ecoute) }
    }
    return active
}

/**
 * Le visage d'Alma. [niveau] : le micro ; [parole] : sa voix.
 * Purement décoratif : la cible et sa description sont à l'écran qui le porte.
 */
@Composable
fun Visuel(
    entree: Entree,
    scene: Scene,
    modifier: Modifier = Modifier,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    dernierGeste: () -> Long = { 0L },
    parole: () -> Float = { -1f },
) {
    val contexte = LocalContext.current
    val densite = LocalDensity.current.density
    val peintre = remember { Peintre() }
    var image by remember { mutableIntStateOf(0) }
    val actuelle by rememberUpdatedState(entree)
    val son by rememberUpdatedState(niveau)
    val voix by rememberUpdatedState(parole)
    val geste by rememberUpdatedState(dernierGeste)
    val cycle = LocalLifecycleOwner.current
    val animations = Settings.Global.getFloat(contexte.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val fixe = !animations || economie()

    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val l = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        Canvas(Modifier.fillMaxSize()) {
            // La lecture du compteur redessine à chaque image, sans recomposer.
            if (image > 0) drawIntoCanvas { peintre.dessiner(it.nativeCanvas, scene) }
        }
        if (!anime) {
            // Une image par état : les captures et les tests.
            LaunchedEffect(entree, l, h) {
                scene.taille(l, h, densite)
                scene.avancer(0f, actuelle, fixe = true)
                image++
            }
        } else {
            // La boucle s'arrête dès que l'application n'est plus au premier plan.
            LaunchedEffect(cycle, l, h, fixe) {
                scene.taille(l, h, densite)
                cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    var avant = withFrameNanos { it }
                    scene.avancer(0f, actuelle, son(), voix(), fixe)
                    image++
                    var vue = actuelle
                    while (true) {
                        // Image fixe : inutile de se réveiller à chaque rafraîchissement de l'écran.
                        if (fixe) delay(1_000L / IMAGES_FIXES)
                        val t = withFrameNanos { it }
                        val e = actuelle
                        val images = cadence(
                            fixe, scene.humeur, scene.enCours || e != vue, SystemClock.elapsedRealtime() - geste(),
                        )
                        if (t - avant >= 1_000_000_000L / images - 3_000_000L) {
                            // Fixe, le temps réel compte en entier : les pages et l'icône suivent l'horloge.
                            scene.avancer((t - avant) / 1e9f, e, son(), voix(), fixe)
                            image++
                            avant = t
                            vue = e
                        }
                    }
                }
            }
        }
    }
}
