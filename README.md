# Assistant (nom provisoire)

Assistant personnel Android, en français, sans réseau : noter, être rappelé, voir trois flux et demander « Pourquoi ? ».
Il écrit dans l'agenda du téléphone, montre les rendez-vous, et demande réveils et minuteurs à l'Horloge.

## Modules

| Module | Rôle |
| --- | --- |
| `cerveau` | Le moteur, Kotlin pur. Seule source de vérité. Ses vérifications : `gradle :cerveau:verifier` |
| `prise` | L'interface `Cerveau`, ses types, et la lecture des phrases françaises |
| `executeurs` | Ce qui agit (agenda, horloge), Kotlin pur. Ses vérifications : `gradle :executeurs:verifier` |
| `appli` | Les connecteurs : écrans, rappels, agenda, horloge, clé, verrou |

## Où se branche le cerveau

`appli/src/main/kotlin/fr/rc4st/assistant/branchement/` : `Branchement.kt` ouvre `CerveauReel`,
l'adaptateur entre la prise et le moteur. Un seul exemplaire par processus.

## Agenda

Débranché par défaut (Réglages › « Écrire dans mon agenda »), par CalendarProvider : le téléphone synchronise, l'appli n'a pas de réseau.

- Chaque chose datée ouverte a une entrée de 30 minutes, sans rappel ; elle suit la date, et part quand la chose est faite, abandonnée ou oubliée.
- On ne touche qu'à ses propres entrées (marque `CUSTOM_APP_PACKAGE` et `CUSTOM_APP_URI`, plus un registre local : identifiants, heures, empreinte du titre). Dans le doute, rien n'est créé.
- Entrée déplacée ou supprimée à la main : une question, jamais d'écrasement ni de recréation.
- Les rendez-vous des agendas choisis sont lus à la volée et ne vont pas dans le journal.
- Passe après chaque changement, quand l'agenda bouge écran visible, et une fois par jour. Après une restauration, l'agenda est débranché.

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

## Limites

- Agenda et horloge n'ont pas été essayés sur un vrai téléphone. Google peut ajouter ses rappels par défaut aux entrées.
- Les rendez-vous ne sont montrés que si « Écrire dans mon agenda » est activé.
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
