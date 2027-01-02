# Alma

Assistant personnel Android, en français : noter, être rappelé, voir trois flux et demander « Pourquoi ? ».
Il écrit dans l'agenda du téléphone, montre les rendez-vous, demande réveils et minuteurs à l'Horloge,
commande la maison (Home Assistant), et peut lire messages et SMS pour montrer les colis à retirer et les messages
sans réponse. Avec une clé saisie dans les réglages, une IA comprend les phrases ; sans clé, des règles sur le
téléphone. Le réseau ne va qu'à la maison, à cette IA, aux connecteurs et, si on la demande, une fois chercher la voix d'Estelle sur
Hugging Face (un téléchargement, aucun texte envoyé) ; rien des messages n'y passe.

## L'accueil

La phrase du moment, le visage, et deux mots : « écrire » et « ma journée ». Toucher le visage, c'est parler ; le
retoucher, c'est fini. Rien ne s'écrit pendant l'écoute. « Ma journée » montre tout ; glisser une ligne à droite la
marque faite, à gauche la reporte à demain (choses datées seulement, pour pouvoir annuler). Réglages et Maison
s'ouvrent de là. Sous la phrase, une alerte n'apparaît que s'il y a un souci (notifications, sauvegarde, source muette).

### Le visage

Des points de lumière sur une grille de 39 colonnes : le visage, une icône 1,8 seconde quand une chose est notée,
changée ou rappelée (jamais pour un message reçu), et les mots quand le son est coupé. Blanc, gris, ambre pour les
icônes et le mot en cours, sur noir. Humeurs : repos, écoute, réfléchit, parle, c'est noté (un sourire et un
hochement), contente, curieuse, surprise (trois choses ou plus d'une phrase), complice (« merci »), désolée, dort
(2 minutes sans geste, 20 secondes entre 23 h et 6 h 30). `rendu/Visage.kt`, `Scene.kt`, `Grille.kt` et `Icones.kt`
sont le calcul seul (testable sans Android), `rendu/Visuel.kt` le dessin, sur un `Canvas`. 60 images par seconde en
activité, 30 au repos, 12 en sommeil, boucle arrêtée hors premier plan ; en économie d'énergie ou animations coupées,
le visage change de position sans bouger.

### Les icônes

`assets/icones.bin` : 2 242 icônes dans l'application, hors ligne (tout Lucide, sept Phosphor, un golf dessiné), dont
183 avec des mots français (`outils/icones/films.json`). Choix : les mots français du titre ; sinon le champ `icone`
que l'IA joint à la réponse qu'elle fait déjà (un à trois mots anglais, rien de plus n'est envoyé), retenu pour la
fois suivante sous une empreinte du titre ; sinon pas d'icône, un sourire. Licences affichées dans Réglages › Voix.
Pour refaire le fichier : `python3 -I outils/icones/convertir.py chemin/vers/node_modules` (lucide-static,
@phosphor-icons/core, sharp n'est pas requis).

### La voix

Son actif : Alma parle et rien de ce qu'elle dit ne s'écrit. Son coupé (vibreur, silencieux, volume des médias à zéro,
Réglages › Voix › « Alma parle » décoché, ou pas de voix française sur le téléphone) : ses mots s'affichent un à un.
Avec un lecteur d'écran, le texte est affiché et elle ne parle pas.

**Estelle** (`voix-locale`, Pocket TTS de Kyutai, CC BY 4.0) se télécharge depuis Réglages › Voix : 227 Mo, une fois, depuis
`huggingface.co` (et son CDN), en Wi-Fi par défaut ; aucun texte n'est envoyé. Elle devient alors la voix choisie, calculée
sur le téléphone. La voix du téléphone prend le relais si les poids manquent, si le chargement a échoué ou n'est pas fini,
si la mémoire manque, ou après un premier son trop long. Elle se charge à l'ouverture et au début de l'écoute, et rend sa
mémoire après deux minutes hors de l'écran ou quand Android la réclame. Sans Estelle, seules les voix installées sur le
téléphone servent.
Elle parle après une chose dite au micro, pour une question ou une réponse à une demande dite au micro, et quand une
chose arrive à l'heure alors que l'accueil est ouvert. Le contenu d'un message reçu n'est jamais lu.

L'écoute (`appli/.../ecoute/`) n'ouvre le micro qu'après un toucher, le ferme dès que l'écran se cache, et s'arrête
dès que la réponse est prête et qu'aucun mot n'arrive plus depuis 1,2 seconde. Sans reconnaissance sur l'appareil, le service vocal du téléphone est utilisé (dit dans
Réglages › Voix).

`appli/emulateur.sh` lance la version de mise au point (données inventées) sur un émulateur et en tire des captures.

## Une seule entrée dans l'agenda

Un événement qu'Alma n'a pas créé (reçu par mail, ajouté à la main), à moins de 20 minutes et partageant un mot qui
compte avec une chose, la représente : rien n'est ajouté. S'il arrive après, l'entrée d'Alma est retirée à la
synchronisation suivante, sauf si elle a été retouchée. L'événement reçu n'est jamais modifié ni effacé. Un titre
« Départ … » garde sa propre entrée, de 15 minutes. Limites : un titre reçu sans aucun mot commun n'est pas reconnu, et
sans agenda où écrire (« Nulle part ») la chose et le rendez-vous sont montrés tous les deux.

## Comprendre

Réglages › « Cerveau » : la clé (écran protégé des captures, chiffrée par le Keystore, jamais sauvegardée ni affichée
en entier), « Essayer », « Retirer », la dépense du mois (plafond de 10 $, bloquant), le temps médian et le plus long
des 20 dernières demandes, et « Ce qui part » (le dernier envoi, en clair).

- **Tout de suite, sans IA** : réveil, minuteur, ordre sûr pour la maison, et « 14 h » en réponse à « À quelle heure ? ».
- **Sinon** : `claude-haiku-5-5`, puis `claude-sonnet-5-6` seulement s'il dit douter. 6 s en tout, puis les règles du
  téléphone, sans perdre la phrase. Pendant l'écoute, après 900 ms de silence, la demande part déjà (deux fois au
  plus) ; rien n'est exécuté avant la fin.
- Le modèle propose des actes (`noter`, `rendez_vous`, `rappel`, `modifier`, `fait`, `reporter`, `oublier`,
  `minuteur`, `reveil`, `maison`, `demander`, `repondre`) ; `Actes.kt` les vérifie, `Executeur.kt` les fait par les
  chemins de toujours et compose la confirmation à partir de ce qui a été écrit. « Oublier » demande un oui. Un ordre
  pour la maison est une phrase, relue par la grammaire locale.
- **Ce qui part** : la phrase, la date et l'heure, les choses ouvertes (30 au plus, titres masqués), les rendez-vous
  des 7 jours, les échanges des 10 dernières minutes. Jamais les messages, colis, choses notées depuis un message,
  la maison. Une seule porte : `ConnecteurIntelligence.preparer`.

La consigne : `modeles/src/main/resources/consigne.txt`. Les phrases d'essai et les actes attendus, pour évaluer un
modèle à part : `modeles/src/test/resources/phrases-essai.json`.

### Ajouter un autre fournisseur

Le reste de l'application ne connaît que `Intelligence` (`modeles/.../Intelligence.kt`). Tout ce qui est propre à
Claude est dans `modeles/.../claude/FournisseurClaude.kt`. Pour un autre :

1. Un fichier à côté, qui implémente `Fournisseur` (`demander`, `essayer`, `prechauffer`) : il traduit une `Demande`
   (consigne, échanges, texte, schéma JSON) et ses erreurs en `ErreurFournisseur`.
2. Dans ce fichier : la forme de sa clé, ses modèles (ids `rapide` et `profond`), ses tarifs et son plafond
   (`Configuration`).
3. Dans `ConnecteurIntelligence.kt` et les écrans `ui/Cerveau.kt`, `ui/Autres.kt` : remplacer les imports de
   `claude` par les siens.
4. L'ajouter à `ContratTest.kt` (le même contrat que le faux et que Claude) et son hôte à la liste permise
   (`CasMaison.kt`, `neuf.yml`).

## Modules

| Module | Rôle |
| --- | --- |
| `cerveau` | Le moteur, Kotlin pur. Seule source de vérité. Ses vérifications : `gradle :cerveau:verifier` |
| `prise` | L'interface `Cerveau`, ses types, et la lecture des phrases françaises |
| `observation` | Colis, messages, personnes, masquage, Kotlin pur. Ses vérifications : `gradle :observation:verifier` |
| `executeurs` | Ce qui agit (agenda, horloge, maison) et le client réseau de la maison, Kotlin pur. Ses vérifications : `gradle :executeurs:verifier` |
| `modeles` | L'intelligence : routeur, budget, actes, consigne, client de Claude, Kotlin pur. `gradle :modeles:test :modeles:verifier` |
| `connecteurs` | Ce qu'Alma peut consulter : fiches JSON, lecture d'une adresse, mémoire de Nestor en lecture, Kotlin pur. `gradle :connecteurs:test` |
| `appli` | Les branchements : écrans, rappels, agenda, horloge, maison, clé, verrou |

## Où se branche le cerveau

`appli/src/main/kotlin/fr/rc4st/assistant/branchement/` : `Branchement.kt` ouvre `CerveauReel`,
l'adaptateur entre la prise et le moteur. Un seul exemplaire par processus.

## Agenda

Débranché par défaut (Réglages › « Mon agenda »), par CalendarProvider : c'est le téléphone qui synchronise.

- « Nulle part, montrer seulement » : les rendez-vous sont lus, rien n'est écrit. Les entrées déjà créées restent telles quelles.

- Chaque chose datée ouverte a une entrée de 30 minutes, sans rappel ; elle suit la date, et part quand la chose est faite, abandonnée ou oubliée.
- On ne touche qu'à ses propres entrées (marque `CUSTOM_APP_PACKAGE` et `CUSTOM_APP_URI`, plus un registre local : identifiants, heures, empreinte du titre). Dans le doute, rien n'est créé.
- Entrée déplacée ou supprimée à la main : une question, jamais d'écrasement ni de recréation.
- Les rendez-vous des agendas choisis sont lus à la volée et ne vont pas dans le journal.
- Passe après chaque changement, quand l'agenda bouge écran visible, et une fois par jour. Après une restauration, l'agenda est débranché.

## Messages et colis

Réglages › « Messages et colis ». Trois sources, coupées par défaut : les notifications des seules applis cochées,
les SMS (reçus et envoyés, à partir de l'activation), les contacts (facultatif, pour les noms).

- Tout est recalculé depuis le journal : rien n'est perdu au redémarrage.
- Un texte reçu est une donnée : il ne crée ni chose, ni règle, ni action. « Noter » préremplit une saisie qui se note
  telle quelle, sans commander réveil ni maison.
- Texte gardé pour les seules personnes cochées ; des autres, le nom une fois. Extraits de 280 caractères au plus ;
  codes à usage unique, mots de passe, IBAN, cartes et liens masqués avant écriture.
- Texte effacé du journal après 7 jours (14 ou 30 au choix) ; qui et quand gardés 90 jours ; colis retirés 30 jours.
  « Oublier cette personne », « Tout oublier des messages ».
- Colis : reconnus sur le téléphone, un seul même si plusieurs messages en parlent ; rappel la veille de la date
  limite à 10 h. Un lien suspect n'est jamais un colis.
- Aucune notification pour un message. La sauvegarde contient ce qui est gardé, chiffré.

Installée hors Play Store, l'application peut se voir refuser ces accès (« paramètre restreint ») :
Infos de l'appli › menu ⋮ › Autoriser les paramètres restreints.

## Connecteurs et carnet

Alma est le cerveau : aucun service n'est codé en dur. Un connecteur est une fiche JSON
(`appli/src/main/assets/connecteurs/`) : nom, description, paramètres contrôlés, façon de lire (adresse HTTPS d'un hôte
fixe, recherche sur internet dans un appel à part, ou widget d'une appli choisie par la personne), durée de garde et ce qui
part du téléphone. La météo (Open-Meteo, gratuit en usage non commercial) n'est qu'une fiche. Ce qu'un connecteur rapporte
est une donnée, jamais un ordre : après un texte libre, maison, oubli, changement et réveil demandent un oui.

Le carnet (Réglages › « Ce qu'Alma retient ») : des notes qu'elle écrit d'elle-même, dans le journal chiffré, envoyées à
Claude avec chaque demande (400 notes ou 40 000 caractères au plus). Il peut reprendre, une fois et en lecture seule,
la mémoire de l'ancien assistant (actions « etat », « ouvrir » et « liste » seulement) ; rien n'entre sans relecture.

## Maison

Réglages › « Maison » : l'adresse à la maison, celle du dehors (facultative) et un jeton d'accès longue durée.

- `ClientMaison.kt` est le seul code réseau vers la maison ; les autres sont `FournisseurClaude.kt` (l'IA),
  `WebHttps.kt` (les connecteurs) et `Modele.kt` (le téléchargement de la voix). Un test et la fabrication vérifient qu'il n'y en a pas d'autre. HTTPS seulement, certificats vérifiés
  par le système, aucune redirection suivie, réponses bornées. La maison doit donc avoir un certificat reconnu :
  un certificat auto-signé ou d'une autorité ajoutée à la main est refusé.
- L'adresse à la maison est essayée 1,5 s, puis celle du dehors. Une commande partie n'est jamais renvoyée : on relit l'état.
- Le jeton est chiffré par une clé Keystore à part ; il n'est ni journalisé ni sauvegardé. « Oublier cette maison » efface tout.
- Lumières, prises, scènes, thermostats : rien n'est permis tant que ce n'est pas coché. Serrures, alarmes, volets,
  scripts, automatisations, prises nommées porte, portail, garage… et scènes qui y touchent ne sont jamais proposés.
- Les phrases sont lues sur le téléphone (`PhraseMaison.kt`). Au doute : « Noter » ou « Faire ».
- « je pars » éteint les lumières permises allumées, et baisse le chauffage si l'option est cochée (absent, sinon 16 °C).
  « je rentre » remet le chauffage en automatique et n'allume rien. « éteins tout » ne touche pas aux prises.
- Chauffage : 7 à 24 °C. Une durée est confiée au thermostat Netatmo ; sinon une alarme de l'application remet
  le chauffage, si la consigne n'a pas changé entre-temps.

## Réveils et minuteurs

« Réveille-moi à 6h45 », « minuteur 1h30 » : la phrase entière doit être une demande, sinon c'est une chose à noter.
L'Horloge ne confirme rien et ne prend pas de date : un réveil de plus de 24 h devient un rappel la veille.

## Sauvegarde

`appli/src/main/kotlin/fr/rc4st/assistant/sauvegarde/`. Un fichier `assistant.sauvegarde`, choisi par le sélecteur
Android, écrit chaque jour par JobScheduler et à la demande. La phrase (12 caractères au moins, NFC) n'est jamais gardée.

| Champ | Octets |
| --- | --- |
| magie `ASSV`, version `1` | 4 + 1 |
| sel, itérations PBKDF2-HMAC-SHA256 (600 000) | 16 + 4 |
| iv, clé des données chiffrée en AES-256-GCM (les champs précédents en données liées) | 12 + 48 |
| date, longueur du journal | 8 + 4 |
| journal tel quel, déjà chiffré | n |
| HMAC-SHA256 de tout ce qui précède, sous-clé de la clé des données | 32 |

La restauration vérifie tout dans `preparation/`, puis remplace `cle.bin` et `journal` ensemble : le dossier devient
`restauration/`, le marqueur `pret` valide, et un remplacement coupé se termine (ou s'annule) avant toute lecture.
Des données illisibles remplacées sont gardées dans `abimes-N/`.

## Fabrication

Sur GitHub Actions (`.github/workflows/neuf.yml`). Résultat, erreurs et captures sur la branche `neuf-journal`.
La variante release est assemblée non signée. Aucun APK n'est publié.

Avant Gradle, `voix-locale/natif/construire.sh` fabrique la bibliothèque Rust de la voix (cargo et cargo-ndk) : arm64
dans la version livrée, x86_64 en plus pour les essais sur émulateur.

## Limites

- Connecteurs : la météo n'a pas été essayée contre le vrai service, ni la recherche avec une vraie clé, ni les widgets
  d'applications réelles. Un widget dont le contenu est dessiné en image ne montre aucun texte.
- Le tri des applis interdites (messages, banques, mots de passe…) se fait sur leur nom : il peut en manquer une.
- Le refus d'écrire au carnet un texte venu d'un connecteur repère cinq mots repris de suite, pas une reformulation.
- L'IA n'a été essayée qu'avec un faux transport : ni vraie clé, ni vraie réponse, ni vraie mesure de temps.
- Une clé rattachée à toute l'organisation demande un en-tête d'espace de travail que l'application n'envoie pas :
  créer la clé dans un espace de travail.
- Un rendez-vous sans heure est noté à 9 h en attendant la réponse : le rappel sonne à 9 h sans réponse.
- La marque « née d'un message » n'est pas dans la sauvegarde : après une restauration sur un autre téléphone, le
  titre d'une telle chose peut partir (sauf « Répondre à… »).
- L'écoute finit dès que la réponse est prête et que plus un mot n'arrive depuis 1,2 seconde (2,5 si la phrase est en suspens).

- La voix, le visage et le sommeil n'ont pas été essayés sur un vrai téléphone : ni la vitesse d'Estelle, ni sa
  mémoire, ni son téléchargement écran éteint.
- Messages et colis n'ont été essayés qu'avec de faux messages inventés : ni vrai téléphone, ni vraie appli de messagerie.
- Une réponse faite ailleurs (autre appareil, appli qui ne la montre pas dans sa notification) n'est pas vue.
- Sans les contacts, un même correspondant peut apparaître sous son numéro et sous son nom ; deux homonymes se confondent.
- Les SMS envoyés sont vus à la prochaine notification de l'appli de SMS, au prochain SMS ou à l'ouverture.
- Un contact inconnu de l'application qui parle d'un colis par messagerie peut être pris pour un colis.
- Android 15 masque certaines notifications sensibles. Les RCS ne sont vus que par leur notification.
- L'effacement d'un texte laisse une trace vide par message : le journal grossit avec l'usage.
- L'expiration se fait à la prochaine notification lue, au prochain SMS ou à l'ouverture (au plus une fois par heure).
- Un texte effacé peut rester dans la dernière sauvegarde jusqu'à la suivante, et dans la copie « d'avant » une restauration.
- Supprimer un message dans son appli ne le retire pas ici avant son expiration.

- La maison n'a été essayée qu'avec une fausse : ni vrai Home Assistant, ni vrai thermostat, ni vrai téléphone.
- Les pièces ne sont lues que si le jeton est celui d'un administrateur.
- Le retour après une durée demande un téléphone allumé qui joint la maison à l'heure dite ; sinon il est dit, pas rejoué.
  Il passe par une alarme : une maison très lente peut dépasser le temps qu'Android lui laisse.
- Les actions automatiques à une heure donnée n'existent pas : la phrase est notée comme chose à faire.
- Une nouvelle maison réutilisant les mêmes identifiants d'appareils garde les cases cochées : « Oublier » d'abord.
- Agenda et horloge n'ont pas été essayés sur un vrai téléphone. Google peut ajouter ses rappels par défaut aux entrées.
- Les rendez-vous ne sont montrés que si « Mon agenda » est activé.
- Une entrée semblable (même titre, même heure) déjà dans l'agenda : la nôtre n'est pas créée.
- Marque perdue et titre et heure changés à la main : l'entrée passe pour supprimée.
- Une entrée que tu rends répétitive n'est plus jamais touchée.
- Une chose faite efface son entrée, même renommée ou déplacée à la main.
- Les heures d'un réveil se disent en chiffres (« 7h », pas « sept heures »).
- La phrase d'une demande de réveil reste dans le journal, même si le rappel associé est oublié.
- Après un redémarrage, les rappels reviennent une fois le téléphone déverrouillé.
- Un arrêt forcé de l'application supprime ses alarmes jusqu'à sa prochaine ouverture.
- Un rappel manqué de plus de douze heures n'est plus annoncé ; la chose reste « en retard ».
- La dictée passe par le service vocal du téléphone, qui peut utiliser le réseau de son côté.
- Les répétitions (« tous les lundis ») ne sont pas comprises : la phrase est gardée sans date.
- Sans sauvegarde configurée, désinstaller efface tout.
- La sauvegarde est un seul fichier, réécrit en place : une écriture ratée (disque plein, coupure) le laisse
  inutilisable jusqu'à la réussite suivante. Aucun historique, sauf celui du fournisseur (Drive).
- « Réussie » veut dire relue identique auprès du fournisseur, pas forcément déjà envoyée en ligne.
- La date affichée peut venir d'une relecture : sans changement, le fichier est vérifié, pas réécrit (7 jours au plus).
- Journal sauvegardé limité à 32 Mo.
- « Revenir en arrière » ramène à l'état d'avant la dernière restauration seulement, et perd ce qui a été noté depuis.
- Si la clé du téléphone existe mais refuse de chiffrer, la restauration échoue : il faut réinstaller puis restaurer.
