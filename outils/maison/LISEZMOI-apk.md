# L'appli Android 46 (0.9.24) : Home Assistant en http local

Pourquoi une nouvelle appli : Android refuse le http « en clair ». L'appli 46 l'autorise **uniquement vers 192.168.1.50**
(fichier `app/android/app/src/main/res/xml/network_security_config.xml`, déclaré dans le manifeste). Partout ailleurs, https reste obligatoire, comme avant.
Le reste de Nestor (l'écran, v142) se met à jour tout seul, même avec l'ancienne appli : seule la partie maison attend l'appli 46.

## Comment l'APK est fabriqué (GitHub Actions, `.github/workflows/android.yml`)

- **Déclencheur** : un `push` sur **main** qui touche `app/**` ou le workflow lui-même, ou le bouton « Run workflow » (onglet Actions › « Appli Android »). Un push sur la branche `lot-f-maison` ne fabrique **rien**.
- **Fabrication** : Ubuntu, Java 21, Node 22 → `npm ci` dans `app/` → copie de `index.html`, `bulle.html`, `messages.html`, `manifest.json` et des icônes dans `app/www` → `npx cap sync android` → `./gradlew assembleRelease`.
- **Signature** : la clé de l'appli est dans le dépôt **chiffrée** (`app/copilote-release.jks.enc`) ; GitHub la déchiffre avec le secret `COPILOTE_KEY`. Toujours la même clé : la nouvelle version s'installe par-dessus l'ancienne, sans perdre les données. Sans le secret : compilation de contrôle (debug), rien n'est publié.
- **Distribution** : `copilote.apk` est déposé (remplacé) dans la release GitHub `app` : https://github.com/R4c4st/copilote/releases/download/app/copilote.apk
- **Journal** : la branche `build-log` reçoit `status.txt`, `build-tail.txt` et `errors.txt` à chaque fabrication (réussie ou non).
- **Prévenir le téléphone** : `version.json` dit `"apk": 46`. Quand l'appli installée est plus ancienne, Nestor affiche « nouvelle version de l'appli › installer » (une fois par jour, ou tout de suite avec Réglages › Appli › **mettre à jour**).

## Ce que Raphaël fait, dans l'ordre (après son accord pour fusionner)

1. Fusionner la branche `lot-f-maison` dans `main` et pousser (voir les commandes à la fin).
2. Sur GitHub, onglet **Actions** › « Appli Android » : attendre la coche verte (10 à 15 min environ).
   Si c'est rouge : ouvrir la branche `build-log`, fichier `errors.txt`, et me le copier.
3. Sur le téléphone, **en Wi-Fi** : ouvrir Nestor › Réglages › Appli › **mettre à jour**, puis « installer »
   (ou ouvrir directement le lien de l'APK ci-dessus dans Chrome).
4. Android demande d'autoriser l'installation depuis Chrome (une seule fois) : autoriser, puis **Installer** (« Mettre à jour »).
   Ne jamais désinstaller l'ancienne avant : on perdrait les données locales (connexion Home Assistant, réglages).
5. Rouvrir Nestor. Réglages › Appli doit afficher « Appli 0.9.24 ». Réglages › Connexions › Maison ne doit plus dire « mettez l'appli à jour ».
6. Réglages › Connexions › Maison › **tester** : « Home Assistant répond ✓ » puis la ligne d'état dit « maison reconnue ».

## Si quelque chose coince

- « Mettez l'appli à jour » reste affiché : l'ancienne appli est toujours là (étape 3 pas faite, ou APK pas encore publié : revoir l'étape 2).
- « L'appli n'autorise le http en clair que vers 192.168.1.50 » : l'adresse saisie n'est pas 192.168.1.50. Corriger l'adresse, ou (si Home Assistant a vraiment changé d'IP) il faut une nouvelle appli avec la nouvelle adresse. Conseil : réserver l'IP 192.168.1.50 à Home Assistant dans la box (bail DHCP fixe).
- « Ce n'est pas votre maison » : l'appareil à cette adresse ne répond plus comme le Home Assistant reconnu. Si c'est voulu (nouvelle installation de HA) : réenregistrer adresse + jeton, puis « tester ».
- « Home Assistant injoignable » : le téléphone n'est pas sur le Wi-Fi de la maison.

## Commandes de publication (à lancer seulement après accord)

```
cd copilote
git checkout main && git pull
git merge --no-ff lot-f-maison
git push origin main        # déclenche la fabrication de l'APK (app/** a changé) et met l'écran v142 en ligne
```
Pour relancer la fabrication seule : `gh workflow run android.yml --ref main` (ou le bouton « Run workflow »).
