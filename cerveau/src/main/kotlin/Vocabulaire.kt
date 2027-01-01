package fr.rc4st.assistant.cerveau

const val UTILISATEUR = "utilisateur"

const val CHOSE_NOTEE = "chose.notee"
const val CHOSE_PLANIFIEE = "chose.planifiee"
const val CHOSE_REPORTEE = "chose.reportee"
const val CHOSE_FAITE = "chose.faite"
const val CHOSE_ROUVERTE = "chose.rouverte"
const val CHOSE_ABANDONNEE = "chose.abandonnee"
const val ECHANGE_RECU = "echange.recu"
const val ECHANGE_ENVOYE = "echange.envoye"
const val LIEU_ARRIVEE = "lieu.arrivee"
const val LIEU_DEPART = "lieu.depart"
const val SOMMEIL_NUIT = "sommeil.nuit"
const val ECOUTE = "ecoute"

/** Nature d'une chose dont on ne sait pas ce qu'elle est (un import, par exemple) : aucun constat n'en parle. */
const val NATURE_INCONNUE = "inconnue"

/** Raisons de report reconnues. Elles viennent de l'utilisateur, jamais d'une déduction. */
val RAISONS = listOf("temps", "attente", "priorite", "envie", "flou")

private fun brouillon(
    type: String,
    at: Long,
    source: Source,
    vararg contenu: Pair<String, Any?>,
    entites: List<String> = emptyList(),
    sensibilite: Sensibilite = Sensibilite.NORMAL,
) = Brouillon(
    at, at, source, type,
    contenu.mapNotNull { (cle, v) -> v?.let { cle to "$it" } }.toMap(),
    entites, sensibilite,
)

fun choseNotee(
    chose: String, titre: String, nature: String, at: Long,
    capsule: String? = null, sphere: String? = null, prevue: Long? = null,
    source: Source = Source(UTILISATEUR), entites: List<String> = emptyList(),
    sensibilite: Sensibilite = Sensibilite.NORMAL,
) = brouillon(
    CHOSE_NOTEE, at, source,
    "chose" to chose, "titre" to titre, "nature" to nature, "capsule" to capsule, "sphere" to sphere, "prevue" to prevue,
    entites = entites, sensibilite = sensibilite,
)

fun chosePlanifiee(chose: String, prevue: Long, at: Long, source: Source = Source(UTILISATEUR)) =
    brouillon(CHOSE_PLANIFIEE, at, source, "chose" to chose, "prevue" to prevue)

fun choseReportee(chose: String, de: Long, a: Long, at: Long, raison: String? = null, source: Source = Source(UTILISATEUR)) =
    brouillon(CHOSE_REPORTEE, at, source, "chose" to chose, "de" to de, "a" to a, "raison" to raison)

fun choseFaite(chose: String, at: Long, source: Source = Source(UTILISATEUR)) =
    brouillon(CHOSE_FAITE, at, source, "chose" to chose)

fun choseRouverte(chose: String, at: Long, source: Source = Source(UTILISATEUR)) =
    brouillon(CHOSE_ROUVERTE, at, source, "chose" to chose)

fun choseAbandonnee(chose: String, at: Long, source: Source = Source(UTILISATEUR)) =
    brouillon(CHOSE_ABANDONNEE, at, source, "chose" to chose)

fun echangeRecu(canal: String, personne: String, at: Long, source: Source, minutes: Int? = null) =
    brouillon(ECHANGE_RECU, at, source, "canal" to canal, "minutes" to minutes, entites = listOf(personne))

fun echangeEnvoye(canal: String, personne: String, at: Long, source: Source, minutes: Int? = null) =
    brouillon(ECHANGE_ENVOYE, at, source, "canal" to canal, "minutes" to minutes, entites = listOf(personne))

fun lieuArrivee(lieu: String, at: Long, source: Source, entites: List<String> = emptyList()) =
    brouillon(LIEU_ARRIVEE, at, source, "lieu" to lieu, entites = entites)

fun lieuDepart(lieu: String, at: Long, source: Source, entites: List<String> = emptyList()) =
    brouillon(LIEU_DEPART, at, source, "lieu" to lieu, entites = entites)

/** Daté au réveil. */
fun sommeilNuit(minutes: Int, reveil: Long, source: Source) =
    brouillon(SOMMEIL_NUIT, reveil, source, "minutes" to minutes, sensibilite = Sensibilite.SANTE)

fun ecoute(at: Long, source: Source, artiste: String? = null, genre: String? = null) =
    brouillon(ECOUTE, at, source, "artiste" to artiste, "genre" to genre)
