# Nestor et la maison (Home Assistant) · lot F

Nestor pilote **uniquement** les appareils que tu autorises, et seulement maintenant (jamais de programmation). Ce qui vient de Home Assistant (noms, états) est traité comme une information, jamais comme un ordre.

Fichiers de ce dossier :

| Fichier | Rôle |
|---|---|
| `LISEZMOI-test-tv.md` + `test-tv.html` | **À faire en premier** : 10 minutes pour vérifier ce que la TV sait faire. |
| `brief-tv.html` + `nestor-tv-config.js` | La page plein écran du brief, servie par Home Assistant (`/local/nestor/`). |
| `automatisations-brief-tv.yaml` | Allumage Wake-on-LAN, ouverture de la page, extinction au bout de N minutes ou quand tu pars. |
| `tableau-brief.yaml` | Un tableau de bord « Brief » classique (secours, avec le bandeau de Home Assistant). |

## 1. Le jeton pour Nestor (téléphone)

1. Home Assistant › clic sur ton profil (en bas à gauche) › onglet **Sécurité** › « Jetons d'accès longue durée » › **Créer un jeton** › nom « Nestor téléphone ».
2. Copier le jeton (il ne sera plus jamais affiché).
3. Nestor › Réglages › Connexions › **Maison (Home Assistant)** :
   - adresse : `http://IP-DE-HA:8123` (l'IP fixe de la VM, le port 80 si tu l'as changé), sans rien après ;
   - coller le jeton › **enregistrer**. Nestor le chiffre et le garde sur ce téléphone seulement ; il n'est plus jamais affiché, ni dans le journal, ni dans le rapport.
   - **tester** : « Relié » si Home Assistant répond.
4. Effacer le jeton du presse-papier (copier un autre texte).

Compte administrateur ou pas ? Écrire l'entité du brief (`sensor.nestor_brief`) demande normalement un compte **administrateur**. Deux choix :
- simple : le jeton de ton compte (administrateur) ;
- plus prudent : un utilisateur « nestor » **non administrateur** (Paramètres › Personnes › Utilisateurs › Ajouter, « administrateur » décoché), son jeton dans Nestor, et le script + le capteur de la partie 1 de `automatisations-brief-tv.yaml` : Nestor passe alors par le script tout seul.
Honnêtement : dans Home Assistant, un compte non administrateur peut quand même lire tous les états et commander tous les appareils par l'API. Il ne protège que les réglages. La vraie protection de Nestor, c'est sa liste blanche.

