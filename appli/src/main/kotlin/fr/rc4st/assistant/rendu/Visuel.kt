package fr.rc4st.assistant.rendu

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import android.graphics.Canvas as Toile
import android.graphics.Color as Teinte

private val BLEU = Teinte.rgb(108, 147, 235)
private val HALO = Teinte.rgb(88, 130, 228)
private val OR = Teinte.rgb(232, 180, 88)
private val CLAIR = Teinte.rgb(225, 238, 255)

private fun avec(couleur: Int, alpha: Float) =
    (couleur and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255 + .5f).toInt() shl 24)

private fun lueur(cote: Int, couleurs: IntArray, places: FloatArray): Bitmap {
    val image = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
    val r = cote / 2f
    val peinture = Paint().apply { shader = RadialGradient(r, r, r, couleurs, places, Shader.TileMode.CLAMP) }
    Toile(image).drawRect(0f, 0f, cote.toFloat(), cote.toFloat(), peinture)
    return image
}

private fun aura(couleur: Int) =
    lueur(64, intArrayOf(couleur, avec(couleur, .35f), avec(couleur, 0f)), floatArrayOf(0f, .3f, 1f))

/** Dessine une image de la scène. Tout est préparé une fois : rien n'est alloué d'une image à l'autre. */
private class Peintre {
    private val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val plein = Paint(Paint.ANTI_ALIAS_FLAG)
    private val copie = Paint(Paint.FILTER_BITMAP_FLAG)
    private val chemin = Path()
    private val cadre = RectF()
    private val auraBleue = aura(BLEU)
    private val auraOr = aura(OR)
    private val fond = lueur(256, intArrayOf(HALO, avec(HALO, 0f)), floatArrayOf(0f, 1f))

    private val buissons = arrayOfNulls<Bitmap>(NEURONES)
    private val rayons = FloatArray(NEURONES)
    private var finesse = 0f

