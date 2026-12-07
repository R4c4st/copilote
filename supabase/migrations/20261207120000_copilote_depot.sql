-- Nestor — boîte de dépôt chiffrée (Claude → Nestor).
-- Le téléphone publie sa clé publique (copilote_depot_cle) ; un assistant extérieur y dépose des synthèses
-- chiffrées pour lui seul (copilote_depot) ; le téléphone les lit, les déchiffre, puis les supprime.
-- Le serveur ne voit que du chiffré. RLS activée sans aucune règle : seul le rôle service (la fonction
-- copilote-depot, ou l'écrivain en SQL avec ce rôle) y accède ; la clé publique « anon » n'y lit rien.

create table if not exists public.copilote_depot (
  id      uuid primary key,
  kid     text not null check (kid ~ '^[A-Za-z0-9_-]{16,64}$'),
  subject text not null check (subject ~ '^[A-Za-z0-9._-]{1,80}$'),
  rev     int  not null check (rev >= 1),
  env     text not null check (length(env) <= 400000),   -- l'enveloppe JSON (v, alg, kid, id, subject, rev, ek, iv, ct)
  cree    timestamptz not null default now(),
  unique (kid, subject, rev)                             -- un dépôt rejoué ou en double est refusé
);
create index if not exists copilote_depot_kid_cree on public.copilote_depot (kid, cree);

create table if not exists public.copilote_depot_cle (
  kid  text primary key check (kid ~ '^[A-Za-z0-9_-]{16,64}$'),
  jwk  jsonb not null,                                   -- clé publique RSA-OAEP-256 (3072 bits), jamais la privée
  cree timestamptz not null default now()
);

alter table public.copilote_depot enable row level security;
alter table public.copilote_depot_cle enable row level security;
revoke all on public.copilote_depot, public.copilote_depot_cle from anon, authenticated;
