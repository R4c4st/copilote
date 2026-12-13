-- migration recopiée depuis la base (appliquée le 07/12/2026), versionnée le 13/12/2026
create table if not exists public.copilote_depot (
  id      uuid primary key,
  kid     text not null check (kid ~ '^[A-Za-z0-9_-]{16,64}$'),
  subject text not null check (subject ~ '^[A-Za-z0-9._-]{1,80}$'),
  rev     int  not null check (rev >= 1),
  env     text not null check (length(env) <= 400000),
  cree    timestamptz not null default now(),
  unique (kid, subject, rev)
);
create index if not exists copilote_depot_kid_cree on public.copilote_depot (kid, cree);

create table if not exists public.copilote_depot_cle (
  kid  text primary key check (kid ~ '^[A-Za-z0-9_-]{16,64}$'),
  jwk  jsonb not null,
  cree timestamptz not null default now()
);

alter table public.copilote_depot enable row level security;
alter table public.copilote_depot_cle enable row level security;
revoke all on public.copilote_depot, public.copilote_depot_cle from anon, authenticated;
