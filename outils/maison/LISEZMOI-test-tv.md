# Test de la TV en 10 minutes (à faire AVANT le reste)

But : savoir ce que la LG 70UK6950PLA (webOS 4.4, 2018) sait vraiment faire, avant de compter dessus pour le brief.
La page `test-tv.html` affiche un **récapitulatif** en bas : « marche : … · ne marche pas : … ». Prends-le en photo avec le téléphone et renvoie-le : c'est ce qui décide de la suite.

Ce téléviseur est d'entrée de gamme et a huit ans de logiciel : son navigateur est un Chromium très ancien (vers la version 53) et son processeur est modeste. Le rendu sera soigné mais sobre ; s'il saccade, on baisse encore.

## Étape 0 · copier les fichiers dans Home Assistant (3 min)

1. Home Assistant › Paramètres › Modules complémentaires › Boutique › installer **File editor** (ou **Studio Code Server**), puis l'ouvrir.
2. Dans le dossier `/config`, créer le dossier `www` s'il n'existe pas, puis dedans le dossier `nestor`.
3. Y déposer `test-tv.html`, `brief-tv.html` et `nestor-tv-config.js` (bouton « téléverser » de l'éditeur).
4. **Redémarrer Home Assistant** une fois si le dossier `www` vient d'être créé (sinon `/local/` ne répond pas).
5. Vérifier depuis le téléphone (sur le Wi-Fi de la maison) : `http://IP-DE-HA:8123/local/nestor/test-tv.html` doit s'afficher.

## Étape 1 · allumage par Home Assistant et ouverture automatique de la page

1. Paramètres › Appareils et services : l'intégration **LG webOS TV** doit être là (sinon « Ajouter une intégration » › LG webOS TV, accepter sur la TV).
2. Dans `configuration.yaml`, ajouter la ligne `wake_on_lan:` (voir `automatisations-brief-tv.yaml`), redémarrer.
3. Créer les automatisations **a)** (allumage Wake-on-LAN) et **e)** (test TV) de `automatisations-brief-tv.yaml`, avec la bonne adresse MAC Ethernet de la TV et la bonne IP de Home Assistant.
4. Éteindre la TV avec la télécommande. Attendre 1 minute.
5. Home Assistant › Automatisations › « Nestor : test TV » › ⋮ › **Exécuter**.
6. Attendu : la TV s'allume seule (Wake-on-LAN déjà activé chez toi), puis le navigateur s'ouvre seul sur la page de test, et la première ligne dit « oui, ouverte toute seule ».
   - TV qui ne s'allume pas : réglage TV › Général › « Allumer la TV via le réseau » / « Mobile TV On » à vérifier, câble Ethernet branché, TV en veille et pas débranchée.
   - TV allumée mais page pas ouverte : noter le message dans Paramètres › Système › Journaux (chercher « webostv »).

## Étape 2 · le vrai plein écran

La ligne « 2. plein écran » dit si la page occupe tout l'écran. Appuyer sur le bouton **1 · plein écran** (flèches + OK) et relire la ligne.
Le navigateur de webOS 4 garde souvent une barre en haut : si c'est le cas, c'est noté « ne marche pas » et on passera au plan B (petite appli webOS, voir LISEZMOI principal).

## Étape 3 · le son

- Au chargement, la page joue un bip toute seule (« 3. son sans appui »). L'as-tu **entendu** ? (la ligne dit seulement si le navigateur a accepté de le jouer).
- Bouton **2 · jouer un son** : le même bip après un appui.
- Bouton **3 · voix du navigateur** : la voix intégrée, si elle existe (souvent absente sur webOS 4).
- Bouton **4 · voix de Home Assistant** : il faut d'abord (a) une intégration de synthèse vocale dans Home Assistant (par ex. « Google Translate text-to-speech », langue fr), (b) son nom (ex. `tts.google_translate_fr_fr`) dans `nestor-tv-config.js` → `tts_moteur`, et (c) être connecté à Home Assistant dans le navigateur de la TV (étape 5 du LISEZMOI principal) ou un jeton dans le fichier.
- Les HomePod ne sont pas utilisés : leur voix n'est pas fiable.
- L'Apple TV peut jouer un son envoyé par Home Assistant, mais on ne l'entend que si la TV affiche l'entrée HDMI de l'Apple TV : incompatible avec la page du brief à l'écran. À garder seulement pour la voix seule.

## Étape 4 · la fluidité

Bouton **5 · fluidité** : 12 secondes de ciel animé, mesuré en 1080p puis à la taille de l'écran. Fluide si ≥ 20 images/s. En dessous, baisser `points` (30) et `images_par_seconde` (15) dans `nestor-tv-config.js`, ou couper l'animation (`animation: false`).

## Ce qu'il faut renvoyer

La photo du récapitulatif, plus trois réponses : bip entendu sans appui (oui/non), voix entendue (navigateur / Home Assistant / aucune), barre d'adresse visible (oui/non).
