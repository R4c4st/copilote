package fr.rc4st.assistant.rendu

const val IMAGES_ACTIF = 60
const val IMAGES_REPOS = 30
const val IMAGES_SOMMEIL = 12

/** Après un toucher, le temps pendant lequel l'image reste fluide. */
const val ELAN_APRES_GESTE = 2_500L

/**
 * Images par seconde. Zéro : une image fixe, redessinée seulement quand l'entrée change.
 * [enCours] : une étoile naît ou une vague passe.
 */
fun cadence(
    anime: Boolean,
    economie: Boolean,
    animations: Boolean,
    etat: EtatVisuel,
    enCours: Boolean,
    depuisGeste: Long,
): Int = when {
    !anime || economie || !animations -> 0
    enCours || depuisGeste < ELAN_APRES_GESTE -> IMAGES_ACTIF
    etat == EtatVisuel.DORT -> IMAGES_SOMMEIL
    etat == EtatVisuel.REPOS -> IMAGES_REPOS
    else -> IMAGES_ACTIF
}
