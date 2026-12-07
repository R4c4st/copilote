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
**Mais** Android refuse aussi le http « en clair » tant que l'appli ne l'autorise pas. L'appli 46 (0.9.24) l'autorise **vers 192.168.1.50 seulement** (n'importe quel port), et nulle part ailleurs : voir `LISEZMOI-apk.md` pour l'installer. Tant qu'elle n'est pas installée, Réglages › Connexions › Maison dit « mettez l'appli à jour » et rien n'est envoyé. Si Home Assistant change d'adresse, il faut une nouvelle version de l'appli (ou une adresse https) : Nestor le dit.
Dans un navigateur seul (sans l'appli), Nestor l'explique aussi et n'envoie rien (sauf si Home Assistant a une adresse https).

### Le contrôle « c'est bien ta maison » (v142)
Avant d'envoyer le jeton, Nestor interroge Home Assistant **sans jeton** (`/manifest.json` et `/auth/providers`, que HA sert à tout le monde) et vérifie que c'est bien un Home Assistant. Au premier « tester » réussi, il retient une empreinte (adresse + ces réponses, hachées, gardées chiffrées avec la connexion). Si ça ne correspond plus : « Ce n'est pas votre maison », et le jeton ne part pas.
Limite honnête : Home Assistant ne donne aucun identifiant propre à l'instance sans authentification. Ce contrôle écarte un autre appareil qui aurait pris l'adresse (box, imprimante…) ou un HA reconfiguré ; il n'arrête **pas** un appareil malveillant qui imiterait Home Assistant sur ton réseau. La vraie parade, c'est https avec un certificat épinglé (à voir à l'audit).
Si tu changes de Home Assistant volontairement : réenregistre la connexion (adresse + jeton recollé) puis « tester ».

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

## Voie B · Apple TV (la LG devient le plan B)

Idée : ne plus compter sur le vieux navigateur de la LG. Le brief du jour devient une **vidéo** (mp4 H.264, image fixe + voix), servie par Home Assistant et lue par l'**Apple TV**. L'Apple TV est aussi une voie honnête pour la voix : c'est son son qui sort par la TV, pas celui d'un HomePod.

### Test de 5 minutes (avant tout le reste)

1. Prendre n'importe quel mp4 **H.264** (une vidéo filmée au téléphone convient, ou `python3 brief-video.py --exemple --duree 30 --sortie essai.mp4` qui en fabrique un).
2. Home Assistant › **Médias** › « Mes médias » (dossier `/media` ; module complémentaire Samba ou File editor) › déposer `essai.mp4` dans un dossier `nestor`.
3. L'intégration **Apple TV** doit être installée (Paramètres › Appareils et services), appairée avec le code affiché sur la TV.
4. Mettre la LG en veille, l'Apple TV en veille aussi.
5. Outils de développement › **Actions** › mode YAML :
   ```yaml
   action: media_player.play_media
   target:
     entity_id: media_player.apple_tv_salon
   data:
     media_content_type: video
     media_content_id: "http://192.168.1.50:8123/media/local/nestor/essai.mp4"
   ```
   Adresse de Home Assistant **en IP**, jamais `homeassistant.local` (l'Apple TV ne la résout pas toujours).
   Si l'Apple TV refuse cette adresse (accès protégé), passer par le dossier `/config/www/nestor/` et l'adresse `http://192.168.1.50:8123/local/nestor/essai.mp4` (ce dossier est public sur le réseau local, comme dit plus haut).
6. À noter (oui / non) :
   - l'Apple TV se réveille et lit la vidéo en **plein écran** ;
   - le **son** sort par la TV ;
   - la **LG s'allume toute seule** et passe sur l'entrée de l'Apple TV (HDMI-CEC : sur la LG « SIMPLINK (HDMI-CEC) » activé ; sur l'Apple TV Réglages › Télécommandes et appareils › « Contrôler les téléviseurs et récepteurs » activé) ;
   - avec un fichier 4K (`--hauteur 2160`), la lecture tient.
   Si la LG ne s'allume pas par HDMI-CEC : l'automatisation peut l'allumer par Wake-on-LAN avant (automatisation a), puis passer sur la bonne entrée (`media_player.select_source`).

### Principe

1. Le matin, le téléphone pousse le brief dans `sensor.nestor_brief` (déjà fait par le lot F).
2. Quelque chose fabrique `brief.mp4` : image fixe (fond, heure du brief, météo, rendez-vous, trajet, texte) + piste audio = la voix du brief en mode « voix » ou « les deux », du silence en mode « texte ».
3. Home Assistant le lit sur l'Apple TV (`media_player.play_media`), puis éteint tout au bout de la durée choisie ou quand tu pars (mêmes automatisations, en remplaçant l'ouverture de page par la lecture du fichier).
Le brief est un instantané du jour : une vidéo non interactive suffit. Le ciel animé n'y est pas (image fixe) : c'est le prix de la simplicité.

### Où fabriquer la vidéo (comparaison honnête)

| Option | Pour | Limites |
|---|---|---|
| **Sur le téléphone** (la page de Nestor dessine sur un canvas, `MediaRecorder` enregistre) | rien à installer de plus, le vrai visuel de Nestor (ciel animé) possible | Chrome Android n'enregistre en général que du **WebM** (VP8/VP9) ; le **H.264** en mp4 dépend de la version et du téléphone ; l'enregistrement dure le temps réel de la vidéo, écran allumé et appli au premier plan ; puis il faut envoyer le fichier à Home Assistant (dossier média : demande un accès en écriture, donc un compte administrateur ou un partage Samba). Fragile au réveil. |
| **Petit service ffmpeg** (une VM ou un conteneur sur la Freebox Delta, ou un module complémentaire Home Assistant) | H.264 + AAC garanti, rapide (quelques secondes pour 1080p), ne dépend pas du téléphone, l'image est fixe donc le fichier est léger (moins de 1 Mo) | une machine de plus à entretenir ; la mise en page est simple (texte sur fond), pas la constellation animée. |
| **Navigateur sans écran + ffmpeg** (Chromium sans écran dans la même VM, qui ouvre `brief-tv.html` et filme la page) | le vrai visuel animé de la page TV, encodé en H.264 propre | lourd pour la Freebox (Chromium + encodage : plusieurs centaines de Mo de mémoire, une à deux minutes de calcul pour une minute de vidéo) ; plus de pièces qui peuvent casser. |
| **Voix** | la voix fabriquée par Home Assistant (`tts`, fichier mp3) ou la voix Mistral de Nestor, en fichier | dans tous les cas un fichier son à récupérer avant l'encodage ; à décider avec le choix ci-dessus. |

Recommandation : commencer par le **service ffmpeg avec image fixe** (le prototype ci-dessous), parce qu'il ne dépend ni du téléphone ni du vieux navigateur. Le visuel animé viendra plus tard si l'image fixe paraît trop pauvre.

### Prototype : `brief-video.py`

Python 3 (bibliothèque standard) et ffmpeg. Lit le brief (fichier JSON, ou `sensor.nestor_brief` en lecture seule avec le jeton dans la variable `HA_TOKEN`, jamais dans un fichier), et sort un mp4 H.264 High / AAC, 1080p (ou 4K avec `--hauteur 2160`), prêt pour l'Apple TV (`+faststart`).
```
python3 brief-video.py --exemple --sortie essai.mp4                       # données factices
HA_TOKEN=… python3 brief-video.py --ha http://192.168.1.50:8123 --fond nuit.jpg --voix voix.mp3 --sortie /media/nestor/brief.mp4
```
Le texte du brief est mis tel quel sur l'image (aucune interprétation). Ce prototype n'est branché à rien : ni dans Nestor, ni dans Home Assistant. Le brancher (quelle machine, quand le lancer, d'où vient la voix) est un choix à faire après le test de 5 minutes.
