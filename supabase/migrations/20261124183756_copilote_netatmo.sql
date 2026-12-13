-- migration recopiée depuis la base (appliquée le 24/11/2026), versionnée le 13/12/2026
create table if not exists public.copilote_netatmo (
  id int primary key check (id = 1),
  refresh text,
  access text,
  exp bigint,
  home_id text,
  cle_hash text,
  maj timestamptz not null default now()
);
alter table public.copilote_netatmo enable row level security;
revoke all on public.copilote_netatmo from anon, authenticated;
comment on table public.copilote_netatmo is 'Nestor : connexion Netatmo (lisible du seul serveur)';
