package fr.rc4st.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import fr.rc4st.assistant.executeurs.RendezVous
import fr.rc4st.assistant.prise.Chose
import fr.rc4st.assistant.prise.Flux
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Une chose ou un rendez-vous du jour, posé sur la constellation. */
data class EtoileJour(
    val cle: String,
    val titre: String,
    val quand: String,
    val retard: Boolean,
    val chose: Chose? = null,
    val rdv: RendezVous? = null,
)

const val ETOILES_AU_PLUS = 6
private const val COURT = 36

/** Un titre d'étiquette : des mots entiers, « … » quand il en reste. Le titre complet s'ouvre au toucher. */
fun court(titre: String): String {
    val t = titre.trim().replace(Regex("\\s+"), " ")
    if (t.length <= COURT) return t
    val coupe = t.lastIndexOf(' ', COURT)
    return (if (coupe > 8) t.take(coupe) else t.take(COURT)).trimEnd(',', ';', ':') + " …"
}

/** Les retards d'abord, puis ce qui vient aujourd'hui, choses et rendez-vous mêlés dans l'ordre des heures. */
fun etoilesDuJour(flux: Flux, rdv: List<RendezVous>, maintenant: Long, zone: ZoneId): List<EtoileJour> {
    val choses = (flux.avance.enRetard + flux.avance.aujourdhui + flux.reste).filter { !it.faite }.distinctBy { it.id }
    val retards = choses
        .filter { it in flux.avance.enRetard || (it.prevue != null && it.prevue!! < maintenant) }
        .sortedBy { it.prevue ?: Long.MAX_VALUE }
        .map { EtoileJour(it.id, it.titre, "en retard", true, chose = it) }
    val retardes = retards.map { it.cle }.toSet()
    val aujourdhui = flux.avance.aujourdhui.filter { !it.faite && it.id !in retardes }.map {
        (it.prevue ?: Long.MAX_VALUE) to EtoileJour(
            it.id, it.titre, it.prevue?.let { t -> heureLisible(t, zone) }.orEmpty(), false, chose = it,
        )
    }
    val rendezVous = duJour(rdv, maintenant, zone).filter { !it.journee && it.fin > maintenant }.map {
        it.debut to EtoileJour("rdv:${it.entree}:${it.debut}", it.titre, heureLisible(it.debut, zone), false, rdv = it)
    }
    return (retards + (aujourdhui + rendezVous).sortedBy { it.first }.map { it.second }).take(ETOILES_AU_PLUS)
}

data class Boite(val x: Float, val y: Float, val l: Float, val h: Float) {
    val droite get() = x + l
    val bas get() = y + h

    fun touche(o: Boite) = x < o.droite && o.x < droite && y < o.bas && o.y < bas

    fun dans(c: Boite) = x >= c.x && y >= c.y && droite <= c.droite && bas <= c.bas
}

/**
 * Pose une étiquette près de chaque étoile : jamais hors du [cadre], jamais sur une autre étiquette ni sur une
 * étoile. [points] et [tailles] : des couples (x, y) et (largeur, hauteur). [avant] garde le côté choisi
 * tant qu'il convient, pour que rien ne saute. Nul s'il n'y a vraiment plus de place.
 */
