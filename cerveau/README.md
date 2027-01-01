# Le cerveau

Kotlin pur : ni écran, ni réseau, ni Android, aucune dépendance. Tout l'état se recalcule à partir du journal ;
le temps est toujours un paramètre.

| Fichier | Rôle |
| --- | --- |
| `Journal.kt` | Événements chiffrés un par un (avec confiance), ajout sans doublon, oubli réel, mémoire du déchiffré |
| `StockFichier.kt` | Le journal sur un seul fichier chiffré en entier, réparé après une coupure |
| `Vocabulaire.kt` | Types d'événements communs et leurs constructeurs |
| `Choses.kt` | Les choses à faire, projetées des événements `chose.*` |
| `Soi.kt` | Faits, inférences qui s'effacent, règles |
| `Entites.kt` | Personnes et lieux, alias, homonymes, sphère « mixte » |
| `Decision.kt` | Faire, proposer, demander ou se taire |
| `Capsule.kt` | `Sens` (permanent, on peut seulement le couper) et `Capsule` (domaine remplaçable) |
| `sens/Rythme.kt` | Créneaux et nuits courtes, face à ce qui se fait le jour prévu |
| `sens/Evitements.kt` | Ce qui est reporté, et la raison donnée |
| `sens/Aisance.kt` | Ce qui se fait le jour prévu plus que le reste |
| `sens/Statistiques.kt` | Seuils, intervalles de Wilson, confiance |
| `Flux.kt` | Les trois flux de l'écran : à trancher, avance, remarque |
| `Coeur.kt` | Seul point d'entrée qui écrit ; sûr pour des appels simultanés |

Vérifier : `./outils/verifier.sh` (compile, puis lance les vérifications ; code de sortie 1 au moindre échec).

## À savoir

- Un constat des sens porte sur les 84 derniers jours, demande un écart d'au moins 15 points avec des intervalles
  de Wilson à 95 % qui ne se recouvrent pas, et doit déjà avoir été vrai 7 et 14 jours plus tôt.
- Une chose en retard encore ouverte compte comme pas faite à temps.
- La nature `inconnue` ne fait l'objet d'aucun constat, mais ses choses comptent dans « le reste ».
- Un sens ignore les événements dont la confiance est sous 0,7. Les capsules, les choses et les flux les voient.
- Une raison de report ne compte que si l'événement vient de la source `utilisateur`.
- `santeVisible` filtre les constats et les questions de santé, pas la liste des choses.
- Les choses d'une capsule archivée restent dans `avance`.
- Le stock sur disque demande Android 8 ou plus (`java.nio.file`).

## Pas tenu, ou pas encore fait

- Oublier une personne ou une chose efface ce qui la cite par son identifiant. Un texte libre (titre, demande,
  règle, question) qui la nomme sans la citer reste.
- L'oubli réécrit le fichier, mais la mémoire flash peut garder d'anciens blocs (chiffrés avec la même clé).
- Une coupure entre l'effacement et la réécriture d'une confirmation perd cette confirmation.
- Le stock ne détecte ni une suppression en fin de fichier ni le retour à une ancienne copie.
- Tout est rejoué à chaque lecture : pas mesuré sur des années d'événements. Le stock tient entier en mémoire.
- Une règle ou un fait ne peut pas encore être relu à une date passée.
- Verrou biométrique, import de l'ancien, capsules réelles, écran.

## Ce que valent les constats

Mesuré sur des personnes simulées : trois mois, environ 3 à 4 choses datées par jour, des jours « avec » et « sans »,
lecture chaque matin à partir du quinzième jour (300 personnes par cas ; `test/VerifSim.kt` refait, à 40 personnes,
les faux constats et l'effet du matin).

| | rythme | évitement | aisance |
| --- | --- | --- | --- |
| Au moins un faux constat en trois mois, sans aucun effet | 11 à 12 % | 3 à 5 % | 2 à 5 % |
| Écart réel de 25 points : trouvé en trois mois | 85 % | 97 % | 97 % |
| Délai médian | 47 jours | 37 jours | 44 jours |

Limites :

- Environ une personne sur neuf verra au moins un faux constat de rythme en trois mois. Un constat reste une
  question à confirmer, pas une vérité.
- Il faut un mois et demi, parfois plus, avant qu'un écart réel apparaisse ; 15 % des écarts de créneau ne sont pas
  trouvés en trois mois. Avec plusieurs effets mêlés, le créneau du matin tombe à 77 %.
- Avec peu de choses datées (une par jour ou moins), ce sera plus lent : non mesuré.
- Les nuits courtes se jugent face à la médiane de toutes les nuits connues (pas seulement des 84 jours). Si les
  nuits sont moitié courtes, moitié longues, cette médiane bascule et le constat peut ne pas sortir.
- Ces chiffres valent pour des données inventées, pas pour une vraie vie.
