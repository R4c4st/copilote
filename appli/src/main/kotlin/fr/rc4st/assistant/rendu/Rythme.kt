package fr.rc4st.assistant.rendu

const val IMAGES_ACTIF = 60
const val IMAGES_REPOS = 30
const val IMAGES_SOMMEIL = 12

/** Après un toucher, le temps pendant lequel l'image reste fluide. */
const val ELAN_APRES_GESTE = 2_500L

/** Images par seconde d'une image fixe : de quoi tourner les pages et retirer une icône. */
const val IMAGES_FIXES = 4

/**
 * Images par seconde. [fixe] : « Supprimer les animations » ou économie d'énergie.
 * [enCours] : une icône, une réaction, un texte ou un changement sont en cours.
 */
fun cadence(fixe: Boolean, humeur: Humeur?, enCours: Boolean, depuisGeste: Long): Int = when {
    fixe -> IMAGES_FIXES
    enCours || depuisGeste < ELAN_APRES_GESTE -> IMAGES_ACTIF
    humeur == Humeur.DORT -> IMAGES_SOMMEIL
    humeur == Humeur.REPOS -> IMAGES_REPOS
    else -> IMAGES_ACTIF
}
