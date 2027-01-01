package fr.rc4st.assistant.executeurs

import fr.rc4st.assistant.cerveau.*
import kotlin.random.Random

/**
 * Actes, pannes et redémarrages au hasard, avec ou sans gestes à la main dans l'agenda.
 * Toujours : les entrées des autres intactes, jamais deux entrées pour une chose.
 * Sans geste à la main : à la fin, l'agenda est exactement juste et aucune question n'est posée.
 */
fun sequencesAleatoires(n: Int = 400, graine: Int = 20270101): List<String> {
    val ratees = ArrayList<String>()
    for (s in 0 until n) {
        val r = Random(graine + s)
        val mains = s % 2 == 1
        val b = Banc()
        b.fa.aLui("x", "à lui", b.at + H)
        b.fa.aLui("y", "t0", b.at + 600 * H)
        val etrangeres = b.fa.entrees.values.toList()
        val ids = ArrayList<String>()
        val trace = ArrayList<String>()
        fun nosEntrees() = b.fa.entrees.keys.filter { it != "x" && it != "y" }
        repeat(40) {
            b.at += r.nextLong(1, 90) * MIN
            val date = b.at + r.nextLong(1, 500) * H
            val id = if (ids.isEmpty()) null else ids[r.nextInt(ids.size)]
            val acte = r.nextInt(if (mains) 16 else 12)
            trace += "$acte:$id"
            val une = nosEntrees().let { if (it.isEmpty()) null else it[r.nextInt(it.size)] }
            when {
                acte == 0 || id == null -> { val c = "c${ids.size}"; b.noter(c, "t$c", date.takeIf { r.nextInt(5) > 0 }); ids += c }
                acte == 1 -> b.planifier(id, date)
                acte == 2 -> b.reporter(id, date)
                acte == 3 -> b.finir(id)
                acte == 4 -> b.rouvrir(id)
                acte == 5 -> b.abandonner(id)
                acte == 6 -> if (r.nextInt(3) == 0) { b.coeur.oublierChose(id, b.at); ids -= id }
                acte == 7 -> { b.fa.panne = Genre.PANNE; b.fa.effet = r.nextBoolean() }
                acte == 8 -> b.fa.coupure = listOf(null, Genre.REFUS, Genre.PANNE)[r.nextInt(3)]
                acte == 9 -> b.demarrer()
                acte == 12 -> une?.let { b.fa.aLaMain(it, debut = minute(date)) }
                acte == 13 -> une?.let { b.fa.entrees.remove(it) }
                acte == 14 -> une?.let { b.fa.remplacer(it, r.nextBoolean()) }
                acte == 15 -> b.ouvertes().firstOrNull()?.let {
                    b.coeur.repondre(it.id, it.contenu!!.getValue("choix." + r.nextInt(2)), b.at)
                }
                else -> b.essai()
            }
        }
        b.fa.coupure = null
        b.fa.panne = null
        repeat(3) { b.at += MIN; b.synchro() }
        val avant = b.fa.ecritures
        b.synchro()

        val notres = b.fa.entrees.values.filter { it.id != "x" && it.id != "y" }
        val doublees = notres.mapNotNull { it.chose }.groupBy { it }.any { it.value.size > 1 }
        var faux = doublees || etrangeres.any { b.fa.entrees[it.id] != it } || b.fa.ecritures != avant
        if (!mains) {
            val attendu = b.coeur.etat(b.at).choses.values.filter { it.etat == EtatChose.OUVERTE && it.prevue != null }
                .map { "${it.id}|${it.titre}|${minute(it.prevue!!)}" }.sorted()
            val obtenu = notres.map { "${it.chose}|${it.titre}|${it.debut}" }.sorted()
            faux = faux || attendu != obtenu || b.questions().isNotEmpty()
        }
        if (faux) ratees += "séquence $s : $trace"
    }
    return ratees
}