### L'appli Android et le http local (point bloquant à connaître)
Nestor est une page https ; Home Assistant est en http sur le réseau local. Le navigateur bloque l'appel (contenu mixte). L'appli Android fait donc la requête elle-même (requête native).
**Mais** Android refuse aussi le http « en clair » tant que l'appli ne l'autorise pas : il faut une nouvelle version de l'appli (APK) avec cette autorisation. Tant qu'elle n'est pas installée, le bouton « tester » dit « il faut la prochaine version de l'appli » et rien n'est envoyé.
Dans un navigateur seul (sans l'appli), Nestor l'explique aussi et n'envoie rien (sauf si Home Assistant a une adresse https).

## 2. Choisir les appareils

Réglages › Connexions › Maison › **choisir dans Home Assistant** : Nestor lit la liste des appareils (lampes/prises, TV, Apple TV, thermostat, capteurs de température).
Pour chacun : cocher, lui donner **ton** nom (« lampe salon »), une pièce (« salon ») et ce que Nestor a le droit de faire :
- prises Meross (lampes) : allumer / éteindre ;
- TV LG : allumer / éteindre, volume, source, ouvrir une page (pour le brief) ;
- Apple TV : lecture / pause, volume (et allumer / éteindre si tu veux) ;
- thermostat Netatmo : lire (la température chez toi).
« toujours confirmer » : Nestor demandera « Je confirme ? » même pour cet appareil seul.

Phrases comprises (dictée, conversation, ou « Nestor, … ») : « allume la lampe du salon », « éteins tout le salon », « allume la télé », « mets Apple TV en pause », « monte le son de la télé », « mets le volume de la télé à 20 », « mets la télé sur HDMI 1 », « quelle température chez moi ». Plusieurs appareils d'un coup (« éteins tout… ») : il demande confirmation (bouton ou « oui » dans les 2 minutes). Il répond avec l'état **relu** dans Home Assistant. Si Home Assistant ne répond pas, rien n'est fait et rien n'est gardé pour plus tard.

## 3. La page TV du brief

1. Faire d'abord le **test de la TV** (`LISEZMOI-test-tv.md`). Ses résultats disent ce qu'on peut promettre.
2. Copier `brief-tv.html` et `nestor-tv-config.js` dans `/config/www/nestor/` (déjà fait si le test est fait).
3. Fond (facultatif) : copier un fond de Nestor (dans le dépôt : `fonds/v2/nuit.jpg`, `voie-lactee.jpg`…) en `/config/www/nestor/fond.jpg` et mettre `fond: "fond.jpg"` dans le fichier de réglages. Ces fonds sont en portrait (téléphone) : la TV n'en montre que la bande du milieu, assombrie. Par-dessus, le ciel animé de Nestor (constellation allégée : 60 points, 24 images/s, dessiné en 1080p au plus et agrandi).
4. **Utilisateur dédié pour la TV** : Paramètres › Personnes › Utilisateurs › Ajouter « tv », **non administrateur**, « peut se connecter uniquement depuis le réseau local » coché.
5. Sur la TV, ouvrir le navigateur web › `http://IP-DE-HA:8123` › se connecter **une fois** avec « tv » (cocher « rester connecté »). La page du brief réutilise cette session : aucun jeton n'est écrit dans un fichier.
   - Si la session ne tient pas (le test dit « session Home Assistant dans ce navigateur : non » après redémarrage de la TV), mettre un jeton de l'utilisateur « tv » dans `nestor-tv-config.js` → `jeton`. **Attention, honnêtement** : tout ce qui est dans `/config/www` est servi **sans mot de passe** à n'importe quel appareil du réseau local (et d'internet si Home Assistant y est exposé). Quelqu'un sur ton Wi-Fi qui connaît l'adresse peut lire ce jeton, et avec lui lire et commander la maison. À éviter si Home Assistant est accessible de l'extérieur.
6. Ce que la page montre : l'heure, la météo (icône simple animée), le brief en texte, les rendez-vous du jour, le temps de trajet vers le premier rendez-vous. Le trajet vient de l'estimation de Nestor (lieux habituels, **sans trafic**) ; s'il n'y en a pas : « temps de trajet non disponible ».
7. Texte, voix ou les deux : réglage dans Nestor (Réglages › Connexions › Maison › Brief sur la télé). La voix : soit Home Assistant fabrique le son (`tts_moteur` dans le fichier de réglages) et la page le joue, soit la voix du navigateur si elle existe. **Selon le test du son** : si le navigateur bloque le son sans appui, la voix ne partira pas toute seule.

## 4. Allumer, ouvrir, éteindre tout seul

1. `configuration.yaml` : `wake_on_lan:` et l'aide `input_boolean.nestor_tv_brief` (partie 1 de `automatisations-brief-tv.yaml`), redémarrer.
2. Créer les automatisations a) à d).
3. Dans Nestor : cocher « envoyer le brief du matin à Home Assistant » et « demander à Home Assistant d'allumer la télé », choisir la durée (5 à 60 min, 20 par défaut).
4. Déroulé : le brief du matin part du téléphone → Home Assistant allume la TV (Wake-on-LAN), attend qu'elle soit prête, ouvre la page, puis l'éteint après la durée. Si tu pars de la maison avant, elle s'éteint aussi. Si tu éteins ou changes de source entre-temps, plus rien ne l'éteint (ce n'est plus « la TV du brief »).
5. « Quand je pars » demande que Home Assistant sache où est le téléphone : l'appli **Home Assistant** (Companion) sur le téléphone, ou l'intégration **Freebox** (présence du téléphone sur le Wi-Fi, avec quelques minutes de retard). À choisir.

Scène « bonjour » (dans Nestor, désactivée par défaut) : allume la TV, ouvre la page du brief, allume les lampes choisies. Seulement à la main : bouton « lancer » ou « Nestor, scène bonjour ».

## 5. Ce qui reste incertain sur cette TV (à vérifier avec le test)

- **Plein écran** : le navigateur de webOS 4 peut garder une barre en haut ; l'API plein écran peut être absente.
- **Son sans appui** : le vieux Chromium l'autorise en général, mais LG a pu le brider ; à entendre, pas à supposer.
- **Voix** : voix du navigateur probablement absente ; la voix de Home Assistant dépend du son sans appui.
- **Ouverture automatique** : `system.launcher/open` ouvre le navigateur sur l'adresse ; il peut afficher un onglet en plus, ou un message au premier lancement.
- **Session Home Assistant** gardée par le navigateur après extinction : pas garanti.
- **Nom de la source** du navigateur (automatisation d) : à relever dans Home Assistant quand la page est ouverte (Outils de développement › États › `media_player.lg_webos_tv` › `source`).
- **Fluidité** : 70 pouces 4K mais processeur d'entrée de gamme ; la page dessine en 1080p au plus, l'agrandissement est fait par la TV.
- **Stockage** : 0,24 Go libres ; la page ne stocke rien (sauf la session Home Assistant du navigateur).

## Plan B · une petite appli webOS (si le navigateur ne fait pas l'affaire)

Sans root ni modification de la TV : le **mode développeur officiel** de LG.
1. Créer un compte développeur gratuit sur webostv.developer.lge.com.
2. Sur la TV : LG Content Store › installer **Developer Mode** › se connecter › « Dev Mode Status » sur ON, « Key Server » sur ON (la TV redémarre).
3. Sur un ordinateur : installer le **webOS TV CLI** (`ares-cli`), puis `ares-setup-device` (IP de la TV, passphrase affichée dans l'appli Developer Mode).
4. Une appli « hébergée » minuscule (quelques ko) : `appinfo.json` (type `web`, plein écran) + un `index.html` qui ouvre `http://IP-DE-HA:8123/local/nestor/brief-tv.html`. `ares-package` puis `ares-install`.
5. Elle se lance en vrai plein écran, et Home Assistant peut l'ouvrir par son identifiant (`webostv.command` › `system.launcher/launch` avec `id`).
Limite honnête : la session du mode développeur expire au bout de 50 heures si on ne la prolonge pas (bouton dans l'appli Developer Mode) ; à l'expiration, les applis de développement sont retirées. Ne pas rooter ni flasher la TV.
