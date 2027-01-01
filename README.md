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

## Fabrication

Sur GitHub Actions (`.github/workflows/neuf.yml`). Résultat, erreurs et captures sur la branche `neuf-journal`.
La variante release est assemblée non signée. Aucun APK n'est publié.

## Limites

- Après un redémarrage, les rappels reviennent une fois le téléphone déverrouillé.
- Un arrêt forcé de l'application supprime ses alarmes jusqu'à sa prochaine ouverture.
- Un rappel manqué de plus de douze heures n'est plus annoncé ; la chose reste « en retard ».
- La dictée passe par le service vocal du téléphone, qui peut utiliser le réseau de son côté.
- Les répétitions (« tous les lundis ») ne sont pas comprises : la phrase est gardée sans date.
- Les données n'ont aucune sauvegarde : désinstaller les efface.
