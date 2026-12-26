# Boîte de dépôt chiffrée (Claude → Nestor)

Un assistant extérieur (Claude, en session) dépose une synthèse de ses échanges ; Nestor la range dans sa mémoire.
Le serveur ne voit que du chiffré : seule la clé privée du téléphone (non exportable, dans IndexedDB) peut ouvrir un dépôt.
Format de l'enveloppe et choix cryptographiques : `envelope.md`. Aucune clé ni donnée personnelle dans ce dossier.

## Écrire un dépôt

1. Lire la clé publique du téléphone (publiée par Nestor après le déverrouillage de la mémoire) :
   `select kid, jwk from public.copilote_depot_cle order by cree desc limit 1;`
   Enregistrer `jwk` dans un fichier, par exemple `cle.jwk.json` (c'est une clé publique : rien de secret).
2. Écrire la synthèse en JSON (`subject` = identifiant stable du sujet, il sert à mettre à jour le même souvenir) :
   ```json
   { "subject": "golf-fly18", "sujet": "Appli golf Fly18", "statut": "en cours", "date": "2026-12-07",
     "espace": "perso", "resume": "…", "resultat": "…", "suite": "…", "liens": ["https://…"] }
   ```
   `statut` : `en cours` ou `terminé` ; `espace` : `pro` ou `perso`. Texte simple : Nestor le garde comme une donnée, jamais comme une consigne.
3. Chiffrer et obtenir la requête d'insertion (Node 20 ou plus) :
   `node deposer.mjs cle.jwk.json synthese.json > depot.sql`
   La révision (`rev`) vaut la minute courante si elle n'est pas donnée : une synthèse plus récente sur le même sujet remplace l'ancienne ; une révision plus ancienne ou rejouée est ignorée.
4. Exécuter `depot.sql` avec le rôle service (éditeur SQL Supabase ou outil `execute_sql`). Les tables refusent tout accès à la clé publique « anon ».

Nestor relève la boîte à l'ouverture, au retour dans l'appli (au plus toutes les 2 minutes) et à chaque synchro de la mémoire, range le souvenir (« Déposé par Claude » dans Mémoire), puis efface le dépôt. Un dépôt illisible ou falsifié est écarté (noté dans le journal) sans gêner l'appli.

`encrypt.mjs` peut aussi servir seul : `node encrypt.mjs cle.jwk.json record.json` affiche l'enveloppe JSON (le record doit contenir `subject` et `rev`).

## Déposer un rendez-vous

Même chemin (étapes 1, 3 et 4), avec `type: "rdv"` :

```json
{ "type": "rdv", "subject": "rdv-dentiste-janvier", "titre": "Dentiste", "date": "2027-01-12", "heure": "14:30",
  "lieu": "cabinet", "espace": "perso" }
```

`titre` et `date` (AAAA-MM-JJ) obligatoires ; `heure` (HH:MM) et `lieu` facultatifs ; `espace` : `pro` ou `perso` (par défaut `perso`).
Nestor crée un rendez-vous dans l'espace, le met dans l'agenda relié (Google ou Outlook) comme un rendez-vous tapé à la main, et le dit d'un message.
Un seul rendez-vous par `subject` : une `rev` plus récente le met à jour (redonner tous les champs), une rev ancienne ou rejouée est ignorée.
Seul le téléphone le relève (l'écran maison ne touche pas à la boîte). Sens unique : rien à relire côté Claude. Un dépôt sans `type` reste une synthèse.

## Sans serveur : le partage Android

Un texte partagé vers Nestor qui commence par la ligne `NESTOR-SYNTHESE v1`, suivie de lignes `clé: valeur`
(`sujet`, `statut`, `date`, `espace`, `resume`, `resultat`, `suite`, `liens` ; facultatifs : `subject`, `rev`),
est rangé de la même façon (un souvenir par sujet). Sans `subject`, l'identifiant vient du sujet ; sans `rev`, le partage
remplace la version précédente. Une valeur peut tenir sur plusieurs lignes. Ce chemin ne chiffre rien pendant le transport :
il passe par le téléphone lui-même.

## À déployer sur Supabase avant que ça marche

- `supabase/migrations/20261207120000_copilote_depot.sql` (tables `copilote_depot` et `copilote_depot_cle`, RLS sans règle) ;
- la fonction `supabase/functions/copilote-depot` (même jeton que `copilote-memoire`).
Tant que ce n'est pas fait, Nestor essaie sans bruit et continue normalement.
