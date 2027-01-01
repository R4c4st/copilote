# voix-locale

La voix d'Alma calculée sur le téléphone : Pocket TTS de Kyutai, français, voix « estelle ».
Bibliothèque Android autonome, pas encore branchée sur l'application.

**Attribution à afficher** (`Modele.ATTRIBUTION`) : Pocket TTS et voix « estelle » de Kyutai, CC BY 4.0.

```kotlin
Modele.telecharger(dossier, avancement, annule)        // 227 Mo, une fois ; reprend où il s'est arrêté
val moteur = MoteurVoix.charger(dossier)               // hors du fil principal
val lecteur = LecteurFlux(suivi)                       // début, niveau 0 à 1, fin, échec
moteur.dire(texte, lecteur::ajouter, annulation)
lecteur.terminer()
annulation.annuler(); lecteur.arreter()                // pour couper
moteur.fermer()                                        // rend la mémoire
```

- Le calcul du modèle est le port Rust publié par Kyutai (`rust/` de `pocket-tts`, MIT), pris à un commit fixe par
  `natif/amont.sh` ; `natif/src/lib.rs` n'ajoute que le pont JNI.
- Avant de construire l'application : `natif/construire.sh` (cargo, cargo-ndk, NDK). Les `.so` ne sont pas versionnés.
- Les poids sont les fichiers officiels de Hugging Face, à révision fixe, vérifiés par SHA-256. Aucun n'est dans le dépôt.
- `Mots.kt` met en mots heures, dates, nombres, unités, abréviations et sigles avant la préparation de la référence.
- Essais : `.github/workflows/estelle.yml` (branche `neuf-estelle`), comptes rendus sur `neuf-estelle-journal`.
