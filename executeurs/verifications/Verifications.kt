package fr.rc4st.assistant.executeurs

import kotlin.system.exitProcess

fun main() {
    Certificats.faireConfiance()
    val cas = CAS + CAS_MAISON
    var ko = 0
    for (c in cas) {
        var erreur: Throwable? = null
        val ok = try { c.verif(Banc()) } catch (t: Throwable) { erreur = t; false }
        if (!ok) ko++
        println("${if (ok) "OK" else "KO"}  ${c.nom}${erreur?.let { " [$it]" }.orEmpty()}")
    }
    val ratees = try { sequencesAleatoires() } catch (t: Throwable) { t.printStackTrace(); listOf("$t") }
    ratees.take(3).forEach { println("KO  $it") }
    if (ratees.isNotEmpty()) ko++
    println("${if (ratees.isEmpty()) "OK" else "KO"}  400 séquences au hasard sur l'agenda, ${ratees.size} en défaut")
    println("${cas.size + 1 - ko} sur ${cas.size + 1}")
    if (ko > 0) exitProcess(1)
}