    /** Les ramifications sont dessinées une fois par neurone, puis recopiées. */
    private fun preparer(scene: Scene, q: Float) {
        if (q == finesse) return
        finesse = q
        val plume = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = BLEU
            strokeWidth = .34f
            strokeCap = Paint.Cap.ROUND
        }
        scene.neurones.forEachIndexed { i, n ->
            val br = n.ramifications
            var loin = 0f
            for (o in br.indices step 6) loin = max(loin, max(abs(br[o + 4]), abs(br[o + 5])))
            val r = ceil(loin) + 1
            val cote = ceil(r * 2 * q).toInt()
            val image = Bitmap.createBitmap(cote, cote, Bitmap.Config.ARGB_8888)
            val toile = Toile(image)
            toile.translate(cote / 2f, cote / 2f)
            toile.scale(q, q)
            chemin.rewind()
            for (o in br.indices step 6) {
                chemin.moveTo(br[o], br[o + 1])
                chemin.quadTo(br[o + 2], br[o + 3], br[o + 4], br[o + 5])
            }
            toile.drawPath(chemin, plume)
            buissons[i] = image
            rayons[i] = cote / 2f / q
        }
    }

    private fun Toile.copier(image: Bitmap, x: Float, y: Float, r: Float, alpha: Float) {
        cadre.set(x - r, y - r, x + r, y + r)
        copie.alpha = (alpha.coerceIn(0f, 1f) * 255 + .5f).toInt()
        drawBitmap(image, null, cadre, copie)
    }

    private fun Toile.rond(x: Float, y: Float, r: Float, couleur: Int, alpha: Float) {
        plein.color = avec(couleur, alpha)
        drawCircle(x, y, max(.05f, r), plein)
    }

    fun dessiner(toile: Toile, scene: Scene, densite: Float, largeur: Float) {
        val e = scene.etat
        val s = scene.echelle
        preparer(scene, densite * s)
        val ms = scene.temps * 1000
        val kick = scene.secousse
        val niv = scene.niveau
        val lum = scene.lumiere
        toile.save()
        toile.translate(largeur / 2, scene.centre * densite)
        toile.scale(densite * s * scene.serre, densite * s * scene.serre)

        val grand = (if (e.ouvert > 0) 70 else 95) * (1 + scene.ouverture * .9f)
        toile.copier(fond, 0f, 0f, grand, scene.halo + kick * .2f + niv * .3f)

        trait.strokeWidth = max(1 / densite, .34f) / s
        val fa = min(1f, (scene.liaison + kick * .2f + niv * .35f) * 1.44f) * lum
        for (c in 0 until CLASSES_DE_LIENS) {
            val n = scene.nombres[c]
            if (n == 0) continue
            val l = scene.liens[c]
            chemin.rewind()
            for (i in 0 until n) {
                val o = i * 6
                chemin.moveTo(l[o], l[o + 1])
                chemin.quadTo(l[o + 2], l[o + 3], l[o + 4], l[o + 5])
            }
            trait.color = avec(BLEU, fa * (c + .5f) / CLASSES_DE_LIENS)
            toile.drawPath(chemin, trait)
        }

        scene.neurones.forEachIndexed { i, n ->
            toile.copier(buissons[i]!!, n.x, n.y, rayons[i] * n.k, min(1f, scene.branches * 1.15f) * min(1f, n.p) * lum)
        }

        val vif = if (e.ouvert > 0) 0f else .2f
        val gros = when (e) {
            EtatVisuel.ECOUTE -> 1.1f + kick * .9f
            EtatVisuel.PENSE -> 1.15f
            else -> 1 + niv * .9f
        }
        val souffle = ms / if (e == EtatVisuel.DORT) 1900 else 650
        for (n in scene.neurones) {
            val al = ((.66f + .3f * sin(souffle + n.ph).toFloat() + vif + kick * .4f + niv * .35f) * n.p * 1.15f)
                .coerceIn(0f, 1f) * lum
            val r = (.3f + n.t * .39f) * n.k * gros
            if (n.t > 1.82f) toile.copier(auraBleue, n.x, n.y, r * 7, al * .42f)
            toile.rond(n.x, n.y, r, BLEU, al)
            if (n.t > 1.25f) toile.rond(n.x, n.y, r * .5f, CLAIR, al * .75f)
            val w = if (scene.force > 0) scene.force * exp(-((hypot(n.x, n.y) - scene.rayon) / 24).pow(2)) else 0f
            if (w > .05f) {
                toile.rond(n.x, n.y, n.t * 2, OR, w * .22f)
                toile.rond(n.x, n.y, n.t * .55f * (1 + w * .9f), OR, w)
            }
        }
        etoiles(toile, scene, ms)
        toile.restore()
    }

    /** Les étoiles d'or et les influx qui courent de l'une à l'autre. */
    private fun etoiles(toile: Toile, scene: Scene, ms: Double) {
        val e = scene.etat
        val eclat = scene.eclat
        val liste = scene.etoiles
        val periode = if (e == EtatVisuel.DORT) 6000 else 2600
        for (k in 1 until liste.size) {
            val a = liste[k - 1]
            val b = liste[k]
            val tour = ms / periode + k * .37
            val u = (tour - floor(tour)).toFloat()
            if (b.age < 2 || hypot(a.x - b.x, a.y - b.y) >= 120 * (1 + scene.ouverture * .5f)) continue
            for (j in 0 until 6) {
                val v = u - j * .032f
                if (v < 0) break
                toile.rond(
                    a.x + (b.x - a.x) * v, a.y + (b.y - a.y) * v, .75f - j * .09f, OR,
                    .9f * eclat * sin(PI.toFloat() * u) * (1 - j / 6f) * min(a.presence, b.presence),
                )
            }
        }
        for (s in liste) {
            val g = s.age
            if (g < .35f) continue
            val nait = if (g < 3.4f) 1 - max(0f, (g - 1.5f) / 1.9f) else 0f
            val tw = .72f + .28f * sin(ms / 1100 + s.ph).toFloat()
            val di = max(nait, eclat) * min(1f, if (nait > 0) nait else s.p) * s.presence
            val r = (if (s.grosse) 1.35f else 1.05f) * (1 + nait * 1.9f) * s.k
            if (g < 1.9f) {
                for (i in 0 until s.traces) {
                    toile.rond(s.trace[i * 2], s.trace[i * 2 + 1], r * .55f * i / 16, OR, .5f * i / 16)
                }
            }
            if (s.grosse || nait > 0 || s.ph > 4.4f) toile.copier(auraOr, s.x, s.y, r * 6, (.34f + nait * .5f) * di)
            if (s.grosse || nait > 0 || s.ph > 5.4f) {
                val l = r * 3.2f
                trait.color = avec(OR, .5f * tw * di)
                trait.strokeWidth = .34f
                toile.drawLine(s.x - l, s.y, s.x + l, s.y, trait)
                toile.drawLine(s.x, s.y - l, s.x, s.y + l, trait)
            }
            toile.rond(s.x, s.y, r, OR, (tw + .1f + nait) * di)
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
 * La constellation. [niveau] : le micro ; [mots] : le compte des mots prononcés.
 * Purement décorative : la cible et sa description sont à l'écran qui la porte.
 */
@Composable
fun Visuel(
    entree: Entree,
    scene: Scene,
    modifier: Modifier = Modifier,
    anime: Boolean = true,
    niveau: () -> Float = { 0f },
    mots: () -> Int = { 0 },
    dernierGeste: () -> Long = { 0L },
    parole: () -> Float = { -1f },
) {
    val contexte = LocalContext.current
    val peintre = remember { Peintre() }
    var image by remember { mutableIntStateOf(0) }
    val actuelle by rememberUpdatedState(entree)
    val son by rememberUpdatedState(niveau)
    val voix by rememberUpdatedState(parole)
    val dits by rememberUpdatedState(mots)
    val geste by rememberUpdatedState(dernierGeste)
    val cycle = LocalLifecycleOwner.current
    val animations = Settings.Global.getFloat(contexte.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    val economie = economie()
    val immobile = !anime || economie || !animations

    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth.value
        val h = maxHeight.value
        Canvas(Modifier.fillMaxSize()) {
            // La lecture du compteur redessine à chaque image, sans recomposer.
            if (image > 0) drawIntoCanvas { peintre.dessiner(it.nativeCanvas, scene, density, size.width) }
        }
        // Image fixe : une seule, refaite quand quelque chose change.
        if (immobile) {
            LaunchedEffect(entree, w, h) {
                scene.taille(w, h)
                scene.avancer(0f, actuelle, 0f, calme = true)
                image++
            }
        } else {
            // La boucle, comme le capteur, s'arrête dès que l'application n'est plus au premier plan.
            LaunchedEffect(cycle, w, h) {
                scene.taille(w, h)
                cycle.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    val capteurs = contexte.getSystemService(SensorManager::class.java)
                    val inclinaison = Inclinaison()
                    val ecoute = object : SensorEventListener {
                        override fun onSensorChanged(e: SensorEvent) {
                            inclinaison.mesurer(e.values[0], e.values[1], e.values[2])
                            scene.viser(inclinaison.x, inclinaison.y)
                        }

                        override fun onAccuracyChanged(s: Sensor?, precision: Int) {}
                    }
                    capteurs?.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let {
                        capteurs.registerListener(ecoute, it, SensorManager.SENSOR_DELAY_GAME)
                    }
                    try {
                        var dit = dits()
                        var avant = withFrameNanos { it }
                        scene.avancer(0f, actuelle, son())
                        image++
                        var vue = actuelle
                        while (true) {
                            val t = withFrameNanos { it }
                            val e = actuelle
                            val images = cadence(
                                true, false, true, scene.etat, scene.enCours || e != vue,
                                SystemClock.elapsedRealtime() - geste(),
                            )
                            if (t - avant >= 1_000_000_000L / images - 3_000_000L) {
                                if (dits() != dit) {
                                    dit = dits()
                                    scene.impulsion()
                                }
                                scene.avancer((t - avant) / 1e9f, e, son(), parole = voix())
                                image++
                                avant = t
                                vue = e
                            }
                        }
                    } finally {
                        capteurs?.unregisterListener(ecoute)
                    }
                }
            }
        }
    }
}
