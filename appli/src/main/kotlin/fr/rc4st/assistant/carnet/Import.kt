package fr.rc4st.assistant.carnet

import android.content.SharedPreferences
import fr.rc4st.assistant.cle.Emballeur
import fr.rc4st.assistant.modeles.Json
import fr.rc4st.assistant.observation.masquer
import fr.rc4st.assistant.ui.Proposee
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** La relecture en cours : les lignes rassemblées, les notes proposées et le texte en train d'être tapé. */
data class Relecture(val lignes: List<String>, val propositions: List<Proposee>, val texte: String = "")

/** Écrite chiffrée à chaque geste : ni un retour ni un arrêt de l'appli ne la perdent. */
class BrouillonImport(private val fichier: File, private val emballeur: Emballeur) {
    fun ecrire(r: Relecture) {
        if (r.lignes.isEmpty() && r.propositions.isEmpty() && r.texte.isEmpty()) return effacer()
        val json = Json.ecrire(
            mapOf(
                "lignes" to r.lignes, "texte" to r.texte,
                "notes" to r.propositions.map { listOf(it.groupe, it.texte, it.date, it.gardee) },
            ),
        )
        val temporaire = File(fichier.path + ".tmp")
        FileOutputStream(temporaire).use {
            it.write(emballeur.emballer(json.toByteArray()))
            it.fd.sync()
        }
        temporaire.renameTo(fichier)
    }

    /** Nul s'il n'y a rien, ou rien de lisible. */
    fun lire(): Relecture? = runCatching {
        val m = Json.lire(emballeur.deballer(fichier.readBytes()).toString(Charsets.UTF_8)) as Map<*, *>
        Relecture(
            (m["lignes"] as List<*>).map { it as String },
            (m["notes"] as List<*>).map {
                val p = it as List<*>
                Proposee(p[0] as String, p[1] as String, p[2] as String, p[3] as Boolean)
            },
            m["texte"] as String,
        )
    }.getOrNull()

    fun effacer() {
        fichier.delete()
    }
}

/** [restent] : ce qui n'a pas pu être écrit, gardé pour réessayer. */
data class BilanImport(val entrees: Int, val rappels: Int, val laissees: Int, val restent: List<Proposee>) {
    val phrase: String
        get() = listOfNotNull(
            if (entrees == 1) "1 note de Nestor est entrée" else "$entrees notes de Nestor sont entrées",
            when (rappels) {
                0 -> null
                1 -> "1 est devenue un rappel"
                else -> "$rappels sont devenues des rappels"
            },
            when (laissees) {
                0 -> null
                1 -> "1 laissée : déjà là ou carnet plein"
                else -> "$laissees laissées : déjà là ou carnet plein"
            },
        ).joinToString(", ") + "."
}

private const val DATEES = "choses"
private const val BILAN = "bilan"

class ImportNestor(
    private val notes: Notes,
    private val noter: suspend (String, Long) -> String,
    private val preferences: SharedPreferences,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val fuseau: () -> ZoneId = ZoneId::systemDefault,
) {
    val bilan: String? get() = preferences.getString(BILAN, null)

    val datees: Set<String> get() = preferences.getStringSet(DATEES, emptySet()).orEmpty()

    fun oublier() {
        preferences.edit().clear().apply()
    }

    /** L'heure du rappel d'une date à venir : 9 h, sinon plus tard le même jour. Nulle si la date est passée. */
    private fun quand(date: String): Long? {
        val jour = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        return listOf(LocalTime.of(9, 0), LocalTime.of(19, 0), LocalTime.of(23, 59))
            .map { jour.atTime(it).atZone(fuseau()).toInstant().toEpochMilli() }
            .firstOrNull { it > horloge() }
    }

    /** Une note qui échoue n'arrête pas les autres. */
    suspend fun garder(propositions: List<Proposee>): BilanImport {
        val gardees = propositions.filter { it.gardee && it.texte.isNotBlank() }
        val (datees, simples) = gardees.map { it to quand(it.date) }.partition { it.second != null }
        val restent = mutableListOf<Proposee>()
        var rappels = 0
        for ((p, moment) in datees) {
            val id = runCatching { noter(p.texte.trim(), moment!!) }.getOrNull()
            if (id == null) {
                restent += p
            } else {
                rappels++
                preferences.edit().putStringSet(DATEES, this.datees + id).apply()
            }
        }
        val faites = runCatching { notes.retenirTout(simples.map { masquer(it.first.texte.trim()) }, DE_NESTOR) }
            .getOrElse { List(simples.size) { null } }
        simples.zip(faites).forEach { (p, fait) -> if (fait == null) restent += p.first }
        val bilan = BilanImport(faites.count { it == true }, rappels, faites.count { it == false }, restent)
        preferences.edit().putString(BILAN, bilan.phrase).apply()
        return bilan
    }
}
