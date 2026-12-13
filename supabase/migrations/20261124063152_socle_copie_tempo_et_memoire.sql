-- migration recopiée depuis la base (appliquée le 24/11/2026), versionnée le 13/12/2026
-- Socle de Jarvis : mêmes tables que Tempo (dans un projet à part) + mémoire chiffrée.
create extension if not exists pgcrypto with schema extensions;

create table public.tempo_config (k text primary key, v text not null);
create table public.tempo_inbox (id bigserial primary key, device text not null, kind text not null, who text, num text, body text, app text, at timestamptz not null default now());
create index tempo_inbox_dev on public.tempo_inbox (device, at);
create table public.tempo_inbox_keys (token_hash text primary key, device text not null, created_at timestamptz not null default now(), last_at timestamptz, n_day integer not null default 0, day text, recent jsonb not null default '[]'::jsonb);
create index tempo_inbox_keys_dev on public.tempo_inbox_keys (device);
create table public.tempo_push_subs (device text primary key, sub jsonb not null, updated_at timestamptz not null default now());
create table public.tempo_rate (k text primary key, win_start timestamptz not null default now(), n integer not null default 0);
create table public.tempo_reminders (id bigint primary key, device text not null, fire_at timestamptz not null, title text not null, body text, url text, tag text, sent boolean not null default false);
create index tempo_reminders_due on public.tempo_reminders (sent, fire_at);
create table public.tempo_transfer (id text primary key, blob text not null, iv text not null, created_at timestamptz not null default now());
create table public.tempo_voice_keys (key_hash text primary key, cap_usd numeric not null default 2, created_at timestamptz not null default now());
create table public.tempo_voice_usage (id bigserial primary key, key_hash text not null, device text, month text not null, at timestamptz not null default now(), seconds numeric not null default 0, cost_usd numeric not null default 0);
create index tempo_voice_usage_km on public.tempo_voice_usage (key_hash, month);

-- Mémoire chiffrée : le serveur ne voit que du chiffré. Une seule « serrure » (coffre) pour tout Jarvis.
create table public.copilote_coffre (id integer primary key default 1 check (id = 1), sel text not null, jeton_hash text not null, cree timestamptz not null default now());
create table public.copilote_souvenirs (id uuid primary key, iv text not null default '', ct text not null default '', maj timestamptz not null default clock_timestamp(), supprime boolean not null default false);
create index copilote_souvenirs_maj on public.copilote_souvenirs (maj);

-- Personne n'y accède directement : seules les fonctions serveur (clé de service) lisent et écrivent.
alter table public.tempo_config enable row level security;
alter table public.tempo_inbox enable row level security;
alter table public.tempo_inbox_keys enable row level security;
alter table public.tempo_push_subs enable row level security;
alter table public.tempo_rate enable row level security;
alter table public.tempo_reminders enable row level security;
alter table public.tempo_transfer enable row level security;
alter table public.tempo_voice_keys enable row level security;
alter table public.tempo_voice_usage enable row level security;
alter table public.copilote_coffre enable row level security;
alter table public.copilote_souvenirs enable row level security;

create or replace function public.tempo_hit(p_k text, p_max integer, p_win integer)
 returns boolean language plpgsql security definer set search_path to 'public'
as $function$
declare r public.tempo_rate;
begin
  insert into public.tempo_rate as t (k, win_start, n) values (left(p_k, 200), now(), 1)
  on conflict (k) do update set
    n = case when t.win_start < now() - make_interval(secs => p_win) then 1 else t.n + 1 end,
    win_start = case when t.win_start < now() - make_interval(secs => p_win) then now() else t.win_start end
  returning * into r;
  if random() < 0.01 then delete from public.tempo_rate where win_start < now() - interval '2 days'; end if;
  return r.n <= p_max;
end $function$;
revoke all on function public.tempo_hit(text, integer, integer) from public, anon, authenticated;

-- Secret du réveil minute (créé ici, dans la base, jamais ailleurs)
insert into public.tempo_config (k, v) values ('cron_secret', encode(extensions.gen_random_bytes(32), 'hex'));
