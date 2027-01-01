package fr.rc4st.assistant.rendu

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

/** Le fil de dessin d'une surface : seule la dernière image demandée est dessinée. */
private class Hote(
    texture: TextureView,
    densite: Float,
    mesurer: Boolean,
    repli: () -> Unit,
) : TextureView.SurfaceTextureListener {
    private var fil: HandlerThread? = null
    private var poste: Handler? = null
    private var conduite: Conduite? = null
    private val attente = AtomicReference<Image?>()
    private var derniere: Image? = null

    @Volatile
    private var taille = 0 to 0
    private val principal = Handler(texture.context.mainLooper)

    private val fabrique = { surface: SurfaceTexture ->
        Conduite({ ToilePoussiere(surface, { taille }, densite, mesurer) }) { e ->
            Log.w(ETIQUETTE, "repli sans OpenGL : ${e?.message}")
            principal.post(repli)
        }
    }

    private val dessin = Runnable {
        val image = attente.getAndSet(null) ?: return@Runnable
        conduite?.dessiner(image)
    }

    fun montrer(image: Image) {
        derniere = image
        val h = poste ?: return
        if (attente.getAndSet(image) == null) h.post(dessin)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        taille = width to height
        val f = HandlerThread("rendu").apply { start() }
        fil = f
        poste = Handler(f.looper)
        conduite = fabrique(surface)
        attente.set(null)
        derniere?.let(::montrer)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        taille = width to height
        derniere?.let(::montrer)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val h = poste
        val c = conduite
        val f = fil
        poste = null
        conduite = null
        fil = null
        if (h == null) return true
        // La surface est rendue après le contexte, sur son fil : l'écran n'attend pas.
        h.post {
            c?.fermer()
            surface.release()
            f?.quitSafely()
        }
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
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

/** Vrai là où une surface OpenGL ne peut pas être dessinée (captures sous Robolectric). */
val LocalSansOpenGl = staticCompositionLocalOf { false }

/**
 * Le visuel de fond. Il ne connaît que [entree] et le niveau sonore, et rend la place de chaque étoile.
 * Purement décoratif : aucun texte ni aucune cible n'en dépend.
 */
@Composable
fun Visuel(
    entree: Entree,
    modifier: Modifier = Modifier,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    dernierGeste: () -> Long = { 0L },
    places: (Map<String, Pair<Float, Float>>) -> Unit = {},
) {
    val contexte = LocalContext.current
    val densite = LocalDensity.current.density
    val vue = LocalView.current
    // Sans accélération (tests, certains écrans), ou après un échec : dessin simple.
    var repli by remember { mutableStateOf(false) }
    val gl = vue.isHardwareAccelerated && !repli && !LocalSansOpenGl.current
    val scene = remember { Scene() }
    var fixe by remember { mutableStateOf<Image?>(null) }
    val hote = remember { arrayOfNulls<Hote>(1) }
    val actuelle by rememberUpdatedState(entree)
    val voix by rememberUpdatedState(niveau)
    val geste by rememberUpdatedState(dernierGeste)
    val rendre by rememberUpdatedState(places)
    val cycle = LocalLifecycleOwner.current
    val animations = Settings.Global.getFloat(contexte.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val economie = economie()
    val immobile = !anime || economie || !animations
    val debug = contexte.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        fun publier(image: Image) {
            rendre(image.places)
            val t = hote[0]
            if (t != null && !repli) t.montrer(image) else fixe = image
        }
        if (gl) {
            AndroidView(
                factory = { c ->
                    TextureView(c).apply {
                        val nouveau = Hote(this, densite, debug) { repli = true }
                        hote[0] = nouveau
                        surfaceTextureListener = nouveau
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Repli(fixe, Modifier.fillMaxSize())
        }
        // Image fixe : une seule, refaite quand quelque chose change.
        if (immobile) {
            LaunchedEffect(entree, w, h, gl) { publier(scene.avancer(0f, actuelle, 0f, w, h, calme = true)) }
        } else {
            // La boucle s'arrête dès que l'application n'est plus au premier plan.
            LaunchedEffect(cycle, w, h, gl) {
                cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    var avant = withFrameNanos { it }
                    publier(scene.avancer(0f, actuelle, voix(), w, h))
                    while (true) {
                        val t = withFrameNanos { it }
                        val e = actuelle
                        val images = cadence(
                            true, false, true, e.etat, e.choisie != null, SystemClock.elapsedRealtime() - geste(),
                        )
                        if (t - avant >= 1_000_000_000L / images - 3_000_000L) {
                            publier(scene.avancer((t - avant) / 1e9f, e, voix(), w, h))
                            avant = t
                        }
                    }
                }
            }
        }
    }
}

/** La constellation sans lueur : jamais d'écran noir. */
@Composable
fun Repli(image: Image?, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color.Black)
            val i = image ?: return@Canvas
            val large = min(size.width, size.height / ELANCEMENT)
            val bord = (size.width - large) / 2
            fun ou(x: Float, y: Float) =
                Offset(bord + (x + i.cx + 1) / 2 * large, (1 - (y + i.cy) / i.h) / 2 * size.height)
            fun neurone(n: Int) = ou(i.neurones[n * 2], i.neurones[n * 2 + 1])
            for (l in CORPS.liens) drawLine(Color(0x4D5785FF), neurone(l.a), neurone(l.b), density)
            for (n in 0 until NEURONES) {
                val force = i.halos[n * 4 + 3]
                val centre = neurone(n)
                if (force < 0) {
                    drawCircle(Color(0xFFA9C4FF).copy(alpha = (-force).coerceAtMost(1f)), 1.8f * density, centre)
                } else {
                    val rayon = i.halos[n * 4 + 2] / 5 * density
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFFFFE6B3).copy(alpha = force.coerceAtMost(1f)), Color(0x00FF8521)),
                            centre, rayon,
                        ),
                        rayon, centre, blendMode = BlendMode.Plus,
                    )
                }
            }
        }
    }
}
