package fr.rc4st.assistant.consultation

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import fr.rc4st.assistant.connecteurs.interdite
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/*
 * Lire ce qu'une appli montre dans son widget. Le widget n'est jamais affiché : la vue est gonflée hors
 * écran, on en lit les textes, et c'est tout. Aucun service d'accessibilité.
 */

private const val HOTE = 4107
private const val TEXTE_MAX = 1_500
private const val POSE = 1_500L

/** Un widget que la personne peut choisir. */
data class WidgetPropose(val appli: String, val nom: String, val fournisseur: ComponentName)

/** Sans la vue d'erreur d'Android, dont le texte ne vient pas de l'appli. */
private class VueMuette(contexte: Context) : AppWidgetHostView(contexte) {
    override fun getErrorView(): View = View(context)
}

/** [elleMeme] : Alma ne se lit pas ; seul l'essai sur émulateur, dont le widget est le sien, la laisse passer. */
class Widgets(contexte: Context, private val elleMeme: String = contexte.packageName) {
    private val contexte = contexte.applicationContext
    private val gestionnaire: AppWidgetManager? = this.contexte.getSystemService(AppWidgetManager::class.java)
    private val fil = Handler(Looper.getMainLooper())
    private val hote by lazy {
        object : AppWidgetHost(this.contexte, HOTE) {
            override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo?): AppWidgetHostView =
                VueMuette(context)
        }
    }

    /** Les applis par défaut pour les SMS et le courrier, et Alma : jamais. */
    private fun reservees(): Set<String> {
        val courrier = contexte.packageManager
            .resolveActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")), 0)?.activityInfo?.packageName
        return setOfNotNull(elleMeme, Telephony.Sms.getDefaultSmsPackage(contexte), courrier)
    }

    private fun appli(paquet: String) = runCatching {
        val p = contexte.packageManager
        p.getApplicationLabel(p.getApplicationInfo(paquet, 0)).toString()
    }.getOrDefault(paquet)

    private fun permis(info: AppWidgetProviderInfo, reservees: Set<String>): Boolean {
        val paquet = info.provider.packageName
        return !interdite(paquet, "${appli(paquet)} ${info.loadLabel(contexte.packageManager)}", reservees)
    }

    fun proposes(): List<WidgetPropose> {
        val reservees = reservees()
        return gestionnaire?.installedProviders.orEmpty().filter { permis(it, reservees) }
            .map { WidgetPropose(appli(it.provider.packageName), it.loadLabel(contexte.packageManager), it.provider) }
            .sortedWith(compareBy({ it.appli.lowercase() }, { it.nom.lowercase() }))
    }

    fun reserver(): Int = hote.allocateAppWidgetId()

    /** Faux : Android demande d'abord l'accord, avec [demande]. */
    fun lier(id: Int, fournisseur: ComponentName) = gestionnaire?.bindAppWidgetIdIfAllowed(id, fournisseur) == true

    fun demande(id: Int, fournisseur: ComponentName): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, fournisseur)

    fun aRegler(id: Int): Boolean {
        val info = gestionnaire?.getAppWidgetInfo(id) ?: return false
        val facultatif = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        return info.configure != null && !facultatif
    }

    fun regler(activite: Activity, id: Int, code: Int) = hote.startAppWidgetConfigureActivityForResult(activite, id, 0, code, null)

    fun liberer(id: Int) = runCatching { hote.deleteAppWidgetId(id) }

    /** Les textes du widget, bornés ; vide s'il n'en montre pas. Bloquant : jamais sur le fil de l'écran. */
    fun lire(id: Int, delaiMs: Long): String {
        check(Looper.myLooper() != Looper.getMainLooper())
        val fini = CountDownLatch(1)
        var lu = ""
        fil.post {
            try {
                val info = gestionnaire?.getAppWidgetInfo(id)
                // La règle se revérifie à chaque lecture : les applis par défaut peuvent avoir changé.
                if (info == null || !permis(info, reservees())) return@post fini.countDown()
                hote.startListening()
                val vue = hote.createView(contexte, id, info)
                val d = contexte.resources.displayMetrics.density
                fun poser() {
                    val l = (360 * d).toInt()
                    val h = (640 * d).toInt()
                    vue.measure(
                        View.MeasureSpec.makeMeasureSpec(l, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                    )
                    vue.layout(0, 0, l, h)
                }
                poser()
                // Les listes d'un widget arrivent un instant après.
                fil.postDelayed({
                    runCatching {
                        poser()
                        lu = textes(vue)
                    }
                    runCatching { hote.stopListening() }
                    fini.countDown()
                }, minOf(POSE, delaiMs * 2 / 3))
            } catch (e: Exception) {
                fini.countDown()
            }
        }
        fini.await(delaiMs, TimeUnit.MILLISECONDS)
        return lu
    }

    private fun textes(vue: View): String {
        val lignes = LinkedHashSet<String>()
        fun lire(v: View) {
            if (v.visibility != View.VISIBLE) return
            (v as? TextView)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lignes::add)
            v.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(lignes::add)
            if (v is ViewGroup) for (i in 0 until v.childCount) lire(v.getChildAt(i))
        }
        lire(vue)
        return lignes.joinToString("\n").take(TEXTE_MAX)
    }
}
