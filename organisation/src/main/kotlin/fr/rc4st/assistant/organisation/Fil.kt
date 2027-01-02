package fr.rc4st.assistant.organisation

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val MINUTE = 60_000L
private const val CINQ = 5 * MINUTE

data class Bloc(val debut: Long, val fin: Long)

private fun arrondi(at: Long) = (at + CINQ - 1) / CINQ * CINQ

/** Ce qui occupe une journée : l'agenda, plus tout ce qui a une heure. */
private fun occupes(jour: LocalDate, taches: Collection<Tache>, agenda: List<Bloc>, sauf: Set<String>, zone: ZoneId) =
    (agenda + taches.filter { !it.faite && !it.confiee && it.jour == jour && it.heure != null && it.id !in sauf }.map {
        val s = instant(jour, it.heure!!, zone)
        Bloc(s, s + (if (it.categorie == Categorie.RDV) 60 else 25) * MINUTE)
    }).sortedBy { it.debut }

/** Le prochain trou d'au moins [minutes] ce jour-là, entre [de] et [jusqua] ; null s'il n'y en a pas. */
fun trou(
    depuis: Long, minutes: Int, jour: LocalDate, taches: Collection<Tache>, agenda: List<Bloc>, zone: ZoneId,
    sauf: Set<String> = emptySet(), de: LocalTime = LocalTime.of(8, 0), jusqua: LocalTime = LocalTime.of(20, 30),
): Long? {
    var a = arrondi(maxOf(depuis, instant(jour, de, zone)))
    val fin = instant(jour, jusqua, zone)
    for (b in occupes(jour, taches, agenda, sauf, zone)) {
        if (b.fin <= a) continue
        if (b.debut - a >= minutes * MINUTE) break
        a = arrondi(maxOf(a, b.fin + CINQ))
    }
    return a.takeIf { fin - a >= minutes * MINUTE }
}

/** « Dès que j'ai un moment » : 25 minutes libres entre 8 h 30 et 19 h 30, sur trois jours. */
fun premierMomentLibre(depuis: Long, taches: Collection<Tache>, agenda: List<Bloc>, zone: ZoneId): Long? =
    (0L..2L).firstNotNullOfOrNull {
        trou(
            if (it == 0L) depuis else 0, 25, depuis.jour(zone).plusDays(it), taches, agenda, zone,
            de = LocalTime.of(8, 30), jusqua = LocalTime.of(19, 30),
        )
    }

private fun Tache.glissee(a: Long, zone: ZoneId) = copy(heure = a.heure(zone), glisseDe = glisseDe ?: heure)

/** Le souple dépassé de 20 minutes passe au prochain trou du jour. Rend les tâches modifiées. */
fun glisser(taches: Collection<Tache>, agenda: List<Bloc>, at: Long, zone: ZoneId): List<Tache> {
    val h = at.heure(zone)
    if (h < LocalTime.of(8, 0) || h > LocalTime.of(20, 30)) return emptyList()
    val auj = at.jour(zone)
    val courant = taches.associateBy { it.id }.toMutableMap()
    return taches.filter {
        !it.faite && !it.confiee && it.jour == auj && it.heure != null && !it.rigide && it.urgence < 3 &&
            instant(auj, it.heure, zone) + 20 * MINUTE < at
    }.sortedBy { it.heure }.mapNotNull { t ->
        val a = trou(at + CINQ, 20, auj, courant.values, agenda, zone, setOf(t.id)) ?: return@mapNotNull null
        t.glissee(a, zone).also { courant[t.id] = it }
    }
}

data class Imprevu(val fin: Long, val decalees: List<Tache>, val restent: List<Tache>)

/** « Je suis pris jusqu'à… » : le souple dedans, ou déjà dépassé, va après. */
fun imprevu(jusqua: Long, taches: Collection<Tache>, agenda: List<Bloc>, at: Long, zone: ZoneId): Imprevu {
    val auj = at.jour(zone)
    val fin = minOf(maxOf(jusqua, at + 15 * MINUTE), instant(auj, LocalTime.of(23, 30), zone))
    val touchees = taches.filter {
        !it.faite && !it.confiee && it.jour == auj && it.heure != null &&
            instant(auj, it.heure, zone).let { s -> s < fin && s > at - 6 * 60 * MINUTE }
    }.sortedBy { it.heure }
    val courant = taches.associateBy { it.id }.toMutableMap()
    val decalees = mutableListOf<Tache>()
    val restent = mutableListOf<Tache>()
    for (t in touchees) {
        if (t.rigide || t.urgence >= 3) {
            if (instant(auj, t.heure!!, zone) >= at) restent += t
            continue
        }
        // Celles qui attendent encore leur tour ne comptent pas comme occupées.
        val sauf = touchees.map { it.id }.toSet() - decalees.map { it.id }.toSet()
        val a = trou(fin + CINQ, 20, auj, courant.values, agenda, zone, sauf)
        if (a == null) restent += t else t.glissee(a, zone).also { courant[t.id] = it; decalees += it }
    }
    return Imprevu(fin, decalees, restent)
}

/** La journée que montre le Fil : demain, le soir venu, s'il ne reste rien à heure fixe. */
fun jourDuFil(taches: Collection<Tache>, at: Long, zone: ZoneId): LocalDate {
    val auj = at.jour(zone)
    val h = at.heure(zone)
    val reste = taches.any { !it.faite && it.jour == auj && it.heure != null && it.heure > h }
    return if (h >= LocalTime.of(21, 0) && !reste) auj.plusDays(1) else auj
}
