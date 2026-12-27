# Nestor

Un majordome numérique pour Android : on lui parle, il note, range, rappelle et répond. Vie pro et vie perso, en français.

Nestor est un projet personnel, construit par une seule personne avec l'aide de Claude. Il est public pour ceux que ça intéresse : s'en inspirer, comprendre comment c'est fait, poser des questions.

## Ce qu'il sait faire

- **Capter** : dicter une tâche ou un rendez-vous, noter après un appel (« Débrief ? »), dire « note ça ».
- **Ranger** : pro ou perso, urgence, moment de la journée, chantier ou personne.
- **Rappeler** : notifications, agenda Google, résumés du matin et du soir.
- **Lire ce qui arrive** : SMS, notifications de messageries, mails, suivi de colis.
- **Répondre** : conversation écrite ou vocale, avec une mémoire chiffrée.
- **Expliquer** : « Pourquoi ? » montre d'où vient un rappel.
- **Piloter la maison** : chauffage Netatmo et Home Assistant.

## Comment c'est fait

| Partie | Technologie | Dossier |
|---|---|---|
| Interface | HTML, CSS et JavaScript sans framework, publiée en PWA | `src/` |
| Appli Android | Capacitor et un pont natif en Java (Android 7 minimum) | `app/` |
| Serveur | Fonctions et base Supabase | `supabase/` |
| IA | Claude (conversation et tri), Mistral (voix), Perplexity (recherche web) | |
| Tests | Playwright | `outils/tests/`, `outils/filet/` |

`index.html` est fabriqué à partir de `src/` : on ne le modifie jamais à la main.

## Vie privée

- Aucune clé ne doit se trouver dans ce dépôt : elles restent dans le téléphone ou dans les secrets du serveur.
- La mémoire est chiffrée dans le téléphone (AES-GCM 256, clé dérivée d'une phrase secrète par PBKDF2). Le serveur ne reçoit que du chiffré.
- Les textes utiles à une réponse sont envoyés aux services d'IA utilisés. Ce n'est donc pas une appli « 100 % locale ».

## Essayer ou modifier

Ce n'est pas une appli prête à installer : elle est réglée pour son auteur (son réseau de bus, les adresses du serveur et des mises à jour). Il faut ses propres comptes et adapter ces réglages.

Pour regarder l'interface en local :

```bash
git clone https://github.com/R4c4st/copilote.git
cd copilote
python3 outils/assembler.py
python3 -m http.server 8765 --bind 127.0.0.1
```

Puis ouvrir `http://127.0.0.1:8765`.

Pour le filet de tests (Playwright pour Python nécessaire) :

```bash
python3 outils/filet/filet.py
```

Publication : chaque envoi sur `main` passe le filet, puis attend une approbation avant la mise en ligne, avec un manifeste signé.

## Données publiques

La source des horaires de transport est indiquée dans [`donnees/SOURCE.md`](donnees/SOURCE.md).

## Contact

Une question ou une idée : ouvrir une [issue](https://github.com/R4c4st/copilote/issues). Merci de n'y mettre aucune donnée personnelle ni aucune clé.

## Licence

MIT, voir [LICENSE](LICENSE).
