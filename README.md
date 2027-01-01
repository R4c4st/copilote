# Assistant (nom provisoire)

Assistant personnel Android, en français, sans réseau : noter, être rappelé, voir trois flux et demander « Pourquoi ? ».

## Modules

| Module | Rôle |
| --- | --- |
| `cerveau` | Le moteur, Kotlin pur. Seule source de vérité. Ses vérifications : `gradle :cerveau:verifier` |
| `prise` | L'interface `Cerveau`, ses types, et la lecture des phrases françaises |
| `appli` | Les connecteurs : écrans, rappels, clé, verrou |

## Où se branche le cerveau

`appli/src/main/kotlin/fr/rc4st/assistant/branchement/` : `Branchement.kt` ouvre `CerveauReel`,
l'adaptateur entre la prise et le moteur. Un seul exemplaire par processus.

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
