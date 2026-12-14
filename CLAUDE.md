# Nestor (dépôt copilote) — consignes pour Claude

Assistant perso et pro de Raphaël : PWA (GitHub Pages, branche `main`, racine) + appli Android Capacitor (`app/`)
+ fonctions Supabase (`supabase/functions/`, projet « Copilote »). Réponses à Raphaël : en français, courtes, directes.

## Règle d'or : économiser les tokens sans perdre en qualité

- **`index.html` est FABRIQUÉ (≈ 450 000 tokens) : ne jamais le lire ni le modifier.** On modifie les morceaux de `src/`.
  Après chaque modification, un hook refait `index.html` et `src/CARTE.md` (`outils/apres-modif.sh`).
  Sans hook : `python3 outils/assembler.py`. Avant tout commit : `python3 outils/assembler.py --verifier`.
- **Pour trouver où est quelque chose, dans cet ordre :**
  1. `src/CARTE.md` : sommaire de chaque morceau (sections et numéros de ligne). Le lire plutôt que d'ouvrir des fichiers.
  2. token-savior (index du code, en ligne de commande, pas de MCP) : le plus compact.
     `ts --text ctx NOM` = source + dépendances + appelants d'un coup (≈ 60 % de moins qu'à la main) ;
     `ts --text get NOM` = la source seule ; `ts --text structure FICHIER` = le plan d'un morceau ; `ts find-dead-code`.
     **Il rate ≈ 5 % des fonctions de Nestor** (dont `jvBrief`) : « not found » ne veut PAS dire que ça n'existe pas → étape 3.
  3. graphify (graphe complet, fiable à ≈ 100 %) : `graphify def NOM`, `graphify callers NOM`, `graphify callees NOM`,
     `graphify chain A B`, `graphify outline FICHIER`, `graphify query "question"`.
     Les deux s'installent et s'indexent au début de session (`sh outils/debut-session.sh`, ≈ 1 min en arrière-plan).
  4. `grep -n` ciblé sur `src/js/`, sortie limitée (`| head`).
- Lire avec `offset`/`limit` autour des lignes trouvées, jamais un morceau entier sans raison. Ne pas relire après une modification.
- Fouilles larges et lancement des tests : les confier à un sous-agent léger (modèle haiku) qui ne renvoie que la conclusion.
- Sorties de commandes : toujours filtrées (`| tail`, `| head`, `grep`). Pas de gros JSON dans la conversation.
- Code : la solution la plus simple qui marche. Pas d'abstraction pour un seul usage, pas de fonctionnalité « au cas où »,
  pas de commentaires ni de gestion d'erreurs ajoutés au code qu'on ne modifie pas.
- Débogage : ne jamais supposer une cause sans avoir lu le code concerné. Dire ce qu'on a trouvé, où, et le correctif.
  Si la cause reste floue, le dire au lieu de deviner. Ne jamais inventer une API, une option ou un nom de paquet.
- Réponses : le résultat d'abord, pas de préambule ni de formule de politesse, pas d'explication si elle n'apporte rien.

## Où est quoi

- `src/ordre.txt` : ordre des morceaux. `src/page/` : en-tête, `style.css`, `corps.html` (balisage + petit script de démarrage), fin.
  `src/js/NN-*.js` : le code, découpé par thème (≈ 350 à 770 lignes). Un seul script au final : les morceaux partagent tout.
  Nouveau morceau : créer le fichier et l'ajouter à `src/ordre.txt` au bon endroit (l'ordre d'exécution compte).
- `bulle.html` : page séparée, petite, modifiée directement.
- `app/android/.../fr/rc4st/copilote/*.java` : pont natif (`TempoNativePlugin.java` = le gros). Changer `app/` refait l'APK (`.github/workflows/android.yml`).
- `supabase/functions/` : fonctions serveur. `outils/` : scripts, tests, maison (Home Assistant), dépôt chiffré.
- `outils/tests/` : tests Playwright (`testNN.py`, un par lot). Ne pas tout lire : `grep -n "testNN" outils/tests/LISEZMOI.md`.
  Lancer : serveur `python3 -m http.server 8765 --bind 127.0.0.1` depuis la racine, puis `cd outils/tests && python3 testNN.py | tail -5`
  (le champ `errors` doit être vide). Le dépôt doit être dans `/home/claude/copilote`.

## Livrer une version

1. Modifier `src/` (ou les autres fichiers). 2. `python3 outils/version.py` (build + 1 partout : version.json, sw.js,
   NESTOR_BUILD, TEMPO_BUILD, puis réassemblage). 3. Test du lot concerné, puis le filet : `python3 outils/filet/filet.py`
   (14 scénarios simulés, doit finir VERT ; un nouveau comportement important = un scénario de plus). 4. Commit sur `main` →
   le workflow « Publier Nestor » repasse le filet (et vérifie qu'une panne volontaire le fait virer au rouge), puis attend
   l'approbation de Raphaël (environnement `github-pages`), puis met en ligne avec un manifeste signé (`manifeste.json` +
   `manifeste.sig`) ; l'appli se met à jour seule via `version.json` (elle télécharge `index.html` et `bulle.html` : rester en un
   seul fichier) et, depuis l'appli 50, refuse toute page non signée. L'APK aussi n'est fabriqué qu'après approbation.
   Lien direct pour approuver : onglet Actions du dépôt › le passage en attente › Review deployments.

## Règles de Raphaël

- Jamais de clé (Claude, Mistral, Google…) dans le code ni dans la conversation, aucune donnée perso dans le dépôt (public).
- Avant de coder une idée : la pousser au maximum avec lui, et demander sa validation avant toute modification
  (il regroupe souvent plusieurs idées dans un même lot).
- Résumé de fin : ce qui change pour lui, en quelques lignes, pas la liste des étapes.