fun placer(
    points: List<Pair<Float, Float>>,
    tailles: List<Pair<Float, Float>>,
    cadre: Boite,
    ecart: Float,
    avant: Array<Int?> = arrayOfNulls(points.size),
): List<Boite?> {
    val prises = points.mapTo(mutableListOf()) { (x, y) -> Boite(x - ecart * .7f, y - ecart * .7f, ecart * 1.4f, ecart * 1.4f) }
    return points.indices.map { i ->
        val (x, y) = points[i]
        val (l, h) = tailles[i]
        fun serre(v: Float) = v.coerceIn(cadre.x, maxOf(cadre.x, cadre.droite - l))
        val cotes = listOf(
            Boite(serre(x - l / 2), y + ecart, l, h),
            Boite(serre(x - l / 2), y - ecart - h, l, h),
            Boite(x + ecart, y - h / 2, l, h),
            Boite(x - ecart - l, y - h / 2, l, h),
        )
        fun libre(b: Boite) = b.dans(cadre) && prises.none { it.touche(b) }
        var choix = avant[i]?.takeIf { libre(cotes[it]) } ?: cotes.indices.firstOrNull { libre(cotes[it]) }
        var boite = choix?.let { cotes[it] }
        if (boite == null) {
            // Aucun côté : on descend tout le cadre et on prend la place libre la plus proche.
            choix = null
            val pas = maxOf(4f, h / 4)
            val colonnes = listOf(serre(x - l / 2), cadre.x, maxOf(cadre.x, cadre.droite - l))
            boite = generateSequence(cadre.y) { it + pas }.takeWhile { it + h <= cadre.bas }
                .flatMap { v -> colonnes.asSequence().map { Boite(it, v, l, h) } }
                .filter(::libre)
                .minByOrNull { abs(it.y + h / 2 - y) + abs(it.x + l / 2 - x) }
        }
        avant[i] = choix
        boite?.also { prises += it }
    }
}

/**
 * Les cibles et les étiquettes des étoiles. [places] : la position de chacune, de 0 à 1 ; lue au placement
 * seulement, pour suivre le mouvement sans tout recomposer. [haut] et [bas] : la part que les textes occupent.
 */
@Composable
fun Etoiles(
    etoiles: List<EtoileJour>,
    places: () -> Map<String, Pair<Float, Float>>,
    haut: () -> Int,
    bas: () -> Int,
    ouvrir: (EtoileJour) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = LocalTeintes.current
    val cotes = remember { mutableMapOf<String, Int>() }
    Layout(
        modifier = modifier.fillMaxSize(),
        content = {
            etoiles.forEach { e ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { ouvrir(e) }
                        .semantics { contentDescription = "${e.titre}, ${e.quand}".trimEnd(',', ' ') },
                )
            }
            etoiles.forEach { e ->
                Text(
                    if (e.quand.isEmpty()) court(e.titre) else "${court(e.titre)} · ${e.quand}",
                    Modifier
                        .testTag("etiquette")
                        .clearAndSetSemantics {}
                        .background(Color.Black.copy(alpha = .68f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    style = style(13, couleur = if (e.retard) t.ambre else t.texte),
                    textAlign = TextAlign.Center,
                )
            }
        },
    ) { mesurables, contraintes ->
        val w = contraintes.maxWidth
        val h = contraintes.maxHeight
        val n = etoiles.size
        val cibles = mesurables.take(n).map { it.measure(Constraints()) }
        val large = minOf(170.dp.roundToPx(), w / 2 - 8.dp.roundToPx()).coerceAtLeast(1)
        val textes = mesurables.drop(n).map { it.measure(Constraints(maxWidth = large)) }
        layout(w, h) {
            val ou = places()
            val points = etoiles.map { e -> ou[e.cle]?.let { it.first * w to it.second * h } }
            val connues = points.indices.filter { points[it] != null }
            val dessus = haut().toFloat()
            val cadre = Boite(8.dp.toPx(), dessus, w - 16.dp.toPx(), h - bas() - dessus)
            val avant: Array<Int?> = Array(connues.size) { cotes[etoiles[connues[it]].cle] }
            val boites = placer(
                connues.map { points[it]!! },
                connues.map { textes[it].width.toFloat() to textes[it].height.toFloat() },
                cadre, 16.dp.toPx(), avant,
            )
            connues.forEachIndexed { k, i ->
                val (x, y) = points[i]!!
                cibles[i].place((x - cibles[i].width / 2).roundToInt(), (y - cibles[i].height / 2).roundToInt())
                avant[k]?.let { cotes[etoiles[i].cle] = it } ?: cotes.remove(etoiles[i].cle)
                boites[k]?.let { textes[i].place(it.x.roundToInt(), it.y.roundToInt()) }
            }
        }
    }
}
