package fr.rc4st.assistant.rendu

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

const val ETIQUETTE = "Rendu"

private const val EGL_ES3 = 0x40

private fun tampon(valeurs: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(valeurs.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(valeurs)
        position(0)
    }

private const val POINTS_PAR_LIEN = 24
private const val ECHANTILLONS = 4

private class Programme(val nom: Int) {
    private val places = HashMap<String, Int>()

    fun place(uniforme: String) = places.getOrPut(uniforme) { GLES30.glGetUniformLocation(nom, uniforme) }

    fun poser(uniforme: String, points: FloatBuffer) =
        GLES30.glUniform2fv(place(uniforme), points.capacity() / 2, points)

    fun poser(uniforme: String, vararg v: Float) {
        val p = place(uniforme)
        when (v.size) {
            1 -> GLES30.glUniform1f(p, v[0])
            2 -> GLES30.glUniform2f(p, v[0], v[1])
            else -> GLES30.glUniform3f(p, v[0], v[1], v[2])
        }
    }
}

private class Cible(val texture: Int, val cadre: Int, val w: Int, val h: Int)

/**
 * La constellation mêlée de poussière, ses étoiles, le flou lumineux et la composition, dans une surface OpenGL ES 3.0.
 * [mesurer] : écrit les images par seconde au journal (versions de travail).
 */
class ToilePoussiere(
    private val surface: SurfaceTexture,
    private val taille: () -> Pair<Int, Int>,
    private val densite: Float,
    private val mesurer: Boolean,
) : Toile {
    private var ecran: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var contexte: EGLContext = EGL14.EGL_NO_CONTEXT
    private var fenetre: EGLSurface = EGL14.EGL_NO_SURFACE
    private lateinit var grain: Programme
    private lateinit var lien: Programme
    private lateinit var halo: Programme
    private lateinit var flou: Programme
    private lateinit var fond: Programme
    private var grainsVao = 0
    private var liensVao = 0
    private var lisseCadre = 0
    private var lisseTampon = 0
    private var lisse = true
    private val neurones = tampon(FloatArray(NEURONES * 2))
    private var halosVao = 0
    private var halosVbo = 0
    private var vide = 0
    private var cibles = emptyList<Cible>()
    private var tailleCibles = 0 to 0
    private var flottant = false
    private val resolution = Resolution(densite)
    private val halos = tampon(FloatArray(NEURONES * 4))
    private var images = 0
    private var depuis = 0L
    private var comptees = 0
    private var duree = 0f

    override fun ouvrir() {
        ecran = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(ecran, version, 0, version, 1)) { "EGL indisponible" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val trouvees = IntArray(1)
        val voulue = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL_ES3, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(ecran, voulue, 0, configs, 0, 1, trouvees, 0) && trouvees[0] > 0) { "Pas d'ES 3" }
        contexte = EGL14.eglCreateContext(
            ecran, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        check(contexte != EGL14.EGL_NO_CONTEXT) { "Contexte refusé" }
        fenetre = EGL14.eglCreateWindowSurface(ecran, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(fenetre != EGL14.EGL_NO_SURFACE) { "Surface refusée" }
        check(EGL14.eglMakeCurrent(ecran, fenetre, fenetre, contexte)) { "Contexte inutilisable" }

        val extensions = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty()
        flottant = "GL_EXT_color_buffer_float" in extensions || "GL_EXT_color_buffer_half_float" in extensions
        grain = programme(GRAIN_SOMMET, GRAIN_POINT)
        lien = programme(LIEN_SOMMET, LIEN_POINT)
        halo = programme(HALO_SOMMET, HALO_POINT)
        flou = programme(ECRAN_SOMMET, FLOU)
        fond = programme(ECRAN_SOMMET, COMPOSITION)

        val noms = IntArray(4)
        GLES30.glGenVertexArrays(4, noms, 0)
        grainsVao = noms[0]
        halosVao = noms[1]
        vide = noms[2]
        liensVao = noms[3]
        val vbos = IntArray(3)
        GLES30.glGenBuffers(3, vbos, 0)
        attribuer(grainsVao, vbos[0], tampon(CORPS.grains), GLES30.GL_STATIC_DRAW, 32, 0, 4 to 0, 4 to 16)
        attribuer(liensVao, vbos[2], tampon(CORPS.segments), GLES30.GL_STATIC_DRAW, 24, 1, 4 to 0, 2 to 16)
        halosVbo = vbos[1]
        attribuer(halosVao, halosVbo, halos, GLES30.GL_DYNAMIC_DRAW, 16, 0, 4 to 0)
        erreurs("préparation")
        Log.i(ETIQUETTE, "GL prêt : ${GLES30.glGetString(GLES30.GL_RENDERER)}, flottant=$flottant")
    }

    /** [plan] : la taille et le décalage de chaque attribut, dans l'ordre. */
    private fun attribuer(
        vao: Int, vbo: Int, donnees: FloatBuffer, usage: Int, pas: Int, diviseur: Int, vararg plan: Pair<Int, Int>,
    ) {
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, donnees.capacity() * 4, donnees, usage)
        plan.forEachIndexed { i, (n, decalage) ->
            GLES30.glEnableVertexAttribArray(i)
            GLES30.glVertexAttribPointer(i, n, GLES30.GL_FLOAT, false, pas, decalage)
            GLES30.glVertexAttribDivisor(i, diviseur)
        }
    }

    private fun programme(sommet: String, point: String): Programme {
        val p = GLES30.glCreateProgram()
        for ((sorte, code) in listOf(GLES30.GL_VERTEX_SHADER to sommet, GLES30.GL_FRAGMENT_SHADER to point)) {
            val s = GLES30.glCreateShader(sorte)
            GLES30.glShaderSource(s, code)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "Shader : ${GLES30.glGetShaderInfoLog(s)}" }
            GLES30.glAttachShader(p, s)
            GLES30.glDeleteShader(s)
        }
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Programme : ${GLES30.glGetProgramInfoLog(p)}" }
        return Programme(p)
    }

    private fun cible(w: Int, h: Int, enFlottant: Boolean): Cible {
        val t = IntArray(1)
        GLES30.glGenTextures(1, t, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, if (enFlottant) GLES30.GL_RGBA16F else GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA,
            if (enFlottant) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE, null,
        )
        for ((nom, valeur) in listOf(
            GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR,
            GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE,
        )) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, nom, valeur)
        val f = IntArray(1)
        GLES30.glGenFramebuffers(1, f, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, f[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, t[0], 0)
        return Cible(t[0], f[0], w, h)
    }

    private fun jeterCibles() {
        for (c in cibles) {
            GLES30.glDeleteTextures(1, intArrayOf(c.texture), 0)
            GLES30.glDeleteFramebuffers(1, intArrayOf(c.cadre), 0)
        }
        cibles = emptyList()
        jeterLisse()
    }

    private fun jeterLisse() {
        if (lisseCadre == 0) return
        GLES30.glDeleteFramebuffers(1, intArrayOf(lisseCadre), 0)
        GLES30.glDeleteRenderbuffers(1, intArrayOf(lisseTampon), 0)
        lisseCadre = 0
    }

    private fun preparerCibles(w: Int, h: Int) {
        if (tailleCibles == w to h && cibles.isNotEmpty()) return
        jeterCibles()
        tailleCibles = w to h
        fun tout(enFlottant: Boolean) = listOf(1, 4, 4, 12, 12).map { cible(maxOf(2, w / it), maxOf(2, h / it), enFlottant) }
        cibles = tout(flottant)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, cibles[0].cadre)
        if (flottant && GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            jeterCibles()
            flottant = false
            cibles = tout(false)
        }
        if (lisse) preparerLisse(w, h)
        erreurs("cibles")
    }

    /** Les liens sont fins : on dessine à plusieurs échantillons quand la surface le permet. */
    private fun preparerLisse(w: Int, h: Int) {
        val noms = IntArray(2)
        GLES30.glGenRenderbuffers(1, noms, 0)
        GLES30.glGenFramebuffers(1, noms, 1)
        lisseTampon = noms[0]
        lisseCadre = noms[1]
        val format = if (flottant) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
        val possibles = IntArray(1)
        GLES30.glGetInternalformativ(GLES30.GL_RENDERBUFFER, format, GLES30.GL_SAMPLES, 1, possibles, 0)
        val n = minOf(ECHANTILLONS, possibles[0])
        if (n > 1) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, lisseTampon)
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, n, format, w, h)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, lisseCadre)
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, lisseTampon,
            )
        }
        val ok = n > 1 && GLES30.glGetError() == GLES30.GL_NO_ERROR &&
            GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        if (!ok) {
            jeterLisse()
            lisse = false
        }
    }

    private fun passe(de: Cible, vers: Cible, dx: Float, dy: Float) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, vers.cadre)
        GLES30.glViewport(0, 0, vers.w, vers.h)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, de.texture)
        flou.poser("pas", dx / vers.w, dy / vers.h)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    override fun dessiner(image: Image): Boolean {
        val (largeur, hauteur) = taille()
        if (largeur <= 0 || hauteur <= 0) return true
        val mesure = images++ % 12 == 0
        val debut = if (mesure) System.nanoTime() else 0L
        val r = resolution.valeur
        val w = maxOf(2, (largeur / densite * r).toInt())
        val h = maxOf(2, (hauteur / densite * r).toInt())
        preparerCibles(w, h)
        val (nette, b0, b1, b2, b3) = cibles

        val large = minOf(w.toFloat(), h / ELANCEMENT).toInt()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (lisseCadre != 0) lisseCadre else nette.cadre)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glViewport((w - large) / 2, 0, large, h)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

        neurones.position(0)
        neurones.put(image.neurones)
        neurones.position(0)
        fun regler(p: Programme) {
            GLES30.glUseProgram(p.nom)
            p.poser("T", image.t)
            p.poser("H", image.h)
            p.poser("A", image.a)
            p.poser("O", image.o)
            p.poser("L", image.l)
            p.poser("P", image.p)
            p.poser("V", 1f)
            p.poser("Z", image.z)
            p.poser("S", image.s)
            p.poser("X", image.dose)
            p.poser("px", r * 1.9f)
            p.poser("C", image.cx, image.cy)
            p.poser("foc", image.focX, image.focY, image.focZ)
            p.poser("K", neurones)
        }
        if (image.dose < .99f) {
            regler(lien)
            GLES30.glBindVertexArray(liensVao)
            GLES30.glDrawArraysInstanced(GLES30.GL_LINE_STRIP, 0, POINTS_PAR_LIEN, CORPS.segments.size / 6)
        }
        regler(grain)
        GLES30.glBindVertexArray(grainsVao)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, GRAINS)

        halos.position(0)
        halos.put(image.halos)
        halos.position(0)
        GLES30.glUseProgram(halo.nom)
        halo.poser("H", image.h)
        halo.poser("C", image.cx, image.cy)
        halo.poser("px", r)
        GLES30.glBindVertexArray(halosVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, halosVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, NEURONES * 16, halos)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, NEURONES)

        if (lisseCadre != 0) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, lisseCadre)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, nette.cadre)
            GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST)
        }

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(vide)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUseProgram(flou.nom)
        GLES30.glUniform1i(flou.place("s"), 0)
        passe(nette, b0, 1f, 0f)
        passe(b0, b1, 0f, 1f)
        passe(b1, b0, 1f, 0f)
        passe(b0, b1, 0f, 1f)
        passe(b1, b2, 1f, 0f)
        passe(b2, b3, 0f, 1f)
        passe(b3, b2, 1.6f, 0f)
        passe(b2, b3, 0f, 1.6f)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, largeur, hauteur)
        GLES30.glUseProgram(fond.nom)
        listOf(nette to "s", b1 to "h", b3 to "i").forEachIndexed { i, (c, nom) ->
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + i)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, c.texture)
            GLES30.glUniform1i(fond.place(nom), i)
        }
        fond.poser("E", image.e)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        if (mesure) {
            GLES30.glFinish()
            duree = (System.nanoTime() - debut) / 1e6f
            if (resolution.mesurer(duree)) {
                lisse = false
                jeterLisse()
                Log.i(ETIQUETTE, "résolution baissée : ${resolution.valeur}")
            }
        }
        if (mesurer) {
            erreurs("image")
            compter(w, h)
        }
        if (!EGL14.eglSwapBuffers(ecran, fenetre)) {
            Log.w(ETIQUETTE, "surface perdue : ${EGL14.eglGetError()}")
            return false
        }
        return true
    }

    private fun compter(w: Int, h: Int) {
        val maintenant = SystemClock.elapsedRealtime()
        if (depuis == 0L) depuis = maintenant
        comptees++
        if (maintenant - depuis >= 4_000) {
            val parSeconde = comptees * 1000f / (maintenant - depuis)
            Log.i(ETIQUETTE, "MESURE images/s=%.1f ms=%.1f interne=%dx%d".format(parSeconde, duree, w, h))
            depuis = maintenant
            comptees = 0
        }
    }

    private fun erreurs(ou: String) {
        var e = GLES30.glGetError()
        while (e != GLES30.GL_NO_ERROR) {
            Log.e(ETIQUETTE, "erreur GL $e ($ou)")
            e = GLES30.glGetError()
        }
    }

    override fun fermer() {
        if (ecran == EGL14.EGL_NO_DISPLAY) return
        // Détruire le contexte emporte tout ce qu'il contient.
        EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (fenetre != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(ecran, fenetre)
        if (contexte != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(ecran, contexte)
        EGL14.eglReleaseThread()
        fenetre = EGL14.EGL_NO_SURFACE
        contexte = EGL14.EGL_NO_CONTEXT
        ecran = EGL14.EGL_NO_DISPLAY
    }
}
